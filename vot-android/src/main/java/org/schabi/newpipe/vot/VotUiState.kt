package org.schabi.newpipe.vot

enum class VotStage {
    IDLE,
    REQUESTING,
    CONNECTING,
    DOWNLOADING,
    UPLOADING,
    CHECKING,
    WAITING,
    RETRYING,
    LOADING_AUDIO,
    RECOVERING_AUDIO,
    AVAILABLE,
    READY,
    STARTING,
    PLAYING,
    MUTED,
    ENDED,
    ERROR
}

data class VotUiState(
    val stage: VotStage = VotStage.IDLE,
    val remainingSeconds: Int = -1,
    val completed: Long = 0,
    val total: Long = -1,
    val detail: String = "",
    val sourceLanguage: String = "",
    val targetLanguage: String = "",
    val lively: Boolean = false,
    val retryAfterSeconds: Int = 0,
    val requestInfo: VotRequestInfo? = null
) {
    val busy: Boolean
        get() = stage in setOf(
            VotStage.REQUESTING,
            VotStage.CONNECTING,
            VotStage.DOWNLOADING,
            VotStage.UPLOADING,
            VotStage.CHECKING,
            VotStage.WAITING,
            VotStage.RETRYING,
            VotStage.LOADING_AUDIO,
            VotStage.RECOVERING_AUDIO,
            VotStage.STARTING
        )

    val active: Boolean
        get() = stage != VotStage.IDLE && stage != VotStage.ERROR && stage != VotStage.AVAILABLE

    companion object {
        fun playbackStage(
            buffering: Boolean,
            ended: Boolean,
            mainPlaying: Boolean,
            audioPlaying: Boolean,
            muted: Boolean
        ): VotStage = when {
            ended -> VotStage.ENDED
            buffering -> VotStage.LOADING_AUDIO
            !mainPlaying -> VotStage.READY
            !audioPlaying -> VotStage.STARTING
            muted -> VotStage.MUTED
            else -> VotStage.PLAYING
        }
    }
}
