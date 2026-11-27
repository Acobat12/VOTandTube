package org.schabi.newpipe.vot

import kotlin.math.abs
import kotlin.math.roundToInt

class VotPlaybackSynchronizer {
    enum class Action { NONE, SEEK, RESTART, FAIL }

    data class Sample(
        val nowMillis: Long,
        val mainPosition: Long,
        val mainPlaying: Boolean,
        val audioPosition: Long,
        val audioPlaying: Boolean,
        val buffering: Boolean = false,
        val ended: Boolean = false,
        val audioDuration: Long = -1,
        val mainSpeed: Float = 1f,
        val loadingBytes: Long = 0
    )

    data class Decision(
        val action: Action = Action.NONE,
        val recovering: Boolean = false,
        val speedMultiplier: Float = 1f,
        val aligned: Boolean = false,
        val seekPosition: Long? = null
    )

    private var previous: Sample? = null
    private var lastAudioMovement = 0L
    private var lastMainMovement = 0L
    private var lastSeek: Long? = null
    private var ignoreNextPosition = false
    private var healthySince: Long? = null
    private var recoveries = 0
    private var alignOnReady = true
    private var seekRequestedAt: Long? = null
    private var seekInFlight = false
    private var settleUntil = 0L
    private var largeDriftSince: Long? = null
    private var correctionActive = false
    private var correctionMultiplier = 1f
    private var lastCorrection: Long? = null
    private var driftSeeks = 0
    private var bufferingSince: Long? = null

    fun reset() {
        previous = null
        lastSeek = null
        ignoreNextPosition = false
        healthySince = null
        recoveries = 0
        alignOnReady = true
        seekRequestedAt = null
        seekInFlight = false
        settleUntil = 0L
        largeDriftSince = null
        correctionActive = false
        correctionMultiplier = 1f
        lastCorrection = null
        driftSeeks = 0
        bufferingSince = null
    }

    fun update(sample: Sample, explicitSeek: Boolean = false): Decision {
        val before = previous
        previous = sample
        val now = sample.nowMillis
        if (before == null) {
            lastAudioMovement = now
            lastMainMovement = now
        }
        if (explicitSeek) seekRequestedAt = now
        seekRequestedAt?.let { requested ->
            if (now - requested < SEEK_DEBOUNCE_MILLIS) return Decision()
            seekRequestedAt = null
            recoveries = 0
            driftSeeks = 0
            lastMainMovement = now
            markSeek(now)
            return Decision(Action.SEEK, seekPosition = sample.mainPosition)
        }
        if (before != null && sample.mainPosition > before.mainPosition) lastMainMovement = now
        if (before?.mainPlaying == true && !sample.mainPlaying && !seekInFlight) alignOnReady = true
        if (sample.buffering && bufferingSince == null) bufferingSince = now
        if (before?.buffering == true && !sample.buffering) {
            // A completed seek must not immediately start another seek to chase the video.
            if (!seekInFlight && now - (bufferingSince ?: now) >= SETTLE_MILLIS) alignOnReady = true
            seekInFlight = false
            bufferingSince = null
            settleUntil = now + SETTLE_MILLIS
        }
        if (before != null && sample.mainSpeed != before.mainSpeed) {
            settleUntil = now + SETTLE_MILLIS
            lastCorrection = null
        }

        // seekTo changes the reported position even if no audio was rendered.
        val ignorePosition = ignoreNextPosition
        ignoreNextPosition = false
        val audioAdvanced = before != null && !ignorePosition && !sample.buffering && !before.buffering &&
            sample.audioPlaying && sample.audioPosition > before.audioPosition
        if (audioAdvanced) seekInFlight = false
        val loadingAdvanced = sample.buffering && before != null && sample.loadingBytes > before.loadingBytes
        if (audioAdvanced || loadingAdvanced || (before?.buffering == true && !sample.buffering)) lastAudioMovement = now

        val speed = sample.mainSpeed.coerceIn(0.1f, 16f)
        val wallDrift = (sample.audioPosition - sample.mainPosition) / speed
        val naturalEnd = sample.ended && (sample.audioDuration <= 0 || sample.mainPosition >= sample.audioDuration - END_TOLERANCE_MILLIS)
        if (!sample.mainPlaying || now - lastMainMovement >= MAIN_STALL_MILLIS || naturalEnd) {
            lastAudioMovement = now
            healthySince = null
            recoveries = 0
            correctionMultiplier = 1f
            correctionActive = false
            largeDriftSince = null
            return Decision()
        }

        val stalledMillis = now - lastAudioMovement
        if (audioAdvanced && abs(wallDrift) <= HEALTHY_DRIFT_MILLIS) {
            if (healthySince == null) healthySince = now
            if (now - requireNotNull(healthySince) >= HEALTHY_MILLIS) {
                recoveries = 0
                driftSeeks = 0
            }
        } else if (audioAdvanced || stalledMillis >= NOTICE_MILLIS || sample.buffering || !sample.audioPlaying) {
            healthySince = null
        }
        val recovering = (recoveries > 0 && healthySince == null) ||
            (!sample.buffering && stalledMillis >= NOTICE_MILLIS)
        val deadline = if (sample.buffering) BUFFERING_MILLIS else STALL_MILLIS
        if (stalledMillis >= deadline) {
            val action = when (recoveries) {
                0 -> Action.SEEK
                1 -> Action.RESTART
                else -> Action.FAIL
            }
            recoveries += 1
            markSeek(now)
            return Decision(action, recovering = true, seekPosition = sample.mainPosition)
        }

        // Align before the first audible frame after load/resume, even if the audio clock
        // has not moved yet. A seek's reported position alone is not playback progress.
        val beforeAudioEnd = sample.audioDuration <= 0 || sample.mainPosition < sample.audioDuration - END_TOLERANCE_MILLIS
        if (!sample.buffering && !sample.ended) {
            val canSeek = lastSeek == null || now - requireNotNull(lastSeek) >= SEEK_INTERVAL_MILLIS
            val initialAlignment = alignOnReady
            alignOnReady = false
            if (beforeAudioEnd && initialAlignment && canSeek && abs(wallDrift) > ALIGN_MILLIS) {
                markSeek(now)
                return Decision(Action.SEEK, recovering, seekPosition = sample.mainPosition)
            }

            if (abs(wallDrift) > HARD_DRIFT_MILLIS && now >= settleUntil) {
                if (now - lastAudioMovement >= NOTICE_MILLIS) {
                    largeDriftSince = null
                } else if (audioAdvanced) {
                    if (largeDriftSince == null) largeDriftSince = now
                    if (beforeAudioEnd && canSeek && now - requireNotNull(largeDriftSince) >= LARGE_DRIFT_MILLIS) {
                        if (++driftSeeks > MAX_DRIFT_SEEKS) return Decision(Action.FAIL, recovering = true)
                        markSeek(now)
                        return Decision(Action.SEEK, recovering, seekPosition = sample.mainPosition)
                    }
                }
            } else {
                largeDriftSince = null
            }
            val multiplier = correctSpeed(now, wallDrift)
            return Decision(recovering = recovering, speedMultiplier = multiplier, aligned = !recovering && abs(wallDrift) <= HARD_DRIFT_MILLIS)
        }
        correctionMultiplier = 1f
        correctionActive = false
        largeDriftSince = null
        return Decision(recovering = recovering)
    }

