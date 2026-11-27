package org.schabi.newpipe.vot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VotAudioMixPolicyTest {
    @Test
    fun defaultOriginalAndTranslationLevelsRemainUnchanged() {
        assertEquals(15, VotOptions().originalPercent)
        assertEquals(100, VotOptions().translationPercent)
    }

    @Test
    fun initialPreparationDoesNotDuckBeforeTranslationIsAudible() {
        val mix = VotAudioMixPolicy()
        for (now in 0L..30000L step 250) assertFalse(mix.update(now, false, true, true))
        assertTrue(mix.update(30250, true, true, true))
    }

    @Test
    fun briefSeeksAndBufferingCannotPumpTheOriginalVolume() {
        val mix = VotAudioMixPolicy()
        assertTrue(mix.update(0, true, true, true))
        for (now in 50L..2000L step 50) assertTrue(mix.update(now, false, true, true))
        assertTrue(mix.update(2050, true, true, true))
        for (now in 2100L..4000L step 50) assertTrue(mix.update(now, false, true, true))
        assertTrue(mix.update(4050, true, true, true))
    }

    @Test
    fun prolongedOutageRestoresOriginalUntilTranslationIsReallyAudibleAgain() {
        val mix = VotAudioMixPolicy()
        assertTrue(mix.update(0, true, true, true))
        assertTrue(mix.update(250, false, true, true))
        assertTrue(mix.update(2749, false, true, true))
        assertFalse(mix.update(2750, false, true, true))
        assertFalse(mix.update(30000, false, true, true))
        assertTrue(mix.update(30250, true, true, true))
    }

    @Test
    fun pauseAndResumeDoNotPretendThatAnAudioOutageHasElapsed() {
        val mix = VotAudioMixPolicy()
        assertTrue(mix.update(0, true, true, true))
        assertTrue(mix.update(30000, false, true, false))
        assertTrue(mix.update(30250, false, true, true))
        assertTrue(mix.update(30500, true, true, true))
    }

    @Test
    fun stopMuteAndNaturalEndImmediatelyReleaseDucking() {
        val mix = VotAudioMixPolicy()
        assertTrue(mix.update(0, true, true, true))
        assertFalse(mix.update(1, false, false, true))
        assertFalse(mix.update(2, false, true, true))
        assertTrue(mix.update(3, true, true, true))
        mix.reset()
        assertFalse(mix.update(4, false, true, true))
    }
}
