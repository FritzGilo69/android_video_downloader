# Video Downloader

Native Android downloader built with Kotlin, Jetpack Compose, yt-dlp and FFmpeg.

- Share URLs from Android apps or paste links
- Video quality caps: Best, 4K, 1440p, 1080p, 720p, 480p, 360p
- Audio-only MP3 extraction
- Live format discovery: available resolution, codec, FPS and estimated size
- User-selectable source formats, including video-only streams paired with audio
- Start/end trimming via FFmpeg-backed yt-dlp sections
- Serialized download queue and persistent recent-download history
- Save into `Downloads/VideoDownloader` using MediaStore on Android 10+ (scoped-storage compatible) and legacy file access on older Android versions
- Foreground download notifications
- Local-first processing

## Build
Open in Android Studio with JDK 17 and Android SDK 35. Run `gradle assembleDebug` (or use Android Studio Sync and Build). The repository CI workflow runs unit tests and builds a debug APK, then publishes the APK as a workflow artifact.

## Limits
DRM-protected, private, paywalled or login-gated media may be unavailable. Download only media you own or are authorized to save, and follow source-site terms.

## License
GPL-3.0 due to the youtubedl-android integration. See THIRD_PARTY_NOTICES.md.
