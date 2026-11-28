# Build notes

The project is a Java-only Android app with no Maven dependencies beyond the Android Gradle Plugin.

GitHub Actions installs JDK 17, Gradle 9.6.0, Android SDK Platform 36 and Build Tools 36.0.0, then builds `:app:assembleDebug`.

The app keeps package ID `com.sojib.lockdot` from LockDot to preserve update compatibility when signatures match. App display name is DevicePulse.

The project is intended to be pushed to the existing `lockdot` repository. The provided Termux command deliberately uses `git push --force` because the user confirmed that the remote contains only a starter README and requested a replacement.
