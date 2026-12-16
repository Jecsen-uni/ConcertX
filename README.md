# ConcertX

ConcertX is a Kotlin Android app for discovering concerts in Indonesia and managing ticket purchases. It was built for the Mobile Technology Solution lab and uses Android XML layouts.

## Features

- Browse the concert catalog and search by title, artist, or city.
- Register and sign in with SMS one-time password verification.
- Buy tickets and edit or delete purchases. Ticket quantities and available stock are stored in SQLite.
- View concert details and open the venue in Google Maps.

The app fetches its catalog from the [lab’s concert JSON feed](https://gist.githubusercontent.com/axelkrnwn/31139c9cfee4aca4acee3a36907a8c7e/raw/f4be1d6783d4331363e92b1bc450bf77259ea07c/concertx.json) using Volley and caches it in SQLite.

## Run locally

1. Open the repository root in **Android Studio Quail 1** and sync Gradle with JDK 21.
2. Install **Android SDK Platform 37** and **Build-Tools 37.0.0** through SDK Manager.
3. Select an emulator or an Android device and run the **app** configuration. Use a physical Android device with an active SIM to verify real SMS delivery.

Use the Gradle wrapper to build the debug APK from PowerShell.

```powershell
.\gradlew.bat :app:assembleDebug
```

## Venue maps

Each concert’s **Venue location** section has an **Open in Google Maps** button. It opens a pin at the catalog coordinates and works without an API key.

To enable the embedded map, add a Maps SDK for Android key to the root `local.properties` file and rebuild. Restrict the key to the Maps SDK for Android, package name `id.concertx.app`, and the SHA-1 fingerprint of your signing certificate.

```properties
MAPS_API_KEY=your_maps_sdk_key
```

## Verification

Run lint and the instrumented tests from PowerShell. Connect an Android device or start an emulator before running the tests.

```powershell
.\gradlew.bat :app:lintDebug :app:connectedDebugAndroidTest
```

The tests use a simulated SMS sender to verify OTP behavior and exercise registration, concert search, ticket purchases and updates, and sign-out.
