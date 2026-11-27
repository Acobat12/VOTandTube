package org.schabi.newpipe.player.vot

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import com.google.android.exoplayer2.C
import com.google.android.exoplayer2.ExoPlayer
import com.google.android.exoplayer2.MediaItem
import com.google.android.exoplayer2.PlaybackException
import com.google.android.exoplayer2.Player as ExoPlayerEvents
import com.google.android.exoplayer2.SeekParameters
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.schabi.newpipe.BuildConfig
import org.schabi.newpipe.R
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.player.Player
import org.schabi.newpipe.player.ui.VideoPlayerUi
import org.schabi.newpipe.util.youtube.YoutubeLanguageMetadata
import org.schabi.newpipe.vot.VotAccountStore
import org.schabi.newpipe.vot.VotApiEndpoint
import org.schabi.newpipe.vot.VotAudioMixPolicy
import org.schabi.newpipe.vot.VotAudioSource
import org.schabi.newpipe.vot.VotCatalog
import org.schabi.newpipe.vot.VotEngine
import org.schabi.newpipe.vot.VotOptions
import org.schabi.newpipe.vot.VotPlaybackSynchronizer
import org.schabi.newpipe.vot.VotPreferences
import org.schabi.newpipe.vot.VotProgress
import org.schabi.newpipe.vot.VotRequestInfo
import org.schabi.newpipe.vot.VotServiceException
import org.schabi.newpipe.vot.VotStage
import org.schabi.newpipe.vot.VotTranslationKey
import org.schabi.newpipe.vot.VotUiState
import org.schabi.newpipe.vot.VotVideo

