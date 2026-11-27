package org.schabi.newpipe.vot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.vot.VotPlaybackSynchronizer.Action
import org.schabi.newpipe.vot.VotPlaybackSynchronizer.Sample

class VotPlaybackSynchronizerTest {
    private fun sample(
        now: Long,
        audio: Long = now + 1000,
        main: Long = now + 1000,
        playing: Boolean = true,
        audioPlaying: Boolean = true,
        buffering: Boolean = false,
        ended: Boolean = false,
        duration: Long = 60000,
        speed: Float = 1f,
        loadingBytes: Long = 0
    ) = Sample(now, main, playing, audio, audioPlaying, buffering, ended, duration, speed, loadingBytes)

    @Test
    fun advancingAudioNeedsNoRecoveryAtDifferentSpeeds() {
        for (speed in listOf(0.25, 1.0, 2.0)) {
            val sync = VotPlaybackSynchronizer()
            for (now in 0L..20000L step 250) {
                val position = 1000 + (now * speed).toLong()
                val decision = sync.update(sample(now, audio = position, main = position))
                assertEquals(Action.NONE, decision.action)
                assertFalse(decision.recovering)
            }
        }
    }

    @Test
    fun frozenReadyAudioIsDetectedEvenWhenIsPlayingRemainsTrue() {
        val sync = VotPlaybackSynchronizer()
        for (now in 0L..2750L step 250) {
            val decision = sync.update(sample(now, audio = 1000))
            assertEquals(Action.NONE, decision.action)
            assertEquals(now >= 1000, decision.recovering)
        }
        assertEquals(Action.SEEK, sync.update(sample(3000, audio = 1000)).action)
    }

    @Test
    fun stoppedAudioIsRecoveredWithoutManualVideoSeek() {
        val sync = VotPlaybackSynchronizer()
        for (now in 0L..2750L step 250) sync.update(sample(now, audio = 1000, audioPlaying = false))
        val decision = sync.update(sample(3000, audio = 1000, audioPlaying = false))
        assertEquals(Action.SEEK, decision.action)
        assertTrue(decision.recovering)
    }

    @Test
    fun seekPositionJumpIsNotMistakenForSuccessfulRecovery() {
        val sync = VotPlaybackSynchronizer()
        val actions = mutableListOf<Action>()
        for (now in 0L..9000L step 250) {
            val audio = when {
                now <= 3000 -> 1000L
                now <= 6000 -> 4000L
                else -> 7000L
            }
            val decision = sync.update(sample(now, audio = audio))
            if (decision.action != Action.NONE) actions += decision.action
        }
        assertEquals(listOf(Action.SEEK, Action.RESTART, Action.FAIL), actions)
    }

    @Test
    fun bufferingDoesNotCauseRepeatedDriftSeeks() {
        val sync = VotPlaybackSynchronizer()
        for (now in 0L..14750L step 250) {
            val decision = sync.update(sample(now, audio = 1000, audioPlaying = false, buffering = true))
            assertEquals(Action.NONE, decision.action)
            assertFalse(decision.recovering)
        }
        assertEquals(Action.SEEK, sync.update(sample(15000, audio = 1000, audioPlaying = false, buffering = true)).action)
        for (now in 15250L..29750L step 250) {
            assertEquals(Action.NONE, sync.update(sample(now, audio = 16000, audioPlaying = false, buffering = true)).action)
        }
        assertEquals(Action.RESTART, sync.update(sample(30000, audio = 16000, audioPlaying = false, buffering = true)).action)
    }

    @Test
    fun readyAfterSlowLoadingAlignsBeforeAudioStarts() {
        val sync = VotPlaybackSynchronizer()
        for (now in 0L..14750L step 250) sync.update(sample(now, audio = 1000, audioPlaying = false, buffering = true))
        val ready = sync.update(sample(15000, audio = 1000, audioPlaying = false))
        assertEquals(Action.SEEK, ready.action)
        assertFalse(ready.aligned)
        assertEquals(Action.NONE, sync.update(sample(15250, audio = 16000)).action)
    }

