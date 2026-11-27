# VOT Settings and Optional Proxy

Release 1028 retains the four native settings cards introduced in 1022:
languages, voices/account, volumes and advanced options. The content scrolls;
the Translate/Enable, Stop/Cancel and Close actions remain below it (they also
scroll on very short screens or extra-large font settings). Selectors
stack on very narrow layouts or large font scales. Theme attributes determine
surface, text and accent colors. No WebView or decorative replacement controls
are involved.

Start still applies the selected options through Player.startTranslation.
Stop still calls Player.stopTranslation and is enabled for an active request or
translation. Close only dismisses the dialog. The account button retains the
existing login activity and logout handlers. Volume changes have the same
apply-on-start behavior as before. The cache-bypass checkbox remains per-request.
Existing source/target/voice/volume preference keys and encrypted accounts are
unchanged; only a new optional `proxy` boolean is added, default false.

## Original VOT Mechanism

The original VOT checkout selects VOTWorkerClient when translateProxyEnabled
is set. The client posts the same protobuf bytes and signed headers to
`vot-worker.kload.workers.dev` as JSON `{headers, body: number[]}`, retaining
the original method and endpoint path. Its mode-2 audio proxy rewrites only:

```
https://vtrans.s3-private.mds.yandex.net/tts/prod/
https://vot-worker.kload.workers.dev/video-translation/audio-proxy/
```

Release 1028 uses the API-only mode, not the original mode-2 MP3 rewrite.
`VotApiEndpoint` selects one base URL in native code and passes it as the VOT
client's host. This APK reuses the Worker wire protocol through androidFetch and VotWorkerTransport, rather than replacing the
enhanced VOT client and losing its polling/HTTP-error recovery. Signing,
sessions, ordinary/lively voice options, chunk upload and translation polling
continue through the existing engine. Returned translation URLs remain unchanged
in memory and at playback; audio uses exactly the server-provided address.
The native RequestBody streams the JSON envelope to OkHttp. A full 5,295,308-byte
chunk is not expanded into a JavaScript number array or a large JSON string
inside the 128 MiB QuickJS heap; its original chunk size/protocol is unchanged.

Native request validation allows only HTTPS, the selected exact host, and
`/session/create`, `/video-translation/translate`, `/video-translation/audio`.
Credentials in URLs, nonstandard ports, query/fragment redirects and other
paths are rejected. Both API modes reject HTTP redirects and have no HTTP cache. No application
proxy/VPN, browser injection, SABR or WebABR implementation is added.

## Privacy and Scope

The switch defaults to off; a user's previously saved choice is retained. Enabling it requires a
visible confirmation. The Worker is a third-party service from the original
project, not a server operated by this APK's owner. It receives translation
API requests, video URLs and submitted source-audio chunks, not ready MP3 downloads.
For lively voices it also receives the Yandex token inside the original VOT
header envelope. Do not enable it unless you trust that service. The choice
is applied and saved when starting translation, as with the other options.

YouTube extraction/playback, source-audio download from NewPipe stream URLs,
SponsorBlock and OAuth login/token-exchange requests stay on their existing
direct paths. The proxy cannot fix a YouTube sign-in challenge. Ready audio
uses the URL returned by the server regardless of the API mode.
Transport selection does not change translation synchronization or voice mode.

## Request Identity and Reprocessing (1023)

The local translation key includes the exact API base URL, video, languages and voice
mode. A route change cannot bypass the API by reusing old audio. An explicit new
translation discards the old local result before starting; a failed request
cannot make that old result reappear on the next ordinary start.

The engine first sends bypassCache with the real duration. If the service
immediately returns ready audio or an explicit FAILED translation status, it makes at most one legacy restore attempt
from the original fork's translationHandler: duration + 300, wasStream=true,
bypassCache=false and forceSourceLang=false. The legacy kick fields remain during chunk
upload. WAITING/LONG_WAITING returns polling to the real duration and ordinary
flags; bypassCache is not sent on every accepted poll. A confirmed upload also
clears the initial bypass flag before the next poll. A complete native upload
also permits a subsequent FINISHED result without an intermediate WAITING.
Ordinary/lively voice selection, chosen languages and authorization are retained.

