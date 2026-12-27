# Android Farming — professional UI redesign

## Mode structure

Android Farming must retain two distinct modes:

1. **Normal mode (default):** The app launches upright into the existing normal home. Accounts, Pages, Saved Links, Account Check, Own Services, Authenticator and Settings all open as ordinary normal-mode screens.
2. **Computer section (Landscape only):** A dedicated Computer entry opens a separate landscape workspace for New Order, the Run dock and account/page run windows. The workspace must not host the normal administration screens. Back/exit returns to the exact normal screen that opened Computer.

Do not turn the entire application into a landscape desktop app. Do not persist a global landscape preference when Computer is opened. Only the Computer activity and its owned window/browser components should be landscape.

## Visual direction

Use one coherent but restrained design language across both modes: neutral off-white/dark surfaces, a warm-gold accent, thin dividers, clear status labels, compact readable typography, consistent spacing and comfortable touch targets. Keep the classic/simple interface rather than adding decorative gradients, card shadows or entrance animations.

## Normal-mode screens

- The launcher opens MainActivity in normal portrait orientation.
- Accounts and Pages remain in MainActivity, with their familiar group/section navigation.
- Saved Links, Account Check, Own Services and Settings open as normal activities.
- Authenticator and account detail screens remain normal-mode screens.
- Use shared headers, surface, field and button styles; keep all screen actions and data handling intact.
- The normal navigation drawer has a clearly labelled Computer section entry.

## Landscape Computer workspace

- Computer opens in landscape above the normal activity stack, not by clearing/replacing the app task.
- The workspace contains only the Computer/New Order destination and its associated run/account/page windows.
- Do not show Accounts, Pages, Saved Links, Account Check, Own Services or Settings as desktop rail destinations or Run-dock shortcuts.
- New Order and Order History use a balanced side-by-side layout on wide landscape displays and a stacked layout on compact displays.
- The Run dock keeps Running, Queued and Following status plus Stop/Restore controls.
- Back from the Computer home returns immediately to the normal screen. Existing minimize/focus behavior remains for active account/run windows.
- Starting a run from Saved Links may open Computer because the actual run/window operation belongs to the Computer section.

## Protected implementation boundary

This is a presentation and navigation-scope change only. Do not rewrite or modify:

- Auto Clicker action scripts, execution timing or safety checks.
- Account/session storage, encrypted credentials, cookie jars or restore safeguards.
- Order queue, concurrency gate, retry policy or result accounting.
- Floating-window ownership, component slot shim classes or WebView lifecycle.
- Backup/restore, updater integrity checks or release signing.

Prefer existing public APIs and presentation-only navigation changes. Opening or leaving Computer must not mutate account data, saved login state, run progress or window ownership.

## Acceptance and validation

Test:
- App cold launch opens normal portrait Accounts/Pages home.
- Computer entry switches only Computer into landscape and opens New Order.
- Back from Computer returns to the same normal screen in normal orientation.
- Saved Links, Account Check, Own Services, Authenticator and Settings all open normally.
- Starting a run from the normal Saved Links screen opens the landscape Computer workspace and preserves the requested run.
- Computer contains no admin-section destinations; active run windows and Stop/Restore still work.
- Phone portrait, phone landscape, tablet/monitor, light/dark theme.
- Existing account sessions, Auto Clicker, order queue, retries, window counts, minimise/restore and reports remain unchanged.

Run `gradle assembleDebug lintDebug` in CI. Perform real-device verification before releasing the APK; a successful build alone is not a substitute for orientation and window lifecycle testing.