    private fun correctSpeed(now: Long, wallDrift: Float): Float {
        if (abs(wallDrift) <= CORRECTION_STOP_MILLIS) {
            correctionActive = false
            correctionMultiplier = 1f
            lastCorrection = now
        } else {
            if (abs(wallDrift) >= CORRECTION_START_MILLIS) correctionActive = true
            if (correctionActive && (lastCorrection == null || now - requireNotNull(lastCorrection) >= CORRECTION_INTERVAL_MILLIS)) {
                val target = (1f - wallDrift / CORRECTION_MILLIS).coerceIn(0.95f, 1.05f)
                val stepped = target.coerceIn(correctionMultiplier - 0.01f, correctionMultiplier + 0.01f)
                correctionMultiplier = (stepped * 400).roundToInt() / 400f
                lastCorrection = now
            }
        }
        return correctionMultiplier
    }

    private fun markSeek(now: Long) {
        lastSeek = now
        lastAudioMovement = now
        healthySince = null
        ignoreNextPosition = true
        alignOnReady = false
        seekInFlight = true
        settleUntil = now + SETTLE_MILLIS
        largeDriftSince = null
        correctionActive = false
        correctionMultiplier = 1f
        lastCorrection = null
    }

    companion object {
        private const val END_TOLERANCE_MILLIS = 500L
        private const val ALIGN_MILLIS = 200L
        private const val CORRECTION_START_MILLIS = 60L
        private const val CORRECTION_STOP_MILLIS = 25L
        private const val CORRECTION_MILLIS = 4000f
        private const val CORRECTION_INTERVAL_MILLIS = 500L
        private const val SEEK_INTERVAL_MILLIS = 5000L
        private const val SEEK_DEBOUNCE_MILLIS = 120L
        private const val SETTLE_MILLIS = 1500L
        private const val HARD_DRIFT_MILLIS = 1500L
        private const val LARGE_DRIFT_MILLIS = 1000L
        private const val HEALTHY_DRIFT_MILLIS = 200L
        private const val MAX_DRIFT_SEEKS = 2
        private const val NOTICE_MILLIS = 1000L
        private const val MAIN_STALL_MILLIS = 1500L
        private const val HEALTHY_MILLIS = 2000L
        private const val STALL_MILLIS = 3000L
        private const val BUFFERING_MILLIS = 15000L
    }
}
