package org.schabi.newpipe.player.vot;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Parcel;
import android.os.Parcelable;

public final class VotAuthParcelInstrumentation extends Instrumentation {
    private int passed;
    private int failed;

    @Override
    public void onCreate(final Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onStart() {
        runCheck("login_creator", () -> checkCreator("YandexAuthLoginOptions"));
        runCheck("options_creator", () -> checkCreator("YandexAuthOptions"));
        runCheck("token_creator", () -> checkCreator("YandexAuthToken"));
        runCheck("typed_intent_round_trip", this::checkRoundTrip);
        final Bundle result = new Bundle();
        result.putInt("passed", passed);
        result.putInt("failed", failed);
        result.putString("targetPackage", getTargetContext().getPackageName());
        finish(failed == 0 ? Activity.RESULT_OK : Activity.RESULT_CANCELED, result);
    }

    private void runCheck(final String name, final Check check) {
        final Bundle result = new Bundle();
        result.putString("check", name);
        try {
            check.run();
            passed++;
            result.putString("result", "PASS");
        } catch (final Throwable error) {
            failed++;
            result.putString("result", "FAIL");
            result.putString("failure", error.getClass().getSimpleName() + ": "
                    + error.getMessage());
        }
        sendStatus(0, result);
    }

    // Do not reference SDK classes directly: test-generated keep rules could mask R8 bugs.
    private Class<?> sdkClass(final String name) throws ClassNotFoundException {
        return Class.forName("com.yandex.authsdk." + name, true,
                getTargetContext().getClassLoader());
    }

    private void checkCreator(final String name) throws ReflectiveOperationException {
        final Class<?> type = sdkClass(name);
        final Object creator = type.getField("CREATOR").get(null);
        require(creator != null && creator.getClass().getEnclosingClass() == type,
                name + " CREATOR lost its immediately enclosing Parcelable");
    }

    @SuppressWarnings("deprecation")
    private void checkRoundTrip() throws ReflectiveOperationException {
        final Class<?> loginType = sdkClass("internal.strategy.LoginType");
        final Object[] constants = loginType.getEnumConstants();
        Object nativeType = null;
        for (final Object value : constants) {
            if ("NATIVE".equals(((Enum<?>) value).name())) {
                nativeType = value;
            }
        }
        require(nativeType != null, "Native login type missing");
        final Parcelable options = (Parcelable) sdkClass("YandexAuthOptions")
                .getConstructor(Context.class, boolean.class)
                .newInstance(getTargetContext(), false);
        final Parcelable login = (Parcelable) sdkClass("YandexAuthLoginOptions")
                .getConstructor(loginType).newInstance(nativeType);
        final Parcelable token = (Parcelable) sdkClass("YandexAuthToken")
                .getConstructor(String.class, long.class)
                .newInstance("synthetic-parcel-test-not-a-user-token", 3600L);
        final String[] keys = {"sdk", "login", "token"};
        final Parcelable[] values = {options, login, token};
        for (int round = 0; round < 3; round++) {
            final Intent source = new Intent();
            for (int index = 0; index < keys.length; index++) {
                source.putExtra(keys[index], values[index]);
            }
            final Parcel parcel = Parcel.obtain();
            try {
                source.writeToParcel(parcel, 0);
                parcel.setDataPosition(0);
                final Intent restored = Intent.CREATOR.createFromParcel(parcel);
                restored.setExtrasClassLoader(getTargetContext().getClassLoader());
                for (int step = 0; step < keys.length; step++) {
                    final int index = round % 2 == 0 ? step : keys.length - step - 1;
                    final Class<?> type = values[index].getClass();
                    final Object actual = Build.VERSION.SDK_INT >= 33
                            ? restored.getParcelableExtra(keys[index], type)
                            : restored.getParcelableExtra(keys[index]);
                    require(actual != null && type.isInstance(actual),
                            "Wrong Parcelable after round trip: " + keys[index]);
                    if ("login".equals(keys[index])) {
                        require(nativeType.equals(type.getMethod("getLoginType").invoke(actual)),
                                "Login strategy changed during parceling");
                    }
                }
            } finally {
                parcel.recycle();
            }
        }
    }

    private static void require(final boolean condition, final String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private interface Check {
        void run() throws Exception;
    }
}
