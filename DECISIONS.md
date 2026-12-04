# NG_KeepAwake — Decisions

## Repository baseline
- The supplied repository was empty on 2026-12-04; native Android project bootstrapped on `main`.
- Package/application ID: `com.ng.keepawake`; user-visible name: `NG_KeepAwake`.

## Architecture decisions
- Kotlin, Jetpack Compose Material 3, Glance, Preferences DataStore, Coroutines/StateFlow, Gradle Kotlin DSL and version catalog.
- Foreground service owns runtime resources; persisted desired settings are repository-owned.
- Preferred 1×1 non-touchable overlay with `FLAG_KEEP_SCREEN_ON`; bounded screen wake lock fallback when overlay access is absent.
- Never override physical power-button screen-off or keyguard.
- Optional permissions degrade gracefully. No ads, analytics, or network permission.

## Dependency baseline checked 2026-12-04
- AGP 9.5.0 / Gradle 9.6.0; Kotlin plugins 2.4.20.
- Compose BOM 2026.11.01; Activity Compose 1.13.0; SplashScreen 1.2.0; DataStore 1.3.0; Glance 1.2.0; Lifecycle 2.11.1.
- Versions were checked against Android Developers release notes and stable version pages.

## Platform constraints
- Android 14+ special-use FGS subtype property; Android 15 boot FGS restrictions.
- Exact alarms optional; inexact fallback.
- Overlay, Usage Access, notification permission, exact alarms and battery optimization exemption are optional.
- Wake lock can increase battery drain; dimming does not eliminate burn-in risk.

## Implementation progress
- Phase 0: repository inspection complete (empty repository).
- Phase 1: Gradle Kotlin DSL, pinned wrapper 9.6.0, app module, Compose entry point, vector launcher/monochrome/status icons, adaptive and round launcher declarations, splash theme, strings and docs committed. Build not yet executed.
- Phase 2: foreground service, overlay and bounded wake-lock fallback, persisted state, notification and primary Compose toggle committed.
- Phase 3: Quick Settings tile with onStartListening refresh, state sync and Android 13+ Add Tile flow committed.
- Phase 4: timer expiry, charging-only pause/resume, and low-battery cutoff committed.
- Phase 5: dim brightness override, theme, haptics, and permission explanation/settings entry points committed. Notification permission is optional and requestable; denial does not block service operation.
- Phases 6–10: pending.
