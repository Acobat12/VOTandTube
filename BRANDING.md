# VOTandTube

VOTandTube is the display brand of the NewPipe/VOT Android fork. The standalone
source directory keeps its existing name so external paths and optional linked
Node dependencies are not broken.
Internal `voxora_*` resource identifiers and artwork filenames are retained;
they are not user-facing names. The displayed name is VOTandTube.

## Compatibility

- Release application ID: `org.schabi.newpipe.vot` (unchanged).
- Android namespaces and component names: unchanged.
- Release signing key: the existing private `newpipe-vot` key, never regenerated.
- Certificate SHA-256: `D2:E4:68:52:AC:60:2F:CF:95:39:AA:33:6A:F3:58:AC:A0:FB:31:F9:CC:23:CB:C8:E3:19:4F:7B:E5:7F:83:1C`.
- Release Yandex client: `2aef75bca12c4395a2ed3858896e008c` (unchanged).
- Debug Yandex client: `ea157b0f1926441f98577deaffac0a35` (unchanged).
- Database names, preference keys, notification channel IDs, account encryption,
  OAuth callbacks, player and translation engine: preserved.
- Version code increased to 1031, so the signed APK can upgrade earlier releases.

Launcher/adaptive/monochrome icons, startup splash, drawer artwork, theme colors,
notification artwork and user-facing labels use VOTandTube. NewPipe attribution,
GPL license, VOT MIT copyright/license and other open-source notices remain.
The automatic Keep Android Open dialog and its resources have been removed.
No Android/Play Protect system controls are changed.

## Project Metadata

`buildSrc/src/main/kotlin/ProjectConfig.kt` holds `VOT_APP_NAME`,
`VOT_PROJECT_URL` and `VOT_AUTHOR_NAME`. Repository and author are deliberately
blank until the owner supplies real values. GitHub/report buttons are hidden
when the project URL is blank. There is no invented repository or donation link.
Error logs can still be copied or shared after user review.

The official NewPipe update feed remains blocked for this package. Its controls
are hidden, including in the settings search. An independent release must not
be offered the upstream APK. No fork auto-update service is claimed here.

## Build and Verify

Use the same private signing properties described in `RELEASE_BUILD.md`:

```powershell
node --test scripts/test-branding.mjs
.\scripts\Build-Release.ps1
```

The helper also creates `VOTandTube-0.29.1-code1031-release.apk` beside Gradle's
`app-release.apk`. GitHub Actions publishes a VOTandTube-named artifact and SHA-256
file, and checks the signer against the existing public certificate fingerprint.
Never rename a keystore or regenerate a key just because the display name changed.

## Device Acceptance Still Required

Source/unit tests and APK inspection cannot prove live Yandex service access.
Before public distribution, test upgrading the prior release without clearing
data, fresh install, light/dark/black themes, YouTube links, browser/embedded
OAuth return, standard/lively voices, seeking, pausing, background playback,
audio recovery and notifications on Android.

SponsorBlock automatic skipping is now implemented as a native player component.
It is opt-in under Settings > Video and audio and supports eight categories.
See `doc/SPONSORBLOCK.md` for privacy, limitations and testing.
