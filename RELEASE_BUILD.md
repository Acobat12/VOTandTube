# Signed Releases / Подписанный Release

Code 1031 extends AUTO metadata and explicit author language declarations: [VOT_AUTO_LANGUAGE_1031.md](doc/VOT_AUTO_LANGUAGE_1031.md).
Code 1030 automatic source language detection: [VOT_AUTO_LANGUAGE_1030.md](doc/VOT_AUTO_LANGUAGE_1030.md).
Code 1029 playback synchronization changes, test scope and device results:
[VOT_SYNC_1029.md](doc/VOT_SYNC_1029.md). Preserve the same release key and package.

Code 1028 API-proxy changes and current verification limitations are documented
in [VOT_PROXY_1028.md](doc/VOT_PROXY_1028.md). Earlier verification sections below
describe their named builds, not end-to-end acceptance of code 1028.

User-facing application name: **VOTandTube**. Technical package, signing alias and
private key directory keep their existing names for update/OAuth compatibility.

Release package: `org.schabi.newpipe.vot`. Debug package:
`org.schabi.newpipe.debug.mycode`. They install side by side; the release does not
overwrite the original NewPipe or delete the debug account/data. It starts with
its own settings and requires its own user sign-in. Keep the release package and
signing key stable for future updates and increase `versionCode`.

The upstream updater only accepts the official NewPipe certificate, so it stays
disabled for this fork. Distribute updates through your own GitHub Releases;
publishing a signed APK does not add an automatic in-app update feed.

## Локальная Сборка На Windows

Нужны JDK 21, Android Platform 37 и Build Tools 36.0.0, как для debug-сборки.
Для текущей VOTandTube ключ уже создан: не создавайте новый, собирайте обновления
с существующим приватным `signing.properties`. Скрипт создания ключа нужен
только при первом выпуске отдельного независимого форка, а не для ребрендинга:

```powershell
# Только для нового независимого форка: .\scripts\New-ReleaseKey.ps1
.\scripts\Build-Release.ps1
```

По умолчанию ключ создаётся в `Documents/AndroidKeys/NewPipe-VOT`, вне проекта.
Используются RSA 3072, срок 10950 дней и alias `newpipe-vot`. Криптографически
случайный пароль хранится в приватном `signing.properties` в той же папке, а не
в исходниках. Windows ACL разрешает доступ только текущему пользователю.
Скрипт никогда не заменяет существующий ключ и не выводит пароль.

Другой путь можно задать через `-KeyDirectory`, а затем
`-SigningPropertiesFile`. Значения `JAVA_HOME` и `ANDROID_HOME` задайте для своего
компьютера. Сам ключ и пароль нельзя терять: сделайте защищённую резервную копию
**обоих файлов**, отдельно от GitHub и открытых архивов проекта. Локальный файл
паролей не шифруется; его защита основана на ограничениях доступа Windows.

Выход Gradle: `app/build/outputs/apk/release/app-release.apk`. Скрипт также создаёт
копию с именем `VOTandTube-<versionName>-code<versionCode>-release.apk` в той же папке.
Для следующего обновления задайте больший код, например:

```powershell
.\scripts\Build-Release.ps1 -VersionCode 1026
```

Скрипт вызывает `:app:assembleSignedRelease`, который отклоняет сборку без ключа,
и проверки стиля. Обычный `:app:assembleRelease` без настроенной подписи по-прежнему
может создать unsigned APK; не публикуйте его. Подписывающие команды используют
`--no-configuration-cache`, чтобы не сохранять конфигурацию с паролями в кеше.

## GitHub Actions

Workflow **Build signed NewPipe VOT release APK** запускается вручную через
Actions → Run workflow, собирает выбранную ветку и сохраняет APK как artifact.
Он не создаёт GitHub Release и не публикует приложение автоматически.
Для API 37 устанавливается пакет SDK `platforms;android-37.0` из репозитория Google.

В Settings → Secrets and variables → Actions добавьте Repository Secrets:

