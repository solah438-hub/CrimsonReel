# Updating CrimsonReel

Version 1.2.4 has versionCode 11 and uses the same release certificate as the 1.0.1 phone build. The original AI Studio 1.0 APK used a different signing key. Keep a backup before moving any other device from that original build.

## Build on this Windows account

1. Keep the application ID `com.aistudio.crimsonreel.qxvkmr`. Increase `versionCode` in `app/build.gradle.kts` above every previously distributed version and set a new version name. Update the installed notes in `app/src/main/res/raw/changelog.txt` and use the same bullets in the GitHub release.
2. Preserve Room migrations. The four active tables share the same layout in database versions 1, 2 and 3. Version 4 adds two collection flags with empty defaults. If a future change alters the tables, write and test a migration with populated data. Preserve media paths and preference keys.
3. Run `./scripts/build-update.ps1` from PowerShell. Distribute only the verified `dist/CrimsonReel.apk` after the script succeeds.
4. For a connected phone, run `./scripts/install-update.ps1 -Serial DEVICE_SERIAL`. It checks the release package, version and certificates, then uses an in-place install. Leave the existing app installed if any check fails.
5. Verify the installed version, first install time, library, playlists, downloads and settings. Test playback on a known local file.

## Protect the signing identity

- Preserve `%LOCALAPPDATA%\CrimsonReel\signing\CrimsonReel.p12` and its password. The password file uses Windows DPAPI and depends on the current account and computer. Before replacing or resetting Windows, keep the password in a secure password manager and back up the keystore securely. A copy of the DPAPI file alone is insufficient for moving machines.
- Keep credentials outside source control. The public certificate fingerprint in `scripts/signer.sha256` verifies identity and cannot recreate a key.
- A missing key, unexpected certificate, lower version or failed migration needs investigation. Avoid uninstalling the app or clearing its data.


## Publish to GitHub

Create a release from a clean main branch after building and testing the signed APK. The release tag must use vMAJOR.MINOR.PATCH and the asset name must be CrimsonReel.apk. Run the following from the project root with GitHub CLI authenticated, replacing the version for each release.

```powershell
git push origin main
gh release create v1.2.4 dist/CrimsonReel.apk --target (git rev-parse HEAD) --title "CrimsonReel 1.2.4" --notes-file app/src/main/res/raw/changelog.txt
```

The app reads the latest published stable GitHub release. Drafts, prereleases and ordinary commits do not trigger an update. Keep the signing key on the trusted build machine.
