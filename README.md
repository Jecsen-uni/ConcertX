# ConcertX

We built ConcertX for the COSC6103001 Mobile Technology Solution lab. It's an Android app for finding concerts in Indonesia, buying tickets, and managing purchases. We used Kotlin, XML layouts, and SQLite.

## Features

- Register an account and verify sign-in with a six-digit SMS code. Codes expire after three minutes and can be resent up to three times per login.
- Browse concerts and search the cached catalog by title, artist, or city.
- Buy tickets, update quantities, or delete purchases. Each action updates the available stock in SQLite.
- See the venue pin on the embedded map or tap **Open in Google Maps** to open the location.

## Run locally

1. Clone or download this repository and open its root folder in **Android Studio Quail 1**.
2. Install **Android SDK Platform 37** and **Build-Tools 37.0.0** through SDK Manager, then sync Gradle with **JDK 21**.
3. Select the **app** run configuration and choose an Android device. For a full sign-in demo, use a phone with an active SIM and grant SMS permission when prompted.

To build the debug APK from PowerShell, run the following from the repository root.

```powershell
.\gradlew.bat :app:assembleDebug
```

## Google Maps

To show the embedded venue map, enable **Maps SDK for Android** in a billing-enabled Google Cloud project. Restrict your key to that SDK and to the Android package `id.concertx.app` with your signing certificate’s SHA-1. For a debug build, find the fingerprint with `.\gradlew.bat :app:signingReport`. [Google Maps setup guide](https://developers.google.com/maps/documentation/android-sdk/get-api-key)

Add your key to the root `local.properties` file and rebuild. Git ignores this file. Use a device or emulator with Google Play services for the embedded map.

```properties
MAPS_API_KEY=your_maps_sdk_key
```

The **Open in Google Maps** button works without a key and opens the same venue coordinates.

## Testing

Start an Android emulator or connect a device, then run lint and the instrumented tests from PowerShell.

```powershell
.\gradlew.bat :app:lintDebug :app:connectedDebugAndroidTest
```

The tests cover registration, OTP expiry and resend limits, search, ticket purchases, updates and deletions, and sign-out. They simulate the SMS sender.

## Data and assets

Volley fetches the concert catalog from the JSON endpoint supplied with the lab. The app stores it in SQLite for browsing and search. [Lab concert JSON feed](https://gist.githubusercontent.com/axelkrnwn/31139c9cfee4aca4acee3a36907a8c7e/raw/f4be1d6783d4331363e92b1bc450bf77259ea07c/concertx.json)

The concert posters came with the lab materials. [LANY poster](app/src/main/res/drawable-nodpi/lany.jpg), [NIKI poster](app/src/main/res/drawable-nodpi/niki.jpg), [Tulus poster](app/src/main/res/drawable-nodpi/tulus.jpg).
