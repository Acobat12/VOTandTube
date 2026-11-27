package org.schabi.newpipe.vot

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VotOAuthCallbackGateTest {
    @Test
    fun repeatedWebViewEventsCannotRedeemTheSameCodeAgainEvenAfterFailure() {
        val gate = VotOAuthCallbackGate()
        assertTrue(gate.accept())
        assertFalse(gate.accept())
        assertFalse(gate.accept())
        assertTrue(gate.handled)
        gate.reset()
        assertTrue(gate.accept())
    }

    @Test
    fun recreationDoesNotReplayAPreviouslyRedeemedCallback() {
        val restored = VotOAuthCallbackGate(handled = true)
        assertFalse(restored.accept())
        assertTrue(VotOAuthCallbackGate().accept())
    }
}
