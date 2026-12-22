# Benny's Matches

Native Android IPTV & Live Sports companion built with Kotlin, Jetpack Compose, Material 3, and AndroidX Media3 (ExoPlayer).

This repository produces **two separate, focused APKs** from a shared core using Gradle product flavors:

| App | Flavor | Package ID | Manifest |
| --- | --- | --- | --- |
| **Benny's Matches** (Phone/Tablet) | `mobile` | `com.apexsports.app` | [`updates/mobile-release.json`](updates/mobile-release.json) |
| **Benny's Matches TV** (Android TV) | `tv` | `com.apexsports.app.tv` | [`updates/tv-release.json`](updates/tv-release.json) |

> **Note:** Benny's Matches does not include or supply any IPTV channels, playlists, or streaming subscriptions. Users connect their own authorized Xtream Codes or M3U sources. No personal API tokens or credentials are stored in this repository.

## Build Commands

```bash
# Run unit tests for both flavors
./gradlew testMobileDebugUnitTest testTvDebugUnitTest

# Build R8-minified release APKs
./gradlew assembleMobileRelease assembleTvRelease
```

Outputs:
- `app/build/outputs/apk/mobile/release/app-mobile-release.apk`
- `app/build/outputs/apk/tv/release/app-tv-release.apk`

## Automatic In-App Updates (OTA)

Both apps automatically check their respective manifest on launch (`AppUpdater.kt`), post a deduplicated Android notification when a newer `versionCode` is available, and verify **SHA-256 checksum**, **package name**, and **signing certificate** before prompting Android's installer.

To publish a new update:
1. Bump `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Build `assembleMobileRelease` and/or `assembleTvRelease`.
3. Upload the APK(s) to a new GitHub Release (e.g. `v1.0.1`).
4. Update `updates/mobile-release.json` and/or `updates/tv-release.json` with the new `versionCode`, `versionName`, HTTPS `apkUrl`, `sha256`, and `releaseNotes`.
