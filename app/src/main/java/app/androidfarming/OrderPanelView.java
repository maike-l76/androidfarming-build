package app.androidfarming;

import app.androidfarming.notifications.WhatsAppNotify;
import android.app.Activity;
import android.app.Dialog;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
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
 * The Order section on the main screen. Pick a service, paste one or more links, and the floating windows
 * open them. The services are the built-in entries plus your own services from Settings → Own services.
 */
final class OrderPanelView extends ScrollView {
    private static final int MAX_HISTORY = 5;
    /** How many history cards have already glided in, so a refresh does not replay the animation. */
    private int historyAnimated;
    /** How many history cards are shown now; "Show more" raises it by MAX_HISTORY. */
    private int historyLimit = MAX_HISTORY;
    private static final String SEC_NEW = "new";
    private static final String SEC_HISTORY = "history";
    private static final String NOT_READY = "The steps for this option are not set up yet. Start is off until they are.";
    private static final String SERVICE_LABEL = "🇧🇩  Bangladeshi Facebook Followers";

    private static final int KIND_BANGLA = 0;
    private static final int KIND_SETTINGS = 3;

    /** One entry of the service box. Own services from Settings carry their service. */
    private static final class Choice {
        final int kind;
        final String name;
        final OwnServices.Service own;

        Choice(int kind, String name, OwnServices.Service own) {
            this.kind = kind;
            this.name = name;
            this.own = own;
        }

        /** Only the Bangladeshi own service and the services from Settings start floating windows. */
        boolean runnable() {
            return kind == KIND_BANGLA || kind == KIND_SETTINGS;
        }

        boolean sameAs(Choice other) {
            if (other == null || kind != other.kind) {
                return false;
            }
            return own == null ? other.own == null : other.own != null && own.id.equals(other.own.id);
        }
    }

    /** A box that opens a list right under it, like a web dropdown. */
    private final class Dropdown {
        final LinearLayout root = new LinearLayout(host);
        final LinearLayout header = new LinearLayout(host);
        final LinearLayout slot = new LinearLayout(host);
        final ImageView caret;
        final MaxScroll scroll;
        final LinearLayout list = new LinearLayout(host);
        final Runnable onOpen;
        boolean open;

        Dropdown(Runnable onOpen) {
            this.onOpen = onOpen;
            root.setOrientation(LinearLayout.VERTICAL);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            header.setClickable(true);
            header.setMinimumHeight(Ui.dp(host, 52.0f));
            header.setPadding(Ui.dp(host, 12.0f), Ui.dp(host, 6.0f), Ui.dp(host, 10.0f), Ui.dp(host, 6.0f));
            slot.setOrientation(LinearLayout.HORIZONTAL);
            slot.setGravity(Gravity.CENTER_VERTICAL);
            header.addView(slot, new LinearLayout.LayoutParams(0, -2, 1.0f));
            caret = new ImageView(host);
            caret.setImageResource(R.drawable.ic_chevron_down);
            caret.setImageTintList(ColorStateList.valueOf(Ui.color(host, R.color.muted)));
            caret.setScaleType(ImageView.ScaleType.FIT_CENTER);
            header.addView(caret, new LinearLayout.LayoutParams(Ui.dp(host, 22.0f), Ui.dp(host, 22.0f)));
            root.addView(header, new LinearLayout.LayoutParams(-1, -2));

            list.setOrientation(LinearLayout.VERTICAL);
            scroll = new MaxScroll(host, Ui.dp(host, 320.0f));
            scroll.addView(list);
            GradientDrawable border = Ui.shape(Ui.color(host, R.color.surface), Ui.dp(host, 12.0f));
            border.setStroke(Ui.dp(host, 1.0f), Ui.color(host, R.color.outline_strong));
            scroll.setBackground(border);
            scroll.setVisibility(GONE);
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
            sp.topMargin = Ui.dp(host, 6.0f);
            root.addView(scroll, sp);
            header.setOnClickListener(v -> setOpen(!open));
            paint();
        }

        void setOpen(boolean on) {
            if (on && onOpen != null) {
                onOpen.run();
            }
            open = on;
            scroll.setVisibility(on ? VISIBLE : GONE);
            caret.setRotation(on ? 180.0f : 0.0f);
            paint();
        }

        private void paint() {
            GradientDrawable bg = Ui.shape(Ui.color(host, R.color.chip), Ui.dp(host, 12.0f));
            if (open) {
                bg.setStroke(Ui.dp(host, 2.0f), Ui.color(host, R.color.primary));
            }
            header.setBackground(bg);
        }

