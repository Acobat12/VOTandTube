package org.schabi.newpipe.util.youtube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YoutubePlaybackProofTest {
    @Test
    fun realContinuousRenderedPlaybackIsRequiredAndConfirmsOnlyOnce() {
        val proof = YoutubePlaybackProof()
        val key = Any()
        val confirmations = (0L..7000L step 500).map { proof.sample(key, it, it, true, true, 1f) }
        assertEquals(1, confirmations.count { it })
        assertTrue(confirmations[10])
    }

    @Test
    fun prepareBufferPauseAndMissingDecodedMediaCannotConfirm() {
        for ((playing, rendered) in listOf(false to false, false to true, true to false)) {
            val proof = YoutubePlaybackProof()
            val key = Any()
            assertTrue((0L..10000L step 500).none { proof.sample(key, it, it, playing, rendered, 1f) })
        }
    }

    @Test
    fun aSeekCannotPretendThatMediaPlayed() {
        val proof = YoutubePlaybackProof()
        val key = Any()
        assertFalse(proof.sample(key, 0, 0, true, true, 1f))
        assertFalse(proof.sample(key, 500, 600000, true, true, 1f))
        for (now in 1000L..5000L step 500) assertFalse(proof.sample(key, now, 600000 + now - 500, true, true, 1f))
        assertTrue(proof.sample(key, 5500, 605000, true, true, 1f))
    }

    @Test
    fun pauseAndLongPollingGapsRestartTheProofWindow() {
        val proof = YoutubePlaybackProof()
        val key = Any()
        for (now in 0L..4000L step 500) assertFalse(proof.sample(key, now, now, true, true, 1f))
        assertFalse(proof.sample(key, 4500, 4000, false, true, 1f))
        for (now in 5000L..9000L step 500) assertFalse(proof.sample(key, now, now - 500, true, true, 1f))
        assertTrue(proof.sample(key, 9500, 9000, true, true, 1f))
    }

    @Test
    fun identityChangesDoNotCombineProofAcrossVideosAndSpeedIsRespected() {
        val proof = YoutubePlaybackProof()
        val first = Any()
        val second = Any()
        for (now in 0L..4500L step 500) assertFalse(proof.sample(first, now, now * 2, true, true, 2f))
        for (now in 5000L..9500L step 500) assertFalse(proof.sample(second, now, now * 2, true, true, 2f))
        assertTrue(proof.sample(second, 10000, 20000, true, true, 2f))
    }
}
