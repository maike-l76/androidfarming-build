# Android Farming — Monochrome Design System

Version: 1.10.432 candidate

## Design intent

Use one restrained, compact and professional interface across Android Farming. The visual palette is white, black and neutral gray. Avoid decorative gold, bright accent colours, oversized cards, large empty gaps and inconsistent screen-specific controls.

The UI remains native Android Java Views. This is a presentation refresh, not a framework migration or a rewrite of application logic.

## Shared palette

The app palette is defined in `app/src/main/res/values/colors.xml` and `app/src/main/res/values-night/colors.xml`.

| Token | Light theme | Dark theme | Use |
|---|---|---|---|
| `bg` | Soft neutral white-gray | Near black | Screen background |
| `surface` | White | Charcoal | Cards, dialogs and panels |
| `chip` | Light gray | Dark gray | Inputs, selected rows and chips |
| `outline` | Pale gray | Deep gray | Dividers and borders |
| `text` | Near black | Near white | Main labels |
| `muted` | Mid gray | Light gray | Supporting text |
| `primary` | Black | White | Primary actions and selected state |
| `primary_soft` | Pale gray | Charcoal | Secondary action surface |

Semantic tokens for success, warning and danger also use grayscale. Status is communicated with explicit labels, not color alone.

## Shared component rules

- Use `Ui.java` and `CardUi.java` for common headers, buttons, cards, pills, empty states, dialogs and status surfaces.
- Keep screen headers slim; align back/menu icon, title and trailing actions on one center line.
- Use flat cards with a subtle outline. Avoid unnecessary elevation, large rounded containers and nested cards.
- Use a small, consistent corner-radius scale. Inputs and buttons should share the same height, radius, horizontal padding and text weight.
- Keep list rows and section gaps compact. Do not remove all breathing room; use spacing only to separate meaningfully different sections.
- Keep primary touch controls at least 48dp high. Compact spacing must not make controls difficult to tap.
- Use the same typography scale across headings, body, captions and metadata.

## Screen coverage

The common tokens and helpers are applied to:

- Home / Accounts / Pages, account and page cards, search, bottom action and navigation drawer.
- Group selection, Safe Area / Servers / Disabled and account status surfaces.
- Settings, name lists, Google Drive backup and restore, update actions and app information.
- Account Check and repair/remove actions.
- Authenticator summary, per-account sections, code cards and editor dialogs.
- Onboarding, splash and loading surfaces.
- Order Page form, page checklist, window-count and speed controls, running dock, floating windows and run report.
- Order History, details, restart/resume, confirmations and exported report styling.
- Floating window management panel, phone frame, no-internet overlay and common dialogs.

Facebook and other third-party web page content remains the website's own content; only Android Farming's surrounding chrome is styled.

## Responsive rules

- Phone portrait uses the available width with a consistent content inset.
- Phone landscape keeps the phone frame compact and centered.
- Landscape run workspace uses the full canvas and adapts columns to available width.
- Cards and forms may reflow to a vertical stack on narrow screens; avoid fixed widths that create horizontal clipping.
- Scrolling content must remain reachable and primary actions must not be hidden behind fixed footers or the keyboard.
- Use the same visual language in light and dark themes.

## Protected behavior

This design update must not alter:

- Account records, encrypted credentials, login sessions or page associations.
- Auto Clicker scripts, click timing, follow/unfollow rules or safety limits.
- Order queue state, progress tracking, retry behavior, restart/resume logic or duplicate prevention.
- WebView profiles, cookies, navigation, JavaScript bridges or floating-window ownership.
- Backup/restore data format, update verification or release signing.

## Validation checklist

- Build Debug and Release variants with GitHub Actions.
- Open each major screen in light and dark themes.
- Check phone portrait, phone landscape and Computer landscape.
- Check account and page cards, group picker, Settings, Backup/Restore, Account Check, Authenticator, New Order, History and dialogs.
- Verify numeric fields, buttons, labels and scrolling remain usable with larger system font settings.
- Run an actual Android device test for window opening, stop/resume, Auto Clicker and order completion before treating the release as fully device-verified.
