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
- Test Auto Clicker, one-account and multi-account runs, Stop all, Close all, and window restore/minimise on a non-production setup.


## Phase 4 follow-up — UI polish (1.10.361)
- Account and Safe area cards use the shared theme-aware outlined card surface and subtle elevation.
- Settings groups use a restrained lift; rows have a larger touch target and clearer title/description hierarchy.
- Keep all existing click listeners, navigation, account state, and automation flows unchanged.
