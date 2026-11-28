# Build notes

DevicePulse is a Java-only Android app. GitHub Actions installs JDK 17, Gradle 9.6.0, Android SDK Platform 36 and Build Tools 36.0.0, then builds `:app:assembleDebug`.

The app keeps package ID `com.sojib.lockdot` so it can update a previously installed DevicePulse/LockDot build when signed with the same key. Display name: DevicePulse.

Version 2.5.0 retains the removal of the former Accessibility-based Lock shortcut and Network panel, and expands cross-device hardware detection. The app now contains only Charging Monitor and Device Performance, with foreground-only dashboard refresh and no declared permissions or background services.


Performance detection is device-independent: it uses Android properties, OpenGL ES and readable kernel driver data. CPU/GPU frequency, GPU load and chip temperatures remain hardware/firmware dependent and may show Not exposed. No device model fallback is used.
