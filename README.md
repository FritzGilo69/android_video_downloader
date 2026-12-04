# VidSave

VidSave is a native Android video and audio downloader built with Kotlin, Jetpack Compose, Material 3, yt-dlp and FFmpeg.

> Only download content you own or have permission to download. You are responsible for complying with copyright law and site terms.

## Stage plan

The implementation is being delivered in verified stages:

1. **Project setup and Home** — version catalog, Material 3 dark/dynamic theme, navigation, shared-link intake and clipboard suggestion.
2. **Extraction and format picker** — metadata, video/audio variants, format filtering and selection.
3. **Download engine** — persistent work queue, foreground progress, retries, scoped MediaStore output and post-processing.
4. **Downloads and playlists** — Room-backed history, active/completed/failed states and playlist selection.
5. **Settings and onboarding** — preferences, legal notice, first-run education and actionable errors.
6. **Quality and release** — unit/UI tests, R8, documentation, CI and release build/signing instructions.

A stage is not considered complete until its Android build/test gate has passed.

## Current capabilities retained from the downloader base

- Share HTTP/HTTPS links from other apps or paste them into Home.
- Detect source formats using yt-dlp.
- Automatically initialize FFmpeg and refresh the yt-dlp engine from its nightly channel before inspection or download, with a 12-hour update check interval.
- Choose available source video/audio formats and optionally extract audio.
- Optionally save manual and automatic subtitles with configurable language selectors (for example `en.*` or `en,es`).
- Opt in to playlist downloads.
- Trim a clip by start/end seconds.
- Save through Android's storage APIs and select a custom destination.
- Receive foreground download notifications.

## Build

Open the project in Android Studio with JDK 17 and Android SDK 35. The CI workflow uses Gradle 8.9 and runs:

```bash
gradle --no-daemon testDebugUnitTest assembleDebug
```

## Release signing

A release signing configuration and exact keystore instructions will be added in Stage 6. Do not commit keystores or signing passwords to source control.

## Privacy

VidSave is designed for local-first operation. It does not require an account. URLs may contain access tokens; the app must not write raw URLs to logs.

## Legal

Only download content you own or have permission to download. You are responsible for complying with copyright law and site terms.


### Dependency resolution

Gradle resolves Android dependencies from Google Maven and Maven Central, with a Google-hosted Maven Central mirror configured as a fallback to reduce transient Central rate-limit failures in CI.
