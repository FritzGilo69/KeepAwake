# NG_KeepAwake — Decisions

## Repository baseline
- The supplied repository was empty on 2026-12-04 (GitHub reports size 0 and no default-branch contents).
- Bootstrap a native Android application from scratch on the existing `main` branch.
- Package/application ID: `com.ng.keepawake`; Kotlin code namespace: `com.ng.keepawake`; product-facing name: `NG_KeepAwake`.

## Architecture decisions
- Kotlin, Jetpack Compose Material 3, Glance, Preferences DataStore, Coroutines/StateFlow, Gradle Kotlin DSL and a version catalog.
- A started foreground service owns runtime resources; repository persistence is the durable source of desired settings and observable status.
- Use a 1×1 non-touchable application overlay with `FLAG_KEEP_SCREEN_ON`; use a bounded screen wake lock only when overlay permission is unavailable.
- Do not claim a wake lock or overlay can override the physical power button, keyguard, thermal controls, or OEM policy.
- Optional permissions degrade gracefully. No analytics, ads, or network permission.
- Use a new commit for each implementation phase; record unavailable local build/emulator capabilities explicitly.

## Safety and platform constraints
- Android 14+ special-use foreground services require the special-use type and subtype property; Android 15 boot restrictions may prevent boot-starting this FGS.
- Exact alarms are optional; use inexact scheduling when exact-alarm access is unavailable.
- `SYSTEM_ALERT_WINDOW`, Usage Access, notification permission, exact alarms and battery-optimization exemption are optional and must be explained before linking to settings.
- A wake lock can increase battery drain; dimming is an opt-in compromise and does not eliminate burn-in risk.

## Implementation progress
- Phase 0: repository inspection complete; repository was empty.
- Phase 1 onward: pending.