- `VOT_RELEASE_KEYSTORE_BASE64`: base64 содержимого того же `.jks`, не новый ключ.
- `VOT_RELEASE_STORE_PASSWORD`: значение `storePassword` из приватного файла.
- `VOT_RELEASE_KEY_PASSWORD`: значение `keyPassword`; можно не задавать, если оно
  совпадает с паролем хранилища.

Alias задан в workflow как `newpipe-vot`; изменяйте его только если используете
другой заранее созданный ключ. Не храните эти значения в YAML, README, Git,
Issues или чате. Загружайте их только в GitHub Secrets. Декодированный ключ
остаётся во временной папке runner и удаляется после сборки; artifact содержит
только APK и сведения о публичном сертификате.

Release уже использует `votYandexReleaseClientId` из `gradle.properties`.
Для его переопределения можно задать Repository Variable
`VOT_YANDEX_RELEASE_CLIENT_ID`. Это публичный Client ID, не Client Secret и не токен.
Старая переменная `VOT_YANDEX_CLIENT_ID` больше не переопределяет release-клиент.
Защищайте доступ к workflow/веткам: любой код сборки с доступом к Secrets способен
прочитать ключ. Не запускайте подписывающий workflow на недоверенном коде.

Здесь workflow подготовлен, но удалённый запуск и GitHub Secrets автоматически
не настраиваются. Локальная сборка не зависит от GitHub Actions.

## Яндекс Для Release

Client ID разделены, чтобы debug и release не перехватывали возврат друг друга:

```properties
# Debug / continuous
votYandexClientId=ea157b0f1926441f98577deaffac0a35
# Signed release
votYandexReleaseClientId=2aef75bca12c4395a2ed3858896e008c
```

Новый release-клиент предоставлен владельцем 2026-10-15. Владелец подтвердил, что
в нём указаны пакет `org.schabi.newpipe.vot` и сертификат ниже. Это подтверждение
настройки, а не автоматизированная проверка настоящего входа.

Debug-регистрация не покрывает новый пакет и сертификат. Добавьте в настройках
Android-платформы OAuth-клиента `org.schabi.newpipe.vot` и SHA-256 release-ключа,
либо создайте отдельный OAuth-клиент для release. Публичный отпечаток находится
в `PUBLIC_SIGNING_INFO.txt` рядом с ключом и выводится скриптом создания ключа.
Не добавляйте сам `.jks`, пароль, Client Secret или пользовательский токен.

Для ключа, созданного и проверенного в этой сборке:

```text
Package: org.schabi.newpipe.vot
SHA-256: D2:E4:68:52:AC:60:2F:CF:95:39:AA:33:6A:F3:58:AC:A0:FB:31:F9:CC:23:CB:C8:E3:19:4F:7B:E5:7F:83:1C
```

Другой самостоятельно созданный ключ будет иметь другой отпечаток. Настраивается
именно сертификат APK, который вы распространяете, а не ключ каждого пользователя.

Если debug и release используют один Client ID, их Android callback-схемы
совпадают. При установке обеих версий браузер может предложить выбор приложения;
выберите ту версию, в которой начали вход. Отдельный Client ID для release
избегает этой неоднозначности. При отдельном клиенте локальную сборку запускайте
так, сохраняя прежний ключ:

```powershell
.\gradlew.bat :app:assembleSignedRelease '-PvotSigningPropertiesFile=C:/AndroidKeys/NewPipe-VOT/signing.properties' '-PvotYandexReleaseClientId=PUBLIC_RELEASE_CLIENT_ID' --no-configuration-cache
```

Перед публикацией нужна проверка входа и перевода в release на устройстве. R8,
подпись, пакет и набор пользовательских данных отличаются от debug. Рабочий
debug-вход сам по себе не подтверждает работоспособность release-входа.

## English Summary

Keep the private keystore and passwords outside Git. The Windows helpers create
an owner-only key directory and build a signed, non-debuggable release. Use the
same key locally and in GitHub Actions, back it up securely, and increase the
version code for updates. The manual Actions workflow consumes repository
secrets, verifies signing/package/alignment and uploads artifacts only. Register
the production package/certificate with Yandex before relying on release login.

