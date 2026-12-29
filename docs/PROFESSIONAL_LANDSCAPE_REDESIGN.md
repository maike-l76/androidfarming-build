# Android Farming — Order Page and Landscape run workspace

## Application entry

- The launcher opens **Order Page** in the saved application-wide Normal or Landscape mode.
- Order Page is the first screen in the saved application-wide Normal or Landscape mode. It contains the link field, source-page count, windows-at-once count and Start action.
- The same Order Page form adapts to the selected mode: compact in Normal mode and full-canvas in Landscape mode.
- The navigation drawer provides Accounts, Pages, Order History, Account Check and Settings. The profile action is in the header.
- Accounts, Pages, Safe Area, Disabled, Servers, Account Check, Authenticator, Settings and Backup / Restore use the same selected app-wide orientation and navigation shell.

## Start and Landscape behavior

- Pressing **Start** uses the existing `OrderPanelView` run validation and selection.
- The existing `DesktopActivity.launchRun(...)` hand-off opens the separate Landscape run workspace.
- The Landscape workspace contains the running page/account windows, run dock and existing Stop / Restore controls.
- The run workspace is always Landscape. The rest of the app follows the user's saved Normal/Landscape mode.
- Back/exit from the run workspace returns to the Order Page screen that started the run, in its previously selected app mode.
- Do not expose a separate Computer section in the main navigation. The Landscape workspace is an internal runtime surface, not a separate user-facing destination.

## Card and logo rules

- Account cards use the same compact horizontal structure as saved-page rows: avatar, title, status, page count, recent activity and actions.
- Details remain expandable; they do not make every account card tall by default.
- Safe Area, Servers, Disabled and limited-account rows use the same compact padding, avatar sizing, border and corner rules.
- Light theme logo mark is black; dark theme logo mark is white. The surrounding disc follows the active surface color.

## Protected implementation boundary

The change is limited to entry navigation, responsive layout and presentation. Do not rewrite or modify:

- Auto Clicker scripts, timing or safety checks.
- Account/session storage, encrypted credentials, cookies or restore safeguards.
- Order queue, concurrency gate, retry policy, run progress or completed-page accounting.
- Floating-window ownership, component slot shim classes or WebView lifecycle.
- Backup/restore format, updater verification or release signing.

The Landscape run workspace continues to call the existing queue/window engine. Opening or leaving it must not mutate account data, login state, saved page associations, run progress or window ownership.

## Validation checklist

- Cold launch lands on Order Page in portrait.
- Account and page cards remain compact; Details expands only when tapped.
- Light theme logo is black and dark theme logo is white, including splash and loading states.
- Start moves to Landscape and launches exactly the selected pages/windows via the existing run flow.
- Closing/backing out of the run workspace returns to Order Page in portrait.
- Order History, Stop/Restore, Auto Clicker and saved sessions still work.
- Phone portrait, landscape run workspace, light/dark theme and system font scaling.
- Run debug build, Android lint and signed release build in CI. Real-device verification remains necessary for orientation and floating-window lifecycle.


## Current navigation and update ownership (1.10.432 candidate)

- Splash applies the persisted display mode once; ordinary top-level screens inherit the current task orientation.
- Manual update checks are available only in Application Profile. Order Page performs a throttled automatic check every six hours.
- The obsolete ModeSwitch adapter is removed; explicit app mode changes use BaseActivity.changeDisplayMode().
