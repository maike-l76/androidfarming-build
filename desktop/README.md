# Android Farming Desktop — Windows 10/11 x64

A separate Windows desktop client built with Electron and bundled Chromium.

## Included in this first desktop build

- Windows 10/11 64-bit NSIS installer.
- Dark desktop workspace with Order Page, Accounts, Saved Pages, Browser Windows and Backup.
- Separate persistent Chromium session partition for each account.
- Native resizable browser windows.
- User-selected concurrency (1–8), opening delay, queued links and Stop Queue.
- Account metadata encrypted with Windows secure storage (DPAPI through Electron safeStorage).
- Password-protected AES-256-GCM backup for account and saved-page metadata.
- HTTP/HTTPS URL validation and isolated renderer/preload IPC.

## Important differences from Android

- This is a new desktop data store. Android app data is not automatically imported. Android Keystore-protected records and WebView sessions are device-bound and cannot safely be copied into Windows.
- Facebook login is performed by the user in each account's own browser window. Passwords are not collected or stored. Chromium cookies persist in the Windows user profile.
- Backup covers desktop account metadata and saved-page records only. Browser cookies and active login sessions are not included.
- The first desktop release does not yet include Android's authenticator, Android-specific session repair/check workflows, or the Android Auto Clicker. Those need dedicated desktop implementation and testing.
- Use only accounts and pages you are authorized to access.

## Build locally

Requires Node.js 22 LTS and Windows 10/11 x64.

    cd desktop
    npm install
    npm test
    npm start
    npm run dist

The installer is written to desktop/release/Android-Farming-Setup-1.0.0-x64.exe.

## Data protection

Keep Windows user access protected. Persistent browser cookies are stored in the Electron profile under the current Windows user. Keep encrypted backup passwords private.


## Google Drive setup

Google sign-in opens in the system browser (normally Chrome). Android Farming never asks for or receives your Google password. It uses OAuth 2.0 authorization code + PKCE and requests the `drive.file` permission.

One-time setup is required: create/select a project in Google Cloud Console, enable Google Drive API, configure the OAuth consent screen (add your Google account as a test user if the app is in Testing), and create an OAuth Client ID with application type **Desktop app**. Paste the resulting Client ID ending in `.apps.googleusercontent.com` into Backup & Settings and save it. Select **Connect Google Drive**, choose your account, and sign in on Google's official page. Then use **Upload encrypted backup** or **Restore latest Drive backup**. The same Backup password is required to restore. The OAuth refresh token is encrypted using Windows secure storage; Drive stores only the password-encrypted backup file.
