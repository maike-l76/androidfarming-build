> Historical Phase 4 design brief. The current implementation baseline is documented in docs/MONOCHROME_DESIGN_SYSTEM.md and docs/ARCHITECTURE.md. Earlier proposals below are retained for project history; do not treat them as current screen specifications.

# Phase 4 — UI/UX redesign

## Design direction
- Keep the current Java view architecture; do not replace the app or migrate screens to a new framework in this phase.
- Use a restrained, consistent visual system: existing theme-aware color resources, clear type hierarchy, consistent card radii, spacing, and touch targets.
- Prioritise the New Order flow: service selection, link entry, optional WhatsApp number, and the Start action.
- Keep phone layouts compact and readable; allow desktop/landscape layouts to use available space without enlarging controls beyond comfortable reading sizes.
- Show a low-contrast app-name watermark only behind the empty desktop workspace. Open windows and reports remain above it.

## Protected behavior
- Do not change Auto Clicker logic, account/session storage, WebView profiles, order execution, retry logic, or floating-window ownership.
- Do not change the floating-window content behavior or account slot shim classes.
- Keep existing light/dark resource behavior and accessibility labels.

## Validation
- Run debug compilation and Android lint in GitHub Actions.
- Manually verify New Order on a narrow phone, landscape mode, dark and light themes, and a desktop/monitor-sized display.
- Verify the watermark stays behind windows and reports.
- Test Auto Clicker, one-account and multi-account runs, Stop and individual window controls, and window restore/minimise on a non-production setup.


## Phase 4 follow-up — UI polish (1.10.361)
- Account and Safe area cards use the shared theme-aware outlined card surface and subtle elevation.
- Settings groups use a restrained lift; rows have a larger touch target and clearer title/description hierarchy.
- Keep all existing click listeners, navigation, account state, and automation flows unchanged.


## Phase 5 — Full-app UI/UX foundation (1.10.362)
- Standardise shared card and content-inset helpers so screens use the same responsive spacing rules.
- Increase primary and text action touch targets; make the Accounts search field and bottom action easier to use.
- Refine Settings page content rhythm and desktop navigation/watermark proportions.
- Preserve all existing actions, listeners, account/session data, automation, order queue/retry, and floating-window lifecycle.
- Validation required: assembleDebug + lintDebug in CI, then manual checks on compact phone, large phone, landscape, light/dark, and active multi-window runs. A successful build is not a substitute for device testing.


## Lightweight follow-up (1.10.381)
- Removed the page profile/cover image library and automatic image-upload bridge, including its Settings destination and WebView hooks. The standard manual file picker remains for user-initiated uploads.
- Kept the Create Page shortcut but reduced its screen to a page name, account selection, and Continue action; images are added manually on Facebook.
- Keep screens flat and light: white surfaces, soft monochrome black/white/gray palette, thin borders, no card/dialog elevation, compact spacing, and no decorative entrance animation.
- Preserve dark-mode resources, existing navigation, account data, order execution, floating windows, and Auto Clicker behavior.
