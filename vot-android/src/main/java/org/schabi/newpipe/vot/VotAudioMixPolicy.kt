package org.schabi.newpipe.vot

// Keep the original gain stable through brief decoder/seek gaps, not through a real outage.
class VotAudioMixPolicy {
    private var ducked = false
    private var unavailableSince: Long? = null

    fun reset() {
        ducked = false
        unavailableSince = null
    }

    fun update(nowMillis: Long, audible: Boolean, enabled: Boolean, mainPlaying: Boolean): Boolean {
        if (!enabled) {
            reset()
        } else if (audible) {
            ducked = true
            unavailableSince = null
        } else if (!mainPlaying) {
            unavailableSince = null
        } else {
            if (unavailableSince == null) unavailableSince = nowMillis
            if (nowMillis - requireNotNull(unavailableSince) >= UNAVAILABLE_MILLIS) ducked = false
        }
        return ducked
    }

    companion object {
        const val UNAVAILABLE_MILLIS = 2500L
    }
}
