package app.androidfarming;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.json.JSONObject;

/**
 * The Panel section on the main screen, laid out like an SMM dashboard: four stat cards, a platform grid,
 * New Order / Mass Order / History tabs, and one order form. Panel/API details are not shown here.
 */
final class SmmPanelView extends ScrollView {
    private static final int OUT_DONE = 1;
    private static final int OUT_NO_BALANCE = 2;
    private static final int OUT_BALANCE_ERROR = 3;
    private static final int MAX_BATCH = 100;

    private static final String SEC_NEW = "new";
    private static final String SEC_MASS = "mass";
    private static final String SEC_HISTORY = "history";
    private static final String FILTER_ALL = "all";
    private static final String FILTER_OK = "ordered";
    private static final String FILTER_FAILED = "failed";
    private static final String FILTER_CHECK = "check";
    private static final int MAX_HISTORY = 100;

    /** Platform tiles: key, short label, name, accent colour, and words that identify it in a service name. */
    private static final String[][] PLATFORMS = {
            {"facebook", "FB", "Facebook", "#1877F2", "facebook", "fb "},
            {"instagram", "IG", "Instagram", "#E1306C", "instagram", "insta"},
            {"youtube", "YT", "YouTube", "#FF0000", "youtube", "yt "},
            {"tiktok", "TT", "TikTok", "#25F4EE", "tiktok", "tik tok"},
            {"telegram", "TG", "Telegram", "#229ED9", "telegram"},
            {"twitter", "X", "X / Twitter", "#6B7280", "twitter", "tweet"},
            {"whatsapp", "WA", "WhatsApp", "#25D366", "whatsapp"},
            {"spotify", "SP", "Spotify", "#1DB954", "spotify"},
            {"linkedin", "IN", "LinkedIn", "#0A66C2", "linkedin"},
            {"other", "•••", "Other", "#6366F1"},
    };

    /** Chooses one entry from a list; called with the chosen index. */
    interface Pick {
        void on(int index);
    }

    private final Activity host;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final LinearLayout content;

    private List<SmmStore.Panel> panels = new ArrayList<>();
    private List<SmmStore.Service> services = new ArrayList<>();
    private SmmStore.Panel panel;
    private SmmStore.Service service;
    private String platformKey = "";
    private boolean placing;
    private boolean checkingBalance;
    private boolean refreshing;
    private boolean showBdt;
    private String balanceRaw;
    private String balanceError;
    private double balanceValue = Double.NaN;
    private String section = SEC_NEW;
    private String filter = FILTER_ALL;

    private TextView panelPick;
    private TextView noPanelText;
    private TextView panelNameText;
    private TextView heroAmount;
    private TextView heroHint;
    private TextView heroRefresh;
    private TextView curToggle;
    private TextView spentText;
    private TextView ordersText;
    private LinearLayout platformCard;
    private LinearLayout platformBox;
    private TextView segNew;
    private TextView segMass;
    private TextView segHistory;
    private LinearLayout orderPane;
    private LinearLayout historyPane;
    private TextView servicePick;
    private TextView serviceLabel;
    private TextView noServiceText;
    private LinearLayout formRest;
    private TextView linksLabel;
    private EditText linksField;
    private TextView linkCount;
    private EditText qtyField;
    private TextView rangeText;
    private TextView chargeText;
    private EditText phoneField;
    private TextView placeBtn;
    private LinearLayout resultCard;
    private final TextView[] filterViews = new TextView[4];
    private final String[] filterKeys = {FILTER_ALL, FILTER_OK, FILTER_FAILED, FILTER_CHECK};
    private TextView historyRefreshBtn;
    private LinearLayout historyList;
    private TextView historyEmpty;

    SmmPanelView(Activity host) {
        super(host);
        this.host = host;
        setBackgroundColor(Ui.color(host, R.color.bg));
        setVerticalScrollBarEnabled(false);
        setFillViewport(true);

        content = new LinearLayout(host);
        content.setOrientation(LinearLayout.VERTICAL);
        int side = Ui.dp(host, 16.0f);
        content.setPadding(side, Ui.dp(host, 12.0f), side, Ui.dp(host, 32.0f));
        addView(content, new ScrollView.LayoutParams(-1, -2));

        panelPick = pickerRow();
        panelPick.setOnClickListener(v -> openPanelPicker());
        content.addView(panelPick, lp(-1, -2, 0, 0, 0, 12));
        noPanelText = CardUi.label(host, s(R.string.smm_no_panels_yet), 14.0f, R.color.muted, false);
        content.addView(noPanelText, lp(-1, -2, 0, 0, 0, 12));

        content.addView(buildStats(), lp(-1, -2, 0, 0, 0, 12));

        platformCard = new LinearLayout(host);
        platformCard.setOrientation(LinearLayout.VERTICAL);
        platformCard.setBackground(Ui.card(host, 18.0f));
        int pp = Ui.dp(host, 12.0f);
        platformCard.setPadding(pp, pp, pp, pp);
        platformBox = new LinearLayout(host);
        platformBox.setOrientation(LinearLayout.VERTICAL);
        platformCard.addView(platformBox);
        content.addView(platformCard, lp(-1, -2, 0, 0, 0, 12));

        content.addView(buildSegments(), lp(-1, -2, 0, 0, 0, 12));
        orderPane = buildOrderPane();
        content.addView(orderPane, lp(-1, -2, 0, 0, 0, 0));
        historyPane = buildHistoryPane();
        content.addView(historyPane, lp(-1, -2, 0, 0, 0, 0));

        select(SEC_NEW);
        setFilter(FILTER_ALL);
    }

    /** Called each time the Panel section is shown: reloads panels, services, balance and history. */
    void activate() {
        panels = SmmStore.panels(host);
        if (panels.isEmpty()) {
            panel = null;
            service = null;
            services = new ArrayList<>();
        } else {
            int idx = 0;
            if (panel != null) {
                for (int i = 0; i < panels.size(); i++) {
                    if (panels.get(i).id.equals(panel.id)) {
                        idx = i;
                    }
                }
            }
            boolean changed = panel == null || !panels.get(idx).id.equals(panel.id);
            panel = panels.get(idx);
            if (changed) {
                balanceRaw = null;
                balanceError = null;
                balanceValue = Double.NaN;
            }
            loadServices();
        }
        renderPlatforms();
        refresh();
        refreshStats();
        fetchBalance();
        renderHistory();
    }

