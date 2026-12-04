# NG_KeepAwake — Decisions

## Repository baseline
- The supplied repository was empty on 2026-12-04.
- Bootstrapped a native Android app on `main`.
- Package/application ID: `com.ng.keepawake`; user-visible name: `NG_KeepAwake`.

## Architecture decisions
- Kotlin, Jetpack Compose Material 3, Glance, Preferences DataStore, Coroutines/StateFlow, Gradle Kotlin DSL and version catalog.
- Foreground service owns runtime resources; persisted desired settings are repository-owned.
- Preferred 1×1 non-touchable overlay with `FLAG_KEEP_SCREEN_ON`; bounded screen wake lock fallback when overlay access is absent.
- Never override physical power-button screen-off or keyguard.
- Optional permissions degrade gracefully. No ads, analytics, or network permission.

## Platform constraints
- Android 14+ special-use FGS subtype property; Android 15 boot FGS restrictions.
- Exact alarms optional; inexact fallback.
- Overlay, Usage Access, notification permission, exact alarms and battery optimization exemption are optional.
- Wake lock can increase battery drain; dimming does not eliminate burn-in risk.

## Dependency baseline checked 2026-12-04
- Android Gradle Plugin 9.5.0, Gradle 9.6.0 (AGP compatibility documentation).
- Kotlin Gradle/Compose plugins 2.4.20.
- Compose BOM 2026.11.01; Activity Compose 1.13.0; SplashScreen 1.2.0; DataStore 1.3.0; Glance 1.2.0; Lifecycle 2.11.1.
- Source: Android Developers release/version pages (Compose BOM and AGP 9.5.0 compatibility).

## Implementation progress
- Phase 0: repository inspection complete (empty repository).
- Phase 1: initial project files and vector branding committed. Local Gradle build not yet run; wrapper distribution files remain to be added.
- Phases 2–10: pending.
