package app.androidfarming;

import app.androidfarming.notifications.WhatsAppNotify;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.Dialog;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Order Page form and Order History (logo menu). Paste one Facebook page link, choose how
 * many windows to open and press Start. The service is the fixed Bangladeshi Followers service.
 */
final class OrderPanelView extends ScrollView {
    private static final int MAX_HISTORY = 5;
    /** How many history cards have already glided in, so a refresh does not replay the animation. */
    private int historyAnimated;
    /** How many history cards are shown now; "Show more" raises it by MAX_HISTORY. */
    private int historyLimit = MAX_HISTORY;
    private static final String SERVICE_NAME = "Bangladeshi Facebook Followers";

    /** Chooses a run: how many pages to open and how many at the same time. */
    private interface RunAction {
        void run(List<Account> chosen, int atOnce);
    }

    private final Activity host;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final LinearLayout content;

    /** How many pages the run sheet (Restart, Remove followers) opens at the same time. */
    private int ownAtOnce = 1;

    private final boolean historyMode;
    private EditText linksField;
    private TextView linkNote;
    private TextView pagesSummary;
    private EditText windowCount;
    private EditText sourceCountField;
    private TextView windowNote;
    private boolean updatingCountFields;
    private TextView placeBtn;
    private int windows;
    private int available = -1;
    private boolean chosenByUser;
    private LinearLayout historyList;
    private TextView historyEmpty;
    private TextView historySummary;
    private EditText historySearch;

    /**
     * history = false: the responsive Order Page form (link, windows, Start).
     * history = true: the order history opened from the logo menu.
     */
    OrderPanelView(Activity host, boolean history) {
        super(host);
        this.host = host;
        this.historyMode = history;
        setBackgroundColor(Ui.color(host, R.color.bg));
        setVerticalScrollBarEnabled(false);
        setFillViewport(true);

        content = new LinearLayout(host);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(host, 8.0f);
        content.setPadding(pad, pad, pad, pad);
        addView(content, new ScrollView.LayoutParams(-1, -2));

        if (history) {
            content.addView(buildHistoryPane(), lp(-1, -2, 0, 0, 0, 0));
        } else {
            content.addView(buildOrderPane(), lp(-1, -2, 0, 0, 0, 0));
            refresh();
        }
    }

    /** Called when the screen comes back: reloads the page count or the history. */
    void activate() {
        if (historyMode) {
            renderHistory();
        } else {
            refresh();
        }
    }

    // ---------- order form ----------

    private LinearLayout buildOrderPane() {
        LinearLayout pane = new LinearLayout(host);
        // Portrait uses stacked cards. The same form remains side-by-side inside the landscape run workspace.
        boolean landscape = Ui.isLandscape(host);
        pane.setOrientation(landscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        pane.setBaselineAligned(false);

        // 1. The link.
        LinearLayout linkCard = stepCard("1", "Paste the page link");
        linksField = field("https://www.facebook.com/...");
        linksField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        linksField.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        linksField.addTextChangedListener(watcher(this::refresh));
        linksField.setOnEditorActionListener((v, action, event) -> {
            hideKeyboard();
            return true;
        });
        linkCard.addView(linksField, lp(-1, -2, 0, 0, 0, 8));
        TextView paste = Ui.tonalButton(host, "Paste link");
        paste.setOnClickListener(v -> {
            pasteFromClipboard();
            hideKeyboard();
        });
        linkCard.addView(paste, lp(-1, -2, 0, 0, 0, 8));
        linkNote = Ui.text(host, "", 12.0f, R.color.muted, false);
        linkCard.addView(linkNote, lp(-1, -2, 0, 0, 0, 0));
        LinearLayout.LayoutParams left = landscape
                ? new LinearLayout.LayoutParams(0, -1, 1.0f)
                : new LinearLayout.LayoutParams(-1, -2);
        if (landscape) {
            left.rightMargin = Ui.dp(host, 10.0f);
        } else {
            left.bottomMargin = Ui.dp(host, 8.0f);
        }
        pane.addView(linkCard, left);

        // 2. The windows: how many pages can work, then how many windows to open.
        LinearLayout windowCard = stepCard("2", "How many windows to open?");
        pagesSummary = Ui.text(host, "", 14.0f, R.color.primary_text, true);
        pagesSummary.setBackground(Ui.shape(Ui.color(host, R.color.primary_soft), Ui.dp(host, 10.0f)));
        pagesSummary.setPadding(Ui.dp(host, 10.0f), Ui.dp(host, 6.0f), Ui.dp(host, 10.0f), Ui.dp(host, 6.0f));
        windowCard.addView(pagesSummary, lp(-1, -2, 0, 0, 0, 8));

        LinearLayout counts = new LinearLayout(host);
        counts.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout pageCountBox = new LinearLayout(host);
        pageCountBox.setOrientation(LinearLayout.VERTICAL);
        pageCountBox.addView(CardUi.label(host, "Source pages", 12.0f, R.color.muted, true), lp(-1, -2, 0, 0, 0, 4));
        sourceCountField = numberField("1");
        sourceCountField.setHint("Pages");
        pageCountBox.addView(sourceCountField, lp(-1, -2, 0, 0, 8, 0));
        counts.addView(pageCountBox, new LinearLayout.LayoutParams(0, -2, 1.0f));
        LinearLayout windowCountBox = new LinearLayout(host);
        windowCountBox.setOrientation(LinearLayout.VERTICAL);
        windowCountBox.addView(CardUi.label(host, "Windows at once", 12.0f, R.color.muted, true), lp(-1, -2, 0, 0, 0, 4));
        windowCount = numberField("1");
        windowCount.setHint("Windows");
        windowCountBox.addView(windowCount, lp(-1, -2, 8, 0, 0, 0));
        counts.addView(windowCountBox, new LinearLayout.LayoutParams(0, -2, 1.0f));
        windowCard.addView(counts, lp(-1, -2, 0, 0, 0, 6));
        sourceCountField.addTextChangedListener(watcher(this::updateCountUi));
        windowCount.addTextChangedListener(watcher(this::updateCountUi));

        windowNote = Ui.text(host, "", 12.0f, R.color.muted, false);
        windowCard.addView(windowNote, lp(-1, -2, 0, 0, 0, 0));
        LinearLayout.LayoutParams windowParams = landscape
                ? new LinearLayout.LayoutParams(0, -1, 1.0f)
                : new LinearLayout.LayoutParams(-1, -2);
        pane.addView(windowCard, windowParams);

        // Start sits under the form, outside the scroll, so it is on screen on every phone.
        placeBtn = Ui.primaryButton(host, "Start", R.color.primary);
        placeBtn.setMinHeight(Ui.dp(host, 48.0f));
        placeBtn.setOnClickListener(v -> startOwnWork());
        return pane;
    }

    /** The New order screen places this under the form. */
    View startButton() {
        return placeBtn;
    }

    private void hideKeyboard() {
        InputMethodManager keyboard = (InputMethodManager) host.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (keyboard != null) {
            keyboard.hideSoftInputFromWindow(linksField.getWindowToken(), 0);
        }
    }

    private LinearLayout stepCard(String number, String title) {
        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.card(host, 16.0f));
        int pad = Ui.dp(host, 8.0f);
        card.setPadding(pad, pad, pad, pad);
        card.addView(fieldLabel(number + ". " + title), lp(-1, -2, 0, 0, 0, 8));
        return card;
    }

