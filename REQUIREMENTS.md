# Android Farming: Requirements and open options

## Requirements (as stated by the owner)

- Remove the most recently added Browser tab (`BrowserTabActivity` and the bottom nav "Browser" item). Done on branch `fix/remove-browser-tab`.
- "New page" and the overflow menu item "Open this page in a new session" must open a new, separate session on the same login. They must not reopen the last page used. Done on branch `fix/remove-browser-tab`.
- Built-in Authenticator per account: overflow menu (three dots) on an account -> Authenticator, showing codes for all accounts, with the option to add new ones.
- Authenticator codes stay available after an account is removed from the list, so a broken account can still be recovered. The user can remove the account from the list once it cannot be recovered.
- Accounts that need sign-in show a red mark.
- App PIN: typed with the phone's own keyboard; user chooses 4 or 6 digits.
- Better UI/UX and design, professional animations and loading effects, and proper handling of the browser session.
- After each update: send the new APK and push the work to GitHub. The repo stays private (it contains the signing key `app/debug.keystore`).

## Open options (need the owner's choice)

### 1. What "New page" should do
- **A. Always a new tab on the same login (current fix).** Every press adds another session. Effect: many tabs can pile up, and each one uses the account's session cookies, so the account-limit check (`account_limit`) is reached sooner.
- **B. Ask for a name first.** Effect: one extra step each time, but the tabs are easy to tell apart.
- **C. Reuse an existing empty session, create one only if none is open.** Effect: fewer tabs, but the user cannot get a second clean session without closing the first.

### 2. Where the Browser tab's features go
- **A. Remove entirely (current fix).** Effect: nothing else changes; the Browser tab's extra features are gone.
- **B. Keep the code, hide the nav item.** Effect: easy to bring back later; the unused code stays in the APK.

### 3. Authenticator entry point
- **A. Overflow menu (three dots) on each account only.** Effect: matches the request; no new nav item.
- **B. Also a bottom nav item.** Effect: faster access to all codes, but the nav bar grows to 4 items.

## Notes
- Branch `fix/remove-browser-tab` has the browser-tab removal and the New page fix. Not compiled in this environment; build the APK through GitHub Actions (`README-BUILD.txt`).
