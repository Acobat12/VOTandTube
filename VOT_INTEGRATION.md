# VOT integration prototype

This checkout adds an Android-only VOT module and a Translate/settings control to the existing NewPipe player. It targets finite YouTube videos with selectable source and output languages, standard/lively voice modes, volume controls and Yandex sign-in. Translation uses the external Yandex service and requires an Internet connection.

This GitHub source folder is standalone. Android-specific TypeScript sources are in `vot-engine/`; ready-to-use assets are in `vot-android/src/main/assets/vot/`. A normal APK build needs neither another VOT checkout nor Node.js. Historical fork analysis and device acceptance notes below explain the implementation, not additional source prerequisites. The debug package is stable across Git branches.

## Source analysis and runtime choice

The Android engine was extracted from the user's modified VOT working tree. Its browser downloader strategies and userscript interface are not needed for this APK and are not included in this standalone folder.

The verified dependency versions are `@vot.js/core` 2.4.20, `@vot.js/ext` 2.4.18 and `@vot.js/shared` 2.4.18. The fork's existing client and shims are retained under `vot-engine/src/`. Original dependencies can be linked with `vot-engine/use-existing-deps.ps1`; a separate pinned install is also available. The package's public npm configuration handles incompatible upstream TypeScript peer ranges without upgrading the translation libraries.

The shared client's response type and binary `Blob` construction have small compatibility adjustments for the installed core and TypeScript versions. Its request/session behavior and diagnostic fields are preserved. The installed VOT versions match `package-lock.json`.

| Existing VOT component | Android implementation |
| --- | --- |
| Translation/session requests, response status handling, protobuf codecs | Existing VOT client and dependencies bundled by Vite |
| Browser version and security header configuration | Existing fork shims |
| `fetch`, response bodies and headers | Native OkHttp adapter exposed to JavaScript |
| `TextEncoder` / `TextDecoder` | Native UTF-8 bindings |
| `crypto.subtle` HMAC | Native `javax.crypto.Mac` bindings |
| `Blob` | Minimal in-memory binary adapter |
| Userscript UI, DOM video discovery, GM APIs | NewPipe button and player bridge |
| Browser audio playback | Second ExoPlayer following the main player |
| SABR / WebABR browser audio extraction | Direct audio URLs from NewPipe's `StreamInfo` |

QuickJS 1.0.15 is embedded through `io.github.dokar3:quickjs-kt`. It runs the bundled JavaScript inside the APK. No separate browser, extension manager, or userscript installation is required. The module does not load remote JavaScript.

The Kotlin bridge evaluates the translation with top-level `await` and receives the result through a native callback. Binary views are copied to zero-offset `Int8Array` buffers before passing to Kotlin: the JNI conversion otherwise exposes the backing buffer rather than just the protobuf string's subarray. The native runtime test covers this case.

The supplied NewPipe 0.29.1 development checkout uses `com.google.android.exoplayer2` 2.19.1. The integration follows that API rather than migrating the existing player to Media3.

## Translation and playback

Code 1023 makes the explicit new-translation action exclude local cached audio
and send a one-shot service bypass. If ready audio comes back immediately, one
bounded restore request from the original fork is tried (duration +300,
wasStream=true, bypassCache=false, forceSourceLang=false). Waiting returns
polling to normal fields; two immediate cached results are not played as a new
translation. The local cache key now includes transport selection. Settings
show observed VOT API host/count/HTTP status and the separate audio route.
See [VOT settings](doc/VOT_SETTINGS.md) for protocol details, privacy and limits.

Every translation check sends the canonical `https://youtu.be/<videoId>` URL, duration, title, selected languages and voice/retranslation options to the existing `translateVideo` operation. The fork repeats that operation without overriding `firstRequest`; the installed client's protobuf default is `true`. Android now follows that behavior explicitly instead of changing the bit to `false` after the initial request. This is protocol parity with the fork, not a claim about undocumented server-side job creation. Automatic empty-audio fallback is disabled for Android.

