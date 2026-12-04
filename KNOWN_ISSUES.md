# Known issues

- Instrumented/UI tests and physical device behavior have not been verified because no Android emulator/device is attached to this build workflow.
- OEM-specific background-killing and overlay-window behavior varies by manufacturer and must be validated on target devices.
- If Android denies exact-alarm access, schedule events use inexact alarms and may be delayed.
- Android 15+ can prohibit starting a special-use foreground service from boot; the app attempts to show a tap-to-resume notification, subject to notification permission and OEM policy.
- Overlay permission is required before a keep-awake session can start; there is no wake-lock fallback.

- The exact crash on the user's device cannot be conclusively attributed without its Logcat FATAL EXCEPTION stack trace. Static review found unsafe background stop-service launches from tile/widget/notification/schedule actions and uncontained service-start/overlay-window exceptions. Stop paths now use a receiver and service startup/overlay failures are contained.
- The new three-tab UI, service-death recovery, per-app background transitions, schedule/manual-session ownership, and cold-start Quick Settings behavior still need validation on a physical device/emulator.
- Device-specific battery/charging transitions and exact/inexact alarm delivery have unit coverage for policy decisions but still require real-device validation across Android versions and OEMs.
- The CI workflow now runs an Android 15 emulator activity-launch smoke test in addition to compiling the instrumented APK; full overlay/tile/notification interaction still requires device automation with special permissions.
