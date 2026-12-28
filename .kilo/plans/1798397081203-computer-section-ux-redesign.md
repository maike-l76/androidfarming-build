# Plan: Professional Computer Section UX + English translation + bug fixes

## Goal
Redesign the Computer (desktop) section's New Order + Order History panels into a professional landscape SMM-panel-style UI, add a Paste button to the link field, fix the oversized Start button, translate the whole app to English, and find/fix bugs.

## Files affected
- `app/src/main/java/app/androidfarming/DesktopActivity.java` — order entry panel, order history panel, start button layout
- `app/src/main/java/app/androidfarming/update/AppUpdate.java` — Bengali strings → English
- `app/src/main/java/app/androidfarming/OrderPanelView.java` — order form (normal mode) paste button + button sizing
- `app/src/main/java/app/androidfarming/PendingOrderStore.java` — add `service` to card; validate quantity
- `app/src/main/java/app/androidfarming/OrderHistory.java` — verify markFinished wiring
- `app/build.gradle` — version bump (optional)

## Decisions
1. **Computer section landscape layout** (DesktopActivity.buildUi): keep top split — order entry panel (left) and order history panel (right) side by side, run work area below them (hidden until a run starts), a compact right-aligned "Start" button beneath the split. Remove the current oversized bottom-center Start button. Panels use `panelBackground()` card style (surface fill + outline stroke + 16dp radius).
2. **Order entry panel fields**: Service chip/dropdown (default "Bangladeshi Followers"), Facebook page link EditText WITH a trailing "Paste" button (clipboard read), Quantity field (0 = all eligible pages), then pending-orders list underneath.
3. **Start button**: professional size (~130dp wide × 40dp high), placed at the bottom-right of the entry panel (or below the split), labelled "Start". Primary style. Not full-width, not 220dp.
4. **Cards**: pending order cards and history cards use `panelBackground()` with consistent padding (16dp), service title bold, link truncated with ellipsis, qty/status/meta muted, action row aligned end with Start/Remove chips.
5. **Paste button**: read clipboard via `ClipboardManager`; only paste if text looks like a URL (http/https) or non-empty; show toast if clipboard empty.
6. **English translation**: replace all Bengali string literals in `AppUpdate.java` with English equivalents:
   - "ডাউনলোড হচ্ছে…" → "Downloading…"
   - "নতুন ভার্সন X ডাউনলোড করছে।" → "Downloading new version X…"
   - "ডাউনলোড হচ্ছে… NN%" / "… KB" → "Downloading… NN%" / "… KB"
   - "আপডেট যাচাই ব্যর্থ হয়েছে। APK ইন্সটল করা যায়নি।" → "Update verification failed. APK was not installed."
   - "ডাউনলোড ব্যর্থ হয়েছে। ইন্টারনেট যাচাই করে আবার চেষ্টা করুন।" → "Download failed. Check the internet and try again."
   - "অন্যান্য উৎস থেকে ইন্সটলের অনুমতি দিন, তারপর আপডেট করুন।" → "Allow installs from this app, then tap Update again."
   - Comments/locales kept English.
7. **Bug fixes** (targeted, verified against code):
   - `DesktopActivity.startCurrentOrder()` hardcodes service "Bangladeshi Followers" — acceptable as fixed default for now, but expose a service picker if OwnServices has services (keep default for this plan).
   - Quantity EditText empty → treated as 0 = all eligible pages; OK, but show hint "All eligible pages".
   - Bottom Start button minWidth 220dp is oversized → shrink to ~130dp, align right.
   - `buildUi` split uses weight 1.0f for both panels; on small landscape screens panels get cramped — set entry panel weight 1.0f, history panel weight 1.0f (equal) but enforce min widths via `setMinimumWidth` or use `LinearLayout.LayoutParams(0, -1, 1.0f)` which is fine; keep.
   - `PendingOrderStore.markStarted` then `startRun` — if `startRun` returns false (desktop not open) the order stays "started" with no run — guard: only markStarted after confirming run launched, or markCancelled on failure. Add this guard.
   - `refreshOrders`/`refreshHistory` called from background-sensitive spots — ensure UI-thread only (they are, called from onClick).
   - `OrderHistory.markFinished` is wired in run completion (desktop line ~539 `markFinished(app, linkId, opened, left)`) — verify it matches linkId used for pending orders (pending order id). Confirmed consistent.

## Tasks
1. Translate `AppUpdate.java` Bengali UI strings to English (title/detail/toast).
2. Redesign `DesktopActivity.buildUi()`: split (entry left, history right), run area below, professional right-aligned Start button; replace oversized bottom-center button.
3. Add Paste button to link field in `buildOrderEntryPanel()` (clipboard read with URL guard + toast).
4. Restyle pending-order cards and history-entry cards to SMM-panel style (card background, bold service, truncated link, muted meta, end-aligned action chips).
5. Add start-failure guard so a pending order is not left "started" when `startRun` returns false.
6. Build debug APK locally to confirm compilation.
7. Commit + push to `main` to trigger CI.

## Validation
- `gradle assembleDebug` succeeds with no errors.
- `node /tmp/kilo-check/parse.js` passes on edited Java files.
- No non-English (Bengali) user-facing strings remain in `AppUpdate.java`.
- Link field has a functioning Paste button; Start button is right-sized and right-aligned.

## Open questions / risks
- Fully silent APK install without a user tap is not possible on stock Android without root/device-owner; the system installer will still require one "Install" tap. Document this in the plan (out of scope to remove).
- Service selection: currently fixed to "Bangladeshi Followers". If the user wants a service picker from OwnServices, that's a follow-up task (mark out of scope for now).
- The screenshot the user referenced could not be read by this model (no image input); if the redesign still looks off after implementation, share a description of the specific remaining issue.
