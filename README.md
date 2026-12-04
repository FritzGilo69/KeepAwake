# NG_KeepAwake

Native Android utility that keeps the display awake, controlled from Quick Settings, a persistent notification, and a home-screen widget.

## Build
- Android Studio / Android SDK with API 35
- JDK 17
- Gradle wrapper (being finalized during scaffold phase)

Open the repository in Android Studio and allow Gradle sync. Copy `local.properties.example` to `local.properties` and set `sdk.dir` if Android Studio does not do so automatically.

## Permissions
All optional permissions will be requested only after an explanation in onboarding. Overlay access enables the preferred 1×1 keep-screen-on window; Usage Access enables optional foreground-app mode; notifications expose the persistent control; exact alarms enable precise schedules. No network permission, analytics, or ads.

## OEM guidance
Some manufacturers aggressively stop background services. Exempt NG_KeepAwake from battery optimization only if needed, and consult https://dontkillmyapp.com/. Screen-off from the physical power button and the lock screen are always respected.