    // ---------- layout ----------

    private TextView pickerRow() {
        TextView t = Ui.text(host, "", 15.0f, R.color.text, true);
        t.setGravity(Gravity.CENTER_VERTICAL);
        int pad = Ui.dp(host, 14.0f);
        t.setPadding(pad, 0, pad, 0);
        t.setMinHeight(Ui.dp(host, 52.0f));
        t.setBackground(Ui.shape(Ui.color(host, R.color.chip), Ui.dp(host, 14.0f)));
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setCompoundDrawablesWithIntrinsicBounds(0, 0, android.R.drawable.arrow_down_float, 0);
        t.setCompoundDrawablePadding(Ui.dp(host, 8.0f));
        t.setClickable(true);
        return t;
    }

    /** Two rows of two stat cards: panel, balance, total spent, orders. */
    private LinearLayout buildStats() {
        LinearLayout grid = new LinearLayout(host);
        grid.setOrientation(LinearLayout.VERTICAL);

        panelNameText = statValue();
        LinearLayout panelCard = statCard("P", R.color.primary_light, R.color.primary_text, panelNameText,
                statLabel(s(R.string.smm_stat_panel)), null);

        heroAmount = statValue();
        heroHint = statLabel("");
        heroRefresh = Ui.textButton(host, "↻", R.color.primary);
        heroRefresh.setPadding(0, 0, 0, 0);
        heroRefresh.setMinHeight(0);
        heroRefresh.setMinimumHeight(0);
        heroRefresh.setOnClickListener(v -> fetchBalance());
        curToggle = Ui.pill(host, "BDT", R.color.primary_light, R.color.primary_text);
        curToggle.setClickable(true);
        curToggle.setOnClickListener(v -> {
            showBdt = !showBdt;
            showBalance();
        });
        LinearLayout actions = new LinearLayout(host);
        actions.setOrientation(LinearLayout.VERTICAL);
        actions.setGravity(Gravity.CENTER_HORIZONTAL);
        actions.addView(curToggle, new LinearLayout.LayoutParams(-2, -2));
        actions.addView(heroRefresh, new LinearLayout.LayoutParams(Ui.dp(host, 36.0f), Ui.dp(host, 28.0f)));
        LinearLayout balanceCard = statCard("৳", R.color.success_soft, R.color.success, heroAmount, heroHint, actions);

        spentText = statValue();
        LinearLayout spentCard = statCard("↗", R.color.warn_soft, R.color.warn, spentText,
                statLabel(s(R.string.smm_stat_spent)), null);
        ordersText = statValue();
        LinearLayout ordersCard = statCard("#", R.color.primary_light, R.color.primary_text, ordersText,
                statLabel(s(R.string.smm_stat_orders)), null);

        LinearLayout row1 = new LinearLayout(host);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.addView(panelCard, weight(0, 5));
        row1.addView(balanceCard, weight(5, 0));
        LinearLayout row2 = new LinearLayout(host);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.addView(spentCard, weight(0, 5));
        row2.addView(ordersCard, weight(5, 0));
        grid.addView(row1, lp(-1, -2, 0, 0, 0, 10));
        grid.addView(row2, lp(-1, -2, 0, 0, 0, 0));
        return grid;
    }

