# VOT API Proxy: Code 1028

Project: `C:/Users/Erik/Documents/NewPipe-VOT-GitHub`.
The separate MultiSite experiment was not merged or modified for this task.

## Diagnosis

The earlier code already sent session, translate/poll and source-audio upload
requests to the selected Worker. Its local key also separated direct/Worker
results using a boolean. Neither a hidden direct fallback nor cross-mode cache
reuse was found. Identical MP3 URLs do not prove either issue: the proxy calls
the same upstream service, which can return its existing translation.

The actual mismatch with this task was the combined API-and-audio switch:
playback rewrote Yandex MP3 URLs through `/video-translation/audio-proxy/`.
In the original browser fork that rewrite is specific to mode 2, independent
of simply selecting VOTWorkerClient. It is removed from this APK.

Endpoint choice was also duplicated between JS string replacement, native
validation and cache identity. It is now explicitly snapshotted in native code.

The installed original `@vot.js/core` 2.4.20 Worker implementation confirms
that Worker requests require a JSON envelope `{headers, body: number[]}`.
The direct API receives raw protobuf. Keeping that envelope is necessary;
replacing it with a raw protobuf POST is not a valid base-URL-only change.
Signed inner headers, original binary bytes, POST/PUT and paths are retained.
Native streaming of large upload envelopes is unchanged.

## Routing and Lifetime

`VotApiEndpoint` selects `https://api.browser.yandex.ru` (off/default) or
`https://vot-worker.kload.workers.dev` (on). There is no Worker chooser in the
existing app. The selected base is passed as `apiBaseUrl` to the JS VOT client.
There is no default-host fallback when that bridge parameter is absent.

Only these API paths are allowed on the chosen HTTPS host:

- `POST /session/create`.
- `POST /video-translation/translate`, including polling and retry.
- `PUT /video-translation/audio` when YouTube source upload is requested.

Native validation rejects the other mode's host, credentials, arbitrary ports,
queries, fragments and unrelated paths. Both modes reject redirects and use
no OkHttp response cache. A Worker error remains a Worker error.

The endpoint is immutable for one engine invocation. A draft switch change
does not reroute an active cycle. Translate/Enable retains the existing safe
cancel-and-restart behavior and generation checks; old callbacks cannot replace
the new result. New invocations have a new VOTClient and session state.

The in-memory key is video/service identity + source + target + voice mode +
exact API base URL. Changing endpoint excludes the previous result. Reusing a
same-endpoint result is still allowed unless explicit reprocessing is requested.
There is no persistent MP3/translationId cache in this controller. No new
artificial cache-busting fields were added; existing reprocessing is unchanged.

MP3 playback receives the exact server result, including its signed query.
Its domain need not match the API. No audio URL is rewritten or logged.
OAuth, YouTube extraction, source download, SponsorBlock and other traffic are
not routed through the Worker by this option. Proxy remains off by default;
existing preference keys and encrypted account storage are unchanged.

## Diagnostics

Debug logs record `[VOT][API] proxyEnabled=... baseUrl=... sessionUrl=...
translateUrl=...`, the actual allowlisted request URL, and `[VOT][CACHE] hit=...`.
API request URLs have no sensitive query. Existing actual OkHttp observations
remain in the settings dialog. Audio diagnostics explicitly state that the
unchanged address returned by the service is used.

## Tests and Build

All 207 automated tests passed:

- 100 VOT JVM tests, including native QuickJS, cache identity, frozen endpoint,
  host/path validation, Worker envelope and full-size native chunk streaming.
- 49 engine Node tests. Added cases cover switching after a running job,
  stable routing after HTTP 400, no direct fallback after a Worker failure,
  missing bridge endpoint, unchanged signed MP3 URLs, and real localhost HTTP
  requests for both protobuf and Worker-envelope modes, retries and audio GET.
  The localhost HTTP fixture replaces the native bridge's network function;
  native envelope serialization is independently covered by JVM tests.
- 48 selected app JVM tests for YouTube selection/refresh, SponsorBlock,
  Yandex result handling, index-seek MP3 and service references.
- 10 branding/compatibility guards, including unchanged production OAuth,
  redirect/cache policy and SHA-256 of the user-confirmed synchronization files.

`npm run typecheck` also passed. Reproduce the engine and compatibility tests
with `npm test` in `vot-engine`, and `node --test scripts/test-branding.mjs`
at project root. Automated tests use synthetic credentials only. Live probes
are anonymous, bounded and never read the user's account or upload source audio.

Signed release build succeeded in 8m 46s (198 Gradle tasks), including selected
app JVM tests, VOT JVM tests, Checkstyle, ktlint, dependency ordering and release
vital lint. Existing SDK-directory/deprecation warnings were non-fatal.

