# 1.10.439 (versionCode 477)
- Security: the Run Window Follow bridge (AFField.tap) now sends a tap only while the window shows an https facebook.com page. Before, any page that window navigated to could send taps to it.

# 1.10.437 (versionCode 475)
- Load compact Run Window pages in Facebook's responsive mobile mode instead of forcing the heavier desktop website into tiny phone cards.
- Explicitly enable page, image and network loading; retain the account-specific cookie profile and use the normal WebView cache.
- Retry transient main-document network errors up to three times with a per-window stagger, while letting subresources load normally.
- Show each Agent's real WebView loading progress, Loaded state and retry/error state in the window header.
- Reduce repeated DOM readiness polling with an adaptive interval to lower CPU work when many windows are loading together.
- Honour the user-entered Windows at once count up to the app's 20-slot limit; device RAM capacity is an explicit warning, not a hidden 2/4/6-window blocker.
- Count only signed-in, non-Repair, enabled Facebook pages as available, so selected windows are not reserved for pages that cannot open.
- Keep the initial run windows loading concurrently without waiting for one page to finish; reduce the 1x/2x/3x startup stagger to 220/100/50 ms.
- Preserve per-account WebView profiles, account/page data, run queue, Auto Clicker and existing window lifecycle.

# 1.10.434 (versionCode 472)
- Advance beyond the installed 1.10.431 / versionCode 469 so the next published APK is offered as an update.
- Force the in-app update check to bypass cached GitHub raw-content manifest responses, so Application Profile reads the latest published version.txt.
- Require the original release signing certificate before any main-branch APK can be distributed; incompatible or missing signing material cannot update dist.

# 1.10.432 (versionCode 470)
- Remove 2,606 tracked Gradle/Android generated build files, delete machine-specific local.properties and add a root .gitignore.
- Remove dead duplicate updater code from MainActivity; keep one six-hour throttled automatic check on Order Page and manual checks in Application Profile.
- Remove the unused ModeSwitch adapter; BaseActivity remains the single explicit display-mode coordinator.
- Require production signing material from GitHub Actions secrets; never recover the release keystore from repository history.
- Add project-cleanup regression checks to Build APK and Phase 1/3/4 validation workflows.

# 1.10.431 (versionCode 469)
- Make SplashActivity the single orientation owner; Order Page and Accounts/Pages navigation inherit the established task orientation to prevent a portrait flash before Landscape content appears.
- Remove the Check for updates row from the navigation drawer; manual update checks remain in App Profile.
- Add regression checks for inherited orientation across root navigation screens.

# Android Farming: changelog

## 1.10.430

- Fix the remaining Landscape navigation rotation flash: BaseActivity no longer re-applies portrait/landscape orientation to child Activities declared with screenOrientation="behind".
- Keep Order Page and MainActivity as the two durable mode-orientation owners; all other normal top-level screens inherit the orientation already established below them.
- Centralize explicit Normal/Landscape changes in BaseActivity.changeDisplayMode(); Settings/Main mode pickers and the Landscape rail use the same path. Only hosts that consume orientation configuration changes are manually rebuilt, avoiding duplicate recreation.
- Use Android's res/anim-land qualifier with the shared navigation animation IDs; Landscape automatically gets its subtle, shorter transition, while Normal uses the existing portrait transition. No duplicate animation resources are kept.
- Strengthen the existing orientation regression script to cover root orientation ownership, child inheritance, explicit mode switching, and all Normal/Landscape animation XML.
- Preserve DesktopActivity's dedicated sensorLandscape workspace and all floating-window, Auto Clicker, account, page, session, backup and order logic.


## 1.10.429

- Fix portrait-to-landscape flash during navigation: top-level app screens inherit the current screen orientation using manifest `screenOrientation="behind"` before their first frame.
- Apply the saved Normal/Landscape mode in the existing early BaseActivity lifecycle path; keep DesktopActivity's dedicated `sensorLandscape` run workspace unchanged.
- Give Normal portrait and Landscape navigation separate, shorter fade/slide animation resources so switching between pages no longer looks like a full device-orientation change.
- Apply the shared activity transition only to explicit same-app Activity launches; Android installer, chooser and other system destinations retain their native transitions.
- Add CI checks for orientation inheritance, desktop orientation, navigation transition routing and all mode-specific animation XML.
- Preserve account/page database, authentication sessions, order history, Auto Clicker, floating-window services and run queue.


## 1.10.428

- Separate the Accounts and Pages Repair lists at both the data-selection and rendering layers.
- Accounts > Repair now lists each affected parent account only: accounts with a locked/suspended/checkpoint/logged-out/error health state, flagged account state, or at least one linked page requiring repair. One account is counted once regardless of how many child pages are affected.
- Accounts > Repair shows the account card and a count/reason for affected child pages; it never renders individual Page cards.
- Pages > Repair now lists saved Page cards only, including flagged pages, pages under a locked owner, and pages with a recorded non-healthy status. It never renders parent Account cards.
- Correct the Pages Repair counter so it counts only affected pages; the Accounts Repair counter counts only affected accounts.
- Avoid repeated account/page scans when calculating Repair owners and affected-page counts.
- Add CI regression checks for the previously fixed blank MainActivity root and for strict account-only/page-only Repair rendering.
- Preserve account records, account-page associations, encrypted database format, sessions/cookies, Order History, Auto Clicker, floating-window queue and existing window services.


## 1.10.427

- Critical fix: attach MainActivity's complete screen (header, Accounts/Pages scroll area and content) to the root FrameLayout. A previous Landscape shell refactor left this view unattached, so only the bottom Add account bar was visible and both Accounts/Pages appeared blank.
- The same missing root attachment caused the blank Accounts screen to reappear after leaving Settings or another child Activity; returning to MainActivity now restores the attached screen and onResume refreshes its content.
- Preserve existing account database, saved-page relationships, login cookies and session storage. No data reset or migration is performed.
- Keep the 1.10.426 fixes for account visibility, disabled-owner page visibility, stale section reset, drawer/profile/history placement and removal of the duplicate update row in Settings.


## 1.10.426

- Fix stale subsection state when switching between Accounts and Pages; Accounts always returns to its Accounts section and Pages to its normal Pages view.
- Keep saved pages visible even when their owning login is disabled, with a clear notice that those pages cannot be opened until the owner is enabled.
- When every regular page is under Repair, explain how to reach the Repair tab instead of leaving an apparently empty Pages section.
- Protect Accounts / Pages rendering with a diagnostic fallback: unexpected view-rendering errors are recorded in Settings > Last error and the screen offers a retry instead of remaining blank.
- Simplify the main header to the app name, navigation menu and header-only profile action; remove the brand mark and version chip from this header.
- Remove Application Profile from the drawer and Landscape side rail; keep it accessible from the header profile icon.
- Remove Order History from the Landscape side rail while retaining its entry in the navigation drawer.
- Remove the separate Check for updates row from Settings; version/update access remains outside Settings.
- Preserve account/session/database data, Auto Clicker, and the existing cross-process floating-window scheduler.


## 1.10.425

- Keep incomplete saved account records visible in Accounts instead of filtering them out of the account list.
- Remove the automatic deletion of non-draft empty account records from the Accounts screen refresh path; unsaved drafts continue to use the existing draft cleanup.
- Make Account Check totals mutually exclusive and complete: Active, Need attention (including ERROR and unknown statuses), Checking, and Not checked now account for every saved login exactly once.
- Begin the complete application audit in docs/COMPLETE_OVERHAUL_AUDIT.md. Queue, session, backup, Auto Clicker and device-level regression work remain in progress.


## 1.10.424

- Rebuild the navigation drawer with deliberate vertical separation, consistent row heights, balanced padding and clearer section spacing so menu cards no longer touch.
- Give the application one shared top-level activity stack and a common enter / exit transition for Order Page, Accounts, Pages, Order History, Account Check, Settings and Application Profile.
- Separate menu, profile, history and brand actions: hamburger opens navigation, the person icon opens the Application Profile, Order History uses its own clock icon, and the AF brand mark in the header is fixed / non-clickable.
- Add an Application Profile screen with app name, installed version and code, package identifier, install / update timestamps, device / Android details and update check.
- Add an application-wide Normal / Landscape mode selector in the navigation drawer and Settings. The choice persists across app launches and is applied to the main screens and account browser activities.
- Give Landscape mode a full-width canvas and a consistent fixed side navigation rail across all top-level screens; Normal mode keeps the compact phone layout.
- Hide the Android status and navigation bars while the app is active using immersive fullscreen behavior; a swipe reveals them temporarily.
- Preserve the existing account/session store, Auto Clicker, WebView profile separation, order queue / restart state, floating-window ownership and run-window engine.


## 1.10.423

- Replace the app's first screen with **Order Page** in normal portrait mode; the order link, source-page count, windows-at-once count and Start action are immediately available.
- Use the existing order validation and run launcher. Pressing Start opens the existing Landscape run workspace for floating windows; the rest of the app stays in portrait mode.
- Remove the separate Computer section from normal navigation and rename its visible destination to Order Page.
- Rebuild account cards to match the compact saved-page row: one aligned profile row with avatar, status, page count, last-added text and Open / Details actions; details stay collapsed until requested.
- Apply compact row dimensions to Safe Area, Servers and limited-account cards as well.
- Tint the AF logo mark black in Light Mode and white in Dark Mode, including splash, header, drawer, loading and floating logo surfaces.
- Preserve account/session data, Auto Clicker, order queue, retry/resume progress, floating-window lifecycle and WebView ownership.


## 1.10.422