    private TextView statValue() {
        TextView t = Ui.text(host, "—", 16.0f, R.color.text, true);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    private TextView statLabel(String text) {
        TextView t = Ui.text(host, text, 12.0f, R.color.muted, false);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    private LinearLayout statCard(String glyph, int bgRes, int fgRes, TextView value, TextView label, View right) {
        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(Ui.card(host, 16.0f));
        int pad = Ui.dp(host, 12.0f);
        card.setPadding(pad, pad, pad, pad);
        card.setMinimumHeight(Ui.dp(host, 72.0f));

        TextView icon = Ui.text(host, glyph, 18.0f, fgRes, true);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(Ui.shape(Ui.color(host, bgRes), Ui.dp(host, 12.0f)));
        card.addView(icon, new LinearLayout.LayoutParams(Ui.dp(host, 40.0f), Ui.dp(host, 40.0f)));

        LinearLayout col = new LinearLayout(host);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(value);
        col.addView(label);
        LinearLayout.LayoutParams colParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
        colParams.leftMargin = Ui.dp(host, 10.0f);
        card.addView(col, colParams);
        if (right != null) {
            card.addView(right);
        }
        return card;
    }

    private LinearLayout buildSegments() {
        LinearLayout seg = new LinearLayout(host);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setBackground(Ui.shape(Ui.color(host, R.color.chip), Ui.dp(host, 16.0f)));
        seg.setPadding(Ui.dp(host, 4.0f), Ui.dp(host, 4.0f), Ui.dp(host, 4.0f), Ui.dp(host, 4.0f));
        segNew = segment(s(R.string.smm_tab_new));
        segMass = segment(s(R.string.smm_tab_mass));
        segHistory = segment(s(R.string.smm_tab_history));
        segNew.setOnClickListener(v -> select(SEC_NEW));
        segMass.setOnClickListener(v -> select(SEC_MASS));
        segHistory.setOnClickListener(v -> select(SEC_HISTORY));
        seg.addView(segNew, weight(0, 4));
        seg.addView(segMass, weight(0, 4));
        seg.addView(segHistory, weight(0, 0));
        return seg;
    }

    private TextView segment(String text) {
        TextView t = Ui.text(host, text, 13.0f, R.color.muted, true);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setPadding(Ui.dp(host, 4.0f), Ui.dp(host, 10.0f), Ui.dp(host, 4.0f), Ui.dp(host, 10.0f));
        t.setClickable(true);
        return t;
    }

    private boolean mass() {
        return SEC_MASS.equals(section);
    }

    private void select(String which) {
        section = which;
        boolean history = SEC_HISTORY.equals(which);
        style(segNew, SEC_NEW.equals(which));
        style(segMass, SEC_MASS.equals(which));
        style(segHistory, history);
        if (orderPane != null) {
            orderPane.setVisibility(history ? GONE : VISIBLE);
        }
        if (historyPane != null) {
            historyPane.setVisibility(history ? VISIBLE : GONE);
        }
        if (history) {
            renderHistory();
        } else {
            applyMode();
            refresh();
        }
    }

    private void style(TextView t, boolean on) {
        t.setTextColor(Ui.color(host, on ? R.color.primary_text : R.color.muted));
        t.setBackground(on
                ? Ui.shape(Ui.color(host, R.color.surface), Ui.dp(host, 12.0f))
                : Ui.shape(0, Ui.dp(host, 12.0f)));
        t.setElevation(on ? Ui.dp(host, 2.0f) : 0f);
    }

    /** New Order takes one link on one line; Mass Order takes many, one per line. */
    private void applyMode() {
        if (linksField == null) {
            return;
        }
        boolean many = mass();
        linksLabel.setText(many ? s(R.string.smm_field_links) : s(R.string.smm_field_link));
        linksField.setHint(many ? s(R.string.smm_links_hint) : "https://");
        if (many) {
            linksField.setSingleLine(false);
            linksField.setMinLines(4);
            linksField.setGravity(Gravity.TOP);
            linksField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_VARIATION_URI);
        } else {
            linksField.setMinLines(1);
            linksField.setSingleLine(true);
            linksField.setGravity(Gravity.CENTER_VERTICAL);
            linksField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        }
    }

    private LinearLayout buildOrderPane() {
        LinearLayout pane = new LinearLayout(host);
        pane.setOrientation(LinearLayout.VERTICAL);

        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.card(host, 18.0f));
        int pad = Ui.dp(host, 16.0f);
        card.setPadding(pad, pad, pad, pad);

        noServiceText = CardUi.label(host, s(R.string.smm_no_services_yet), 14.0f, R.color.muted, false);
        card.addView(noServiceText);

        serviceLabel = fieldLabel(s(R.string.smm_field_service));
        card.addView(serviceLabel, lp(-1, -2, 0, 0, 0, 6));
        servicePick = pickerRow();
        servicePick.setText(s(R.string.smm_pick_service));
        servicePick.setOnClickListener(v -> openServiceSheet());
        card.addView(servicePick, lp(-1, -2, 0, 0, 0, 0));

        formRest = new LinearLayout(host);
        formRest.setOrientation(LinearLayout.VERTICAL);

        linksLabel = fieldLabel(s(R.string.smm_field_link));
        formRest.addView(linksLabel, lp(-1, -2, 0, 14, 0, 6));
        linksField = field("https://");
        linksField.addTextChangedListener(watcher(this::refresh));
        formRest.addView(linksField, lp(-1, -2, 0, 0, 0, 0));
        linkCount = CardUi.label(host, "", 12.0f, R.color.muted, false);
        formRest.addView(linkCount, lp(-1, -2, 0, 6, 0, 0));

        formRest.addView(fieldLabel(s(R.string.smm_field_qty)), lp(-1, -2, 0, 10, 0, 6));
        qtyField = field("");
        qtyField.setInputType(InputType.TYPE_CLASS_NUMBER);
        qtyField.addTextChangedListener(watcher(this::refresh));
        formRest.addView(qtyField, lp(-1, -2, 0, 0, 0, 0));
        rangeText = CardUi.label(host, "", 12.0f, R.color.muted, false);
        formRest.addView(rangeText, lp(-1, -2, 0, 6, 0, 0));

        formRest.addView(fieldLabel(s(R.string.smm_field_charge)), lp(-1, -2, 0, 10, 0, 6));
        chargeText = Ui.text(host, "—", 16.0f, R.color.primary_text, true);
        chargeText.setGravity(Gravity.CENTER_VERTICAL);
        int cp = Ui.dp(host, 12.0f);
        chargeText.setPadding(cp, cp, cp, cp);
        chargeText.setMinHeight(Ui.dp(host, 48.0f));
        chargeText.setBackground(Ui.shape(Ui.color(host, R.color.primary_soft), Ui.dp(host, 12.0f)));
        formRest.addView(chargeText, lp(-1, -2, 0, 0, 0, 0));

        formRest.addView(fieldLabel(s(R.string.smm_field_phone)), lp(-1, -2, 0, 10, 0, 6));
        phoneField = field(s(R.string.smm_phone_optional));
        phoneField.setInputType(InputType.TYPE_CLASS_PHONE);
        formRest.addView(phoneField, lp(-1, -2, 0, 0, 0, 0));

        placeBtn = Ui.primaryButton(host, s(R.string.smm_submit), R.color.primary);
        placeBtn.setOnClickListener(v -> placeOrder());
        formRest.addView(placeBtn, lp(-1, -2, 0, 16, 0, 0));
        card.addView(formRest);
        pane.addView(card);

        resultCard = new LinearLayout(host);
        resultCard.setOrientation(LinearLayout.VERTICAL);
        resultCard.setVisibility(GONE);
        pane.addView(resultCard, lp(-1, -2, 0, 12, 0, 0));
        return pane;
    }

    private TextView fieldLabel(String text) {
        return Ui.text(host, text, 14.0f, R.color.text, true);
    }

