# media.ccc.de: Canonical Translation Route (Code 1026)

## Cause

In the supplied original VOT checkout (`voice-over-translation-direct - copy (3)`,
displayed with its original Russian directory name), `resolveCustomSiteVideo()`
had no CCC branch. Its generic resolver preferred a performance-resource MP4
or `video.currentSrc`, returning that URL as both `url` and `videoId`.

`VideoManager` unconditionally entered DOM fallback for host `custom`. It
preferred that resolved file over the page and classified page-scoped IDs as
replaceable. Consequently `translateVideoYDImpl()` received an MP4 and selected
its local-file workflow. `scheduleRetry()` then reused the already-wrong data.
The HTTP layer was not the root cause.

The standalone Android engine did not contain those DOM functions: before this
change it accepted only YouTube and PeerTube. CCC playback already existed in
NewPipe Extractor, but its translation route was not connected. Both code paths
are addressed, rather than claiming that browser logs came from the APK.

## Changes

`CccHelper` recognizes only public HTTPS `media.ccc.de/v/<slug>` pages. It
removes query, fragment and optional trailing slash. CDN mirrors, raw files,
credentials, other hosts, nested paths and non-default ports are rejected.
The same small helper is present in the Android source distribution and the
original browser VOT checkout; neither requires a new dependency.

The browser runtime returns CCC page identity before generic helpers. The
custom resolver also handles CCC before direct-source discovery. VideoManager
preserves the canonical page and skips generic DOM fallback for CCC. The
translation handler keeps it before local-file/custom-link/cached-upload
normalization on every initial request and retry. Existing wait/cancel logic
is not changed. No player source, `currentTime`, `location` or fragment is mutated.

Android uses internal service ID `ccc`, mapped only from NewPipe's existing
`ServiceList.MediaCCC` (ID 2). This is not a new Yandex service identifier.
The wire-facing VOT data is:

```json
{
  "host": "custom",
  "url": "https://media.ccc.de/v/all-systems-go-2026-440-binfmtbpf",
  "videoId": "https://media.ccc.de/v/all-systems-go-2026-440-binfmtbpf",
  "duration": 1523,
  "isStream": false
}
```

The normal signed protobuf POST to
`https://api.browser.yandex.ru/video-translation/translate` contains that page
in its `url` field, with selected languages/voice options. `videoId` and `host`
are client routing metadata, not invented protobuf fields. The optional Worker
uses the same signed bytes and existing native JSON transport envelope.
No automatic fallback to a raw MP4/WebM URL exists.

Playback still uses the MP4/WebM chosen by NewPipe. Its media URL is not used
as translation identity. Cache keys include service and canonical page, so
changing talks cannot reuse another talk's translation. YouTube/PeerTube paths
are retained; SoundCloud/Bandcamp extraction is untouched and no new Android
translation support is claimed for those audio-only services.

Debug-only CCC diagnostics show canonical page/translation URLs, sanitized
playback URL (without query/fragment), and VOT host/request URL. They do not
include OAuth tokens, cookies or signing headers. Release input disables the
new engine diagnostics.

## Verification

- Browser helper tests: fragment, query, trailing slash, unrelated services and
  mirrors, page changes, plus source-level guards before generic/cached fallbacks.
  These last guards are structural checks, not a live browser playback test.
- Android engine tests decode actual signed protobuf requests, including
  WAITING followed by HTTP 400 and completion, voice/Worker options, page changes,
  and rejection of MP4/CDN substitution before any network request.
- Native reference/adapter tests cover canonical identity, other services and
  rejection of direct files; the actual QuickJS bundle runs without a browser URL API.
- Existing YouTube, PeerTube, OAuth result, proxy, retranslation, synchronization,
  MP3 seeking, YouTube access and SponsorBlock regression tests are retained.
- No changes to `applicationId`, release certificate, OAuth client, SABR/WebABR
  or the byte-for-byte code-1025 synchronizer/indexed MP3 source.

Live check on 2026-10-16 used the example talk. Public CCC metadata returned
length 1523, language `eng`, eight recordings. The pinned extractor obtained
six video and two audio streams, language `en`, without changing format selection.
The same real extractor probe on the connected Android 13 phone returned the
same stream counts/duration/language and HTTP 200 from both CCC API endpoints.

The anonymous real-bundle Worker probe first returned HTTP 200, status 2 and
131 seconds remaining. A later request using the same canonical page returned
status 1 and `translated: true`. The returned audio endpoint responded HTTP 206
to a bounded range request: `audio/mpeg`, 4096 inspected bytes, valid MP3 header.
Thus this check is not limited to a waiting response or a mock request.
It does not by itself prove audible playback/semantic alignment on Android,
nor universal support for every CCC talk. Direct-route and signed-in lively
end-to-end acceptance are separate checks; proxy is not silently enabled.
The separate anonymous direct-route desktop request returned HTTP 402, just as
the PeerTube probe did. This is a service/network result, not evidence that
the page was replaced with MP4. Its cause is not inferred from one request.

Device acceptance, 2026-10-16: after installing code 1026, the user confirmed
that the CCC translation is audible and synchronized. This confirms the tested
talk/session. Pause/seek recovery, PeerTube listening and signed-in lively
voices were not separately confirmed by that response.

Reproduce from `vot-engine/` (no credentials, no signed URLs printed):

```powershell
node scripts/probe-peertube.mjs --live --proxy --check-audio 'https://media.ccc.de/v/all-systems-go-2026-440-binfmtbpf#t=10'
```

APK build, signature and device acceptance results are in
[RELEASE_BUILD.md](../RELEASE_BUILD.md).

## Changed Files

In this standalone Android source tree:

- `vot-engine/src/core/customResolvers/ccc.ts` and `src/runtime/android/engine.ts`.
- `vot-engine/scripts/test-android-engine.mjs`, `scripts/probe-peertube.mjs`.
- `vot-android/.../VotVideoReference.kt`, `VotEngine.kt`, reference/runtime tests,
  and rebuilt `src/main/assets/vot/engine.js` (catalog unchanged).
- `app/.../player/vot/VotVideoReferences.kt`, `VotPlayerController.kt`, adapter tests,
  English/Russian `vot_strings.xml` and branding regression hash.
- `scripts/youtube-audit/ExtractorProbe.java`, `Run-ExtractorProbe.ps1` diagnostics.
- README/release/feature documentation. Combined PeerTube/CCC release code is 1026.

In the original browser VOT checkout:

- `src/core/customResolvers/ccc.ts` (new helper).
- `src/runtime/videoData.ts` (early canonical identity/data).
- `src/core/customSiteResolvers.ts` (before generic media resolution).
- `src/core/videoManager.ts` (preserve CCC route).
- `src/core/translationHandler.ts` (canonical route before local/cached workflows).
- `scripts/test-ccc.mjs` (four isolated tests).

Unrelated pre-existing edits/deletions in that checkout were not reverted.
Its complete browser/userscript build is not claimed; the requested APK is built
from the standalone source tree, not from its unrelated deleted modules.

Primary source: [the public CCC talk page](https://media.ccc.de/v/all-systems-go-2026-440-binfmtbpf)
and [its API metadata](https://api.media.ccc.de/public/events/all-systems-go-2026-440-binfmtbpf).