        void content(View v) {
            slot.removeAllViews();
            slot.addView(v, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    /**
     * The single centred column that holds the order form and the history.
     * Its side padding is worked out in onMeasure from the exact width it is given, so it is
     * correct on the very first layout and after every resize, and text can never push it wider
     * than the screen. On the desktop the column is capped at 640dp and centred.
     */
    private static final class Column extends LinearLayout {
        private final Activity host;
        private int appliedPad = -1;

        Column(Activity host) {
            super(host);
            this.host = host;
            setOrientation(LinearLayout.VERTICAL);
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            int full = MeasureSpec.getSize(widthSpec);
            int side = Ui.dp(host, 16.0f);
            int pad = side;
            if (DesktopActivity.isOpen() && full > 0) {
                int cap = Ui.dp(host, 920.0f);
                int colW = Math.min(cap, Math.max(0, full - 2 * side));
                pad = Math.max(side, (full - colW) / 2);
            }
            if (pad != appliedPad) {
                appliedPad = pad;
                setPadding(pad, Ui.dp(host, 12.0f), pad, Ui.dp(host, 32.0f));
            }
            super.onMeasure(widthSpec, heightSpec);
        }
    }

    /** A scroll area that wraps its content up to a maximum height and keeps scroll gestures to itself. */
    private static final class MaxScroll extends ScrollView {
        private final int maxPx;

        MaxScroll(Context c, int maxPx) {
            super(c);
            this.maxPx = maxPx;
            setVerticalScrollBarEnabled(false);
        }

        @Override
        protected void onMeasure(int w, int h) {
            super.onMeasure(w, MeasureSpec.makeMeasureSpec(maxPx, MeasureSpec.AT_MOST));
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent e) {
            if (getParent() != null) {
                getParent().requestDisallowInterceptTouchEvent(canScrollVertically(-1) || canScrollVertically(1));
            }
            return super.dispatchTouchEvent(e);
        }
    }

    /** Chooses one entry from a list; called with the chosen index. */
    interface Pick {
        void on(int index);
    }

    /** Chooses a run: how many pages to open and how many at the same time. */
    private interface RunAction {
        void run(List<Account> chosen, int atOnce);
    }

    private final Activity host;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Column content;


    private Choice selected;
    private String section = SEC_NEW;
    /** Pages the next run dialog starts with (the restart's count); 0 means all pages. */
    private int wantedPages;
    /** How many pages the run opens at the same time. */
    private int ownAtOnce = 1;
    private boolean syncingBoxes;

    private Dropdown serviceDd;
    private TextView serviceView;
    private TextView notReadyText;
    private LinearLayout orderPane;
    private LinearLayout historyPane;
    private LinearLayout formRest;
    private TextView segNew;
    private TextView segHistory;
    private TextView linkCount;
    private EditText linksField;
    /** Optional: notify this WhatsApp number when the order starts and when it completes. */
    private EditText whatsappField;
    /** One box per link: the boxes are what the user edits; linksField keeps their text, one link per line. */
    private LinearLayout linkBoxes;
    private TextView placeBtn;
    private LinearLayout historyList;
    private TextView historyEmpty;
    private TextView historySummary;
    private EditText historySearch;

    OrderPanelView(Activity host) {
        super(host);
        this.host = host;
        setBackgroundColor(Ui.color(host, R.color.bg));
        setVerticalScrollBarEnabled(false);
        setFillViewport(true);

        content = new Column(host);
        addView(content, new ScrollView.LayoutParams(-1, -2));

        LinearLayout segments = buildSegments();
        content.addView(segments, lp(-1, -2, 0, 0, 0, 12));
        orderPane = buildOrderPane();
        content.addView(orderPane, lp(-1, -2, 0, 0, 0, 0));
        historyPane = buildHistoryPane();
        content.addView(historyPane, lp(-1, -2, 0, 0, 0, 0));
        selected = defaultChoice();
        bindHeader();
        if (DesktopActivity.isOpen()) {
            // Landscape: the order form on top, the order history right below it. No tabs are needed.
            segments.setVisibility(GONE);
            content.removeAllViews();
            content.setOrientation(LinearLayout.VERTICAL);
            content.addView(orderPane, lp(-1, -2, 0, 0, 0, 18));
            content.addView(historyPane, lp(-1, -2, 0, 0, 0, 0));
            orderPane.setVisibility(VISIBLE);
            historyPane.setVisibility(VISIBLE);
        }
        select(SEC_NEW);
    }

    /** On the desktop the text is made larger, so it can be read in a big window. */
    private void enlargeForDesktop() {
        if (DesktopActivity.isOpen()) {
            enlarge(content);
        }
    }

    private void enlarge(View view) {
        if (view instanceof TextView) {
            TextView t = (TextView) view;
            if (!"big".equals(t.getTag())) {
                t.setTextSize(TypedValue.COMPLEX_UNIT_PX, t.getTextSize() * 1.25f);
                t.setTag("big");
            }
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                enlarge(group.getChildAt(i));
            }
        }
    }

    /** Called each time the Order section is shown: reloads the services and the run history. */
    void activate() {
        selected = defaultChoice();
        bindHeader();
        refresh();
        // The history cards are built only when they are on screen (or on the desktop, which shows both columns):
        // opening New order no longer waits for every past order to be drawn.
        if (DesktopActivity.isOpen() || SEC_HISTORY.equals(section)) {
            renderHistory();
        }
        enlargeForDesktop();
    }

    // ---------- tabs ----------

    private LinearLayout buildSegments() {
        LinearLayout seg = new LinearLayout(host);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        GradientDrawable tabsBackground = Ui.shape(Ui.color(host, R.color.surface), Ui.dp(host, 14.0f));
        tabsBackground.setStroke(Math.max(1, Ui.dp(host, 1.0f)), Ui.color(host, R.color.outline));
        seg.setBackground(tabsBackground);
        seg.setPadding(Ui.dp(host, 4.0f), Ui.dp(host, 4.0f), Ui.dp(host, 4.0f), Ui.dp(host, 4.0f));
        segNew = segment("New Order");
        segHistory = segment("History");
        segNew.setOnClickListener(v -> select(SEC_NEW));
        segHistory.setOnClickListener(v -> select(SEC_HISTORY));
        seg.addView(segNew, weight(3, 3));
        seg.addView(segHistory, weight(3, 3));
        return seg;
    }

    private TextView segment(String text) {
        TextView t = Ui.text(host, text, 13.0f, R.color.muted, true);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setPadding(Ui.dp(host, 4.0f), Ui.dp(host, 11.0f), Ui.dp(host, 4.0f), Ui.dp(host, 11.0f));
        t.setClickable(true);
        return t;
    }

    private void select(String which) {
        section = which;
        boolean history = SEC_HISTORY.equals(which);
        style(segNew, SEC_NEW.equals(which));
        style(segHistory, history);
        if (DesktopActivity.isOpen()) {
            // Desktop shows both columns at once.
            refresh();
            renderHistory();
            enlargeForDesktop();
            return;
        }
        if (orderPane != null) {
            orderPane.setVisibility(history ? GONE : VISIBLE);
        }
        if (historyPane != null) {
            historyPane.setVisibility(history ? VISIBLE : GONE);
        }
        if (history) {
            renderHistory();
        } else {
            refresh();
        }
    }

    private void style(TextView t, boolean on) {
        t.setTextColor(Ui.color(host, on ? R.color.on_primary : R.color.muted));
        t.setBackground(on
                ? Ui.shape(Ui.color(host, R.color.primary), Ui.dp(host, 12.0f))
                : Ui.shape(0, Ui.dp(host, 12.0f)));
    }

    // ---------- order form ----------

    private LinearLayout buildOrderPane() {
        LinearLayout pane = new LinearLayout(host);
        pane.setOrientation(LinearLayout.VERTICAL);

        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.card(host, 16.0f));
        card.setElevation(0.0f);
        int pad = Ui.dp(host, 18.0f);
        card.setPadding(pad, pad, pad, pad);

        card.addView(CardUi.label(host, "Create new order", 22.0f, R.color.text, true), lp(-1, -2, 0, 0, 0, 0));
        card.addView(CardUi.label(host, "Enter one Facebook page link and the quantity to open.", 13.0f, R.color.muted, false), lp(-1, -2, 0, 4, 0, 16));
        card.addView(fieldLabel("1.  Service"), lp(-1, -2, 0, 0, 0, 6));
        serviceView = CardUi.label(host, SERVICE_LABEL, 15.0f, R.color.primary_text, true);
        serviceView.setBackground(Ui.shape(Ui.color(host, R.color.primary_light), Ui.dp(host, 12.0f)));
        serviceView.setPadding(Ui.dp(host, 12.0f), Ui.dp(host, 14.0f), Ui.dp(host, 12.0f), Ui.dp(host, 14.0f));
        card.addView(serviceView, lp(-1, -2, 0, 0, 0, 0));

        notReadyText = CardUi.label(host, NOT_READY, 13.0f, R.color.warn, true);
        notReadyText.setVisibility(GONE);
        card.addView(notReadyText, lp(-1, -2, 0, 12, 0, 0));

        formRest = new LinearLayout(host);
        formRest.setOrientation(LinearLayout.VERTICAL);
        formRest.setVisibility(VISIBLE);

        formRest.addView(fieldLabel("2.  Facebook page link"), lp(-1, -2, 0, 18, 0, 4));
        // Holds the text of all link boxes (one link per line). The boxes below are what the user edits.
        linksField = field("https://");
        linksField.setSingleLine(false);
        linksField.setMaxLines(6);
        linksField.setVisibility(View.GONE);
        linksField.addTextChangedListener(watcher(this::refresh));
        linksField.addTextChangedListener(watcher(this::rebuildLinkBoxes));
        formRest.addView(linksField, lp(-1, -2, 0, 0, 0, 0));

        LinearLayout linkColumnLabels = new LinearLayout(host);
        linkColumnLabels.setOrientation(LinearLayout.HORIZONTAL);
        TextView linkColumn = CardUi.label(host, "Facebook link", 11.0f, R.color.muted, true);
        linkColumnLabels.addView(linkColumn, new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView quantityColumn = CardUi.label(host, "Quantity", 11.0f, R.color.muted, true);
        quantityColumn.setGravity(Gravity.CENTER);
        linkColumnLabels.addView(quantityColumn, new LinearLayout.LayoutParams(Ui.dp(host, 72.0f), -2));
        formRest.addView(linkColumnLabels, lp(-1, -2, 0, 4, 0, 4));

        linkBoxes = new LinearLayout(host);
        linkBoxes.setOrientation(LinearLayout.VERTICAL);
        formRest.addView(linkBoxes, lp(-1, -2, 0, 6, 0, 0));
        rebuildLinkBoxes();
        linkCount = CardUi.label(host, "", 12.0f, R.color.muted, false);
        formRest.addView(linkCount, lp(-1, -2, 0, 6, 0, 0));

        placeBtn = Ui.primaryButton(host, "Start order", R.color.primary);
        placeBtn.setMinHeight(Ui.dp(host, 52.0f));
        placeBtn.setTextColor(Ui.color(host, R.color.on_primary));
        placeBtn.setBackground(Ui.ripple(host, Ui.shape(Ui.color(host, R.color.primary), Ui.dp(host, 16.0f)), 16.0f));
        placeBtn.setOnClickListener(v -> startSelected());
        formRest.addView(placeBtn, lp(-1, -2, 0, 18, 0, 0));

        card.addView(formRest);
        pane.addView(card);
        return pane;
    }

    /** A step heading: a numbered badge and the step's name, e.g. "2.  Link". */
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
        pane.setVisibility(GONE);
        pane.setBackground(Ui.card(host, 16.0f));
        int panelPad = Ui.dp(host, 16.0f);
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

    // ---------- service box ----------

    private void bindHeader() {
        if (serviceView != null) serviceView.setText(SERVICE_LABEL);
        updateInfo();
    }

    private View choiceLine(Choice c) {
        LinearLayout line = new LinearLayout(host);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = Ui.text(host, c.name, 15.0f, R.color.text, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        line.addView(name, new LinearLayout.LayoutParams(0, -2, 1.0f));
        return line;
    }

    /** Shows the note for a service that is not set up yet. */
    private void updateInfo() {
        notReadyText.setVisibility(selected != null && !selected.runnable() ? VISIBLE : GONE);
    }

    /** Own services from Settings, grouped by category. Followers comes first. */
    private void buildServiceList() {
        serviceDd.list.removeAllViews();
        List<OwnServices.Service> own = OwnServices.all(host);
        if (own.isEmpty()) {
            serviceDd.list.addView(CardUi.label(host, "No services yet. Add one in Settings → Own services.",
                    13.0f, R.color.muted, false), lp(-1, -2, 12, 14, 12, 14));
            return;
        }
        String lastCategory = null;
        for (OwnServices.Service s : own) {
            String category = s.category == null || s.category.isEmpty() ? OwnServices.CATEGORY_FOLLOWERS : s.category;
            if (!category.equals(lastCategory)) {
                if (lastCategory != null) {
                    serviceDd.list.addView(Ui.divider(host));
                }
                lastCategory = category;
            } else {
                serviceDd.list.addView(Ui.divider(host));
            }
            serviceDd.list.addView(choiceRow(new Choice(KIND_SETTINGS, s.name, s), null));
        }
    }

    /** The fixed Bangladesh Followers service. Other services are never offered in New Order. */
    private Choice defaultChoice() {
        // New Order must not depend on a saved Own Services record: older installs may not have one.
        OwnServices.Service service = new OwnServices.Service();
        service.id = OwnServices.DEFAULT_ID;
        service.name = "Bangladeshi Facebook Followers";
        service.min = 1;
        service.max = 0;
        service.price = 0.0d;
        return new Choice(KIND_SETTINGS, service.name, service);
    }

    private View choiceRow(final Choice c, String sub) {
        LinearLayout row = new LinearLayout(host);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setClickable(true);
        int pad = Ui.dp(host, 12.0f);
        row.setPadding(pad, pad, pad, pad);
        if (c.sameAs(selected)) {
            row.setBackground(Ui.shape(Ui.color(host, R.color.chip), Ui.dp(host, 10.0f)));
        }
        row.addView(Ui.text(host, c.name, 14.0f, R.color.text, true));
        if (sub != null) {
            row.addView(CardUi.label(host, sub, 12.0f, R.color.muted, false), lp(-1, -2, 0, 4, 0, 0));
        }
        row.setOnClickListener(v -> {
            selected = c;
            serviceDd.setOpen(false);
            bindHeader();
            refresh();
        });
        return row;
    }

    // ---------- state ----------

    private void refresh() {
        boolean picked = selected != null;
        // Link and quantity controls remain visible even if stored service preferences are missing.
        formRest.setVisibility(VISIBLE);
        List<Account> ownPages = ownAccounts();
        int pages = ownPages.size();
        // One window per link by default: the signed-in pages open one after another. The "Open at once"
        // value the user sets stays, but never more than the pages there are.
        ownAtOnce = Math.max(1, Math.min(ownAtOnce, Math.max(1, Math.min(pages, Popups.SLOTS))));

        int count = parseLinks(linksField.getText().toString()).size();
        if (count > 1) {
            linkCount.setText("Only one link at a time: remove the extra links");
        } else {
            linkCount.setText("");
        }
        linkCount.setVisibility(count > 1 ? VISIBLE : GONE);

        boolean runnable = picked && selected.runnable();
        boolean valid = runnable && count >= 1;
        placeBtn.setEnabled(valid);
        placeBtn.setAlpha(valid ? 1.0f : 0.5f);
        placeBtn.setText(count > 1 ? "Start order (" + count + " links)" : "Start order");
    }

    /** Start for the chosen service: the Bangladeshi own service, or one of your own services. */
    private void startSelected() {
        if (selected == null || !selected.runnable()) {
            return;
        }
        startOwnWork(selected.kind == KIND_SETTINGS ? selected.name : null);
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

    private void openPicker(String title, List<String> labels, int selectedIndex, final Pick pick) {
        openPicker(title, null, labels, selectedIndex, pick);
    }

    private void openPicker(String title, String subtitle, List<String> labels, int selectedIndex, final Pick pick) {
        LinearLayout box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(host, 20.0f);
        box.setPadding(pad, pad, pad, Ui.dp(host, 28.0f));
        box.addView(Ui.text(host, title, 18.0f, R.color.text, true), lp(-1, -2, 0, 0, 0, 10));
        if (subtitle != null) {
            box.addView(CardUi.label(host, subtitle, 13.0f, R.color.muted, false), lp(-1, -2, 0, 0, 0, 10));
        }

        LinearLayout list = new LinearLayout(host);
        list.setOrientation(LinearLayout.VERTICAL);
        final Dialog[] holder = new Dialog[1];
        for (int i = 0; i < labels.size(); i++) {
            final int idx = i;
            boolean on = i == selectedIndex;
            TextView row = Ui.text(host, labels.get(i), 16.0f, on ? R.color.primary_text : R.color.text, on);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinHeight(Ui.dp(host, 52.0f));
            row.setPadding(Ui.dp(host, 4.0f), 0, Ui.dp(host, 4.0f), 0);
            row.setClickable(true);
            if (on) {
                row.setCompoundDrawablesWithIntrinsicBounds(0, 0, android.R.drawable.checkbox_on_background, 0);
            }
            row.setOnClickListener(v -> {
                if (holder[0] != null) {
                    holder[0].dismiss();
                }
                pick.on(idx);
            });
            list.addView(row);
            list.addView(Ui.divider(host));
        }
        ScrollView scroll = new ScrollView(host);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(list);
        int maxH = (int) (host.getResources().getDisplayMetrics().heightPixels * 0.55f);
        box.addView(scroll, new LinearLayout.LayoutParams(-1, Math.min(maxH, Ui.dp(host, 56.0f) * Math.max(1, labels.size()))));
        holder[0] = Ui.sheet(host, box);
        holder[0].show();
    }

    // ---------- start ----------

    /** Checks the link(s), then asks how many pages to open and how many at once. title is null for the built-in service. */
    private void startOwnWork(String title) {
        List<String> links = parseLinks(linksField.getText().toString());
        if (links.isEmpty()) {
            Toast.makeText(host, linksField.getText().toString().trim().isEmpty()
                    ? "Paste a link first." : "The link must start with http:// or https://", Toast.LENGTH_SHORT).show();
            return;
        }
        if (links.size() > 1) {
            Toast.makeText(host, "Only one link at a time. Paste one link, then choose how many pages to open at once.", Toast.LENGTH_LONG).show();
            return;
        }
        if (ownAccounts().isEmpty()) {
            Ui.toast(host, R.string.popup_signin_first);
            return;
        }
        if (links.size() > 1) {
            // Several links at once are off: start one link at a time. A new start joins the open page.
            Toast.makeText(host, "Enter one link at a time.", Toast.LENGTH_SHORT).show();
            return;
        }
        final String url = links.get(0);
        final String safe = Links.safe(url);
        if (safe == null) {
            Ui.toast(host, R.string.link_unsafe);
            return;
        }
        // A link that already opened some pages never opens them again: only the rest are offered.
        String existing = existingLinkId(url);
        List<Account> pool = capPool(existing == null ? ownAccounts() : OpenedStore.pending(host, existing), qtyOf(url));
        if (pool.isEmpty()) {
            Toast.makeText(host, "Every page is already opened for this link.", Toast.LENGTH_SHORT).show();
            return;
        }
        showRunDialog("Start run", safe, pool, pageStats(existing),
                (chosen, atOnce) -> runOwn(url, safe, chosen, atOnce, title, null, null));
    }

    /** Saves the link to the current Work Place, then starts the chosen pages. */
    private void runOwn(String url, String safe, List<Account> chosen, int atOnce, String title, String batch, String whatsapp) {
        WorkPlaceStore.WorkPlace place = currentPlace();
        int saved = LinkStore.get(host).add(host, null, url, place.id);
        if (saved == LinkStore.FULL) {
            showText("This work place is full. Choose another one.");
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
        startLinkRun(link.id, title != null ? title : link.display(), safe, chosen, atOnce, batch, whatsapp);
    }

    /** Starts a run of the chosen pages for a link. Used by Start and by Restart. */
    private void startLinkRun(String linkId, String title, String url, List<Account> chosen, int atOnce, String batch, String whatsapp) {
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
        DesktopActivity.launchRun(host, linkId, chosen, url, atOnce);
        int[] run = new int[] {chosen.size()};
        String finalTitle = title == null ? url : title;
        String wa = whatsapp == null || whatsapp.length() == 0 ? null : whatsapp;
        // No message is sent here: the WhatsApp button in History lets the user send it themselves,
        // whenever they choose to, with the order id already filled in.
        OrderHistory.Entry order = OrderHistory.create(host, linkId, finalTitle, url, wa, run[0]);
        String orderTag = order == null ? "" : " (" + order.orderId + ")";
        Toast.makeText(host, host.getString(R.string.ui_run_started, run[0], Math.min(atOnce, run[0])) + orderTag, Toast.LENGTH_SHORT).show();
        refresh();
        ui.postDelayed(this::renderHistory, 800L);
    }

    /** The Qty typed on the box row that holds this link, or "" when none was typed. */
    private String qtyOf(String url) {
        if (linkBoxes == null) {
            return "";
        }
        for (int i = 0; i < linkBoxes.getChildCount(); i++) {
            View child = linkBoxes.getChildAt(i);
            if (!(child instanceof LinearLayout)) {
                continue;
            }
            LinearLayout row = (LinearLayout) child;
            if (row.getChildCount() < 2 || !(row.getChildAt(0) instanceof EditText)) {
                continue;
            }
            String text = ((EditText) row.getChildAt(0)).getText().toString().trim();
            if (url.equals(text) && row.getTag() instanceof EditText) {
                return ((EditText) row.getTag()).getText().toString();
            }
        }
        return "";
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

    /** The quantity typed beside one link: the first N pages of its pool. Never more than the pool holds. */
    private List<Account> capPool(List<Account> pool, String qtyText) {
        String typed = qtyText == null ? "" : qtyText.trim();
        if (typed.isEmpty()) {
            return pool;
        }
        try {
            int wanted = Integer.parseInt(typed);
            if (wanted >= 1 && wanted < pool.size()) {
                return new ArrayList<>(pool.subList(0, wanted));
            }
        } catch (NumberFormatException ignored) {
            // not a number: the whole pool is used
        }
        return pool;
    }

    private View runPanel;

    private void showRunDialog(String heading, String linkLine, final List<Account> pool, String stats, final RunAction action) {
        final int total = pool.size();
        final int cap = Math.min(total, DesktopActivity.MAX_RUN_WINDOWS);
        final int startWith = wantedPages > 0 ? Math.min(wantedPages, total) : total;
        wantedPages = 0;

        // The run form is a card inside this screen (not a popup): it sits at the top until Start or Cancel.
        closeRunPanel();
        LinearLayout box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(host, 20.0f);
        box.setPadding(pad, pad, pad, Ui.dp(host, 12.0f));
        box.addView(CardUi.label(host, heading, 20.0f, R.color.text, true));
        TextView linkText = CardUi.label(host, linkLine == null ? "" : linkLine, 12.0f, R.color.muted, false);
        linkText.setSingleLine(true);
        linkText.setEllipsize(TextUtils.TruncateAt.END);
        box.addView(linkText, lp(-1, -2, 0, 6, 0, 0));

        box.addView(CardUi.label(host, stats, 14.0f, R.color.text, true), lp(-1, -2, 0, 14, 0, 0));

        box.addView(CardUi.label(host, "Pages to open  (1 to " + total + ")", 13.0f, R.color.muted, true), lp(-1, -2, 0, 20, 0, 0));
        final EditText toOpen = numberField(String.valueOf(startWith));
        box.addView(toOpen, lp(-1, -2, 0, 6, 0, 0));

        box.addView(CardUi.label(host, "Open at once", 13.0f, R.color.muted, true), lp(-1, -2, 0, 14, 0, 0));
        // Choices instead of typing: 2, 4, 6, 8 or 10 windows (never more than the cap).
        final int[] picked = {Math.max(1, Math.min(ownAtOnce, cap))};
        final List<Integer> values = new ArrayList<>();
        for (int v : new int[]{2, 4, 6, 8, 10}) {
            if (v <= cap) {
                values.add(v);
            }
        }
        if (values.isEmpty()) {
            values.add(Math.max(1, cap));
        }
        int best = values.get(0);
        for (int v : values) {
            if (v <= picked[0]) {
                best = v;
            }
        }
        picked[0] = best;
        final List<TextView> pills = new ArrayList<>();
        final Runnable[] afterPick = {null};
        final Runnable repaint = () -> {
            for (int i = 0; i < pills.size(); i++) {
                boolean on = values.get(i) == picked[0];
                pills.get(i).setBackground(Ui.shape(Ui.color(host, on ? R.color.primary : R.color.chip), Ui.dp(host, 12.0f)));
                pills.get(i).setTextColor(Ui.color(host, on ? R.color.on_primary : R.color.text));
            }
            if (afterPick[0] != null) {
                afterPick[0].run();
            }
        };
        LinearLayout choiceRow = new LinearLayout(host);
        choiceRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < values.size(); i++) {
            final int v = values.get(i);
            TextView pill = Ui.text(host, String.valueOf(v), 16.0f, R.color.text, true);
            pill.setGravity(android.view.Gravity.CENTER);
            pill.setMinHeight(Ui.dp(host, 48.0f));
            pill.setClickable(true);
            pill.setOnClickListener(x -> {
                picked[0] = v;
                repaint.run();
            });
            pills.add(pill);
            LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(0, -2, 1.0f);
            pillLp.rightMargin = Ui.dp(host, 8.0f);
            choiceRow.addView(pill, pillLp);
        }
        box.addView(choiceRow, lp(-1, -2, 0, 6, 0, 0));

        box.addView(CardUi.label(host, "Window opening speed", 13.0f, R.color.muted, true), lp(-1, -2, 0, 16, 0, 0));
        final int[] speed = {Prefs.openSpeed(host)};
        final List<TextView> speedPills = new ArrayList<>();
        LinearLayout speedRow = new LinearLayout(host);
        speedRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int level = 1; level <= 3; level++) {
            final int selectedSpeed = level;
            TextView pill = Ui.text(host, level + "x", 16.0f, R.color.text, true);
            pill.setGravity(android.view.Gravity.CENTER);
            pill.setMinHeight(Ui.dp(host, 46.0f));
            pill.setClickable(true);
            pill.setOnClickListener(v -> {
                speed[0] = selectedSpeed;
                for (int i = 0; i < speedPills.size(); i++) {
                    boolean on = i + 1 == speed[0];
                    speedPills.get(i).setBackground(Ui.shape(Ui.color(host, on ? R.color.primary : R.color.chip), Ui.dp(host, 12.0f)));
                    speedPills.get(i).setTextColor(Ui.color(host, on ? R.color.on_primary : R.color.text));
                }
            });
            speedPills.add(pill);
            LinearLayout.LayoutParams speedLp = new LinearLayout.LayoutParams(0, -2, 1.0f);
            speedLp.rightMargin = Ui.dp(host, 8.0f);
            speedRow.addView(pill, speedLp);
        }
        box.addView(speedRow, lp(-1, -2, 0, 6, 0, 0));
        for (int i = 0; i < speedPills.size(); i++) {
            boolean on = i + 1 == speed[0];
            speedPills.get(i).setBackground(Ui.shape(Ui.color(host, on ? R.color.primary : R.color.chip), Ui.dp(host, 12.0f)));
            speedPills.get(i).setTextColor(Ui.color(host, on ? R.color.on_primary : R.color.text));
        }

        repaint.run();

        LinearLayout outer = new LinearLayout(host);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackground(Ui.card(host, 22.0f));
        outer.addView(box, new LinearLayout.LayoutParams(-1, -2));
        final TextView cancel = Ui.tonalButton(host, "Cancel");
        final TextView go = Ui.primaryButton(host, "Start run", R.color.primary);
        cancel.setOnClickListener(v -> closeRunPanel());
        final Runnable check = () -> {
            int k = intOf(toOpen, -1);
            int a2 = picked[0];
            boolean ok = k >= 1 && k <= total && a2 >= 1 && a2 <= cap;
            go.setEnabled(ok);
            go.setAlpha(ok ? 1.0f : 0.5f);
        };
        toOpen.addTextChangedListener(watcher(check));
        afterPick[0] = check;
        check.run();
        go.setOnClickListener(v -> {
            int k = intOf(toOpen, -1);
            int a2 = picked[0];
            if (k < 1 || k > total || a2 < 1 || a2 > cap) {
                return;
            }
            ownAtOnce = a2;
            Prefs.setOpenSpeed(host, speed[0]);
            closeRunPanel();
            action.run(pool.subList(0, k), a2);
        });

        LinearLayout buttons = new LinearLayout(host);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.addView(cancel, new LinearLayout.LayoutParams(0, -2, 1.0f));
        LinearLayout.LayoutParams goLp = new LinearLayout.LayoutParams(0, -2, 1.0f);
        goLp.leftMargin = Ui.dp(host, 10.0f);
        buttons.addView(go, goLp);
        int footPad = Ui.dp(host, 22.0f);
        buttons.setPadding(footPad, Ui.dp(host, 8.0f), footPad, footPad);
        outer.addView(buttons, new LinearLayout.LayoutParams(-1, -2));
        runPanel = outer;
        content.addView(outer, 0, lp(-1, -2, 0, 0, 0, 14));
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
            // Only cards that are new on screen (first draw, Load more) glide in; live refreshes redraw quietly.
            if (shown > historyAnimated) {
                Motion.enter(card, shown - historyAnimated - 1);
            }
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
            // New views created here must get the same desktop text size as the rest.
        enlargeForDesktop();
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
        String when = new SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(new Date(r.started));

        LinearLayout actions = new LinearLayout(host);
        actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        if (order != null && WhatsAppNotify.has(order.whatsapp)) {
            actions.addView(whatsappButton(order, r.title, done, opened), lp(-2, -2, 0, 0, 16, 0));
        }
        if (available > 0 && !held) {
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
        int padX = Ui.dp(host, 16.0f);
        int padY = Ui.dp(host, 14.0f);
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
        int pad = Ui.dp(host, 20.0f);
        box.setPadding(pad, pad, pad, Ui.dp(host, 18.0f));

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
        c.setBackground(Ui.shape(Ui.color(host, R.color.chip), Ui.dp(host, 14.0f)));
        int p = Ui.dp(host, 14.0f);
        c.setPadding(p, Ui.dp(host, 12.0f), p, Ui.dp(host, 12.0f));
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
        int pad = Ui.dp(host, 22.0f);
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
        showRunDialog("Remove followers", safe, pages, pages.size() + " pages followed this link", new RunAction() {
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

    /** Restart: only the pages this link has not opened yet, chosen by count and speed. */
    private void showRestartDialog(final RunStore.Run r) {
        List<Account> pool = OpenedStore.pending(host, r.linkId);
        if (pool.isEmpty()) {
            Toast.makeText(host, "Every page is already opened for this link. Use Reset to open them again.", Toast.LENGTH_SHORT).show();
            return;
        }
        String lastWhatsapp = null;
        for (OrderHistory.Entry e : OrderHistory.all(host)) {
            if (r.linkId.equals(e.linkId) && WhatsAppNotify.has(e.whatsapp)) {
                lastWhatsapp = e.whatsapp;
                break;
            }
        }
        final String carryWhatsapp = lastWhatsapp;
        showRunDialog("Restart run", r.url, pool, pageStats(r.linkId), (chosen, atOnce) ->
                startLinkRun(r.linkId, r.title, r.url == null ? "" : r.url, chosen, atOnce, null, carryWhatsapp));
    }

    // ---------- link boxes ----------

    /** Rebuilds the boxes from the link text (after a paste, a restore or a clear). */
    private void rebuildLinkBoxes() {
        if (linkBoxes == null || linksField == null || syncingBoxes) {
            return;
        }
        syncingBoxes = true;
        try {
            linkBoxes.removeAllViews();
            for (String line : linksField.getText().toString().split("\n", -1)) {
                addLinkBoxView(line);
            }
        } finally {
            syncingBoxes = false;
        }
            // New views created here must get the same desktop text size as the rest.
        enlargeForDesktop();
    }

    private void addLinkBoxView(String text) {
        LinearLayout row = new LinearLayout(host);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        final int h = Ui.dp(host, 56.0f);
        final int radius = Ui.dp(host, 12.0f);
        final EditText box = field("https://");
        box.setSingleLine(true);
        box.setText(text);
        box.setTextSize(15.0f);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(Ui.shape(Ui.color(host, R.color.chip), radius));
        box.setPadding(Ui.dp(host, 14.0f), 0, Ui.dp(host, 14.0f), 0);
        box.addTextChangedListener(watcher(this::syncFromBoxes));
        row.addView(box, new LinearLayout.LayoutParams(0, h, 1.0f));
        // Quantity of this link only: its own pages, separate from every other link.
        final EditText qty = new EditText(host);
        qty.setHint("Qty");
        qty.setContentDescription("Quantity for this Facebook link");
        qty.setHintTextColor(Ui.color(host, R.color.muted));
        qty.setTextColor(Ui.color(host, R.color.text));
        qty.setSingleLine(true);
        qty.setInputType(InputType.TYPE_CLASS_NUMBER);
        qty.setGravity(Gravity.CENTER);
        qty.setTextSize(15.0f);
        qty.setBackground(Ui.shape(Ui.color(host, R.color.chip), radius));
        qty.setPadding(Ui.dp(host, 4.0f), 0, Ui.dp(host, 4.0f), 0);
        LinearLayout.LayoutParams qtyLp = new LinearLayout.LayoutParams(Ui.dp(host, 72.0f), h);
        qtyLp.leftMargin = Ui.dp(host, 8.0f);
        row.addView(qty, qtyLp);
        row.setTag(qty);
        // Paste the link from the clipboard straight into this box.
        TextView paste = Ui.tonalButton(host, "Paste");
        paste.setBackground(Ui.ripple(host, Ui.shape(Ui.color(host, R.color.primary_light), radius), 14.0f));
        paste.setGravity(Gravity.CENTER);
        paste.setPadding(Ui.dp(host, 16.0f), 0, Ui.dp(host, 16.0f), 0);
        paste.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) host.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence clip = cm.getPrimaryClip().getItemAt(0).coerceToText(host);
                box.setText(clip == null ? "" : clip.toString().trim());
                box.setSelection(box.getText().length());
            }
        });
        LinearLayout.LayoutParams pasteLp = new LinearLayout.LayoutParams(-2, h);
        pasteLp.leftMargin = Ui.dp(host, 8.0f);
        row.addView(paste, pasteLp);
        linkBoxes.addView(row, lp(-1, -2, 0, 0, 0, 6));
    }

    /** Copies the text of every box into linksField, so Start and the other readers see all links. */
    private void syncFromBoxes() {
        if (syncingBoxes || linkBoxes == null || linksField == null) {
            return;
        }
        syncingBoxes = true;
        try {
            if (linkBoxes.getChildCount() == 0) {
                addLinkBoxView("");
            }
            List<String> texts = new ArrayList<>();
            for (int i = 0; i < linkBoxes.getChildCount(); i++) {
                LinearLayout row = (LinearLayout) linkBoxes.getChildAt(i);
                texts.add(((EditText) row.getChildAt(0)).getText().toString());
            }
            linksField.setText(TextUtils.join("\n", texts));
        } finally {
            syncingBoxes = false;
        }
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
        int p = Ui.dp(host, 12.0f);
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
        int p = Ui.dp(host, 14.0f);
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

    private LinearLayout.LayoutParams weight(int l, int r) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1.0f);
        p.setMargins(Ui.dp(host, l), 0, Ui.dp(host, r), 0);
        return p;
    }
}
