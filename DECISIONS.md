# NG_KeepAwake — Decisions

## Repository baseline
- The supplied repository was empty on 2026-12-04; native Android project bootstrapped on `main`.
- Package/application ID: `com.ng.keepawake`; user-visible name: `NG_KeepAwake`.

## Architecture decisions
- Kotlin, Jetpack Compose Material 3, Glance, Preferences DataStore, Coroutines/StateFlow, Gradle Kotlin DSL and version catalog.
- Foreground service owns runtime resources; persisted desired settings are repository-owned.
- Required 1×1 non-touchable overlay with `FLAG_KEEP_SCREEN_ON`. A weaker wake-lock fallback is not silently enabled; missing overlay access blocks start and directs the user to Settings.
- Never override physical power-button screen-off or keyguard.
- Optional permissions degrade gracefully. No ads, analytics, or network permission.

## Dependency baseline checked 2026-12-04
- AGP 9.5.0 / Gradle 9.6.0; Kotlin 2.5.0 (stable release 2026-12-02).
- Compose BOM 2026.06.01 is deliberately pinned: newer Compose 1.12+ requires compileSdk 37, while this app must stay at compileSdk 35. This BOM carries the stable 1.11.x Compose line compatible with the requested SDK constraint.
- Activity Compose 1.10.1 (latest stable line compatible with compileSdk 35; 1.11+ requires API 36); Core SplashScreen 1.2.0; DataStore 1.3.0; Glance 1.2.0; Coroutines 1.11.0. Lifecycle Compose is omitted because this app does not use it, avoiding a transitive compileSdk 37 requirement.
- AGP 9.5.0 requires Gradle 9.6.0 and supports API 37; build tools 36.0.0 installed while compileSdk remains 35.
- Built-in Kotlin is disabled in favor of the Kotlin Android/Compose plugins pinned at 2.5.0. AGP 9.5's new DSL is temporarily disabled because the external Kotlin Android plugin is not yet compatible with that DSL; this is documented by the Gradle build properties.

## Platform constraints
- Android 14+ special-use FGS subtype property; Android 15 boot FGS restrictions.
- Exact alarms optional; inexact fallback. Schedule alarms use `setAndAllowWhileIdle` so Doze can deliver permitted idle alarms; no attempt is made to disable Doze.
- Overlay, Usage Access, notification permission, exact alarms and battery optimization exemption are optional.
- Wake lock can increase battery drain; dimming does not eliminate burn-in risk.

## Implementation progress
- Phase 0: repository inspection complete (empty repository).
- Phase 1: Gradle Kotlin DSL, pinned wrapper 9.6.0, app module, Compose entry point, vector launcher/monochrome/status icons, adaptive and round launcher declarations, splash theme, strings and docs committed. `./gradlew assembleDebug` verified successfully in CI; debug APK and store PNG generated.
- Phase 2: foreground service, overlay and bounded wake-lock fallback, persisted state, notification and primary Compose toggle committed.
- Phase 3: Quick Settings tile with onStartListening refresh, state sync and Android 13+ Add Tile flow committed.
- Phase 4: timer expiry, charging-only pause/resume, and low-battery cutoff committed.
- Phase 5: dim brightness override, theme, haptics, and permission explanation/settings entry points committed. Notification permission is optional and requestable; denial does not block service operation.
- Phase 6: weekly schedule calculator/AlarmManager exact-inexact fallback, reboot/time/timezone/exact-alarm-permission re-registration, tap-to-resume notification, Glance widget and vector widget preview committed.
- Phase 7: selected launchable-app picker, UsageStatsManager event polling every 2 seconds only while per-app mode is active, Usage Access degradation to Paused, and battery trade-off text committed.
- Phase 8: periodic overlay-permission recovery, sticky battery evaluation, combined charging/per-app gates, low-power/call-mode auto-dimming, fallback-lock Error state, and screen-off/keyguard non-interference documented and implemented.
- Phase 9: unit tests cover timer, battery rules, state machine and schedule calculations; instrumented branding test added. UI/device execution is not available in this environment.
- Phase 10: CI run 47294237543 passed: `assembleDebug`, instrumented test APK compilation, `test`, and `lint` (zero lint errors). Debug APK, AndroidTest APK, and 512×512 store PNG uploaded as artifact `NG_KeepAwake-debug`. Signing template committed; no real keys.

## Defaults and assumptions

- Weekly schedule is disabled by default; its initial editable window is weekdays 09:00–17:00.
- Auto-off defaults to Never. Custom timer range is 5–480 minutes in 5-minute increments.
- Battery auto-off defaults to disabled (0%); its selectable threshold range is 1–50%.
- Per-app mode defaults off with no selected apps; the app picker lists launcher-visible apps only and does not request QUERY_ALL_PACKAGES.
- Overlay mode is preferred. Limited fallback uses a 10-minute screen wake-lock timeout renewed every 8 minutes. Dim mode sets overlay brightness to 5%; fallback intentionally does not alter system brightness because WRITE_SETTINGS is not requested.
- Low-power and call audio modes automatically dim the overlay. No READ_PHONE_STATE permission is requested; call handling relies on AudioManager mode and leaves the power button, keyguard, and proximity sensor in control.
- Haptics default on; theme defaults to System. Notification, overlay, usage, exact-alarm, and battery-optimization access remain user-controlled.
- No Android emulator/device is attached to CI; device UI, tile, notification, widget, Doze, and OEM behavior still require physical/emulator validation.
- Green verification run: https://github.com/FritzGilo69/KeepAwake/actions/runs/47294237543 (commit `e49422ebb9e29953027d3d56b43cc6c7801c1052`).


## Reliability/UI corrective pass (2026-12-04)

- Quick Settings now explicitly restores the repository on click and on listening. The old click path did read the persisted enabled flag directly, so the confirmed defect was not a default-StateFlow read; the concrete unsafe behavior was starting a background service to stop a session, plus no overlay-permission gate.
- Replaced tile, widget, and notification stop-service launches with an explicit in-process stop BroadcastReceiver. This avoids background-service-start restrictions for stop actions.
- Overlay access is now a hard precondition. Previous builds silently selected a timed wake lock and reported Limited; new builds do not start in that mode. Stale persisted Limited sessions are migrated to Off because the old process-owned wake lock cannot survive process death.
- Added failure containment around foreground-service startup and OEM WindowManager overlay failures.
- Replaced the single long scrolling page with Control, Automation, and Settings navigation and grouped cards.
- Device crash reproduction is still pending a Logcat stack trace from the affected phone. Static code review identified and corrected the unsafe cold-start/state and background stop paths; do not treat this as proof of the user's exact crash signature.
