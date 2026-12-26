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


## Phase 7 — session and account hardening (1.10.381)
- A saved account with a known platform user ID accepts a session capture only when the capture explicitly contains that same user ID. Missing identity cookies are treated as incomplete, not as a match.
- Cookie values are checked against a conservative ASCII allowlist both when captured and before restore. Values containing header separators, quotes, whitespace, control bytes, or non-ASCII bytes are rejected.
- The app keeps AES-GCM/Android Keystore storage, the last-good encrypted account backup, disabled Android application backup, HTTPS-only network policy, WebView Safe Browsing, mixed-content blocking, and disabled WebView debugging.
- The page-photo automation bridge and its JavaScript interface have been removed. The ordinary user-controlled WebView file picker remains available.
- The name helper's JavaScript bridge now requires a real HTTPS Facebook host rather than a substring match.

## Phase 8 — centralized Facebook session identity guard (1.10.393)
- AccountStore now verifies the incoming `c_user` against the account's stable user ID (or its previously saved cookie identity) before writing a live Facebook session.
- Session writes are rejected when the incoming capture would drop the `xs` token from either the current saved session or the last known-good session.
- This is a storage-boundary safeguard in addition to the existing checks in BrowserActivity, PopupService, and AccountWebActivity.

## Validation limits
- CI compilation and static checks do not prove multi-account isolation or session restoration on a physical device. Device checks must cover at least two accounts, page selectors, sign-out, relaunch, and update-over-install.
- Facebook may revoke or expire sessions independently of the app. Device compromise or app-data deletion can still make saved sessions unavailable.