- Apply a single white / gray / black design system across the app: home and navigation, account and page cards, grouped lists, Settings, Backup / Restore, Account Check, Authenticator, dialogs, onboarding, Computer New Order, Order History, floating controls and the landscape phone frame.
- Replace warm gold / coloured surfaces with monochrome theme tokens; keep readable contrast and explicit text labels for account, repair, warning, error and run states.
- Standardise headers, cards, borders, corner radii, buttons, chips, inputs and dialog spacing through shared UI helpers.
- Reduce unused padding and large vertical gaps while retaining accessible touch targets and responsive phone / landscape layouts.
- Restyle the splash background, floating workspace surfaces and exported order report in grayscale.
- Presentation only: do not modify account/session storage, Auto Clicker scripts, order queue, retry logic, WebView profiles or floating-window lifecycle.


## 1.10.421

- Apply a compact, consistent layout across the home dashboard, account and page cards, Safe Area / Servers / Disabled sections, Settings, Account Check, Computer New Order and Order History, and Authenticator.
- Reduce unnecessary card padding, list gaps, oversized headers, Computer run-report spacing and empty bottom spacing while keeping the existing actions, readable text and touch targets.
- Keep the change presentation-only: account data, saved sessions, Auto Clicker behavior, order processing and floating-window lifecycle are not modified.

## 1.10.420

- Replace the New Order plus/minus window stepper with direct numeric inputs for source-page count and simultaneous floating-window count; validate both ranges and never silently exceed the selected counts.
- Keep the requested simultaneous window count instead of silently reducing it to a device estimate; show a memory caution for unusually high counts.
- Make Order History Restart a one-tap resume into the Computer section, reuse the existing order id, retain its original total and cumulative completed-page progress, and reopen only pages not recorded as completed.
- Preserve the run's previous window concurrency on Restart and prevent Restart from being offered while that run is still active.
- Compact the Computer order form, history panel, main header, account cards and Settings rows while keeping existing account/session and Auto Clicker behavior unchanged.


## 1.10.413

- Simplify the app around the main job: removed the Work Place links and Own services screens and their menu entries.
- New Order is now one focused page: a single Facebook page link, a quantity, and a run sheet with a page checklist, "open at once" and opening speed. The fixed Bangladeshi Followers service is used automatically.
- Saved links and Work Places remain internal tracking data. The saved-link list limit was raised to 1000 so the default list does not fill quickly.

## 1.10.412

- Full-app professional UI redesign with a central design system, responsive account cards, a cleaner drawer and modern dialogs; dead/test code and legacy components removed.
- Desktop/Computer workspace cleaned up: removed the dead navigation rail, entry animation and Admin button, and replaced stock dialogs with the app's modal style.

## 1.10.411

- Create the selected number of fixed Agent frame slots before launching WebViews. A completed or failed page releases only its Activity; the next page mounts inside that same slot, so the remaining windows do not expand, shrink or reflow during every handoff.
- Keep the Agent number, position, card bounds and toolbar attached to the frame for the full run; destroy all reserved frames only when the run finishes or the report transition begins.
- Bind completion, failure and timeout callbacks to the account and generation currently assigned to a reused frame, preventing late events from a previous WebView from closing or marking its replacement.

## 1.10.410

- Make the Agent label and all four floating-window controls scale together from the card's width and height, so compact windows keep more visible page area and larger cards remain comfortable to use.
- Redesign the bottom Running / Queued / Done dock as a slimmer, sharper status strip with smaller controls, tighter spacing and screen-width-aware sizing.

## 1.10.409

- Route logged-out pages and their owning account's entire page family into Repair; prevent queued, delayed, active-sibling and floating run windows from opening those pages again until repaired.
- Add a Repair section to Accounts as well as Pages, with a shared family-level account lock and a Repaired action that re-enables the pages together.
- Removing an account now permanently removes all saved pages under it from this app and its backups; removing one page still removes only that page.
- Scale Agent labels and the floating window's flag, reload, minimise and close controls down with narrow window cards to preserve visible page area.

## 1.10.408

- Restore the original user-selected simultaneous window count: selecting 5, 10 or more opens that many live windows as requested, rather than silently capping concurrency to estimated device capacity.
- Restore the original opening-speed intervals while keeping a small stagger between WebView launches to reduce simultaneous renderer startup spikes.
- Keep the finished-window cleanup and short renderer-release pause before refilling a completed slot.

## 1.10.407

- Prevent queue stalls between completed account windows: destroy finished browser activities immediately, wait for WebView renderer release, then advance the queue.
- Keep requested 5/10+ page batches queued while limiting simultaneously live WebViews to the device's reported memory and display capacity.
- Pause queue advancement during low-memory conditions and retry automatically after memory recovers; stagger new WebView starts to reduce renderer-startup spikes.
- Refresh the Computer run dock with a clearer LIVE indicator, larger touch controls and Running / Queued / Done status.

## 1.10.405

- Highlight the unique target control in the isolated local scan fixture and place a mouse-pointer icon at its measured center.
- Animate the pointer to the highlighted local sample button only after an explicit Test click, then report the local test result.
- Mark duplicate matches as ambiguous and do not animate or click them; no production Facebook window or account automation is changed.


## 1.10.404

- Add an isolated Local Text Scan Lab with a bundled responsive sample page; no external website or network requests are used.
- Scan all visible English text and exact visible button labels using the current WebView viewport dimensions; report match count, status, bounds, center and relative position.
- Allow a manual test click only for one unique, enabled exact-match button on the local fixture; ambiguous, missing or disabled matches never click.
- Re-scan when the local test window changes size; keep production account windows, Facebook pages, Auto Clicker scripts, sessions and run queues unchanged.


## 1.10.403

- Center the Computer New Order workspace in a refined, narrower desktop column with generous side margins.
- Hide the Android Farming title/header and its divider only in Computer landscape mode, preserving the normal-mode header.


## 1.10.402

- Remove the Computer section's left navigation rail, brand header and watermark so the work area uses the full landscape screen.
- Reduce the Running / Queued / Following dock to a slim bottom strip and add an Admin Panel shortcut that returns to normal mode without destroying the Computer activity underneath.
- Give New Order more width than History on wide landscape displays and tune the form's spacing and typography for desktop use while preserving the normal phone layout.


## 1.10.401

- Restore separate Normal and Landscape modes: the app starts in the normal interface, and only the Computer section opens in landscape.
- Keep Accounts, Pages, Saved Links, Account Check, Own Services, Authenticator and Settings in the normal application flow.
- Make Computer a separate landscape workspace above the normal activity stack; Back returns to the same normal screen.
- Keep the Computer workspace focused on New Order and its account/page run windows, removing administration shortcuts from its desktop rail/dock.
- Preserve Auto Clicker scripts, account/session storage, WebView profiles, order queue/retries, floating-window ownership and window-count settings.

## 1.10.400

- Start a professional UI foundation with a calmer neutral workspace, stronger rail separation and larger navigation touch targets.
- Reflow New Order and Order History into balanced side-by-side work areas inside the wide landscape Computer workspace, retaining a stacked layout on narrower displays.
- Standardise secondary screen headers across Settings, Account Check, Saved Links, Own Services and Authenticator.
- Match run-dock status colours and floating account-window title surfaces to the semantic status palette and warm-gold theme.
- Refresh light and dark neutral surfaces while retaining the warm-gold brand accent.
- Keep account/session storage, Auto Clicker scripts, order execution, retries, WebView profiles and floating-window ownership unchanged.

## 1.10.399

- Remove the forced 20-25% text enlargement on desktop-mode screens.
- Make the account window status label much smaller and size it (11-14sp) to the window width.
- Limit very large system font settings to 1.1x so rows and window cards do not overflow.
- Smaller figures on the run report.

## 1.10.398

- Desktop workspace: honour the exact "Open at once" window count the owner chooses for a run (2, 4, 6, 8, 10, 16, or any typed number up to the number of pages) instead of silently capping it to the device's rough comfortable estimate; show a clear warning instead when the chosen count is above that estimate, so the owner decides.
- Add the 2 / 4 / 6 / 8 / 10 / 16 preset buttons to the run window-count picker, with the existing typed number field always visible beside them for any other count (12, 20, 30...), on phone and desktop alike.
- Make the desktop sidebar actually collapse to an icon-only rail while pages are running (maximising the workspace) and restore to full width with text labels once the run stops and its report is closed; this state was tracked before but never applied to the rail's width.
- Pause each account window's WebView (rendering and JS timers) when it is minimised, and resume it when it is brought back into view, to reduce CPU/battery use from background windows without losing their page or session state.
- Warn (at most once every 30 seconds) when the device is genuinely low on memory while pages are open, so the owner can lower "Open at once" instead of the phone slowing down or a window being killed without explanation.
- Keep account/page storage, saved sessions, settings and the Auto Clicker (Follow/Unfollow) scripts, speeds and safety limits unchanged.

## 1.10.397

- Fix desktop workspace sizing to use the actual available stage dimensions instead of uniformly shrinking the entire interface.
- Preserve normal dp-sized labels, buttons and touch targets across phone landscape and external displays.
- Keep automated action concurrency and scripts unchanged.


## 1.10.396

- Make the desktop workspace the default app-wide interface instead of a separate order-only mode.
- Add persistent desktop navigation for New Order, Accounts, Pages, Work Place links, Account Check, Settings and Own Services; each section opens inside the desktop window manager.
- Keep the desktop workspace in landscape orientation across launches and replace the old mode toggle with a clear desktop-mode indicator.
- Preserve the existing account/session storage, page data, order history and Auto Clicker implementation; no automation action scripts or action speeds are changed.


## 1.10.395

- Always load the desktop Facebook website with a desktop User-Agent in Computer-section browser windows, including on phone-sized displays; fit the desktop page to each responsive window instead of switching to the mobile site.
- Keep the normal mobile browsing behavior in non-Computer sections unchanged.

## 1.10.394

- Limit simultaneously visible floating windows by usable screen size and available memory: two on phones, up to four on larger displays; additional pages remain queued.
- Choose a responsive portrait/landscape window grid using the available display area and minimum cell sizes, and compact sparse live cells so closed-window gaps do not shrink the remaining windows.
- Show the active window limit and queued-page count in the floating control panel, and show Running / Queued counts in the desktop dock.
- Keep the desktop workspace at native screen dp on phones instead of scaling a fixed 720dp canvas down to a tiny landscape height.
- Use a mobile Facebook viewport inside phone-sized desktop windows; retain the desktop viewport on wide workspaces and monitors.
- Skip repeated batch-gate work during pure relayout, avoid animated resizing of live embedded browser windows, skip unchanged layout updates, and keep dragged/expanded windows inside the usable group area.


