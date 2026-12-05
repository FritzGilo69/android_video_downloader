# Video Downloader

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
- Optional start/end trimming in whole seconds.
- Serialized download queue with progress, cancel and retry actions.
- Resume partial transfers with yt-dlp `--continue`.
- Save to `Downloads/VideoDownloader` through MediaStore on Android 10+ and the
  legacy public Downloads folder on Android 7–9.
- Update yt-dlp from GitHub releases with SHA-256 verification before installation.
- Sanitized, capped download history and automatic interruption reconciliation.
- No accounts, no analytics, no telemetry.

## Requirements

- JDK 17
- Android SDK Platform 36 and Build-Tools 36.0.0
- The included Gradle wrapper (Gradle 8.13)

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
| `DownloadRules.kt` | Pure URL, format, filename and error-handling rules. |
| `DownloadHistory.kt` | Sanitized, capped recent-download storage. |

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
- Network access is used only for the media URL you provide and for optional yt-dlp
  updates from `api.github.com`/GitHub release assets.
- History stores only scheme, host, port and path; query strings, fragments and
  embedded credentials are removed. At most 50 entries are kept.
- Temporary files live in app-specific external storage, are deleted after
  publishing, and stale folders are cleaned after seven days.

See [PRIVACY.md](PRIVACY.md) for the full policy.

Permissions:

- `INTERNET`: fetch media and yt-dlp updates.
- `POST_NOTIFICATIONS`: show download progress on Android 13+ (optional).
- `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_DATA_SYNC`: keep downloads alive.
- `WRITE_EXTERNAL_STORAGE` with `maxSdkVersion="28"`: save to public Downloads on
  Android 7–9 only.

## Continuous integration

- `.github/workflows/android-ci.yml` runs unit tests, the lint gate, a debug APK
  build and a release AAB build, then uploads reports and artifacts.
- `.github/workflows/central-emulator-regression.yml` boots an API 36 x86_64
  emulator, installs the debug APK and verifies cold start, share-intent handling,
  view-intent handling, UI text and the absence of crashes or app ANRs.
- `.github/dependabot.yml` proposes weekly Gradle and GitHub Actions updates.

## Limits

DRM-protected, private, paywalled or login-gated media may be unavailable. Download
only media you own or are authorized to save, and follow the source site's terms.

## License

GPL-3.0. See [LICENSE](LICENSE) and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
The GPL applies because the app links against the GPL-3.0 youtubedl-android library.