class VotPlayerController(private val context: Context, private val player: Player) : ExoPlayerEvents.Listener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private var request: Job? = null
    private var translatedAudio: ExoPlayer? = null
    private var translatedAudioBytes = AtomicLong()
    private var mainPlayer: ExoPlayer? = null
    private var videoId: String? = null
    private var originalVolume = 1f
    private var ducked = false
    private var active = false
    private var generation = 0
    private var pendingSeek = false
    private var synchronizing = false
    private var lastSyncLog = 0L
    private val playbackSync = VotPlaybackSynchronizer()
    private val audioMix = VotAudioMixPolicy()
    private var progress: VotProgress? = null
    private var options = VotOptions()
    private var cached: CachedTranslation? = null
    private var lastVideoId: String? = null
    var state = VotUiState()
        private set

    private val syncLoop = object : Runnable {
        override fun run() {
            if (active) {
                synchronize()
                if (active) handler.postDelayed(this, 250)
            }
        }
    }

    fun toggle() {
        if (active) {
            stop()
            return
        }
        start(VotPreferences(context).read())
    }

    fun start(nextOptions: VotOptions) {
        if (nextOptions.bypassCache) cached = null
        stop()
        val info = player.currentStreamInfo.orElse(null)
        val source = player.exoPlayer
        val reference = info?.let { VotVideoReferences.from(it.serviceId, it.url) }
        if (info == null || source == null || reference == null ||
            info.streamType != StreamType.VIDEO_STREAM || info.duration <= 0
        ) {
            show(R.string.vot_video_required)
            return
        }
        val id = reference.cacheKey
        if (BuildConfig.DEBUG && reference.service == "ccc") {
            Log.d("VotCCC", "[FORK][ccc] pageUrl: ${reference.pageUrl}")
            Log.d("VotCCC", "[FORK][ccc] translationUrl: ${reference.pageUrl}")
            val playback = source.currentMediaItem?.localConfiguration?.uri?.buildUpon()?.clearQuery()?.fragment(null)?.build()
            Log.d("VotCCC", "[FORK][ccc] playbackUrl: $playback")
        }
        val token = VotAccountStore(context).token()
        if (nextOptions.lively && (token == null || nextOptions.targetLanguage != "ru")) {
            publish(VotUiState(VotStage.ERROR, detail = context.getString(R.string.vot_lively_requires_login)))
            return
        }
        val selected = player.currentMetadata?.maybeAudioTrack?.orElse(null)?.selectedAudioStream
        val audioStreams = info.audioStreams.filter {
            it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP &&
                (selected?.audioTrackId == null || it.audioTrackId == selected.audioTrackId)
        }.sortedBy { it.averageBitrate }
        val sources = if (reference.service == "youtube") {
            (
                listOfNotNull(
                    selected?.takeIf {
                        it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP
                    }
                ) + audioStreams
                ).distinctBy { it.content }.map { VotAudioSource(it.content, it.itagItem?.id ?: 0) }
        } else {
            emptyList()
        }
        val metadata = if (reference.service == "youtube") YoutubeLanguageMetadata.forVideo(reference.videoId) else null
        val detected = VotSourceLanguage.resolve(nextOptions.sourceLanguage, reference.service, info, selected, source.audioFormat?.language, metadata)
        val language = detected.takeIf { it in VotCatalog(context).sourceLanguages } ?: "auto"
        if (nextOptions.lively && language == "auto") {
            publish(
                VotUiState(
                    VotStage.ERROR,
                    detail = context.getString(R.string.vot_lively_source_required),
                    targetLanguage = nextOptions.targetLanguage,
                    lively = true
                )
            )
            return
        }
        Log.i("VotLanguage", "source=$language automatic=${nextOptions.sourceLanguage == "auto"} lively=${nextOptions.lively}")
        val video = VotVideo(
            reference.videoId, info.duration, info.name, language, nextOptions.targetLanguage, sources, nextOptions, token,
            service = reference.service, pageUrl = reference.pageUrl, debug = BuildConfig.DEBUG
        )
        options = nextOptions
        VotPreferences(context).save(nextOptions)
        mainPlayer = source
        videoId = id
        lastVideoId = id
        originalVolume = source.volume
        active = true
        generation += 1
        val requestGeneration = generation
        val endpoint = VotApiEndpoint.from(nextOptions.useProxy)
        val cacheKey = VotTranslationKey(id, language, video.targetLanguage, nextOptions.lively, endpoint.baseUrl)
        cached = cached?.takeIf { cacheKey.canReuse(it.key, options.bypassCache) }
        if (BuildConfig.DEBUG) Log.d("VotNetwork", "[VOT][CACHE] hit=${cached != null} baseUrl=${endpoint.baseUrl}")
        source.addListener(this)
        handler.post(syncLoop)
        publish(
            VotUiState(
                VotStage.REQUESTING,
                sourceLanguage = language,
                targetLanguage = video.targetLanguage,
                lively = options.lively,
                requestInfo = VotRequestInfo(options.useProxy, options.bypassCache, fromMemory = cached != null)
            )
        )
        cached?.let {
            playTranslation(it.url)
            return
        }
        request = scope.launch {
            try {
                val engine = VotEngine(context.applicationContext, NewPipeVotDownloader(context.applicationContext)) { event ->
                    handler.post {
                        if (generation == requestGeneration && active) {
                            publish(state.copy(requestInfo = state.requestInfo?.observe(event)))
                        }
                    }
                }
                val url = engine.translate(video) { update ->
                    handler.post {
                        if (generation == requestGeneration && active && translatedAudio == null && update != progress) {
                            progress = update
                            publishProgress(update)
                        }
                    }
                }
                if (generation == requestGeneration && matchesCurrentVideo()) {
                    cached = CachedTranslation(id, cacheKey, url, language, video.targetLanguage, options.lively)
                    playTranslation(url)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (generation == requestGeneration) {
                    val detail = if (error is VotServiceException) {
                        when (error.errorCode) {
                            "REPROCESS_NOT_ACCEPTED" -> context.getString(R.string.vot_reprocess_not_accepted)
                            "SOURCE_AUDIO_UNSUPPORTED" -> context.getString(R.string.vot_peertube_audio_required)
                            else -> error.message.orEmpty()
                        }
                    } else {
                        error.message.orEmpty()
                    }
                    val failure = state.copy(stage = VotStage.ERROR, detail = detail)
                    stop()
                    publish(failure)
                }
            }
        }
    }

    private fun playTranslation(url: String, recovering: Boolean = false) {
        val source = mainPlayer ?: return
        val previousAudio = translatedAudio
        translatedAudio = null
        previousAudio?.release()
        if (!recovering) playbackSync.reset()
        translatedAudioBytes = AtomicLong()
        val audio = ExoPlayer.Builder(context.applicationContext)
            .setMediaSourceFactory(VotAudioMediaSource.factory(context.applicationContext, translatedAudioBytes))
            .setLoadControl(VotAudioPlayerControl.loadControl())
            .build()
        translatedAudio = audio
        audio.setSeekParameters(SeekParameters.EXACT)
        // Translation silence is part of the video timeline, not disposable silence.
        audio.skipSilenceEnabled = false
        audio.setWakeMode(C.WAKE_MODE_NETWORK)
        publish(
            state.copy(
                stage = if (recovering) VotStage.RECOVERING_AUDIO else VotStage.LOADING_AUDIO,
                detail = "",
                remainingSeconds = -1,
                completed = 0,
                total = -1,
                requestInfo = state.requestInfo?.withAudio()
            )
        )
        audio.setAudioAttributes(
            com.google.android.exoplayer2.audio.AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                .build(),
            false
        )
        audio.addListener(object : ExoPlayerEvents.Listener {
            override fun onEvents(player: ExoPlayerEvents, events: ExoPlayerEvents.Events) {
                if (translatedAudio === player) synchronize()
            }

            override fun onPlayerError(error: PlaybackException) {
                if (!active || translatedAudio !== audio) return
                val failure = state.copy(stage = VotStage.ERROR, detail = error.message.orEmpty())
                cached = null
                stop()
                publish(failure)
            }
        })
        audio.setMediaItem(MediaItem.fromUri(url))
        audio.playbackParameters = source.playbackParameters
        audio.volume = 0f
        audio.seekTo(source.currentPosition)
        audio.prepare()
        synchronize()
    }

    private fun matchesCurrentVideo(): Boolean {
        if (player.exoPlayer !== mainPlayer) return false
        val item = player.playQueue?.item ?: return false
        if (VotVideoReferences.from(item.serviceId, item.url)?.cacheKey != videoId) {
            return false
        }
        return player.currentStreamInfo.map {
            VotVideoReferences.from(it.serviceId, it.url)?.cacheKey == videoId
        }.orElse(true)
    }

    private fun synchronize() {
        if (!active || synchronizing) return
        synchronizing = true
        try {
            synchronizePlayers()
        } finally {
            synchronizing = false
        }
    }

    private fun synchronizePlayers() {
        if (!matchesCurrentVideo()) {
            stop()
            return
        }
        val source = mainPlayer ?: return
        val audio = translatedAudio ?: return
        if (player.currentStreamInfo.isEmpty) {
            audio.pause()
            setDucked(false)
            publish(state.copy(stage = VotStage.READY))
            return
        }
        val shouldPlay = source.isPlaying
        val baseParameters = source.playbackParameters
        val now = SystemClock.elapsedRealtime()
        val decision = playbackSync.update(
            VotPlaybackSynchronizer.Sample(
                nowMillis = now,
                mainPosition = source.currentPosition,
                mainPlaying = shouldPlay,
                audioPosition = audio.currentPosition,
                audioPlaying = audio.isPlaying,
                buffering = audio.playbackState == ExoPlayerEvents.STATE_BUFFERING || audio.playbackState == ExoPlayerEvents.STATE_IDLE,
                ended = audio.playbackState == ExoPlayerEvents.STATE_ENDED,
                audioDuration = audio.duration,
                mainSpeed = baseParameters.speed,
                loadingBytes = translatedAudioBytes.get()
            ),
            explicitSeek = pendingSeek
        )
        pendingSeek = false
        val expectedVolume = if (originalVolume == 0f) 0f else options.translationPercent / 100f
        if (decision.action != VotPlaybackSynchronizer.Action.NONE || now - lastSyncLog >= 5000) {
            lastSyncLog = now
            Log.i(
                "VotPlayback",
                "sync mainMs=${source.currentPosition} audioMs=${audio.currentPosition} " +
                    "driftMs=${audio.currentPosition - source.currentPosition} mainPlaying=$shouldPlay " +
                    "audioState=${audio.playbackState} action=${decision.action} aligned=${decision.aligned} " +
                    "speed=${baseParameters.speed * decision.speedMultiplier} mime=${audio.audioFormat?.sampleMimeType} " +
                    "loadingBytes=${translatedAudioBytes.get()}"
            )
        }
        when (decision.action) {
            VotPlaybackSynchronizer.Action.RESTART -> {
                Log.w("VotPlayback", "Restarting stalled translated audio; no new translation request")
                cached?.let {
                    playTranslation(it.url, recovering = true)
                    return
                }
                failAudioRecovery()
                return
            }

            VotPlaybackSynchronizer.Action.FAIL -> {
                failAudioRecovery()
                return
            }

            VotPlaybackSynchronizer.Action.NONE, VotPlaybackSynchronizer.Action.SEEK -> Unit
        }
        VotAudioPlayerControl.apply(audio, shouldPlay, baseParameters, decision, expectedVolume)
        setDucked(
            audioMix.update(
                now,
                audible = shouldPlay && audio.isPlaying && audio.volume > 0f && !decision.recovering,
                enabled = originalVolume > 0f && options.translationPercent > 0 &&
                    source.playbackState != ExoPlayerEvents.STATE_ENDED && audio.playbackState != ExoPlayerEvents.STATE_ENDED,
                mainPlaying = shouldPlay
            )
        )
        publish(
            state.copy(
                stage = if (decision.recovering) {
                    VotStage.RECOVERING_AUDIO
                } else {
                    VotUiState.playbackStage(
                        buffering = audio.playbackState == ExoPlayerEvents.STATE_BUFFERING || audio.playbackState == ExoPlayerEvents.STATE_IDLE,
                        ended = audio.playbackState == ExoPlayerEvents.STATE_ENDED,
                        mainPlaying = shouldPlay,
                        audioPlaying = audio.isPlaying && decision.aligned,
                        muted = originalVolume == 0f || options.translationPercent == 0
                    )
                }
            )
        )
    }

    private fun failAudioRecovery() {
        Log.w("VotPlayback", "Translated audio recovery exhausted; restoring original audio")
        val failure = state.copy(stage = VotStage.ERROR, detail = context.getString(R.string.vot_audio_recovery_failed))
        stop()
        publish(failure)
    }

    private fun setDucked(enabled: Boolean) {
        val source = mainPlayer ?: return
        if (enabled == ducked) return
        ducked = enabled
        source.volume = if (enabled) originalVolume * options.originalPercent / 100f else originalVolume
    }

    override fun onEvents(player: ExoPlayerEvents, events: ExoPlayerEvents.Events) {
        synchronize()
    }

    override fun onPositionDiscontinuity(
        oldPosition: ExoPlayerEvents.PositionInfo,
        newPosition: ExoPlayerEvents.PositionInfo,
        reason: Int
    ) {
        // Includes seek adjustment, SponsorBlock and skipped silence, not only user seeks.
        pendingSeek = true
        synchronize()
    }

    override fun onVolumeChanged(volume: Float) {
        // A queued callback for an earlier duck/restore must not become a new user volume.
        if (abs(volume - (mainPlayer?.volume ?: return)) > 0.001f) return
        val expected = if (ducked) originalVolume * options.originalPercent / 100f else originalVolume
        if (abs(volume - expected) > 0.001f) {
            originalVolume = volume
            if (ducked && volume != 0f) mainPlayer?.volume = volume * options.originalPercent / 100f
            synchronize()
        }
    }

    fun stop() {
        generation += 1
        active = false
        request?.cancel()
        request = null
        handler.removeCallbacks(syncLoop)
        mainPlayer?.removeListener(this)
        if (ducked) mainPlayer?.volume = originalVolume
        ducked = false
        val audio = translatedAudio
        translatedAudio = null
        audio?.release()
        mainPlayer = null
        videoId = null
        progress = null
        pendingSeek = false
        playbackSync.reset()
        audioMix.reset()
        val available = cached?.takeIf { it.videoId == currentVideoId() }
        publish(
            if (available == null) {
                VotUiState()
            } else {
                VotUiState(
                    VotStage.AVAILABLE,
                    sourceLanguage = available.source,
                    targetLanguage = available.target,
                    lively = available.lively,
                    requestInfo = state.requestInfo
                )
            }
        )
    }

    fun close() {
        stop()
        cached = null
        publish(VotUiState())
        scope.cancel()
    }

    fun onMetadataChanged() {
        if (active && !matchesCurrentVideo()) stop()
        val id = currentVideoId()
        if (cached?.videoId != id) cached = null
        if (!active && lastVideoId != id) publish(VotUiState())
    }

    private fun currentVideoId(): String? = player.currentStreamInfo.map {
        VotVideoReferences.from(it.serviceId, it.url)?.cacheKey.orEmpty()
    }.orElse(null)

    private fun publishProgress(update: VotProgress) {
        val stage = when (update.state) {
            "connecting" -> VotStage.CONNECTING
            "downloading" -> VotStage.DOWNLOADING
            "uploading" -> VotStage.UPLOADING
            "checking" -> VotStage.CHECKING
            "waiting" -> VotStage.WAITING
            "retrying" -> VotStage.RETRYING
            else -> VotStage.REQUESTING
        }
        publish(
            state.copy(
                stage = stage,
                remainingSeconds = update.remainingSeconds,
                completed = update.completed,
                total = update.total,
                detail = if (update.state == "reprocessing") context.getString(R.string.vot_reprocessing) else update.detail,
                retryAfterSeconds = update.retryAfterSeconds
            )
        )
    }

    private fun publish(next: VotUiState) {
        if (state == next) return
        val noticeChanged = state.copy(requestInfo = next.requestInfo) != next
        state = next
        if (noticeChanged) player.UIs().get(VideoPlayerUi::class.java).ifPresent { it.onTranslationStateChanged(next) }
    }

    private fun show(resource: Int) {
        Toast.makeText(context, resource, Toast.LENGTH_SHORT).show()
    }

    private data class CachedTranslation(
        val videoId: String,
        val key: VotTranslationKey,
        val url: String,
        val source: String,
        val target: String,
        val lively: Boolean
    )
}
