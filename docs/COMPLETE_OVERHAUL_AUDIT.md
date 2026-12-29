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

### A1 — Accounts and Account Check used different account inclusion rules — RESOLVED in 1.10.425

The original source excluded empty/incomplete non-page records from the Accounts list while Account Check included them, and it had a time-based cleanup path for empty records. PR #82 changed the shared inclusion rule to include all non-page saved account records and removed the unsafe automatic cleanup path. Explicit unsaved draft cleanup remains. No account database reset or migration was performed.

### A2 — Account Check summary omitted valid statuses — RESOLVED in 1.10.425

The original summary omitted ERROR and CHECKING. PR #82 added mutually exclusive Active, Need attention, Checking and Not checked categories. ERROR and unknown/non-active statuses now appear in Need attention; CHECKING and unchecked records each have their own category. The displayed categories therefore cover every non-page account record exactly once.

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


## Follow-up root cause (1.10.427)

### A10 — MainActivity created the Accounts/Pages screen but did not attach it to the root — RESOLVED in 1.10.427

The screenshots show the bottom Add account bar and copyright while the entire header and scrollable area are absent. In `MainActivity.buildUi()`, the header and ScrollView are children of a local `screen` LinearLayout. A prior refactor moved Landscape wrapping into `BaseActivity.setContentView()` and removed MainActivity's local Landscape shell, but left only a comment where `root.addView(screen, ...)` had been. As a result, the FrameLayout root contained the bottom bar, selection bar and drawer overlay, but not the `screen` view. This precisely accounts for the user's screenshot and the same blank screen returning after Settings finishes.

The fix adds the complete `screen` as a full-size child of the root FrameLayout before the bottom bar is layered over it. BaseActivity continues to wrap the whole root for Landscape mode. The Accounts and Pages data stores/renderers are not reset or replaced.


## Repair section separation (1.10.428 release candidate)

### A12 — The Accounts and Pages Repair views shared a mixed renderer — RESOLVED in 1.10.428

The old `buildRepair(all, brokenPages)` rendered locked parent Account cards and then rendered their child Page cards below them. It also rendered stand-alone flagged Page cards in the same method. The Accounts section count combined locked accounts with page count, so it could count a parent and its children as separate Repair items. The Pages section reused that same renderer, so it could also contain Account cards.

Fix:
- `accountsNeedingRepair(all)` returns only unique non-page account records. It adds the owner once if the account itself is locked/flagged/non-healthy, or any linked page is flagged/locked/non-healthy.
- `buildAccountRepair()` renders Account cards only and optionally reports how many linked pages need attention; it does not render any Page cards.
- `buildPageRepair()` renders Page cards only; it does not render parent Account cards.
- Repair counters are independent: Accounts Repair is the unique account count; Pages Repair is the affected page count.
- The owner and affected-page aggregation uses linear passes rather than scanning every page once per account.

### Static regression gate

`scripts/verify-repair-separation.py` verifies that the MainActivity root contains its screen and that the account/page Repair renderers stay type-separated. It is added to the signed release, Phase 1 and Phase 4 CI workflows. This is a source-level guard, not a UI instrumentation or physical-device test.

### Safe removal review

No BrowserActivity or PopupService shim was deleted. Their separate Android processes are required by the existing per-window architecture and manifest entries. R8 minification and resource shrinking remain enabled in Release. No other source file was deleted because this audit did not establish any additional class/file as definitely unreferenced without risking services, navigation entry points, data migration, or Auto Clicker integration.


## Orientation and screen-transition audit (1.10.430)

### A13 — Child screens re-requested the saved orientation even when declared "behind"

PR #87 introduced manifest orientation inheritance and orientation-qualified res/anim-land resources, but BaseActivity.followPhoneRotation() still overwrote the manifest's SCREEN_ORIENTATION_BEHIND value with sensor landscape or portrait from every Activity's onCreate()/onResume(). This repeated orientation request could still trigger a display re-evaluation during an otherwise same-mode screen navigation. It also meant the orientation inheritance declaration was not fully honoured by the lifecycle code.

