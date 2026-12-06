# Changelog

## 1.1.0 - 2026-12-06

- Added **Scheduled Trips ("Schedule for Going")**: create recurring weekday/weekend or one-time departure schedules that automatically arm GPS arrival tracking (or post a tap-to-arm notification) via `AlarmManager`, with full reboot persistence (`BootCompletedReceiver`) and safe Room DB v1 -> v2 migration.
- Redesigned the app with a **Glassmorphism UI** system (`GlassBackdrop`, `GlassCard`, `GlassStatusBadge`, `GlassSectionHeader`, and floating `GlassBottomNavigationBar`) across Map overlays, Schedules, Saved Stops, and Settings.
- Upgraded **Settings & System Reliability** with a 6-point Permission Health Dashboard covering Precise GPS, Background Location ("Allow all the time"), Notifications, Full-Screen Lock-Screen Alarm, Exact Schedule Alarms, and Unrestricted Battery (Doze exemption), plus quick radius presets.
- Removed unused template dependencies (`google-services`, commented Firebase/CameraX/Retrofit/Moshi slop), removed AI Studio Secrets/SHA-1 debug UI from production Settings, replaced template `ExampleUnitTest` with `ScheduleCalculatorTest`, and added a GitHub Actions CI/CD workflow to run tests and build downloadable APKs automatically.

## 1.0.1 - 2026-12-03

- Fixed startup and location-update crash caused by calling Google Maps `CameraUpdateFactory` before the Google map had finished loading.
- Held Google Maps camera focus requests until `onMapLoaded` and replayed the latest pending target once.
- Disabled the Google Maps camera update path while OpenStreetMap is selected.
- Added unit tests for `MapCameraRequestGate` and updated Robolectric test SDK coverage.
