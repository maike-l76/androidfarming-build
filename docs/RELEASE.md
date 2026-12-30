# Release build runbook (Android Farming)

Read this before any APK build or release. It records what broke before and how to avoid it again.
No passwords are written here. They live only in GitHub Actions secrets and must never be pasted into chat or committed.

## 1. How a release APK is built

- Workflow: `.github/workflows/build-apk.yml`
- Run it from `main`: Actions → "Build APK" → Run workflow (branch `main`), or
  `gh workflow run build-apk.yml --ref main -R maike-l76/androidfarming-build`
- The job runs `gradle assembleRelease`, uploads the artifact `AndroidFarming-<version>-apk`,
  and force-pushes the APK to the `dist` branch as `AndroidFarming-<version>.apk`.
- Fetch the APK: `git clone --depth 1 --branch dist <repo>` (the file is at the top level).

## 2. Signing (must be the release key)

- `app/build.gradle` → `signingConfigs.release`:
  - external keystore path: `RELEASE_STORE_FILE`
  - alias and passwords come from `RELEASE_KEY_ALIAS`, `RELEASE_STORE_PASSWORD`, and `RELEASE_KEY_PASSWORD`
  - the workflow passes these from GitHub Actions secrets and decodes `RELEASE_KEYSTORE_BASE64`
- Release APK signer SHA-1 (must match): `1F:EC:2B:86:83:C4:E6:4F:E4:8C:5E:E4:BC:90:1B:1E:2C:0E:1D:3B`
- Debug-signed APKs (SHA-1 of the debug key) break Google sign-in with `DEVELOPER_ERROR (code 10)`.
  Never publish a debug-signed APK. Never merge a temporary debug-signing change into `main`.

### Secrets (GitHub → Settings → Secrets and variables → Actions)
- `RELEASE_STORE_PASSWORD`: the keystore password.
- `RELEASE_KEY_PASSWORD`: the key password. In this project it has been the same value as the store password.
- Failure signatures:
  - `keystore password was incorrect` → `RELEASE_STORE_PASSWORD` is wrong.
  - `Failed to read key ... Given final block not properly padded` → `RELEASE_KEY_PASSWORD` is wrong. Update only this secret.
- Secrets cannot be read back. To change one, click Update, clear the box, type the value again, and save.

## 3. Verifying the APK signature (do this every time)

The current in-app update feed compares against the version in `dist/version.txt`. Manual checks request a cache-busted manifest URL and explicitly disable HTTP caching. A release is offered only after the version manifest and APK digest are published together.


Read the v2 signing block and check the certificate SHA-1 (the script is in `docs/verify_apk_sig.py`).
Expected value: `1F:EC:2B:86:…:0E:1D:3B`. If it differs, do not send the APK.

## 4. Signing key security

- Do not commit `app/release.keystore` or signing passwords.
- Store the PKCS12 keystore as a base64 GitHub Actions secret named `RELEASE_KEYSTORE_BASE64`.
- Configure `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_PASSWORD`, and `RELEASE_KEY_ALIAS` as GitHub Actions secrets.
- The workflow decodes the keystore outside the repository and sets `RELEASE_STORE_FILE` only for that build.
- Before rotating the signing key, create a signed upgrade key lineage so existing installs can update.
- Main-branch distribution builds now stop unless the configured key contains the original release certificate SHA-1 above. Do not substitute the debug key.

## 5. Known pitfalls (avoid repeating these)

1. A temporary debug-signing commit was merged into `main` (PR #11). This made the release build debug-signed and broke Google sign-in. The fix is commit `4caf962`. Check the signing config on `main` before every release.
2. A diagnostic step ("Show release signing fingerprint") was added to the workflow. It is harmless but can be removed once no longer needed.
3. Keystore passwords: the key password and store password were mismatched at first. Check the failure message above to see which secret is wrong.
4. Google sign-in works only with the release SHA-1 registered in Google Cloud (Android OAuth client, package `app.androidfarming`). After any key change, register the new SHA-1 again.
5. The GitHub `AF` release holds only source archives. Attach the APK to it manually (from `dist`). API upload was blocked for the assistant.
6. Passwords were once committed in `build.gradle` (commit `b63e803`) and pasted into chat. Treat them as exposed. Rotating the keystore changes the SHA-1 and requires re-registering it in Google Cloud.

## 6. Release checklist

- [ ] `main` contains the intended feature commits and no debug-signing change
- [ ] `versionName` / `versionCode` in `app/build.gradle` is bumped
- [ ] Build from `main` succeeds
- [ ] Downloaded APK signer SHA-1 matches the expected value
- [ ] Install on a phone: the app opens, Drive backup/restore works, Google sign-in works
- [ ] Attach the APK to the GitHub release and tell the user the filename
