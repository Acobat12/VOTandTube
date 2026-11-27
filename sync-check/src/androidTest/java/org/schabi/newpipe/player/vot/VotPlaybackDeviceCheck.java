package org.schabi.newpipe.player.vot;

import android.app.Instrumentation;
import android.content.Context;
import android.os.SystemClock;

import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.ExoPlayer;
import com.google.android.exoplayer2.MediaItem;
import com.google.android.exoplayer2.PlaybackException;
import com.google.android.exoplayer2.PlaybackParameters;
import com.google.android.exoplayer2.Player;
import com.google.android.exoplayer2.SeekParameters;
import com.google.android.exoplayer2.audio.AudioAttributes;

import org.json.JSONArray;
import org.json.JSONObject;
import org.schabi.newpipe.player.sponsorblock.SponsorBlockSegment;
import org.schabi.newpipe.player.sponsorblock.SponsorBlockSegments;
import org.schabi.newpipe.vot.VotAudioMixPolicy;
import org.schabi.newpipe.vot.VotPlaybackSynchronizer;

import java.io.File;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/** Real Android clocks in an isolated app, silent local PCM, no account access. */
public final class VotPlaybackDeviceCheck {
    private final Instrumentation instrumentation;
    private final Context context;
    private final AtomicReference<Throwable> failure = new AtomicReference<>();
    private final JSONArray metrics = new JSONArray();

    public VotPlaybackDeviceCheck(final Instrumentation instrumentation) {
        this.instrumentation = instrumentation;
        context = instrumentation.getTargetContext();
    }

    public String run() throws Exception {
        final File fixture = File.createTempFile("vot-sync-check-", ".wav", context.getCacheDir());
        try {
            writeSilentWave(fixture);
            for (final float speed : new float[]{0.75f, 1f, 1.25f, 1.5f, 2f}) {
                withPair(fixture, speed, pair -> {
                    sampleFor(pair, 10000);
                    verifyTracking(pair, "startup-" + speed);
                    require(pair.seeks <= 1, "Repeated startup seeks: " + pair.seeks);
                });
            }
            withPair(fixture, 1.5f, pair -> {
                sampleFor(pair, 10000);
                onMain(() -> pair.main.seekTo(30000));
                sampleFor(pair, 10000);
                verifyTracking(pair, "manual-forward");
                onMain(() -> pair.main.seekTo(5000));
                sampleFor(pair, 10000);
                verifyTracking(pair, "manual-backward");
                final int beforeRapid = pair.seeks;
                for (final long target : new long[]{20000, 50000, 25000}) {
                    onMain(() -> pair.main.seekTo(target));
                    SystemClock.sleep(40);
                }
                sampleFor(pair, 10000);
                verifyTracking(pair, "rapid-seeks");
                require(pair.seeks - beforeRapid <= 1, "Superseded seek targets were executed");
                onMain(pair.main::pause);
                sampleFor(pair, 750);
                onMain(() -> require(!pair.audio.getPlayWhenReady(), "Translation ignored pause"));
                onMain(pair.main::play);
                sampleFor(pair, 5000);
                verifyTracking(pair, "resume");
                onMain(() -> {
                    final long position = pair.main.getCurrentPosition();
                    final SponsorBlockSegment segment = new SponsorBlockSegment(position - 50,
                            position + 8000);
                    final Long target = SponsorBlockSegments.INSTANCE.skipTarget(
                            Collections.singletonList(segment), position, pair.main.getDuration());
                    require(target != null, "SponsorBlock target missing");
                    pair.main.seekTo(target);
                });
                sampleFor(pair, 10000);
                verifyTracking(pair, "sponsorblock-boundary");
                for (final float speed : new float[]{2f, 0.75f, 1.25f}) {
                    final int beforeSpeed = pair.seeks;
                    onMain(() -> pair.main.setPlaybackParameters(
                            new PlaybackParameters(speed, 1f)));
                    sampleFor(pair, 6000);
                    verifyTracking(pair, "speed-change-" + speed);
                    require(pair.seeks == beforeSpeed, "Speed change caused a position seek");
                }
            });
            return metrics.toString();
        } finally {
            require(fixture.delete() || !fixture.exists(), "Could not remove generated fixture");
        }
    }

    private final class Pair {
        private final ExoPlayer main;
        private final ExoPlayer audio;
        private final AtomicLong bytes;
        private final VotPlaybackSynchronizer sync = new VotPlaybackSynchronizer();
        private final VotAudioMixPolicy mix = new VotAudioMixPolicy();
        private boolean pendingSeek;
        private boolean updating;
        private boolean active = true;
        private int seeks;
        private boolean audible;
        private float drift;

        private Pair(final ExoPlayer main, final ExoPlayer audio, final AtomicLong bytes) {
            this.main = main;
            this.audio = audio;
            this.bytes = bytes;
        }