    private LinearLayout buildHistoryPane() {
        LinearLayout pane = new LinearLayout(host);
        pane.setOrientation(LinearLayout.VERTICAL);
        pane.setVisibility(GONE);

        LinearLayout filters = new LinearLayout(host);
        filters.setOrientation(LinearLayout.HORIZONTAL);
        String[] labels = {s(R.string.smm_filter_all), s(R.string.smm_filter_ordered), s(R.string.smm_filter_failed), s(R.string.smm_filter_check)};
        for (int i = 0; i < filterViews.length; i++) {
            final String key = filterKeys[i];
            TextView t = Ui.text(host, labels[i], 12.0f, R.color.muted, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, Ui.dp(host, 8.0f), 0, Ui.dp(host, 8.0f));
            t.setClickable(true);
            t.setOnClickListener(v -> setFilter(key));
            filterViews[i] = t;
            filters.addView(t, weight(i == 0 ? 0 : 6, 0));
        }
        pane.addView(filters, lp(-1, -2, 0, 0, 0, 12));

        historyRefreshBtn = Ui.tonalButton(host, s(R.string.smm_refresh));
        historyRefreshBtn.setOnClickListener(v -> refreshStatuses());
        pane.addView(historyRefreshBtn, lp(-1, -2, 0, 0, 0, 12));

        historyList = new LinearLayout(host);
        historyList.setOrientation(LinearLayout.VERTICAL);
        pane.addView(historyList, lp(-1, -2, 0, 0, 0, 0));
        historyEmpty = CardUi.label(host, s(R.string.smm_no_orders), 14.0f, R.color.muted, false);
        pane.addView(historyEmpty, lp(-1, -2, 0, 12, 0, 0));
        return pane;
    }

    private void setFilter(String key) {
        filter = key;
        for (int i = 0; i < filterViews.length; i++) {
            boolean on = filterKeys[i].equals(key);
            filterViews[i].setTextColor(Ui.color(host, on ? R.color.primary_text : R.color.muted));
            filterViews[i].setBackground(Ui.shape(Ui.color(host, on ? R.color.primary_light : R.color.chip), Ui.dp(host, 12.0f)));
        }
        renderHistory();
    }

    // ---------- platform grid ----------

    private static String platformOf(String name) {
        String n = " " + name.toLowerCase(Locale.US) + " ";
        for (String[] p : PLATFORMS) {
            for (int i = 4; i < p.length; i++) {
                if (n.contains(p[i])) {
                    return p[0];
                }
            }
        }
        return "other";
    }

    private static String[] platform(String key) {
        for (String[] p : PLATFORMS) {
            if (p[0].equals(key)) {
                return p;
            }
        }
        return PLATFORMS[PLATFORMS.length - 1];
    }

    private List<SmmStore.Service> filtered() {
        if (platformKey.isEmpty()) {
            return services;
        }
        List<SmmStore.Service> out = new ArrayList<>();
        for (SmmStore.Service x : services) {
            if (platformOf(x.name).equals(platformKey)) {
                out.add(x);
            }
        }
        return out;
    }

    /** Builds the tiles from the platforms the added services belong to; hidden when there is nothing to choose. */
    private void renderPlatforms() {
        platformBox.removeAllViews();
        List<String> present = new ArrayList<>();
        for (String[] p : PLATFORMS) {
            for (SmmStore.Service x : services) {
                if (platformOf(x.name).equals(p[0])) {
                    present.add(p[0]);
                    break;
                }
            }
        }
        if (present.size() < 2) {
            platformKey = "";
            platformCard.setVisibility(GONE);
            return;
        }
        if (!platformKey.isEmpty() && !present.contains(platformKey)) {
            platformKey = "";
        }
        platformCard.setVisibility(VISIBLE);
        List<String> keys = new ArrayList<>();
        keys.add("");
        keys.addAll(present);
        LinearLayout row = null;
        for (int i = 0; i < keys.size(); i++) {
            if (i % 4 == 0) {
                row = new LinearLayout(host);
                row.setOrientation(LinearLayout.HORIZONTAL);
                platformBox.addView(row, lp(-1, -2, 0, i == 0 ? 0 : 8, 0, 0));
            }
            row.addView(platformTile(keys.get(i)), weight(i % 4 == 0 ? 0 : 4, 0));
        }
        int rest = (4 - keys.size() % 4) % 4;
        for (int i = 0; i < rest && row != null; i++) {
            row.addView(new View(host), weight(4, 0));
        }
    }

