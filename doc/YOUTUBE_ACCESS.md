# YouTube: диагностика и автоматический выбор

## Диагноз, 2026-10-15

Release 1023 и 1024 используют JitPack
`com.github.TeamNewPipe:NewPipeExtractor:3313901108f0f52df68c28a04d88c2891f9c400b`.
Локальной подмены зависимости нет. Проверены releaseRuntimeClasspath, JAR и
R8 mapping предыдущего APK. SHA-256 JAR:
`6be20d806ac5103ba9c260c8e95386ad9df78d45275fd640d10b4f0ca6c8772e`.

Сравнение с upstream dev `8443c91bf4276c326f7b33e30a36d88e0ab94cfe`
показало только изменения Gradle/checkstyle после закреплённого коммита.
Код извлечения потоков идентичен. Более старый v0.26.5 не является исправлением.

На подключённом Android 13 установлено точное место отказа:

1. POST `www.youtube.com/youtubei/v1/visitor_id`: HTTP 200, настоящий visitorData.
2. Он передан в context.client.visitorData следующего запроса без изменения.
3. POST `youtubei.googleapis.com/youtubei/v1/player`: HTTP 200, но
   playabilityStatus=LOGIN_REQUIRED и запрос подтверждения «not a bot».
4. fetchVisionOsClient выбрасывает SignInConfirmNotBotException до googlevideo
   и до запуска VOT.

Upstream использует VISIONOS 1.04, RealityDevice17,1, visionOS 26.6.0.23O770,
нативный com.google.visionos.youtube User-Agent. Заголовки: Accept-Language,
Content-Type, User-Agent, X-Goog-Api-Format-Version: 2. Локаль теста ru-RU/RU.
Нативный UA действительно заменяет общий Firefox UA, а не дублируется.

Отказ воспроизводится отдельным процессом Android с тем же неизменённым JAR,
без VOT и данных аккаунта. До изменений DownloaderImpl, YoutubeHttpDataSource,
PoTokenProviderImpl и PoTokenWebView совпадали с кодом NewPipe upstream.
Это отказ сервера конкретному анонимному запросу, **не доказательство блокировки
всего IP**, браузера или всех устройств. Внутренняя причина классификации
сервером из ответа неизвестна.

## Поддерживаемые способы

| ID | Innertube / HTTP-контекст | Метаданные | Доставка |
| --- | --- | --- | --- |
| visionos-native-standard-v1 | VISIONOS 1.04, native UA | штатный StreamInfo + WEB metadata | штатный HTTP/DASH/HLS resolver |
| visionos-webkit-standard-v1 | VISIONOS 1.02, WebKit UA | тот же StreamInfo | тот же resolver, согласованный media UA |

Второй вариант меняет не только название клиента: clientVersion, osVersion,
body userAgent, HTTP UA и X-YouTube-Client-Name/Version согласованы.
X-Goog-Visitor-Id берётся из реального bootstrap, а не генерируется.
videoId, cpn, язык и проверки доступности сохраняются. Media UA определяется
по конкретному подписанному googlevideo URL, не по глобальному выбору.
WEB metadata, cookies и прочие сервисы не изменяются.

ANDROID, IOS и WEB не добавлены как фиктивные способы получения потоков.
Upstream удалил ANDROID/IOS/WEB_EMBEDDED: нет совместимых PO Token generators.
setPoTokenProvider в закреплённом экстракторе является no-op. Наличие
WebView-генератора в приложении не означает его использование этим JAR.

Нативного SABR/WebABR decoder в этом Android-проекте нет. Наличие
serverAbrStreamingUrl не означает поддержку SABR. Ответ только с SABR без
обычных форматов и HLS даёт типизированную ошибку и допускает fallback.
VOT engine и его загрузка аудио не переписаны. TVHTML5 проверен с настоящим STS,
но не включён: рабочие медиапотоки не подтверждены.

## Политика и совместимость

- Первый запуск начинает с upstream 1.04; сохранённый способ всегда идёт первым.
- Успешный способ не меняется по таймеру и не сбрасывается перезапуском.
- Максимум два варианта на извлечение; каждый пробуется не более одного раза.
- Неудачный вариант исключён на 10 минут по монотонным часам процесса.
- Исключения временные, не переживают завершение процесса; рабочий выбор постоянный.
- Только типизированный bot challenge или SABR-only разрешают extraction fallback.
- DNS, offline, socket/timeout, interruption, отмена, private/removed/age restriction,
  произвольная строка LOGIN_REQUIRED, HTTP 429, VOT и OAuth его не запускают.
- При HTTP 403 медиапотока сначала работает прежнее обновление ссылок 0/5/15 секунд.
  Только исчерпание этого бюджета исключает способ и разрешает альтернативу.
- Итоговое сообщение говорит об исчерпании способов, не о блокировке всего IP.
  Исходное исключение остаётся в цепочке причин.

Android SharedPreferences `youtube-access`: schema=1, way,
delivery_policy=standard, last_delivery=HTTP/DASH/HLS. Последний протокол
информационный: существующий resolver сохраняет выбор качества и доставки.
SABR не сохраняется. Неизвестная схема/ID/политика возвращает основной способ.
Токены, cookies, visitorData и подписанные URL здесь не хранятся.

Выбор сохраняется только после 5 секунд непрерывного воспроизведения основным
ExoPlayer с выбранными и реально декодированными дорожками. Prepare, buffering,
пауза, одиночная перемотка и HTTP 200 не являются подтверждением. Устаревший
результат после сброса или исключённого способа не перезаписывает выбор.
Prefetch-кеш учитывает происхождение StreamInfo.

