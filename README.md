<p align="center">
  <img src="docs/logo.png" alt="Android Farming logo" width="140">
</p>

<h1 align="center">Android Farming</h1>

<p align="center">
  A tidy workspace for managing your own Facebook accounts and pages on one Android device,
  with encrypted backup to Google Drive.
</p>

<p align="center">
  <a href="https://github.com/maike-l76/androidfarming-build/tree/dist">Download the latest APK</a>
</p>

## Features

- **Organised accounts.** Accounts are grouped into Accounts, Safe area, Disabled and Servers. Each card shows its status, its page count and when a page was last added.
- **Open and Details.** Open enters an account. Details shows every detail of an account and its actions.
- **Saved sign-in.** Numbers and passwords are stored encrypted on the device and included in the encrypted backup. The sign-in form is filled in and you press Log in yourself.
- **Two-factor codes.** Built-in authenticator, stored per account.
- **Encrypted backup.** Backups go to your own Google Drive, protected by your passphrase.
- **Updates in the app.** Application Profile → Check for updates installs the newest version.
- **Summary export.** Settings → Export summary creates a plain file with counts and dates. It contains no passwords, numbers or cookies.

## Building

The APK is built by GitHub Actions. Each push to `main` produces `AndroidFarming-<version>.apk` and a `version.txt` on the `dist` branch.

To build locally, open the project in Android Studio and choose **Build > Build APK(s)**.

See [docs/RELEASE.md](docs/RELEASE.md) for the release steps and [docs/CHANGELOG.md](docs/CHANGELOG.md) for the version history.

## Security

- Keep your backup passphrase somewhere safe. Without it, an encrypted backup cannot be opened.
- Do not commit credentials, backups or keystores that contain real data.
