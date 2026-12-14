# MyDownloader

A native Android downloader built with Kotlin, Jetpack Compose, yt-dlp and FFmpeg.
Everything runs on-device: links are handed to the bundled yt-dlp engine, merged
with FFmpeg when needed, and published to the public Downloads collection.

## Features

- Share a link from any app or paste it directly.
- Detect the formats actually offered by the source, including resolution, codec,
  frame rate and estimated size.
- Pick a source format. Video-only streams are automatically paired with the best
  audio stream; streams that already contain audio are used as-is.
- Download video, or extract audio as MP3.
- Download arbitrary HTTPS files with a user-editable filename and HTTP range
  resume support.
- Choose a default video quality: best available, or a maximum of 1080p, 720p,
  480p or 360p.
- Audio selects the highest available source quality, converts to MP3 and keeps
  embedded artwork and metadata when available.
- Optional start/end trimming in whole seconds.
- Dedicated Search tab with All, Movie, Audio, Files, APK, EXE and Web filters;
  results expose type, extension, size, duration, dimensions, FPS and bitrate
  when the provider supplies them, plus Preview and Download actions. Movie
  search uses direct open-license/public-domain video files from Internet Archive,
  not YouTube search results.
- Compact Downloads tab with search, date range, type and status filters
  and a count badge; Settings controls how many recent records are shown.
- Download queue with live progress, pause, resume, cancel, retry,
  play/open, show-in-explorer, share, copy-link, redetect-for-redownload and
  delete-history-plus-file actions.
- Parallel download queue with Queue/Finished tabs. Settings control the number
  of simultaneous downloads, media fragment parts, maximum bandwidth and Smart
  Download behavior.
- Detected media gets a direct preview player, complete source/format details,
  labeled start/end trim flags, selected-duration feedback and video resolution
  limits. File links get a type/size preview before download.
- Resume partial transfers with yt-dlp `--continue` or HTTP Range requests,
  including after an app restart.
- Save to `Downloads/MyDownloader` by default through MediaStore on Android
  10+ and the legacy public Downloads folder on Android 7–9. Settings can choose
  separate video, audio and arbitrary-file folders using Android's persisted folder picker.
- Update yt-dlp from GitHub releases with SHA-256 verification before installation.
- Sanitized download history with a user-selected visible count and automatic
  interruption reconciliation; history is only cleared from Settings.
- Preflight free-space checks before media and large-file transfers.
- No accounts, no analytics, no telemetry.

## Download settings

Use the bottom navigation to switch between Home, Downloads and Settings. The
Downloads tab keeps the growing history out of the download form and provides
search, status filters and refresh. Search uses the bundled yt-dlp engine for
media and DuckDuckGo for web/file discovery. Open Settings from
the gear icon or the Settings tab. Under Downloads, choose the default output
type and default video quality. Under Storage, choose separate folders for video,
audio and files; the app keeps access to those folders using Android's persisted
Storage Access Framework permission. Choosing “Use default” returns that media
type to `Downloads/MyDownloader`. Settings also controls the visible history
count and is the only place to clear history.

The default quality is **Best available**. If a source has already been
inspected, the app selects the highest compatible source at or below the chosen
limit (preferring a stream that already includes audio). If no format was
inspected, the download service applies the same limit to yt-dlp's automatic
video selector. An explicitly selected format always takes precedence.

## Requirements

- JDK 17
- Android SDK Platform 36 and Build-Tools 36.0.0
- The included Gradle wrapper (Gradle 8.13)

Dependency versions live in `gradle/libs.versions.toml`, and the app version is
defined once in `version.properties` (`versionCode` / `versionName`). Update that
file instead of editing `app/build.gradle.kts`.

Android Studio can open the project directly. From a terminal:

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Build release artifacts:

```bash
./gradlew bundleRelease assembleRelease
```

Outputs:

- Debug APK: `app/build/outputs/apk/debug/app-debug.apk`
- Release APK: `app/build/outputs/apk/release/app-release.apk`
- Release App Bundle: `app/build/outputs/bundle/release/app-release.aab`

## Release signing

Release signing is configured outside version control with a `keystore.properties`
file in the repository root:

```properties
storeFile=release.keystore
storePassword=…
keyAlias=…
keyPassword=…
```

`keystore.properties`, `*.jks` and `*.keystore` are ignored by Git. Never commit
signing material. When the file is absent the release build still runs but produces
unsigned artifacts, which keeps forks and pull requests buildable.

