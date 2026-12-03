# BWD HydroTrack

**Group:** Waterall  
**App Name:** BWD HydroTrack

BWD HydroTrack is an Android application designed for Baguio City households navigating rotational water rationing. It provides deterministic rationing countdowns, standardized vessel reserve and runout-hour calculations, projected deficit/surplus monitoring, and crowdsourced tap-status verification backed by Firebase.

---

## Setup Instructions

### Requirements & SDK Versions
- **IDE:** Android Studio (Jellyfish / Koala or newer)
- **JDK:** Java 17
- **Gradle:** 8.12 (via included `./gradlew` wrapper)
- **Android Gradle Plugin (AGP):** 8.4.1
- **Kotlin:** 1.9.23
- **Android SDK:**
  - `compileSdk`: 35
  - `targetSdk`: 35
  - `minSdk`: 26 (Android 8.0 Oreo)
- **Dependencies:** AndroidX Core/AppCompat/ConstraintLayout/Lifecycle, Material Components, ViewBinding, Kotlin Coroutines, JUnit 4, and Firebase BoM `33.7.0` (`firebase-auth-ktx`, `firebase-firestore-ktx`, `google-services` `4.4.2`).

### How to Build & Run
1. Open the project folder in **Android Studio** and let Gradle sync finish (or use the command line below).
2. Ensure `app/google-services.json` is present (included in this submission).
3. Build the debug APK:
   ```bash
   ./gradlew assembleDebug
   ```
4. Install and launch on an emulator or physical Android device (API 26+) via Android Studio's **Run** button, or:
   ```bash
   ./gradlew installDebug
   ```
5. Run the verification suite and unit tests:
   ```bash
   ./verify.sh
   ./gradlew testDebugUnitTest
   ```

---

## Login Credentials & Testing Authentication

BWD HydroTrack uses **Firebase Email/Password Authentication** (`AuthActivity`).
- **No hardcoded or pre-seeded account is required.**
- To test the app, tap **Register / Sign Up** on the login screen and create a new account using:
  - **Full Name:** any non-empty name
  - **Email:** any valid email address (e.g., `tester@waterall.org`)
  - **Password:** at least 6 characters (e.g., `waterall123`)

---

## Known Issues / Limitations

- **Firebase Connectivity:** Live multi-device crowdsourced tap reports and user authentication require an active internet connection and valid Firebase project configuration (`app/google-services.json`). When offline or if Firestore is unavailable, the app falls back to local seeded peer reports.
- **Notifications Permission (Android 13+):** Rationing window alerts require granting the `POST_NOTIFICATIONS` runtime permission on API 33+.

---

## License

MIT