## 1.10.393

- Enforce Facebook account identity inside AccountStore before accepting a live session update; a cookie capture for another user can no longer replace the saved account.
- Reject incomplete Facebook session snapshots that would discard the saved `xs` session token, including the last known-good snapshot.
- Preserve independent account/page records, encrypted persistence, and existing window and Auto Clicker behavior.


## 1.10.385

- Fix New Order so the fixed Bangladesh Facebook Followers service, link field and quantity field always appear, including on older installs missing the saved default-service preference.
- Rework New Order and Order History into clear, responsive sections with consistent surfaces and labels.
- Improve contrast for primary controls and selected tabs in light mode while preserving the dark-mode palette.
- Make the logo's menu action easier to recognize and standardize the drawer's icon tiles.
- Refresh the adaptive launcher/splash background to match the warm-white and pale-yellow brand palette.


## 1.10.364

- Verify update APK SHA-256 before installation and reject incomplete or malformed release metadata.
- Verify the downloaded APK package name, exact version, increasing version code, and signing-certificate lineage against the installed app.
- Restrict update downloads to the official raw GitHub host and cap download size to prevent unbounded cache writes.
- Publish the APK SHA-256 alongside version.txt so the in-app updater can verify every release.
- Keep the in-app update offer on app launch and manual Settings check; no changes to Auto Clicker, order processing, account data, or floating-window behavior are intended.


## 1.10.363

- Keep the last in-memory known-good login until AccountStore confirms a successful encrypted save; failed saves remain eligible for retry.
- Reject empty/logged-out cookie captures at the storage boundary when a valid saved session exists.
- Verify encrypted account database staging data before rotating the last-good backup or replacing the live database.
- Recover from the encrypted backup if the main account database is missing; block writes if neither copy is readable.
- Retain independent account/page session records and the existing Android Keystore encryption model.


## 1.10.362

- Apply a shared UI foundation across the Accounts, New Order, Settings, and desktop surfaces: consistent content insets, clearer touch sizing, and more balanced primary actions.
- Increase search-field and main action touch areas, refine desktop navigation spacing, and standardise shared card/button helpers.
- Preserve account/session storage, Auto Clicker, order execution, retries, WebView profiles, and floating-window ownership and lifecycle.


## 1.10.361

- Give account, Safe area, and server cards a consistent outlined surface with a subtle lift, improving separation without changing their actions.
- Improve Settings row touch height, title hierarchy, and description readability in compact and landscape layouts.
- Keep account/session data, Auto Clicker, order execution, retry logic, and floating-window ownership unchanged.

## 1.10.360

- Polish the New Order form with clearer hierarchy, more breathing room, and a stronger primary Start action.
- Add a subtle app-name watermark behind desktop windows when the desktop workspace is empty.
- Preserve Auto Clicker, account/session handling, and floating-window run behavior.


## 1.10.359

- Block mixed HTTP content in account, floating-window, desktop-run, and hidden account-check WebViews while preserving HTTPS browsing.
- Disable local file/content URL access in the desktop run WebView and enable Safe Browsing in the additional WebView flows.
- Remove full page URLs, error descriptions, and account identifiers from floating-window diagnostics to reduce accidental exposure of session-related data.
- Keep the existing minimum SDK, target SDK, account/session behavior, Auto Clicker, and floating-window controls unchanged.

## 1.10.358

- Check that Android accepted each account/floating-window process WebView data-directory suffix before creating a WebView.
- If isolated WebView process setup fails, close that window cleanly and record a diagnostic instead of continuing into a likely WebView initialization crash.
- Keep the existing minimum SDK (28), target SDK (34), and app permissions unchanged in this compatibility patch; no behavior changes to Auto Clicker, account sessions, or floating-window controls are intended.

Each release is built by GitHub Actions ("Build APK") on push to `main`. The APK is published to the `dist` branch as `AndroidFarming-<version>.apk`.

## 1.10.357

- Cancel the floating window statistics callback and active resize/open animation when a popup service is destroyed, preventing a destroyed service from being retained by a repeating Handler callback.
- Require Android's validated internet capability before showing the offline blocker, so a network that has no working internet is not mistaken for a usable connection.
- Remove the offline overlay and its animation when the owning screen stops.
- Configure each WebView process data-directory suffix once, validate suffix values, and avoid spawning repeated DNS warm-up threads in the same process.
- Fall back to a conservative two-window limit if Android RAM information cannot be read, rather than attempting to launch all 20 WebView processes.
- Preserve existing Auto Clicker, account, and floating-window behavior; no automation workflow was intentionally changed.

## 1.10.350

- Update check reads `version.txt` from the `dist` branch first, which is not limited like the GitHub API. The error code is shown when a check fails.
- Accounts and Safe area use compact cards with Open and Details. Details shows every account detail. Long-press opens the full action menu.
- Account list is read once per refresh, which avoids main-thread stalls.
- All user-facing text is in English. README rewritten.

## 1.10.326 (final build of this round)

- Removed the app lock (PIN and fingerprint), the screen protection switch and the Automatic check interval picker. Account checks run automatically every 6 hours.
- Account updates (last used, login) are no longer dropped when the account file is busy: the write retries briefly.
- Code moved into sector packages: `update` (in-app updater), `authenticator` (two-factor codes), `backup` (encrypted backup) and `notifications`. The rest is still in the main package and will move later. See `docs/ARCHITECTURE.md`.
- Removed 34 unused string resources for the removed features.
- Added `docs/ARCHITECTURE.md`, a map of the code by sector for new developers.

## 1.10.300

- Fixed the screen turning sideways when opening Settings or switching to Computer. Each screen now takes the orientation of the chosen mode before its first frame, instead of the manifest lock being overridden after it opened.
- Rotating the phone no longer reloads the Accounts, Pages and Settings screens, so they do not break mid-turn.

## 1.10.299

- The order screen (New order and history) now opens at its full, centred width on the first draw, not only after a tap. The side padding is worked out from the real width during layout, so the card is no longer cut off on the right.

## 1.10.298

- Start run and Restart run open inside the order screen, as a card at the top, instead of a popup. Start or Cancel closes it.

## 1.10.297

- The top button that switches to the computer (landscape) layout now reads "Computer" instead of "Landscape".

## 1.10.296

- Cleanup: removed 18 unused fields and constants and 27 unused imports across 22 files. No screen or feature changes.

## 1.10.295

- Cleanup across the app: removed 22 methods that nothing calls (in DesktopActivity, MainActivity, Popups, PopupService, Prefs, SettingsActivity, Platform, AccountStore, AccountTransfer, OrderHistory, OwnServices). No screen or feature changes.

## 1.10.294

- Cleanup: removed unused code from the order screen (three helpers and three fields that nothing called). No change to what the screen shows or does.

## 1.10.293

- Desktop order screen: text added after the first draw (history cards after a search, link boxes after editing) is now enlarged like the rest. Before, some of these rows stayed small while others were enlarged, and the wider rows were cut off at the right edge.

## 1.10.292

- Closing one browser tab no longer logs out the other open tabs: the shared cookie store is cleared only when the last browser tab closes. Run windows follow the same rule.
- Authenticator refreshes its codes twice a second instead of four times, so it uses less battery.

## 1.10.291

- Fixes "Session ended. Please sign in again." on logged-in accounts. Run windows and the background account check used the phone's one shared cookie store and wiped it, which logged out the account open in the browser. Each account now has its own cookie store in run windows and in the account check, and the check no longer clears the shared store.
- The account check needs a phone whose WebView supports separate profiles. Other phones are reported as an error for each account instead of mixing accounts.

## 1.10.290

- The "connecting" cover of an account window now lifts only when a visible, enabled Follow button is on the page. Before, a hidden or disabled Follow button could lift it too early.

## 1.10.289

- Landscape (desktop) mode shows the Accounts, Pages and Settings tabs again, so all functions are available there.

## 1.10.288

- When a run finishes, the desktop shows only the run report. The Dashboard comes back after you close the report (X or Back to Dashboard).

## 1.10.287

- Cleanup: removed 28 unused icon files (platform logos and older icons) and 53 unused text entries from the resources. No screen changes.

## 1.10.286

- Flagged pages: each flagged page card shows the account it belongs to ("Under: <name> · ID <Facebook ID>"), so you can find the profile where the problem page sits.

## 1.10.285

- Remove followers: after choosing Unfollow, the window waits until the Update button is enabled before pressing it. If Update stays disabled (the Unfollow choice did not register), Unfollow is chosen again, up to 3 times, before the window reports "update-disabled".
- Unfollow failures show plain words instead of raw codes (for example "Update stayed disabled after choosing Unfollow").
- A window that was waiting for its stagger delay is no longer opened after Stop or Close all (it could open 1 to 3 seconds later and stay marked opened).

## 1.10.273

- The left-rail counts (running / done / failed) keep the run's final numbers after the windows close, and refresh when a run completes.

## 1.10.272

- Run report: new Export PDF button. It writes a PDF with the order link, totals, run time, and one row per window (account/page, status, detail, time), then opens the share sheet.
- The report card shows Export PDF and Done side by side.

## 1.10.271

- Runs are slot-based: each finished window closes at once and its slot takes the next account. No more waiting for a whole batch.
- A window that has not finished within 45 seconds is marked "the page took too long" and its slot moves on.
- Accounts that were not followed or were flagged are retried once in a final pass after all others. Flagged accounts are tried last.

## 1.10.270

- New order header: removed the backup and settings icons. Settings is still in the left rail, and backup still runs automatically.

## 1.10.269

