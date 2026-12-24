# Account and Session Protection

## Existing protections reviewed
- Account records use AES-GCM encryption with an Android Keystore key.
- Each account/page is stored as its own record, including its cookie snapshot and page selector (i_user).
- Browser activities use separate Android processes/data-directory suffixes by account slot; WebView profiles are keyed by account ID where supported.
- goodCookies retains the last known working session and recoverAll() can restore it when the live snapshot is lost.
- Browser lifecycle capture flushes the account cookie jar. HTTP cache clearing does not intentionally clear cookies or Web Storage.
- Account database writes use a temporary file and retain a previous readable backup.

## Phase 6 changes (1.10.363)
- BrowserActivity advances its in-memory session checkpoint only after AccountStore confirms the encrypted write succeeded. Failed writes can be retried on the next page load or pause.
- AccountStore rejects empty or logged-out cookie snapshots when a valid saved session already exists.
- The temporary encrypted account file is decrypted and parsed before the last-good backup is rotated or the live database replaced.
- If the main account database is missing, the store now attempts recovery from the encrypted backup instead of treating the account list as empty. If both copies are unreadable, writes remain blocked rather than replacing them with an empty list.

## Limits and manual checks
- Facebook can invalidate sessions server-side, require reauthentication, or expire security tokens. The app cannot guarantee permanent login.
- Clearing app data, uninstalling, Android Keystore reset/device restore, or device compromise can make device-bound encrypted data unavailable. Keep an encrypted backup safely; never share raw cookies or passwords.
- Test two or more accounts/pages independently: sign in, close/reopen, force-stop/restart, switch windows, update over the previous version, and verify no login/page selector leaks between accounts.
- Verify Android System WebView supports the required multi-profile feature on each target device. Do not claim isolation from untested devices.


## Release and in-app update integrity

The `dist/version.txt` manifest contains two lines: the release version name, then the SHA-256 digest of the matching APK. The in-app updater refuses to offer a release without a valid digest. Before opening Android's package installer, it verifies the downloaded file digest, package name, exact version name, strictly increasing version code, and signing-certificate lineage against the installed app. The download is restricted to `raw.githubusercontent.com` and capped at 100 MiB. Android still presents the system installer confirmation; the app does not silently install updates.
