# Sonora — Offline Music Player for Android

100% local, zero-server offline audio player built with **Kotlin**, **Jetpack Compose (Material 3)**, **AndroidX Media3 (ExoPlayer & MediaSessionService)**, **Room**, **DataStore**, and **Palette**.

## Architecture Highlights

- **Zero Internet Permissions**: `INTERNET` and `ACCESS_NETWORK_STATE` are explicitly excluded (`tools:node="remove"`) from the merged manifest.
- **Local Storage Scanner** ([`MediaStoreAudioScanner`](app/src/main/java/com/sonora/offlineplayer/data/local/scanner/MediaStoreAudioScanner.kt)):
  - Scans `MP3`, `WAV`, `FLAC`, `M4A`, and `AAC` audio files via `MediaStore`.
  - Requests `READ_MEDIA_AUDIO` (+ `POST_NOTIFICATIONS`) on Android 13+ and `READ_EXTERNAL_STORAGE` on Android 12 and below.
  - Filters out short clips under 30 seconds by default (WhatsApp voice notes, ringtones), configurable in Settings.
  - Organizes library into **All Songs**, **Folders**, **Albums**, **Artists**, and **Recently Added**, with **A-Z**, **Date Added**, **Duration**, and **Most Played** sorting.
- **Foreground Playback Service** ([`PlaybackService`](app/src/main/java/com/sonora/offlineplayer/playback/PlaybackService.kt)):
  - Gapless ExoPlayer playback inside a `mediaPlayback` `MediaSessionService`.
  - Persistent notification & lock-screen controls: Previous, Play/Pause, Next, Seek Bar, and a custom **Close** button.
  - Automatic Audio Focus management (pauses on incoming calls/transient interruptions and resumes afterward) and `ACTION_AUDIO_BECOMING_NOISY` auto-pause on Bluetooth/headphone disconnect.
  - Bluetooth/headset `KEYCODE_HEADSETHOOK` / `KEYCODE_MEDIA_PLAY_PAUSE` multi-tap detection (1 tap: Play/Pause, 2 taps: Next, 3 taps: Previous).
- **Audio Engine & Library Features**:
  - Shuffle, Repeat (`OFF`, `ONE`, `ALL`), drag-and-drop **Up Next** queue reordering, and **Play Next**.
  - Playback speed control (`0.50x`–`2.00x`) and **A-B Repeat Loop**.
  - Built-in **5-band Equalizer** (`Normal`, `Bass Boost`, `Rock`, `Pop`, `Classical`, `Custom`).
  - **Sleep Timer** (`15`, `30`, `45`, `60` minutes with gentle fade-out, or **End of current track**).
  - Local playlists (create, rename, delete, add/remove tracks), Favorites, real-time multi-field search (title, artist, folder), and local tag editing (Title & Artist via MediaStore + pure-Kotlin MP3 ID3v2 writer + Room override).
  - Synced `.lrc` sidecar & embedded (`USLT`/`SYLT`, FLAC `LYRICS`, MP4 `©lyr`) lyrics with tap-to-seek scrolling.
- **UI/UX**:
  - Dark Mode with optional **OLED Pure Black** mode and **Dynamic Album Art Colors** extracted via `Palette`.
  - Persistent bottom **Mini-Player** across all tabs expanding into a swipe-dismissible full-screen **Now Playing** sheet.

## Build & Test

```bash
./gradlew testDebugUnitTest assembleDebug
```

Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`