- Main screens no longer have the reload button (account windows keep it).
- Window labels read "File 1", "File 2", ... instead of "Window 1", "Window 2".
- Vibration on every left-rail button and on the Stop all / Close all / Restore all buttons.

## 1.10.268

- Main screens (New order, Accounts, Pages, Settings, ...) have no minimise or close buttons. Account windows keep theirs.
- Opening a main screen from the left rail replaces the one that is open, which is removed automatically.

## 1.10.267

- Run dialog: removed the extra explanation lines and the "Will open ..." sentence, so the page count, "Open at once" choices and buttons all fit without being cut off.

## 1.10.266

- Design step 1 (New order screen): the numbered steps (Service, Link, WhatsApp number) show a coloured number badge instead of plain "1.", for a clearer, more mobile-like layout.

## 1.10.265

- Window strips: "Window N" in white, status in a bright colour (blue Running, green Done, red Failed, orange Stopping), at 16 sp on a darker pill.
- Run report: a phone-sized sheet with a header, four stat tiles (Followed, Flagged, Not followed, Time), and a per-window list with a coloured status badge.

## 1.10.264

- Removed the right-hand window panel (the window list with its own buttons). The floating windows already have their own controls.
- Stop all, Close all and a Restore all (only when a window is minimised) now sit at the bottom of the left rail, and show only while windows are open.
- The live counts (running / done / failed) moved into the left rail above those buttons.
- Window status strips are larger and easier to read.

## 1.10.263

- Each account window shows a status strip across its top: its number and Running / Done / Failed (with the reason when failed).
- The desktop's right panel shows a live summary: running, done and failed counts.

## 1.10.262

- Restored the desktop (landscape) window layout and its Landscape mode switch in Settings. 1.10.261 turned them off by mistake.
- Kept from 1.10.260: no empty-desktop watermark, no clock, no extra headings.

## 1.10.260

- Desktop is lighter and cleaner: removed the empty-desktop watermark, the "Android Farming" heading in the left rail, the "Windows" heading, and the clock with its 30-second refresh timer.
- The run report (1.10.259) still appears on the empty desktop after a run.

## 1.10.259

- Follow: the page's Follow button is now chosen from the main content area first, and navigation, sidebars, dialogs and footers are penalised. Fixes pages where Follow was sometimes clicked in the wrong place.
- Run report: when a run finishes, the empty desktop shows a report card in place of the watermark, with Followed / Flagged / Not followed counts, total time, and a per-account list with status, reason and time. Close report hides it.
- Start dialog and window sizing unchanged from 1.10.258.

## 1.10.258

- Start dialog: "Open at once" is chosen with buttons (2, 4, 6, 8, 10) instead of typing. Only the choices that fit
  the cap are shown.
- Account windows all have the same size. A short last row is centred, not stretched.
- Run windows open one after another (about 0.35 s apart) instead of all at once, so the phone does not freeze.
- The batch waits for the windows still opening before it counts as finished.

## 1.10.257

Crash fixes (run windows):
- When a window's page process is killed (low memory), only that window reports an error. Before, Android closed
  the whole app.
- A closed window ignores late results and late cookie loads.
- A window that cannot start no longer crashes the desktop; the batch moves on to the next account.
- Closing the desktop no longer tries to close windows it has already closed.

## 1.10.256

- Up to 12 run windows open at once (was 8). Account windows fill the display at any size.
- A notice shows when a higher "Open at once" is set than the limit.

## 1.10.255

Stability and heat (many run windows):
- A closed account window releases its page. Before, the page stayed in memory, so memory grew with every window
  opened and closed, which crashed the app with many windows.
- The Follow search reads buttons and links first, and text only at the ends of the page's element tree. Before, it
  read the text of thousands of elements several times a second in each window, which heated the phone.
- Window moves glide only when six windows or fewer are open; with more, the layout changes at once. A page is not
  laid out again when its size has not changed.
- At most 8 run windows open at once (the setting is capped and a notice is shown).

## 1.10.254

- Account windows cover the whole display: rows and columns share all the width and height, so no empty
  strip is left on either side, however many windows are open.

## 1.10.253

- A Facebook page in a run window is always exactly as wide as the window, so it sits centred and fills it.
  Narrow windows (account cards) no longer push the page off to one side and cut its right edge.

## 1.10.252

Design:
- Normal mode, sideways: the screen sits in a phone body (rounded frame with a thin edge) on a dark surround.
- Settings: hairline dividers between the rows of each group; slightly taller, evenly padded rows.
- Account and page rows: more room around the name and status, larger avatar.

Fixes found in the same pass:
- Upright, the screen corners are no longer cut off (they were clipped at the phone's full size).

## 1.10.251

Design and motion:
- New colour palette in both light and dark mode (indigo accent, slate text, softer outlines); rounder cards.
- A closing window fades and shrinks away; the remaining windows glide into their new places.
- Windows move smoothly when the layout changes (opening, closing, resizing).

Fixes found in the same pass:
- Closing the same window twice no longer destroys its page twice.

## 1.10.250

- A Facebook page opens centred in its window. In a wide window it is laid out at the window's full width
  (it no longer sits on one side); in a narrow window it is shrunk to fit exactly.
- New windows ease in (fade and grow) when they open.
- Window buttons give a small press response.

## 1.10.249

Fixes from the bug audit (low):

- A run whose desktop never opened is dropped; an old pending run is not started later.
- Browser downloads are decoded in the background, with a size limit; toasts run on the UI thread.
- Account-details screens that cannot read a login or page id write a trace line.
- Settings restore callbacks do nothing after the screen is closed.
- A window without a page address closes instead of crashing.
- Pending state files are replaced atomically; the trace is trimmed only by the main process.
- The PIN screen no longer hands the PIN back; a PIN request carries its account with it (no static field).
- Empty accounts are removed in the background, not on the UI thread.

## 1.10.248

Reliability fixes from the bug audit (high and medium):

- Opened pages are kept in one file that every process writes under a lock (they were kept in preferences,
  which other processes did not see, so a page could be opened again after a restart).
- A page is marked opened only if the mark is saved; a busy file is retried, and the page is put back in the
  queue if it cannot be opened.
- A damaged entry in the run list (or in the order history) is skipped and kept, instead of discarding every run.
- A Follow result is accepted only from the page's own script (a per-page token), not from embedded frames.
- A login refresh retries when the account file is busy and reports when it could not be saved.
- A delayed window start records its History and last-used time only once the window really opened.
- The window tap reads the page scale on the UI thread.

## 1.10.247

- The splash opens in the mode chosen in Settings from its first frame (no turn on opening).
- Normal mode on a sideways screen: a phone-like body with rounded screen corners.
- Follow: when a click is not confirmed, the page reloads once and the Follow is tried again. The Follow
  button is also found by its label, not only by its text.

## 1.10.246

- Fix: switching the Landscape mode setting off did not stick. The new value is now written to disk
  before the app restarts, so the app opens in normal mode. The diagnostic labels of 1.10.244 and 1.10.245
  are removed.

## 1.10.245

- Diagnostic: a small red label at the top-left of normal-mode screens shows which layout path is used and
  the display and window sizes. Temporary.

## 1.10.244

- Diagnostic: while the tall normal-mode screen is active, its background is light blue, so it can be
  confirmed on a phone. This is temporary.

## 1.10.243

- Normal mode now decides from the real window size (not the display metrics), so the tall phone-shaped
  screen applies when the phone is turned sideways. Upright phones keep the readable width as before.

## 1.10.242

- Normal mode shows a tall, phone-shaped screen even when the phone is turned sideways: the screen is laid
  out at phone size and scaled to fit, centred. On an upright phone nothing changes. The desktop is unchanged.

## 1.10.241

- Normal mode is always upright: the screens no longer turn when the phone is turned. Landscape mode is
  unchanged and still follows the phone.

## 1.10.240

- Follow works in the run windows: the desktop page is scaled as a whole view (no CSS zoom), and the
  Follow and Unfollow presses are sent to the page itself, so they land on the button whatever the
  window size. A press that does not register is retried before the window reports it.
- Starting a run closes the other desktop screens (Settings, Accounts, Pages, New order, Account check);
  only the run windows remain.
- Display: the side panels are more compact, so the window area is larger. "Arrange" is removed.
- Design: panels with rounded corners; window state chips in the list.

## 1.10.239

- Follow now reports why a page could not be followed, instead of sitting open or silently giving up:
  a page without a Follow button (wrong page), a sign-in page, a security checkpoint, an error shown by
  Facebook (before or after the click), a button that is covered, a Follow that never shows as Following,
  or a page that takes longer than 3 minutes. Account problems (wrong page, sign-in, checkpoint) flag the
  page as before; other failures close the window without counting the page, so it is tried again later.
- A page that opens without a Follow button at all is now detected after a short wait (it used to be
  missed when the page never showed the button). The Follow click tries a second, event-based press when
  the first two touch presses do not register, which helps in small windows.
- Desktop: "Stop all" in the side panel. Windows that are running finish their page, then close, and
  nothing new opens; runs waiting their turn are dropped. "Close all" still closes everything at once.
- Window list: each page window shows its state as a chip (Running, Stopping, Done, or Failed with a
  notice) and updates as the state changes.
- Window buttons (reload, flag, minimise, close) on the desktop windows and the floating windows are
  smaller and evenly spaced, so they fit small windows.

## 1.10.219

- Order history: the Export button now asks for PDF or Excel (.xlsx), builds the file, saves it in the
  phone's Downloads folder and offers Open or Share. The PDF is a landscape table (order id, title, link,
  status, requested, opened, skipped, started, finished) with a header on every page and page numbers.
  The Excel file has a styled header row, frozen header and sized columns. No new library is used.
- Account groups: any account can be put in a group from its menu (Group), or many at once from the
  selection bar. The Accounts list shows a chip for each group with its count (and "No group"); tapping a
  chip filters the list. Each account card shows its group. Groups are saved with the account, so they
  travel in backups and Drive sync.