    /** A small heading; a leading number gets a badge, plain text stays a label. */
    private View fieldLabel(String text) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(\\d+)\\.\\s+(.*)$").matcher(text);
        if (!m.matches()) {
            return Ui.text(host, text, 14.0f, R.color.text, true);
        }
        LinearLayout row = new LinearLayout(host);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView badge = Ui.text(host, m.group(1), 12.0f, R.color.on_primary, true);
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(Ui.shape(Ui.color(host, R.color.primary), Ui.dp(host, 11.0f)));
        row.addView(badge, new LinearLayout.LayoutParams(Ui.dp(host, 22.0f), Ui.dp(host, 22.0f)));
        TextView name = Ui.text(host, m.group(2), 14.0f, R.color.text, true);
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(-2, -2);
        nameLp.leftMargin = Ui.dp(host, 10.0f);
        row.addView(name, nameLp);
        return row;
    }

    private LinearLayout buildHistoryPane() {
        LinearLayout pane = new LinearLayout(host);
        pane.setOrientation(LinearLayout.VERTICAL);
        pane.setBackground(Ui.card(host, 16.0f));
        int panelPad = Ui.dp(host, 12.0f);
        pane.setPadding(panelPad, panelPad, panelPad, panelPad);

        TextView historyTitle = CardUi.label(host, "Order history", 20.0f, R.color.text, true);
        pane.addView(historyTitle, lp(-1, -2, 0, 0, 0, 4));
        pane.addView(CardUi.label(host, "Track running, completed and stopped orders.", 12.0f, R.color.muted, false), lp(-1, -2, 0, 0, 0, 12));
        LinearLayout bar = new LinearLayout(host);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        historySearch = field("Search order id, title or link");
        historySearch.addTextChangedListener(watcher(this::renderHistory));
        bar.addView(historySearch, new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView export = Ui.textButton(host, "Export", R.color.primary);
        export.setOnClickListener(v -> exportHistory());
        bar.addView(export, lp(-2, -2, 10, 0, 0, 0));
        pane.addView(bar, lp(-1, -2, 0, 0, 0, 8));
        historySummary = CardUi.label(host, "", 12.0f, R.color.muted, false);
        pane.addView(historySummary, lp(-1, -2, 2, 0, 0, 10));

        historyList = new LinearLayout(host);
        historyList.setOrientation(LinearLayout.VERTICAL);
        pane.addView(historyList, lp(-1, -2, 0, 0, 0, 0));
        historyEmpty = CardUi.label(host, "No runs yet.", 14.0f, R.color.muted, false);
        pane.addView(historyEmpty, lp(-1, -2, 0, 12, 0, 0));
        return pane;
    }

    // ---------- form state ----------

    /** True only when the field holds exactly one http(s) link, with no second token. */
    private static boolean singleLink(String raw) {
        String t = raw == null ? "" : raw.trim();
        while (t.endsWith(",")) {
            t = t.substring(0, t.length() - 1).trim();
        }
        if (t.isEmpty()) {
            return false;
        }
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (Character.isWhitespace(c) || c == ',') {
                return false;
            }
        }
        return linkValid(t);
    }

    private void refresh() {
        if (linksField == null) {
            return;
        }
        String raw = linksField.getText().toString().trim();
        boolean valid = singleLink(raw);
        String url = valid ? parseLinks(raw).get(0) : null;
        String existing = url == null ? null : existingLinkId(url);
        available = runPool(existing).size();
        int done = existing == null ? 0 : OpenedStore.opened(host, existing).size();
        pagesSummary.setText(available == 0
                ? "No page is ready to work"
                : available + (available == 1 ? " page is" : " pages are") + " ready to work");
        linkNote.setText(raw.isEmpty() ? "One Facebook page link per order."
                : !valid ? "Paste one link that starts with http:// or https://"
                : done > 0 ? done + " page(s) already done for this link. They will not open again."
                : "Link looks good.");
        linkNote.setTextColor(Ui.color(host, !raw.isEmpty() && !valid ? R.color.danger : R.color.muted));
        if (!chosenByUser) {
            sourcePages = available;
            windows = Math.min(Math.min(6, available), simultaneousLimit());
        } else {
            sourcePages = Math.min(sourcePages, available);
            windows = Math.min(windows, sourcePages);
        }
        updatingCountFields = true;
        sourceCountField.setText(String.valueOf(sourcePages));
        windowCount.setText(String.valueOf(windows));
        updatingCountFields = false;
        updateCountUi();
    }

    private int sourcePages;

    /** Validates both numeric limits without silently increasing either user-selected value. */
    private void updateCountUi() {
        if (updatingCountFields || sourceCountField == null || windowCount == null || placeBtn == null) {
            return;
        }
        int pageValue = intOf(sourceCountField, -1);
        int windowValue = intOf(windowCount, -1);
        boolean pageValid = pageValue >= 1 && pageValue <= available;
        boolean windowValid = windowValue >= 1 && windowValue <= pageValue;
        int maxSupportedWindows = simultaneousLimit();
        int recommendedWindows = Popups.capacity(host);
        boolean withinDeviceLimit = windowValue >= 1 && windowValue <= maxSupportedWindows;
        boolean validLink = singleLink(linksField.getText().toString());
        boolean ready = validLink && pageValid && windowValid && withinDeviceLimit;
        if (pageValid) sourcePages = pageValue;
        if (windowValid) windows = windowValue;
        windowNote.setText(!pageValid
                ? "Enter 1 to " + available + " source pages."
                : !windowValid
                ? "Enter 1 to " + pageValue + " windows."
                : !withinDeviceLimit
                ? "Enter 1 to " + maxSupportedWindows + " windows."
                : windowValue > recommendedWindows
                ? windowValue + " windows will open as requested. Estimated comfortable limit: "
                        + recommendedWindows + "; heavy pages may slow the phone."
                : windowValue + (windowValue == 1 ? " window will open at once." : " windows will open at once."));
        placeBtn.setEnabled(ready);
        placeBtn.setAlpha(ready ? 1.0f : 0.5f);
        placeBtn.setText(ready ? "\u25B6  Start " + pageValue + " pages / " + windowValue + " windows" : "Start");
        if (ready) chosenByUser = true;
    }

    /** Hard application limit: the selected number is honoured; RAM capacity is shown as a warning only. */
    private int simultaneousLimit() {
        return DesktopActivity.MAX_RUN_WINDOWS;
    }

    private void pasteFromClipboard() {
        android.content.ClipboardManager cm = (android.content.ClipboardManager) host.getSystemService(host.CLIPBOARD_SERVICE);
        if (cm == null || cm.getPrimaryClip() == null || cm.getPrimaryClip().getItemCount() == 0) {
            Toast.makeText(host, "Clipboard is empty.", Toast.LENGTH_SHORT).show();
            return;
        }
        CharSequence text = cm.getPrimaryClip().getItemAt(0).getText();
        if (text == null) {
            Toast.makeText(host, "Nothing to paste.", Toast.LENGTH_SHORT).show();
            return;
        }
        String s = text.toString().trim();
        if (s.isEmpty()) {
            Toast.makeText(host, "Clipboard is empty.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!s.startsWith("http://") && !s.startsWith("https://")) {
            Toast.makeText(host, "Paste a valid http/https link.", Toast.LENGTH_SHORT).show();
            return;
        }
        linksField.setText(s);
    }

    /** The pages a run can open now: signed in and not already used up by this link. */
    private List<Account> runPool(String existingLinkId) {
        List<Account> source = existingLinkId == null ? ownAccounts() : OpenedStore.pending(host, existingLinkId);
        List<Account> all = AccountStore.get(host).all();
        List<Account> out = new ArrayList<>();
        for (Account a : source) {
            // Count only pages that DesktopActivity can actually start; Repair/disabled pages must
            // not inflate the displayed available count or leave empty window frames.
            if (a.plat() == Platform.FACEBOOK && a.signedIn() && !a.flagged
                    && !AccountStore.lockedOut(all, a) && !MainActivity.pageUnderDisabled(all, a)
                    && !out.contains(a)) {
                out.add(a);
            }
        }
        return out;
    }

    /** The Facebook pages the run can open: the pages of each personal profile, plus pages with no profile. */
    private List<Account> ownAccounts() {
        return OwnPages.list(host);
    }

    private WorkPlaceStore.WorkPlace currentPlace() {
        WorkPlaceStore.WorkPlace p = WorkPlaceStore.find(host, WorkPlaceStore.currentId(host));
        if (p == null) {
            p = WorkPlaceStore.all(host).get(0);
        }
        return p;
    }

    // ---------- start ----------

    /** Start: the first ready pages open in windows by themselves. */
    private void startOwnWork() {
        List<String> links = parseLinks(linksField.getText().toString());
        if (links.size() != 1) {
            Toast.makeText(host, "Paste one page link first.", Toast.LENGTH_SHORT).show();
            return;
        }
        final String url = links.get(0);
        final String safe = Links.safe(url);
        if (safe == null) {
            Ui.toast(host, R.string.link_unsafe);
            return;
        }
        String existing = existingLinkId(url);
        List<Account> pool = runPool(existing);
        if (pool.isEmpty()) {
            Toast.makeText(host, existing == null
                    ? "No signed-in page to run. Check the accounts first."
                    : "Every page is already opened for this link.", Toast.LENGTH_SHORT).show();
            return;
        }
        int pageCount = intOf(sourceCountField, -1);
        int windowCountValue = intOf(windowCount, -1);
        if (pageCount < 1 || pageCount > pool.size() || windowCountValue < 1 || windowCountValue > pageCount) {
            Toast.makeText(host, "Check the source-page and window counts.", Toast.LENGTH_SHORT).show();
            return;
        }
        // Recheck the real app/slot limit at launch. Live RAM is a warning, not a silent lower cap.
        int maxSupported = Math.min(simultaneousLimit(), pageCount);
        if (windowCountValue > maxSupported) {
            Toast.makeText(host, "Choose 1 to " + maxSupported + " windows for the selected pages.",
                    Toast.LENGTH_LONG).show();
            updateCountUi();
            return;
        }
        runOwn(url, safe, new ArrayList<>(pool.subList(0, pageCount)), windowCountValue,
                SERVICE_NAME, null, null);
    }

    /** Saves the link to the current Work Place, then starts the chosen pages. */
    private void runOwn(String url, String safe, List<Account> chosen, int atOnce, String title, String batch, String whatsapp) {
        WorkPlaceStore.WorkPlace place = currentPlace();
        int saved = LinkStore.get(host).add(host, null, url, place.id);
        if (saved == LinkStore.FULL) {
            showText("This link list is full. Try again later.");
            return;
        }
        if (saved == 0) {
            showText("Could not save the link. Try again.");
            return;
        }
        SavedLink link = null;
        for (SavedLink x : LinkStore.get(host).all()) {
            if (place.id.equals(x.workPlace) && url.equals(x.url)) {
                link = x;
                break;
            }
        }
        if (link == null) {
            showText("Could not save the link. Try again.");
            return;
        }
        linksField.setText("");
        chosenByUser = false;
        startLinkRun(link.id, title != null ? title : link.display(), safe, chosen, atOnce, batch, whatsapp, false);
    }

    /** Starts a run of the chosen pages for a link. Used by Start and by Restart. */
    private void startLinkRun(String linkId, String title, String url, List<Account> chosen, int atOnce, String batch, String whatsapp, boolean resume) {
        Prefs.setLinkHeld(host, linkId, false);
        Prefs.setStoppedIds(host, linkId, new java.util.HashSet<String>());
        // A batch carries its own window count in the run (atOnce); the saved float setting is left as it is.
        if (batch == null) {
            Prefs.setFloatMax(host, atOnce);
        }
        host.getSharedPreferences("target_run", 0).edit()
                .putInt("start_" + linkId, 1)
                .putInt("count_" + linkId, chosen.size())
                .putLong("last_" + linkId, System.currentTimeMillis())
                .commit();
        // Inside the desktop the pages open as windows there; otherwise the old floating windows are used.
        // Every run opens its pages in the app's own windows: upright in normal mode, sideways in landscape.
        List<String> ids = new ArrayList<>();
        for (Account a : chosen) {
            if (a.signedIn()) {
                ids.add(a.id);
            }
        }
        if (ids.isEmpty()) {
            Ui.toast(host, R.string.popup_signin_first);
            return;
        }
        // The run's record: its pages, and what the link's earlier runs already opened.
        for (RunStore.Run old : RunStore.all(host)) {
            if (linkId.equals(old.linkId)) {
                OpenedStore.add(host, linkId, old.opened);
            }
        }
        RunStore.start(host, linkId, title == null ? url : title, url, null, ids, chosen.size() - ids.size(), atOnce, batch);
        int[] run = new int[] {chosen.size()};
        String finalTitle = title == null ? url : title;
        String wa = whatsapp == null || whatsapp.length() == 0 ? null : whatsapp;
        // No message is sent here: the WhatsApp button in History lets the user send it themselves,
        // whenever they choose to, with the order id already filled in.
        OrderHistory.Entry order = resume ? OrderHistory.resume(host, linkId) : null;
        if (order == null) {
            order = OrderHistory.create(host, linkId, finalTitle, url, wa, run[0]);
        }
        DesktopActivity.launchRun(host, linkId, chosen, url, atOnce);
        String orderTag = order == null ? "" : " (" + order.orderId + ")";
        Toast.makeText(host, host.getString(R.string.ui_run_started, run[0], Math.min(atOnce, run[0])) + orderTag, Toast.LENGTH_SHORT).show();
        refresh();
        ui.postDelayed(this::renderHistory, 800L);
    }

    private String existingLinkId(String url) {
        WorkPlaceStore.WorkPlace place = currentPlace();
        for (SavedLink x : LinkStore.get(host).all()) {
            if (place.id.equals(x.workPlace) && url.equals(x.url)) {
                return x.id;
            }
        }
        return null;
    }

    private View runPanel;

    /**
     * The focused run sheet: one link, a checklist of pages, how many to open at once and the speed.
     * It is a card at the top of the page, so the form and history stay one tap away.
     */
    private void showRunSheet(String heading, String linkLine, List<Account> pool, int initialCount, String stats, RunAction action) {
        closeRunPanel();
        if (pool == null || pool.isEmpty()) {
            Toast.makeText(host, "No pages to run.", Toast.LENGTH_SHORT).show();
            return;
        }
        final List<Account> items = new ArrayList<>(pool);
        final List<Boolean> checked = new ArrayList<>();
        int initial = Math.max(0, Math.min(initialCount, items.size()));
        for (int i = 0; i < items.size(); i++) {
            checked.add(i < initial);
        }

        LinearLayout box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(host, 14.0f);
        box.setPadding(pad, pad, pad, Ui.dp(host, 10.0f));
        box.setBackground(Ui.card(host, 22.0f));

        box.addView(CardUi.label(host, heading, 20.0f, R.color.text, true), lp(-1, -2, 0, 0, 0, 4));
        TextView linkText = CardUi.label(host, linkLine == null ? "" : linkLine, 12.0f, R.color.muted, false);
        linkText.setSingleLine(true);
        linkText.setEllipsize(TextUtils.TruncateAt.END);
        box.addView(linkText, lp(-1, -2, 0, 2, 0, 0));
        box.addView(CardUi.label(host, stats, 13.0f, R.color.text, true), lp(-1, -2, 0, 10, 0, 12));

        LinearLayout pagesHead = new LinearLayout(host);
        pagesHead.setOrientation(LinearLayout.HORIZONTAL);
        pagesHead.setGravity(Gravity.CENTER_VERTICAL);
        pagesHead.addView(CardUi.label(host, "Pages", 13.0f, R.color.muted, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        final TextView selectedLabel = CardUi.label(host, "", 12.0f, R.color.primary_text, true);
        pagesHead.addView(selectedLabel, lp(-2, -2, 0, 0, 0, 0));
        box.addView(pagesHead, lp(-1, -2, 0, 0, 0, 6));

        LinearLayout rows = new LinearLayout(host);
        rows.setOrientation(LinearLayout.VERTICAL);
        List<TextView> marks = new ArrayList<>();
        List<View> rowViews = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            final int idx = i;
            final Account account = items.get(i);
            LinearLayout row = new LinearLayout(host);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(host, 10.0f), Ui.dp(host, 6.0f), Ui.dp(host, 10.0f), Ui.dp(host, 6.0f));
            row.setClickable(true);
            row.setFocusable(true);
            TextView mark = Ui.text(host, "", 16.0f, R.color.on_primary, true);
            mark.setGravity(Gravity.CENTER);
            mark.setMinWidth(Ui.dp(host, 24.0f));
            mark.setMinHeight(Ui.dp(host, 24.0f));
            mark.setBackground(Ui.shape(Ui.color(host, R.color.chip), Ui.dp(host, 12.0f)));
            row.addView(mark, new LinearLayout.LayoutParams(Ui.dp(host, 32.0f), Ui.dp(host, 32.0f)));
            TextView name = CardUi.label(host, pageLabel(account), 14.0f, R.color.text, false);
            name.setMaxLines(2);
            name.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(name, new LinearLayout.LayoutParams(0, -2, 1.0f));
            rows.addView(row, lp(-1, -2, 0, 0, 0, 2));
            marks.add(mark);
            rowViews.add(row);
        }
        ScrollView listScroll = new ScrollView(host);
        listScroll.setVerticalScrollBarEnabled(false);
        listScroll.addView(rows);
        int listMax = Math.min(Ui.dp(host, 360.0f), (int) (host.getResources().getDisplayMetrics().heightPixels * 0.38f));
        listScroll.setLayoutParams(new LinearLayout.LayoutParams(-1, Math.max(120, listMax)));
        box.addView(listScroll, lp(-1, -2, 0, 8, 0, 12));

        box.addView(CardUi.label(host, "Open at once", 13.0f, R.color.muted, true), lp(-1, -2, 0, 0, 0, 6));
        final EditText atOnce = numberField(String.valueOf(Math.max(1, Math.min(ownAtOnce, items.size()))));
        box.addView(atOnce, lp(-1, -2, 0, 0, 0, 6));
        final List<TextView> windowPills = new ArrayList<>();
        LinearLayout windowChoices = new LinearLayout(host);
        windowChoices.setOrientation(LinearLayout.HORIZONTAL);
        int[] suggestions = new int[]{2, 4, 8};
        for (final int suggestion : suggestions) {
            TextView pill = Ui.text(host, String.valueOf(suggestion), 15.0f, R.color.text, true);
            pill.setGravity(Gravity.CENTER);
            pill.setMinHeight(Ui.dp(host, 40.0f));
            pill.setClickable(true);
            windowPills.add(pill);
            LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(0, -2, 1.0f);
            pillLp.rightMargin = Ui.dp(host, 6.0f);
            windowChoices.addView(pill, pillLp);
        }
        box.addView(windowChoices, lp(-1, -2, 0, 4, 0, 12));

        box.addView(CardUi.label(host, "Window opening speed", 13.0f, R.color.muted, true), lp(-1, -2, 0, 0, 0, 6));
        final int[] speed = {Prefs.openSpeed(host)};
        final List<TextView> speedPills = new ArrayList<>();
        LinearLayout speedRow = new LinearLayout(host);
        speedRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int level = 1; level <= 3; level++) {
            TextView pill = Ui.text(host, level + "x", 15.0f, R.color.text, true);
            pill.setGravity(Gravity.CENTER);
            pill.setMinHeight(Ui.dp(host, 44.0f));
            pill.setClickable(true);
            speedPills.add(pill);
            LinearLayout.LayoutParams speedLp = new LinearLayout.LayoutParams(0, -2, 1.0f);
            speedLp.rightMargin = Ui.dp(host, 8.0f);
            speedRow.addView(pill, speedLp);
        }
        box.addView(speedRow, lp(-1, -2, 0, 0, 0, 14));

        final TextView cancel = Ui.tonalButton(host, "Cancel");
        final TextView go = Ui.primaryButton(host, "Start run", R.color.primary);
        cancel.setOnClickListener(v -> closeRunPanel());

        Runnable repaintSelection = () -> {
            int n = 0;
            for (boolean b : checked) {
                if (b) n++;
            }
            selectedLabel.setText(n + " selected");
            go.setEnabled(n > 0);
            go.setAlpha(n > 0 ? 1.0f : 0.5f);
        };
        Runnable repaintWindows = () -> {
            int selected = intOf(atOnce, -1);
            for (TextView pill : windowPills) {
                boolean on = Integer.parseInt(pill.getText().toString()) == selected;
                pill.setBackground(Ui.shape(Ui.color(host, on ? R.color.primary : R.color.chip), Ui.dp(host, 12.0f)));
                pill.setTextColor(Ui.color(host, on ? R.color.on_primary : R.color.text));
            }
        };
        Runnable repaintSpeed = () -> {
            for (int i = 0; i < speedPills.size(); i++) {
                boolean on = i + 1 == speed[0];
                speedPills.get(i).setBackground(Ui.shape(Ui.color(host, on ? R.color.primary : R.color.chip), Ui.dp(host, 12.0f)));
                speedPills.get(i).setTextColor(Ui.color(host, on ? R.color.on_primary : R.color.text));
            }
        };

        for (int i = 0; i < rowViews.size(); i++) {
            final int idx = i;
            rowViews.get(i).setOnClickListener(v -> {
                boolean on = !checked.get(idx);
                checked.set(idx, on);
                marks.get(idx).setText(on ? "\u2713" : "");
                marks.get(idx).setBackground(Ui.shape(Ui.color(host, on ? R.color.primary : R.color.chip), Ui.dp(host, 12.0f)));
                repaintSelection.run();
            });
        }
        for (TextView pill : windowPills) {
            final int value = Integer.parseInt(pill.getText().toString());
            pill.setOnClickListener(v -> {
                atOnce.setText(String.valueOf(value));
                repaintWindows.run();
            });
        }
        for (int i = 0; i < speedPills.size(); i++) {
            final int level = i + 1;
            speedPills.get(i).setOnClickListener(v -> {
                speed[0] = level;
                repaintSpeed.run();
            });
        }
        atOnce.addTextChangedListener(watcher(() -> repaintWindows.run()));

        LinearLayout buttons = new LinearLayout(host);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.addView(cancel, new LinearLayout.LayoutParams(0, -2, 1.0f));
        LinearLayout.LayoutParams goLp = new LinearLayout.LayoutParams(0, -2, 1.0f);
        goLp.leftMargin = Ui.dp(host, 10.0f);
        buttons.addView(go, goLp);
        buttons.setPadding(Ui.dp(host, 12.0f), Ui.dp(host, 6.0f), Ui.dp(host, 12.0f), Ui.dp(host, 2.0f));
        box.addView(buttons, lp(-1, -2, 0, 14, 0, 0));

        go.setOnClickListener(v -> {
            int n = 0;
            for (boolean b : checked) {
                if (b) n++;
            }
            if (n == 0) return;
            List<Account> chosen = new ArrayList<>();
            for (int i = 0; i < items.size(); i++) {
                if (checked.get(i)) chosen.add(items.get(i));
            }
            int a2 = intOf(atOnce, -1);
            if (a2 < 1) a2 = 1;
            if (a2 > chosen.size()) a2 = chosen.size();
            ownAtOnce = a2;
            Prefs.setOpenSpeed(host, speed[0]);
            closeRunPanel();
            action.run(chosen, a2);
        });

        runPanel = box;
        content.addView(box, 0, lp(-1, -2, 0, 0, 0, 14));
        repaintSelection.run();
        repaintWindows.run();
        repaintSpeed.run();
        smoothScrollTo(0, 0);
    }

    /** Takes the run form off the screen (after Start, Cancel, or before a new one opens). */
    private void closeRunPanel() {
        if (runPanel != null) {
            content.removeView(runPanel);
            runPanel = null;
        }
    }

    /** The page totals shown above the run inputs. linkId is null for a new link. */
    private String pageStats(String linkId) {
        List<Account> all = ownAccounts();
        String total = "Total pages: " + all.size();
        int limited = OwnPages.limitedPageCount(host);
        if (limited > 0) {
            total += "   ·   skipped (limited accounts): " + limited;
        }
        if (linkId == null) {
            return total + "   ·   signed in: " + OwnPages.signedInCount(all);
        }
        return total + "   ·   already opened: " + OpenedStore.opened(host, linkId).size()
                + "   ·   left: " + OpenedStore.pending(host, linkId).size();
    }

    // ---------- run history and run details ----------

    private void renderHistory() {
        if (historyList == null) {
            return;
        }
        historyList.removeAllViews();
        List<RunStore.Run> runs = RunStore.all(host);
        List<Account> pages = OwnPages.listAll(host);
        List<OrderHistory.Entry> orders = OrderHistory.all(host);
        Set<String> matched = new HashSet<>();
        List<Object[]> items = new ArrayList<>();
        for (RunStore.Run r : runs) {
            if (RunStore.isUnfollow(r)) {
                continue; // Remove followers runs run in the floating windows, not as history cards
            }
            // The order record created at the same moment as this run: gives it its AF- order id.
            OrderHistory.Entry match = null;
            for (OrderHistory.Entry e : orders) {
                if (e.linkId.equals(r.linkId) && Math.abs(e.startedAt - r.started) < 5000L) {
                    match = e;
                    break;
                }
            }
            if (match != null) {
                matched.add(match.orderId);
            }
            items.add(new Object[]{r.started, runCard(r, runs, pages, match),
                    searchText(match == null ? null : match.orderId, r.title, r.url)});
        }
        // Orders whose run is no longer in RunStore (replaced by a later run, or its queue was trimmed)
        // still show here: the order record is permanent, so a finished order never disappears.
        for (OrderHistory.Entry e : orders) {
            if (!matched.contains(e.orderId)) {
                items.add(new Object[]{e.startedAt, orderCard(e), searchText(e.orderId, e.title, e.url)});
            }
        }
        java.util.Collections.sort(items, (x, y) -> Long.compare((Long) y[0], (Long) x[0]));
        String query = historySearch == null ? "" : historySearch.getText().toString().trim().toLowerCase(Locale.ROOT);
        int shown = 0;
        int matches = 0;
        for (Object[] item : items) {
            if (!query.isEmpty() && !((String) item[2]).contains(query)) {
                continue;
            }
            matches++;
            if (shown >= historyLimit) {
                continue;
            }
            shown++;
            View card = (View) item[1];
            historyList.addView(card, lp(-1, -2, 0, 0, 0, 10));
        }
        historyAnimated = Math.max(historyAnimated, shown);
        // Nothing is hidden silently: older orders stay one tap away.
        if (matches > shown) {
            TextView more = Ui.textButton(host, "Load more (" + (matches - shown) + " older)", R.color.primary);
            more.setGravity(Gravity.CENTER);
            more.setOnClickListener(v -> {
                historyLimit += MAX_HISTORY;
                renderHistory();
            });
            historyList.addView(more, lp(-1, -2, 0, 4, 0, 10));
        }
        historyEmpty.setText(query.isEmpty() ? "No runs yet." : "No order matches your search.");
        historyEmpty.setVisibility(shown == 0 ? VISIBLE : GONE);
        if (historySummary != null) {
            int totalOpened = 0;
            for (OrderHistory.Entry e : orders) {
                totalOpened += e.opened;
            }
            historySummary.setText(query.isEmpty()
                    ? orders.size() + " orders  \u00b7  " + totalOpened + " pages opened in total"
                    : matches + " of " + items.size() + " shown");
        }
        }

    private static String searchText(String orderId, String title, String url) {
        return ((orderId == null ? "" : orderId) + " " + (title == null ? "" : title) + " " + (url == null ? "" : url))
                .toLowerCase(Locale.ROOT);
    }

    /** Export: asks for PDF or Excel, saves the file in Downloads and offers to open or share it. */
    private void exportHistory() {
        try {
            HistoryExport.choose(host);
        } catch (Throwable th) {
            Toast.makeText(host, "Could not export the history.", Toast.LENGTH_SHORT).show();
        }
    }

    /** A chip showing the order id, or nothing when the order could not be matched. */
    private View orderIdChip(String orderId) {
        TextView chip = Ui.text(host, orderId, 11.0f, R.color.primary_text, true);
        chip.setLetterSpacing(0.02f);
        int h = Ui.dp(host, 8.0f);
        chip.setPadding(h, Ui.dp(host, 2.0f), h, Ui.dp(host, 2.0f));
        chip.setBackground(Ui.shape(Ui.color(host, R.color.primary_soft), Ui.dp(host, 8.0f)));
        return chip;
    }

    /** A live run in history: link, order id, progress and state. Tap for details; Restart when pages are left. */
    private View runCard(final RunStore.Run r, List<RunStore.Run> runs, List<Account> pages, OrderHistory.Entry order) {
        boolean done = r.waiting() == 0;
        boolean held = Prefs.isLinkHeld(host, r.linkId);
        java.util.Set<String> openedIds = OpenedStore.opened(host, r.linkId, runs);
        // Pages this link has opened so far (all its runs), and what this order still has to open.
        int opened = openedIds.size();
        int left = r.waiting();
        int target = opened + left;
        // Pages of the list that this link has not opened yet: the ones "Open more" can take.
        int available = OpenedStore.pending(r.linkId, openedIds, pages).size();
        if (order != null) available = Math.min(available, Math.max(0, order.total - opened));
        String when = new SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(new Date(r.started));

        LinearLayout actions = new LinearLayout(host);
        actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        if (order != null && WhatsAppNotify.has(order.whatsapp)) {
            actions.addView(whatsappButton(order, r.title, done, opened), lp(-2, -2, 0, 0, 16, 0));
        }
        if (available > 0 && !held && r.notified) {
            // Restart takes every page this link has not followed yet, the skipped ones included.
            TextView more = Ui.textButton(host, "Restart (" + available + ")", R.color.primary);
            more.setOnClickListener(v -> showRestartDialog(r));
            actions.addView(more, lp(-2, -2, 0, 0, 16, 0));
        }
        if (opened > 0) {
            TextView unfollow = Ui.textButton(host, "Remove followers", R.color.primary);
            unfollow.setOnClickListener(v -> removeFollowers(r, openedIds));
            actions.addView(unfollow, lp(-2, -2, 0, 0, 16, 0));
        }
        TextView details = Ui.textButton(host, "Details", R.color.primary);
        details.setOnClickListener(v -> showRunDetails(r));
        actions.addView(details);

        // A run that was finished with pages left is "Stopped"; one still going is "Running".
        int kind = held ? STATUS_HELD : done ? STATUS_DONE : r.notified ? STATUS_STOPPED : STATUS_RUNNING;
        StringBuilder line = new StringBuilder();
        if (left > 0) {
            line.append(left).append(" left  \u00b7  ");
        }
        if (available > 0) {
            line.append(available).append(" available  \u00b7  ");
        }
        line.append(when);
        View card = historyCard(order == null ? null : order.orderId, r.title == null ? "Own service" : r.title,
                kind, opened, target, line.toString(), actions);
        card.setOnClickListener(v -> showRunDetails(r));
        return card;
    }

    private static final int STATUS_RUNNING = 0;
    private static final int STATUS_HELD = 1;
    private static final int STATUS_DONE = 2;
    private static final int STATUS_STOPPED = 3;

    /**
     * One simple card for every order, live or past: order id and title on top, a coloured status pill, a
     * progress bar with "opened of total", one quiet line with the time, and the actions at the bottom.
     */
    private View historyCard(String orderId, String title, int kind, int opened, int total, String line, View actions) {
        int accent;
        int soft;
        String status;
        switch (kind) {
            case STATUS_HELD:
                accent = R.color.warn;
                soft = R.color.warn_soft;
                status = "Waiting";
                break;
            case STATUS_DONE:
                accent = R.color.success;
                soft = R.color.success_soft;
                status = "Completed";
                break;
            case STATUS_STOPPED:
                accent = R.color.muted;
                soft = R.color.chip;
                status = "Stopped";
                break;
            default:
                accent = R.color.primary;
                soft = R.color.primary_soft;
                status = "Running";
                break;
        }
        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.card(host, 16.0f));
        int padX = Ui.dp(host, 12.0f);
        int padY = Ui.dp(host, 10.0f);
        card.setPadding(padX, padY, padX, padY);

        LinearLayout head = new LinearLayout(host);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        if (orderId != null) {
            head.addView(orderIdChip(orderId), lp(-2, -2, 0, 0, 8, 0));
        }
        TextView titleText = CardUi.label(host, title == null || title.length() == 0 ? "Own service" : title,
                15.0f, R.color.text, true);
        titleText.setSingleLine(true);
        titleText.setEllipsize(TextUtils.TruncateAt.END);
        head.addView(titleText, new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView pill = CardUi.label(host, status, 12.0f, accent, true);
        pill.setBackground(Ui.shape(Ui.color(host, soft), Ui.dp(host, 10.0f)));
        pill.setPadding(Ui.dp(host, 10.0f), Ui.dp(host, 3.0f), Ui.dp(host, 10.0f), Ui.dp(host, 3.0f));
        head.addView(pill, lp(-2, -2, 8, 0, 0, 0));
        card.addView(head);

        int shown = Math.max(total, opened);
        int percent = shown <= 0 ? 0 : Math.round(100f * opened / shown);
        TextView count = CardUi.label(host, opened + " of " + shown + " pages opened  \u00b7  " + percent + "%",
                13.0f, R.color.text, false);
        card.addView(count, lp(-1, -2, 0, 12, 0, 0));

        LinearLayout track = new LinearLayout(host);
        track.setBackground(Ui.shape(Ui.color(host, R.color.chip), Ui.dp(host, 3.0f)));
        float fraction = shown <= 0 ? 0f : Math.min(1f, opened / (float) shown);
        View fill = new View(host);
        fill.setBackground(Ui.shape(Ui.color(host, kind == STATUS_STOPPED ? R.color.outline_strong : accent), Ui.dp(host, 3.0f)));
        track.addView(fill, new LinearLayout.LayoutParams(0, -1, Math.max(0.0001f, fraction)));
        track.addView(new View(host), new LinearLayout.LayoutParams(0, -1, Math.max(0.0001f, 1f - fraction)));
        card.addView(track, lp(-1, Ui.dp(host, 6.0f), 0, 6, 0, 0));

        card.addView(CardUi.label(host, line, 12.0f, R.color.muted, false), lp(-1, -2, 0, 8, 0, 0));
        if (actions != null) {
            card.addView(Ui.divider(host), lp(-1, Math.max(1, Ui.dp(host, 1.0f)), 0, 10, 0, 0));
            card.addView(actions, lp(-1, -2, 0, 0, 0, 0));
            card.setPadding(padX, padY, padX, Ui.dp(host, 2.0f));
        }
        return card;
    }

    /** Opens WhatsApp with the order's update message, prefilled; the user sends it themselves. */
    private View whatsappButton(final OrderHistory.Entry order, String title, boolean finished, int opened) {
        TextView button = Ui.textButton(host, "WhatsApp", R.color.success);
        button.setOnClickListener(v -> {
            String message = finished
                    ? "Hi, your order " + order.orderId + " (" + safeTitle(title) + ") is complete. " + opened + " delivered."
                    : "Hi, your order " + order.orderId + " (" + safeTitle(title) + ") has started.";
            WhatsAppNotify.open(host, order.whatsapp, message);
        });
        return button;
    }

    private static String safeTitle(String title) {
        return title == null || title.length() == 0 ? "your order" : title;
    }

    /**
     * A permanent order record whose live run is gone (completed long ago, or replaced). Read-only:
     * shows what the order was and how it ended, so it never silently disappears from History.
     */
    private View orderCard(final OrderHistory.Entry e) {
        String when = new SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(new Date(e.startedAt));
        String line = when;
        if (e.failed > 0) {
            line = e.failed + " skipped  \u00b7  " + line;
        }
        if (e.finished() && e.finishedAt > e.startedAt) {
            long mins = Math.max(1L, (e.finishedAt - e.startedAt) / 60000L);
            line += "  \u00b7  took " + (mins >= 60 ? (mins / 60) + " h " + (mins % 60) + " min" : mins + " min");
        }
        LinearLayout actions = null;
        if (WhatsAppNotify.has(e.whatsapp)) {
            actions = new LinearLayout(host);
            actions.setGravity(Gravity.END);
            actions.addView(whatsappButton(e, e.title, e.finished(), e.opened), lp(-2, -2, 0, 0, 16, 0));
        }
        if (actions == null) {
            actions = new LinearLayout(host);
            actions.setGravity(Gravity.END);
        }
        TextView more = Ui.textButton(host, "Details", R.color.primary);
        more.setOnClickListener(v -> showOrderDetails(e));
        actions.addView(more);
        View card = historyCard(e.orderId, e.title, e.finished() ? STATUS_DONE : STATUS_STOPPED, e.opened, e.total, line, actions);
        card.setOnClickListener(v -> showOrderDetails(e));
        return card;
    }

    /** Details of a run: which pages are already opened, how many are left, and a Restart. */
    /** The permanent order record created together with this run, or null for an older run. */
    private OrderHistory.Entry orderFor(RunStore.Run r) {
        for (OrderHistory.Entry e : OrderHistory.all(host)) {
            if (e.linkId != null && e.linkId.equals(r.linkId) && Math.abs(e.startedAt - r.started) < 5000L) {
                return e;
            }
        }
        return null;
    }

    private void showRunDetails(final RunStore.Run r) {
        OrderHistory.Entry order = orderFor(r);
        java.util.Set<String> openedIds = OpenedStore.opened(host, r.linkId);
        List<Account> left = OpenedStore.pending(host, r.linkId);
        boolean done = r.waiting() == 0;
        boolean held = Prefs.isLinkHeld(host, r.linkId);
        int kind = held ? STATUS_HELD : done ? STATUS_DONE : STATUS_RUNNING;
        long finishedAt = order != null && order.finished() ? order.finishedAt : 0L;
        showDetails(r, order == null ? null : order.orderId, r.title, r.url, kind, openedIds, left.size(),
                r.skipped, r.started, finishedAt, order == null ? null : order.whatsapp, r.atOnce);
    }

    /** Read-only details of a permanent order whose live run is gone. */
    private void showOrderDetails(OrderHistory.Entry e) {
        showDetails(null, e.orderId, e.title, e.url, e.finished() ? STATUS_DONE : STATUS_STOPPED,
                null, Math.max(0, e.total - e.opened), e.failed, e.startedAt, e.finishedAt, e.whatsapp, 0, e.opened);
    }

    private void showDetails(RunStore.Run r, String orderId, String title, String url, int kind,
                             java.util.Set<String> openedIds, int left, int skipped, long startedAt, long finishedAt,
                             String whatsapp, int atOnce) {
        showDetails(r, orderId, title, url, kind, openedIds, left, skipped, startedAt, finishedAt, whatsapp, atOnce,
                openedIds == null ? 0 : openedIds.size());
    }

    /** Everything about one order in one tidy screen: order, link, progress, pages and the actions. */
    private void showDetails(final RunStore.Run r, String orderId, String title, final String url, int kind,
                             final java.util.Set<String> openedIds, int left, int skipped, long startedAt,
                             long finishedAt, String whatsapp, int atOnce, int opened) {
        LinearLayout box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(host, 14.0f);
        box.setPadding(pad, pad, pad, Ui.dp(host, 12.0f));

        // Header: order id, title, status
        LinearLayout head = new LinearLayout(host);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        if (orderId != null) {
            head.addView(orderIdChip(orderId), lp(-2, -2, 0, 0, 8, 0));
        }
        TextView titleText = CardUi.label(host, title == null || title.isEmpty() ? "Own service" : title, 18.0f, R.color.text, true);
        titleText.setSingleLine(true);
        titleText.setEllipsize(TextUtils.TruncateAt.END);
        head.addView(titleText, new LinearLayout.LayoutParams(0, -2, 1.0f));
        box.addView(head);
        box.addView(statusPill(kind), lp(-2, -2, 0, 10, 0, 0));

        // Scrolling body
        LinearLayout body = new LinearLayout(host);
        body.setOrientation(LinearLayout.VERTICAL);

        body.addView(sectionTitle("Order"), lp(-1, -2, 0, 16, 0, 6));
        LinearLayout order = detailCard();
        if (orderId != null) {
            order.addView(detailRow("Order ID", orderId));
        }
        order.addView(detailRow("Service", title == null || title.isEmpty() ? "Own service" : title));
        order.addView(detailRow("Started", dateTime(startedAt)));
        if (finishedAt > startedAt) {
            order.addView(detailRow("Finished", dateTime(finishedAt)));
            order.addView(detailRow("Duration", durationText(finishedAt - startedAt)));
        }
        if (WhatsAppNotify.has(whatsapp)) {
            order.addView(detailRow("WhatsApp", whatsapp));
        }
        body.addView(order);

        body.addView(sectionTitle("Link"), lp(-1, -2, 0, 16, 0, 6));
        LinearLayout linkCard = detailCard();
        TextView linkText = CardUi.label(host, url == null || url.isEmpty() ? "No link" : url, 13.0f, R.color.text, false);
        linkText.setTextIsSelectable(true);
        linkText.setMaxLines(4);
        linkText.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        linkCard.addView(linkText);
        if (url != null && !url.isEmpty()) {
            LinearLayout linkActions = new LinearLayout(host);
            linkActions.setGravity(Gravity.END);
            TextView copy = Ui.textButton(host, "Copy", R.color.primary);
            copy.setOnClickListener(v -> {
                ClipboardManager cm = (ClipboardManager) host.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("link", url));
                    Toast.makeText(host, "Link copied.", Toast.LENGTH_SHORT).show();
                }
            });
            TextView open = Ui.textButton(host, "Open", R.color.primary);
            open.setOnClickListener(v -> {
                try {
                    host.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (Throwable t) {
                    Toast.makeText(host, "Could not open the link.", Toast.LENGTH_SHORT).show();
                }
            });
            linkActions.addView(copy, lp(-2, -2, 0, 0, 16, 0));
            linkActions.addView(open);
            linkCard.addView(linkActions, lp(-1, -2, 0, 6, 0, 0));
        }
        body.addView(linkCard);

        body.addView(sectionTitle("Progress"), lp(-1, -2, 0, 16, 0, 6));
        LinearLayout progress = detailCard();
        int total = opened + left;
        progress.addView(detailRow("Pages opened", opened + " of " + total));
        progress.addView(detailRow("Not opened yet", String.valueOf(left)));
        if (skipped > 0) {
            progress.addView(detailRow("Skipped", String.valueOf(skipped)));
        }
        if (atOnce > 0) {
            progress.addView(detailRow("Open at once", String.valueOf(atOnce)));
        }
        if (total > 0) {
            progress.addView(progressBar(opened / (float) total, kind), lp(-1, Ui.dp(host, 6.0f), 0, 10, 0, 0));
        }
        body.addView(progress);

        if (openedIds != null) {
            LinearLayout pagesHead = new LinearLayout(host);
            pagesHead.setOrientation(LinearLayout.HORIZONTAL);
            pagesHead.setGravity(Gravity.CENTER_VERTICAL);
            pagesHead.addView(sectionTitle("Opened pages"), new LinearLayout.LayoutParams(0, -2, 1.0f));
            TextView listBtn = Ui.textButton(host, "All pages", R.color.primary);
            listBtn.setOnClickListener(v -> showRunPages(r, openedIds));
            pagesHead.addView(listBtn, new LinearLayout.LayoutParams(-2, -2));
            body.addView(pagesHead, lp(-1, -2, 0, 16, 0, 0));
            java.util.Map<String, String> names = new java.util.HashMap<>();
            for (Account a : AccountStore.get(host).all()) {
                names.put(a.id, a.name == null || a.name.isEmpty() ? a.id : a.name);
            }
            LinearLayout pages = detailCard();
            if (openedIds.isEmpty()) {
                pages.addView(CardUi.label(host, "No page opened yet.", 13.0f, R.color.muted, false));
            }
            int n = 0;
            for (String id : openedIds) {
                n++;
                pages.addView(CardUi.label(host, n + ".  " + (names.containsKey(id) ? names.get(id) : id), 13.0f, R.color.text, false),
                        lp(-1, -2, 0, n == 1 ? 0 : 6, 0, 0));
            }
            body.addView(pages, lp(-1, -2, 0, 6, 0, 0));
        }

        ScrollView scroll = new ScrollView(host);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(body);
        int maxH = Math.round(host.getResources().getDisplayMetrics().heightPixels * 0.55f);
        box.addView(scroll, new LinearLayout.LayoutParams(-1, maxH));

        final Dialog modal = Ui.modal(host, box);
        LinearLayout buttons = new LinearLayout(host);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        TextView close = Ui.tonalButton(host, "Close");
        close.setOnClickListener(v -> modal.dismiss());
        buttons.addView(close, new LinearLayout.LayoutParams(0, -2, 1.0f));
        if (r != null && left > 0) {
            TextView restart = Ui.primaryButton(host, "Restart", R.color.primary);
            restart.setOnClickListener(v -> {
                modal.dismiss();
                showRestartDialog(r);
            });
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(0, -2, 1.0f);
            rLp.leftMargin = Ui.dp(host, 10.0f);
            buttons.addView(restart, rLp);
        }
        box.addView(buttons, lp(-1, -2, 0, 16, 0, 0));
        if (r != null && openedIds != null && !openedIds.isEmpty()) {
            LinearLayout more = new LinearLayout(host);
            more.setOrientation(LinearLayout.HORIZONTAL);
            TextView reset = Ui.tonalButton(host, "Reset link");
            reset.setOnClickListener(v -> {
                modal.dismiss();
                resetLink(r);
            });
            more.addView(reset, new LinearLayout.LayoutParams(0, -2, 1.0f));
            TextView unfollow = Ui.tonalButton(host, "Remove followers");
            unfollow.setOnClickListener(v -> {
                modal.dismiss();
                removeFollowers(r, openedIds);
            });
            LinearLayout.LayoutParams uLp = new LinearLayout.LayoutParams(0, -2, 1.0f);
            uLp.leftMargin = Ui.dp(host, 10.0f);
            more.addView(unfollow, uLp);
            box.addView(more, lp(-1, -2, 0, 10, 0, 0));
        }
        modal.show();
    }

    private TextView sectionTitle(String text) {
        TextView t = CardUi.label(host, text.toUpperCase(Locale.ROOT), 11.0f, R.color.muted, true);
        t.setLetterSpacing(0.08f);
        return t;
    }

    private LinearLayout detailCard() {
        LinearLayout c = new LinearLayout(host);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(Ui.shape(Ui.color(host, R.color.chip), Ui.dp(host, Ui.RADIUS_M)));
        int p = Ui.dp(host, 10.0f);
        c.setPadding(p, Ui.dp(host, 8.0f), p, Ui.dp(host, 8.0f));
        return c;
    }

    private View detailRow(String label, String value) {
        LinearLayout row = new LinearLayout(host);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(CardUi.label(host, label, 13.0f, R.color.muted, false), new LinearLayout.LayoutParams(0, -2, 0.42f));
        TextView v = CardUi.label(host, value == null ? "" : value, 13.0f, R.color.text, true);
        v.setGravity(Gravity.END);
        row.addView(v, new LinearLayout.LayoutParams(0, -2, 0.58f));
        row.setLayoutParams(lp(-1, -2, 0, 0, 0, 8));
        return row;
    }

    private View statusPill(int kind) {
        int accent = kind == STATUS_HELD ? R.color.warn : kind == STATUS_DONE ? R.color.success
                : kind == STATUS_STOPPED ? R.color.muted : R.color.primary;
        int soft = kind == STATUS_HELD ? R.color.warn_soft : kind == STATUS_DONE ? R.color.success_soft
                : kind == STATUS_STOPPED ? R.color.chip : R.color.primary_soft;
        String text = kind == STATUS_HELD ? "Waiting" : kind == STATUS_DONE ? "Completed" : kind == STATUS_STOPPED ? "Stopped" : "Running";
        TextView pill = CardUi.label(host, text, 12.0f, accent, true);
        pill.setBackground(Ui.shape(Ui.color(host, soft), Ui.dp(host, 10.0f)));
        pill.setPadding(Ui.dp(host, 10.0f), Ui.dp(host, 3.0f), Ui.dp(host, 10.0f), Ui.dp(host, 3.0f));
        return pill;
    }

    private View progressBar(float fraction, int kind) {
        int accent = kind == STATUS_HELD ? R.color.warn : kind == STATUS_DONE ? R.color.success
                : kind == STATUS_STOPPED ? R.color.outline_strong : R.color.primary;
        LinearLayout track = new LinearLayout(host);
        track.setBackground(Ui.shape(Ui.color(host, R.color.outline), Ui.dp(host, 3.0f)));
        float f = Math.max(0f, Math.min(1f, fraction));
        View fill = new View(host);
        fill.setBackground(Ui.shape(Ui.color(host, accent), Ui.dp(host, 3.0f)));
        track.addView(fill, new LinearLayout.LayoutParams(0, -1, Math.max(0.0001f, f)));
        track.addView(new View(host), new LinearLayout.LayoutParams(0, -1, Math.max(0.0001f, 1f - f)));
        return track;
    }

    private static String dateTime(long ms) {
        return ms <= 0 ? "-" : new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(new Date(ms));
    }

    private static String durationText(long ms) {
        long mins = Math.max(1L, ms / 60000L);
        return mins >= 60 ? (mins / 60) + " h " + (mins % 60) + " min" : mins + " min";
    }

    /** Every page of this link with its status, and the link itself, which can be opened from here. */
    private void showRunPages(final RunStore.Run r, java.util.Set<String> openedIds) {
        LinearLayout box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(host, 14.0f);
        box.setPadding(pad, pad, pad, pad);
        box.setBackground(Ui.card(host, 22.0f));
        box.addView(CardUi.label(host, "All pages", 19.0f, R.color.text, true));
        final String link = r.url == null ? "" : r.url;
        TextView open = Ui.textButton(host, link.isEmpty() ? "No link" : link + "  ↗", R.color.primary_text);
        open.setSingleLine(true);
        open.setEllipsize(TextUtils.TruncateAt.END);
        open.setPadding(0, Ui.dp(host, 8.0f), 0, Ui.dp(host, 8.0f));
        open.setOnClickListener(v -> {
            if (!link.isEmpty()) {
                try {
                    host.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(link)));
                } catch (Throwable t) {
                    Toast.makeText(host, "Could not open the link.", Toast.LENGTH_SHORT).show();
                }
            }
        });
        box.addView(open, lp(-1, -2, 0, 4, 0, 4));
        LinearLayout list = new LinearLayout(host);
        list.setOrientation(LinearLayout.VERTICAL);
        List<Account> pages = OwnPages.list(host);
        if (pages.isEmpty()) {
            list.addView(CardUi.label(host, "No page.", 14.0f, R.color.muted, false));
        }
        for (Account a : pages) {
            boolean opened = openedIds.contains(a.id);
            LinearLayout row = new LinearLayout(host);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(Ui.shape(Ui.color(host, R.color.chip), Ui.dp(host, 10.0f)));
            int p = Ui.dp(host, 10.0f);
            row.setPadding(p, p, p, p);
            String name = a.name == null || a.name.isEmpty() ? a.id : a.name;
            row.addView(CardUi.label(host, name, 14.0f, R.color.text, false), new LinearLayout.LayoutParams(0, -2, 1.0f));
            row.addView(CardUi.label(host, opened ? "Opened" : "Not opened yet", 12.0f,
                    opened ? R.color.primary_text : R.color.muted, true), new LinearLayout.LayoutParams(-2, -2));
            list.addView(row, lp(-1, -2, 0, 0, 0, 8));
        }
        ScrollView scroll = new ScrollView(host);
        scroll.addView(list);
        box.addView(scroll, lp(-1, Ui.dp(host, 360.0f), 0, 6, 0, 0));
        final Dialog modal = Ui.modal(host, box);
        TextView close = Ui.tonalButton(host, "Close");
        close.setOnClickListener(v -> modal.dismiss());
        box.addView(close, lp(-1, -2, 0, 16, 0, 0));
        modal.show();
    }

    /**
     * Reset: forgets which pages this link opened, so the next run opens every page from the beginning.
     * A run that still has windows open is stopped first, the same way Stop does it.
     */
    private void resetLink(final RunStore.Run r) {
        final Context app = host.getApplicationContext();
        final String linkId = r.linkId;
        final boolean mayHaveWindows = r.waiting() > 0 || !OpenedStore.opened(host, linkId).isEmpty();
        // File and window work runs off the UI thread; the screen refreshes once it is done.
        BgWork.run(() -> {
            if (mayHaveWindows) {
                Popups.stopLink(app, linkId);
            }
            OpenedStore.reset(app, linkId);
            RunStore.remove(app, linkId);
        });
        Toast.makeText(host, "Reset. Every page of this link can open again.", Toast.LENGTH_SHORT).show();
        ui.postDelayed(this::renderHistory, 600L);
    }

    /** Remove all followers: every followed page opens in a floating window, presses Unfollow, then closes. */
    private void removeFollowers(final RunStore.Run r, final java.util.Set<String> openedIds) {
        List<Account> pages = new ArrayList<>();
        for (Account a : AccountStore.get(host).all()) {
            if (openedIds.contains(a.id) && a.signedIn()) {
                pages.add(a);
            }
        }
        String safe = Links.safe(r.url);
        if (pages.isEmpty() || safe == null) {
            Toast.makeText(host, "No signed-in page to unfollow.", Toast.LENGTH_SHORT).show();
            return;
        }
        String id = RunStore.UNFOLLOW_PREFIX + r.linkId;
        Prefs.setLinkHeld(host, id, false);
        Prefs.setStoppedIds(host, id, new java.util.HashSet<String>());
        // The same desktop windows as Follow: each page presses Unfollow, then its window closes.
        List<String> ids = new ArrayList<>();
        for (Account a : pages) {
            ids.add(a.id);
        }
        for (RunStore.Run old : RunStore.all(host)) {
            if (id.equals(old.linkId)) {
                OpenedStore.add(host, id, old.opened);
            }
        }
        final String fid = id;
        final String fsafe = safe;
        final String ftitle = "Remove followers: " + (r.title == null ? safe : r.title);
        showRunSheet("Remove followers", safe, pages, pages.size(), pages.size() + " pages followed this link", new RunAction() {
            @Override
            public void run(List<Account> chosen, int atOnce) {
                List<String> cids = new ArrayList<>();
                for (Account a : chosen) {
                    cids.add(a.id);
                }
                RunStore.start(host, fid, ftitle, fsafe, null, cids, 0, atOnce, null);
                DesktopActivity.launchRun(host, fid, chosen, fsafe, atOnce);
            }
        });
    }

    /** Restart: only the pages this link has not opened yet. */
    private void showRestartDialog(final RunStore.Run r) {
        List<Account> pool = runPool(r.linkId);
        OrderHistory.Entry prior = orderFor(r);
        if (prior != null) {
            int remaining = Math.max(0, prior.total - OpenedStore.opened(host, r.linkId).size());
            if (remaining < pool.size()) {
                pool = new ArrayList<>(pool.subList(0, remaining));
            }
        }
        if (pool.isEmpty()) {
            Toast.makeText(host, "Every selected source page is already complete.", Toast.LENGTH_SHORT).show();
            return;
        }
        String lastWhatsapp = prior == null ? null : prior.whatsapp;
        int atOnce = Math.max(1, Math.min(r.atOnce, pool.size()));
        // Restart is a one-tap resume: retain the same order record and launch only unfinished pages.
        startLinkRun(r.linkId, r.title, r.url == null ? "" : r.url, pool, atOnce, null, lastWhatsapp, true);
    }

    private static String pageLabel(Account a) {
        String n = a.name;
        return n == null || n.isEmpty() ? "Page " + a.id : n;
    }

    // ---------- helpers ----------

    /** Finds every http(s) link in the pasted text, one per line or separated by spaces or commas. */
    static List<String> parseLinks(String text) {
        Set<String> seen = new LinkedHashSet<>();
        for (String tok : text.split("[\\s,]+")) {
            String t = tok.trim();
            if (linkValid(t)) {
                seen.add(t);
            }
        }
        return new ArrayList<>(seen);
    }

    private static boolean linkValid(String link) {
        return link.startsWith("http://") || link.startsWith("https://");
    }

    private TextWatcher watcher(final Runnable after) {
        return new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence cs, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence cs, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable e) {
                after.run();
            }
        };
    }

    private EditText field(String hint) {
        EditText e = new EditText(host);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setTextColor(Ui.color(host, R.color.text));
        e.setHintTextColor(Ui.color(host, R.color.muted));
        int p = Ui.dp(host, 10.0f);
        e.setPadding(p, p, p, p);
        e.setBackground(Ui.shape(Ui.color(host, R.color.chip), Ui.dp(host, 12.0f)));
        return e;
    }

    private EditText numberField(String value) {
        EditText e = new EditText(host);
        e.setText(value);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setTextColor(Ui.color(host, R.color.text));
        e.setBackground(Ui.shape(Ui.color(host, R.color.chip), Ui.dp(host, 12.0f)));
        int p = Ui.dp(host, 9.0f);
        e.setPadding(p, p, p, p);
        return e;
    }

    private static int intOf(EditText e, int fallback) {
        try {
            return Integer.parseInt(e.getText().toString().trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private void showText(String text) {
        Toast.makeText(host, text, Toast.LENGTH_LONG).show();
    }

    private LinearLayout.LayoutParams lp(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(Ui.dp(host, l), Ui.dp(host, t), Ui.dp(host, r), Ui.dp(host, b));
        return p;
    }

}
