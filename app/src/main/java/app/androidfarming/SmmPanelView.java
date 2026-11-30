package app.androidfarming;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import org.json.JSONObject;

/**
 * The Panel section on the main screen: balance card, new order (service → link → quantity → place),
 * and order history with status filters. Shown first when the app opens.
 */
final class SmmPanelView extends ScrollView {
    private static final int OUT_OK = 1;
    private static final int OUT_NO_BALANCE = 2;
    private static final int OUT_BALANCE_ERROR = 3;
    private static final int OUT_FAILED = 4;
    private static final int OUT_UNCERTAIN = 5;

    private static final String SECTION_ORDER = "order";
    private static final String SECTION_HISTORY = "history";
    private static final String FILTER_ALL = "all";
    private static final String FILTER_OK = "ordered";
    private static final String FILTER_FAILED = "failed";
    private static final String FILTER_CHECK = "check";
    private static final int MAX_HISTORY = 100;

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
    private String balanceRaw;
    private String balanceError;
    private double balanceValue = Double.NaN;
    private String section = SECTION_ORDER;
    private String filter = FILTER_ALL;

    private Spinner panelSpinner;
    private TextView noPanelText;
    private LinearLayout heroCard;
    private TextView heroLabel;
    private TextView heroAmount;
    private TextView heroHint;
    private TextView heroRefresh;
    private TextView segOrder;
    private TextView segHistory;
    private LinearLayout orderPane;
    private LinearLayout historyPane;
    private Spinner serviceSpinner;
    private TextView noServiceText;
    private TextView serviceInfo;
    private LinearLayout linkBox;
    private EditText linkField;
    private EditText qtyField;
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
        content.setPadding(side, Ui.dp(host, 14.0f), side, Ui.dp(host, 32.0f));
        addView(content, new ScrollView.LayoutParams(-1, -2));

        panelSpinner = spinner();
        content.addView(panelSpinner, lp(-1, -2, 0, 12, 0, 0));
        noPanelText = CardUi.label(host, s(R.string.smm_no_panels_yet), 14.0f, R.color.muted, false);
        content.addView(noPanelText, lp(-1, -2, 0, 16, 0, 0));

        content.addView(buildHero(), lp(-1, -2, 0, 14, 0, 0));
        content.addView(buildSegments(), lp(-1, -2, 0, 16, 0, 0));

        orderPane = buildOrderPane();
        content.addView(orderPane, lp(-1, -2, 0, 14, 0, 0));
        historyPane = buildHistoryPane();
        content.addView(historyPane, lp(-1, -2, 0, 14, 0, 0));

        panelSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position < 0 || position >= panels.size()) {
                    return;
                }
                SmmStore.Panel chosen = panels.get(position);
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
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        serviceSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                SmmStore.Service chosen = position > 0 && position - 1 < services.size() ? services.get(position - 1) : null;
                if (chosen == null && service == null) {
                    return;
                }
                if (chosen != null && service != null && chosen.id.equals(service.id)) {
                    return;
                }
                service = chosen;
                clearResult();
                refresh();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        select(SECTION_ORDER);
        setFilter(FILTER_ALL);
    }

    /** Called each time the Panel section is opened: reloads panels, services, balance and history. */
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
            List<String> labels = new ArrayList<>();
            for (SmmStore.Panel p : panels) {
                labels.add(p.name);
            }
            panelSpinner.setAdapter(adapter(labels));
            panelSpinner.setSelection(idx, false);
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

    private LinearLayout title() {
        LinearLayout box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, Ui.dp(host, 4.0f), 0, 0);
        box.addView(Ui.text(host, s(R.string.smm_order_page_title), 26.0f, R.color.text, true));
        box.addView(CardUi.label(host, s(R.string.smm_section_subtitle), 13.0f, R.color.muted, false), lp(-1, -2, 0, 2, 0, 0));
        return box;
    }

    private LinearLayout buildHero() {
        heroCard = new LinearLayout(host);
        heroCard.setOrientation(LinearLayout.HORIZONTAL);
        heroCard.setGravity(Gravity.CENTER_VERTICAL);
        heroCard.setBackground(Ui.shape(Ui.color(host, R.color.primary), Ui.dp(host, 16.0f)));
        int pad = Ui.dp(host, 14.0f);
        heroCard.setPadding(pad, Ui.dp(host, 12.0f), pad, Ui.dp(host, 12.0f));

        LinearLayout left = new LinearLayout(host);
        left.setOrientation(LinearLayout.VERTICAL);
        heroLabel = Ui.text(host, s(R.string.smm_balance_label), 12.0f, R.color.on_primary, false);
        heroLabel.setAlpha(0.85f);
        left.addView(heroLabel);
        heroAmount = Ui.text(host, "", 20.0f, R.color.on_primary, true);
        left.addView(heroAmount);
        heroHint = Ui.text(host, "", 12.0f, R.color.on_primary, false);
        heroHint.setAlpha(0.9f);
        left.addView(heroHint);
        heroCard.addView(left, new LinearLayout.LayoutParams(0, -2, 1.0f));

        heroRefresh = Ui.tonalButton(host, s(R.string.smm_check_balance));
        heroRefresh.setOnClickListener(v -> fetchBalance());
        heroCard.addView(heroRefresh);
        return heroCard;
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
        seg.addView(segOrder, weight(0, 0, 4));
        seg.addView(segHistory, weight(0, 4, 0));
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

        LinearLayout serviceCard = sectionCard(null);
        noServiceText = CardUi.label(host, s(R.string.smm_no_services_yet), 14.0f, R.color.muted, false);
        serviceCard.addView(noServiceText);
        serviceSpinner = spinner();
        serviceCard.addView(serviceSpinner, lp(-1, -2, 0, 8, 0, 0));
        serviceInfo = CardUi.label(host, "", 13.0f, R.color.muted, false);
        serviceCard.addView(serviceInfo, lp(-1, -2, 0, 10, 0, 0));
        pane.addView(serviceCard);

        linkBox = sectionCard(null);
        linkField = field(s(R.string.smm_link), false);
        linkField.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        linkField.addTextChangedListener(watcher());
        linkBox.addView(linkField, lp(-1, -2, 0, 0, 0, 0));
        qtyField = field(s(R.string.smm_quantity), false);
        qtyField.setInputType(InputType.TYPE_CLASS_NUMBER);
        qtyField.addTextChangedListener(watcher());
        linkBox.addView(qtyField, lp(-1, -2, 0, 10, 0, 0));
        estimateText = CardUi.label(host, "", 14.0f, R.color.primary_text, true);
        linkBox.addView(estimateText, lp(-1, -2, 0, 10, 0, 0));
        pane.addView(linkBox, lp(-1, -2, 0, 12, 0, 0));

        placeBtn = Ui.primaryButton(host, s(R.string.smm_place_order), R.color.primary);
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
            filters.addView(t, weight(0, 0, i < filterViews.length - 1 ? 6 : 0));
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

    private LinearLayout sectionCard(String title) {
        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.card(host, 18.0f));
        int pad = Ui.dp(host, 16.0f);
        card.setPadding(pad, pad, pad, pad);
        if (title != null) {
            card.addView(CardUi.label(host, title, 13.0f, R.color.muted, true));
        }
        return card;
    }

    // ---------- state ----------

    private void loadServices() {
        services = panel == null ? new ArrayList<>() : SmmStore.services(host, panel.id);
        List<String> labels = new ArrayList<>();
        labels.add(s(R.string.smm_pick_service));
        int selected = 0;
        for (int i = 0; i < services.size(); i++) {
            SmmStore.Service s = services.get(i);
            labels.add(s.name);
            if (service != null && service.id.equals(s.id)) {
                selected = i + 1;
            }
        }
        if (service != null && selected == 0) {
            service = null;
        }
        serviceSpinner.setAdapter(adapter(labels));
        serviceSpinner.setSelection(selected, false);
    }

    private void refresh() {
        boolean has = !panels.isEmpty();
        noPanelText.setVisibility(has ? GONE : VISIBLE);
        panelSpinner.setVisibility(panels.size() > 1 ? VISIBLE : GONE);
        showBalance();

        boolean hasSvc = !services.isEmpty();
        noServiceText.setVisibility(has && !hasSvc ? VISIBLE : GONE);
        serviceSpinner.setVisibility(hasSvc ? VISIBLE : GONE);

        boolean picked = service != null;
        serviceInfo.setVisibility(GONE);
        linkBox.setVisibility(picked ? VISIBLE : GONE);
        if (picked) {
            qtyField.setHint(s(R.string.smm_qty_range, String.valueOf(minOf(service)), service.max > 0 ? String.valueOf(service.max) : "-"));
        }

        boolean linkOk = picked && linkValid(linkField.getText().toString().trim());
        qtyField.setVisibility(linkOk ? VISIBLE : GONE);
        estimateText.setVisibility(linkOk ? VISIBLE : GONE);
        if (linkOk) {
            long q = parseLong(qtyField.getText().toString().trim(), 0);
            estimateText.setText(q > 0
                    ? s(R.string.smm_estimate, String.format(Locale.US, "%.2f", parseDouble(service.price, 0) * q / 1000.0))
                    : "");
        }

        boolean qtyOk = linkOk && qtyValid(service, parseLong(qtyField.getText().toString().trim(), -1));
        placeBtn.setVisibility(qtyOk ? VISIBLE : GONE);
        placeBtn.setEnabled(!placing);
        placeBtn.setText(s(placing ? R.string.smm_placing : R.string.smm_place_order));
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
        } else if (balanceValue > 0) {
            heroAmount.setText(balanceRaw.trim());
            heroHint.setText(s(R.string.smm_ready_to_order));
        } else {
            heroAmount.setText(balanceRaw.trim());
            heroHint.setText(s(R.string.smm_load_balance));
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

    private void placeOrder() {
        final SmmStore.Panel p = panel;
        final SmmStore.Service s = service;
        if (placing || p == null || s == null) {
            return;
        }
        final String link = linkField.getText().toString().trim();
        final long q = parseLong(qtyField.getText().toString().trim(), -1);
        if (!linkValid(link) || !qtyValid(s, q)) {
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
            String panelOrderId = null;
            String detail = null;
            String balanceNow = null;
            try {
                String bal = SmmApi.balance(p.url, key);
                balanceNow = bal;
                double amount = leadingNumber(bal);
                if (Double.isNaN(amount) || amount <= 0) {
                    outcome = OUT_NO_BALANCE;
                } else {
                    SmmStore.Order order = SmmStore.addOrder(app, p, s, link, qty);
                    try {
                        panelOrderId = SmmApi.order(p.url, key, s.serviceId, link, qty);
                        SmmStore.setResult(app, order.id, SmmStore.ORDERED, panelOrderId);
                        outcome = OUT_OK;
                    } catch (SmmApi.ApiException inner) {
                        SmmStore.setResult(app, order.id, inner.uncertain ? SmmStore.UNKNOWN : SmmStore.FAILED, null);
                        detail = errorText(inner);
                        outcome = inner.uncertain ? OUT_UNCERTAIN : OUT_FAILED;
                    }
                }
            } catch (SmmApi.ApiException e) {
                detail = errorText(e);
                outcome = OUT_BALANCE_ERROR;
            }
            final int oc = outcome;
            final String pid = panelOrderId;
            final String det = detail;
            final String balNow = balanceNow;
            ui.post(() -> {
                placing = false;
                if (host.isFinishing()) {
                    return;
                }
                if (oc == OUT_OK) {
                    showResult(true, pid, s.name + "  ·  " + s(R.string.smm_summary_qty, String.valueOf(qty)));
                    linkField.setText("");
                    qtyField.setText("");
                    fetchBalance();
                    renderHistory();
                } else if (oc == OUT_UNCERTAIN) {
                    showResult(false, null, s(R.string.smm_unknown, det));
                    renderHistory();
                } else if (oc == OUT_NO_BALANCE) {
                    balanceRaw = balNow;
                    balanceValue = leadingNumber(balNow);
                    balanceError = null;
                    showText(s(R.string.smm_load_balance));
                } else if (oc == OUT_FAILED) {
                    showText(s(R.string.smm_failed, det));
                    renderHistory();
                } else {
                    showText(det);
                }
                refresh();
                showBalance();
            });
        });
    }

    private void showResult(boolean ok, final String orderId, String summary) {
        resultCard.removeAllViews();
        resultCard.setBackground(Ui.shape(Ui.color(host, ok ? R.color.success_soft : R.color.danger_soft), Ui.dp(host, 18.0f)));
        int pad = Ui.dp(host, 16.0f);
        resultCard.setPadding(pad, pad, pad, pad);
        resultCard.addView(CardUi.label(host, s(ok ? R.string.smm_order_success : R.string.smm_order_not_confirmed), 16.0f,
                ok ? R.color.success : R.color.danger, true));
        if (orderId != null) {
            resultCard.addView(CardUi.label(host, s(R.string.smm_order_id), 12.0f, R.color.muted, false), lp(-1, -2, 0, 10, 0, 0));
            LinearLayout idRow = new LinearLayout(host);
            idRow.setOrientation(LinearLayout.HORIZONTAL);
            idRow.setGravity(Gravity.CENTER_VERTICAL);
            idRow.addView(CardUi.label(host, orderId, 22.0f, R.color.text, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
            idRow.addView(copyButton(orderId));
            resultCard.addView(idRow, lp(-1, -2, 0, 2, 0, 0));
        }
        resultCard.addView(CardUi.label(host, summary, 13.0f, R.color.muted, false), lp(-1, -2, 0, 8, 0, 0));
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

    private View orderCard(SmmStore.Order o) {
        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.card(host, 16.0f));
        int pad = Ui.dp(host, 14.0f);
        card.setPadding(pad, pad, pad, pad);

        LinearLayout top = new LinearLayout(host);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(CardUi.label(host, o.serviceName, 15.0f, R.color.text, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        top.addView(statusPill(o.status));
        card.addView(top);

        String when = new SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(new Date(o.createdAt));
        card.addView(CardUi.label(host, o.panelName + "  ·  " + s(R.string.smm_summary_qty, String.valueOf(o.qty)) + "  ·  " + when,
                12.0f, R.color.muted, false), lp(-1, -2, 0, 6, 0, 0));
        if (o.lastStatus != null) {
            card.addView(CardUi.label(host, o.lastStatus, 12.0f, R.color.muted, false), lp(-1, -2, 0, 2, 0, 0));
        }

        LinearLayout idRow = new LinearLayout(host);
        idRow.setOrientation(LinearLayout.HORIZONTAL);
        idRow.setGravity(Gravity.CENTER_VERTICAL);
        String idText = o.panelOrderId != null ? s(R.string.smm_order_id) + ": " + o.panelOrderId : s(R.string.smm_no_order_id);
        idRow.addView(CardUi.label(host, idText, 13.0f, R.color.text, false), new LinearLayout.LayoutParams(0, -2, 1.0f));
        if (o.panelOrderId != null) {
            idRow.addView(copyButton(o.panelOrderId));
        }
        card.addView(idRow, lp(-1, -2, 0, 8, 0, 0));
        return card;
    }

    private TextView statusPill(String status) {
        int bg;
        int fg;
        if (SmmStore.ORDERED.equals(status)) {
            bg = R.color.success_soft;
            fg = R.color.success;
        } else if (SmmStore.FAILED.equals(status)) {
            bg = R.color.danger_soft;
            fg = R.color.danger;
        } else if (SmmStore.PENDING.equals(status)) {
            bg = R.color.chip;
            fg = R.color.muted;
        } else {
            bg = R.color.warn_soft;
            fg = R.color.warn;
        }
        return Ui.pill(host, statusText(status), bg, fg);
    }

    private String statusText(String status) {
        if (SmmStore.PENDING.equals(status)) {
            return s(R.string.smm_status_pending);
        }
        if (SmmStore.ORDERED.equals(status)) {
            return s(R.string.smm_status_ordered);
        }
        if (SmmStore.FAILED.equals(status)) {
            return s(R.string.smm_status_failed);
        }
        return s(R.string.smm_status_unknown);
    }

    private TextView copyButton(final String value) {
        TextView copy = Ui.textButton(host, s(R.string.smm_copy), R.color.primary);
        copy.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) host.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("order id", value));
                showText(s(R.string.smm_copied));
            }
        });
        return copy;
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
                    String text = st.optString("status");
                    String remains = st.optString("remains");
                    if (!remains.isEmpty()) {
                        text = text + " · " + app.getString(R.string.smm_remains, remains);
                    }
                    SmmStore.setLastStatus(app, o.id, text);
                    updated++;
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

    private ArrayAdapter<String> adapter(List<String> labels) {
        return new ArrayAdapter<String>(host, android.R.layout.simple_spinner_item, labels) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                TextView t = (TextView) super.getView(position, convertView, parent);
                t.setTextColor(Ui.color(host, R.color.text));
                return t;
            }

            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                TextView t = (TextView) super.getDropDownView(position, convertView, parent);
                t.setTextColor(Ui.color(host, R.color.text));
                t.setBackgroundColor(Ui.color(host, R.color.surface));
                return t;
            }
        };
    }

    private Spinner spinner() {
        Spinner sp = new Spinner(host);
        sp.setBackground(Ui.shape(Ui.color(host, R.color.chip), Ui.dp(host, 12.0f)));
        sp.setMinimumHeight(Ui.dp(host, 52.0f));
        sp.setPadding(Ui.dp(host, 14.0f), 0, Ui.dp(host, 8.0f), 0);
        return sp;
    }

    private EditText field(String hint, boolean password) {
        EditText e = new EditText(host);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setTextColor(Ui.color(host, R.color.text));
        e.setHintTextColor(Ui.color(host, R.color.muted));
        if (password) {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        }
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

    private LinearLayout.LayoutParams weight(int unused, int l, int r) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1.0f);
        p.setMargins(Ui.dp(host, l), 0, Ui.dp(host, r), 0);
        return p;
    }
}
