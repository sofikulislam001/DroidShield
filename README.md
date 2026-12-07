# DroidShield

**Protect Your Privacy. Secure Your Device.**

A native Android privacy-permission inspector built with Kotlin and Jetpack Compose. Theme: Midnight Navy, Neon Emerald, Electric Cyan and Purple.

## Included
- Device dashboard with estimated privacy score and app/risk counts.
- Installed-app inventory, including system apps, search and risk filters.
- Per-app inspector: package, version, install/update dates, declared and currently granted permissions.
- Heuristic risk indicators for sensitive permissions (camera, microphone, location, contacts, SMS, call logs, media and sensors).
- Android special-access shortcuts: usage access, overlays, notification listener, accessibility, unknown app installs and security settings.
- Scan history for the current app session and shareable plain-text security report.
- GitHub Releases shortcut for manually checking app updates.
- GitHub Actions workflow builds a debug APK on pushes to main and manual workflow dispatch.

## Build
Open this repository in Android Studio (JDK 17, Android SDK 35), then run `gradle assembleDebug`.

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

On GitHub: **Actions → Android APK Build → latest run → Artifacts → DroidShield-debug-apk**.

## Android privacy and platform limits
- `QUERY_ALL_PACKAGES` is used for the app inventory. Google Play distribution requires policy review and a permitted core use case for broad package visibility.
- Android prevents ordinary apps from silently granting/revoking another app's permissions. DroidShield opens Android settings; the device owner makes changes.
- Special-access screens and visibility vary by Android version and manufacturer.
- Risk scores are heuristics based on permission grants. They are **not** malware detection, antivirus results, or a guarantee that an app is malicious/safe.
- Android does not expose reliable last-used timestamps to ordinary apps without Usage Access. This build does not claim to identify unused apps.
- Scan history is held in memory for the current app session. Reports are shared through Android's chooser; DroidShield does not upload the inventory.
- Updates are checked by opening GitHub Releases. APK installation must be initiated and confirmed by the user.

## App identity
- Application ID: `com.droidshield.app`
- Minimum Android: 8.0 (API 26)
- Target SDK: 35
- Version: 1.0.0 (versionCode 1)

Keep the same application ID and signing key for future updates, and increment versionCode for each release.


<!-- Build trigger: 2026-12-07T19:17:10.723Z -->