Verified output:

- `C:/Users/Erik/Documents/NewPipe-VOT-release/VOTandTube-0.29.1-code1028-release.apk`.
- 15,276,733 bytes, versionName `0.29.1`, versionCode `1028`.
- `aapt`: package `org.schabi.newpipe.vot`, label `VOTandTube`.
- APK SHA-256: `A4DFE40069512C9E7C0695755B9000638C95D4B5DB666B636FC3AB3E77282953`.
- `apksigner verify` passed with the unchanged release certificate SHA-256:
  `D2:E4:68:52:AC:60:2F:CF:95:39:AA:33:6A:F3:58:AC:A0:FB:31:F9:CC:23:CB:C8:E3:19:4F:7B:E5:7F:83:1C`.
- The packaged `assets/vot/engine.js` SHA-256 equals the tested source bundle:
  `a38364fceaae223c52547117022b5f4ae86273db9ecc3428771010f8358c6aa0`.
- The APK was installed on the user's connected Android 13 phone after explicit
  authorization, using `adb install -r` over code 1026. Package Manager confirmed
  code 1028; MainActivity was launched and its process was running. No uninstall,
  data clearing or GitHub publishing was performed. Previous release APKs were
  not overwritten, renamed or deleted.

Live observations on 2026-10-16 from this computer:

- YouTube `jNQXAC9IVRw`, Worker: session HTTP 200, translate HTTP 200, FINISHED.
- Same YouTube video, direct: session HTTP 200, translate HTTP 402. No retry
  through Worker was silently added to direct mode.
- CCC `all-systems-go-2026-440-binfmtbpf`, Worker: session and translate HTTP 200,
  FINISHED. The unchanged MP3 URL returned HTTP 403 from storage.
- FramaTube `235ee983-50f8-4550-9721-febad9b64203`, Worker: session and translate
  HTTP 200, FINISHED. The unchanged MP3 URL returned HTTP 403, `AccessDenied`.

Thus real API routing is verified, but successful real MP3 playback is NOT
confirmed for this patch. The computer's direct audio access is denied; the
exact server-side reason is not established. Do not report this as a fully
working end-to-end translation or deploy blindly over the working phone build.
The user subsequently authorized installation of 1028, which succeeded in place.
No account login or listening test was performed for this patch; installation
and process startup do not confirm successful real MP3 playback.

## Changed Files

Production routing and playback wiring:

- `vot-android/src/main/java/org/schabi/newpipe/vot/VotApiEndpoint.kt` (new).
- `vot-android/src/main/java/org/schabi/newpipe/vot/VotProxyRouting.kt`.
- `vot-android/src/main/java/org/schabi/newpipe/vot/VotEngine.kt`.
- `vot-android/src/main/java/org/schabi/newpipe/vot/VotRequestInfo.kt`.
- `vot-engine/src/runtime/android/platform.ts`.
- `vot-engine/src/runtime/android/engine.ts`.
- `vot-android/src/main/assets/vot/engine.js` (generated bundle).
- `app/src/main/java/org/schabi/newpipe/player/vot/VotPlayerController.kt`.
- `app/src/main/java/org/schabi/newpipe/player/vot/VotRequestFormatter.kt`.
- `app/src/main/res/values/vot_request_info.xml`.
- `app/src/main/res/values-ru/vot_request_info.xml`.
- `app/src/main/res/values/vot_settings_cards.xml`.
- `app/src/main/res/values-ru/vot_settings_cards.xml`.

Tests and verification tools:

- `vot-android/src/test/java/org/schabi/newpipe/vot/VotProxyRoutingTest.kt`.
- `vot-android/src/test/java/org/schabi/newpipe/vot/VotRequestInfoTest.kt`.
- `vot-android/src/test/java/org/schabi/newpipe/vot/VotRuntimeTest.kt`.
- `vot-engine/scripts/test-android-engine.mjs`.
- `vot-engine/scripts/probe-peertube.mjs`.
- `vot-engine/scripts/probe-vot.mjs`.
- `scripts/test-branding.mjs`.

Version and documentation:

- `buildSrc/src/main/kotlin/ProjectConfig.kt` (versionCode 1028 only).
- `README_RU.md`.
- `BRANDING.md`.
- `RELEASE_BUILD.md`.
- `doc/VOT_SETTINGS.md`.
- `doc/VOT_PROXY_1028.md` (this report).

The user's confirmed `VotPlaybackSynchronizer.kt` and `VotAudioMediaSource.kt`
remain byte-identical to code 1026, verified by existing SHA-256 regression
guards. The OAuth ID, manifest, applicationId, signing configuration and
NewPipe Extractor pin are unchanged.
