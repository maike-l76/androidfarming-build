# Changelog

## 1.9.36
- Splash: the logo sits at the exact centre of the screen; name and loader sit below it. Background follows the light/dark theme.
- Dark theme audit: all colour and string references checked against both light and dark palettes.

## 1.9.35
- New accounts are numbered by the count of saved accounts (10 saved -> the next is "Facebook 11").
- Unfinished logins are never kept: drafts and accounts without a signed-in user are removed, and Clear cache removes them too.
- Dark theme now applies to menus, dialogs and system bars (DayNight base themes, night overrides).
- Accounts with both a saved password and 2FA show a small "Verified" label on the card.

## 1.9.34
- Stop button in the floating window header: closes all floating windows and pauses the queue. Start from the Work Space resumes.
- Work Space shows "Paused" with opened and remaining counts for links that were stopped part way.
- Settings > Appearance: Light, Dark and System. Applies to every screen and floating window.
- Removed the Stop all button from the Work Space (moved to the floating header).

## 1.9.33
- "Stop all floating" closes every floating window at once and pauses the queue. Progress is kept.
- "Start floating" resumes from the remaining pages only, so nothing opens twice.

## 1.9.32
- Fingerprint is on by default on phones with a sensor. Every PIN gate (remove account, Authenticator, app lock) offers a fingerprint "Scan" first, with PIN as the fallback.
- New palette (indigo) across all screens, plus a dark theme that follows the phone's setting.
- Launcher icon and background updated to match the new palette.

## 1.9.31
- Floating windows load only when they open; at most the set maximum runs at once.
- Removed the empty background warm-up call from the main screen refresh.

## 1.9.30
- Floating windows show numbers only: start position and closed count.
- Floating window buttons are smaller; the close button gives a light haptic tap.
- Work Place links show opened and remaining pages, with Pause for queued pages.
- Browser cookies are flushed to disk when a session goes to the background, so logins persist.
- The app cache is cleared when the app is closed. Login cookies are kept.

## 1.9.29
- Main screen restored to the original layout.
- Live count of open floating windows in the header.
- Outline icon set for the main screens.
- Crash report: the last crash is saved and can be shared on the next launch.

## 1.9.28
- Audit fixes: Details and "Run each link in its own window" restored, two tabs, cleaner header.

## 1.9.27
- Work Space summary and quick actions (later removed).

## 1.9.26
- Work Place opens its links directly; long-press for rename and delete.
- Limit wording without "Facebook".
- Vector AF logo, smoother loading animation.
