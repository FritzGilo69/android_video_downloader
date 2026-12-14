# Security policy

## Reporting a vulnerability

Please do not open a public issue for security problems. Report them privately to
the repository owner through GitHub's **Security → Report a vulnerability** flow:

<https://github.com/FritzGilo69/android_video_downloader/security/advisories/new>

Include the affected version, Android version, reproduction steps and any relevant
logs. You can expect an initial response within seven days.

## Scope

This app downloads media and arbitrary HTTPS files chosen by the user, executes a
bundled Python/FFmpeg media engine, and can replace yt-dlp with a newer release
after SHA-256 verification. Reports that are especially useful:

- Path traversal or unexpected file writes outside the chosen destination.
- URI-permission leaks through shares, `FileProvider` paths or exported intents.
- Bypass of the HTTPS-only input check or the cleartext-traffic policy.
- Signature or digest verification weaknesses in the yt-dlp updater.
- Denial of service through crafted responses, filenames or media metadata.

## Supported versions

Security fixes are applied to the latest release on `main`. Older version codes are
not maintained.