    private View platformTile(final String key) {
        boolean all = key.isEmpty();
        String[] p = all ? null : platform(key);
        boolean on = platformKey.equals(key);
        LinearLayout tile = new LinearLayout(host);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setClickable(true);
        tile.setMinimumHeight(Ui.dp(host, 60.0f));
        int accent = all ? Ui.color(host, R.color.primary_text) : android.graphics.Color.parseColor(p[3]);
        android.graphics.drawable.GradientDrawable bg = Ui.shape(
                Ui.color(host, on ? R.color.primary_soft : R.color.chip), Ui.dp(host, 14.0f));
        if (on) {
            bg.setStroke(Ui.dp(host, 2.0f), Ui.color(host, R.color.primary));
        }
        tile.setBackground(Ui.ripple(host, bg, 14.0f));
        TextView glyph = Ui.text(host, all ? "★" : p[1], 16.0f, R.color.text, true);
        glyph.setTextColor(accent);
        glyph.setGravity(Gravity.CENTER);
        tile.addView(glyph);
        TextView name = Ui.text(host, all ? s(R.string.smm_all) : p[2], 11.0f, on ? R.color.primary_text : R.color.muted, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setGravity(Gravity.CENTER);
        tile.addView(name);
        tile.setOnClickListener(v -> {
            platformKey = platformKey.equals(key) ? "" : key;
            if (service != null && !platformKey.isEmpty() && !platformOf(service.name).equals(platformKey)) {
                service = null;
            }
            clearResult();
            renderPlatforms();
            refresh();
        });
        return tile;
    }

    // ---------- pickers (bottom sheets) ----------

    private void openPanelPicker() {
        List<String> labels = new ArrayList<>();
        int selected = 0;
        for (int i = 0; i < panels.size(); i++) {
            labels.add(panels.get(i).name);
            if (panel != null && panels.get(i).id.equals(panel.id)) {
                selected = i;
            }
        }
        openPicker(s(R.string.smm_pick_panel), labels, selected, idx -> {
            if (idx < 0 || idx >= panels.size()) {
                return;
            }
            SmmStore.Panel chosen = panels.get(idx);
            if (panel != null && chosen.id.equals(panel.id)) {
                return;
            }
            panel = chosen;
            service = null;
            platformKey = "";
            balanceRaw = null;
            balanceError = null;
            balanceValue = Double.NaN;
            loadServices();
            clearResult();
            renderPlatforms();
            refresh();
            refreshStats();
            fetchBalance();
            renderHistory();
        });
    }

    /** Service list with a search box: each row shows the ID, the name and your price per 1000. */
    private void openServiceSheet() {
        final List<SmmStore.Service> base = filtered();
        if (base.isEmpty()) {
            return;
        }
        LinearLayout box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(host, 20.0f);
        box.setPadding(pad, pad, pad, Ui.dp(host, 24.0f));
        box.addView(Ui.text(host, s(R.string.smm_pick_service), 18.0f, R.color.text, true), lp(-1, -2, 0, 0, 0, 10));

        final EditText search = field(s(R.string.smm_search_service));
        box.addView(search, lp(-1, -2, 0, 0, 0, 8));

        final LinearLayout list = new LinearLayout(host);
        list.setOrientation(LinearLayout.VERTICAL);
        final Dialog[] holder = new Dialog[1];
        final Runnable fill = () -> {
            list.removeAllViews();
            String q = search.getText().toString().trim().toLowerCase(Locale.US);
            int shown = 0;
            for (SmmStore.Service x : base) {
                if (!q.isEmpty() && !x.name.toLowerCase(Locale.US).contains(q) && !x.serviceId.contains(q)) {
                    continue;
                }
                list.addView(serviceRow(x, holder));
                list.addView(Ui.divider(host));
                shown++;
            }
            if (shown == 0) {
                list.addView(CardUi.label(host, s(R.string.smm_no_match), 14.0f, R.color.muted, false), lp(-1, -2, 0, 16, 0, 16));
            }
        };
        search.addTextChangedListener(watcher(fill));
        fill.run();

        ScrollView scroll = new ScrollView(host);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(list);
        int maxH = (int) (host.getResources().getDisplayMetrics().heightPixels * 0.5f);
        box.addView(scroll, new LinearLayout.LayoutParams(-1, Math.min(maxH, Ui.dp(host, 76.0f) * Math.max(1, base.size()))));
        holder[0] = Ui.sheet(host, box);
        if (holder[0].getWindow() != null) {
            holder[0].getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        holder[0].show();
    }

    private View serviceRow(final SmmStore.Service x, final Dialog[] holder) {
        boolean on = service != null && service.id.equals(x.id);
        LinearLayout row = new LinearLayout(host);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setClickable(true);
        int pad = Ui.dp(host, 10.0f);
        row.setPadding(pad, pad, pad, pad);
        if (on) {
            row.setBackground(Ui.shape(Ui.color(host, R.color.primary_soft), Ui.dp(host, 12.0f)));
        }

        LinearLayout top = new LinearLayout(host);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.addView(Ui.pill(host, x.serviceId, R.color.primary_light, R.color.primary_text));
        TextView name = Ui.text(host, x.name, 15.0f, on ? R.color.primary_text : R.color.text, true);
        LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
        nameParams.leftMargin = Ui.dp(host, 8.0f);
        top.addView(name, nameParams);
        row.addView(top);

        String info = s(R.string.smm_per_1000, x.price);
        if (x.min > 0 || x.max > 0) {
            info += "  ·  " + s(R.string.smm_min_max, String.valueOf(x.min > 0 ? x.min : 1), x.max > 0 ? String.valueOf(x.max) : "-");
        }
        row.addView(CardUi.label(host, info, 12.0f, R.color.muted, false), lp(-1, -2, 0, 6, 0, 0));
        row.setOnClickListener(v -> {
            if (holder[0] != null) {
                holder[0].dismiss();
            }
            service = x;
            clearResult();
            refresh();
        });
        return row;
    }

    private void openPicker(String title, List<String> labels, int selected, final Pick pick) {
        LinearLayout box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(host, 20.0f);
        box.setPadding(pad, pad, pad, Ui.dp(host, 28.0f));
        box.addView(Ui.text(host, title, 18.0f, R.color.text, true), lp(-1, -2, 0, 0, 0, 10));

        LinearLayout list = new LinearLayout(host);
        list.setOrientation(LinearLayout.VERTICAL);
        final Dialog[] holder = new Dialog[1];
        for (int i = 0; i < labels.size(); i++) {
            final int idx = i;
            boolean on = i == selected;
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

    // ---------- state ----------

    private void loadServices() {
        services = panel == null ? new ArrayList<>() : SmmStore.services(host, panel.id);
        if (service != null) {
            boolean found = false;
            for (SmmStore.Service x : services) {
                if (x.id.equals(service.id)) {
                    found = true;
                }
            }
            if (!found) {
                service = null;
            }
        }
    }

    /** Orders and total spent for the chosen panel, using your own prices. */
    private void refreshStats() {
        int count = 0;
        double spent = 0;
        for (SmmStore.Order o : SmmStore.orders(host)) {
            if (panel != null && !panel.id.equals(o.panelId)) {
                continue;
            }
            if (SmmStore.ORDERED.equals(o.status)) {
                count++;
                spent += parseDouble(o.price, 0) * o.qty / 1000.0;
            }
        }
        ordersText.setText(String.format(Locale.US, "%,d", count));
        spentText.setText("৳ " + String.format(Locale.US, "%,.2f", spent));
    }

    private void refresh() {
        boolean has = !panels.isEmpty();
        noPanelText.setVisibility(has ? GONE : VISIBLE);
        panelPick.setVisibility(panels.size() > 1 ? VISIBLE : GONE);
        panelNameText.setText(panel == null ? "—" : panel.name);
        if (panel != null) {
            panelPick.setText(panel.name);
        }

        boolean hasSvc = !services.isEmpty();
        noServiceText.setVisibility(has && !hasSvc ? VISIBLE : GONE);
        servicePick.setVisibility(hasSvc ? VISIBLE : GONE);
        serviceLabel.setVisibility(hasSvc ? VISIBLE : GONE);
        ((View) servicePick.getParent()).setVisibility(has ? VISIBLE : GONE);
        servicePick.setText(service != null ? service.serviceId + "  ·  " + service.name : s(R.string.smm_pick_service));

        boolean picked = service != null;
        formRest.setVisibility(picked ? VISIBLE : GONE);

        List<String> links = parseLinks(linksField.getText().toString());
        int count = links.size();
        if (mass() && count > 0) {
            linkCount.setText(s(R.string.smm_links_detected, count));
        } else if (!mass() && count > 1) {
            linkCount.setText(s(R.string.smm_use_mass));
        } else {
            linkCount.setText("");
        }

        long q = parseLong(qtyField.getText().toString().trim(), -1);
        boolean qtyOk = picked && qtyValid(service, q);
        boolean linksOk = mass() ? count > 0 : count == 1;
        if (picked) {
            rangeText.setText(s(R.string.smm_min_max, String.valueOf(minOf(service)), service.max > 0 ? String.valueOf(service.max) : "-"));
            if (qtyOk && count > 0) {
                double total = parseDouble(service.price, 0) * q * count / 1000.0;
                chargeText.setText("৳ " + String.format(Locale.US, "%,.2f", total));
            } else {
                chargeText.setText("—");
            }
        }
        boolean valid = picked && qtyOk && linksOk && !placing;
        placeBtn.setEnabled(valid);
        placeBtn.setAlpha(valid || placing ? 1.0f : 0.5f);
        placeBtn.setText(placing ? s(R.string.smm_placing)
                : (mass() && count > 1 ? s(R.string.smm_place_order_n, count) : s(R.string.smm_submit)));
        showBalance();
    }

    private void showBalance() {
        curToggle.setVisibility(GONE);
        heroRefresh.setVisibility(panel == null ? GONE : VISIBLE);
        if (panel == null) {
            heroAmount.setText("—");
            heroHint.setText(s(R.string.smm_balance_label));
            return;
        }
        heroRefresh.setEnabled(!checkingBalance && panel.hasKey());
        if (!panel.hasKey()) {
            heroAmount.setText("—");
            heroHint.setText(s(R.string.smm_need_key));
        } else if (checkingBalance) {
            heroAmount.setText("…");
            heroHint.setText(s(R.string.smm_checking));
        } else if (balanceError != null) {
            heroAmount.setText("—");
            heroHint.setText(balanceError);
        } else if (balanceRaw == null) {
            heroAmount.setText("—");
            heroHint.setText(s(R.string.smm_balance_unknown));
        } else if (Double.isNaN(balanceValue)) {
            heroAmount.setText("—");
            heroHint.setText(s(R.string.smm_balance_unreadable));
        } else {
            heroAmount.setText(showBdt
                    ? "৳ " + String.format(Locale.US, "%,.2f", balanceValue * SmmStore.usdRate(host))
                    : "$ " + String.format(Locale.US, "%,.4f", balanceValue));
            heroHint.setText(s(R.string.smm_balance_label));
            curToggle.setText(showBdt ? "BDT" : "USD");
            curToggle.setVisibility(VISIBLE);
        }
    }

    private void fetchBalance() {
        final SmmStore.Panel p = panel;
        if (p == null || !p.hasKey() || checkingBalance) {
            showBalance();
            return;
        }
        checkingBalance = true;
        showBalance();
        final String key = SmmStore.key(p);
        BgWork.run(() -> {
            String raw = null;
            String err = null;
            try {
                raw = SmmApi.balance(p.url, key);
            } catch (SmmApi.ApiException e) {
                err = errorText(e);
            }
            final String r = raw;
            final String er = err;
            final double value = leadingNumber(r);
            ui.post(() -> {
                checkingBalance = false;
                if (host.isFinishing()) {
                    return;
                }
                if (panel == p) {
                    balanceRaw = r;
                    balanceValue = value;
                    balanceError = er;
                }
                showBalance();
            });
        });
    }

    // ---------- ordering ----------

    private void placeOrder() {
        final SmmStore.Panel p = panel;
        final SmmStore.Service s = service;
        if (placing || p == null || s == null) {
            return;
        }
        final List<String> links = parseLinks(linksField.getText().toString());
        final long q = parseLong(qtyField.getText().toString().trim(), -1);
        if (links.isEmpty() || !qtyValid(s, q) || (!mass() && links.size() != 1)) {
            return;
        }
        if (links.size() > MAX_BATCH) {
            showText(s(R.string.smm_too_many_links, MAX_BATCH));
            return;
        }
        String typedPhone = phoneField.getText().toString().trim();
        final String phone = typedPhone.isEmpty() ? "" : LinksActivity.fullNumber(typedPhone);
        if (!phone.isEmpty() && phone.length() < 11) {
            showText(s(R.string.smm_bad_phone));
            return;
        }
        if (!p.hasKey()) {
            showText(s(R.string.smm_need_key));
            return;
        }
        placing = true;
        refresh();
        final String key = SmmStore.key(p);
        final Context app = host.getApplicationContext();
        final int qty = (int) q;
        BgWork.run(() -> {
            int outcome;
            List<String> ids = new ArrayList<>();
            int failed = 0;
            int unsure = 0;
            String firstErr = null;
            String balNow = null;
            String errText = null;
            try {
                String bal = SmmApi.balance(p.url, key);
                balNow = bal;
                double amount = leadingNumber(bal);
                if (Double.isNaN(amount) || amount <= 0) {
                    outcome = OUT_NO_BALANCE;
                } else {
                    for (String link : links) {
                        SmmStore.Order order = SmmStore.addOrder(app, p, s, link, qty, phone);
                        try {
                            String pid = SmmApi.order(p.url, key, s.serviceId, link, qty);
                            SmmStore.setResult(app, order.id, SmmStore.ORDERED, pid);
                            ids.add(pid);
                        } catch (SmmApi.ApiException inner) {
                            SmmStore.setResult(app, order.id, inner.uncertain ? SmmStore.UNKNOWN : SmmStore.FAILED, null);
                            if (inner.uncertain) {
                                unsure++;
                            } else {
                                failed++;
                            }
                            if (firstErr == null) {
                                firstErr = errorText(inner);
                            }
                        }
                    }
                    outcome = OUT_DONE;
                }
            } catch (SmmApi.ApiException e) {
                errText = errorText(e);
                outcome = OUT_BALANCE_ERROR;
            }
            final int oc = outcome;
            final List<String> done = ids;
            final int fFailed = failed;
            final int fUnsure = unsure;
            final String fErr = firstErr;
            final String fBal = balNow;
            final String fText = errText;
            ui.post(() -> {
                placing = false;
                if (host.isFinishing()) {
                    return;
                }
                if (oc == OUT_DONE) {
                    showBulkResult(done, fFailed + fUnsure, fErr, phone);
                    if (!done.isEmpty()) {
                        linksField.setText("");
                        qtyField.setText("");
                    }
                    refreshStats();
                    fetchBalance();
                    renderHistory();
                } else if (oc == OUT_NO_BALANCE) {
                    balanceRaw = fBal;
                    balanceValue = leadingNumber(fBal);
                    balanceError = null;
                    showText(s(R.string.smm_load_balance));
                } else {
                    showText(fText);
                }
                refresh();
            });
        });
    }

    private void showBulkResult(List<String> ids, int notPlaced, String firstErr, String phone) {
        resultCard.removeAllViews();
        boolean allOk = notPlaced == 0 && !ids.isEmpty();
        resultCard.setBackground(Ui.shape(Ui.color(host, allOk ? R.color.success_soft : R.color.danger_soft), Ui.dp(host, 18.0f)));
        int pad = Ui.dp(host, 16.0f);
        resultCard.setPadding(pad, pad, pad, pad);

        if (ids.isEmpty()) {
            resultCard.addView(CardUi.label(host, s(R.string.smm_order_not_confirmed), 16.0f, R.color.danger, true));
        } else {
            resultCard.addView(CardUi.label(host, s(R.string.smm_bulk_done, ids.size()), 16.0f,
                    allOk ? R.color.success : R.color.text, true));
        }
        if (notPlaced > 0) {
            resultCard.addView(CardUi.label(host, s(R.string.smm_bulk_failed, notPlaced, firstErr == null ? "" : firstErr),
                    13.0f, R.color.danger, false), lp(-1, -2, 0, 6, 0, 0));
        }
        for (String id : ids) {
            LinearLayout row = new LinearLayout(host);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(CardUi.label(host, id, 16.0f, R.color.text, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
            row.addView(copyButton(id));
            resultCard.addView(row, lp(-1, -2, 0, 4, 0, 0));
        }
        if (!ids.isEmpty()) {
            LinearLayout actions = new LinearLayout(host);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            final String all = String.join("\n", ids);
            TextView copyAll = Ui.tonalButton(host, s(R.string.smm_copy_all));
            copyAll.setOnClickListener(v -> copyText(all));
            actions.addView(copyAll, weight(0, 8));
            if (!phone.isEmpty()) {
                TextView wa = Ui.tonalButton(host, s(R.string.smm_wa_submitted));
                final String joined = String.join(", ", ids);
                wa.setOnClickListener(v -> openWhatsApp(phone, s(R.string.order_submitted_msg, joined)));
                actions.addView(wa, weight(0, 0));
            }
            resultCard.addView(actions, lp(-1, -2, 0, 12, 0, 0));
        }
        resultCard.setVisibility(VISIBLE);
    }

    private void clearResult() {
        resultCard.removeAllViews();
        resultCard.setVisibility(GONE);
    }

    // ---------- history ----------

    private void renderHistory() {
        if (historyList == null) {
            return;
        }
        historyList.removeAllViews();
        List<SmmStore.Order> all = SmmStore.orders(host);
        int shown = 0;
        for (SmmStore.Order o : all) {
            if (panel != null && !panel.id.equals(o.panelId)) {
                continue;
            }
            if (!matches(o)) {
                continue;
            }
            if (shown++ >= MAX_HISTORY) {
                break;
            }
            historyList.addView(orderCard(o), lp(-1, -2, 0, 0, 0, 10));
        }
        historyEmpty.setVisibility(shown == 0 ? VISIBLE : GONE);
        historyRefreshBtn.setEnabled(!refreshing);
    }

    private boolean matches(SmmStore.Order o) {
        if (FILTER_ALL.equals(filter)) {
            return true;
        }
        if (FILTER_OK.equals(filter)) {
            return SmmStore.ORDERED.equals(o.status);
        }
        if (FILTER_FAILED.equals(filter)) {
            return SmmStore.FAILED.equals(o.status);
        }
        return !SmmStore.ORDERED.equals(o.status) && !SmmStore.FAILED.equals(o.status);
    }

    private View orderCard(final SmmStore.Order o) {
        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.card(host, 16.0f));
        int pad = Ui.dp(host, 14.0f);
        card.setPadding(pad, pad, pad, pad);

        LinearLayout top = new LinearLayout(host);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(CardUi.label(host, o.serviceName, 15.0f, R.color.text, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        top.addView(statusPill(o));
        card.addView(top);

        String when = new SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(new Date(o.createdAt));
        card.addView(CardUi.label(host, s(R.string.smm_summary_qty, String.valueOf(o.qty)) + "  ·  " + when,
                12.0f, R.color.muted, false), lp(-1, -2, 0, 6, 0, 0));

        LinearLayout idRow = new LinearLayout(host);
        idRow.setOrientation(LinearLayout.HORIZONTAL);
        idRow.setGravity(Gravity.CENTER_VERTICAL);
        String idText = o.panelOrderId != null ? s(R.string.smm_order_id) + ": " + o.panelOrderId : s(R.string.smm_no_order_id);
        idRow.addView(CardUi.label(host, idText, 13.0f, R.color.text, false), new LinearLayout.LayoutParams(0, -2, 1.0f));
        if (o.panelOrderId != null) {
            idRow.addView(copyButton(o.panelOrderId));
        }
        card.addView(idRow, lp(-1, -2, 0, 8, 0, 0));

        if (o.phone != null && !o.phone.isEmpty() && o.panelOrderId != null) {
            LinearLayout wa = new LinearLayout(host);
            wa.setOrientation(LinearLayout.HORIZONTAL);
            TextView sent = Ui.tonalButton(host, s(R.string.smm_wa_submitted));
            sent.setOnClickListener(v -> openWhatsApp(o.phone, s(R.string.order_submitted_msg, o.panelOrderId)));
            wa.addView(sent, weight(0, 8));
            if (isCompleted(o)) {
                TextView done = Ui.tonalButton(host, s(R.string.smm_wa_completed));
                done.setOnClickListener(v -> openWhatsApp(o.phone, s(R.string.order_completed_msg, o.panelOrderId)));
                wa.addView(done, weight(0, 0));
            }
            card.addView(wa, lp(-1, -2, 0, 10, 0, 0));
        }
        return card;
    }

    private boolean isCompleted(SmmStore.Order o) {
        return o.lastStatus != null && o.lastStatus.toLowerCase(Locale.US).contains("complet");
    }

    /** Shows the panel's progress as plain words; the raw panel text is never shown. */
    private TextView statusPill(SmmStore.Order o) {
        String text;
        int bg;
        int fg;
        if (SmmStore.FAILED.equals(o.status)) {
            text = s(R.string.smm_status_failed);
            bg = R.color.danger_soft;
            fg = R.color.danger;
        } else if (SmmStore.PENDING.equals(o.status) || SmmStore.UNKNOWN.equals(o.status)) {
            text = s(R.string.smm_status_unknown);
            bg = R.color.warn_soft;
            fg = R.color.warn;
        } else {
            String ls = o.lastStatus == null ? "" : o.lastStatus.toLowerCase(Locale.US);
            if (ls.contains("complet")) {
                text = s(R.string.smm_done);
                bg = R.color.success_soft;
                fg = R.color.success;
            } else if (ls.contains("cancel") || ls.contains("refund") || ls.contains("fail")) {
                text = s(R.string.smm_canceled);
                bg = R.color.danger_soft;
                fg = R.color.danger;
            } else if (ls.contains("partial")) {
                text = s(R.string.smm_partial);
                bg = R.color.warn_soft;
                fg = R.color.warn;
            } else if (ls.isEmpty()) {
                text = s(R.string.smm_status_ordered);
                bg = R.color.success_soft;
                fg = R.color.success;
            } else {
                text = s(R.string.smm_in_progress);
                bg = R.color.primary_soft;
                fg = R.color.primary_text;
            }
        }
        return Ui.pill(host, text, bg, fg);
    }

    private TextView copyButton(final String value) {
        TextView copy = Ui.textButton(host, s(R.string.smm_copy), R.color.primary);
        copy.setOnClickListener(v -> copyText(value));
        return copy;
    }

    private void copyText(String value) {
        ClipboardManager cm = (ClipboardManager) host.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("order id", value));
            showText(s(R.string.smm_copied));
        }
    }

    private void openWhatsApp(String phone, String message) {
        try {
            String url = "https://wa.me/" + phone + "?text=" + URLEncoder.encode(message, "UTF-8");
            host.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            showText(s(R.string.no_browser));
        }
    }

    private void refreshStatuses() {
        if (refreshing) {
            return;
        }
        final List<SmmStore.Order> targets = new ArrayList<>();
        for (SmmStore.Order o : SmmStore.orders(host)) {
            if (o.panelOrderId != null && o.panelId != null) {
                targets.add(o);
            }
        }
        if (targets.isEmpty()) {
            showText(s(R.string.smm_no_order_id));
            return;
        }
        refreshing = true;
        renderHistory();
        final List<SmmStore.Panel> all = SmmStore.panels(host);
        final Context app = host.getApplicationContext();
        BgWork.run(() -> {
            int updated = 0;
            for (SmmStore.Order o : targets) {
                SmmStore.Panel p = SmmStore.findPanel(all, o.panelId);
                if (p == null || !p.hasKey()) {
                    continue;
                }
                try {
                    JSONObject st = SmmApi.status(p.url, SmmStore.key(p), o.panelOrderId);
                    String raw = st.optString("status");
                    if (!raw.isEmpty()) {
                        SmmStore.setLastStatus(app, o.id, raw);
                        updated++;
                    }
                } catch (SmmApi.ApiException e) {
                    // keep the last known status
                }
            }
            final int done = updated;
            ui.post(() -> {
                refreshing = false;
                if (host.isFinishing()) {
                    return;
                }
                showText(s(R.string.smm_refreshed, done));
                renderHistory();
            });
        });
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

    private void showText(String text) {
        Toast.makeText(host, text, Toast.LENGTH_LONG).show();
    }

    private String errorText(SmmApi.ApiException e) {
        if (e.kind == SmmApi.NETWORK) {
            return s(R.string.smm_error_network);
        }
        return s(R.string.smm_panel_said, e.getMessage());
    }

    private String s(int id) {
        return host.getString(id);
    }

    private String s(int id, Object... args) {
        return host.getString(id, args);
    }

    private static boolean linkValid(String link) {
        return link.startsWith("http://") || link.startsWith("https://");
    }

    private static long minOf(SmmStore.Service s) {
        return s.min > 0 ? s.min : 1;
    }

    private static boolean qtyValid(SmmStore.Service s, long q) {
        if (s == null) {
            return false;
        }
        return q >= minOf(s) && (s.max <= 0 || q <= s.max);
    }

    private static double leadingNumber(String raw) {
        if (raw == null) {
            return Double.NaN;
        }
        String[] parts = raw.trim().split("\\s+");
        if (parts.length == 0) {
            return Double.NaN;
        }
        return parseDouble(parts[0], Double.NaN);
    }

    private static long parseLong(String s, long fallback) {
        try {
            return Long.parseLong(s.trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    private static double parseDouble(String s, double fallback) {
        try {
            return Double.parseDouble(s.trim());
        } catch (Exception e) {
            return fallback;
        }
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