Two immediate FINISHED responses, with no waiting or confirmed upload, produce
REPROCESS_NOT_ACCEPTED, not playback of cached audio. This is a bounded attempt,
not a promise to delete Yandex's server-side cache or prove newly generated audio.

Settings show selected-but-not-sent versus observed OkHttp calls, the API host,
call count, endpoint and HTTP response/network failure. Memory reuse is explicitly
marked. The audio route is shown separately as the unchanged server address
(without exposing the signed URL). These diagnostics do not re-open the compact three-second notice.
Debug VotNetwork logs additionally include the frozen proxy flag, API base,
session/translate URLs, actual allowlisted request URL and cache hit. These
API URLs never contain video IDs, queries or credentials. Existing network
events contain only host, endpoint enum, phase and HTTP code. No audio URLs,
headers, tokens or request bodies are logged by this routing diagnostics.
No automatic fallback to direct transport occurs when the proxy fails.

Changing the switch alone leaves an active translation on its old endpoint.
Pressing Translate/Enable cancels that cycle and starts a new one; the new
endpoint cannot reuse the previous endpoint's local result or VOT session.
The API may legitimately return the same server-cached MP3 for both routes.

Current implementation, complete changed-file list and live limitations:
[API proxy verification, code 1028](VOT_PROXY_1028.md).

## Historical Verification (1022/1023)

The engine's 36 Node tests include original signing/voice/upload/poll cases and
four Worker bridge cases using synthetic data only. TypeScript type checking
passes. Five native routing tests cover default-off behavior, host/path scope,
unrelated services, URL variants and signed audio URL preservation. These tests
are accompanied by four envelope/streaming tests (including a full-size native
chunk) and a real QuickJS binary-bridge test in proxy mode.
Ten additional JVM tests cover route-aware cache identity, forced refresh,
request counting, actual OkHttp interceptor events, HTTP/network failures,
scope/privacy exclusions and supported/unsupported audio routes.

A separate live session-create smoke request to the original Worker returned
HTTP 200 with a valid protobuf session. It sent no account token or video/audio
content. This is not proof of real-account translation or end-to-end playback.

For 1023, the bounded anonymous `vot-engine/scripts/probe-vot.mjs --live --proxy
--reprocess` probe sent a public 19-second video URL, with no account token or
audio content. Session and both translate calls returned HTTP 200. The initial
real-duration bypass request returned FINISHED (1); the single legacy kick
(duration 319, wasStream=true, bypassCache=false) returned AUDIO_REQUESTED (6).
The probe stopped without downloading/uploading audio or polling. A separate
direct bypass probe returned HTTP 402 on translate (session 200). These are
computer-side observations of the real service, not phone-account acceptance.
The manual probe is not part of automated tests and requires explicit --live.

The regenerated engine SHA-256 is
`e9b94d5f28ad2a62148914bc7b090c88eed73fbd2fe3ca7bf281ce485890f3f2`.
Bundled licenses and OAuth catalog entries are retained.

The code 1022 release was installed in place on Android 13. Light-theme
landscape inspection covered all four cards, aligned language values, saved
account/logout status, both percentages, scrolling to enabled active actions,
and the proxy confirmation/cancel flow. The user had already enabled proxy;
the UI check cancelled a draft and closed without Start, leaving that saved
choice and the running job unchanged. Playback paused for inspection was
resumed. Numeric source-audio download progress was visible, not a completed
translated-audio result. No new login/logout or secret inspection was needed.

Further device acceptance should cover narrow portrait/landscape, large system fonts,
light/dark/black themes, all four cards, real spinner selections, both sliders,
account status/login/logout, disabled/active Stop, Close, proxy consent/cancel,
preference restoration and standard/lively translation with seek/pause/speed.
Do not send a saved real-account token through the Worker just to test layout.
