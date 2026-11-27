package org.schabi.newpipe.vot

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.vot.VotPlaybackSynchronizer.Action
import org.schabi.newpipe.vot.VotPlaybackSynchronizer.Decision
import org.schabi.newpipe.vot.VotPlaybackSynchronizer.Sample

class VotPlaybackTimelineTest {
    private class Timeline(var speed: Float = 1.5f, val events: Int = 1, val clockError: Double = 1.0) {
        val sync = VotPlaybackSynchronizer()
        val mix = VotAudioMixPolicy()
        var now = 0L
        var main = 10000.0
        var audio = main
        var playing = true
        var blocked = false
        var receivingBytes = false
        var seekDelay = 450L
        var readyAt = seekDelay
        var playWhenReady = false
        var audioSpeed = speed
        var bytes = 0L
        var audible = false
        var ducked = false
        var last = Decision()
        var playChanges = 0
        val seeks = mutableListOf<Long>()
        val actions = mutableListOf<Action>()

        fun observe(explicitSeek: Boolean = false) {
            val buffering = blocked || now < readyAt
            val rendering = playWhenReady && !buffering
            last = sync.update(Sample(now, main.toLong(), playing, audio.toLong(), rendering, buffering, audioDuration = 7200000, mainSpeed = speed, loadingBytes = bytes), explicitSeek)
            if (last.action != Action.NONE) actions += last.action
            assertTrue("Unexpected recovery at $now: ${last.action}", last.action != Action.RESTART && last.action != Action.FAIL)
            audioSpeed = speed * last.speedMultiplier
            if (playWhenReady != playing) playChanges += 1
            playWhenReady = playing
            if (last.action == Action.SEEK) {
                val target = requireNotNull(last.seekPosition)
                seeks += target
                audio = target.toDouble()
                readyAt = now + seekDelay
            }
            audible = !blocked && now >= readyAt && playing && last.aligned
            ducked = mix.update(now, audible, true, playing)
        }

        fun step() {
            now += 50
            if (playing) main += 50 * speed
            if (playWhenReady && !blocked && now >= readyAt) audio += 50 * audioSpeed * clockError
            if (receivingBytes) bytes += 8192
            repeat(events) { observe() }
        }

        fun runFor(millis: Long) {
            repeat((millis / 50).toInt()) { step() }
        }

        fun seek(position: Long) {
            main = position.toDouble()
            observe(explicitSeek = true)
        }

        fun assertTracking() {
            assertTrue("Not audible at $now drift=${audio - main}", audible)
            assertTrue("speed=$speed drift=${audio - main}", abs(audio - main) / speed < 80)
            assertTrue(ducked)
        }
    }

    @Test
    fun everyRequestedSpeedConvergesWithoutRepeatingTheStartingCycle() {
        for (speed in listOf(0.75f, 1f, 1.25f, 1.5f, 2f)) {
            val timeline = Timeline(speed)
            timeline.runFor(45000)
            timeline.assertTracking()
            assertEquals(1, timeline.seeks.size)
            assertEquals(1, timeline.playChanges)
            repeat(100) {
                timeline.step()
                assertTrue(timeline.audible)
                assertTrue(timeline.ducked)
            }
        }
    }

    @Test
    fun speedChangesDoNotSeekOrDropAudibleWords() {
        val timeline = Timeline()
        timeline.runFor(45000)
        val initialSeeks = timeline.seeks.size
        for (speed in listOf(2f, 0.75f, 1.25f, 1.5f, 1f)) {
            timeline.speed = speed
            timeline.observe()
            repeat(600) {
                val position = timeline.audio
                timeline.step()
                assertTrue(timeline.audible)
                assertTrue(timeline.audio >= position)
                assertTrue(timeline.audio - position <= 106)
            }
            timeline.assertTracking()
        }
        assertEquals(initialSeeks, timeline.seeks.size)
        assertEquals(1, timeline.playChanges)
    }

