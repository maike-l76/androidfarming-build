# Android Farming — Order Page and Landscape run workspace

## Application entry

- The launcher opens **Order Page** in normal portrait orientation.
- Order Page is the first screen in the saved application-wide Normal or Landscape mode. It contains the link field, source-page count, windows-at-once count and Start action.
- The same Order Page form stacks vertically in portrait and uses a balanced two-column layout if it is hosted in a Landscape environment.
- The Order Page header provides direct access to Accounts and Order History.
- Accounts, Pages, Safe Area, Disabled, Servers, Account Check, Authenticator, Settings and Backup / Restore remain normal administration screens.

## Start and Landscape behavior

- Pressing **Start** uses the existing `OrderPanelView` run validation and selection.
- The existing `DesktopActivity.launchRun(...)` hand-off opens the separate Landscape run workspace.
- The Landscape workspace contains the running page/account windows, run dock and existing Stop / Restore controls.
- Landscape is used only while the run workspace is open. Order Page and administration screens remain portrait.
- Back/exit from the run workspace returns to the Order Page screen that started the run.
- Do not expose a separate Computer section in the normal navigation. The Landscape workspace is an internal runtime surface, not a separate user-facing destination.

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
