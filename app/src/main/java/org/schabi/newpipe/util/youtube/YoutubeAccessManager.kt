package org.schabi.newpipe.util.youtube

import android.content.Context
import android.os.SystemClock
import android.util.Log
import java.util.Collections
import java.util.WeakHashMap
import org.schabi.newpipe.R
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.util.InfoCache

object YoutubeAccessManager {
    private lateinit var store: YoutubeAccessStore
    private lateinit var policy: YoutubeAccessPolicy
    private data class Route(val way: YoutubeAccessWay, val epoch: Long)
    private val routes = Collections.synchronizedMap(WeakHashMap<StreamInfo, Route>())
    private val proof = YoutubePlaybackProof()

    @JvmStatic
    fun init(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences("youtube-access", Context.MODE_PRIVATE)
        store = object : YoutubeAccessStore {
            override fun load(): YoutubeAccessSelection? = if (!prefs.contains("way")) {
                null
            } else {
                YoutubeAccessSelection(
                    prefs.getInt("schema", -1),
                    prefs.getString("way", "").orEmpty(),
                    prefs.getString("delivery_policy", "").orEmpty(),
                    prefs.getString("last_delivery", "HTTP").orEmpty()
                )
            }
            override fun save(selection: YoutubeAccessSelection) {
                prefs.edit().putInt("schema", selection.schema).putString("way", selection.wayId)
                    .putString("delivery_policy", selection.deliveryPolicy).putString("last_delivery", selection.lastDelivery).apply()
            }
            override fun clear() {
                prefs.edit().clear().apply()
            }
        }
        policy = YoutubeAccessPolicy(store, SystemClock::elapsedRealtime)
    }

    @JvmStatic
    fun extract(serviceId: Int, url: String): StreamInfo {
        if (serviceId != ServiceList.YouTube.serviceId) return StreamInfo.getInfo(NewPipe.getService(serviceId), url)
        val acquired = policy.acquire { way ->
            Log.i("YoutubeAccess", "Extracting with ${way.id}")
            YoutubeRequestProfile.scoped(way) { StreamInfo.getInfo(ServiceList.YouTube, url) }
        }
        routes[acquired.value] = Route(acquired.way, acquired.epoch)
        return acquired.value
    }

    @JvmStatic
    fun cacheCompatible(info: StreamInfo): Boolean {
        if (info.serviceId != ServiceList.YouTube.serviceId) return true
        val route = routes[info] ?: return false
        return route.epoch == policy.epoch && route.way == policy.candidates().firstOrNull()
    }

    @JvmStatic
    fun observePlayback(info: StreamInfo, position: Long, playing: Boolean, rendered: Boolean, speed: Float, delivery: String) {
        val route = routes[info] ?: return
        if (proof.sample(route, SystemClock.elapsedRealtime(), position, playing, rendered, speed) && policy.confirm(route.way, route.epoch, delivery)) {
            Log.i("YoutubeAccess", "Playback confirmed: ${route.way.id} delivery=$delivery")
        }
    }

    @JvmStatic
    fun rejectMedia(info: StreamInfo): Boolean {
        val route = routes[info] ?: return false
        policy.reject(route.way, route.epoch)
        return policy.candidates().isNotEmpty()
    }

    @JvmStatic
    fun reset() {
        policy.reset()
        InfoCache.getInstance().clearCache()
    }

    @JvmStatic
    fun summary(context: Context): String {
        val saved = store.load()
        val way = saved?.way()
        return if (saved == null || way == null) context.getString(R.string.youtube_access_default) else context.getString(R.string.youtube_access_saved, way.label, saved.lastDelivery)
    }
}
