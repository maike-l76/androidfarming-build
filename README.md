# Android Farming

A lightweight Android tool for running and organising multiple Facebook accounts and pages, with
encrypted Google Drive backups.

## Features

- **Accounts and pages.** Each account keeps its own separate, persistent login session. Pages open in their own tabs.
- **Work Place.** Group target links into Work Places. Open a Work Place to add and run its links.
- **Progress per link.** Each target link shows how many pages it has opened and how many remain. Pause queued pages and resume them later.
- **Floating windows.** Pop-up windows show the start position and how many have closed. The count of open windows is shown in the header.
- **Authenticator.** Built-in login codes for accounts, with the setup key stored on the device.
- **Backups.** Encrypted backups to Google Drive or as a file, locked with the app PIN.
- **Security.** Optional app PIN, screen protection, and account details unlocked with the screen lock.

## Requirements

- Android 9 (API 28) or newer.

## Building

The APK is built by GitHub Actions (see `.github/workflows/build-apk.yml`):

1. Open the **Actions** tab, choose **Build APK**, then **Run workflow** and pick a branch.
2. When the run finishes, the signed release APK is published to the `dist` branch as `AndroidFarming-<version>.apk`.

To build locally with Android Studio, open this folder and run **Build > Build APK(s)**.

## Project layout

| Path | Purpose |
| --- | --- |
| `app/src/main/java/app/androidfarming/` | All app code: screens, services, stores |
| `app/src/main/res/` | Layouts are built in code; resources, icons and strings live here |
| `docs/RELEASE.md` | Release steps |
| `REQUIREMENTS.md` | Owner requirements and open decisions |
| `CHANGELOG.md` | Version history |

## Contributing

- Create a branch from `main` for each change, for example `feat/short-name` or `fix/short-name`.
- Keep each commit focused. Describe the change in the message body.
- Bump `versionCode` and `versionName` in `app/build.gradle` for each release.
- Add a line to `CHANGELOG.md` for every release.

## Security

- The repository contains the signing keystores (`app/debug.keystore`, `app/release.keystore`).
  Keep the repository **private**.
- Never commit account data, backups, or passwords.