- Export and import of chosen accounts: choose accounts (Export accounts, or Select in an account's
  menu), then Export. The accounts and their pages go into an encrypted .swbk file locked with a
  password you type, saved in Downloads and ready to share. Import accounts reads such a file and adds
  what this phone does not have; nothing on the phone is removed, and a working login is never replaced
  by a logged-out copy.

## 1.10.218

- Bug fix (urgent): after 1.10.217 an account or page window would not open, and adding an account or
  a page failed with "WebView is not available on this device". Cause: 1.10.217 moved the Drive backup to
  WorkManager, which is set up only in the main process, but every account and page window runs in its own
  process (:acc1, :pop1, ...). The first time a window saved anything it called WorkManager, which threw,
  and the window closed itself with the wrong message. Now only the main process schedules the backup;
  a window that changed data sends a short broadcast and the main process schedules it. A backup that
  cannot be scheduled can no longer stop an account from being saved or opened.
- Honest errors: a window that cannot open now records the real reason (Settings, About, Last error)
  and says "Could not open this window". "WebView is not available" is shown only when WebView itself fails.

## 1.10.217

- Backup durability: the Drive backup is now scheduled through WorkManager instead of an in-memory
  timer. Before this, a backup queued after signing in to an account could be lost if the app was
  closed or the system killed it within about 20 seconds; now the backup still runs after the app
  is closed, the process is killed, or the phone restarts, and a failed attempt is retried with
  backoff instead of being silently skipped. The safety-net check now runs every 15 minutes through
  the system (previously once a minute, but only while the app was open and in memory).
- No change to what is already in place and already working well: every account, page, link, Work
  Place, order, authenticator entry and setting change already triggers a backup on its own; Drive
  already keeps the last 5 versions of the backup so one bad upload can be rolled back; and signing
  in on a second phone already merges in whatever the first phone has, instead of overwriting it.
- Still to come, from the account-management features asked for: account groups/tags, and
  exporting or importing a chosen set of accounts rather than the whole list.

## 1.10.216

- Bug fix: starting a new run (New order, Restart, or Remove followers) while another run's windows were still open used to cut the first run off — its remaining pages were dropped, and its Follows could be recorded against the wrong order once it closed. A new run started this way now waits and starts automatically once the one in progress is done, instead of overwriting it. A short message says when a run is waiting its turn.
- Close all now also stops any such waiting run (with its final count), instead of leaving it stuck as "Running" with nothing happening.
- Visibility: the minimise, close and flag buttons on every window are bigger and clearer — icons on a visible chip (close in red) instead of a faint "–" / "×" / grey icon that was easy to miss.
- Code cleanliness: a duplicate import removed.
- Known gap, not yet moved into the desktop: the Links screen's Stop/Hold/Restart buttons, and the "Account check" / "Page control" browse screens, still open their own separate-process windows outside the desktop grid. Follow, Remove followers and New order are fully inside the desktop.

## 1.10.215

- Desktop: the window area takes the width its windows need. The empty space at the sides is given to the side panels: the menu on the left and the window list on the right grow, and their items grow with them.
- With more windows the window area takes more width, and the side panels shrink back to their normal size. Screens that fill the desktop (New order, Accounts, etc.) keep the normal side panels.

## 1.10.214

- Remove followers: back in the app. Each signed-in page opened for the link runs in the app's own windows, presses Unfollow, and its window closes. It uses the same queue, "Open at once" and history as Follow runs.
- The earlier Remove followers run of the same link keeps the pages it already opened.

## 1.10.213

- Normal mode: Start now opens the pages in the app's own windows, stacked upright on the screen. The desktop opens by itself when it is not open yet. The floating (overlay) windows are no longer used for New order runs, so the screen no longer turns sideways on Start.
- New order no longer asks for the "display over other apps" permission before a run.
- Names: on the Pages list a Facebook page is shown as "Page 1, Page 2, Page 3"; on the Accounts list a profile is shown as "Facebook 1, Facebook 2, Facebook 3". Numbers follow the list order.
- Still on the floating windows (to be removed next): the Stop button of a link in the Links screen, and "Open selected accounts" from the Accounts list.

## 1.10.212

- Pages: all flagged pages (a problem was found) are kept together in one "Flagged pages" group at the top of the Pages list, not spread under their profiles.
- Flagged pages are not opened by runs and are left out of New order's page count, until the flag is removed from the page's menu.

## 1.10.211

- Desktop runs are recorded like the old floating runs: every Follow counts toward its link and its order. Before this, desktop Follows were not counted, so orders showed 0 pages and stayed "Stopped".
- When the run has no window left and nothing queued, the order is finished with its final count, the run is no longer "Running", and the run notice is sent. A run finished with pages left shows "Stopped".
- Close all also finishes the run with its final count.
- Permissions: the overlay ("display over other apps") permission is no longer asked for in the setup check or in Settings. Notification permission is asked for automatically the first time the app starts. Battery is still offered once in the check.
- Normal mode still uses the floating windows, so the overlay permission is still asked for there when a page is started from normal mode.
- Orders created before this version that were run on the desktop keep their old counts (they were never recorded).

## 1.10.210

- Order history: each live order card shows its progress as a percentage of the pages it asks for. The bar fills as pages open, and is full when all are opened.
- Counts include earlier runs of the same link. Example: 20 opened earlier, a new run of 30 left shows "20 of 50 pages opened · 40%", "30 left".
- A small order that is done shows "20 of 20 pages opened · 100%" and Completed, with the number of pages still available to open.
- "Open more" on a card opens the restart dialog, so you can choose how many more pages to open. New pages added to the list are counted as available.

## 1.10.209

- Theme: the app now follows the phone. Light mode gives the light palette; dark mode gives the dark palette. Colours live in `res/values` (light) and `res/values-night` (dark).
- Desktop: the Links screen is removed from the desktop's left panel.

## 1.10.208

- Desktop: the screen is used edge to edge. The left panel lists the screens with icons. The right panel lists the open windows, each with its own minimise and close buttons, plus Arrange, Close all and the clock.
- Desktop: the test buttons and the page-ID list are removed. Page windows are named "Window 1 · running" or "Window 1 · done", never by page ID.
- Close all stops any run still waiting to open its pages.

## 1.10.207

- Build fix: a second `onCreate` in `BaseActivity` broke the build. The phone-rotation check now runs inside the existing `onCreate`.

## 1.10.206

- Normal mode: every screen opened on its own (and the Facebook account windows and the lock screen) follows the phone's rotation, so it opens upright instead of sideways.

## 1.10.205

- Settings: the "Landscape mode" switch. On: the desktop, sideways like a game. Off: the phone screens, upright. Switching restarts the app in the chosen mode.
- The switch is refused while pages are running, with a message to stop them first.
- Normal mode opens the phone screens (MainActivity) instead of the desktop.

## 1.10.204

- A page with no Follow button is flagged by the app itself and its window closes.

## 1.10.203

- Run windows close only after their Follow is done (or after the flag button is pressed). Closing without Follow is not allowed. The 3-minute timeout is removed.
- The flag button closes a run window.

## 1.10.202

- A run window that opens is placed in the desktop layout straight away, not as a full-size window.

## 1.10.201

- A run opens its accounts' windows together and closes them together. The next batch starts only after the whole batch is done.

## 1.10.200

- Account windows have no title bar. Flag, minimise and close are a small floating pill in the bottom-right corner.

## 1.10.199

- Account windows as phone-shaped cards in a denser grid, with the blue header. (Replaced by the no-title-bar design in 1.10.200.)

## 1.10.198

- The Facebook page is scaled to fit each account window, so it is not cut off.

## 1.10.197

- Larger text on the desktop Accounts and Pages windows.

## 1.10.196

- Desktop Accounts and Pages windows have no tab bar. Each shows one section at a time.

## 1.10.195

- Screens fill their desktop window. Account cards are shown in more columns.

## 1.10.194

- Crash fix: a setting that recreates the screen no longer crashes inside the desktop ("Can only be called on top-level activity"). `BaseActivity.refreshScreen()` is used instead.
- Desktop pages are scaled to their windows.

## 1.10.193

- Flag button on account windows. The screen stays awake while pages are running.

## 1.10.192

- Account windows open the desktop Facebook site (www.facebook.com) in a grid.

## 1.10.191

- New order on the desktop shows the form and the history side by side.

## 1.10.190

- Main screens are large landscape windows; account windows are cards.

## 1.10.189

- Run windows press Follow by themselves and close when done.

## 1.10.188

- New order runs open as windows on the desktop.

## 1.10.187

- Test: two accounts open as in-app windows, each in its own WebView profile (separate cookies).

## 1.10.186

- Per-account WebView profiles (`ProfileWebs`, androidx.webkit 1.18.0).

## 1.10.185

- Run dialogs scroll, with Start and Restart always pinned at the bottom.

## 1.10.184

- Desktop windows as phone-size cards side by side.
- Desktop: a fixed-size canvas scaled to fit the screen.

## 1.10.183

- Desktop: the app opens on a desktop. Every screen (New order, Accounts, Pages, Account check, Links, Settings) opens as a window on it.
- Windows: move by the title bar, resize from the corner, minimise, maximise, close. The taskbar at the bottom opens screens and switches between open windows.
- On a phone held upright every window fills the screen; on a landscape phone, DeX or a tablet the windows float and can be arranged.

## 1.10.182

- Design: one dark tool theme for the whole app (deep navy surfaces, electric blue accent). The light palette and the system-theme switch are removed.
- Accounts: account cards sit in one column on a phone held upright, in two on a landscape phone or small tablet, and in three on a large screen (DeX, tablets). The Emergency safe group spans the full width.

## 1.10.181

- Accounts: "Needs verification" accounts are treated like suspended ones: they sit in the box inside Emergency safe, marked with their status, and get the Open button.
- Account check: "Needs verification" accounts show Open, Repair and Remove side by side.

## 1.10.180

