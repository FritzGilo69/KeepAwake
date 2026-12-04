# NG_KeepAwake

NG_KeepAwake is a native Android screen-awake utility. Its primary control is available in the app and Quick Settings; it also provides an ongoing notification and a home-screen widget.

## Features
- Invisible 1×1 application overlay using `FLAG_KEEP_SCREEN_ON`; overlay access is required before a session can start.
- Quick Settings tile, persistent notification, and Glance home-screen widget.
- Auto-off timer presets and custom duration; charging-only mode and low-battery auto-off.
- Optional weekly schedule with exact-alarm or inexact fallback.
- Optional foreground-app mode (Usage Access required).
- Optional dim mode, theme selection and haptics.
- Reboot/time/time-zone schedule restoration; Android 15 boot restrictions are handled with a tap-to-resume notification where possible.
- No network permission, ads, or analytics.
- Live session, timer, and automation state are excluded from cloud backup and device-to-device restore so a migrated installation cannot unexpectedly reactivate the display.

## Build
Requirements: Android SDK Platform 35, Build Tools 36.0.0, JDK 17, Gradle wrapper (Gradle 9.6.0). App configuration is minSdk 26, compileSdk 35, targetSdk 35.

```bash
cp local.properties.example local.properties
# Set sdk.dir in local.properties if needed
./gradlew assembleDebug
./gradlew test
./gradlew lint
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`.

For a release build, copy `keystore.properties.example` to `keystore.properties`, fill in a locally managed keystore path and credentials, then run `./gradlew assembleRelease`. The real properties file and keystore formats are git-ignored; no signing secrets belong in source control.

## Install
Enable installing apps from the source used to open the APK, then install `app-debug.apk` and launch NG_KeepAwake. Alternatively run `adb install -r app/build/outputs/apk/debug/app-debug.apk`. Grant overlay access to start sessions, then only the optional permissions you want to use.

## Permissions and why
- **Display over other apps** (`SYSTEM_ALERT_WINDOW`): required for the invisible 1×1 non-touchable keep-screen-on overlay. The app does not silently switch to a less reliable wake-lock mode.
- **Foreground service / special use**: allows the persistent user-started session to continue while the app is not foregrounded.
- **Notifications** (`POST_NOTIFICATIONS`, Android 13+): ongoing status, turn-off action, timer status and boot-resume notice. Denial does not stop the service.
- **Usage Access**: only for optional per-app mode to determine which selected app is foreground.
- **Schedule exact alarms**: optional precise schedule transitions; when unavailable, Android inexact alarms are used and may be delayed.
- **Battery optimization exemption**: optional OEM reliability aid; it can increase background battery use.
- **Boot completed**: restores schedule and attempts session restoration after reboot.

All user-granted special/runtime permissions are optional except overlay access, which is required to start a session. Android automatically grants the normal manifest permissions needed for the foreground service and boot receiver. The app explains each user-granted special permission before opening its settings page. No internet permission is declared.

## Battery, screen-off and calls
Keeping the display awake increases battery consumption. Dim mode reduces brightness but cannot eliminate AMOLED burn-in. A one-time warning is shown on first launch. In system battery-saver mode and during phone-call audio modes, the overlay automatically dims; the app does not disable battery saver or request phone-state access. It does not use wake-up flags, fight the physical power button, or bypass keyguard; manual screen-off, lock screen, and the proximity sensor remain system-controlled. Doze is not disabled or bypassed: schedule alarms use `setAndAllowWhileIdle` when exact-alarm access is unavailable, and Android may delay inexact events. The foreground session continues under normal Android foreground-service rules. OEM thermal/background restrictions may still limit behavior.

## OEM tips
Some OEMs aggressively stop foreground services. If sessions stop unexpectedly, review the manufacturer's background/autostart controls and optionally exempt NG_KeepAwake from battery optimization. See [dontkillmyapp.com](https://dontkillmyapp.com/).

## Store artwork
Run `python -m pip install cairosvg && python scripts/generate_store_icon.py` to generate `artifacts/NG_KeepAwake-512.png` from the canonical vector source.


## Reliability and interface update (December 2026)

- Quick Settings checks both persisted intent and live service state, so a tile tap restarts a session if Android killed the service.
- Tile, notification, and widget stop actions use an explicit broadcast receiver. They no longer try to start a background service just to stop one.
- The tile opens the app only when overlay permission is missing; once permission is granted, it starts the service directly without requiring the app UI to be open.
- Overlay permission is now required to start a session. The app no longer silently enters Limited wake-lock mode.
- The interface is organized into Control, Automation, and Settings tabs.
- Scheduled sessions now track ownership separately: schedule boundaries and disabling automation stop only sessions started by the schedule, never a manually-started session or its timer.
- A service restart restores persisted Paused state instead of silently turning the display back on; charging-only policy is checked before creating the overlay.
- System broadcast receivers isolate optional tile/widget refresh failures and log failed schedule/boot processing rather than crashing on an uncaught coroutine exception.
