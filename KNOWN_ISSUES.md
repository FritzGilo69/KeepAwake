# Known issues

- Instrumented/UI tests and physical device behavior have not been verified because no Android emulator/device is attached to this build workflow.
- OEM-specific background-killing and wake-lock behavior varies by manufacturer and must be validated on target devices.
- If Android denies exact-alarm access, schedule events use inexact alarms and may be delayed.
- Android 15+ can prohibit starting a special-use foreground service from boot; the app attempts to show a tap-to-resume notification, subject to notification permission and OEM policy.
- The previous Limited wake-lock fallback has been disabled. Overlay permission is required before a keep-awake session can start.

- The exact crash on the user's device cannot be conclusively attributed without its Logcat FATAL EXCEPTION stack trace. Static review found unsafe background stop-service launches from tile/widget/notification/schedule actions and uncontained service-start/overlay-window exceptions. Stop paths now use a receiver and service startup/overlay failures are contained.
- The new three-tab UI and cold-start Quick Settings behavior still need validation on a physical device/emulator.
