# Privacy policy

Video Downloader processes media locally on your device.

## What the app collects

The app does not collect, transmit, sell or share personal data. There are no
accounts, analytics SDKs, advertising SDKs, crash-reporting services or tracking
identifiers.

## Network access

Network access is used only to:

- fetch the media URL you explicitly provide, and
- optionally download a yt-dlp update from GitHub after you tap **Update**.

The app does not send your download history, device identifiers or usage data to
the developer or to third parties.

## Data stored on the device

- **Recent downloads:** scheme, host, port and path of the links you download.
  Query strings, fragments and embedded credentials are removed. At most 50
  entries are stored and you can clear them from the app.
- **Download files:** saved to `Downloads/VideoDownloader` on your device.
- **Temporary files:** kept in app-specific storage while a download is in
  progress, deleted after the file is published, and stale folders are removed
  after seven days.
- **Settings:** theme mode, default output (video or audio), auto-detect after
  sharing, and the last requested yt-dlp release tag. Stored only on this device.

Android cloud backup and device-to-device transfer are disabled for this app.

## Permissions

- **Internet:** fetch media and optional yt-dlp updates.
- **Notifications (Android 13+):** show download progress. Optional; downloads
  still work if denied.
- **Foreground service / data sync:** keep a download running while the app is
  in the background.
- **Storage (Android 7–9 only):** write to the public Downloads folder.

## Children

The app is not directed at children and does not knowingly collect data from
anyone.

## Changes

Material changes to this policy will be published in this repository.

## Contact

For privacy questions, open an issue at
<https://github.com/FritzGilo69/android_video_downloader/issues>.
