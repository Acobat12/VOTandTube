# SponsorBlock

Enable Settings > Video and audio > SponsorBlock > Automatically skip segments.
Only sponsorships are selected by default; eight skip categories are available.
An empty selection disables all requests and skipping. The feature is off on a
fresh installation. It does not require Yandex login or VOT to be enabled.

The native controller requests the official SponsorBlock API over HTTPS using
the current YouTube video ID and selected categories. It sends no Yandex token,
cookies, user ID, watch-time reports, votes or submissions. Disabled means no
SponsorBlock requests. Non-YouTube content and live streams are ignored.

Responses are size-limited and requests time out after 12 seconds. A 404 means
no segments, not a playback error. Failed requests never stop the main player;
toggle the feature to retry. Successful responses (including
empty results) are held in memory for up to 30 minutes, at most 16 entries per
player instance. Old requests are cancelled and stale callbacks are rejected
after a video/category change, disabling, or player teardown.

Finite, valid skip ranges are sorted and merged. Segments with a known recorded
video duration differing by more than three seconds are ignored to avoid using
boundaries from another edit. While playback is running,
the controller checks the current position every 250 ms and seeks to the end
of the matching range, bounded by the actual video duration. Paused playback
is not moved. Seeks use exact boundaries and notify the existing VOT listener,
so translated audio follows the normal player seek path. Background and popup
players use the same controller. External players are not supported.

Short messages distinguish ready, no segments, skipped and unavailable states.
This first version does not implement segment submission/voting, timeline
coloring, manual-skip mode, undo, or local saved-time statistics. Community
segment boundaries can be inaccurate; the feature can be disabled at any time.

Uses SponsorBlock data licensed under CC BY-NC-SA 4.0 from
https://sponsor.ajay.app/ . API documentation:
https://wiki.sponsor.ajay.app/w/API_Docs . No SponsorBlock extension source code
is bundled; this client integration is part of the GPL application source.

JVM coverage: category/action filtering, invalid payload entries, range merging,
millisecond conversion, boundary and seek-inside behavior, unknown duration,
video-end clamping, empty results and malformed root responses. Live device
acceptance must also cover queue transitions, setting changes during a request,
offline playback, and simultaneous translated audio.

Run the JVM regression suite without accessing an Android account:

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*SponsorBlockSegmentsTest' '-DskipFormatKtlint=true' --console=plain
```

Manual API smoke test during development returned HTTP 404 for an unmatched
video, and HTTP 200 with two `music_offtopic` / `skip` ranges for the public
video `kJQP7kiw5Fk`. This confirms the endpoint and payload format, not full
player/device acceptance or the continuing availability of those segments.
