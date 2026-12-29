# Android Farming — current engineering handover

## Current release baseline

- Main branch baseline before this cleanup: 1.10.431 (versionCode 469).
- Current work branch: chore/full-project-audit-cleanup.
- Planned candidate after cleanup: 1.10.432 (versionCode 470).
- Package ID remains app.androidfarming.
- Release signing is supplied through GitHub Actions secrets. The workflow must fail closed when signing secrets are absent.

## Main application flow

1. SplashActivity applies the saved Normal/Landscape mode through BaseActivity before the first app screen.
2. OrderPageActivity is the landing screen and the only automatic updater entry point (six-hour throttled check).
3. Application Profile owns the manual Check for updates action.
4. The navigation drawer routes to Accounts, Pages, Order History, Account Check and Settings. Profile is opened from the header.
5. Pressing Start hands the prepared run to DesktopActivity, which owns the fixed Landscape run workspace and window cards.

## Browser/window components

- BrowserActivity + BrowserActivity1..16: normal per-account browser activities and process slots.
- PopupService + PopupService1..20: WindowManager floating browser services and process slots.
- AccountWebActivity: embedded window Activity hosted inside DesktopActivity. It uses PopupService's shared action script builders but a different container/lifecycle.
- FloatPanelService: global floating window-control panel, not a WebView slot.
- Do not delete slot shims as cosmetic duplicates. Manifest process/slot bindings are intentional.

## Data ownership

- AccountStore: encrypted account/page records and account-page ownership.
- SecureStore / SessionManager / ProfileWebs: secrets, session capture/restore, per-account WebView profile selection.
- AccountCheck: health status and scheduled checks; AccountCheckService performs the check.
- RunStore: queue/claim and active run state.
- OpenedStore: durable set of pages already opened/completed per target link.
- OrderHistory: user-facing order records/progress summary.
- LinkHistory: opening event history.
- LinkStore / SavedLink: saved target URLs and work-place ownership.
- DriveSync / Backup / RestoreSnapshot: encrypted backup, merge/restore and rollback.

These stores intentionally have different lifetimes and meanings. Cross-store updates must be tested as one transaction boundary; do not infer a completed page from a queue claim alone.

## Repository hygiene and duplicate cleanup

- Root .gitignore excludes Gradle caches, all module build directories, machine-specific local.properties, IDE metadata, APK/AAB outputs and signing keys.
- Generated .gradle/ and app/build/ files are not tracked.
- MainActivity no longer has a second, unused drawer update-check implementation.
- Order Page's automatic check respects AppUpdate's six-hour cache; Profile forces a current check.
- Unused ModeSwitch adapter removed; display-mode changes remain centralized in BaseActivity.
- scripts/verify-project-cleanup.py guards these boundaries and the required browser/service slot shims.

## Validation and known limits

Static Python guards, Android debug build/Lint, signed release build, Phase 1, Phase 3 and Phase 4 CI are required before merge. CI does not prove Pixel 8a runtime correctness.

Physical-device acceptance still needs:
- Normal/Landscape navigation without intermediate portrait flash.
- Mode switching and Back/rotation handling.
- At least two accounts with independent sessions and saved page ownership.
- DesktopActivity multi-window launch/close/replace and Stop.
- Legacy PopupService floating windows and FloatPanelService controls.
- Auto Clicker permissions and actual click flow.
- Existing install upgrade, encrypted data/Drive backup restore and cache clearing.
- Android 17 immersive system bars and background/foreground recovery.

Facebook/server-side invalidation can expire sessions; the app cannot guarantee permanent login.