Official signing guidance: [Android Developers](https://developer.android.com/studio/publish/app-signing).
Android package/fingerprint registration: [Yandex ID](https://yandex.ru/dev/id/doc/ru/register-auth).

The Actions workflow pins this project's public D2:E4:68:52 certificate digest.
An independent fork using a different key must intentionally update that public
check and its OAuth registration; VOTandTube updates must retain the existing key.

## Local Verification (2026-10-14)

The signed APK built with R8/resource shrinking and Checkstyle/ktlint/dependency
order checks. Package `org.schabi.newpipe.vot`, version 0.29.1 / code 1015;
non-debuggable, v1/v2/v3 signatures verified against the public certificate above,
and 16 KiB ZIP alignment checked. The original VOT asset and all four QuickJS
Android ABIs are present. The APK is 15,287,192 bytes. Its SHA-256 is:

```text
5d94cff2e34f70ce3bbf62f024d72268102714f9a3cf446d6cf704aec8e9e09e
```

The key helper refused regeneration of an existing key without changing it,
the owner-only directory ACL was checked, and signing validation rejected
missing credentials. PowerShell/YAML/Bash syntax checks passed. GitHub Actions
has not been executed remotely. Release device startup, login and translation
have not been acceptance-tested; the installed debug application was not replaced.

## Current VOTandTube Verification (2026-10-16, Code 1026)

Artifact: `VOTandTube-0.29.1-code1026-release.apk`, 15,277,722 bytes.
SHA-256: `6477fb85c23269f1b4e1ef1eae184061490fb19691bb6f058b62f6cad186b075`.
Package `org.schabi.newpipe.vot`, permanent D2:E4:68:52 certificate, OAuth IDs
and callbacks preserved. Non-debuggable, v1/v2/v3 signatures, 16 KiB ZIP alignment,
four QuickJS ABIs and 126 VOTandTube labels verified in the APK.

Adds [FramaTube/PeerTube translation](doc/VOT_PEERTUBE.md) and canonical
[media.ccc.de translation](doc/VOT_CCC.md). Existing YouTube access selection,
voices, proxy opt-in and byte-identical user-confirmed code-1025 synchronization
and indexed MP3 source are retained. Catalog hash remains unchanged; rebuilt
engine SHA-256 is `4dae229814108841b4954606946550cba59443a96df9e3d97e0f1b046561a9fb`.
Both packaged assets match their source-distribution copies.

Passed 98 VOT JVM tests, 48 selected app JVM tests, 44 engine Node tests and
9 branding checks: 199 project tests. Four additional isolated browser-CCC
tests passed in the original VOT checkout (203 including those). TypeScript
typecheck, Checkstyle, ktlint, dependency ordering and release vital lint passed.
The complete original browser userscript build was not performed.

Actual pinned extractor probes on desktop and connected Android 13 obtained
5 audio/9 video streams for the user's FramaTube video and 2 audio/6 video
streams for the CCC example. Both anonymous real-bundle Worker probes reached
status 1 / translated success after waiting. Their translated audio returned
HTTP 206, audio/mpeg and MP3 headers in bounded range checks. Separate direct
desktop requests returned HTTP 402; direct-route/signed-in lively playback is
not declared proven, and no proxy setting was silently changed.

Installed in place over 1025 using adb install -r, without uninstall/data clear.
Android confirms 1026; MainActivity is running with visible app UI and no crash
in the new process's crash buffer. On 2026-10-16, the user confirmed audible,
synchronized translation for the tested CCC talk. Pause/seek recovery, PeerTube
listening and signed-in lively voices were not separately confirmed by that
response. GitHub Actions was not executed remotely.

## Historical VOTandTube Verification (2026-10-15, Code 1025)

Artifact: `VOTandTube-0.29.1-code1025-release.apk`, 15,275,919 bytes.
SHA-256: `29fe7f2c5ec76e39b5e46c78d1f001a6b96b92c98ade8502b7193e2d2a46b42f`.
Package, permanent signing certificate, OAuth IDs/callbacks, VOT engine and
YouTube automatic access selection preserved. Non-debuggable, v1/v2/v3,
16 KiB ZIP alignment, four ABIs and 126 VOTandTube labels verified.

Adds ready/resume alignment, video-master soft drift correction and indexed
MP3 seeking for translated audio. See [implementation and limitations](doc/VOT_SYNC.md).
Passed 88 VOT JVM tests, 45 selected app JVM tests, 36 engine Node tests,
8 branding checks: 177 total. TypeScript typecheck, 461 source XML parses,
Checkstyle, ktlint, dependency ordering and release vital lint passed.

Installed over code 1024 without uninstall/data clear; Android confirms 1025.
Cold launch showed the home feed. Target-video listening, actual translation
MIME and real pause/seek/clock acceptance remain pending; the user was asked
to start the target translation. Synthetic MP3 frame-index tests are not
a substitute for listening to the real Yandex audio on the phone.

Subsequent acceptance: the user confirmed matching translation on o21cImxg2Sk.
Safe playback logs showed audio/mpeg and clock drift -28 ms while playing,
-8 ms paused. This confirms that session, not every format/video/network.

## Historical VOTandTube Verification (2026-10-15, Code 1024)

Artifact: `VOTandTube-0.29.1-code1024-release.apk`, 15,275,914 bytes.
SHA-256: `c383e5e083fef9372db5a6ca7c019332ebda44fad9c5cb9b618afa656f185aca`.
Package, permanent release certificate, Yandex client and callbacks unchanged.
Non-debuggable, 126 VOTandTube labels, v1/v2/v3 signatures, four QuickJS ABIs and
16 KiB ZIP alignment verified. Packaged engine SHA-256 unchanged from code 1023.

Adds playback-confirmed sticky YouTube access selection, bounded compatible
fallback, temporary exclusions and a reset outside translation settings.
See [diagnosis, architecture, changed files and limits](doc/YOUTUBE_ACCESS.md).
Passed 43 selected app JVM tests, 79 VOT JVM tests, 36 engine Node tests and
8 branding checks: 166 total. Also passed TypeScript typecheck, 461 source XML
parses in app/module, Checkstyle, ktlint, dependency ordering and release vital lint.

Installed over the previous release using adb install -r; Android confirms 1024.
No uninstall, data clear or account-token access. User chose in-app testing later.
Both compatible anonymous profiles were rejected by YouTube on the phone during
independent probes; desktop probes obtained metadata and real media byte ranges.
Phone ExoPlayer playback, persisted live confirmation and translated audio are
not yet confirmed. This build does not claim to resolve mass LOGIN_REQUIRED.

## Historical VOTandTube Verification (2026-10-15, Code 1023)

Artifact: `VOTandTube-0.29.1-code1023-release.apk`, 15,267,731 bytes.
SHA-256: `25a3879cdac532dc9542f5cd5ec5700e69ce279c0fa2e9d6f9ad73900f53cc43`.
Package, D2:E4:68:52 signing certificate and production OAuth callbacks are
unchanged. Non-debuggable; all 126 labels, v1/v2/v3 signatures, 16 KiB alignment,
four QuickJS ABIs and the packaged engine hash were checked.

Passed: 79 VOT and 17 selected app JVM tests, 36 engine Node tests, 8 branding
checks (140 total), TypeScript checking, 587 source XML parses, Checkstyle,
app ktlint, dependency ordering and release vital lint. The anonymous live
Worker probe returned HTTP 200 and AUDIO_REQUESTED after one restore kick;
no account token or audio content was sent. See [VOT settings](doc/VOT_SETTINGS.md).

Installed in place on Android 13; package manager confirms code 1023 and the
previous search screen restored. No uninstall or data clear. The phone then
locked; actual new in-app API diagnostics and completed translation acceptance
are still pending. Browser/OAuth flows and playback synchronization were not
changed. GitHub Actions has not been run remotely.

## Historical VOTandTube Verification (2026-10-15, Code 1022)

Artifact: `VOTandTube-0.29.1-code1022-release.apk`, 15,241,132 bytes.
SHA-256: `02aeebe31e1e60931a71ecfb9b0e13eaa4f5d4dfc24b8d862234f2c34f6dc83f`.
Package `org.schabi.newpipe.vot`, D2:E4:68:52 certificate, OAuth client and
callbacks are unchanged. All 126 labels are VOTandTube. Non-debuggable;
v1/v2/v3 signatures and 16 KiB alignment passed. Four QuickJS ABIs are included.

Passed: 69 VOT and 17 selected app JVM tests, 25 bundled-engine Node tests,
TypeScript checking, 8 branding checks, 580 XML parses, Checkstyle, app ktlint,
dependency ordering and release vital lint. A Worker session-create smoke
returned HTTP 200 without an account token. See [VOT settings](doc/VOT_SETTINGS.md).

Installed as an in-place update on the connected Android 13 phone. The real
light-theme landscape cards, scrolling, account/volume display, active buttons
and proxy confirmation/cancel were inspected. The current user-started job
showed numeric source-audio download progress; final translation playback is
not claimed. The user's saved proxy choice was not overwritten by the unsaved
UI check. No uninstall, data clear or fresh OAuth flow was performed.

YouTube sign-in/bot challenges still occurred on one public test video while
another played. The originally reported video is not confirmed fixed. The
bounded refresh is not a general solution to extraction/poToken restrictions.
Dark/black themes, large-font and full translation device acceptance remain
separate checks. GitHub Actions has not been executed remotely here.

## Historical VOTandTube Verification (2026-10-15, Code 1019)

Historical artifact: `VOTandTube-0.29.1-code1019-release.apk`, 15,227,946 bytes.
SHA-256: `1aa2131abdadb5ba1480b8e8efeebae1b084070f92eb7105eea4aeb9943e3699`.
All packaged labels are VOTandTube. Package, D2:E4:68:52 release certificate,
OAuth client and callbacks are unchanged. Non-debuggable; v1/v2/v3 signatures
and 16 KiB ZIP alignment passed. Packaged VOT engine hash and all four QuickJS
ABIs are preserved. The scoped LoginSDK Parcelable R8 rules remain active.

Passed: 59 VOT, 7 SponsorBlock and 5 account-result JVM tests, 8 branding checks,
575 XML parses, Checkstyle, ktlint, dependency ordering and release vital lint.
SponsorBlock is now implemented; see [SponsorBlock](doc/SPONSORBLOCK.md).

Installed as an in-place update from code 1018 on Android 13 / API 33, without
uninstalling or clearing app data. Cold launch succeeded and the video screen
was visible; no fatal crash was logged for the new process. Native-login form
opening was user-confirmed on code 1018 with the same fix. Full OAuth completion
and live SponsorBlock skipping together with translated audio remain manual
acceptance checks. GitHub Actions has not been executed remotely here.

## Historical Voxora Verification (2026-10-15)

Built version 0.29.1 / code 1017 with R8/resource shrinking, Checkstyle, ktlint
and dependency-order checks. All 126 packaged application labels are `Voxora`.
Package remains `org.schabi.newpipe.vot`; non-debuggable, v1/v2/v3 signatures
verify against the existing D2:E4:68:52 certificate and 16 KiB ZIP alignment
passes. Both production OAuth callback forms use the existing release client
`2aef75bca12c4395a2ed3858896e008c`, not the debug client. Components/permissions
match the prior code-1016 release (52 entries).

The VOT engine asset hash is unchanged, all four QuickJS ABIs and the VOT MIT
license are bundled. All 26 VOT runtime/player integration files match the
previous working source byte-for-byte. Tests: 59 VOT module, 5 account-result,
7 branding checks passed; 573 XML resources parsed; workflow YAML, Bash steps
and the PowerShell release helper passed syntax checks.

Artifact: `Voxora-0.29.1-code1017-release.apk`, 15,196,825 bytes. SHA-256:

```text
c212e79a983ab90aa7749a8d2d89245c014f3c4929ab5ded6a2af5f702976a2b
```

No ADB device was connected, so fresh install, upgrade/data retention, actual
OAuth, playback/translation, light/dark screenshots and background operation
have not been acceptance-tested on Android. SponsorBlock source was absent in
both supplied Android trees; this build does not claim SponsorBlock support.
