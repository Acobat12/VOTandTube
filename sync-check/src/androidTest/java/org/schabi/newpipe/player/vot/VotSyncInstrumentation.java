package org.schabi.newpipe.player.vot;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;

public final class VotSyncInstrumentation extends Instrumentation {
    @Override
    public void onCreate(final Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override
    public void onStart() {
        final Bundle result = new Bundle();
        try {
            result.putString("playbackMetrics", new VotPlaybackDeviceCheck(this).run());
            result.putInt("passed", 1);
            result.putInt("failed", 0);
            finish(Activity.RESULT_OK, result);
        } catch (final Throwable error) {
            result.putInt("passed", 0);
            result.putInt("failed", 1);
            result.putString("failure", error.toString());
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
