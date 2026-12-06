# ArrivAlarm

ArrivAlarm is a production-ready Android destination-proximity alarm and commute scheduler for commuters and travelers. Choose a destination, schedule recurring or one-time trips, and get woken up with a full-screen lock-screen alarm when approaching your stop.

## What's New in v1.1.0

- **Scheduled Trips**: Schedule recurring (Weekdays, Weekends, Daily, custom days) or one-time commutes that automatically arm GPS tracking at departure time and survive device reboots.
- **Glassmorphism UI**: Translucent frosted glass surfaces, ambient depth backdrops, specular borders, and a floating glass navigation bar in both Commuter Night and Transit Daylight modes.
- **System Reliability & Permission Health**: Dedicated Settings dashboard checking Precise GPS, Background Location, Notifications, Full-Screen Lock-Screen Alarm, Exact Schedule Alarms, and Unrestricted Battery (Doze exemption).
- **Automated CI/CD Builds**: GitHub Actions workflow runs unit tests and builds a downloadable APK artifact on every push to `main`.

## Project details

- Android application ID: `com.aistudio.arrivalarm.mrzktw`
- Namespace: `com.example`
- Version: `1.1.0` (`versionCode = 3`)
- Language/UI: Kotlin & Jetpack Compose (Material 3 + Glassmorphism)
- Minimum Android version: Android 7.0 (API 24)
- Target SDK: 36
- Maps: OpenStreetMap (default, free) and Google Maps (optional)

## Build & Test

- Run unit tests: `./gradlew testDebugUnitTest`
- Build debug APK: `./gradlew assembleDebug`
- Build signed release APK (Windows PowerShell): `.\Build-Release.ps1`
