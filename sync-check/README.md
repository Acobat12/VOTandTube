# Android playback synchronization check

This optional developer-only app exercises the exact production synchronization
sources in a separate Android sandbox. It does not use NewPipe's database,
Yandex account, cookies, real video, microphone or network requests. Its input
is a generated silent PCM WAV. It cannot validate audible translated speech.

Enable the module explicitly; normal application builds do not include it:

```powershell
.\gradlew.bat :sync-check:assembleDebug :sync-check:assembleDebugAndroidTest -PvotSyncDeviceCheck=true
adb install -r sync-check/build/outputs/apk/debug/sync-check-debug.apk
adb install -r sync-check/build/outputs/apk/androidTest/debug/sync-check-debug-androidTest.apk
adb shell am instrument -w org.schabi.newpipe.vot.synccheck.test/org.schabi.newpipe.player.vot.VotSyncInstrumentation
```

Require `failed=0` and inspect `playbackMetrics`; adb's exit code alone does not
indicate that every instrumentation assertion passed. The test covers startup
at five speeds, speed changes, forward/backward and rapid seeking, pause/resume,
and the same position-discontinuity path used by SponsorBlock. It checks the
real sink clocks and stable original gain after settling.

`productionSources` copies the adapter, indexed media source factory and
SponsorBlock boundary implementation from `app/src/main/java`. The synchronizer
and mix policy come directly from `:vot-android`. Copies are generated under
`build/`; never edit them. Production R8 keep rules are not weakened for tests.

Only remove these disposable packages after testing; do not remove VOTandTube:

```powershell
adb uninstall org.schabi.newpipe.vot.synccheck.test
adb uninstall org.schabi.newpipe.vot.synccheck
```
