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
- **New Order:** `OrderPanelView` (one link, quantity, page checklist/run sheet, run history and details). The fixed Bangladeshi Followers service is used automatically. Work Place and saved-link data (`WorkPlaceStore`/`LinkStore`) remain internal for order tracking; the Work Place links and Own services screens were removed.
- **Floating windows (runs):** `Popups` (slots, start/stop/restart, pump), `PopupService` plus `PopupService1..16` (one window per slot), `RunStore` (run queue and opened/waiting state), `OpenedStore` (opened pages kept per link), `StopConfirmActivity` (confirmation for Stop), `Prefs` (flags such as held links and float count).
- **API / SMM panels:** removed in 1.10.122. Do not add API order code back.
- **Main screen:** `MainActivity` (tabs, header icons). Strings in `res/values/strings.xml` and `res/values-bn/strings.xml`.
- **Design helpers:** `Ui`, `CardUi`, `BgWork` (background executor).

## How a run works (own service)
1. New Order: paste one page link, choose the quantity, open the page checklist and select the pages, then press Start run.
2. The link is saved to the first Work Place (`LinkStore`) for tracking.
3. The sheet shows the pages, how many to open at once and the opening speed. Pages come from signed-in Facebook accounts, minus pages this link already opened (`OpenedStore`).
4. `Popups.startRun` creates a run in `RunStore`; several links started with one Start share a `batch` id. `RunStore.claim` works page by page inside a batch: each link opens the same page in one window, and the next page starts only when every window of the current page has closed. One batch runs at a time, so one account's windows are open at once (shared cookie store). `Popups.pump` opens the claimed windows up to the float limit.
5. Floating Stop: confirmation, then `Popups.stopLink` closes every window of the link and drops waiting pages. Opened pages stay remembered.
6. History: run cards show opened/left counts. Tap for details; Restart opens only the pages left.

## Known limits and open items
- **Cookies are shared by all floating windows** (one cookie store). Opening a window for another account can log out an open one. A real fix needs a separate profile per window; not started.
- **Stop and close on the device:** the fixes in 1.10.89 to 1.10.91 are not verified on a phone. Check: X closes one window; Stop asks, then closes all; Restart opens only the left pages.
- **SMS auto-verification:** matching works on sample messages only. Real bKash/Nagad/Rocket SMS formats are not verified; Android 13+ may need "Allow restricted settings" for SMS access.
- **Full UI redesign** of all screens is not done. The admin panel, New Order and run dialogs were improved; other screens still use the older layout.
- **Work Place / saved links:** New Order no longer lets the user choose a Work Place or manage saved links; links go to the default Work Place and are stored internally for tracking. The default list holds 1000 links and evicts the oldest idle link when full. Losing a link entry also loses its opened-page tracking, so a restarted order could re-open pages that were already opened.
- **Own services:** there is no own-service screen. New Order always uses the fixed Bangladeshi Followers service.
