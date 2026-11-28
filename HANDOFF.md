# HANDOFF — DevicePulse 2.5.0

## Product scope

DevicePulse is an offline, native Java Android utility. The UI contains only Charging Monitor and Device Performance. The old Home Screen Lock shortcut and Network panel have been removed.

## Charging Monitor

- Battery level/status/source, voltage, temperature and health come from `ACTION_BATTERY_CHANGED`.
- Current is read from `BatteryManager.BATTERY_PROPERTY_CURRENT_NOW` when available.
- Battery-side watts are estimated as absolute current × battery voltage; this is not adapter input power.
- Time-to-full first uses `BatteryManager.computeChargeTimeRemaining()` (API 28+).
- If Android cannot provide an ETA, `ChargeEstimator` estimates from remaining charge counter, displayed battery percentage and positive charging current when available.
- Time to the next 1% uses an estimated full capacity (`charge counter / percentage`) and average current, falling back to instantaneous current only if needed.
- All estimates are explicitly approximate. The estimator returns Not available when readings are absent, invalid or implausible. It does not create synthetic sensor values.
- Proprietary fast charge type and charger maximum are best-effort only when firmware exposes readable values.

## Device Performance

- Device name/model, SoC identity, CPU architecture, online logical core count, CPU frequency/load, GPU renderer, OS-visible RAM, internal storage, display mode and overall Android thermal status.
- GPU frequency/load and CPU/GPU temperatures are best-effort readings from readable vendor driver or thermal-zone nodes. Android does not expose every one of these values to ordinary apps on every phone; unavailable values remain Not exposed.
- The old Mi 11X-specific Snapdragon/Adreno fallback has been removed. No CPU or GPU model is inferred from the phone model.

## Background behavior and permissions

- No AccessibilityService, lock shortcut activity, overlay, Device Administrator, receiver, WorkManager task, foreground service or background monitoring service is declared.
- No manifest or runtime permissions are requested.
- Dashboard refresh is scheduled every 2 seconds only while MainActivity is resumed. Its callback is removed in `onPause()`.
- The app has no Internet permission, account, ads, backend or analytics.

## Build

- AGP 9.5.0; Gradle 9.6.0; JDK 17
- compileSdk / targetSdk 36; minSdk 28
- GitHub Actions runs `gradle --no-daemon :app:assembleDebug` and uploads `DevicePulse-debug-apk`.

## Verification status

- Source-level patch checks are performed by the Termux patch script.
- Android compilation and physical runtime behavior must be checked on multiple manufacturers (Mi 11X is only the first test device) through GitHub Actions and device testing. Do not claim charge-time accuracy before comparing the displayed estimates with an actual charging session.

## Device test checklist

1. Confirm GitHub Actions build succeeds.
2. Install the 2.5.0 APK over the existing app.
3. Remove the old pinned Lock icon from the Home Screen; it belongs to the retired shortcut feature.
4. Open DevicePulse and confirm only Charging Monitor and Device Performance appear.
5. Connect a charger and compare estimated time-to-full and next-1% against actual elapsed time at several battery levels.
6. Check that estimates display Not available when the phone does not expose enough fuel-gauge data.
7. Leave DevicePulse or press Home; confirm dashboard polling stops. Return to the app and confirm readings refresh.

## Known limitations

- MIUI firmware may restrict charging current, charge-counter, power-supply type and hidden charger capability readings.
- Charge-counter-derived full capacity uses the rounded battery percentage, so the next-1% result is an estimate and may be noisy.
- Charging speed is nonlinear and may slow near high battery levels or when the phone heats up.
- GPU utilization, CPU/GPU sensor temperatures and adapter-side wattage are not guaranteed to be exposed without vendor privileges or external measurement hardware.
