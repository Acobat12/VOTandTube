package org.schabi.newpipe.player.vot;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.google.android.exoplayer2.extractor.DefaultExtractorInput;
import com.google.android.exoplayer2.extractor.DummyTrackOutput;
import com.google.android.exoplayer2.extractor.Extractor;
import com.google.android.exoplayer2.extractor.ExtractorOutput;
import com.google.android.exoplayer2.extractor.PositionHolder;
import com.google.android.exoplayer2.extractor.SeekMap;
import com.google.android.exoplayer2.extractor.mp3.Mp3Extractor;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicReference;

/** Container-only fixture: variable-sized MPEG frames, no network, account or decoded speech. */
public class VotMp3SeekingTest {
    private static final int FRAMES = 600;
    private static final long DURATION_US = FRAMES * 1152L * 1000000 / 44100;

    @Test
    public void bitrateEstimateCanReportTheWrongTimelineForVbrWithoutSeekMetadata()
            throws IOException {
        final SeekMap approximate = extract(0);
        assertTrue(Math.abs(approximate.getDurationUs() - DURATION_US) > 10000000);
    }

    @Test
    public void frameIndexMapsTimeToActualFramesInsteadOfAnAverageBitrateGuess()
            throws IOException {
        final SeekMap indexed = extract(Mp3Extractor.FLAG_ENABLE_INDEX_SEEKING);
        assertEquals(DURATION_US, indexed.getDurationUs());
        for (final long target : new long[]{1000000, 7000000, 12000000}) {
            final var point = indexed.getSeekPoints(target).first;
            final long lowBytes = 200L * 104;
            final long frame = point.position < lowBytes
                    ? point.position / 104 : 200 + (point.position - lowBytes) / 1044;
            final long actualTime = frame * 1152 * 1000000 / 44100;
            assertEquals(actualTime, point.timeUs);
            assertTrue(Math.abs(target - actualTime) < 150000);
        }
    }

    private static SeekMap extract(final int flags) throws IOException {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        for (int i = 0; i < FRAMES; i++) {
            final byte[] frame = new byte[i < 200 ? 104 : 1044];
            frame[0] = (byte) 0xff;
            frame[1] = (byte) 0xfb;
            frame[2] = (byte) (i < 200 ? 0x10 : 0xe0);
            bytes.write(frame);
        }
        final byte[] data = bytes.toByteArray();
        final ByteArrayInputStream input = new ByteArrayInputStream(data);
        final var extractorInput = new DefaultExtractorInput(input::read, 0, data.length);
        final var output = mock(ExtractorOutput.class);
        when(output.track(anyInt(), anyInt())).thenReturn(new DummyTrackOutput());
        final AtomicReference<SeekMap> seekMap = new AtomicReference<>();
        doAnswer(call -> {
            seekMap.set(call.getArgument(0));
            return null;
        }).when(output).seekMap(any());
        final var extractor = new Mp3Extractor(flags);
        extractor.init(output);
        final var position = new PositionHolder();
        int iterations = 0;
        int result;
        do {
            result = extractor.read(extractorInput, position);
            assertTrue("Fixture must not request external byte seeks",
                    result != Extractor.RESULT_SEEK);
            assertTrue("Bounded fixture parsing", ++iterations < 10000);
        } while (result != Extractor.RESULT_END_OF_INPUT);
        extractor.release();
        return seekMap.get();
    }
}