    @Test
    fun latestUserSeekIsCoalescedWhileBufferingOrPaused() {
        val sync = VotPlaybackSynchronizer()
        sync.update(sample(0, buffering = true))
        for (now in listOf(250L, 500L)) {
            val decision = sync.update(sample(now, main = 30000, playing = false, buffering = true), explicitSeek = true)
            assertEquals(Action.NONE, decision.action)
            assertFalse(decision.recovering)
        }
        val seek = sync.update(sample(750, audio = 1000, main = 30000, playing = false, buffering = true))
        assertEquals(Action.SEEK, seek.action)
        assertEquals(30000L, seek.seekPosition)
        assertEquals(Action.NONE, sync.update(sample(1000, audio = 30000, main = 30000, playing = false, buffering = true)).action)
    }

    @Test
    fun pausedVideoNeverTriggersRecovery() {
        val sync = VotPlaybackSynchronizer()
        for (now in 0L..30000L step 250) {
            val decision = sync.update(sample(now, audio = 1000, main = 1000, playing = false, audioPlaying = false))
            assertEquals(Action.NONE, decision.action)
            assertFalse(decision.recovering)
        }
    }

    @Test
    fun nonAdvancingVideoNeverRestartsAudioEvenWithPlayingFlag() {
        val sync = VotPlaybackSynchronizer()
        for (now in 0L..30000L step 250) {
            assertEquals(Action.NONE, sync.update(sample(now, audio = 1000, main = 1000)).action)
        }
    }

    @Test
    fun shorterTranslationEndingNaturallyIsNotRestartedForever() {
        val sync = VotPlaybackSynchronizer()
        for (now in 0L..30000L step 250) {
            val decision = sync.update(sample(now, audio = 1000, audioPlaying = false, ended = true, duration = 1000))
            assertEquals(Action.NONE, decision.action)
            assertFalse(decision.recovering)
        }
        assertEquals(Action.NONE, sync.update(sample(30250, main = 0, ended = true, duration = 1000), explicitSeek = true).action)
        assertEquals(Action.SEEK, sync.update(sample(30400, main = 0, ended = true, duration = 1000)).action)
    }

    @Test
    fun prematureEndBeforeAudioDurationIsRecovered() {
        val sync = VotPlaybackSynchronizer()
        for (now in 0L..2750L step 250) sync.update(sample(now, audio = 1000, audioPlaying = false, ended = true))
        assertEquals(Action.SEEK, sync.update(sample(3000, audio = 1000, audioPlaying = false, ended = true)).action)
    }

    @Test
    fun unknownDurationEndIsNotRetriedForever() {
        val sync = VotPlaybackSynchronizer()
        for (now in 0L..30000L step 250) {
            assertEquals(Action.NONE, sync.update(sample(now, audio = 1000, ended = true, duration = -1)).action)
        }
    }

    @Test
    fun moderateDriftNeverCausesASeekAndLargeDriftMustPersist() {
        val sync = VotPlaybackSynchronizer()
        assertEquals(Action.NONE, sync.update(sample(0, main = 0, audio = 0)).action)
        for (now in 250L..4000L step 250) {
            assertEquals(Action.NONE, sync.update(sample(now, audio = now + 250)).action)
        }
        for (now in 4250L..5000L step 250) {
            assertEquals(Action.NONE, sync.update(sample(now, audio = now + 250, main = now + 6000)).action)
        }
        assertEquals(Action.SEEK, sync.update(sample(5250, audio = 5500, main = 11250)).action)
        assertEquals(Action.NONE, sync.update(sample(5500, audio = 11250, main = 11500, buffering = true)).action)
        assertEquals(Action.NONE, sync.update(sample(5750, audio = 11500, main = 11750)).action)
    }

