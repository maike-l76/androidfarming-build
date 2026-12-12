Build the APK with GitHub Actions

1. Push to the main branch. The "Build APK" workflow starts.
2. When it finishes, the APK is published to the dist branch as AndroidFarming-<version>.apk.
3. Version: versionCode and versionName in app/build.gradle. Bump both for each release.

Android Studio: open this folder and choose Build > Build APK(s).

The repository contains a debug signing key (app/debug.keystore). Keep the repository private.
