# DevicePulse 2.2.0

A compact, offline Android device monitor with one optional pinned Home Screen Lock shortcut. The Lock icon stays on the Home Screen and does not float above other apps. It is built in native Java with Android system APIs and no third-party libraries.

## App behavior

- One simple Home screen with Network, Battery/Charging, and Hardware information.
- One optional pinned Home Screen Lock shortcut. Tap **Add Lock Icon to Home Screen** inside DevicePulse and accept the launcher confirmation.
- Drag the Lock shortcut beside Camera or any other Home Screen app icon. It appears only on the Home Screen; it does not float over other apps. Tap it once to lock the screen.
- Monitoring refreshes while the Home screen is open. It stops when the app is not visible to reduce battery use.
- The project keeps the existing application ID `com.sojib.lockdot`, so a later DevicePulse APK can update an earlier LockDot APK signed with the same key.

## Device measurements

### Network

- Live download/upload speed is calculated from `TrafficStats` counter differences.
- Downloaded/uploaded totals are Android's device-wide counters since the last device boot. They are not per-app totals and reset after a reboot.
- The app requests only `ACCESS_NETWORK_STATE` to identify Wi-Fi/mobile/other connection type. It does not request `INTERNET` permission.

### Battery and charging

- Battery percentage, state, plugged source, voltage, temperature, and health come from Android's battery status broadcast.
- Current comes from `BatteryManager.BATTERY_PROPERTY_CURRENT_NOW` when the phone's battery gauge exposes it.
- Battery-side power is estimated as `absolute current × battery voltage`. This is not the charger adapter's rated wattage and is not a direct USB power-meter reading.
- Android's estimated time-to-full is shown only when the system supplies an estimate.
- Quick Charge / USB-PD / Xiaomi Turbo labels are best-effort. The app checks readable power-supply type files when firmware exposes them. If no reliable label is exposed, it says so instead of guessing. Charger maximum wattage is displayed only if Android includes those values in the battery broadcast.

### CPU, GPU, RAM and storage

- SoC identity is read from Android build properties. A known Mi 11X model identifier maps to the official Snapdragon 870 hardware specification.
- CPU core count and CPU frequency are read from Android/system information where readable. CPU load is sampled from `/proc/stat` only where the firmware permits access.
- GPU name and OpenGL renderer/version are read through a temporary EGL/OpenGL ES context. GPU utilization is usually not available to ordinary third-party apps, so it is labelled unavailable rather than fabricated.
- RAM comes from `ActivityManager.MemoryInfo`; storage comes from `StatFs` for the data partition.
- The thermal line is Android's overall thermal status, not a claimed CPU/GPU temperature sensor reading.

Some values depend on the phone firmware and may display **Not exposed**. This is expected on Android devices that restrict those readings.

## Permissions and privacy

Manifest permission:

- `ACCESS_NETWORK_STATE` — identifies the current network transport.

Accessibility service:

- Required only so the Home Screen shortcut can request `GLOBAL_ACTION_LOCK_SCREEN`.
- The service creates no overlay or floating window. The pinned shortcut launches a transparent, no-UI activity that asks the enabled AccessibilityService to lock the screen.
- `canRetrieveWindowContent="false"` and `canPerformGestures="false"` are set. It does not read screen text, inspect app content, or automate taps.

Not requested: Internet, location, phone state, usage access, storage, Device Administrator, `SYSTEM_ALERT_WINDOW`, account, analytics, or notification permissions.

Accessibility access is sensitive. The service does not read screen content, app text, or app windows. Review the source before enabling it. On some Xiaomi/MIUI builds, Android may show **Allow restricted settings** before the service can be enabled for a sideloaded app.

## Target device and Android versions

- Main test target: Xiaomi Mi 11X, Android 13.
- Minimum SDK: Android 9 (API 28).
- Compile/target SDK: 36.
- Java 17.

The Mi 11X's official published specifications list Snapdragon 870, Adreno 650 and 33 W wired fast charging. The app does not assume that a connected charger is currently delivering 33 W; it displays readings exposed by the phone.

## Build APK with GitHub Actions (phone-only workflow)

1. Commit the changed project files and push them to the existing `main` branch.
2. Open GitHub → `lockdot` → **Actions** → **Build DevicePulse APK**.
3. Open the successful run and download the **DevicePulse-debug-apk** artifact.
4. Extract the artifact ZIP and install `app-debug.apk` on the phone.

### Termux update commands

```bash
cd ~/DevicePulse
git add app README.md HANDOFF.md
git commit -m "Add pinned Home Screen lock shortcut"
git push origin main
```

Do not use `git push --force` for routine updates. Keep the existing repository history. If Git reports that the remote has newer commits, inspect `git status` and pull/rebase before pushing.

## Build configuration

- Android Gradle Plugin: 9.5.0
- Gradle: 9.6.0
- JDK: 17
- Android SDK Platform: 36
- Android Build Tools: 36.0.0

Versions are pinned in the project and GitHub Actions workflow to avoid floating dependency versions.