    @Test
    fun stableRecoveryResetsBudgetForALaterIndependentStall() {
        val sync = VotPlaybackSynchronizer()
        for (now in 0L..2750L step 250) sync.update(sample(now, audio = 1000))
        assertEquals(Action.SEEK, sync.update(sample(3000, audio = 1000)).action)
        for (now in 3250L..6000L step 250) assertEquals(Action.NONE, sync.update(sample(now)).action)
        for (now in 6250L..8750L step 250) sync.update(sample(now, audio = 7000))
        assertEquals(Action.SEEK, sync.update(sample(9000, audio = 7000)).action)
    }

    @Test
    fun videoChangeResetsObservationsAndRecoveryBudget() {
        val sync = VotPlaybackSynchronizer()
        for (now in 0L..2750L step 250) sync.update(sample(now, audio = 1000))
        assertEquals(Action.SEEK, sync.update(sample(3000, audio = 1000)).action)
        sync.reset()
        // A newly ready track must align before it starts, not wait for audible movement.
        assertEquals(Action.SEEK, sync.update(sample(3250, audio = 0)).action)
        for (now in 3500L..6000L step 250) assertEquals(Action.NONE, sync.update(sample(now, audio = 0)).action)
        assertEquals(Action.SEEK, sync.update(sample(6250, audio = 0)).action)
    }

    @Test
    fun firstReadyFrameIsAlignedBeforeStaleSpeechCanPlay() {
        val decision = VotPlaybackSynchronizer().update(sample(0, main = 30000, audio = 0, audioPlaying = false))
        assertEquals(Action.SEEK, decision.action)
        assertFalse(decision.aligned)
    }

    @Test
    fun pauseResumeRealignsEvenIfAudioHasNotStartedAdvancing() {
        val sync = VotPlaybackSynchronizer()
        sync.update(sample(0))
        assertFalse(sync.update(sample(250, main = 1250, audio = 1250, playing = false, audioPlaying = false)).aligned)
        val resumed = sync.update(sample(500, main = 7000, audio = 1250, audioPlaying = false))
        assertEquals(Action.SEEK, resumed.action)
        assertFalse(resumed.aligned)
    }

    @Test
    fun smallLagAndLeadChangeSpeedInOppositeDirectionsWithoutSeeking() {
        for (drift in listOf(-300L, 300L)) {
            val sync = VotPlaybackSynchronizer()
            sync.update(sample(0))
            val decision = sync.update(sample(500, audio = 1500 + drift))
            assertEquals(Action.NONE, decision.action)
            assertTrue(decision.aligned)
            assertTrue(if (drift < 0) decision.speedMultiplier > 1f else decision.speedMultiplier < 1f)
            assertTrue(decision.speedMultiplier in 0.95f..1.05f)
        }
    }

    @Test
    fun softCorrectionConvergesForBothDirectionsAndUserSpeedsWithoutRepeatedSeeks() {
        for (speed in listOf(0.5f, 1f, 2f)) {
            for (initialDrift in listOf(-300f, 300f)) {
                val sync = VotPlaybackSynchronizer()
                sync.update(sample(0))
                var main = 1000f
                var audio = main + initialDrift
                var multiplier = 1f
                for (now in 250L..30000L step 250) {
                    main += 250 * speed
                    audio += 250 * speed * multiplier
                    val decision = sync.update(sample(now, main = main.toLong(), audio = audio.toLong(), speed = speed))
                    assertEquals(Action.NONE, decision.action)
                    multiplier = decision.speedMultiplier
                }
                assertTrue("speed=$speed drift=${audio - main}", kotlin.math.abs(audio - main) <= 30 * speed)
                assertEquals(1f, multiplier, 0f)
            }
        }
    }

    @Test
    fun speedCorrectionReturnsToUserSpeedOnPause() {
        val sync = VotPlaybackSynchronizer()
        sync.update(sample(0))
        assertTrue(sync.update(sample(500, audio = 1250)).speedMultiplier > 1f)
        val paused = sync.update(sample(750, audio = 1250, playing = false))
        assertEquals(1f, paused.speedMultiplier, 0f)
        assertFalse(paused.aligned)
    }

