# PRINCIPLES: Governance, Escalations & Defaults

This document governs engineering practices, default patterns, and mandatory escalation triggers for the **BWD HydroTrack** project developed by team **Waterall**.

---

## 1. Architectural Defaults

1. **Language & Toolchain:**
   - **Kotlin** is the default language for all application logic and Android components.
   - Clean separation between pure domain models/calculators and Android UI Framework dependencies. Domain classes must NOT import Android SDK classes (`android.*`) so that invariants can be tested in pure JVM unit tests without mocks.
2. **Architecture:**
   - Model-View-ViewModel (MVVM) with StateFlow / LiveData or clean observer delegates.
   - ViewBinding for zero-reflection, type-safe XML layout binding.
   - Screen View Delegates (`CalendarViewDelegate`, `ReservesViewDelegate`, `ReportViewDelegate`) decouple screen-specific view binding, state observation, and listeners from `MainActivity`, keeping activity controllers lightweight and focused on navigation routing and lifecycle coordination.
3. **Data Immutability:**
   - Domain models are Kotlin `data class` types with `val` properties. State transformations return new immutable copies.

---

## 2. Standard Escalation Triggers

Any developer or agent encountering the following situations must halt, report, and request explicit human review:

| Category | Escalation Trigger | Required Action |
| :--- | :--- | :--- |
| **Dependencies** | Adding any third-party Android library or Gradle plugin | Document license, binary footprint, and justification before adding to `build.gradle.kts`. |
| **Approved Dependencies** | `com.google.gms:google-services` (`4.4.2`) & `com.google.firebase:firebase-bom` (`33.7.0` / `firebase-firestore-ktx`, `firebase-auth-ktx`) | Apache-2.0 license; ~1–2 MB footprint; approved for real-time multi-device crowdsourced tap report synchronization, offline caching, and user authentication. |
| **Domain Schema** | Modifying container types, zone schedules, or report states | Update `LAWS.md` and ensure all law invariant tests pass before modifying UI. |
| **Public API** | Changing repository contracts, calculation interfaces, or JSON schemas | Stage deprecation or obtain approval from peer developers. |
| **Platform Min SDK**| Bumping `minSdk` above 26 or changing build tools version | Verify device compatibility target for local users and submission rubric. |

---

## 3. Code Standards & Semantic Error Prevention

1. **Calculations:**
   - Never perform division without checking for zero divisor ($R = 0$). Always handle edge conditions gracefully (e.g., return infinite reserve or zero deficit).
2. **Timers & Background Tasks:**
   - Countdown timers must be lifecycle-aware. Stop any running countdown handlers or coroutine loops in `onDestroy()` / `onStop()` to prevent memory leaks and thread crashes.
3. **Time Formatting:**
   - All countdown and schedule timestamps must format as two-digit padded strings (`02:47:13`, `06:00 AM – 10:00 AM`).
4. **Input Synchronization & Cursor Preservation:**
   - Any programmatically updated `EditText` (e.g., from StateFlow collectors or stepper buttons) must use `InputSyncHelper.shouldUpdateContainerCount`, `InputSyncHelper.shouldUpdateConsumption`, or `InputSyncHelper.shouldUpdateSupplyHours` to avoid overwriting user edits or backspaced blank states.
   - Always append `editText.setSelection(editText.text.length)` after `setText` calls so that the cursor stays anchored at the end of the input instead of jumping to index 0.
   - For keyboard submission in input fields (Daily Use and Hours to Next Supply in Reserves, and Note (optional) in Report), dismiss the blinking cursor, clear focus, and hide the soft input upon keyboard Enter or IME Done action (using `InputSyncHelper.isEnterOrDoneAction`). Restore cursor visibility dynamically when the field is clicked or regains focus.
5. **User Communication, Intents & Notifications:**
   - All local notifications must register their channel via `HydroTrackNotificationHelper.ensureNotificationChannel`, check `POST_NOTIFICATIONS` permission on Android 13+ (API 33+) before posting, and route taps back into `MainActivity` (`launchMode="singleTop"`) using `PendingIntent.FLAG_IMMUTABLE` and `StatusCommunicationFormatter` extras.
   - Implicit sharing (`Intent.ACTION_SEND` via `Intent.createChooser`) must declare its `<queries>` intent in `AndroidManifest.xml` and handle `ActivityNotFoundException` gracefully with a `Toast`.