When Yandex returns `AUDIO_REQUESTED`, the module downloads a direct progressive audio stream from the selected NewPipe audio track. Alternative formats remain within the same audio track. NewPipe provides both the source URL and itag metadata. `NewPipeVotDownloader` reuses NewPipe's `YoutubeHttpDataSource`, including its POST requests, YouTube headers and range handling, rather than making an unrelated plain GET. Downloads use 1 MiB ranges, a ten-minute deadline, a 256 MiB cap and empty/incomplete response checks. Byte progress begins only after actual bytes have been written. The audio is temporarily stored in the app cache and uploaded sequentially in 5,295,308-byte chunks with native `android_api` file metadata. Each failed upload has up to three attempts. One bounded full-sequence replay is allowed; success requires `/audio` status 2 with no remaining chunks, following the fork's existing confirmation rule.

After source upload is confirmed, the engine immediately repeats `translateVideo` to obtain the current result and estimate, without sleeping against the old audio-request response. Repeated audio requests for the same confirmed translation ID do not download or upload those chunks again. Only a successful translation/wait response updates the last estimate; an audio-request estimate is not presented as new translation progress.

The prototype waits for the complete `FINISHED` result. Partial translation playback and live streams are deferred. Polling has a thirty-minute deadline; an in-flight HTTP call is governed by its own timeout. HTTP calls cancel when their owning coroutine is cancelled.

After at least one successful waiting/partial/audio-requested response, a failed translation check with HTTP 400, 408, 429 or 5xx, or a recognized transport failure, does not discard the accepted job. The engine repeats the full translation request after 5, 10, 20 and then at most 30 seconds within the original deadline; a successful response resets this backoff. HTTP 429 waits at least 30 seconds and `Retry-After` can extend the delay, but not the original deadline. The UI displays the actual retry delay and last confirmed estimate, followed by a checking state while requesting a fresh estimate. Safe error details remain in settings, not the compact retry notice. It does not pretend that a previous estimate is a request-expiry timer or that the server confirmed progress during the failed request. Initial HTTP 400, authentication errors and explicit translation failures remain terminal. This policy applies to translation requests, not OAuth code redemption.

The voice-over follows playback, buffering, seeks, repeat and playback parameters. Drift above 350 ms is corrected, with a 250 ms periodic check. Original audio is reduced to the selected percentage (15% by default) while translated audio is ready and the main player is playing. Its volume is restored on buffering, cancellation, error, video change and player destruction. Translate opens settings, including Stop/cancel. A completed URL is retained for the current video/language/voice combination so stopped audio can be re-enabled without another translation request; errors discard stale cached URLs. Player recreation stops the current translation.

The language catalog is generated from the existing VOT `availableLangs` and `availableTTS`, not an independent hard-coded service capability list. Automatic source selection uses the selected audio track's supported locale, falling back to `auto`; explicit source choices set `forceSourceLang`. The current catalog offers Russian, English and Kazakh outputs. Preferences retain languages, voice mode and both volumes. Cache bypass is a per-request option. The status notice distinguishes connecting (no bytes), downloading (real byte counts), uploading (confirmed parts), waiting, loading completed audio, ready/off, starting, playing, muted and error. HTTP status and safe network error details are retained instead of showing only `Failed to request video translation`.

Important status changes display a notice for three seconds. Download byte updates, waiting estimates, pause/resume and buffering after readiness do not continually reset that deadline. Checking, waiting and retrying belong to the same notice phase, so repeated requests do not continually reopen the banner either. A visually small corner button retains a 48 dp touch target, state color and busy indicator. Tap it to see the latest status for another three seconds; long-press it, or use the notice's gear, to open settings. Opening settings dismisses the notice without starting a dialog-dismissal timer. Idle/video cleanup removes the corner control and pending timers.

## Yandex account