        private void sample() {
            if (!active || updating || failure.get() != null) {
                return;
            }
            updating = true;
            try {
                final long now = SystemClock.elapsedRealtime();
                final PlaybackParameters base = main.getPlaybackParameters();
                final var sample = new VotPlaybackSynchronizer.Sample(now,
                        main.getCurrentPosition(), main.isPlaying(), audio.getCurrentPosition(),
                        audio.isPlaying(), audio.getPlaybackState() == Player.STATE_BUFFERING
                                || audio.getPlaybackState() == Player.STATE_IDLE,
                        audio.getPlaybackState() == Player.STATE_ENDED, audio.getDuration(),
                        base.speed, bytes.get());
                final var decision = sync.update(sample, pendingSeek);
                pendingSeek = false;
                require(decision.getAction() != VotPlaybackSynchronizer.Action.FAIL,
                        "Recovery exhausted");
                require(decision.getAction() != VotPlaybackSynchronizer.Action.RESTART,
                        "Actual audio sink requested a restart");
                if (decision.getAction() == VotPlaybackSynchronizer.Action.SEEK) {
                    seeks++;
                }
                VotAudioPlayerControl.INSTANCE.apply(audio, main.isPlaying(), base, decision, 1f);
                audible = main.isPlaying() && audio.isPlaying() && decision.getAligned();
                main.setVolume(mix.update(now, audible, true, main.isPlaying()) ? 0.15f : 1f);
                drift = (audio.getCurrentPosition() - main.getCurrentPosition()) / base.speed;
            } catch (final Throwable error) {
                failure.compareAndSet(null, error);
            } finally {
                updating = false;
            }
        }
    }

    private void withPair(final File fixture, final float speed,
                          final Check check) throws Exception {
        final AtomicReference<Pair> holder = new AtomicReference<>();
        onMain(() -> {
            final ExoPlayer main = new ExoPlayer.Builder(context).build();
            final AtomicLong bytes = new AtomicLong();
            final ExoPlayer audio = new ExoPlayer.Builder(context)
                    .setMediaSourceFactory(VotAudioMediaSource.INSTANCE.factory(context, bytes))
                    .setLoadControl(VotAudioPlayerControl.INSTANCE.loadControl()).build();
            audio.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(), false);
            final Pair pair = new Pair(main, audio, bytes);
            holder.set(pair);
            final Player.Listener listener = new Player.Listener() {
                @Override
                public void onEvents(final Player player, final Player.Events events) {
                    pair.sample();
                }

                @Override
                public void onPlayerError(final PlaybackException error) {
                    if (pair.active) {
                        failure.compareAndSet(null, new IllegalStateException(
                                "Audio error: " + error.getErrorCodeName()));
                    }
                }
            };
            main.addListener(listener);
            main.addListener(new Player.Listener() {
                @Override
                public void onPositionDiscontinuity(final Player.PositionInfo oldPosition,
                                                   final Player.PositionInfo newPosition,
                                                   final int reason) {
                    pair.pendingSeek = true;
                    pair.sample();
                }
            });
            audio.addListener(listener);
            for (final ExoPlayer player : new ExoPlayer[]{main, audio}) {
                player.setSeekParameters(SeekParameters.EXACT);
                player.setSkipSilenceEnabled(false);
                player.setPlaybackParameters(new PlaybackParameters(speed, 1f));
                player.setMediaItem(MediaItem.fromUri(fixture.toURI().toString()));
                player.prepare();
            }
            main.play();
            pair.sample();
        });
        final Pair pair = holder.get();
        try {
            check.run(pair);
            checkFailure();
        } finally {
            onMain(() -> {
                pair.active = false;
                pair.audio.release();
                pair.main.release();
            });
        }
    }

    private void sampleFor(final Pair pair, final long duration) {
        final long until = SystemClock.elapsedRealtime() + duration;
        while (SystemClock.elapsedRealtime() < until) {
            SystemClock.sleep(50);
            onMain(pair::sample);
            checkFailure();
        }
    }

    private void verifyTracking(final Pair pair, final String label) throws Exception {
        final float[] peak = {0};
        for (int index = 0; index < 20; index++) {
            SystemClock.sleep(50);
            onMain(() -> {
                pair.sample();
                require(pair.audible, label + ": audio not rendering");
                require(Math.abs(pair.main.getVolume() - 0.15f) < 0.001f,
                        label + ": original gain not stable");
                peak[0] = Math.max(peak[0], Math.abs(pair.drift));
            });
            checkFailure();
        }
        require(peak[0] < 250, label + ": wall-clock drift " + peak[0] + " ms");
        metrics.put(new JSONObject().put("scenario", label).put("maxWallDriftMs", peak[0])
                .put("seeks", pair.seeks).put("restarts", 0));
    }

    private void onMain(final Runnable action) {
        instrumentation.runOnMainSync(() -> {
            try {
                action.run();
            } catch (final Throwable error) {
                failure.compareAndSet(null, error);
            }
        });
        checkFailure();
    }

    private void checkFailure() {
        final Throwable error = failure.get();
        if (error != null) {
            throw new AssertionError("Device check: " + error, error);
        }
    }

    private static void writeSilentWave(final File file) throws Exception {
        final int rate = 22050;
        final int bytes = rate * 2 * 180;
        final byte[] header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
                .put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(bytes + 36)
                .put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16)
                .putShort((short) 1).putShort((short) 1).putInt(rate).putInt(rate * 2)
                .putShort((short) 2).putShort((short) 16)
                .put("data".getBytes(StandardCharsets.US_ASCII)).putInt(bytes).array();
        try (RandomAccessFile output = new RandomAccessFile(file, "rw")) {
            output.write(header);
            output.setLength(bytes + 44L);
        }
    }

    private static void require(final boolean condition, final String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private interface Check {
        void run(Pair pair) throws Exception;
    }
}
