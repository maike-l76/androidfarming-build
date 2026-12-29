# Android Farming: architecture guide

This guide maps the app's code by sector so a new developer can find the right file quickly. It describes the current code, not a plan. Source lives in `app/src/main/java/app/androidfarming/` (package app.androidfarming, with supporting authenticator, backup, notifications and update packages). The package split has started: the updater is in `app.androidfarming.update`. Other sectors are still in the main package and will move one at a time.

## Ground rules

- **UI is built in code.** Screens are Java views, not XML layouts. Shared visual pieces live in `Ui`, `CardUi`, `GroupUi`, `Haptics`, `LoadingView`, `PhoneFrame` and `Navigation`.
- **Facebook/site interaction runs inside Android WebView.** The app does not call Facebook's API. Update metadata, Google Drive backup and other app infrastructure use separate native HTTPS clients.
- **Persistent data** uses encrypted account files, SharedPreferences metadata and dedicated stores. Passwords, TOTP seeds and session snapshots are protected by `SecureStore`/Android Keystore.
- **Slot shims are intentional.** `PopupService1..20` and `BrowserActivity1..16` plus their Manifest entries bind window slots to distinct Android components/processes. Keep these small adapters: collapsing them into one component would change process/task isolation. Generated `.gradle/` and `app/build/` outputs are not source and are excluded by `.gitignore`.
- **Build and release:** GitHub Actions builds a signed APK on each push to `main` and publishes `AndroidFarming-<version>.apk` to the `dist` branch. The in-app updater reads that branch (see *Updater*). Version numbers are in `app/build.gradle`.

## Sectors

### 1. Startup and navigation

| File | Role |
|---|---|
| `App.java` | Application class: process-wide setup. |
| `SplashActivity.java` | Single application-start orientation owner: applies the saved display mode before launching Order Page. |
| `OnboardingActivity.java` | First-run setup; returns to Order Page. |
| `OrderPageActivity.java` | Landing screen after Splash; inherits the established orientation and hosts the responsive order form. Start hands work to the dedicated Landscape run workspace. |
| `MainActivity.java` | Shared navigation host for Accounts and Pages; inherits the established orientation and owns the app drawer/mode picker. |
| `Navigation.java` | Shared drawer entry, orientation-inheriting destination routing, mode-specific transitions and Landscape side rail. |
| `AppProfileActivity.java` | Application version, package, install, device and Android details. |
| `DesktopActivity.java` | Internal Landscape run workspace: run dock and account/page floating windows. |
| `BaseActivity.java` | Parent of most activities: locale refresh, system bars, `NetGuard` attach. |
| `NetGuard.java` | Full-screen "No internet connection" overlay; blocks taps while offline. |
| `LocaleHelper.java` | Language switching. |

### 2. Accounts

| File | Role |
|---|---|
| `Account.java` | The account model (id, name, platform, flags such as `disabled`, `lastUsed`). |
| `AccountStore.java` | Load/save of accounts; `shareLogin`, `recoverAll`, `touch`, `updateSession`, `setDisabled`. |
| `AccountCheckActivity.java` | Account list details and manual actions. |
| `AccountCheck.java` | Schedules the automatic account check (every 6 hours). |
| `AccountCheckService.java` | Performs one account check in the background. |
| `AccountCheckReceiver.java` | Alarm receiver that starts the check. |
| `AccountTransfer.java` | Export and import of selected accounts. |
| `AccountWebActivity.java` | Embedded WebView Activity for one persistent DesktopActivity window slot. |
| `GroupUi.java` | Group headers and grouped rows in lists. |
| `Servers.java` | Server and safe-area rules: `isServer`, `isSafe`, `isDisabled`, filters, `PAGE_LIMIT` (15). |
| `WorkPlaceStore.java` | Work-place (group of accounts) storage. |

### 3. Pages

| File | Role |
|---|---|
| `OwnPages.java` | Lists the user's own pages, excluding flagged pages and pages under disabled accounts. |
| `OwnServices.java` | Service store used by backups/restores (the built-in Followers service). No own-service screen. |
| `Links.java`, `LinkStore.java`, `SavedLink.java` | Target links to follow, stored per order. Saved links are internal tracking data now; there is no link-list screen. |
| `LinkHistory.java`, `OpenedStore.java` | Which links were opened; `OpenedStore.remove` lets a link be given again after unfollow. |
| `Browsers.java` | Opens a page in a browser window. Refuses pages whose parent is disabled, or whose status is SUSPENDED or CHECKPOINT. |

### 4. Orders and follow runs

| File | Role |
|---|---|
| `OrderPanelView.java` | Shared Order Page form, source selection and run/history controls. |
| `HistoryActivity.java` | Order history screen, opened from the navigation drawer. |
| `RunStore.java` | Run state: start, finish, `forgetFollow`. |
| `BatchGate.java` | Limits how many windows run at once. |
| `FollowSpeed.java` | Timing of follow steps. |
| `OrderHistory.java`, `HistoryExport.java` | Order history and its PDF/Excel report. |
| `Popups.java` | Opens and closes floating follow windows; `floatingOwners`, `closeAll`. |
| `PopupService.java` | WindowManager overlay browser for the account-list floating workflow. It owns shared follow/unfollow script builders also used by embedded run windows. |
| `PopupService1..20.java` | Slot shims. Required; see *Ground rules*. |
| `FloatPanelService.java`, `FloatState.java`, `WindowToggle.java` | Floating control panel and window state. |
| `ProgressLine.java` | Run progress bar. |

### 5. Sessions and cookies

