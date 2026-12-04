# Known issues

- Instrumented/UI tests and physical device behavior have not been verified because no Android emulator/device is attached to this build workflow.
- OEM-specific background-killing and wake-lock behavior varies by manufacturer and must be validated on target devices.
- If Android denies exact-alarm access, schedule events use inexact alarms and may be delayed.
- Android 15+ can prohibit starting a special-use foreground service from boot; the app attempts to show a tap-to-resume notification, subject to notification permission and OEM policy.
- Limited mode uses the timed wake-lock fallback and cannot apply the dim brightness override; brightness control intentionally avoids WRITE_SETTINGS and is available only with overlay access.