Восстановление 403 использует тот же ExoPlayer и существующий recovery play queue:
актуальная позиция, пауза и скорость сохраняются, включая изменения в ожидании.
VOT остаётся привязан к тому же плееру. Его алгоритмы синхронизации, голоса,
OAuth, engine.js и applicationId не менялись.

Настройки → Видео и аудио → YouTube: автоматический режим, последний
подтверждённый способ и сброс. Сброс очищает только этот выбор, исключения и
информационный кеш, не аккаунт/перевод/остальные настройки, не прерывает плеер.

## Изменённые файлы

- app/.../util/youtube/YoutubeAccessPolicy.kt: политика, ошибки, playback proof.
- app/.../util/youtube/YoutubeRequestProfile.kt: ограниченный HTTP adapter.
- app/.../util/youtube/YoutubeAccessManager.kt: preferences, provenance, кеш.
- App.kt, DownloaderImpl.java, util/ExtractorHelper.java: подключение экстрактора.
- player/Player.java, player/datasource/YoutubeHttpDataSource.java: proof, 403, UA.
- error/ErrorInfo.kt: понятное сообщение об исчерпании fallback.
- settings/VideoAudioSettingsFragment.java, res/xml/video_audio_settings.xml,
  res/values*/youtube_access.xml: настройки.
- app/src/test/.../util/youtube/*Test.kt: политика, запросы и proof.
- buildSrc/src/main/kotlin/ProjectConfig.kt: versionCode 1024.
- scripts/probe-youtube.mjs, scripts/youtube-audit/*: opt-in диагностика вне APK.
- README, BRANDING, RELEASE_BUILD и этот отчёт: документация.

## Проверки и ограничения

Три публичных видео: jNQXAC9IVRw, aqz-KE-bpKQ, wtbZUJtjN0Q.

| Проверка | Наблюдение |
| --- | --- |
| Телефон, неизменённый JAR, native 1.04 | три LOGIN_REQUIRED, bot=true, 0 потоков |
| Телефон, дополнительные client/visitor headers | bot challenge сохраняется |
| Телефон, player на www.youtube.com | bot challenge сохраняется |
| Телефон, WebKit 1.02 | три bot challenge, 0 потоков |
| Телефон, TVHTML5, guide visitor, настоящий STS | bot challenge; не включён в APK |
| Компьютер, native 1.04 и WebKit 1.02 | три player OK, 16/32/28 adaptive formats |
| Компьютер, оба варианта, mp4 audio и video | первые и удалённые 4096 байт: HTTP 200, верный MIME |
| Компьютер, реальный JAR, оба варианта | полный StreamInfo: 5 audio и 5/18/12 video-only |

Release 1024 успешно собран с постоянным ключом. Подпись v1/v2/v3,
16 KiB ZIP alignment, org.schabi.newpipe.vot, non-debuggable, 126 локализованных
названий VOTandTube и четыре ABI проверены. SHA-256 engine.js не изменился:
e9b94d5f28ad2a62148914bc7b090c88eed73fbd2fe3ca7bf281ce485890f3f2.
Пройдены 43 выбранных app JVM-теста (26 новых), 79 VOT JVM-тестов,
36 Node engine-тестов и 8 branding-проверок: 166 проверок, без ошибок.
Также пройдены TypeScript typecheck, 461 XML в app/vot-android source sets,
Checkstyle, ktlint, dependency ordering и release vital lint.

APK установлен через adb install -r поверх предыдущего, пакет сообщает code 1024.
Удаление и очистка данных не выполнялись. Запуск YouTube-ссылки с компьютера
заблокирован инструментом; пользователь выбрал проверить приложение позже.
Поэтому in-app переключение и подтверждение рабочего способа на телефоне
в этой сборке пока не проверены. Сохранённый OAuth не читался и не обновлялся.

Запрос байтов не доказывает воспроизведение ExoPlayer. Сеть телефона во время
диагностики отклоняла оба совместимых варианта. Автовыбор не превращает два
отказа в рабочий поток. Обычное видео и перевод на этом телефоне пока не
подтверждены; массовый LOGIN_REQUIRED **не объявляется устранённым**.
Нужно исследовать реальный механизм работающего стороннего клиента либо
дополнительный поддерживаемый способ, а не бесконечно подменять clientName.

Node probe требует --live; Java harness использует только публичные ID.
Не выводятся cookies, значения visitorData, токены и подписанные URL.
Приложение логирует только ID способа, endpoint/host, наличие visitorData,
HTTP-код и безопасное имя playability status.

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*Youtube*Test' '-DskipFormatKtlint=true' --console=plain
node --test scripts/test-branding.mjs vot-engine/scripts/test-android-engine.mjs
```

## Первичные источники

- [Закреплённый Extractor](https://github.com/TeamNewPipe/NewPipeExtractor/commit/3313901108f0f52df68c28a04d88c2891f9c400b).
- [Сравнение upstream](https://github.com/TeamNewPipe/NewPipeExtractor/compare/3313901108f0f52df68c28a04d88c2891f9c400b...8443c91bf4276c326f7b33e30a36d88e0ab94cfe).
- [Удаление старых клиентов](https://github.com/TeamNewPipe/NewPipeExtractor/commit/9ed62db3ab9ad60e7418575c2d57322f83d8ca1a).
- [Профили yt-dlp](https://github.com/yt-dlp/yt-dlp/blob/master/yt_dlp/extractor/youtube/_base.py).
