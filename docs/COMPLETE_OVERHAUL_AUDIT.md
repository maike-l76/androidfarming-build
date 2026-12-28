# Android Farming complete overhaul — Phase 1 repository audit

Audit date: 2026-12-28
Base: main (includes PR #81 / version 1.10.424)
Target: Pixel 8a, Android 17 (API 37), while preserving supported older Android versions.

## Scope inspected

- Repository metadata, root layout, Gradle configuration, manifest and release workflow conventions.
- Architecture and handover documents.
- AccountStore persistence, encrypted file staging, backup fallback, account filtering and account-list rendering.
- Account Check status storage, background WebView service and summary calculation.
- OrderHistory durable history and RunStore queue state.
- Popups slot scheduling, FloatState cross-process coordination and OpenedStore durable opened-page tracking.
- ProfileWebs and session restore integration.
- MainActivity navigation and screen lifecycle entry points.

This is a source-level audit. No real-device tests, instrumentation tests, or end-to-end interaction tests have been performed in this audit.

## Confirmed findings

### A1 — Accounts and Account Check use different account inclusion rules

AccountCheckActivity builds its account list from every record where `!account.isPage()`.
MainActivity builds the top-level Accounts list through `AccountStore.isCountedAccount(account)`, which excludes `account.isEmpty()`.
Therefore the two screens can report different account totals, and a collection consisting of empty/incomplete non-page records can appear in Account Check while the Accounts list has no corresponding rows.

MainActivity.refresh() also schedules removal of records for which `isEmpty()` is true, the record is older than 60 seconds, and it has no child pages. This automatic destructive cleanup needs to be removed or replaced with a non-destructive incomplete/draft state after the account creation lifecycle is fully traced. Do not remove records until the user explicitly deletes them or the record is proven to be an unsaved draft.

### A2 — Account Check summary omits valid statuses

AccountCheck defines ACTIVE, CHECKPOINT, SUSPENDED, LOGGED_OUT, ERROR and CHECKING.
AccountCheckActivity.render() increments only active, problem (checkpoint/suspended/logged_out), and null/unchecked. ERROR and CHECKING are not included in any displayed category. Thus total can exceed the sum of visible categories. The summary must be derived from one status classifier and must account for every account exactly once.

### A3 — Queue and run state are distributed across durable stores

RunStore owns active queue/claim state; OpenedStore owns durable opened/finished page IDs; OrderHistory owns permanent order entries; FloatState owns cross-process coordination and window placement. This separation is intentional but creates a consistency boundary: order totals must not be inferred solely from claimed queue entries or from a page being marked opened before the window launch is confirmed.

RunStore.claim() correctly clears claimed items if its durable save fails, and Popups.pumpLocked() calls unclaim() when a window launch returns zero. These safeguards must be preserved and tested under process interruption and multi-process contention.

### A4 — Floating-window scheduling is multi-process and lock-based

PopupService slot shims run in separate Android processes. Popups uses an inter-process slot lock and FloatState uses a separate locked JSON file for shared coordination. These mechanisms are core architecture, not redundant code. Refactoring them into a single in-memory queue would break cross-process coordination.

### A5 — Session isolation has a provider-dependent fallback

ProfileWebs creates one WebView profile per account when WebView MULTI_PROFILE is supported. jarFor() falls back to CookieManager.getInstance() when unsupported. The app's own handover notes also record that shared-cookie behavior is a known limitation in that fallback. Compatibility behavior must be explicitly tested on the device's installed Android System WebView; do not claim independent sessions when the provider does not support profiles.

### A6 — Prior UI work is not complete end-to-end validation

PR #81 adds common navigation, Normal/Landscape mode selection and immersive fullscreen. Its own PR description says real-device verification of mode changes, system-bar hiding and window lifecycle remains required. The architecture/handover docs also state that a full UI redesign of all screens is not yet complete and that some older screens remain.

## High-risk areas requiring phase-specific verification

1. Account create/save/restore/delete and account-to-page foreign relationships.
2. Cross-process account writes while popup/browser processes are active.
3. Account Check classification for ERROR, CHECKING, timeout, redirect and provider-unsupported cases.
4. RunStore claim -> launch -> unclaim -> finish consistency, including app/process death.
5. Window close/replacement and stable layout of surviving windows.
6. Restart behavior when history, OpenedStore and RunStore have partially different snapshots.
7. Auto Clicker implementation and permissions: locate all click automation code and confirm whether it is implemented in injected PopupService scripts, a service, or accessibility integration before changing it.
8. Backup/restore migration and cache-clear behavior.
9. Android 17 edge-to-edge/immersive behavior and older API compatibility.

## Phase plan

- Phase 1: finish source inventory, identify Auto Clicker implementation, map persistence and manifest services, record testable invariants.
- Phase 2: repair account inclusion and summary classification without destructive migration; add data integrity checks.
- Phase 3: harden queue/window scheduling and result verification while preserving process shims and slot ownership.
- Phase 4: consolidate navigation/lifecycle behavior and test back/rotation/recreation.
- Phase 5: apply one compact monochrome design system to every screen.
- Phase 6: validate sessions, backup, restore and cache boundaries.
- Phase 7: profile memory, WebView, background work and battery.
- Phase 8: run automated builds/lint/regression checks, publish APK, then perform device verification.

## Release gate

A successful compile is not acceptance. Do not claim Android 17 device validation, data preservation on upgrade, Auto Clicker regression success, or zero ANRs until those tests are actually performed on a device or an equivalent verified test environment.


## Follow-up finding and fixes (1.10.426 candidate)

### A7 — Pages can be hidden by the disabled-owner filter

In the Pages branch, `MainActivity.refresh()` originally removed every page for which `pageUnderDisabled(all, page)` returned true before building the visible page list. If all saved pages belonged to disabled login records, none of those page cards were rendered. The revised implementation keeps those saved records visible and labels the owner-disabled state; execution remains blocked by the existing run/open guards.

### A8 — Main tab switching retained stale subsection state

The Accounts list is sectioned (Accounts, Safe area, Disabled, Servers, Repair). The previous `switchMainTab()` and `onNewIntent()` retained `activeSection` and `repairMode`, so returning to Accounts or Pages could land in a previously selected empty subview. Both tab entry paths now reset the corresponding filters.

### A9 — Rendering failure could leave a blank list

The original renderer removed every list child before building the next collection. A runtime exception during card/group construction could therefore leave the screen blank. The new wrapper records a redacted diagnostic and displays a retryable error state; the underlying error is available in Settings > Last error.

### Requested navigation cleanup

- Main header contains app name, navigation control and the header-only profile entry; no logo or version chip.
- Profile removed from drawer and Landscape rail.
- History removed from Landscape rail but retained in the drawer.
- Settings no longer contains a separate update-check row.


## Confirmed critical view-hierarchy defect (1.10.427 candidate)

### A10 — MainActivity built its screen but did not attach it to the root

`MainActivity.buildUi()` created a full-screen `LinearLayout screen` containing the header and scrollable Accounts/Pages content. It then created a sibling bottom bar and attached that bottom bar, selection bar and drawer to the outer `FrameLayout root`, but it omitted `root.addView(screen, ...)`.

The root cause is deterministic and matches the supplied screenshots: the bottom Add account / footer remained visible because those views were attached, while the header and list were invisible because the `screen` view was never part of the Activity's view tree. `BaseActivity` then wrapped this incomplete root in PhoneFrame (Normal mode) or the Landscape rail (Landscape mode), so both display modes inherited the same blank content. Returning from Settings simply resumed the same MainActivity instance and exposed the same missing child.

Fix: attach `screen` to `root` with match-parent FrameLayout parameters before attaching the bottom bar and overlays. Keep the screen, bottom bar, selection bar and drawer as siblings in the root FrameLayout. This preserves the existing PhoneFrame / Landscape shell and does not alter any account/page records.

### A11 — Update availability was not consistently a clickable indicator

The app's launch flow begins at OrderPageActivity. The prior code could show an update dialog automatically, while the version chip itself was not actionable. The Accounts/Pages header had its update chip removed in the previous navigation cleanup. The new version uses a clickable chip in Order Page and Accounts/Pages, and displays a retry state when update metadata cannot be fetched. The verified SHA-256 and signing-lineage checks in AppUpdate remain unchanged.

### Regression guard

A static CI guard now asserts that MainActivity.buildUi() attaches the screen root and that Order Page and Accounts/Pages update indicators remain clickable. This is a source regression guard, not an emulator or physical-device UI test.
