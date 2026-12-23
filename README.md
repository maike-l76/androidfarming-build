<p align="center">
  <img src="docs/logo.png" alt="Android Farming logo" width="160">
</p>

<h1 align="center">Android Farming</h1>

<p align="center">
  Manage Facebook accounts and pages on one Android device: sign in, follow and unfollow runs,
  account health checks, and encrypted backup to Google Drive.
</p>

<p align="center">
  <a href="https://github.com/maike-l76/androidfarming-build/tree/dist">
    <img src="https://img.shields.io/badge/Download-APK-1E3A8A?style=for-the-badge&logo=android&logoColor=white" alt="Download APK">
  </a>
</p>

## Features

- **Accounts and pages.** Accounts are grouped into Accounts, Safe area, Disabled and Servers. Each account shows its status, its pages and its last activity.
- **Open and Details.** Open enters an account directly. Details shows every detail of an account and its actions.
- **Saved login.** Numbers and passwords are stored encrypted on the device and backed up with the account data. The login form is filled in, and you press Log in yourself.
- **Runs.** Follow and unfollow runs across pages,, with live progress.
- **Two-factor codes.** Built-in authenticator, stored per account.
- **Backup.** Encrypted backup to Google Drive, with removals carried over to other devices.
- **In-app updates.** Settings → Check for updates downloads and installs the newest version.

## Sectors of the code

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for a map of the code by sector.

## Building

The APK is built by GitHub Actions:

1. Push to the `main` branch. The "Build APK" workflow starts.
2. When it finishes, the signed APK and a `version.txt` are published to the `dist` branch as `AndroidFarming-<version>.apk`.
3. Bump `versionName` and `versionCode` in `app/build.gradle` for every release.

To build locally, open the folder in Android Studio and choose **Build > Build APK(s)**.

More detail is in [docs/RELEASE.md](docs/RELEASE.md). Version history is in [docs/CHANGELOG.md](docs/CHANGELOG.md).

## Security

- The repository is private. It contains a debug signing key (`app/debug.keystore`) and build configuration.
- Account passwords are encrypted at rest. Backups are encrypted with your backup passphrase.
- Do not commit credentials, backups or keystores that hold real data.
