# HANDOFF — DevicePulse 2.1.0

## Product

DevicePulse is a small offline Android utility. The Home screen is intentionally compact and contains three information groups plus one floating-button control.

## Home Screen lock widget

- AppWidgetProvider exposes one 1×1 Home Screen widget containing only a lock icon.
- The widget is added and positioned by the user from the launcher's Widgets picker; it is not an overlay and does not appear above other apps.
- Tapping the widget sends a package-private broadcast to the enabled AccessibilityService.
- AccessibilityService performs `GLOBAL_ACTION_LOCK_SCREEN`; it creates no window, overlay, floating control, or draggable view.
- Accessibility configuration keeps `canRetrieveWindowContent=false` and `canPerformGestures=false`; the service does not inspect screen text or app windows.
- No Device Administrator or `SYSTEM_ALERT_WINDOW` permission is required.

## New monitoring

- Network speed: sampled deltas of `TrafficStats.getTotalRxBytes()` and `getTotalTxBytes()` every second while MainActivity is visible.
- Network totals: system counters since boot, not per-app; reset when the phone reboots.
- Battery: status/level/source/voltage/temperature/health from `ACTION_BATTERY_CHANGED`.
- Current: `BatteryManager.BATTERY_PROPERTY_CURRENT_NOW`; unavailable when the device fuel gauge does not expose it.
- Power: estimated battery-side current × voltage.
- ETA: `BatteryManager.computeChargeTimeRemaining()` when available.
- Fast-charge label: best-effort from readable power-supply sysfs strings. Missing value is shown as not exposed. No inferred Turbo/Quick branding.
- Charger maximum: only shown when `max_charging_current` and `max_charging_voltage` extras are present in the sticky battery broadcast.
- SoC: Android Build.SOC_* or model fallback; known Mi 11X identifiers map to Snapdragon 870.
- CPU load: best-effort `/proc/stat` sample; frequency from readable cpufreq nodes.
- GPU: temporary EGL/OpenGL ES context queries renderer/vendor/version; GPU load is not exposed by standard Android APIs to ordinary apps.
- RAM: ActivityManager.MemoryInfo.
- Storage: StatFs for the data partition.
- Thermal: Android PowerManager thermal status, not sensor-level CPU/GPU temperature.

## Permissions

- `android.permission.ACCESS_NETWORK_STATE` only in the manifest.
- Accessibility binding is needed only to let the Home Screen widget request `GLOBAL_ACTION_LOCK_SCREEN`. Service config sets `canRetrieveWindowContent=false` and `canPerformGestures=false`.
- No Internet, overlay, Device Administrator, location, usage access, storage, phone-state, or notification permission.

## Build

- AGP 9.5.0
- Gradle 9.6.0
- JDK 17
- compileSdk / targetSdk 36
- minSdk 28
- GitHub Actions builds `:app:assembleDebug` and uploads `DevicePulse-debug-apk`.

## Verification status

- XML files parsed locally.
- Manifest/permission policy reviewed.
- Project paths and workflow configuration reviewed.
- Java source has been statically reviewed, but this environment does not have Android SDK Platform 36 or Gradle installed; an APK compile and runtime test on Mi 11X have not been performed here.
- The first authoritative compile check is the GitHub Actions run after force-push.

## Device test checklist

1. Confirm GitHub Actions build passes.
2. Install the APK on Mi 11X / Android 13.
3. Open DevicePulse and inspect Network, Battery and Hardware rows.
4. Connect the original Xiaomi charger; observe whether MIUI exposes any charge-type sysfs label or charger maximum. Compare readings at several battery percentages.
5. Enable DevicePulse Accessibility from the app. If MIUI shows a restricted-settings warning, use its Allow restricted settings path.
6. Long-press the Home Screen, open Widgets, select DevicePulse, and add the 1×1 Lock widget.
7. Drag the widget beside the Camera or another Home Screen icon; confirm it does not appear over other apps.
8. Tap the widget: verify the screen locks; unlock using normal MIUI biometric/credential policy.
9. Open another app and confirm the widget is not visible there; return Home to see it again.
10. Compare live network speed and since-boot totals against Android system traffic readings. Short intervals can show 0.00 due to rounding or idle traffic.

## Known limitations

- Xiaomi/MIUI firmware may restrict sysfs reads or omit hidden battery broadcast extras. Turbo/Quick charger branding and adapter max wattage can therefore be unavailable.
- Battery-side watts are not the same as charger input watts.
- CPU frequency/load can be restricted on some kernels.
- GPU utilization and exact per-engine temperature are not generally available to ordinary third-party apps without vendor-specific privileges/root.
- Device-specific behavior and fingerprint behavior must be validated on the physical phone.