- Accounts: suspended or disabled accounts (from the account check) are marked "Suspended / disabled" and kept in one box inside the Emergency safe group.
- Accounts: a small Open button on each suspended account opens its main ID.
- Account check: a suspended account shows Open, Repair and Remove side by side.

## 1.10.179

- Pages: every unfinished page of a link gets a fresh start when the link is started or restarted. Earlier skips and failed tries no longer hold back the rest. Pages already followed stay done.
- Account check: a summary line shows the total, active, need-attention and not-checked counts. While a check runs it shows "Checking X of Y".
- Account check: the list is split into "Needs attention" (with Repair and Remove) and "All accounts", with active accounts first.

## 1.10.178

- Account check: a broken account shows Repair and Remove beside it. Repair restores its last working login (when one is saved), clears the problem result, and puts the account back to normal. The "under repair" list of 1.10.177 is removed.
- Floating: when "Open at once" is 1, the single window opens full screen. The group frame (centre card) is shown only for two or more windows.

## 1.10.177

- Account check: a problem account now has two buttons, Repair and Remove. Repair keeps the account and its pages, takes them out of Follow runs, and keeps them in the check. They are listed under "Under repair" with Restore and Remove.
- Account check: accounts under repair are checked together with the others on every check.
- Windows: the queue no longer opens windows past the "Open at once" limit when a window closes (a closing window gives up its place only).
- Stop or pause: windows closed by Stop or by the toggle put their page back in the queue without using up a try, so a pause no longer sets pages aside.
- Close by you: a page closed by you before Follow is skipped for that link and is no longer counted as followed.

## 1.10.176

- Group frame: while windows run, a full-screen dark panel shows a centre card. The windows of a run sit inside that card.
- Batch: the windows opened together load their pages first. Follow starts only when all of them have loaded (or after 30 seconds, so one slow page does not hold the rest).
- Counter: the centre card shows the number of followed pages across all batches (4, then 8, and so on).

## 1.10.175

- Floating windows are real, full-size windows stacked one directly below another, each filling the screen width and an even share of the height. Before, they were scaled-down phone-shaped cards in the middle of the screen with empty space around them.
- Enlarged and resized windows keep their previous behaviour.

## 1.10.174

- No page is lost. A window that closes before its Follow is confirmed now puts its page back in the queue and tries again. A page is set aside (and counted as skipped) only after 3 failed tries. Before, the first early close set the page aside, which is why some pages went missing when many windows ran at once.
- Floating windows are stacked one below another, up to 4 in a column; more windows start a new column beside it.
- New Order: the helper texts are removed. Speed is Fast by default and is not chosen on this page.

## 1.10.173

- Speed modes for Follow, closing and opening windows: Fast, Normal (the default, as before) and Slow. The choice is above the Start button in New Order and is saved on the phone.
- Fast shortens the waits before and between the Follow click, the check that Following appeared, the window opening pace and the close; Slow lengthens them for slow phones or networks.
- The Remove followers (Unfollow) clicks use the same speed.

## 1.10.172

- Many windows at once no longer freeze the app. The number of windows now follows the phone's RAM (about one per 170 MB; a low-RAM phone gets at most 4), and the 20-window limit is the upper bound.
- When the phone is short of memory, no new window opens; the app checks again after 3 seconds instead of adding more web engines.
- Opening the floating control menu reads its data in the background, so the screen does not stall while many windows run.

## 1.10.171

- One link at a time, with its own windows. The multi-link parallel work is removed: a link runs by itself, and "Open at once" is exactly how many of its pages open together (for example 10 or 15, up to 20). The next link waits until the current one has no pages left.
- Start accepts one link only. If several links are pasted, the app asks for one and does not start.
- The window count shown in the floating panel is the active link's "Open at once", not a sum over several links.
- The "Open at once" limit follows the 20-window capacity (it was 16).

## 1.10.170

- Order history is permanent: the limit on stored orders is raised from 2,000 to 20,000 and the limit per link in link history from 500 to 5,000. Before, the oldest orders and link records were dropped silently once a limit was reached.
- History shows 100 cards at a time; a "Show more" button at the end reveals older ones, so no card is hidden without a way to see it.
- Order and link history were already part of the Google Drive backup (uploaded whenever they change); this release only removes the silent drop limits above.

## 1.10.169

- Control button menu: once opened it stays open until you tap "Close" or the button again. Its actions (Stop, Resume, Shrink, Stop all) no longer close it, its window and link counts update in place while it is open, and moving the button no longer closes it. This ends the menu opening and closing on its own.
- Adding an account: the Add button can no longer stay disabled after one or two accounts. The short guard against a double tap releases itself after 1.5 seconds.
- Adding a new account starts its browser window with no leftover form data from an earlier account, in addition to the cleared cookies and storage.

## 1.10.168

- "Mark as limited by Facebook" is now "Emergency safe" (and "Clear Emergency safe" to undo). An Emergency safe profile still moves to its own small group at the end of the Accounts list, but the pages under it now keep working: runs open them as normal. What the mark does is stop new pages being added under that profile (adding or saving a page there shows "This account is Emergency safe: no new pages can be added under it"). Pages already saved are not affected.

## 1.10.165

- Fixed bug: order history was never included in the Google Drive backup, so a restore (after clearing app data or on a new phone) always came back with an empty history and "0 orders, 0 pages opened", even though accounts, pages and own services restored correctly. The backup writer built every other section (own services, Work Places, links, authenticator, history) into the file but skipped order history by mistake. Order history now travels with the backup and comes back on restore, same as everything else.

## 1.10.164

- Browser: the "Desktop" badge at the top of the page is now a button. Tapping it switches that window to the mobile site (the badge then reads "Mobile"); tapping it again switches back to desktop. Every window still opens in desktop mode by default, as before — this only lets you drop to mobile for a page that needs it, in the window where you tap it.

## 1.10.163

- Browser: content access is on for the page view, so a picture chosen for a profile or cover upload can be read by the page in every WebView version. File access, file-URL access and debugging stay off.

## 1.10.162

