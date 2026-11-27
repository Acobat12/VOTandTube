# HTTP 403 Stream Refresh

Code 1019 device logs showed HTTP 403 in YoutubeHttpDataSource while reading
the main YouTube stream, not SponsorBlock or the translation service. The
reported video was https://www.youtube.com/watch?v=wtbZUJtjN0Q .

The code 1020 checkpoint (included in release 1022) evicts the current stream-info cache entry on a bad HTTP status and
performs bounded automatic re-extraction for YouTube HTTP 403: immediately,
then after 5 seconds, then after 15 seconds. A successful prepare or repeated
metadata update of the same video does not reset the budget. After exhaustion,
the ordinary visible playback error is retained; no infinite retry loop.

Queue, current video and ExoPlayer identity are checked before a delayed retry.
Retries are cancelled on reload, video synchronization and player teardown.
The latest position is stored at retry time; the existing player preserves
play/pause state, speed and volume. An explicit manual restart or a different
video gets a fresh budget. No Yandex login/token changes are involved.

The VOT controller recognizes a temporary absence of StreamInfo for the same
queue item. It pauses translated audio and reports READY, instead of discarding
the translation or allowing audio to run while the main source reloads. A
different queue item or ExoPlayer still stops the old translation.

This can handle stale or expired URLs, including recovery after a network change.
It does not guarantee access to a stream YouTube continues to reject, nor
solve all VISIONOS poToken restrictions. No SABR/WebABR implementation is added.
Relevant upstream discussion:
https://github.com/TeamNewPipe/NewPipe/pull/13875 and
https://github.com/TeamNewPipe/NewPipe/issues/13824 .

Five pure JVM tests cover retry bounds/backoff, same-video metadata refresh,
different videos/services, unrelated HTTP statuses and explicit reset.

An experimental reflection-only network probe could not resolve optimized
extractor APIs in the minified release. It did not obtain stream results, was
removed from source, and its helper package was uninstalled from the phone.
It must not be counted as a successful network or playback acceptance test.

The later screenshot reports a sign-in / bot-confirmation challenge during
extraction, which is distinct from a stale playback URL. Neither that response
nor an HTTP 403 by itself proves an IP ban. English/Russian error messages now
describe the rejected app request without asserting that the video or IP is
blocked. Browser playback can use a different session/client. The VOT-only
proxy does not route YouTube extraction, video playback or YouTube sign-in.

During device UI acceptance, a public test video still produced the extraction
challenge, while a different current YouTube video played and a user-started
VOT job downloaded source audio. Access is therefore not uniformly broken.
The originally reported video is not confirmed fixed. At review time the two
commits after the pinned extractor 3313901108f0f52df68c28a04d88c2891f9c400b
only update Gradle/checkstyle, so no unverified extractor upgrade was applied.
