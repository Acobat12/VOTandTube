package org.schabi.newpipe.player.sponsorblock

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import androidx.preference.PreferenceManager
import com.google.android.exoplayer2.ExoPlayer
import com.google.android.exoplayer2.Player
import com.google.android.exoplayer2.SeekParameters
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.schabi.newpipe.R
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.player.mediaitem.MediaItemTag

class SponsorBlockController(context: Context, private val player: ExoPlayer) : Player.Listener, AutoCloseable {
    private val context = context.applicationContext
    private val preferences = PreferenceManager.getDefaultSharedPreferences(this.context)
    private val handler = Handler(Looper.getMainLooper())
    private val cache = linkedMapOf<Key, Cached>()
    private var key: Key? = null
    private var call: Call? = null
    private var segments = emptyList<SponsorBlockSegment>()
    private var generation = 0
    private var closed = false
    private var toast: Toast? = null
    private val preferenceListener = SharedPreferences.OnSharedPreferenceChangeListener { _, name ->
        if (name == ENABLED || name == CATEGORIES) handler.post { refresh() }
    }
    private val loop = object : Runnable {
        override fun run() {
            if (closed) return
            refresh()
            if (key == null || segments.isEmpty() || !player.isPlaying) return
            if (player.isCurrentMediaItemSeekable && !player.isCurrentMediaItemLive) {
                SponsorBlockSegments.skipTarget(segments, player.currentPosition, player.duration)?.let { target ->
                    // Respect the segment boundary even when normal user seeking uses keyframes.
                    val previous = player.seekParameters
                    try {
                        player.setSeekParameters(SeekParameters.EXACT)
                        player.seekTo(target)
                    } finally {
                        player.setSeekParameters(previous)
                    }
                    show(R.string.sponsorblock_skipped)
                }
            }
            handler.removeCallbacks(this)
            handler.postDelayed(this, 250)
        }
    }

    init {
        preferences.registerOnSharedPreferenceChangeListener(preferenceListener)
        player.addListener(this)
        refresh()
    }

    override fun onEvents(player: Player, events: Player.Events) {
        refresh()
        scheduleLoop()
    }

    private fun currentKey(): Key? {
        if (!preferences.getBoolean(ENABLED, false)) return null
        val selected = preferences.getStringSet(CATEGORIES, setOf("sponsor")).orEmpty()
            .intersect(SponsorBlockSegments.categories).toSortedSet()
        if (selected.isEmpty()) return null
        val info = MediaItemTag.from(player.currentMediaItem).flatMap { it.maybeStreamInfo }.orElse(null) ?: return null
        if (info.serviceId != ServiceList.YouTube.serviceId || info.streamType != StreamType.VIDEO_STREAM) return null
        val id = runCatching { ServiceList.YouTube.streamLHFactory.getId(info.url) }.getOrNull() ?: return null
        return Key(id, selected, info.duration)
    }

    private fun refresh() {
        if (closed) return
        val next = currentKey()
        if (next == key) return
        generation++
        call?.cancel()
        call = null
        handler.removeCallbacks(loop)
        toast?.cancel()
        key = next
        segments = emptyList()
        if (next == null) return
        val cached = cache[next]
        if (cached != null && SystemClock.elapsedRealtime() - cached.savedAt < CACHE_MS) {
            accept(cached.segments)
            return
        }
        val requestGeneration = generation
        val url = "https://sponsor.ajay.app/api/skipSegments".toHttpUrl().newBuilder()
            .addQueryParameter("videoID", next.videoId)
            .addQueryParameter("categories", JsonArray(next.categories.map(::JsonPrimitive)).toString())
            .addQueryParameter("actionType", "skip")
            .build()
        call = client.newCall(Request.Builder().url(url).build()).also { request ->
            request.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    deliver(requestGeneration, next, null)
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = runCatching {
                        response.use {
                            if (it.code == 404) return@use emptyList()
                            check(it.isSuccessful)
                            val source = it.body.source()
                            source.request(MAX_BODY_BYTES + 1)
                            check(source.buffer.size <= MAX_BODY_BYTES)
                            SponsorBlockSegments.parse(source.readUtf8(), next.categories, next.durationSeconds)
                        }
                    }.getOrNull()
                    deliver(requestGeneration, next, result)
                }
            })
        }
    }

    private fun deliver(requestGeneration: Int, requested: Key, result: List<SponsorBlockSegment>?) {
        handler.post {
            if (closed || requestGeneration != generation || requested != key || requested != currentKey()) return@post
            call = null
            if (result == null) {
                show(R.string.sponsorblock_unavailable)
                return@post
            }
            cache[requested] = Cached(result, SystemClock.elapsedRealtime())
            if (cache.size > 16) cache.remove(cache.keys.first())
            accept(result)
        }
    }

    private fun accept(result: List<SponsorBlockSegment>) {
        segments = result
        show(if (result.isEmpty()) R.string.sponsorblock_no_segments else R.string.sponsorblock_ready)
        scheduleLoop()
    }

    private fun scheduleLoop() {
        handler.removeCallbacks(loop)
        if (!closed && key != null && segments.isNotEmpty() && player.isPlaying) handler.post(loop)
    }

    private fun show(message: Int) {
        toast?.cancel()
        toast = Toast.makeText(context, message, Toast.LENGTH_SHORT).also { it.show() }
    }

    override fun close() {
        closed = true
        generation++
        call?.cancel()
        handler.removeCallbacksAndMessages(null)
        preferences.unregisterOnSharedPreferenceChangeListener(preferenceListener)
        player.removeListener(this)
        toast?.cancel()
        cache.clear()
    }

    private data class Key(val videoId: String, val categories: Set<String>, val durationSeconds: Long)
    private data class Cached(val segments: List<SponsorBlockSegment>, val savedAt: Long)

    companion object {
        private const val ENABLED = "sponsorblock_enabled"
        private const val CATEGORIES = "sponsorblock_categories"
        private const val CACHE_MS = 30 * 60 * 1000L
        private const val MAX_BODY_BYTES = 1024 * 1024L
        private val client = OkHttpClient.Builder().callTimeout(12, TimeUnit.SECONDS).build()
    }
}
