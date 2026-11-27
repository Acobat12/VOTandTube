package org.schabi.newpipe.vot

class VotOAuthCallbackGate(handled: Boolean = false) {
    var handled: Boolean = handled
        private set

    fun accept(): Boolean {
        if (handled) return false
        handled = true
        return true
    }

    fun reset() {
        handled = false
    }
}
