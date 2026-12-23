# YouTube X

Нативный Android-клиент YouTube на **Kotlin + Jetpack Compose + Material 3** с интерфейсом в стиле оригинального YouTube и **полностью без Google Play Services (GMS) и Firebase**.

## Основные возможности

- **0% Google Services**: работает на чистом AOSP, устройствах без GMS и без microG.
- **Вход в аккаунт YouTube**: встроенный `WebView` захватывает cookies сессии, шифрует их через `EncryptedSharedPreferences` и подписывает запросы InnerTube заголовком `SAPISIDHASH`.
- **Оригинальный интерфейс YouTube**:
  - Нижняя навигация: **Главная**, **Shorts**, **Подписки**, **Вы**.
  - Живые подсказки поиска и история запросов.
  - Сворачиваемый **мини-плеер** поверх нижней панели и полноэкранный режим.
  - **Темы оформления**: режим **Авто / Светлая / Тёмная** + 5 цветовых палитр (*Оригинал YouTube*, *AMOLED Чёрная*, *Полночь*, *Изумруд*, *Фиолетовый неон*).
  - **Смена иконки приложения**: переключение между тёмной (17) и светлой (16) иконками прямо в настройках.
- **Фоновое воспроизведение музыки**:
  - **AndroidX Media3 (ExoPlayer)** внутри `MediaSessionService` (`foregroundServiceType="mediaPlayback"`).
  - Продолжает играть при сворачивании приложения и выключении экрана, режим «Только аудио», управление из шторки, экрана блокировки и Bluetooth-гарнитуры.
- **Скачивание клипов и музыки**:
  - Менеджер загрузок на **WorkManager** с прогрессом в уведомлении.
  - Видео (MP4, включая склейку HD/1080p/4K видео+аудио через встроенный `MediaMuxer`) и музыка (M4A/Opus).
  - Оффлайн-просмотр в разделе «Вы» и опциональный экспорт в `Movies/YouTube X` и `Music/YouTube X` через `MediaStore`.
- **Встроенный прокси**: поддержка HTTP и SOCKS5 прокси прямо в настройках.

## Архитектура (модули)

- `:app` — главный модуль приложения, экраны Compose, навигация, настройки, смена иконок.
- `:core:innertube` — клиент InnerTube API (`OkHttp` + `Kotlinx Serialization`), авторизация `SAPISIDHASH`, прокси, извлечение потоков через `NewPipeExtractor`.
- `:core:player` — Media3 `ExoPlayer`, `PlaybackService` (`MediaSessionService`), `MergingMediaSource`, фоновый звук.
- `:core:downloader` — `WorkManager` (`DownloadWorker`), `Mp4MediaMuxer`, `MediaStoreExporter`.
- `:core:database` — база данных Room (загрузки, история просмотров, история поиска).
- `:core:ui` — палитры тем и общие UI-компоненты в стиле YouTube.

## Сборка

```bash
./gradlew assembleDebug
```

Готовый APK собирается автоматически через **GitHub Actions** (`.github/workflows/build.yml`) и доступен во вкладке **Actions → Artifacts**.

> Предыдущая версия v2.0.8 сохранена в ветке `legacy-v2`.
