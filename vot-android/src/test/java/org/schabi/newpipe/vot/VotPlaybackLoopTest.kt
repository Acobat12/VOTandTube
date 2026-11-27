package org.schabi.newpipe.vot

import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Test

class VotPlaybackLoopTest {
    @Test
    fun decoderStartupDelayMustNotCreateASeekLoopAtUserSpeeds() {
        for (speed in listOf(0.75f, 1f, 1.25f, 1.5f, 2f)) {
            val sync = VotPlaybackSynchronizer()
            var audioPosition = 0.0
            var multiplier = 1f
            var readyAt = 450L
            var play = false
            var seeks = 0
            var alignedFrames = 0
            for (now in 0L..45000L step 50) {
                if (play && now >= readyAt) audioPosition += 50 * speed * multiplier
                val mainPosition = (now * speed).toLong()
                val decision = sync.update(
                    VotPlaybackSynchronizer.Sample(
                        now, mainPosition, true, audioPosition.toLong(), play && now >= readyAt,
                        buffering = now < readyAt, mainSpeed = speed, audioDuration = 600000
                    )
                )
                multiplier = decision.speedMultiplier
                play = decision.action != VotPlaybackSynchronizer.Action.FAIL
                if (decision.action == VotPlaybackSynchronizer.Action.SEEK) {
                    seeks += 1
                    audioPosition = mainPosition.toDouble()
                    readyAt = now + 450
                }
                if (now >= 15000 && decision.aligned) alignedFrames += 1
            }
            assertTrue("speed=$speed repeated seeks=$seeks", seeks <= 1)
            assertTrue("speed=$speed never became continuously audible", alignedFrames > 550)
            assertTrue("speed=$speed drift=${audioPosition - 45000 * speed}", abs(audioPosition - 45000 * speed) < 100)
        }
    }
}
