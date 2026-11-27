package org.schabi.newpipe.player.helper;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class StreamRefreshPolicyTest {
    @Test
    public void retriesAreBoundedAndBackOff() {
        final StreamRefreshPolicy policy = new StreamRefreshPolicy();
        assertEquals(0, policy.nextDelayMillis("0:video-a", 403));
        assertEquals(5000, policy.nextDelayMillis("0:video-a", 403));
        assertEquals(15000, policy.nextDelayMillis("0:video-a", 403));
        assertEquals(-1, policy.nextDelayMillis("0:video-a", 403));
        assertEquals(-1, policy.nextDelayMillis("0:video-a", 403));
    }

    @Test
    public void metadataRefreshOfSameVideoDoesNotResetBudget() {
        final StreamRefreshPolicy policy = new StreamRefreshPolicy();
        policy.nextDelayMillis("0:video-a", 403);
        policy.selectStream("0:video-a");
        assertEquals(5000, policy.nextDelayMillis("0:video-a", 403));
    }

    @Test
    public void anotherVideoOrServiceGetsItsOwnBudget() {
        final StreamRefreshPolicy policy = new StreamRefreshPolicy();
        policy.nextDelayMillis("0:video-a", 403);
        policy.selectStream("0:video-b");
        assertEquals(0, policy.nextDelayMillis("0:video-b", 403));
        assertEquals(0, policy.nextDelayMillis("1:video-b", 403));
    }

    @Test
    public void unrelatedHttpStatusesDoNotConsumeRetryBudget() {
        final StreamRefreshPolicy policy = new StreamRefreshPolicy();
        for (final int status : new int[]{200, 400, 401, 404, 410, 429, 500}) {
            assertEquals(-1, policy.nextDelayMillis("0:video-a", status));
        }
        assertEquals(0, policy.nextDelayMillis("0:video-a", 403));
    }

    @Test
    public void explicitRestartCanResetBudget() {
        final StreamRefreshPolicy policy = new StreamRefreshPolicy();
        policy.nextDelayMillis("0:video-a", 403);
        policy.reset();
        assertEquals(0, policy.nextDelayMillis("0:video-a", 403));
    }
}
