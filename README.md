![CrimsonReel — Your private offline cinema](docs/banner.svg)

<p align="center">
  <a href="https://github.com/solah438-hub/CrimsonReel/releases/latest/download/CrimsonReel.apk"><img alt="Download the latest APK" src="https://img.shields.io/badge/Download_APK-E04F5F?style=for-the-badge&amp;logo=android&amp;logoColor=white"></a>
  <a href="https://github.com/solah438-hub/CrimsonReel/releases"><img alt="Release history" src="https://img.shields.io/github/v/release/solah438-hub/CrimsonReel?style=for-the-badge&amp;color=3A1B22&amp;labelColor=131823"></a>
  <img alt="Android 7 and above" src="https://img.shields.io/badge/Android-7%2B-1C2333?style=for-the-badge&amp;labelColor=131823">
</p>

CrimsonReel is an Android player for downloaded videos, gallery clips and supported links. Build a playlist and pick up where you stopped. Your library and watch positions live on your device.

## Get started

1. Download **CrimsonReel.apk** from the [latest release](https://github.com/solah438-hub/CrimsonReel/releases/latest). Open it and confirm installation in Android.
2. Choose a writable folder such as **Movies / CrimsonReel**, or use private app storage. Change this later under **Settings → Downloads**.
3. Open **Library** to add local videos. Use **Import** or Android’s share menu for a supported link you have permission to save.

> **Updating?** Keep the existing app installed. Use **Settings → Updates** to check for a signed release. If Android reports a signature conflict, back up your media before taking any action. Private app storage is removed on uninstall.

## The library

| | What you can do |
| --- | --- |
| **Continue Watching** | Swipe through unfinished videos and resume with a tap. |
| **Favorites · Watch Later** | Save a video to either collection or both from its action menu. |
| **Bulk actions** | Long-press a video, select more or select all results, then organize them, reset positions or remove library entries. |
| **Appearance** | Choose Midnight Slate, AMOLED black, Ocean, Iris or Aurora. Switch between a list and adjustable grids, or reduce motion. |
| **Player** | Practice gestures, change speed, adjust audio sync and move through your queue. |

## Headphones and screen timeout

- While the player is open, use your headphones’ play/pause gesture or button. Supported volume controls adjust media volume. Closing the player or leaving the app releases playback controls.
- The player keeps the screen awake. Under **Settings → Playback**, choose when to ask **Still watching?** after a pause. The default is 5 minutes. Choose **Never** to keep the screen awake indefinitely.
- Tap **Resume playback** to continue immediately or **Keep paused** to restart the timer. You can also resume with your headphones. After 30 seconds without a response, CrimsonReel saves your place and closes the video. With app lock enabled, the app locks immediately. Otherwise Android’s usual screen timeout applies.

## App lock and quick sharing

- Go to **Settings → Security** to set a 4–12 digit PIN or a pattern with at least four dots. Confirm it twice. When biometrics are enabled, the Android prompt opens automatically on each locked visit. Cancel to use your PIN or pattern, or tap the biometric button to retry.
- Choose **Immediately**, 15 or 30 seconds, or 1, 5, 15 or 30 minutes after leaving. A cold launch always locks a protected library. Use **Lock now** to end the current session.
- **Facebook → Share → CrimsonReel → Download** stays available without unlocking. With app lock enabled the external panel saves directly to the library and keeps private playlists hidden. Playing a video opens the protected app.
- App lock controls access inside CrimsonReel. It does not encrypt downloaded files or prevent access to a shared folder from other apps. Remember your PIN or pattern. There is no email reset.
- Removing videos keeps files by default. Select **Also delete** to permanently erase selected CrimsonReel downloads. Imported originals and separate Gallery copies stay on the device.

## Downloads and storage

- Set a preferred quality. Each source determines the available formats. Select another format before starting a download.
- Enable Wi-Fi only to wait for Wi-Fi. Pause individual jobs or resume them from Import. Interrupted jobs are checked again on network changes and app startup. Some servers require restarting transfers.
- Expand completed downloads to share or export them. Review file sizes under **Settings → Storage** before permanently deleting anything.
- Transfers use internal space for temporary files. Custom folders need Android folder access and space for the completed copy. Changing the destination affects future saves. If access expires, choose the folder again and retry.

## Updates and privacy

The app checks the [GitHub Releases API](https://docs.github.com/en/rest/releases/releases) on launch once a day after a successful check. Open **Settings → Updates** to check again, read the installed changelog offline and preview changes in the next available version. The progress ring tracks downloaded bytes. After verification, Android asks you to confirm installation. Update downloads require your action. The app verifies the SHA-256 digest, package ID, version and signing certificate before opening Android’s installer.

Resolving remote links contacts the source service. The app cannot make unavailable or access-restricted videos downloadable.

## Build

The project uses Kotlin, Jetpack Compose, Material 3, Media3, Room, Coil and [yt-dlp for Android](https://github.com/yausername/youtubedl-android).

Use JDK 21, the Android SDK with platform 37.0 and the Gradle wrapper. The debug configuration expects a local `debug.keystore` using Android’s standard debug alias and password. Never commit a keystore.

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

The APK supports arm64-v8a and x86_64. See the [signed release guide](UPDATES.md) for production builds.
