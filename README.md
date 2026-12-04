# Video Downloader

Native Android downloader built with Kotlin, Jetpack Compose, yt-dlp and FFmpeg.

- Share URLs from Android apps or paste links
- Optional whole-playlist downloads (single-item downloads remain the default)
- Choose a persistent destination folder through Android's Storage Access Framework
- Select from the resolutions and stream formats actually offered by each source; available quality depends on the source
- Audio-only MP3 extraction
- Live format discovery: available resolution, codec, FPS and estimated size
- User-selectable source formats, including video-only streams paired with audio
- Start/end trimming via FFmpeg-backed yt-dlp sections
- Serialized download queue and persistent recent-download history
- Save into `Downloads/VideoDownloader` by default using MediaStore on Android 10+ and legacy file access on older Android versions, or choose a custom SAF folder
- Foreground download notifications
- Local-first processing

## Build
Open in Android Studio with JDK 17 and Android SDK 35. Run `gradle assembleDebug` (or use Android Studio Sync and Build). The repository CI workflow runs unit tests and builds a debug APK, then publishes the APK as a workflow artifact.

## Design references

The format-selection, playlist opt-in, and destination-preference feature set was informed by the open-source Android downloader [Seal](https://github.com/JunkFood02/Seal). Storage publishing was compared with [NFSAWAN/VideoDownloader](https://github.com/NFSAWAN/VideoDownloader), and queue/reliability concepts were reviewed in [XDM](https://github.com/itsolaph/xdm). No source files from those projects were copied into this implementation.

## Limits
DRM-protected, private, paywalled or login-gated media may be unavailable. Download only media you own or are authorized to save, and follow source-site terms.

## License
GPL-3.0 due to the youtubedl-android integration. See THIRD_PARTY_NOTICES.md.
