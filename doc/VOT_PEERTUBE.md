# FramaTube / PeerTube Translation (Code 1026)

This integration adds VOT voice-over translation to NewPipe's existing PeerTube
player. It does not add a separate video extractor, browser, userscript or
server. Release identity, signing certificate and Yandex OAuth client are unchanged.

## Source Findings

The supplied original VOT checkout uses `VideoService.peertube`, not a separate
"FrameTube" service. Its `src/runtime/videoData.ts` uses the current instance
origin; `@vot.js/ext/dist/helpers/peertube.js` normalizes `/w/<id>` and
`/videos/watch/<id>` to `/videos/watch/<id>`. The ordinary VOT/Yandex client then
submits that canonical page URL. This is not a custom raw-media backend request.

NewPipe Extractor already supports PeerTube (service ID 3), including FramaTube
as its default instance. The APK keeps the same pinned extractor artifact:
`3313901108f0f52df68c28a04d88c2891f9c400b`. No client-profile or SABR changes are
needed for PeerTube playback.

## Implementation

- A shared native video reference carries service, instance-scoped canonical
  page URL and video ID. Cache/current-video keys include both service and origin;
  identical UUIDs on different instances cannot reuse each other's translation.
- `/w/`, `/videos/watch/`, `/videos/embed/` and `/videos/` paths normalize to the
  watch URL. UUIDs and case-sensitive 22-character Base58 IDs are supported.
  Query strings/fragments are not forwarded. Scope is public HTTPS DNS instances,
  default port, finite videos; no credentials, literal IPs or local HTTP instances.
- The TypeScript engine uses the same PeerTube host and path format as original
  VOT. It reuses normal signing, polling, languages, voices, account token handling,
  reprocessing and the optional existing Worker route. Proxy remains off by default.
- PeerTube duration and language come from existing extractor metadata. Source
  audio selection/download based on YouTube itags remains YouTube-only.
- If Yandex asks the client to upload PeerTube source audio, the engine returns
  `SOURCE_AUDIO_UNSUPPORTED` with a specific localized explanation. This prototype
  does not pretend to implement that upload or indefinitely report a fake download.
- Both services use the same translated-audio player and master-video clock.
  The user-confirmed code-1025 synchronizer and indexed MP3 media source are
  byte-for-byte unchanged, protected by a regression hash test.

The last point preserves an implementation, not a claim that every PeerTube
translation has already been acceptance-tested on a device.

## Live Checks (2026-10-16)

Public test video:
<https://framatube.org/videos/watch/235ee983-50f8-4550-9721-febad9b64203>.
The public API returned duration 2714 seconds, language `de`, a public finite
video, one file and one streaming playlist.

The actual pinned NewPipe Extractor on the desktop obtained 5 audio and 9 video
streams, service ID 3, duration 2714 and language `de`. API, captions, chapters,
storyboards and related-video search requests returned HTTP 200.
The same extractor executed over the phone's own Android network returned the
same stream counts, duration and language; all those API endpoints returned 200.

An anonymous, opt-in probe executed the built Android VOT bundle and the real
native-equivalent HTTP/Worker envelope. Direct desktop translation returned
HTTP 402; no universal diagnosis is inferred from that single request. With
the optional Worker, session creation and translation returned HTTP 200 and
status 2 (waiting, estimate 136 seconds). A later bounded request returned
status 1 and a successful translated-audio result. A bounded 4096-byte audio
range check returned HTTP 206, `audio/mpeg` and a valid MP3 header. This confirms
server-side completion and real audio bytes, not yet audible playback on Android.
The probe does not print
session values, signed audio URLs or account data and stops before long polling.

Reproduce the bounded anonymous queue check from `vot-engine/`:

```powershell
node scripts/probe-peertube.mjs --live --proxy
```

Native build, automated test totals, APK identity and device acceptance results
are recorded in [RELEASE_BUILD.md](../RELEASE_BUILD.md). A successful server
response or a unit test is not a substitute for listening/seek/pause acceptance.

## Changed Files

- `vot-android/.../VotVideoReference.kt`, `VotEngine.kt` and reference/runtime tests.
- `app/.../player/vot/VotVideoReferences.kt`, `VotPlayerController.kt` and adapter tests.
- `vot-engine/src/runtime/android/engine.ts`, its protocol tests and opt-in probe.
- Generated `vot-android/src/main/assets/vot/engine.js`; catalog unchanged.
- English/Russian `vot_strings.xml`, version code, branding regression checks,
  extractor diagnostic harness and documentation.

No new dependencies, OAuth scopes, manifest handlers or permissions were added.
OAuth, proxy routing allowlists and the YouTube access selector were not modified.

## Primary Sources

- [FramaTube: PeerTube instance information](https://framatube.org/about/peertube).
- [Public metadata for the test video](https://framatube.org/api/v1/videos/235ee983-50f8-4550-9721-febad9b64203).
- [NewPipe Extractor, pinned source](https://github.com/TeamNewPipe/NewPipeExtractor/tree/3313901108f0f52df68c28a04d88c2891f9c400b).
- Supplied original VOT source and its installed `@vot.js/ext` PeerTube helpers.
- [VOT client source](https://github.com/FOSWLY/vot.js).
