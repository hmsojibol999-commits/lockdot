# HANDOFF — DevicePulse 2.0.0

## Product

DevicePulse is a small offline Android utility. The Home screen is intentionally compact and contains three information groups plus one floating-button control.

## Existing LockDot feature retained

- Application ID remains `com.sojib.lockdot`.
- AccessibilityService displays one movable 52dp floating lock icon only when the user enables it from the Home screen.
- One tap calls `performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)`.
- Drag saves the icon's position.
- The Home screen can hide/show the floating icon without asking the user to re-enable the service each time.
- The service never retrieves window content or performs gestures.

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
- Accessibility binding is needed for the floating lock feature. Service config sets `canRetrieveWindowContent=false` and `canPerformGestures=false`.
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
5. Enable the floating button from the Home screen. If restricted settings warning appears, use MIUI's Allow restricted settings path.
6. Confirm one 52dp floating icon appears above other apps.
7. Tap icon: verify screen locks; unlock using normal MIUI biometric/credential policy.
8. Drag icon and confirm its position persists after service reconnect.
9. Turn it off from DevicePulse and confirm the overlay disappears.
10. Compare live network speed and since-boot totals against Android system traffic readings. Short intervals can show 0.00 due to rounding or idle traffic.

## Known limitations

- Xiaomi/MIUI firmware may restrict sysfs reads or omit hidden battery broadcast extras. Turbo/Quick charger branding and adapter max wattage can therefore be unavailable.
- Battery-side watts are not the same as charger input watts.
- CPU frequency/load can be restricted on some kernels.
- GPU utilization and exact per-engine temperature are not generally available to ordinary third-party apps without vendor-specific privileges/root.
- Device-specific behavior and fingerprint behavior must be validated on the physical phone.
