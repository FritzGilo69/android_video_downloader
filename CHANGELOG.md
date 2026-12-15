# Changelog

All notable changes to this project are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions use the
`version.properties` values.

## [Unreleased]

### Fixed

- Keep Apache Commons Compress intact for R8 release builds; minification had
  made `AsiExtraField` non-concrete, so `YoutubeDL.init()` failed and the Home
  header stayed on “Preparing…” forever.
- Treat engine initialization failures (`Error`/`ExceptionInInitializerError`)
  as failed instead of leaving the UI stuck in the initializing state.
- Publish exactly one media output per download instead of copying every matching
  file while recording an arbitrary first entry.
- Fail safely when a resumed HTTP download cannot rename its partial file, instead
  of continuing with misaligned byte accounting.
- Bound Search response reads so a large or hostile response cannot exhaust memory.
- Restore the emulator regression gate: assertions now match the current UI strings
  (`MyDownloader`, `Paste`, `Detect formats`).
- Localize download status details, trim summaries, stage labels, validation
  messages, storage estimates and the fallback error text.
- Narrow the FileProvider paths to `Download/MyDownloader/` instead of exposing the
  entire public Downloads tree.
- Stop `ACTION_VIEW` links from triggering automatic format inspection; only an
  explicit `ACTION_SEND` share auto-detects.

### Changed

- Removed the Internet Search tab and its web/Media providers; the app is now
  focused exclusively on downloading links you share or paste.
- Home is now source-first: it shows only the link field, Paste and Detect
  formats until media is detected, then reveals the download options, and
  returns to the compact state after a completed download.
- Media-engine status and yt-dlp updates now live only in Settings.
- The filename field has a clear button, and the video preview has a seekbar
  with Set start / Set end actions for the trim range.
- The format picker collapses provider duplicates to one video choice per
  resolution (plus 60fps variants) and one audio choice per codec family.
  Audio choices are labelled MP3 because downloads are always converted to MP3.
- Removed the duplicate Settings gear in the Home top bar; the Settings bottom
  tab is the single entry point.
- Version metadata moved to `version.properties`; dependencies moved to
  `gradle/libs.versions.toml`.
- GitHub Actions are pinned to commit SHAs, and tag pushes publish verified,
  signed release artifacts.
- Split UI file actions and formatting helpers out of `MainActivity.kt`.
- Removed duplicate launcher icon assets and unused string resources.
- Added a release workflow, `SECURITY.md`, issue templates and this changelog.

## [1.3.2]

- Version bump for the merged download queue and settings work.

## [1.3.1]

- Previous published version code.