- Browser downloads: files the page builds in memory (blob: links, which Facebook uses for videos and many photos) and data: links are now saved into Downloads, with a "Saved to Downloads" message. Before they were refused as "cannot be downloaded". The page can hand a file over only while it is a https Facebook page.
- Browser: pressing and holding a picture now offers "Save image".
- Browser uploads: if the default file picker is missing, the system document picker is used (with the page's accepted types and multiple selection), and a message appears when the phone has no picker at all, instead of nothing happening.

## 1.10.161

- Floating windows now sit in one row along the top of the screen, side by side. Each new window goes next to the previous one, and all of them shrink to fit as more open. They never drop to a second row.

## 1.10.160

- The run trace (Settings, the log you can share) keeps the last 300 lines instead of 60, and writes each line with one append, so windows running in different processes no longer drop or tear each other's lines. With many floating windows open this makes it possible to see exactly why one of them closed.

## 1.10.159

- Floating windows: every order now runs at the same time. Before, only the links started together (one batch) ran side by side, and each new order waited for the previous batch to finish. Now each order keeps its own "Open at once" and all of them open windows together, up to the 20 slots, and the grid sizes itself to exactly the windows that are open. An account is still never opened in two windows at once.
- Security: the page-to-app bridge (used to report a finished Follow and to send taps) now answers only while the window shows a https Facebook page. A page the window was sent to from elsewhere can no longer fake a finished action or send taps.
- Security: the background account check's WebView no longer allows file or content access, like the other WebViews.

## 1.10.158

- Limited accounts: when an account is marked "limited by Facebook" it moves out of the main Accounts list into one small "Limited accounts" row at the end (closed by default, with a count; tap to open it). The account is kept with everything it has, and the mark can be cleared from its menu to bring it back. While limited, the pages of that profile are no longer opened by orders.
- Buttons: slightly larger, rounder (14 dp) and with a touch more letter spacing, the same on every screen.

## 1.10.157

- Main tabs (Dashboard, Accounts, Pages): the selected tab was the same colour as the bar, so it was nearly invisible. The bar is now a soft grey track and the selected tab is a solid brand-blue pill with white text, the same as New Order / History.
- Account cards: the sign-in status is a small pill, green when signed in and red when the account needs to sign in.

## 1.10.156

- Service list: the category heading ("Followers") is gone; only the services show.
- New Order link row: the link box, the Qty box and the Paste button now share one height (56 dp) and one corner radius, with matching colours and text size.
- The status "Held" is now called "Waiting" on History cards and in order details.
- History cards: a thin divider separates the actions from the order info and the empty space under the buttons is removed.

## 1.10.155

- Order details: one tidy screen for every order (live or past). Header with order id, title and status; then Order (ID, service, started, finished, duration, WhatsApp number), Link (full link, Copy and Open), Progress (opened of total, not opened yet, skipped, open at once, progress bar) and the opened pages numbered. Actions at the bottom: Restart, Reset link, Remove followers, Close. Finished orders whose live run is gone open the same screen, read-only.
- New Order page: title and short instruction, numbered steps (1 Service, 2 Link, 3 WhatsApp), a hint under Link, more spacing, and a flat colour on the selected tab.

## 1.10.154

- The app now follows the phone's theme. Before, both palettes were dark, so the app was dark even on a light phone. Now the default palette is light (soft grey-blue background, white cards, the same blue as the brand) and the night palette stays the navy dark one. The Material theme parents (app theme and system dialogs) are light/dark to match, so switches, dialogs, menus and system bars follow the phone, and the app redraws when the phone switches theme.

## 1.10.153

- History redesigned as one simple, consistent card for every order (running, held, completed or stopped): order id and title on top, a coloured status pill (blue Running, amber Held, green Completed, grey Stopped), a progress bar with "N of M pages opened", one quiet line with time (and skipped / duration for finished orders), and the actions at the bottom.
- Start button is a plain flat colour. The WhatsApp hint now says what really happens: a button in History, nothing sent automatically.

## 1.10.152

- The PIN is now typed on the phone's own keyboard (numeric, no suggestions or personalised learning), as requested, instead of the app's own on-screen keypad. The dots still show how many digits are in, tapping them brings the keyboard back, and the fingerprint/face button stays. Length (4 or 6), lockout and set/confirm/change flows are unchanged.

## 1.10.151

- History: a search box (order id, title or link), a summary line (orders and pages opened in total) and an Export button that shares every order as CSV text.
- History cards of finished orders show skipped pages and how long the order took.
- Pressing Start with an empty or invalid link now says why (paste a link, or it must start with http:// or https://) instead of doing nothing.

## 1.10.150

- Each link's floating window now keeps one fixed place in the grid until the link is complete. Closing one window, or a window closing and the next page of the same link opening, no longer moves the other windows. The place is held while the link still has pages to open; it is freed when the link completes or is stopped, and the lowest free place goes to the next new link.
- The number on a window (and in its title) is now the order number of its link (AF-12 shows 12), not its position among the open windows, so it no longer changes when another window closes. Long numbers use a smaller type to fit the badge.
- The grid keeps its size while the windows in it stay, so a remaining window is not stretched into another cell. When every link is done the places reset.

## 1.10.149

- Fixed: "This work place is full" could permanently block Start once a work place reached 100 saved links, since nothing was ever freed. Starting a link now makes room by dropping that work place's single oldest link that has no window open right now (a link actively running is never touched); only if nothing can be freed does it still say the work place is full.
- Removed two unused fields left over from the old customer-order system (a phone number and an order id stored on the saved link itself) now that WhatsApp number and order id live in OrderHistory.

## 1.10.148

- WhatsApp is never sent automatically. The number given on an order is kept, and a "WhatsApp" button appears on its History card (live or permanent); tapping it opens WhatsApp with the message prefilled, to send by hand.
- Control panel menu redesigned as a fixed bottom sheet: centered, equal margins on both sides, a grab handle and rounded panel, always in the same place regardless of where the control button itself was dragged.
- Settings (Drive passphrase, accounts) is now protected from screenshots and screen recording, the same as the PIN lock screen.

## 1.10.147

- Fixed: completed orders were disappearing from History. Starting a new link no longer deletes other links' run records; it only drops their still-pending (not yet opened) pages, so a finished order's history is never erased.
- Every order now gets its own order id (AF-1, AF-2, ...), shown as a chip in History. Order records are permanent: once an order is gone from the live queue (finished, or replaced by a new run of the same link), it still shows in History from a separate permanent log, with its final opened/requested count and time.
- New Order has an optional WhatsApp number field. When given, a WhatsApp message (prefilled, not sent automatically) opens when the order starts and again when it completes, with the order id.
- History cards redesigned: order id chip, clear status (Running / Held / Completed / Stopped), link title truncates instead of wrapping.
- A window that starts a link already starting for the same account within the last 20 seconds is skipped, closing one more path to a link opening in two windows at once.

## 1.10.146

- Control menu redesigned: square panel with a header showing the open window count, aligned rows, and the link actions in clear colours.
- The same account and link cannot start twice within a few seconds (fixes a link opening in two windows).
- Order history and own services are uploaded to Google Drive when they change, not only accounts and links.

## 1.10.145

- A new link starts on its own: queued pages of older links that have no open window are dropped, so an old link does not reopen by itself.
- Windows start at the top of the screen and fill it row by row, not from the middle.
- A window's header shows its number in place of the account's initial.
- The control button is a square dashboard button with small corners.

## 1.10.144

- Window grid is columns-first and square-ish: 2 windows side by side, 3–4 in 2×2, 5–6 in 3 columns, 7–9 in 3×3. Replaces the area-fit choice that stacked two windows on a phone.

## 1.10.143

- Several windows sit side by side in a grid (two windows: left and right), not one above the other.
- The control button stays fully visible on top of every window and stays on screen until "Hide button" is chosen. It comes back when a window opens.
- The control menu uses English labels with fixed actions: "Shrink windows" / "Expand windows", "Stop all" / "Resume all", and per link "Stop" / "Resume". It stays open until the button is tapped again.

## 1.10.142

- A window keeps the link it was opened for. A start for another link never loads into an open window; that link gets its own window.

## 1.10.141

- One window per link: the signed-in pages of a link open one after another, not all at once. "Open at once" keeps the value the user sets and is capped by the number of pages.
- Floating panel menu: "Stop all" stops every link. Each open link is listed with "Hold" (holds it and closes its windows) or "Resume" (resumes it).

## 1.10.140

- Floating panel: a tap opens a small menu with two actions. "Minimize" makes every window a small card in the grid, even when it is the only one. "Maximize" returns to the full-screen layout. "Close all" / "Reopen" closes or reopens the windows as before.
- A new link started while the windows are small opens its window in the same small layout.

## 1.10.139

- Minimise: a minimised window stays a small bubble. Minimising also returns an enlarged window to its grid size and removes the dim layer. Relayout, configuration change and touches never re-add a minimised window. Restoring from the bubble returns to the grid size.

## 1.10.138

- New Order: the service list shows only the services. Adding and removing is done in Settings → Own services.
- Audit: every class call and resource reference was checked against its definition; no missing ones remain.
- Splash and loading screens use the AF monogram. Notifications and the status bar use a one-colour AF icon instead of system icons.

## 1.10.137

- Own services: Delete now asks for confirmation and deletes (the confirm dialog was never shown before). The same fix applies to removing a service from New Order.
- Own services: quantity (Min/Max) and price fields are removed. A service has a name and a category only.

## 1.10.136

- Own services: delete works. A deleted service no longer comes back from a sync or another phone's backup; a restore still brings back the backup's services.
- New Order: the link box is larger (56dp, 16sp text) and stays full width.

## 1.10.132

- Control panel removed. The floating button now toggles: one tap closes every open window, the next tap opens the closed ones again. It can be dragged anywhere.
- Multiple links: removed. One link at a time; the paste of several links shows a message.
- App icon: the AF monogram in a ring, copied from the reference design.

## 1.10.131

- App icon: a new AF monogram (vector, Android 8+) on the navy background.

## 1.10.130

- New Order: the price, Min and Max line under the service is removed.
- Own services: a category is chosen after the name (required). Followers is the first category: links opened under a Followers service are auto-followed.
- Control panel: more compact, rounded, and sized to the screen (narrower on phones).

## 1.10.129

- Control panel: new ORDERS section lists running and pending orders, with Hold/Resume and Stop for each.
- Orders added while another is running wait their turn; a page shared with the running order joins it.

## 1.10.128

- Minimised window stays minimised when it moves on to its next page or another window opens. The state is kept per window slot; a window that starts a different link opens at normal size.
- The Bangladeshi own service (non-drop) is now an own service in Settings → Own services, under Followers, editable like the others.
- New Order lists own services grouped by category; the first one is selected by default.

## 1.10.127

- Order: the "+ Add link" button and the × on link rows are removed; one link at a time.
- Order: the service list has only the Bangladeshi own service (non-drop), under the Followers category, selected by default.
- Floating window: a window minimised to the bubble stays minimised. Other windows starting or relayout do not bring it back; tap the bubble to open it. The bubble can still be dragged anywhere.

## 1.10.126

- Multi-link start is off: one link at a time. Pasting several links shows a message.
- One shared page queue: each new start joins the page that is open now. Runs started one after another work side by side on the same page; the next page waits for all of them.

## 1.10.125

- Batch runs: every link of a batch opens its window for the same page together. One account may now have one window per link, so all links open at once instead of only the first.
- Floating windows: the limit is raised from 16 to 20 windows (PopupService17..20 added). The grid resizes to fit as the count grows.
- Batch window count follows the number of links, up to the new limit.

## 1.10.124 (versionCode 162)
- Starting several links no longer changes the saved "floating windows" setting. The batch carries its own window count.
- Layout checked for 1 to 8 windows: 4 links fill the four corners (2 x 2), 5 and 6 use 2 x 3 with smaller windows, 7 and 8 use 3 x 3. The layout follows the screen size and rotation.

## 1.10.123 (versionCode 161)
- New Order: pick the service first, then paste the link(s), then Start. The floating windows open from Start.
- Several links at once run page by page. Start with five links and five pages: each link gets one floating window on the first page, all five run together. When every window of that page has closed, the second page starts with all five links, and so on. Only one page's windows are open at a time, because all windows share one cookie store.
- "Open at once" no longer runs different pages side by side. The number of windows is the number of links.
- Customer order messages are removed: the customer number and AF order id on links, and the WhatsApp order messages on the Links screen. They belonged to the removed Telegram bot.

## 1.10.122 (versionCode 160)
- All SMM / API panel code is removed: the panel API client, the order store, the balance and status checks, the background order check (and its boot receiver), the API order form and the SMM history. On first launch the old panel storage is cleared from the phone (API keys included).
- The Telegram icon left in the platform list is removed with the API code. The bot itself was removed earlier.
- Settings: "SMM panels" is now "Own services". Each own service has a name, min and max quantity, and your price per 1000. Add, edit and delete there.
- New Order: the service box lists "Bangladeshi own service (non-drop)", "Sylhet server", "Direct Sylhet service", then your own services. Sylhet server and Direct Sylhet service are placeholders: their steps are not set up yet, so Start stays off for them.
- Own services start the same floating-window run as the Bangladeshi own service, and show their price and quantity range.
- Only the own-service run history is kept. Order notifications are removed with the API flow.
- Backups store the own services under "ownServices". Old backups that hold the SMM part still restore; that part is ignored.

## Unreleased
- Removed the Telegram bot and everything built for it: bot engine, SMS payment verification (READ_SMS permission), deposits, balances, customers, broadcasts, bot packages, Page Follow, the "no API balance" queue and its alert, the Admin tab, and the Settings entry. The app now has only the own server (accounts, pages, floating windows) and the API servers (SMM panels). "Mark completed" on an own-server order now only updates the order. Old backups still restore; their bot section is ignored.
- Backups no longer write a bot section; the Telegram strings and the unused header list are removed.
- Floating windows: each window keeps to its own link; the next window opens as soon as one closes (its account and link are freed at once); the control button can be dragged; the panel shows per-window Restart and Close and each link's progress.
- Own-server runs: the queue is checked every 2 seconds while pages are left; a page that is already Following, or has no Follow button, closes and is saved as done.

## 1.10.114 (versionCode 151)
- Telegram bot: My Orders shows the last three orders in the detail format, with Next and Previous buttons for the rest.
- Telegram bot: English comes first everywhere, with the Bangla in brackets: headings, labels, buttons, statuses, and the menu keyboard. Old keyboards keep working.
- Telegram bot: package buttons show the name first and the price last, as before.

## 1.10.113 (versionCode 150)
- Telegram bot: package buttons show the price first, so it stays visible when the name is long. Balance and deposit buttons are removed from the package list.
- Telegram bot: order confirmations say orders finish within 1 to 12 hours.
- Telegram bot: "My orders" lists each order as a button. Tapping one shows its full details (package, quantity, charge, status, time, link).
- Admin: failed and not-submitted orders can be removed from the Transactions list. Removal does not change the customer's balance.
- Admin panel: flatter cards and buttons (no shadows), so spacing looks cleaner.

## 1.10.112 (versionCode 149)
- Admin tab opens inside the main screen (like Pages and Accounts). The old admin screen now forwards to this tab.
- Admin panel: shorter status and copy, one balance tool (add or deduct for a Telegram ID, the customer is told in the bot), and an editable Support message.

## 1.10.111 (versionCode 148)
- Admin panel: one status row with a compact on/off button, one overview card, and one grouped Manage list.
- Packages: one Add button. Bulk actions (turn on, turn off, service ID, delete) appear only when packages are ticked. Select all and Restore are quiet text links.

## 1.10.110 (versionCode 147)
- App: an Admin tab next to Pages. It opens the Telegram admin panel; the Telegram icon in the header is removed.
- Telegram bot: shorter button labels, and no decorative rule under bot message titles.

## 1.10.109 (versionCode 146)
- Telegram bot: after verification the join message is removed automatically. A failed check edits the same message instead of adding a new one.
- Telegram bot: friendlier join and welcome text.
- The bot starts again after the app is updated (not only after a restart), so it works while the app is installed and switched on.

## 1.10.108 (versionCode 145)
- Group gate: /start asks the customer to join the group straight away (no second Start press).
- Admin menu in the bot (admin account only): summary, pending deposits, commands.

## 1.10.107 (versionCode 144)
- Telegram bot: the keyboard toggle (four squares) appears for customers after they join, and on /start.
- App: the admin dashboard and the broadcast screen read their data in the background, so they no longer freeze while drawing.

## 1.10.106 (versionCode 143)
- Telegram bot: the Menu button with the command list is removed. The keyboard toggle next to the message box (show/hide the bot menu) is kept.

## 1.10.105 (versionCode 142)
- Group gate: a customer who leaves the group is locked again, and the bot asks them to rejoin and verify.

## 1.10.104 (versionCode 141)
- Telegram bot: the Menu button next to the message box lists the bot's commands (/start, /menu, /balance, /orders, /stop).

## 1.10.103 (versionCode 140)
- Group gate: a customer who joins the group is verified automatically (Telegram sends the join to the bot, which must be an admin of the group). Verify stays as a fallback.

## 1.10.102 (versionCode 139)
- Telegram users: one list only (the ledger that broadcasts use). The overview shows all users and how many can receive messages, so the numbers agree.
- Group gate: the admin can set a public group link in Settings. A new customer presses Start, joins the group, then presses Verify; after that the bot opens. The bot must be added to that group.
- Backup keeps the group link.

## 1.10.101 (versionCode 138)
- Every dialog is drawn with the app's own card (new `Prompt` helper), so colours match in light and dark. System AlertDialogs are gone from the app.
- Message customers: a link that is not Facebook is blocked, and the admin is asked for a Facebook link.
- Overview shows the number of Telegram users (anyone who has written to the bot).

## 1.10.100 (versionCode 137)
- Telegram bot: shorter messages. The package list is removed once a package is chosen; the payment-method and order steps are removed the same way.

## 1.10.99 (versionCode 136)
- Dialogs use the app's colours: the dark-on-white order details problem is fixed for every system dialog.
- Removed the unused Stop confirmation screen (replaced by the card on the floating windows).

## 1.10.98 (versionCode 135)
- Stop closes every window of the link, including ones that are ready to open, and any window still showing the link.
- Own-server order marked completed sends the Telegram "order completed" message to the customer (from the app or the admin panel).
- Admin panel reorganised: status, overview, a tile grid for Packages, Orders, Customers and Settings, and pending deposits. Settings open from their tile.
- Admin panel reads its figures and pending deposits in the background, so it does not freeze while it draws.

## 1.10.97 (versionCode 134)
- New Order (own service): pending own-server orders are listed right under the form. Work Place and pages boxes are removed from this section.
- Telegram admin dashboard (Transactions): own-server orders show Pending or Completed. Tap one for details, Open link, or Mark completed.
- Own-server orders are worked on manually. They are not sent to an SMM panel.

## 1.10.96 (versionCode 133)
- Package editor: two clear choices, "Own server" and "SMM panel". The service ID is hidden for the own server.

## 1.10.95 (versionCode 132)
- Package editor: "Own server" choice in the SMM panel list. No service ID is needed for it.
- Telegram orders on an own-server package are not sent to an SMM panel (no more "order failed" refund). They wait in the app.
- A notification shows each new own-server order and how many are pending.
- New Order (Own service): "Pending orders: N" row. Tap to see the list, open an order, then Work on this (its quantity is the default page count) or Mark completed.

## 1.10.94 (versionCode 131)
- Hang fix: History reads the run list and the page list once per draw, not once for each card. Reset link no longer stops windows on the UI thread.
- Stop confirmation is an overlay card above the floating windows (was a separate screen below them). Confirm closes every window of the link and opens nothing new.
- Reset link is also on the run card in History.

## 1.10.93 (versionCode 130)
- One page list for New Order, Restart and History (`OwnPages`): profiles' pages plus pages without a profile. Counts match the server (75).
- Run dialog shows total pages, pages already opened and pages left above the inputs; the total is not editable.
- Restart opens only the pages left. Reset link forgets the opened pages so the link opens fresh (a running link is stopped first).
- History run cards: Reset link and Restart buttons.

## 1.10.91 (versionCode 128)
- Floating window close (X) closes only that window. Cause: every window's teardown cleared the cookie store shared by all windows, so the others failed and closed. Cookies are now cleared only when the last window closes.
- Floating Stop asks for confirmation (`StopConfirmActivity`, translucent activity), then closes every window of the link, including hidden preloaded ones, and drops pages that have not opened yet.
- Per-link memory of opened pages (`OpenedStore`, SharedPreferences `opened_pages`). A link never opens a page twice; new pages added later are opened when the link is run or restarted.
- History: each own-service run card opens a details dialog (opened pages, pages left, Restart). Restart asks how many pages to open and how many at once, and only uses pages not yet opened.
- Fix: removed a duplicate `runOwn` that broke the build (fixed in the next commit, same release).

## 1.10.90 (versionCode 127)
- Floating Stop closes all windows of the link: link held before the window closes (synchronous), sweep of all slots.
- Start dialog: "Pages to open" and "Open at once" are typed numbers, validated (pages 1 to total, at once 1 to 16). Start is disabled outside the ranges.
- History: Restart button on runs with waiting pages.

## 1.10.89 (versionCode 126)
- Own service: "Open at once: X of N pages" picker (N = signed-in Facebook accounts and pages; updates automatically when pages are added).
- Start shows a run summary before anything opens: pages available, open at once, total to open. Cancel does nothing.
- Floating Stop: link held before the window closes, so the next page does not open (race fix; not fully confirmed on device).

## 1.10.88 (versionCode 125)
- Own service label in English with the Bangladesh flag: "Bangladeshi own service (non-drop)".
- Work place picker removed from New Order; a "Server selected" line shows instead. Links are saved to the first Work Place.
- History lists API orders and own-service runs together, newest first. WhatsApp action is a small text button.

## 1.10.87 (versionCode 124)
- Premium (custom) emoji removed everywhere: admin panel section, `/setemoji` and `/emojis` commands, icon code, settings, backup and restore.
- Admin panel buttons share one height (48 dp), text size and style. Primary = filled, others = tonal.

## 1.10.86 (versionCode 123)
- Own service Start saves the link and starts the floating system from New Order (no longer opens the Links screen).

## 1.10.85 (versionCode 122)
- Admin Panel moved from a tab to the header (Telegram icon). Header icon shown on the main screen (it was hidden there).
- Tabs: Dashboard, Accounts, Pages.

## 1.10.84 (versionCode 121)
- Panel tab renamed to Dashboard.

## 1.10.83 (versionCode 120)
- New Order: Bangladeshi own service entry, link field, Work place picker, Start button (own service) or Submit (API service).
- Work Place tab replaced by Admin Panel tab. Telegram bot settings reachable from one entry.

## 1.10.82 (versionCode 119)
- Admin panel layout: status card, overview figures, manage shortcuts, pending deposits, grouped settings.
- Work Place shortcut removed from the header.

## 1.10.81 (versionCode 118)
- Unified admin panel: Manage section (Packages, Transactions, Message customers), pending deposits with Approve/Reject, Telegram settings in one place. One Telegram entry from the header and Settings.

## 1.10.80 (versionCode 117) and earlier in the same series
- Telegram bot inside the app: packages, deposits by TrxID with SMS auto-confirmation (`BotSms`, unverified on a real phone), balance orders, admin dashboard, broadcasts, backup of bot data, HTML formatting, Payment/Personal deposit numbers, package position and offer, Edit per package.
- App UI: stat cards removed from the SMM panel, Paste button for links, blue palette.