| File | Role |
|---|---|
| `SessionManager.java` | Captures and restores a login: `capture`, `captureFrom`, `restore`, `restoreTo`, `belongsTo`, `sameUser`, `wouldDowngrade`. |
| `ProfileWebs.java` | One cookie jar per account (`jarFor`, `attach`, `delete`). |
| `BrowserActivity.java` (+ `BrowserActivity1..16`) | Browser windows. Saves and heals sessions; refuses to save another user's login or a downgraded one. |
| `Platform.java` | Facebook login rules: `c_user` (user id), `xs` (token), HttpOnly cookie names. |
| `RestoreSnapshot.java` | Snapshot used to roll back a bad restore. |

Rule: a session is saved only if it belongs to the same user and is not weaker than the saved one. A logout or a failed heal must not overwrite a good saved login.

### 6. Authenticator (two-factor codes)

| File | Role |
|---|---|
| `AuthenticatorActivity.java` | Lists 6-digit codes (refresh every 30 s) and copies them. |
| `AuthStore.java` | Stores TOTP seeds in the encrypted store. |
| `Totp.java` | RFC 6238 code generation. |

### 7. Backup, restore and Drive

| File | Role |
|---|---|
| `Backup.java` | Local encrypted backup file. |
| `RestoreSnapshot.java` | Safe restore with rollback. |
| `DriveSync.java`, `DriveUploadWorker.java`, `DriveChangedReceiver.java` | Optional Google Drive copy of the backup. |
| `SecureStore.java` | Encryption helpers and the encrypted preferences store. |
| `FileLocks.java` | Prevents two writers from changing the same file at once. |

### 8. Notifications and background work

| File | Role |
|---|---|
| `Notifier.java` | Notification channels and messages. |
| `WhatsAppNotify.java` | Optional WhatsApp message on events. |
| `BgWork.java` | Shared background thread used by the app. |
| `CrashLog.java` | In-app log (trace lines such as "session: saved login ok"). |
| `Perms.java`, `Compat.java` | Runtime permissions and Android-version helpers. |

### 9. Updater (package `app.androidfarming.update`)

| File | Role |
|---|---|
| `update/AppUpdate.java` | Package `app.androidfarming.update`. Checks `dist` for a newer `AndroidFarming-x.y.z.apk` (GitHub contents API, `?ref=dist`). Checks on launch (forced) and then every 6 hours. Downloads to `cacheDir/updates/update.apk` and opens the installer through the FileProvider authority `${applicationId}.reports`. `lastError` records the last failure. |
| `res/xml/file_paths.xml` | FileProvider paths, including `updates/`. |

### 10. Settings and dialogs

| File | Role |
|---|---|
| `SettingsActivity.java` | Settings: Drive backup/restore, account check, display mode, cache and diagnostics. Update check is in Application Profile. |
| `Prefs.java` | Typed access to simple preferences. |
| `Dialogs.java`, `Prompt.java` | Shared dialogs and choice prompts. |
| `Haptics.java` | Vibration feedback. |

### 11. Shared UI helpers

| File | Role |
|---|---|
| `Ui.java` | Colors, shapes, `dp`, buttons (`primaryButton`, `textButton`), `modal`, text helpers. |
| `CardUi.java` | Account and page cards. |
| `AvatarView.java` | Round avatar with initial. |
| `LoadingView.java` | "Connecting to server" loader (text only). |
| `ReadableWidthFrame.java` | Keeps content at a readable width on tablets. |

## Where to start

- To change a screen, find its activity in the table above, then the helper it uses in *Shared UI helpers*.
- To change how a follow runs, read `PopupService.java` (the scripts), then `Popups.java`, then `OrderPanelView.java`.
- To change the login or cookie behaviour, read *Sessions and cookies* first. Be careful: a wrong change here can log users out or mix two accounts' cookies.
- To change release behaviour, read `AppUpdate.java`, `.github/workflows/build-apk.yml`, and `docs/RELEASE.md`.

## Known open items

- Per-screen UI redesign is not finished.
- Session watchdog (2.5 s) on the no-account restore path may race. Needs device logs.
- Android WebView may not return HttpOnly cookies such as `xs`. Unverified on device.

## Orientation and navigation ownership

- SplashActivity is the single application-start orientation owner. BaseActivity applies the persisted mode before Splash draws its content.
- OrderPage, MainActivity, Settings, History, Profile, Account Check and Authenticator inherit the established task orientation using screenOrientation=behind where applicable. They must not issue a fresh portrait/landscape request during ordinary navigation.
- Explicit user mode changes go through BaseActivity.changeDisplayMode(); DesktopActivity remains independently fixed to sensor Landscape while a run workspace is active.
- Normal and Landscape transitions share resource names; Android resolves res/anim or res/anim-land based on the active configuration.
- Automatic update discovery is owned by Order Page and throttled to six hours. A user can force a check only from Application Profile.

## Distinct browser hosts (not interchangeable duplicates)

- BrowserActivity is the full-screen per-account browser used for ordinary account/page navigation; BrowserActivity1..16 are process slots.
- PopupService is a WindowManager overlay browser used by the separate floating-window workflow; PopupService1..20 are service process slots.
- AccountWebActivity is hosted inside a persistent DesktopActivity window card. It reuses the script builders in PopupService but uses Activity/LocalActivityManager lifecycle rather than WindowManager overlays.
- FloatPanelService is a floating control panel, not another browser engine.
- OrderHistory, RunStore, OpenedStore, LinkHistory and LinkStore represent different durable facts (user-visible orders, live queue claims, completed page IDs, opening events and saved target URLs). They must not be collapsed without a data migration and consistency design.
