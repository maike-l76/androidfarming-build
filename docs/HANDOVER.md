# Android Farming: handover

Read this first when taking over the project. Recent changes are in `docs/CHANGELOG.md`.

## Repository and release
- Repo: `androidfarming-build` (private; contains a debug signing key, so keep it private).
- Branch `main` is the source. Pushing to `main` starts the "Build APK" workflow.
- The APK appears on the `dist` branch as `AndroidFarming-<version>.apk` (fetch with `git fetch origin dist:refs/remotes/origin/dist`, then `git show origin/dist:<file>`).
- Version: `app/build.gradle` `versionCode` and `versionName`. Bump both for every delivered APK.
- Commit trailers used: `Co-Authored-By` and `Claude-Session` lines (keep them when committing with the assistant).
- Build check before pushing: count `{` and `}` in each edited Java file (they must match). CI is the real compile check; read its log with `gh run view <id> --log-failed` if it fails.

## Main areas of code (package `app.androidfarming`)
- **Telegram bot:** `BotEngine` (conversation flows, admin commands `/help`, `/pending`, `/approve`, `/reject`, `/credit`, `/reply`), `BotStore` (settings, packages, ledger, backup), `BotSms` (reads bKash/Nagad/Rocket SMS to match deposits), `TelegramApi` (HTTP calls, HTML formatting), `BotService` (keeps the bot alive while the phone is on).
- **Admin panel:** `BotActivity` (status, overview, manage shortcuts, pending deposits, settings). Also `BotDashboardActivity` (Transactions), `BotPackagesActivity` and `BotPackageActivity` (packages), `BotBroadcastActivity` (messages).
- **New Order / own service:** `SmmPanelView` (New Order form, History, run dialogs, run details). Work Place data: `WorkPlaceStore`; saved links: `LinkStore`; the links screen: `LinksActivity`.
- **Floating windows (runs):** `Popups` (slots, start/stop/restart, pump), `PopupService` plus `PopupService1..16` (one window per slot), `RunStore` (run queue and opened/waiting state), `OpenedStore` (opened pages kept per link), `StopConfirmActivity` (confirmation for Stop), `Prefs` (flags such as held links and float count).
- **SMM panel (API orders):** `SmmStore`, `SmmApi`, `SmmWatch`.
- **Main screen:** `MainActivity` (tabs, header icons). Strings in `res/values/strings.xml` and `res/values-bn/strings.xml`.
- **Design helpers:** `Ui`, `CardUi`, `BotUi`, `BgWork` (background executor).

## How a run works (own service)
1. New Order: pick "Bangladeshi own service", paste a link, press Start.
2. The link is saved to the first Work Place (`LinkStore`).
3. The dialog asks how many pages to open and how many at once. Pages come from signed-in Facebook accounts, minus pages this link already opened (`OpenedStore`).
4. `Popups.startRun` creates a run in `RunStore`; `Popups.pump` opens windows up to the "open at once" limit. When a window closes, the next waiting page opens automatically.
5. Floating Stop: confirmation, then `Popups.stopLink` closes every window of the link and drops waiting pages. Opened pages stay remembered.
6. History: run cards show opened/left counts. Tap for details; Restart opens only the pages left.

## Known limits and open items
- **Cookies are shared by all floating windows** (one cookie store). Opening a window for another account can log out an open one. A real fix needs a separate profile per window; not started.
- **Stop and close on the device:** the fixes in 1.10.89 to 1.10.91 are not verified on a phone. Check: X closes one window; Stop asks, then closes all; Restart opens only the left pages.
- **SMS auto-verification:** matching works on sample messages only. Real bKash/Nagad/Rocket SMS formats are not verified; Android 13+ may need "Allow restricted settings" for SMS access.
- **Telegram copy buttons** need a recent Telegram client (Bot API 7.11+).
- **Full UI redesign** of all screens is not done. The admin panel, New Order and run dialogs were improved; other screens still use the older layout.
- **Telegram bot: Bangladeshi services from the Telegram board and orders landing in the admin panel** were requested as the next steps; not started.
- **Work Place:** New Order no longer lets the user choose a Work Place; links go to the first one. Multiple Work Places need a picker again if wanted.
