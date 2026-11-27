# Yandex sign-in: developer setup only

End users sign in with their own accounts. No user token, password or client secret
is embedded in the APK. Translation still uses the original bundled VOT engine.

## Register the Android client once

Create an application **For user authorization**, not **For API access/debugging**:
https://oauth.yandex.ru/client/new/id/

The existing VOT API client's fixed `verification_code` redirect cannot be edited
or used as a LoginSDK Android callback. Do not delete that client or change the
userscript's configuration. See:
https://yandex.ru/dev/id/doc/ru/register-api
https://yandex.ru/dev/id/doc/ru/register-auth

For the current debug-signed prototype, choose the Android platform and enter:

```text
Android package name: org.schabi.newpipe.debug.mycode
SHA-256 fingerprint:
FB:7F:23:CE:88:A6:B0:6C:F7:BD:78:32:75:BF:01:AB:C1:56:16:31:C4:2F:B6:46:FB:84:6A:60:B0:CD:D3:06
```

The package and public signing fingerprint were verified against this APK. The
prototype is not published in Google Play; do not enter another application's
store URL. A production APK must use its actual stable package/signing key and
matching Yandex registration, not this machine's debug certificate.

Request only data genuinely needed by the application. Do not copy the old
Yandex.Direct scope merely to obtain a token. The undocumented translation
service's acceptance of a new client's token and lively voices must be tested
with a real account; a successful sign-in alone does not prove that entitlement.

## Build with the public Client ID

This checkout's `gradle.properties` includes the public Client ID supplied by the
developer: `ea157b0f1926441f98577deaffac0a35` (YoutubeAndroid). Debug/continuous builds
use it automatically. Signed release uses the separate client documented below.
For a separately registered debug application, override it:

```powershell
.\gradlew.bat :app:assembleDebug '-PvotYandexClientId=<PUBLIC_ANDROID_CLIENT_ID>' '-Pandroid.overridePathCheck=true' '-DskipFormatKtlint=true' --console=plain
```

The Client ID is public. Never pass a client secret, user token or password. The
build rejects the known fixed-callback VOT API Client ID for LoginSDK.

With an explicitly empty `-PvotYandexClientId=` for debug or
`-PvotYandexReleaseClientId=` for release, that APK displays a configuration notice and disables
the SDK entry/callback activities. It does not send users to a knowingly invalid
SDK redirect that would produce HTTP 400. Legacy direct Yandex sign-in remains
available; manual browser sharing is not the default sign-in route.

## Expected user experience

1. Open voice-over settings and tap Sign in to Yandex.
2. No browser opens automatically. Choose the first, embedded option for direct
   Yandex sign-in, or the browser option for Google and other external accounts.
   The embedded option uses NewPipe's PKCE WebView/native exchange with this
   registered Android client, not LoginSDK's WebView. The browser option opens
   an Android Custom Tab with NewPipe's own persisted PKCE session; it does not
   silently fall back to the SDK WebView when Firefox is the installed browser.
   It requests the existing Android custom-scheme return
   `yx<clientId>:///auth/finish?platform=android`; the embedded path keeps HTTPS.
3. The separate Yandex app option selects a supported, signature-verified Yandex
   application. This option still uses the SDK's fallback rules when none is
   available; use the explicit browser option for Google/external accounts.
4. After approval, the embedded entry intercepts the callback and exchanges its
   code natively. The browser callback reaches NewPipe's own Android callback
   activity, restores the active PKCE session and exchanges the code natively.
   The native-app option receives an SDK result. No code copying or Share action
   is needed on these configured paths. A normal Yandex account page is not
   evidence that the app received an OAuth result.
5. The token is encrypted with Android Keystore and reused until expiration,
   revocation, or local sign-out. No other installation receives it.

No supported Yandex app was installed on the connected test phone when checked.
Consequently, its native-app option will fall back to a browser unless that changes.
The translation engine and playback never use the browser.

Both Android callback forms are handled once by `VotOAuthCallbackActivity`, not
by competing app/SDK intent filters. The native SDK's implicit fragment fallback
is forwarded explicitly to its private callback and original state validator.
Firefox is excluded by LoginSDK 3.1.3's Chrome Tab strategy, which motivated the
independent PKCE browser route. No browser cookies or account inputs are scraped.
The first browser PKCE test reached Yandex's HTTPS page saying the app was not
installed, without handing off to the verified installed APK. The browser now
requests the SDK's native custom scheme instead. An anonymous Yandex request
accepted and retained this exact redirect with PKCE S256; this does not prove
authenticated code delivery or token redemption. No new developer setting was
requested. The APK does not override browser preferences or consent; accept any
browser/Android prompt to open NewPipe. Firefox's HTTPS app-link settings are
documented here:
https://support.mozilla.org/en-US/kb/set-firefox-android-open-links-native-apps

Official SDK behavior:
https://yandex.ru/dev/id/doc/ru/mobileauthsdk/android/3.1.3/sdk-android-methods

The registered public Client ID has been supplied. Public callback metadata and
`assetlinks.json` match the APK; the connected phone reports the Android callback
domain as `verified`. The owner reported eventual sign-in via Google, Back and
another app option, but later reported that the browser-only path ended on an
account page without returning. This does not establish a reliable single-path
return or lively voice availability. After the custom-scheme APK update, the
owner confirmed on 2026-10-14 that the browser returned to NewPipe and sign-in
completed. This owner-reported acceptance does not establish other providers
or translation-service/lively-voice entitlement. Fake-callback/token tests
establish routing, result handling, encryption, session restoration, isolation
and expiry only; no temporary code from the chat was redeemed by tools.

## Signed release package

The release-only `votYandexReleaseClientId` in `gradle.properties` is
`2aef75bca12c4395a2ed3858896e008c`, supplied by the owner on 2026-10-15.
It does not replace debug's `votYandexClientId`. All three Android settings
(BuildConfig, the SDK-enabled resource and callback manifest placeholders)
are selected together for each build type. GitHub Actions optionally overrides
release with `VOT_YANDEX_RELEASE_CLIENT_ID`, never the generic debug variable.

The release APK uses `org.schabi.newpipe.vot` and its own permanent certificate:

```text
SHA-256:
D2:E4:68:52:AC:60:2F:CF:95:39:AA:33:6A:F3:58:AC:A0:FB:31:F9:CC:23:CB:C8:E3:19:4F:7B:E5:7F:83:1C
```

Register this package/certificate as an additional Android application for the
configured OAuth client, or register a separate release client and build with
its public `votYandexReleaseClientId`. Keep the debug registration when using both.
Each end user still signs into their own account; only the developer registers
the package/certificate. Do not upload the private keystore or its password.
The release starts with its own account store and does not copy debug tokens.
With one Client ID, two installed variants may both handle its custom callback;
select the variant that started sign-in, or use distinct client IDs.

This certificate was checked against the locally built signed APK. On 2026-10-15
the owner confirmed that the new client registers this release package/fingerprint.
Real release sign-in acceptance is still required; successful debug sign-in does
not establish release sign-in. See [RELEASE_BUILD.md](RELEASE_BUILD.md).