The primary entry is a non-exported `VotYandexLoginActivity` using Yandex LoginSDK 3.1.3. It requires a developer-configured public Android OAuth Client ID, package name and signing-certificate SHA-256 fingerprint; see [VOT_YANDEX_SETUP.md](VOT_YANDEX_SETUP.md). The existing API/debug client cannot serve as that Android client: its verification-page redirect is fixed. See [Yandex's API-client registration documentation](https://yandex.ru/dev/id/doc/ru/register-api). End users do not create OAuth clients or configure developer accounts. Each user signs into their own Yandex account.

`gradle.properties` contains the supplied public Android client ID for YoutubeAndroid. `-PvotYandexClientId=<public-id>` overrides it. An explicitly empty ID disables all SDK activities and external callbacks; the entry explains the missing developer setup, and direct legacy Yandex login remains available. The build rejects the known original API/debug client as an Android SDK ID. No client secret, owner's token or account credentials are packaged.

Opening the entry does not immediately launch a browser. The first option is NewPipe's hardened embedded Yandex WebView with native PKCE code redemption. It uses the registered Android client and HTTPS callback when configured, not the old verification page. A separate native-app button prefers a supported Yandex app using LoginSDK. The explicit browser button uses NewPipe's own PKCE session and an Android Custom Tabs intent, not `LoginType.CHROME_TAB`. It now requests the SDK's existing `yx<clientId>:///auth/finish?platform=android` custom-scheme callback instead of relying on automatic HTTPS App Link interception. It opens the actual Android browser and never silently substitutes the SDK WebView. Google and other providers may require the browser; this integration does not promise browser-free federation, relax provider security rules or scrape Firefox. Supported methods are provided by Yandex ID, not reimplemented as native password forms. See [LoginSDK methods](https://yandex.ru/dev/id/doc/ru/mobileauthsdk/android/3.1.3/sdk-android-methods), [Yandex PKCE](https://yandex.ru/dev/id/doc/ru/codes/code-url) and [Google's embedded-login restriction](https://developers.google.com/identity/protocols/oauth2/policies).

The buttons explicitly distinguish signing in inside NewPipe, through a Yandex app, and through a browser. When an external-provider transition is encountered in the embedded option, the user's browser confirmation starts the browser PKCE request directly rather than reopening the method chooser. The internal handoff carries only a browser-flow flag, never the intercepted provider URL. The flag is consumed once and does not restart sign-in on recreation. Ordinary entry still does not automatically launch a browser. Guidance explains that account login alone is not OAuth permission and does not ask the user to switch methods.

Inspection of the exact LoginSDK 3.1.3 source found that its Chrome Tab strategy excludes Firefox from its allowed browser packages; it can fall back to its WebView even when the UI says browser. The connected phone exposes only Firefox as an HTTPS browser. The SDK's WebView also lacks the hardened entry's callback/history handling, and its Chrome Tab result depends on its transient activity. This identifies a concrete browser-selection mismatch, not proof of every failed navigation. The owner reported ending on an ordinary Yandex account page without an app return; that is not an OAuth result.

`VotOAuthCallbackActivity` owns both exact Android callback forms, with one handler for each and no competing SDK intent filters. `VotOAuthReturn` rejects wrong schemes/origins, paths, ports, malformed/duplicate parameters and mixed query/fragment results. A query code goes to private `VotAuthActivity`, which restores the encrypted active browser PKCE session and validates its nonce before code redemption. A fragment result from the native SDK's own fallback, over either callback form, is delegated explicitly to the now-private SDK callback activity and its original state validator. Codes/tokens/URLs are never printed in callback diagnostics.

The owner later reported Yandex's HTTPS landing page saying the app was not installed, without a browser callback reaching NewPipe. Android separately resolved that HTTPS address to the installed APK. This establishes a failed browser handoff, not a failed token exchange. The browser flow now uses the existing native custom scheme; the embedded path keeps HTTPS. An anonymous request to Yandex accepted that custom-scheme PKCE request and retained the exact redirect and S256 parameters in its login continuation. This is not proof of a complete authenticated redirect or token exchange. The owner-supplied temporary code was never opened, redeemed from tools, or included in code, logs, documentation or the patch.

After the custom-scheme APK update, the owner confirmed on 2026-10-14 that the browser returned to NewPipe and sign-in completed. This is an owner-reported acceptance result for that browser path, separate from anonymous/fake-code tests. Safe diagnostic messages were no longer present in the available log buffer when checked, so no independent browser-result trace was claimed. Other external identity providers and lively-voice entitlement are not established by this one sign-in.

Browser waiting is not cancelled merely by resuming the app or pressing Back in the browser. The pending verifier/state and redirect mode survive process recreation and expire locally after twenty minutes. Switching to embedded sign-in creates a fresh HTTPS session; switching to browser sign-in creates a fresh custom-scheme session. Looking up an old callback for another client/redirect returns no session without erasing the newer one. A repeated callback is still guarded against duplicate code exchange. Returning from the browser without a callback cannot be treated as successful authentication or used to scrape another application's cookies. Firefox's ordinary HTTPS link-opening preferences are documented in [Mozilla's instructions](https://support.mozilla.org/en-US/kb/set-firefox-android-open-links-native-apps). The APK does not change browser settings or grant consent for the user; a browser or Android app-opening confirmation must be accepted by the user.

The owner reported being signed into Yandex while the SDK WebView remained open. Inspection confirms SDK 3.1.3 compares the full callback URL prefix, including its query string, and does not observe same-document history changes. These are fragilities, not proof of the exact failed navigation. The embedded option now reuses the existing VOT-compatible PKCE implementation in `VotAuthActivity` and observes navigation, page start/finish and visited-history changes. Callback matching uses scheme/host/port/path plus constant-time state validation, independently of query order. `VotOAuthCallbackGate` accepts a code only once across repeated events and remains closed after a failed exchange until a new login is started. Recreated interrupted exchanges require a fresh attempt instead of silently reusing a consumed code. Orientation changes retain the WebView and in-flight exchange. An anonymous request confirmed Yandex accepts the new client/redirect/PKCE combination and redirects to Passport; this is not a real user sign-in test.

SDK results are received through Android's Activity Result API. A ViewModel preserves in-flight/save state across rotation; credential writes run off the UI thread. Cancellation does not overwrite an existing token. Failure messages use fixed categories rather than printing SDK exceptions or token-bearing objects. The SDK's indefinite-expiry sentinel is handled without arithmetic overflow. This only saves a valid-looking SDK result; translation-service acceptance and lively-voice entitlement of a newly registered client's token still need a real owner test.

The non-exported `VotAuthActivity` has a dedicated Android WebView, not the translation runtime. Its configured direct entry uses the new Android client; the compatibility entry uses the original VOT client/redirect. Both use PKCE S256, random state and exact callback validation; no client secret is shipped. The token exchange and encrypted token save run off the UI thread. An absent expiry is handled without overflow. Error messages/logs do not reflect arbitrary provider fields. See the [Yandex PKCE documentation](https://www.yandex.ru/dev/id/doc/ru/codes/code-url).

The actual fork's `src/core/auth.ts` generates this PKCE request, reads `code`/`state` on the registered Yandex callback page, uses `opener.postMessage` to deliver the result to `src/ui/views/settings.ts`, exchanges it via `GM_xmlhttpRequest`, then saves the account. `src/bootstrap/runtimeActivation.ts` and `src/headers.json` also run the userscript on that OAuth page. The same mechanism is present in all eight supplied source archives. It is not a separate token-delivery server or a native browser-to-APK callback. Legacy Android direct login replaces those browser hooks with exact WebView navigation interception and native HTTPS, preserving the original client/redirect. The original VOT userscript configuration is unchanged.

Legacy embedded and browser PKCE sessions are persisted in the encrypted store, with an explicit login mode and the original verifier/state. Legacy persisted records without a mode are interpreted as browser sessions for compatibility. Entering SDK sign-in clears stale legacy pending sessions without clearing a previously saved token.

Login navigation is restricted to HTTPS Yandex domains (including regional domains), with no userinfo or nonstandard port. `about:blank` is handled as an internal document; Yandex `intent://` handoffs use a validated Yandex HTTPS fallback/data URL within the same WebView, never an arbitrary external intent. Iframe navigation does not overwrite the main page's status. Certificate errors are not bypassed. No JavaScript interface is injected, file/content access and mixed content are disabled, and the login window prevents screen capture. Error diagnostics contain only scheme/host and numeric network/HTTP status, not callback codes, state, cookies or query parameters.

The direct-only entry never launches an arbitrary external provider link. A main-frame non-Yandex HTTPS transition offers the configured browser PKCE flow instead of adding providers to the WebView allowlist. The original VOT client and registered `https://oauth.yandex.ru/verification_code` redirect remain unchanged for compatibility.

The previous legacy browser share fallback is retained for compatibility, but is not the new primary login flow. `VotOAuthShareActivity` accepts only a text share, extracts one exact original Yandex callback URL, validates the active nonce and forwards it to the non-exported token-exchange activity. Sharing just the displayed digits, another page, a different session or an ambiguous pair of URLs is rejected. The APK does not scrape another app's page, intercept its cookies, read the clipboard or install a browser script.

The legacy share fallback lacks automatic browser return. The configured browser and embedded paths use Android callbacks for the registered client, never the previously attempted unregistered `.vot://` redirect that caused `redirect_uri` mismatch. Real browser return additionally requires that the browser permits the Android handoff; neither anonymous redirect acceptance nor fake-callback tests alone establish successful account authentication.

The legacy handoff's PKCE verifier/state are encrypted in `noBackupFilesDir` with a twenty-minute local expiry and can be restored after process recreation. Success, local sign-out or the explicit Close button clears the pending session. Shared callback extras are removed after validation and are not logged. The OAuth exchange retains only a whitelisted server error code and HTTP status in diagnostic logs; `invalid_grant` gets an explicit invalid/expired/used-code message instead of suggesting that waiting might help. Neither translation nor audio playback uses a browser.

Only the encrypted OAuth token and expiry are stored, using Android Keystore AES/GCM under `noBackupFilesDir`. Passwords are entered into Yandex's page and are not read by the integration. Sign-out clears local credentials and stops active voice-over. Expired credentials require a new sign-in; automatic OAuth refresh is not implemented. Lively voices require sign-in and Russian output, and service-side account availability still applies. Successful user authentication and live lively-voice playback must be tested by the account owner.

## Build

Only when modifying/regenerating the engine, run from this repository:

```powershell
cd vot-engine
npm.cmd ci
npm.cmd test
cd ..
```

The checked-in `vot-android/src/main/assets/vot/engine.js` and `catalog.json` are packaged into the APK. The engine now includes a separately opted-in native Worker route; existing translation/voice/poll behavior is retained. See `doc/VOT_SETTINGS.md` for its protocol, scope, consent and tests. Rebuild after changing the client, shims or Android TypeScript entry. If using the optional existing-dependency junction, do not run `npm ci/install` on it; run `npm test` or `npm run build` directly.

NewPipe requires JDK 21, Android SDK Platform 37.0, Android build tools, and the Gradle wrapper provided with the source. Set `JAVA_HOME` and `ANDROID_HOME` for your installation. On Windows, use a physical ASCII-only checkout path, or pass the quoted path-check override for the supplied directory:

```powershell
.\gradlew.bat :app:assembleDebug :vot-android:testDebugUnitTest '-DskipFormatKtlint=true' --console=plain
```

Debug output: `app/build/outputs/apk/debug/app-debug.apk`.

## Verification

`npm test` in `vot-engine/` rebuilds and checks the actual bundled client against protobuf responses: session and request signatures, complete-result polling, native audio upload, bounded replay, rejected uploads, language/voice options, authentication gating and HTTP/network diagnostics with redaction. These are simulated protocol tests; live checks are separate.

`VotRuntimeTest` additionally loads the same artifact in QuickJS with native binary/HMAC bindings and checks cancellation of asynchronous native work. Gradle substitutes the JVM QuickJS artifact for local unit tests; APK builds retain the Android artifact.

Verified locally on 2026-10-13:

- Seventeen bundled-client protocol tests passed, including the accepted-job sequence of 700-second estimate, HTTP 400, another 400, 460-second estimate and completion, as well as persistent-error deadline and non-retryable authentication cases. Nineteen module tests cover the real QuickJS runtime, cancellation, UI state, PKCE/state/callback handling, original-callback redemption after session recreation, shared-link validation, legacy code parsing and safe navigation.
- The Android TypeScript entry passed its focused type check.
- `:app:assembleDebug`, `:app:assembleDebugAndroidTest` and `:vot-android:testDebugUnitTest` completed successfully, including NewPipe's Checkstyle, ktlint and dependency-order checks.
- The debug APK passed `apksigner verify` (v1 and v2 signatures) and the APK's 16 KiB ZIP alignment check.
- The APK contains the exact built VOT asset and QuickJS native libraries for arm64-v8a, armeabi-v7a, x86 and x86_64.
- The exported integration patch passed `git apply --check` against the supplied NewPipe archive and the parent VOT repository's original tracked files.

Updated verification on 2026-10-14:

- Twenty-one bundled-client tests, forty-three Android-module JVM tests and five focused application SDK-result tests passed. Coverage includes immediate translation after upload confirmation, full-request parity, duplicate-upload prevention, the 700-second estimate / HTTP 400 / HTTP 400 / 460-second estimate / completion sequence, resettable retry backoff, `Retry-After`, persistent-error deadline, notice phase grouping, expiry overflow, cancellation, one-time PKCE callback handling, custom-scheme PKCE restoration and callback classification/security cases for both Android return forms.
- The configured application and test APKs built successfully, including Checkstyle, ktlint and dependency-order checks. The application passed v1/v2 signature verification and 16 KiB ZIP alignment, with the same registered debug signing fingerprint.
- Yandex's public client metadata specifies the LoginSDK Android callback, not the original verification-code page. Its public `assetlinks.json` lists the exact APK package and signing fingerprint. After installation, Android reports this callback domain as `verified`.
- Twelve isolated tests passed on the connected Android 13 phone: actual player-layout notice hide/reopen timing, polling/settings separation, fresh-check/retry text and diagnostics separation, entry-screen recreation without automatically opening a browser, internal external-account handoff without provider URL forwarding, single app-owned custom-scheme/HTTPS callback resolution with private SDK delegation, encrypted fake-token isolation/indefinite expiry, two embedded WebView navigation/page/history/frame tests with synthetic callbacks, Android browser-intent/PKCE routing, encrypted custom-scheme session restoration without stale-HTTPS erasure, and delivery of both implicit Android callback intents through the actual exported activity. The last test intercepts private redemption before it can open the owner's store; the session/token tests use isolated directories and fake values. None of these tests authenticates the owner or reads account inputs/cookies/tokens.
- The owner reported eventual successful sign-in after Google login, Back, and then an app sign-in option, followed by a failed browser-only attempt ending on an ordinary account page. The first independent browser PKCE attempt then reached Yandex's HTTPS landing page reporting that the app was not installed, without a callback reaching the APK. Safe application diagnostics subsequently showed embedded OAuth validation and token saving, not browser delivery. Android now resolves both callback forms to `VotOAuthCallbackActivity`; the browser button requests the custom scheme accepted by the anonymous continuation check. The new APK was installed without clearing credentials. The owner then confirmed browser return and completed sign-in after this update. No temporary code from the chat was opened or redeemed by tools.
- The first instrumentation run found an incomplete test theme and an incorrect assumption that Android applies path matching to an authority-less custom scheme. Tests now use a full NewPipe theme and check native scheme matching plus HTTPS callback path matching. The SDK separately validates the OAuth state; scheme resolution is not token acceptance.

The debug package ID is `org.schabi.newpipe.debug.mycode`, version 0.29.1. This is a debug-signed prototype, not a production release.

On the connected Note 13 Pro running Android 13, opt-in live tests downloaded 117,526 bytes of actual source audio for `jNQXAC9IVRw`, obtained a standard translation from Yandex and loaded/played the translated track in Android ExoPlayer with test volume set to zero. The standalone audio player accepted pause, seek and speed changes. This verifies the source download and translation/audio path for one video, not all videos, account access, long upload jobs or full two-player synchronization.

Run the live source/translation tests only when the device owner is not signing in, since instrumentation restarts the application:

```powershell
adb shell am instrument -w -e class org.schabi.newpipe.player.vot.VotLiveIntegrationTest -e votLive true org.schabi.newpipe.debug.mycode.test/androidx.test.runner.AndroidJUnitRunner
```

The separately opt-in `yandexLoginFormLoadsWithoutReadingCredentials` test uses `-e votAuth true`. It checks only that a form exists on a trusted Yandex WebView page; it never reads input values, cookies or OAuth codes. It passed on `passport.yandex.ru` with the connected phone. A later all-tests run timed out on the login test while the phone was asleep; rerunning that test after the owner unlocked the phone passed. It does not authenticate an account. `encryptedLoginSessionSurvivesStoreRecreation` passed its Android Keystore encryption/restoration/cleanup checks in an isolated temporary directory with a fake token, without reading or changing the owner's account store.

`browserShareIsResolvedByAndroidWithoutAnOAuthCode` checks the legacy native share target registration for text, excluding image shares, without inspecting or redeeming a real account code. The new LoginSDK flow needs an account-owner acceptance test, not this legacy Share action.

Device acceptance checks:

1. Open an English YouTube video and tap Translate; verify Russian voice-over begins at the current video position.
2. Pause/resume, seek forward/backward, change speed and repeat the video; verify both tracks follow.
3. Mute/unmute and stop translation; verify original volume is restored.
4. Change video while requesting translation and while playing voice-over; verify old requests and audio stop.
5. Test a fresh video requiring source audio upload and verify the upload is confirmed.
6. Test network interruption, background/popup playback, headphones and audio-focus loss on a real device.

The owner confirmed browser return and completed sign-in after the custom-scheme update. Lively voice availability, other external providers, full two-player synchronization and the remaining acceptance scenarios are not established by that sign-in or the automated checks above. The new accepted-job HTTP 400 recovery is covered by simulated protocol tests, not a new live long-running translation acceptance test.

## Audio Stall Recovery (2026-10-14)

Synchronization still runs every 250 ms, but also monitors actual audio-position movement. A frozen ready player is no longer reported as playing after one second without progress while the video advances. After three seconds, recovery seeks to the current video position; if that fails, the next recovery recreates the audio player using the cached translation URL, without issuing a new translation job. Persistent failure restores original audio and shows a retryable error.

Automatic drift corrections require advancing audio and a settling interval. Buffering is allowed fifteen seconds before recovery, rather than repeatedly seeking every tick. Explicit video seeks remain immediate, including while paused or buffering. Pause, a stationary main player and the natural end of a shorter translation do not trigger a recovery loop. Seek-induced position jumps do not count as successful playback, and stale callbacks from released audio players are ignored.

The recovery notice uses the same three-second hide/reopen policy. Original audio is only ducked while unmuted translated audio is actually playing and not marked stalled.

Fifty-nine Android-module JVM tests and five focused application account-result tests passed. Sixteen new regression cases cover frozen/stopped audio, bounded recovery and seek masking, buffering, explicit seeks, pause, main-player stalls, different speeds, natural/premature ends, recovery-budget reset and notice timing. Application and instrumentation APKs built with style checks; the application passed signature and 16 KiB alignment checks. These simulated-clock unit tests and compilation do not establish that the owner's intermittent device stall is resolved; device acceptance remains necessary.
