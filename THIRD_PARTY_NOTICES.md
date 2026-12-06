# Third-party notices

This application combines several third-party components. The list below is
provided for attribution and license compliance; it is not legal advice. When
redistributing a build, keep the applicable license texts and make the
corresponding source available as required.

## Runtime components

| Component | Version | License | Notes |
| --- | --- | --- | --- |
| [youtubedl-android](https://github.com/yausername/youtubedl-android) | 0.18.1 | GPL-3.0 | Android wrapper that embeds yt-dlp, Python, FFmpeg and QuickJS. This dependency makes the combined application subject to GPL-3.0. |
| [yt-dlp](https://github.com/yt-dlp/yt-dlp) | Bundled, updatable | Unlicense | Media extraction engine. The app can replace it with a newer release after SHA-256 verification. |
| [FFmpeg](https://ffmpeg.org/) | Bundled with youtubedl-android | LGPL-2.1-or-later or GPL-2.0-or-later depending on build configuration | Used for merging and audio extraction. The bundled binary is supplied by youtubedl-android; verify its build configuration before redistribution. |
| [Python](https://www.python.org/) | Bundled with youtubedl-android | PSF-2.0 | Runtime for the yt-dlp zipapp. |
| [QuickJS](https://bellard.org/quickjs/) | Bundled with youtubedl-android | MIT | JavaScript runtime used by yt-dlp for some extractors. |
| [Jackson](https://github.com/FasterXML/jackson) | Transitive via youtubedl-android | Apache-2.0 | JSON mapping inside youtubedl-android. |
| [Apache Commons IO](https://commons.apache.org/proper/commons-io/) | Transitive via youtubedl-android | Apache-2.0 | File utilities inside youtubedl-android. |

## Android and Kotlin libraries

The following are licensed under Apache-2.0 unless noted otherwise:

- AndroidX Core, Activity, Lifecycle and Jetpack Compose (including Material 3 and
  Material Icons), pinned through Compose BOM 2026.06.01.
- Kotlin standard library and Kotlin coroutines.
- JUnit 4.13.2 (Eclipse Public License 1.0) is used only for unit tests and is not
  shipped in the application.

## Source availability

The application source is this repository. The corresponding source for
youtubedl-android, yt-dlp, FFmpeg, Python and QuickJS is available from the upstream
projects linked above. Distributors of modified GPL-3.0 builds must also make their
modified source available under GPL-3.0.

## Full license texts

- GPL-3.0: [LICENSE](LICENSE)
- yt-dlp (Unlicense): <https://github.com/yt-dlp/yt-dlp/blob/master/LICENSE>
- FFmpeg: <https://ffmpeg.org/legal.html>
- Python: <https://docs.python.org/3/license.html>
- QuickJS: <https://bellard.org/quickjs/LICENSE>
- AndroidX: <https://www.apache.org/licenses/LICENSE-2.0>