Fix:
- Order Page and MainActivity are the app's two durable orientation owners. They use screenOrientation="unspecified" and apply the saved Normal/Landscape mode before their first content frame.
- Child screens (Settings, History, Account Check, Application Profile, Authenticator and Onboarding) use screenOrientation="behind".
- BaseActivity.followPhoneRotation() now returns without changing orientation for a SCREEN_ORIENTATION_BEHIND Activity. A child screen inherits the mode already established by the root host.
- The new shared changeDisplayMode() stores the preference, sets the explicit orientation only on a user-requested mode switch, and rebuilds only MainActivity/SettingsActivity because those Activities declare orientation in configChanges. Other screens are recreated by Android's normal configuration lifecycle once.
- Normal transitions use res/anim; Landscape transitions use Android's matching res/anim-land variants under the same resource IDs. This avoids duplicate animation code and prevents portrait-style X-axis motion from being used in landscape.
- DesktopActivity remains explicitly sensorLandscape for the running-window workspace. Its window scheduler and LocalActivityManager lifecycle are unchanged.

### Screen design consistency check

The screen tree, BaseActivity.setContentView() wrapper, Normal PhoneFrame, Landscape side rail, screen-specific card layouts, account/page data, WebView sessions and Auto Clicker are not changed by this orientation fix. Only the orientation lifecycle decision and transition resources are affected.

### Static regression gate

scripts/verify-orientation-navigation.py now checks that root hosts own the selected mode, child Activities inherit with behind, the shared mode-change coordinator is used, Desktop stays sensorLandscape, and all portrait/Landscape animation XML is present and valid. The script runs in the signed Release, Phase 1 and Phase 4 workflows. Static/CI validation is not a substitute for real Pixel 8a testing.


## Phase 0 / repository cleanup and duplicate-system audit (1.10.432 candidate)

Audit base: main after PR #89 / 1.10.431. This was a source/tree-level review; no real-device session or window testing was available.

### Confirmed repository hygiene defects — corrected in this branch

- The main branch tracked 2,591 files under app/build/ and 15 files under .gradle/ (2,606 generated/intermediate files total). These are machine-generated outputs, not source. All were removed from version control.
- The repository had no root .gitignore. Added ignores for Gradle caches, all module build directories, local.properties, IDE metadata, generated APK/AAB files, temporary files and signing keystores.
- The machine-specific local.properties (SDK path pointing to a build runner's temporary directory) was removed.
- An unused ModeSwitch adapter and its unused DesktopActivity.restartInMode() forwarding method duplicated the current BaseActivity mode-change coordinator. Both were removed; the active mode-setting path remains BaseActivity.changeDisplayMode().
- MainActivity contained the old drawer update-label/check implementation even after the drawer entry was removed. Its dead fields, callbacks and forced network check were removed. Order Page is the single throttled automatic update entry point; Application Profile retains the manual forced check.
- The release workflow previously attempted to retrieve a signing keystore from Git history when the Actions secret was missing. This fallback was removed. Release signing now fails closed unless the external keystore secret is supplied.

### Duplicate-looking components reviewed and intentionally retained

- BrowserActivity1..16 and PopupService1..20 are concrete manifest slots with independent Android process/task bindings. They are not duplicate implementations; collapsing them would change window/session isolation. CI now verifies every shim and manifest entry exists.
- BrowserActivity, PopupService and AccountWebActivity are distinct hosts: full-screen account navigation, WindowManager overlay windows, and embedded DesktopActivity cards respectively. AccountWebActivity reuses PopupService script builders, so the automation decision logic is not copied wholesale.
- FloatPanelService is the control panel, not another WebView host.
- RunStore, OpenedStore, OrderHistory, LinkHistory and LinkStore have separate state domains. Merging them without a migration/consistency design risks lost queue claims or falsely completed results.
- SessionManager, ProfileWebs, SecureStore and AccountStore also have distinct responsibilities: cookie lifecycle, WebView profile selection, encrypted secret storage and account/page records.

### Regression protection

Added scripts/verify-project-cleanup.py to the Build APK, Phase 1, Phase 3 and Phase 4 workflows. It checks updater ownership, removal of ModeSwitch, required process-slot components, generated-file tracking and the secret-only signing policy.

### Scope boundary

This cleanup does not claim full architectural consolidation of the distinct browser hosts or persistence stores. Those are separate execution/data domains and need dedicated migration plans and device regression coverage before refactoring. It also does not claim Pixel 8a / Android 17 runtime acceptance.
