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
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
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
 * The Panel section on the main screen: balance (USD or BDT), new order for one or many links,
 * and order history. The API/panel details are kept out of this screen.
 */
final class SmmPanelView extends ScrollView {
    private static final int OUT_DONE = 1;
    private static final int OUT_NO_BALANCE = 2;
    private static final int OUT_BALANCE_ERROR = 3;
    private static final int MAX_BATCH = 100;

    private static final String SECTION_ORDER = "order";
    private static final String SECTION_HISTORY = "history";
    private static final String FILTER_ALL = "all";
    private static final String FILTER_OK = "ordered";
    private static final String FILTER_FAILED = "failed";
    private static final String FILTER_CHECK = "check";
    private static final int MAX_HISTORY = 100;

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
    private boolean placing;
    private boolean checkingBalance;
    private boolean refreshing;
    private boolean showBdt;
    private String balanceRaw;
    private String balanceError;
    private double balanceValue = Double.NaN;
    private String section = SECTION_ORDER;
    private String filter = FILTER_ALL;

    private TextView panelPick;
    private TextView noPanelText;
    private TextView heroAmount;
    private TextView heroHint;
    private TextView heroRefresh;
    private TextView curUsd;
    private TextView curBdt;
    private TextView segOrder;
    private TextView segHistory;
    private LinearLayout orderPane;
    private LinearLayout historyPane;
    private TextView servicePick;
    private TextView noServiceText;
    private LinearLayout linkBox;
    private EditText linksField;
    private TextView linkCount;
    private EditText qtyField;
    private EditText phoneField;
    private TextView estimateText;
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

        content.addView(buildHero(), lp(-1, -2, 0, 0, 0, 12));
        content.addView(buildSegments(), lp(-1, -2, 0, 0, 0, 14));
        orderPane = buildOrderPane();
        content.addView(orderPane, lp(-1, -2, 0, 0, 0, 0));
        historyPane = buildHistoryPane();
        content.addView(historyPane, lp(-1, -2, 0, 0, 0, 0));