    @Test
    fun manualAndSponsorBlockSeeksUseTheSameLatestPositionMechanism() {
        val timeline = Timeline(2f)
        timeline.runFor(45000)
        for (position in listOf(180000L, 60000L, 240000L)) {
            val count = timeline.seeks.size
            timeline.seek(position)
            assertFalse(timeline.audible)
            timeline.runFor(45000)
            assertEquals(count + 1, timeline.seeks.size)
            timeline.assertTracking()
        }
        assertEquals(1, timeline.playChanges)
    }

    @Test
    fun rapidScrubbingDiscardsSupersededTargets() {
        val timeline = Timeline(1.25f)
        timeline.runFor(45000)
        val count = timeline.seeks.size
        for (position in listOf(50000L, 200000L, 90000L, 300000L)) {
            timeline.seek(position)
            timeline.step()
            assertEquals(count, timeline.seeks.size)
        }
        timeline.runFor(500)
        assertEquals(count + 1, timeline.seeks.size)
        assertTrue(timeline.seeks.last() in 300000L..300500L)
        timeline.runFor(45000)
        timeline.assertTracking()
    }

    @Test
    fun pausedSeekingDoesNotResumeUntilTheUserResumes() {
        val timeline = Timeline(0.75f)
        timeline.runFor(45000)
        timeline.playing = false
        timeline.observe()
        timeline.seek(150000)
        timeline.runFor(5000)
        assertFalse(timeline.playWhenReady)
        assertFalse(timeline.audible)
        assertEquals(150000L, timeline.seeks.last())
        timeline.playing = true
        timeline.observe()
        timeline.runFor(45000)
        timeline.assertTracking()
        assertEquals(3, timeline.playChanges)
    }

    @Test
    fun slowPreparationWithIncomingBytesIsNotRestarted() {
        val timeline = Timeline(2f)
        timeline.blocked = true
        timeline.receivingBytes = true
        timeline.runFor(60000)
        assertTrue(timeline.seeks.isEmpty())
        assertFalse(timeline.ducked)
        timeline.blocked = false
        timeline.runFor(45000)
        timeline.assertTracking()
        assertEquals(1, timeline.seeks.size)
    }

    @Test
    fun aBriefRebufferDoesNotSeekOrRestoreFullOriginalVolume() {
        val timeline = Timeline()
        timeline.runFor(45000)
        val seeks = timeline.seeks.size
        timeline.blocked = true
        timeline.receivingBytes = true
        timeline.runFor(650)
        assertTrue(timeline.ducked)
        timeline.blocked = false
        timeline.runFor(45000)
        timeline.assertTracking()
        assertEquals(seeks, timeline.seeks.size)
    }

    @Test
    fun longRebufferRestoresOriginalAndRealignsOnceWithoutRestart() {
        val timeline = Timeline()
        timeline.runFor(45000)
        val seeks = timeline.seeks.size
        timeline.blocked = true
        timeline.receivingBytes = true
        timeline.runFor(20000)
        assertFalse(timeline.ducked)
        assertEquals(seeks, timeline.seeks.size)
        timeline.blocked = false
        timeline.runFor(45000)
        timeline.assertTracking()
        assertEquals(seeks + 1, timeline.seeks.size)
    }

    @Test
    fun duplicateAsynchronousPlayerEventsCannotStartCompetingCorrections() {
        val timeline = Timeline(1.5f, events = 10)
        timeline.runFor(45000)
        timeline.assertTracking()
        timeline.seek(300000)
        timeline.runFor(45000)
        timeline.assertTracking()
        assertEquals(2, timeline.seeks.size)
        assertEquals(1, timeline.playChanges)
    }

    @Test
    fun thirtyMinutesOfClockDriftUsesContinuousSpeechNotPeriodicSeeks() {
        val timeline = Timeline(2f, events = 5, clockError = 1.001)
        timeline.runFor(45000)
        val initialSeeks = timeline.seeks.size
        repeat(36000) {
            timeline.step()
            assertTrue(timeline.audible)
            assertTrue(timeline.ducked)
        }
        timeline.assertTracking()
        assertEquals(initialSeeks, timeline.seeks.size)
    }
}
