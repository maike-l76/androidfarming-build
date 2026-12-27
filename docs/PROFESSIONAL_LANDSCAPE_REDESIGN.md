# Professional landscape-first UI redesign

## Goal

Give Android Farming one coherent, professional interface across every section. The visual direction is intentionally simple and operational: a quiet neutral canvas, warm-gold brand accent, clear hierarchy, thin dividers, readable labels and predictable controls. Avoid decorative gradients, excessive shadows, oversized cards and attention-grabbing animation.

The application remains landscape-first because the desktop workspace is the primary working environment. Every section must still reflow cleanly on a phone held upright, a phone in landscape, tablets and an external monitor.

## Shared design system

- Background: soft neutral off-white in light mode and deep charcoal-green in dark mode.
- Surface: white / dark elevated-neutral surface, separated with a thin outline.
- Accent: restrained warm gold, used for the primary action, selected navigation and focus.
- Status: semantic green for ready/complete, amber for attention/waiting, red for failed or sign-in required. Status must never rely on colour alone; always include a label.
- Typography: consistent compact scale for captions, metadata, body, section titles and page titles. Avoid per-screen font inflation.
- Geometry: consistent 8dp card corners, 6–12dp control corners, even spacing, and touch targets of at least 44dp.
- Interaction: clear pressed/focused/disabled states, no decorative entrance animation, and consistent dialogs/sheets.
- Responsive content: use available width rather than scaling the complete interface. Keep reading columns bounded on wide displays; use columns for cards/forms only when each column remains comfortably readable.

## Application shell

- One stable left navigation rail for New Order, Accounts, Pages, Saved Links, Account Check, Settings and Own Services.
- The active section has a clear selected state and a readable label; compact displays may use an icon rail with accessible tooltips.
- The workspace uses a solid neutral background. Open windows and run reports remain above the empty-state watermark.
- Window title bars, focus, minimize, restore, resize handles and run status use one consistent component style.
- The run dock shows Running, Queued, Done, Pending and Failed as distinct labelled values. Stop remains obvious and easy to reach.

## Section-by-section requirements

### New Order
- Clear page heading and short explanatory text.
- Fixed service selection presented as a read-only service summary where the service is fixed.
- Link entry rows have aligned link and quantity fields, clear add/remove controls and a visible valid-link count.
- The Start action is the sole high-emphasis action.
- On wide landscape displays, show New Order and Order History side by side. On compact displays, stack them without horizontal clipping.
- Preserve the existing window-count presets (2, 4, 6, 8, 10, 16) and typed custom count, and clearly distinguish pages queued from windows opened concurrently.

### Order History and run reports
- Consistent Done, Pending and Failed status labels and counts.
- Progress, elapsed time, selected pages and run details use a compact information hierarchy.
- Restart, export and remove actions are grouped and never visually compete with the primary status.
- Keep report and window layers above the workspace watermark.

### Accounts
- Account rows show avatar, account name, sign-in status, associated page count and last-used/last-added metadata.
- Group, Safe area, Servers and Disabled remain clearly separated.
- Search, selection, bulk actions, Open and overflow actions use consistent controls and spacing.
- Sign-in-required and flagged accounts show an explicit status label.

### Pages
- Keep page identity, owning account and status visible without truncating the important identifier.
- Search, grouping and account ownership filters have a clear selected state.
- Make the active/inactive totals easy to scan.

### Saved Links
- Each saved link is a clean row with title/URL, current run state and opened/queued/skipped counts.
- Add, edit and remove actions stay predictable and do not hide status information.

### Account Check
- Summary counts appear first.
- Problem accounts are grouped separately from active and unchecked accounts.
- Each problem row explains the state and presents only relevant recovery actions.

### Settings and Own Services
- Settings are grouped by purpose with consistent section headings and row heights.
- Each setting has a clear title, short description and aligned control.
- Own Services uses the same form field, card, validation and action styles as New Order.

### Authenticator and account details
- Codes, account identity, copy state and countdown are readable at a glance.
- Security-sensitive values are never exposed in unrelated screens or diagnostic text.
- Forms and dialogs use the same labels, fields, spacing and primary/secondary action order.

### Floating windows and control panel
- Keep window content legible at phone, tablet and monitor sizes.
- Focused, minimized, running, completed and failed states are visually distinct and labelled.
- Keep window ownership, WebView profile separation and lifecycle behavior unchanged.

## Protected implementation boundary

This is a UI/UX redesign only. Do not rewrite or modify:

- Auto Clicker action scripts or their execution timing.
- Account/session storage, encrypted credentials, cookie jars or restore safeguards.
- Order queue, concurrency gate, retry policy or result accounting.
- Floating-window ownership, component slot shim classes or WebView lifecycle.
- Backup/restore, updater integrity checks or release signing.

Any change that appears to require touching these systems must be isolated and reviewed separately. Prefer presentation-only adapters and existing public methods.

## Acceptance and validation

Test the complete section list on:
- Compact phone portrait.
- Phone landscape (including the Pixel 8a class of display).
- Tablet / desktop-like window.
- External monitor / DeX-style workspace.
- Light and dark themes.

For every screen verify: no clipped text, no overlapping controls, no inaccessible actions, stable scroll behavior, consistent 44dp touch targets, keyboard-safe forms and correct selected/disabled/loading states.

Run `gradle assembleDebug lintDebug` in CI. Also perform device testing with saved accounts, saved links, existing order history and non-production test data. A successful build is necessary but does not replace manual verification of account sessions, Auto Clicker, queueing, Stop, window restore/minimize and reports.