        select(SECTION_ORDER);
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
        refresh();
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
        t.setBackground(Ui.shape(Ui.color(host, R.color.surface), Ui.dp(host, 14.0f)));
        t.setCompoundDrawablesWithIntrinsicBounds(0, 0, android.R.drawable.arrow_down_float, 0);
        t.setCompoundDrawablePadding(Ui.dp(host, 8.0f));
        t.setClickable(true);
        return t;
    }

    private LinearLayout buildHero() {
        LinearLayout hero = new LinearLayout(host);
        hero.setOrientation(LinearLayout.VERTICAL);
        android.graphics.drawable.GradientDrawable grad = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{Ui.color(host, R.color.primary), Ui.color(host, R.color.primary_text)});
        grad.setCornerRadius(Ui.dp(host, 20.0f));
        hero.setBackground(grad);
        int pad = Ui.dp(host, 16.0f);
        hero.setPadding(pad, Ui.dp(host, 14.0f), pad, Ui.dp(host, 14.0f));

        LinearLayout top = new LinearLayout(host);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout left = new LinearLayout(host);
        left.setOrientation(LinearLayout.VERTICAL);
        TextView label = Ui.text(host, s(R.string.smm_balance_label), 12.0f, R.color.on_primary, false);
        label.setAlpha(0.85f);
        left.addView(label);
        heroAmount = Ui.text(host, "", 20.0f, R.color.on_primary, true);
        left.addView(heroAmount);
        heroHint = Ui.text(host, "", 12.0f, R.color.on_primary, false);
        heroHint.setAlpha(0.9f);
        left.addView(heroHint);
        top.addView(left, new LinearLayout.LayoutParams(0, -2, 1.0f));

        heroRefresh = Ui.tonalButton(host, s(R.string.smm_check_balance));
        heroRefresh.setOnClickListener(v -> fetchBalance());
        top.addView(heroRefresh);
        hero.addView(top);

        LinearLayout currencies = new LinearLayout(host);
        currencies.setOrientation(LinearLayout.HORIZONTAL);
        curUsd = currencyChip("USD", false);
        curBdt = currencyChip(s(R.string.smm_currency_bdt), true);
        currencies.addView(curUsd, lp(-2, -2, 0, 0, 8, 0));
        currencies.addView(curBdt, lp(-2, -2, 0, 0, 0, 0));
        hero.addView(currencies, lp(-2, -2, 0, 10, 0, 0));
        styleCurrency();
        return hero;
    }

    private TextView currencyChip(String text, final boolean bdt) {
        TextView t = Ui.text(host, text, 12.0f, R.color.on_primary, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Ui.dp(host, 12.0f), Ui.dp(host, 4.0f), Ui.dp(host, 12.0f), Ui.dp(host, 4.0f));
        t.setClickable(true);
        t.setOnClickListener(v -> {
            showBdt = bdt;
            styleCurrency();
            showBalance();
        });
        return t;
    }

    private void styleCurrency() {
        curUsd.setAlpha(showBdt ? 0.6f : 1.0f);
        curBdt.setAlpha(showBdt ? 1.0f : 0.6f);
    }

    private LinearLayout buildSegments() {
        LinearLayout seg = new LinearLayout(host);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setBackground(Ui.shape(Ui.color(host, R.color.chip), Ui.dp(host, 14.0f)));
        seg.setPadding(Ui.dp(host, 4.0f), Ui.dp(host, 4.0f), Ui.dp(host, 4.0f), Ui.dp(host, 4.0f));
        segOrder = segment(s(R.string.smm_tab_order));
        segHistory = segment(s(R.string.smm_tab_history));
        segOrder.setOnClickListener(v -> select(SECTION_ORDER));
        segHistory.setOnClickListener(v -> select(SECTION_HISTORY));
        seg.addView(segOrder, weight(4, 0));
        seg.addView(segHistory, weight(0, 4));
        return seg;
    }

    private TextView segment(String text) {
        TextView t = Ui.text(host, text, 14.0f, R.color.muted, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, Ui.dp(host, 10.0f), 0, Ui.dp(host, 10.0f));
        t.setClickable(true);
        return t;
    }

    private void select(String which) {
        section = which;
        boolean order = SECTION_ORDER.equals(which);
        style(segOrder, order);
        style(segHistory, !order);
        if (orderPane != null) {
            orderPane.setVisibility(order ? VISIBLE : GONE);
        }
        if (historyPane != null) {
            historyPane.setVisibility(order ? GONE : VISIBLE);
        }
        if (!order) {
            renderHistory();
        }
    }

    private void style(TextView t, boolean on) {
        t.setTextColor(Ui.color(host, on ? R.color.primary_text : R.color.muted));
        t.setBackground(Ui.shape(Ui.color(host, on ? R.color.surface : R.color.chip), Ui.dp(host, 10.0f)));
    }

    private LinearLayout buildOrderPane() {
        LinearLayout pane = new LinearLayout(host);
        pane.setOrientation(LinearLayout.VERTICAL);

        servicePick = pickerRow();
        servicePick.setText(s(R.string.smm_pick_service));
        servicePick.setOnClickListener(v -> openServicePicker());
        pane.addView(servicePick, lp(-1, -2, 0, 0, 0, 0));
        noServiceText = CardUi.label(host, s(R.string.smm_no_services_yet), 14.0f, R.color.muted, false);
        pane.addView(noServiceText, lp(-1, -2, 0, 10, 0, 0));

        linkBox = new LinearLayout(host);
        linkBox.setOrientation(LinearLayout.VERTICAL);
        linkBox.setBackground(Ui.card(host, 18.0f));
        int pad = Ui.dp(host, 16.0f);
        linkBox.setPadding(pad, pad, pad, pad);

        linksField = field(s(R.string.smm_links_hint));
        linksField.setSingleLine(false);
        linksField.setMinLines(3);
        linksField.setGravity(Gravity.TOP);
        linksField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_VARIATION_URI);
        linksField.addTextChangedListener(watcher());
        linkBox.addView(linksField, lp(-1, -2, 0, 0, 0, 0));

        linkCount = CardUi.label(host, "", 12.0f, R.color.muted, false);
        linkBox.addView(linkCount, lp(-1, -2, 0, 6, 0, 0));

        qtyField = field(s(R.string.smm_quantity));
        qtyField.setInputType(InputType.TYPE_CLASS_NUMBER);
        qtyField.addTextChangedListener(watcher());
        linkBox.addView(qtyField, lp(-1, -2, 0, 12, 0, 0));

        phoneField = field(s(R.string.smm_phone_optional));
        phoneField.setInputType(InputType.TYPE_CLASS_PHONE);
        linkBox.addView(phoneField, lp(-1, -2, 0, 10, 0, 0));

        estimateText = CardUi.label(host, "", 14.0f, R.color.primary_text, true);
        linkBox.addView(estimateText, lp(-1, -2, 0, 12, 0, 0));
        pane.addView(linkBox, lp(-1, -2, 0, 12, 0, 0));

        placeBtn = Ui.primaryButton(host, "", R.color.primary);
        placeBtn.setOnClickListener(v -> placeOrder());
        pane.addView(placeBtn, lp(-1, Ui.dp(host, 52.0f), 0, 12, 0, 0));

        resultCard = new LinearLayout(host);
        resultCard.setOrientation(LinearLayout.VERTICAL);
        resultCard.setVisibility(GONE);
        pane.addView(resultCard, lp(-1, -2, 0, 12, 0, 0));
        return pane;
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
            filters.addView(t, weight(i == 0 ? 0 : 6, i == filterViews.length - 1 ? 0 : 0));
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
            filterViews[i].setBackground(Ui.shape(Ui.color(host, on ? R.color.surface : R.color.chip), Ui.dp(host, 10.0f)));
        }
        renderHistory();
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
            balanceRaw = null;
            balanceError = null;
            balanceValue = Double.NaN;
            loadServices();
            clearResult();
            refresh();
            fetchBalance();
            renderHistory();
        });
    }

    private void openServicePicker() {
        if (services.isEmpty()) {
            return;
        }
        List<String> labels = new ArrayList<>();
        int selected = -1;
        for (int i = 0; i < services.size(); i++) {
            labels.add(services.get(i).name);
            if (service != null && services.get(i).id.equals(service.id)) {
                selected = i;
            }
        }
        openPicker(s(R.string.smm_pick_service), labels, selected, idx -> {
            if (idx < 0 || idx >= services.size()) {
                return;
            }
            service = services.get(idx);
            clearResult();
            refresh();
        });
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

    private void refresh() {
        boolean has = !panels.isEmpty();
        noPanelText.setVisibility(has ? GONE : VISIBLE);
        panelPick.setVisibility(panels.size() > 1 ? VISIBLE : GONE);
        if (panel != null) {
            panelPick.setText(panel.name);
        }

        boolean hasSvc = !services.isEmpty();
        noServiceText.setVisibility(has && !hasSvc ? VISIBLE : GONE);
        servicePick.setVisibility(hasSvc ? VISIBLE : GONE);
        servicePick.setText(service != null ? service.name : s(R.string.smm_pick_service));

        boolean picked = service != null;
        linkBox.setVisibility(picked ? VISIBLE : GONE);
        int count = parseLinks(linksField.getText().toString()).size();
        linkCount.setText(count > 0 ? s(R.string.smm_links_detected, count) : "");

        if (picked) {
            qtyField.setHint(s(R.string.smm_qty_range, String.valueOf(minOf(service)), service.max > 0 ? String.valueOf(service.max) : "-"));
        }
        boolean hasLinks = picked && count > 0;
        qtyField.setVisibility(hasLinks ? VISIBLE : GONE);

        long q = parseLong(qtyField.getText().toString().trim(), -1);
        boolean qtyOk = hasLinks && qtyValid(service, q);
        phoneField.setVisibility(qtyOk ? VISIBLE : GONE);
        estimateText.setVisibility(qtyOk ? VISIBLE : GONE);
        if (qtyOk) {
            double total = parseDouble(service.price, 0) * q * count / 1000.0;
            estimateText.setText(s(R.string.smm_estimate, String.format(Locale.US, "%,.2f", total)));
        }
        placeBtn.setVisibility(qtyOk ? VISIBLE : GONE);
        placeBtn.setEnabled(!placing);
        placeBtn.setText(placing ? s(R.string.smm_placing) : s(R.string.smm_place_order_n, count));
        showBalance();
    }

    private void showBalance() {
        if (panel == null) {
            heroAmount.setText("—");
            heroHint.setText(s(R.string.smm_add_panel_hint));
            heroRefresh.setVisibility(GONE);
            return;
        }
        heroRefresh.setVisibility(VISIBLE);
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
            heroHint.setText(balanceValue > 0
                    ? s(R.string.smm_ready_to_order)
                    : s(R.string.smm_load_balance));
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
        if (links.isEmpty() || !qtyValid(s, q)) {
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

        if (!o.phone.isEmpty() && o.panelOrderId != null) {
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

    private TextWatcher watcher() {
        return new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence cs, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence cs, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable e) {
                refresh();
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
