Build the Android Farming APK with GitHub Actions

1. Merge or push a change to the main branch. The "Build APK" workflow runs.
2. On a successful push build, the signed APK and two-line version.txt manifest (version + SHA-256) are published to the dist branch.
3. Bump both versionCode and versionName in app/build.gradle for each release.
4. The release signing keystore and passwords must be configured as GitHub Actions secrets:
   - RELEASE_KEYSTORE_BASE64
   - RELEASE_STORE_PASSWORD
   - RELEASE_KEY_ALIAS (optional; defaults to androidfarming_release)
   - RELEASE_KEY_PASSWORD (optional; defaults to the store password)

Never commit local SDK paths, build output, APKs, keystores or signing passwords. If RELEASE_KEYSTORE_BASE64 is not set, the workflow temporarily restores the existing release key from Git history. A main-branch build still fails unless the certificate matches the expected release signer.

To build locally, open the repository in Android Studio and choose Build > Build APK(s). Local signing configuration is separate from the production signing secrets.
