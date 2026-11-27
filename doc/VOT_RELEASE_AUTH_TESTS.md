# Release LoginSDK Parcel Regression

## Device Result (2026-10-15)

Release code 1018 was installed in place on Android 13 / API 33. All four checks
in the framework-only probe passed. The helper package was then uninstalled,
without uninstalling or clearing the production application. The user also
confirmed that the native-login choice now opens its form without crashing.
Completing a fresh OAuth login remains a separate manual acceptance step.

An earlier AndroidX test runner failed before executing checks because its
`androidx.tracing.Trace` dependency was absent. That test run generated an ACRA
report from `AndroidJUnitRunner.onCreate`; it was not the production LoginSDK
Parcelable crash. The documented probe below has no AndroidX test dependency.

## Cause and Fix

Android 13 can reject typed Parcelable reads when R8 merges a Parcelable creator
or drops its immediately enclosing class. In code 1017, a device crash occurred
in `WebViewLoginActivity.onCreate` / `Parcel.readParcelableCreatorInternal`.
The R8 map merged `YandexAuthLoginOptions$Creator` into `YandexAuthToken$Creator`.
An Activity launch try/catch cannot catch an exception in the launched Activity.

The fix keeps only Yandex SDK Parcelable classes, their creator implementations,
and nesting metadata. App/R8 resource optimization remains enabled. Package,
release key, OAuth client/callbacks and stored-account code are not changed.
Android documents the [creator nesting requirement](https://developer.android.com/reference/android/os/Bundle.html#getParcelable(java.lang.String,%20java.lang.Class%3CT%3E)).

## Device Regression Test

Build with the normal private signing properties, adding `-PvotTestBuildType=release`:

```powershell
.\gradlew.bat :app:assembleSignedRelease :app:assembleReleaseAndroidTest '-PvotTestBuildType=release' '-PvotSigningPropertiesFile=C:/AndroidKeys/NewPipe-VOT/signing.properties' --no-configuration-cache '-DskipFormatKtlint=true' --console=plain
```

Verify both signatures match the installed release before installing the test
helper. The main APK must use the existing permanent key. Do not uninstall or
clear the main app. Install the helper with `adb install -r -t` and run ONLY:

```text
adb shell am instrument -w org.schabi.newpipe.vot.test/org.schabi.newpipe.player.vot.VotAuthParcelInstrumentation
```

The opt-in release test source set is isolated at `src/releaseAuthTest/java`;
existing database/migration tests are not compiled into that helper. Do not run
the normal debug database suite on a personal installation. The regression class
only reflects SDK types and round-trips synthetic values through an in-memory
Intent/Parcel. It does not read/store an account token, authenticate or send HTTP.

The helper uses only Android framework Instrumentation and Java, not AndroidX
JUnitRunner: a minified target can remove shared AndroidX classes needed by that
runner. The helper's own reflection code is kept unoptimized independently of
the main app. Success is reported as `passed=4`, `failed=0`.

The test uses targetContext.classLoader and class-name reflection deliberately.
Direct SDK references from androidTest could add automatic keep rules and mask a
release-only regression. Three cases assert creator ownership; a fourth exercises
typed reads of SDK options, login options and a synthetic token in alternating
orders to cover Parcel's creator cache.

On a spare device or snapshot, the old release can provide a negative baseline.
Do not downgrade a user's installation for that test. The original crash log
and R8 map already identify the failing old creator contract. The helper tests
the actual installed release DEX, not an unminified debug copy.
A passing parcel test does not prove successful live authentication;
the user must still confirm sign-in and return using their own account.