CI can sign release bundles when these repository secrets are present:
`ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` and
`ANDROID_KEY_PASSWORD`.

## Architecture

| File | Responsibility |
| --- | --- |
| `DownloaderApp.kt` | Application entry point; reconciles interrupted history and starts engine initialization off the main thread. |
| `MediaEngine.kt` | Owns yt-dlp/FFmpeg initialization and format inspection, parsing yt-dlp JSON with `org.json`. |
| `DownloadViewModel.kt` | Immutable UI state, format selection, validation and service intents. |
| `DownloadService.kt` | Foreground `dataSync` service, serialized queue, notifications, retry/resume, MediaStore publishing. |
| `YtDlpUpdater.kt` | Downloads the latest yt-dlp release, verifies its SHA-256 digest and installs it atomically. |
| `DownloadRules.kt` | Pure URL, format, filename, output-selection and error-handling rules. |
| `DownloadStatusText.kt` | Locale-aware rendering of trim/stage/error text produced by the pure rules. |
| `DownloadFileActions.kt` | Open, share, reveal and destination-clearing helpers for published files. |
| `Formatting.kt` | Shared size, duration, timestamp and URL formatting for the UI. |
| `DownloadHistory.kt` | Sanitized recent-download storage and visible history limit. |

Technical choices:

- `compileSdk`/`targetSdk` 36, `minSdk` 24.
- AGP 8.13.2, Kotlin 2.3.21 and Compose BOM 2026.06.01. Newer AndroidX releases
  require compileSdk 37 and AGP 9.1, so they are intentionally not used yet.
- ABIs: `arm64-v8a`, `armeabi-v7a`, `x86_64`. The obsolete 32-bit `x86` payload is
  excluded.
- Only `https://` URLs are accepted. Cleartext traffic is disabled in the manifest
  and rejected at the input layer as well, because yt-dlp's native network stack
  does not follow Android's cleartext policy.
- Notifications use a separate progress and completion ID so a finished download
  cannot be replaced by a stale progress update.
- Android 15's six-hour `dataSync` foreground-service limit is handled in
  `onTimeout`, which stops the service and posts a retry notification.
- Cloud backup and device transfer are disabled for all app data.

## Privacy

- Media processing happens on the device. There is no analytics, crash reporting or
  advertising SDK.
- Network access is used only for the media URL you provide, the Search tab query
  (DuckDuckGo and Internet Archive), and optional yt-dlp updates from
  `api.github.com`/GitHub release assets.
- History stores a display-safe URL plus the original source URL locally so
  resume, copy-link and redetect-for-redownload actions work. The visible count
  is configurable in Settings; records are only removed when history is cleared
  there or when the user deletes a history record together with its file.
- Temporary files live in app-specific external storage, are retained for pause/
  resume and deleted after
  publishing, and stale folders are cleaned after seven days.

See [PRIVACY.md](PRIVACY.md) for the full policy.

Permissions:

- `INTERNET`: fetch media and yt-dlp updates.
- `POST_NOTIFICATIONS`: show download progress on Android 13+ (optional).
- `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_DATA_SYNC`: keep downloads alive.
- `WRITE_EXTERNAL_STORAGE` with `maxSdkVersion="28"`: save to public Downloads on
  Android 7–9 only.

## Versioning and releases

`version.properties` is the single source of truth for `versionCode` and
`versionName`. Pushing a tag such as `v1.3.2` builds the debug and release
artifacts, verifies that the tag matches the APK's `versionName`, checks release
signing, and publishes the signed APK/AAB with generated release notes. Tags that
do not match the version file or builds without signing secrets fail the release
job instead of publishing an unsigned artifact.

## Continuous integration

- `.github/workflows/android-ci.yml` runs unit tests, the lint gate, debug and
  release APK builds, and a release AAB build, then uploads reports and
  artifacts. Tag pushes additionally publish a GitHub release.
- `.github/workflows/central-emulator-regression.yml` boots an API 36 x86_64
  emulator, installs the debug APK and verifies cold start, share-intent handling,
  view-intent handling, UI text and the absence of crashes or app ANRs.
- Third-party actions are pinned to commit SHAs; Dependabot updates the pins.
- `.github/dependabot.yml` proposes weekly Gradle and GitHub Actions updates.

## Limits

DRM-protected, private, paywalled or login-gated media may be unavailable. Download
only media you own or are authorized to save, and follow the source site's terms.

## License

GPL-3.0. See [LICENSE](LICENSE) and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
The GPL applies because the app links against the GPL-3.0 youtubedl-android library.
