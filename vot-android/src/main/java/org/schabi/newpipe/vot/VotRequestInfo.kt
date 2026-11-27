package org.schabi.newpipe.vot

data class VotTranslationKey(
    val videoId: String,
    val source: String,
    val target: String,
    val lively: Boolean,
    val apiBaseUrl: String
) {
    fun canReuse(previous: VotTranslationKey, forceNew: Boolean): Boolean = !forceNew && this == previous
}

enum class VotAudioRoute { SERVER_URL }

data class VotRequestInfo(
    val useProxy: Boolean,
    val forceNew: Boolean,
    val fromMemory: Boolean = false,
    val count: Int = 0,
    val lastEvent: VotRequestEvent? = null,
    val audioRoute: VotAudioRoute? = null
) {
    fun observe(event: VotRequestEvent): VotRequestInfo = copy(
        count = count + if (event.phase == VotRequestPhase.STARTED) 1 else 0,
        lastEvent = event
    )

    fun withAudio(): VotRequestInfo = copy(audioRoute = VotAudioRoute.SERVER_URL)
}
