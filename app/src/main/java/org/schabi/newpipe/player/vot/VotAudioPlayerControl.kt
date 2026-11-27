package org.schabi.newpipe.player.vot

import com.google.android.exoplayer2.DefaultLoadControl
import com.google.android.exoplayer2.ExoPlayer
import com.google.android.exoplayer2.PlaybackParameters
import org.schabi.newpipe.vot.VotPlaybackSynchronizer

internal object VotAudioPlayerControl {
    fun loadControl(): DefaultLoadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(10000, 30000, 1000, 2000)
        .setBackBuffer(10000, false)
        .setPrioritizeTimeOverSizeThresholds(true)
        .build()

    fun apply(
        audio: ExoPlayer,
        mainPlaying: Boolean,
        base: PlaybackParameters,
        decision: VotPlaybackSynchronizer.Decision,
        volume: Float
    ): PlaybackParameters {
        val parameters = PlaybackParameters((base.speed * decision.speedMultiplier).coerceIn(0.1f, 8f), base.pitch)
        if (audio.playbackParameters != parameters) audio.playbackParameters = parameters
        val gain = if (decision.aligned) volume else 0f
        if (audio.volume != gain) audio.volume = gain
        // Seeking buffers internally. Never pulse the play intent during clock corrections.
        if (audio.playWhenReady != mainPlaying) audio.playWhenReady = mainPlaying
        if (decision.action == VotPlaybackSynchronizer.Action.SEEK) audio.seekTo(requireNotNull(decision.seekPosition))
        return parameters
    }
}
