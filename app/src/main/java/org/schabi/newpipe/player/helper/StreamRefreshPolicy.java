package org.schabi.newpipe.player.helper;

import java.util.Objects;

/** Bounded refresh budget; a successful prepare alone must not reset the error budget. */
public final class StreamRefreshPolicy {
    private static final long[] DELAYS_MILLIS = {0, 5000, 15000};
    private String streamKey;
    private int attempts;

    public void selectStream(final String key) {
        if (!Objects.equals(streamKey, key)) {
            streamKey = key;
            attempts = 0;
        }
    }

    public long nextDelayMillis(final String key, final int responseCode) {
        selectStream(key);
        if (responseCode != 403 || attempts >= DELAYS_MILLIS.length) {
            return -1;
        }
        return DELAYS_MILLIS[attempts++];
    }

    public void reset() {
        streamKey = null;
        attempts = 0;
    }
}
