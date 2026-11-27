# VOTandTube с закадровым переводом

Готовый APK: [VOTandTube 0.29.1, код 1031](APK/VOTandTube-0.29.1-code1031-release.apk).
Контрольная сумма: [SHA256SUMS.txt](APK/SHA256SUMS.txt).

Сборка 1031 расширяет AUTO: исходные метаданные YouTube, трёхбуквенные коды
языков и явная пометка языка автором в описании. [Проверенный случай и ограничения](doc/VOT_AUTO_LANGUAGE_1031.md).

Сборка 1030 определяет исходный язык AUTO по данным аудиодорожек и автоматических
субтитров перед запросом живых голосов. [Алгоритм и ограничения](doc/VOT_AUTO_LANGUAGE_1030.md).

Сборка 1029 исправляет повторный запуск озвучки на изменённой скорости:
мягкая коррекция темпа, объединение быстрых перемоток и стабильное приглушение
оригинала. [Алгоритм и результаты проверок](doc/VOT_SYNC_1029.md).

Сборка 1028 уточняет проксирование API VOT: endpoint закреплён на весь запрос,
локальный кеш разделён по базовому URL, адрес готового MP3 не подменяется.
[Проверка и ограничения доступа к MP3](doc/VOT_PROXY_1028.md).

Сборка 1026 добавляет перевод FramaTube/PeerTube через существующий движок VOT.
[Поддержка и проверка](doc/VOT_PEERTUBE.md).
Перевод media.ccc.de использует страницу выступления, а не MP4/WebM:
[исправление CCC и результаты проверки](doc/VOT_CCC.md).

Сохранена подтверждённая пользователем синхронизация из сборки 1025:
выравнивание перед началом звука, плавная коррекция дрейфа и индексная перемотка MP3.
[Изменения и ограничения проверки](doc/VOT_SYNC.md).

Автоматический выбор совместимого способа YouTube сохраняется только после
подтверждённого воспроизведения. Диагностика, ограничения и список изменений:
[YouTube access](doc/YOUTUBE_ACCESS.md). Массовый bot challenge на телефоне
не объявляется устранённым без реального воспроизведения.

SponsorBlock: включается в «Настройки → Видео и аудио», с выбором категорий.
По умолчанию выключен. Подробнее: [SponsorBlock](doc/SPONSORBLOCK.md).

Параметры перевода собраны в четыре карточки. Отдельный прокси VOT выключен
по умолчанию и не проксирует YouTube. Перед включением показывается предупреждение
о передаваемых данных: [настройки и прокси](doc/VOT_SETTINGS.md).

<img src="assets/voxora-icon.png" alt="VOTandTube" width="96" />

Это независимое приложение на основе NewPipe с интегрированным VOT. Из этой папки можно
собрать APK: отдельный userscript, FireMonkey и Tampermonkey не нужны. Перевод
требует интернета и сервисов Яндекса. Браузер может потребоваться для входа через
Google и другие внешние аккаунты, но не для воспроизведения перевода.

Release-пакет сохранён: `org.schabi.newpipe.vot`. Ребрендинг не меняет постоянный
ключ подписи, OAuth, базу данных, настройки и сохранённый вход. Подробности:
[BRANDING.md](BRANDING.md).

## Сборка APK

Нужны JDK 21 и Android SDK: Platform 37, Build Tools 36.0.0. Задайте `JAVA_HOME`
и `ANDROID_HOME` для своего компьютера и примите лицензии SDK. Первый запуск
скачает зависимости. Из корня проекта в PowerShell:

```powershell
.\gradlew.bat :app:assembleDebug '-DskipFormatKtlint=true' --console=plain
```

Готовый APK: `app/build/outputs/apk/debug/app-debug.apk`.

Имя пакета фиксировано: `org.schabi.newpipe.debug.mycode`. Смена Git-ветки его
не меняет. Сборка из скачанного архива также не требует истории Git.

## Что Включено

- Исходники NewPipe, интерфейс и ресурсы, Gradle wrapper.
- `vot-android/`: движок JavaScript внутри APK, сеть и защищённое хранение входа.
- `app/src/main/java/org/schabi/newpipe/player/vot/`: озвучка, синхронизация,
  настройки языков/голосов, статусы и авторизация.
- `vot-engine/`: только исходники движка VOT, используемого в Android, без полного userscript.
- `vot-android/src/main/assets/vot/`: готовые `engine.js` и `catalog.json`.

Для обычной сборки APK Node.js не нужен. Для изменения движка нужен Node.js
22.18 или новее. Можно подключить старый `node_modules`, не копируя зависимости:

```powershell
.\vot-engine\use-existing-deps.ps1 -NodeModulesPath 'D:\VOT\node_modules'
cd vot-engine
npm test
npm run typecheck
```

Укажите свой путь вместо примера. Эта ссылка исключена из Git. Не запускайте
`npm ci` или `npm install` в каталоге со ссылкой на старые зависимости.

Или установите те же закреплённые зависимости отдельно:

```powershell
cd vot-engine
npm ci
npm test
npm run typecheck
cd ..
.\gradlew.bat :app:assembleDebug '-DskipFormatKtlint=true' --console=plain
```

В `vot-engine/.npmrc` находится только `legacy-peer-deps=true`: используемые
версии VOT объявляют несовместимые требования к TypeScript. Это сохраняет
проверенные версии движка. Паролей и npm-токенов в этом файле быть не должно.

## Вход И Подпись

Публичные Client ID из `gradle.properties` можно хранить в Git. Пользовательские
токены, пароли, Client Secret и ключ подписи в исходники не включены.

`votYandexClientId` используется для debug/continuous, а `votYandexReleaseClientId`
для release. У них разные возвратные ссылки. Если другой
компьютер создаст новый debug-ключ или вы используете ключ релизной подписи,
нужно настроить Яндекс для фактического сертификата APK. Ключ подписи не нужно
публиковать. Подробности: [VOT_YANDEX_SETUP.md](VOT_YANDEX_SETUP.md).

Для подписанного release используется отдельный пакет `org.schabi.newpipe.vot`.
Ключ, локальная сборка и GitHub Actions описаны в [RELEASE_BUILD.md](RELEASE_BUILD.md).
Текущую debug-версию удалять не нужно; данные двух приложений отдельные.

## Загрузка На GitHub

Загружайте исходники этой папки. `node_modules`, кеши Gradle, каталоги `build`,
APK, `local.properties`, токены и ключи подписи исключены через `.gitignore`.
Не удаляйте `gradle/wrapper/gradle-wrapper.jar` и ресурсы VOT: они нужны сборке.

Оригинальная документация NewPipe сохранена в `README_UPSTREAM.md`, лицензии
в `LICENSE` и `vot-engine/LICENSE`. Исходный рабочий проект не изменён.
