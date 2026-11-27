package org.schabi.newpipe.vot

class VotStatusNoticePolicy {
    private var lastGroup: VotStage? = null
    private var readyAnnounced = false
    private var visibleUntil: Long? = null

    fun update(state: VotUiState, nowMillis: Long): Boolean {
        if (state.stage == VotStage.IDLE) {
            reset()
            return false
        }
        if (state.stage == VotStage.REQUESTING && lastGroup != VotStage.REQUESTING) readyAnnounced = false
        val group = when (state.stage) {
            VotStage.CHECKING, VotStage.WAITING, VotStage.RETRYING -> VotStage.WAITING
            VotStage.CONNECTING, VotStage.DOWNLOADING -> VotStage.CONNECTING
            VotStage.AVAILABLE, VotStage.READY, VotStage.STARTING, VotStage.PLAYING, VotStage.MUTED -> VotStage.READY
            VotStage.LOADING_AUDIO -> if (readyAnnounced) VotStage.READY else VotStage.LOADING_AUDIO
            else -> state.stage
        }
        // Buffering, pausing and playback progress must not keep covering the video.
        if (group == VotStage.READY) {
            if (!readyAnnounced) reveal(nowMillis)
            readyAnnounced = true
        } else if (group != lastGroup) {
            reveal(nowMillis)
        }
        lastGroup = group
        return remainingMillis(nowMillis) > 0
    }

    fun reveal(nowMillis: Long) {
        visibleUntil = nowMillis + DURATION_MILLIS
    }

    fun remainingMillis(nowMillis: Long): Long = ((visibleUntil ?: nowMillis) - nowMillis).coerceAtLeast(0)

    fun dismiss() {
        visibleUntil = null
    }

    fun reset() {
        lastGroup = null
        readyAnnounced = false
        visibleUntil = null
    }

    companion object {
        const val DURATION_MILLIS = 3000L
    }
}
