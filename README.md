# DevicePulse 2.5.0

DevicePulse is an offline Android utility with two sections: Charging Monitor and Device Performance. It is built in native Java using Android system APIs, with no third-party libraries, account, ads, backend, or Internet permission.

## App behavior

- Charging Monitor shows battery level/state/source, charge type when exposed, current, voltage, battery-side power estimate, temperature, health, system-reported charger capability, estimated time to 100%, and estimated time to the next 1%.
- Device Performance shows SoC, CPU cores/frequency/load, GPU renderer, RAM, internal storage, display and Android thermal status.
- Dashboard polling runs only while the Activity is visible and refreshes every 2 seconds. The app does not declare a background service or AccessibilityService.
- Network monitoring and the old Home Screen lock shortcut have been removed.

## Charging estimate accuracy

- Android's `BatteryManager.computeChargeTimeRemaining()` is preferred for the estimated time to full.
- If Android cannot provide an ETA, the app estimates from `BATTERY_PROPERTY_CHARGE_COUNTER`, battery percentage and positive charging current when those readings are exposed.
- Time to the next 1% is estimated from the fuel-gauge capacity estimate and average charging current (or instantaneous current if average current is unavailable).
- The estimate is not a promise or a fixed countdown. Charge rate changes with temperature, battery percentage, screen activity, charger and firmware behavior. Unsupported or invalid sensor values are shown as unavailable, never invented.
- Battery-side watts are current × battery voltage. This is not the charger's rated input wattage.
- Quick Charge / USB-PD / proprietary fast-charge labels and charger maximum wattage are shown only when readable system values are exposed.

## Performance measurement limits

- Device name/model, SoC identity, CPU architecture, logical core count, CPU frequency and system-wide CPU load are detected from Android properties and readable kernel interfaces.
- GPU renderer/vendor is queried through a temporary EGL/OpenGL ES context, so it reports the graphics driver actually selected by Android rather than a model-specific guess.
- GPU frequency/load and CPU/GPU temperatures are collected only when the device exposes readable driver or thermal-zone data; otherwise the UI says Not exposed.
- RAM usage, total OS-visible RAM and available RAM come from `ActivityManager.MemoryInfo`; storage comes from `StatFs`.
- Thermal status is Android's overall device thermal status and is separate from any CPU/GPU temperature sensor.

## Permissions and privacy

The app requests no Android runtime or manifest permissions. It does not use Accessibility, overlays, Device Administrator, Internet, location, notification, storage, or usage-access permissions. There is no scheduled worker or foreground/background monitoring service. Refresh callbacks stop in `onPause()` and resume when the app returns to the foreground.

## Target and build

- Intended compatibility: Android 9 (API 28) and newer Android phones
- Initial physical test device: Xiaomi Mi 11X, Android 13; other manufacturers still require runtime validation
- Minimum SDK: Android 9 (API 28)
- Compile/target SDK: 36
- Java 17; Android Gradle Plugin 9.5.0; Gradle 9.6.0

## Build APK with GitHub Actions

1. Commit and push the changed files to `main`.
2. Open GitHub → `lockdot` → Actions → Build DevicePulse APK.
3. Download the `DevicePulse-debug-apk` artifact from the successful run.
4. Extract and install `app-debug.apk`.

Routine updates should use normal `git push`, not `git push --force`.
