# ArrivAlarm

ArrivAlarm is an Android destination-proximity alarm for commuters and travelers. It lets a user choose a destination, monitor the trip, and receive an alert when approaching the selected location.

## Project details

- Android application ID: com.aistudio.arrivalarm.mrzktw
- Namespace: com.example
- Language/UI: Kotlin and Jetpack Compose
- Minimum Android version: Android 7.0 (API 24)
- Target SDK: 36
- Maps: OpenStreetMap option and Google Maps option
- Location: Android location services and GPS positioning

## Version 1.0.1

This release fixes a startup/location crash caused by requesting a Google Maps camera update before the Google map had finished loading. Camera requests are now held until the Google Maps onMapLoaded callback and the latest pending target is replayed once. The Google Maps camera path is also disabled while OpenStreetMap is selected.

## Build requirements

- Android Studio with JDK 21
- Android SDK Platform 36.1
- Android Build Tools 36.0.0 or compatible
- Gradle 9.3.1 (the checked-in wrapper is preferred)

## Build and test

From Windows PowerShell:

1. Run .\gradlew.bat testDebugUnitTest
2. Run .\gradlew.bat assembleDebug
3. Run .\Build-Release.ps1 to run the full unit test suite and create the signed release APK.

The debug APK is written to app/build/outputs/apk/debug/.
The release APK is written to app/build/outputs/apk/release/.

Build-Release.ps1 is configured for the maintainer's Windows profile and decrypts a DPAPI-protected password stored outside the repository. Other maintainers must configure their own private signing key and credentials; never share signing material.

## Google Maps configuration

OpenStreetMap is the default provider and does not require a Google Maps API key. OpenStreetMap destination search uses Nominatim with Android Geocoder as a fallback. To enable Google Maps and Google Places-backed search, configure a restricted Google Maps Platform API key in the local .env file using the MAPS_API_KEY property. Start from .env.example.

Do not commit .env, google-services.json, access tokens, service-account files, or API keys. Restrict keys by Android application ID and signing certificate as appropriate.

## Release signing

Release builds require a private keystore and these environment variables:

- KEYSTORE_PATH
- STORE_PASSWORD
- KEY_PASSWORD

The Gradle release signing alias is upload. The maintainer signing key is stored outside this repository at ArrivAlarm-Development/AndroidSigning/ArrivAlarm-upload-v1.jks; its password is protected for the current Windows account. The encrypted secret and key are not included in GitHub. Keep protected offline backups and use the same key for every future update.

**Signing transition note for the v1.0.1 preview:** the APK previously installed from the AI Studio workspace was signed with a different debug certificate from the new local release key. Android will not install this APK as an in-place update over that copy. Keep the existing installation until its local data has been backed up; the v1.0.1 package can be installed on a fresh device or after a planned migration/reinstall. Future updates from this release must use the same new private release key.

## Repository hygiene

Build outputs, local IDE state, local environment files, Android signing keys, and Google Services configuration are excluded by .gitignore. Check git status before every commit.