# Build notes

DevicePulse is a Java-only Android app. GitHub Actions installs JDK 17, Gradle 9.6.0, Android SDK Platform 36 and Build Tools 36.0.0, then builds `:app:assembleDebug`.

The app keeps package ID `com.sojib.lockdot` so it can update a previously installed DevicePulse/LockDot build when signed with the same key. Display name: DevicePulse.

Version 2.4.0 removes the former Accessibility-based Lock shortcut and Network panel. The app now contains only Charging Monitor and Device Performance, with foreground-only dashboard refresh and no declared permissions or background services.
