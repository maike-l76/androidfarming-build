# Release build runbook (Android Farming)

## Release status

The GitHub repository is public, and the release keystore exists in its Git history. Treat the historical signing key as compromised. Do not publish an APK signed with that key. Making the repository private does not erase copies of its history.

The release workflow now refuses to build unless the signing keystore and passwords are provided through GitHub Actions secrets, and the expected rotated certificate fingerprint is set as a repository variable. The workflow no longer retrieves a key from Git history. Keep releases blocked until the new key and Android upgrade lineage have been verified against an existing installation.

## 1. How a release APK is built

- Workflow: `.github/workflows/build-apk.yml`
- It runs on pushes to `main` or by manual dispatch. Pull-request and v2-branch validation uses `.github/workflows/android-validation.yml` and builds a debug APK without release credentials.
- The release job runs `gradle assembleRelease`, uploads `AndroidFarming-<version>-apk`, and publishes `AndroidFarming-<version>.apk` plus its SHA-256 manifest to the `dist` branch after a push to `main`.
- Fetch the APK with `git clone --depth 1 --branch dist <repo>`.

## 2. Signing requirements

The release workflow requires all of the following before it proceeds:

- `RELEASE_KEYSTORE_BASE64`: the rotated PKCS12 keystore, stored as an Actions secret.
- `RELEASE_STORE_PASSWORD`: keystore password, stored as an Actions secret.
- `RELEASE_KEY_PASSWORD`: signing-key password, stored as an Actions secret.
- `RELEASE_KEY_ALIAS`: signing-key alias, stored as an Actions secret.
- `RELEASE_CERT_SHA1`: expected SHA-1 of the rotated signing certificate, stored as a repository variable under Settings → Secrets and variables → Actions → Variables.

The workflow compares the keystore fingerprint with `RELEASE_CERT_SHA1` and rejects the exposed legacy fingerprint `1F:EC:2B:86:83:C4:E6:4F:E4:8C:5E:E4:BC:90:1B:1E:2C:0E:1D:3B`. It never restores signing material from Git history. The keystore file is written under the runner's temporary directory and is not added to the checkout.

Before rotation, establish and test an Android-compatible signing-key upgrade lineage for existing installs. Register the new certificate SHA-1 with the Google Android OAuth client for package `app.androidfarming`; Google sign-in can fail with `DEVELOPER_ERROR (code 10)` if the registered fingerprint is stale.

## 3. Verify every release

- Check the APK signer against the new expected certificate, not the legacy fingerprint. The verification helper is `docs/verify_apk_sig.py`.
- Confirm the APK package is `app.androidfarming`, the version code increases, and the update can install over a real previous release while preserving app data.
- Install and test account access, encrypted backup/restore, Drive sign-in, notifications and background work before distributing the APK.

## 4. Secret and repository handling

- Never commit keystores, passwords, raw account sessions, backup files or OAuth credentials.
- Do not restore or reuse the exposed release key, even if it remains available in old commits.
- Restrict repository and Actions access to the people who need it. Review repository variables and secrets after key rotation.
- If a signing secret is missing or the certificate fingerprint does not match, the workflow must fail. Do not bypass that check to force a release.

## 5. Release checklist

- [ ] The new signing key and upgrade lineage are prepared and tested on a copy of an existing installation.
- [ ] Required Actions secrets and the `RELEASE_CERT_SHA1` repository variable are configured.
- [ ] `versionName` and `versionCode` in `app/build.gradle` are bumped for a real release.
- [ ] CI build and lint checks pass.
- [ ] APK signer matches the rotated fingerprint; it is not signed by the exposed legacy key.
- [ ] Existing app data survives update and backup/restore works on a physical device.
- [ ] The APK is distributed only after those checks pass.
