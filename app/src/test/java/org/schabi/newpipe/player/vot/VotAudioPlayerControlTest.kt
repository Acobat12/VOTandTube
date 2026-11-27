package org.schabi.newpipe.player.vot

import com.google.android.exoplayer2.C
import com.google.android.exoplayer2.ExoPlayer
import com.google.android.exoplayer2.PlaybackParameters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyBoolean
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.schabi.newpipe.vot.VotPlaybackSynchronizer.Action
import org.schabi.newpipe.vot.VotPlaybackSynchronizer.Decision

class VotAudioPlayerControlTest {
    private val base = PlaybackParameters(1.5f, 1.1f)

    private fun audio(playing: Boolean = true): ExoPlayer = mock(ExoPlayer::class.java).also {
        `when`(it.playbackParameters).thenReturn(base)
        `when`(it.playWhenReady).thenReturn(playing)
        `when`(it.volume).thenReturn(1f)
    }

    @Test
    fun seekMutesStaleSpeechWithoutPulsingPlayIntentOrPreparingAgain() {
        val audio = audio()
        VotAudioPlayerControl.apply(audio, true, base, Decision(Action.SEEK, seekPosition = 12345), 1f)
        verify(audio, never()).setPlayWhenReady(anyBoolean())
        inOrder(audio).apply {
            verify(audio).setVolume(0f)
            verify(audio).seekTo(12345L)
        }
        verify(audio, never()).prepare()
        verify(audio, never()).stop()
        verify(audio, never()).release()
    }

    @Test
    fun speedCorrectionIsRelativeToVideoAndPreservesPitchAndVolume() {
        val audio = audio()
        VotAudioPlayerControl.apply(audio, true, base, Decision(speedMultiplier = 1.025f, aligned = true), 1f)
        val parameters = ArgumentCaptor.forClass(PlaybackParameters::class.java)
        verify(audio).setPlaybackParameters(parameters.capture())
        assertEquals(1.5375f, parameters.value.speed, 0.0001f)
        assertEquals(base.pitch, parameters.value.pitch, 0f)
        verify(audio, never()).setVolume(0f)
        verify(audio, never()).setPlayWhenReady(anyBoolean())
        verify(audio, never()).seekTo(org.mockito.ArgumentMatchers.anyLong())
    }

    @Test
    fun unchangedCorrectionDoesNotReconfigureAudioOnEveryEvent() {
        val audio = audio()
        repeat(20) { VotAudioPlayerControl.apply(audio, true, base, Decision(aligned = true), 1f) }
        verify(audio, never()).setPlaybackParameters(any())
        verify(audio, never()).setPlayWhenReady(anyBoolean())
    }

    @Test
    fun aUserPauseIsPropagatedAndSeekWhilePausedDoesNotResumeAudio() {
        val audio = audio()
        VotAudioPlayerControl.apply(audio, false, base, Decision(Action.SEEK, seekPosition = 9876), 1f)
        verify(audio).setPlayWhenReady(false)
        verify(audio).seekTo(9876L)
    }

    @Test
    fun readyTranslationResumesOnceWithoutChangingTheMainPlayersSpeed() {
        val audio = audio(playing = false)
        VotAudioPlayerControl.apply(audio, true, base, Decision(aligned = true), 0.6f)
        verify(audio).setPlayWhenReady(true)
        verify(audio).setVolume(0.6f)
        verify(audio, never()).setPlaybackParameters(any())
    }

    @Test
    fun startupAndRebufferThresholdsUsePlaybackSpeedAndKeepABackBuffer() {
        val load = VotAudioPlayerControl.loadControl()
        assertFalse(load.shouldStartPlayback(500000, 1f, false, C.TIME_UNSET))
        assertTrue(load.shouldStartPlayback(1000000, 1f, false, C.TIME_UNSET))
        assertFalse(load.shouldStartPlayback(1500000, 2f, false, C.TIME_UNSET))
        assertTrue(load.shouldStartPlayback(2000000, 2f, false, C.TIME_UNSET))
        assertFalse(load.shouldStartPlayback(3000000, 2f, true, C.TIME_UNSET))
        assertTrue(load.shouldStartPlayback(4000000, 2f, true, C.TIME_UNSET))
        assertEquals(10000000L, load.backBufferDurationUs)
    }
}