    @Test
    fun loadingAndLargeUncorrectedDriftCannotBeAudible() {
        val sync = VotPlaybackSynchronizer()
        assertFalse(sync.update(sample(0, buffering = true)).aligned)
        val seek = sync.update(sample(250, audio = 0))
        assertEquals(Action.SEEK, seek.action)
        assertFalse(seek.aligned)
        val settling = sync.update(sample(500, audio = 10, main = 9000))
        assertEquals(Action.NONE, settling.action)
        assertFalse(settling.aligned)
        assertTrue(sync.update(sample(750)).aligned)
    }

    @Test
    fun frameIndexLoadingWithRealBytesIsNotMistakenForAStall() {
        val sync = VotPlaybackSynchronizer()
        for (now in 0L..60000L step 250) {
            val decision = sync.update(sample(now, audio = 0, audioPlaying = false, buffering = true, loadingBytes = now * 100))
            assertEquals(Action.NONE, decision.action)
        }
        for (now in 60250L..74750L step 250) {
            assertEquals(Action.NONE, sync.update(sample(now, audio = 0, audioPlaying = false, buffering = true, loadingBytes = 6000000)).action)
        }
        assertEquals(Action.SEEK, sync.update(sample(75000, audio = 0, audioPlaying = false, buffering = true, loadingBytes = 6000000)).action)
    }

    @Test
    fun repeatedSameTimePlayerEventsDoNotOscillateSpeedOrSeek() {
        val sync = VotPlaybackSynchronizer()
        sync.update(sample(0))
        val first = sync.update(sample(250, audio = 1500))
        repeat(20) {
            val repeated = sync.update(sample(250, audio = 1500))
            assertEquals(Action.NONE, repeated.action)
            assertEquals(first.speedMultiplier, repeated.speedMultiplier, 0f)
        }
    }

    @Test
    fun lastSpokenFramesAreNotMutedJustBecauseAudioIsNearItsEnd() {
        val sync = VotPlaybackSynchronizer()
        val last = sync.update(sample(0, main = 59500, audio = 59500, duration = 60000))
        assertEquals(Action.NONE, last.action)
        assertTrue(last.aligned)
    }

    @Test
    fun deadbandAndHysteresisDoNotContinuouslyChangeSpeedForTimestampNoise() {
        val sync = VotPlaybackSynchronizer()
        sync.update(sample(0))
        for (now in 250L..5000L step 250) {
            val decision = sync.update(sample(now, audio = now + 1000 + if (now % 500 == 0L) 45 else -45))
            assertEquals(1f, decision.speedMultiplier, 0f)
            assertTrue(decision.aligned)
        }
        assertTrue(sync.update(sample(5500, audio = 6300)).speedMultiplier > 1f)
        val hold = sync.update(sample(5550, audio = 6325))
        assertTrue(hold.speedMultiplier > 1f)
        assertEquals(hold.speedMultiplier, sync.update(sample(5575, audio = 6350)).speedMultiplier, 0f)
        assertEquals(1f, sync.update(sample(6000, audio = 6980)).speedMultiplier, 0f)
        assertEquals(1f, sync.update(sample(6500, audio = 7540)).speedMultiplier, 0f)
    }

    @Test
    fun automaticSeeksAreBoundedWhenTheAudioClockCannotEverAlign() {
        val sync = VotPlaybackSynchronizer()
        sync.update(sample(0))
        val actions = mutableListOf<Action>()
        for (now in 250L..20000L step 250) {
            val decision = sync.update(sample(now, main = now + 10000, audio = now + 1000))
            if (decision.action != Action.NONE) actions += decision.action
            if (decision.action == Action.FAIL) break
        }
        assertEquals(listOf(Action.SEEK, Action.SEEK, Action.FAIL), actions)
    }
}
