package app.androidfarming;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The Panel tab: choose a service, enter the link and quantity, place the order.
 * Balance is checked automatically; an order goes through when the panel has balance.
 */
public class SmmOrderActivity extends BaseActivity {
    private static final int OUT_OK = 1;
    private static final int OUT_NO_BALANCE = 2;
    private static final int OUT_BALANCE_ERROR = 3;
    private static final int OUT_FAILED = 4;
    private static final int OUT_UNCERTAIN = 5;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private List<SmmStore.Panel> panels = new ArrayList<>();
    private List<SmmStore.Service> services = new ArrayList<>();
    private SmmStore.Panel panel;
    private SmmStore.Service service;
    private boolean placing;
    private boolean checkingBalance;
    private String balanceRaw;
    private double balanceValue = Double.NaN;
    private String balanceError;

    private LinearLayout formBox;
    private TextView noPanelText;
    private Spinner panelSpinner;
    private TextView balanceText;
    private TextView balanceBtn;
    private TextView noServiceText;
    private Spinner serviceSpinner;
    private TextView serviceInfo;
    private EditText linkField;
    private EditText qtyField;
    private TextView estimateText;
    private TextView placeBtn;
    private LinearLayout resultCard;

    @Override
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        setContentView(buildUi());
    }

    @Override
    public void onResume() {
        super.onResume();
        reloadData();
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.color.bg));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        int pad = Ui.dp(this, 16.0f);
        top.setPadding(pad, 0, pad, 0);
        top.addView(Ui.text(this, getString(R.string.smm_order_page_title), 22.0f, R.color.text, true));
        root.addView(top, new LinearLayout.LayoutParams(-1, Ui.dp(this, 60.0f)));

        ScrollView scroll = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(pad, Ui.dp(this, 4.0f), pad, pad * 2);
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1.0f));

        noPanelText = CardUi.label(this, getString(R.string.smm_no_panels_yet), 15.0f, R.color.muted, false);
        body.addView(noPanelText);

        formBox = new LinearLayout(this);
        formBox.setOrientation(LinearLayout.VERTICAL);
        panelSpinner = spinner();
        formBox.addView(panelSpinner, lp(-1, -2, 0, 0, 0, 8));

        LinearLayout balanceRow = new LinearLayout(this);
        balanceRow.setOrientation(LinearLayout.HORIZONTAL);
        balanceRow.setGravity(Gravity.CENTER_VERTICAL);
        balanceText = CardUi.label(this, "", 14.0f, R.color.muted, true);
        balanceRow.addView(balanceText, new LinearLayout.LayoutParams(0, -2, 1.0f));
        balanceBtn = Ui.tonalButton(this, getString(R.string.smm_check_balance));
        balanceBtn.setOnClickListener(v -> fetchBalance());
        balanceRow.addView(balanceBtn);
        formBox.addView(balanceRow, lp(-1, -2, 0, 0, 0, 16));

        serviceSpinner = spinner();
        formBox.addView(serviceSpinner, lp(-1, -2, 0, 0, 0, 10));
        noServiceText = CardUi.label(this, getString(R.string.smm_no_services_yet), 14.0f, R.color.muted, false);
        formBox.addView(noServiceText, lp(-1, -2, 0, 0, 0, 10));
        serviceInfo = CardUi.label(this, "", 13.0f, R.color.muted, false);
        formBox.addView(serviceInfo, lp(-1, -2, 0, 0, 0, 10));

        linkField = field(getString(R.string.smm_link), false);
        linkField.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        linkField.addTextChangedListener(watcher());
        formBox.addView(linkField, lp(-1, -2, 0, 0, 0, 10));

        qtyField = field(getString(R.string.smm_quantity), false);
        qtyField.setInputType(InputType.TYPE_CLASS_NUMBER);
        qtyField.addTextChangedListener(watcher());
        formBox.addView(qtyField, lp(-1, -2, 0, 0, 0, 10));
        estimateText = CardUi.label(this, "", 14.0f, R.color.primary_text, true);
        formBox.addView(estimateText, lp(-1, -2, 0, 0, 0, 12));

        placeBtn = Ui.primaryButton(this, getString(R.string.smm_place_order), R.color.primary);
        placeBtn.setOnClickListener(v -> placeOrder());
        formBox.addView(placeBtn, lp(-1, -2, 0, 0, 0, 12));

        resultCard = new LinearLayout(this);
        resultCard.setOrientation(LinearLayout.VERTICAL);
        resultCard.setVisibility(View.GONE);
        formBox.addView(resultCard, lp(-1, -2, 0, 0, 0, 0));

        body.addView(formBox);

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
                balanceValue = Double.NaN;
                balanceError = null;
                loadServices();
                clearResult();
                refresh();
                fetchBalance();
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
        return root;
    }

    private void reloadData() {
        panels = SmmStore.panels(this);
        if (panels.isEmpty()) {
            panel = null;
            services = new ArrayList<>();
            service = null;
            refresh();
            return;
        }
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
        loadServices();
        refresh();
        if (changed) {
            balanceRaw = null;
            balanceValue = Double.NaN;
            balanceError = null;
        }
        fetchBalance();
    }

    /** Fills the service dropdown from the services the user added for the current panel. */
    private void loadServices() {
        services = panel == null ? new ArrayList<>() : SmmStore.services(this, panel.id);
        List<String> labels = new ArrayList<>();
        labels.add(getString(R.string.smm_pick_service));
        int selected = 0;
        for (int i = 0; i < services.size(); i++) {
            SmmStore.Service s = services.get(i);
            labels.add(s.name + "  ·  #" + s.serviceId);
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
        noPanelText.setVisibility(has ? View.GONE : View.VISIBLE);
        formBox.setVisibility(has ? View.VISIBLE : View.GONE);
        panelSpinner.setVisibility(panels.size() > 1 ? View.VISIBLE : View.GONE);
        showBalance();

        boolean hasSvc = !services.isEmpty();
        noServiceText.setVisibility(has && !hasSvc ? View.VISIBLE : View.GONE);
        serviceSpinner.setVisibility(hasSvc ? View.VISIBLE : View.GONE);

        boolean picked = service != null;
        serviceInfo.setVisibility(picked ? View.VISIBLE : View.GONE);
        linkField.setVisibility(picked ? View.VISIBLE : View.GONE);
        if (picked) {
            String range = getString(R.string.smm_qty_range, String.valueOf(minOf(service)), service.max > 0 ? String.valueOf(service.max) : "-");
            serviceInfo.setText(getString(R.string.smm_service_line, service.serviceId, service.price) + "\n" + range);
        }

        boolean linkOk = picked && linkValid(linkField.getText().toString().trim());
        qtyField.setVisibility(linkOk ? View.VISIBLE : View.GONE);
        estimateText.setVisibility(linkOk ? View.VISIBLE : View.GONE);
        if (linkOk) {
            long q = parseLong(qtyField.getText().toString().trim(), 0);
            estimateText.setText(q > 0
                    ? getString(R.string.smm_estimate, String.format(Locale.US, "%.2f", parseDouble(service.price, 0) * q / 1000.0))
                    : "");
        }

        boolean qtyOk = linkOk && qtyValid(service, parseLong(qtyField.getText().toString().trim(), -1));
        placeBtn.setVisibility(qtyOk ? View.VISIBLE : View.GONE);
        placeBtn.setEnabled(!placing);
    }

    private void showBalance() {
        if (panel == null) {
            balanceText.setText("");
            balanceBtn.setVisibility(View.GONE);
            return;
        }
        balanceBtn.setVisibility(View.VISIBLE);
        balanceBtn.setEnabled(!checkingBalance && panel.hasKey());
        if (!panel.hasKey()) {
            balanceText.setText(getString(R.string.smm_need_key));
        } else if (checkingBalance) {
            balanceText.setText(getString(R.string.smm_checking));
        } else if (balanceError != null) {
            balanceText.setText(balanceError);
        } else if (balanceRaw == null) {
            balanceText.setText(getString(R.string.smm_balance_unknown));
        } else if (Double.isNaN(balanceValue)) {
            balanceText.setText(getString(R.string.smm_balance_unreadable));
        } else if (balanceValue > 0) {
            balanceText.setText(getString(R.string.smm_balance_result, balanceRaw.trim()));
        } else {
            balanceText.setText(getString(R.string.smm_load_balance));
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
                if (isFinishing()) {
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
            showText(getString(R.string.smm_need_key));
            return;
        }
        placing = true;
        placeBtn.setText(getString(R.string.smm_placing));
        refresh();
        final String key = SmmStore.key(p);
        final Context app = getApplicationContext();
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
                placeBtn.setText(getString(R.string.smm_place_order));
                if (isFinishing()) {
                    return;
                }
                if (oc == OUT_OK) {
                    showResult(true, pid, s.name + "  ·  " + getString(R.string.smm_summary_qty, String.valueOf(qty)));
                    linkField.setText("");
                    qtyField.setText("");
                    fetchBalance();
                } else if (oc == OUT_UNCERTAIN) {
                    showResult(false, null, getString(R.string.smm_unknown, det));
                } else if (oc == OUT_NO_BALANCE) {
                    balanceRaw = balNow;
                    balanceValue = leadingNumber(balNow);
                    balanceError = null;
                    showText(getString(R.string.smm_load_balance));
                } else if (oc == OUT_FAILED) {
                    showText(getString(R.string.smm_failed, det));
                } else {
                    showText(det);
                }
                refresh();
            });
        });
    }

    private void showResult(boolean ok, final String orderId, String summary) {
        resultCard.removeAllViews();
        resultCard.setBackground(Ui.card(this, 16.0f));
        int pad = Ui.dp(this, 16.0f);
        resultCard.setPadding(pad, pad, pad, pad);
        resultCard.addView(CardUi.label(this, getString(ok ? R.string.smm_order_success : R.string.smm_order_not_confirmed), 16.0f,
                ok ? R.color.success : R.color.danger, true));
        if (orderId != null) {
            resultCard.addView(CardUi.label(this, getString(R.string.smm_order_id), 13.0f, R.color.muted, false), lp(-1, -2, 0, 8, 0, 0));
            resultCard.addView(CardUi.label(this, orderId, 22.0f, R.color.text, true), lp(-1, -2, 0, 2, 0, 0));
            TextView copy = Ui.tonalButton(this, getString(R.string.smm_copy));
            copy.setOnClickListener(v -> {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("order id", orderId));
                    showText(getString(R.string.smm_copied));
                }
            });
            resultCard.addView(copy, lp(-1, -2, 0, 10, 0, 0));
        }
        resultCard.addView(CardUi.label(this, summary, 14.0f, R.color.muted, false), lp(-1, -2, 0, 10, 0, 0));
        resultCard.setVisibility(View.VISIBLE);
    }

    private void clearResult() {
        resultCard.removeAllViews();
        resultCard.setVisibility(View.GONE);
    }

    // ---- helpers ----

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
        return new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, labels) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                TextView t = (TextView) super.getView(position, convertView, parent);
                t.setTextColor(Ui.color(SmmOrderActivity.this, R.color.text));
                return t;
            }

            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                TextView t = (TextView) super.getDropDownView(position, convertView, parent);
                t.setTextColor(Ui.color(SmmOrderActivity.this, R.color.text));
                t.setBackgroundColor(Ui.color(SmmOrderActivity.this, R.color.surface));
                return t;
            }
        };
    }

    private Spinner spinner() {
        Spinner s = new Spinner(this);
        s.setBackground(Ui.shape(Ui.color(this, R.color.surface), Ui.dp(this, 10.0f)));
        return s;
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

    /** Reads the number at the start of the panel's balance text, e.g. "12.50 USD". NaN when unreadable. */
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

    private String errorText(SmmApi.ApiException e) {
        if (e.kind == SmmApi.NETWORK) {
            return getString(R.string.smm_error_network);
        }
        return getString(R.string.smm_panel_said, e.getMessage());
    }

    private void showText(String text) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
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

    private EditText field(String hint, boolean password) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setTextColor(Ui.color(this, R.color.text));
        e.setHintTextColor(Ui.color(this, R.color.muted));
        if (password) {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        }
        int p = Ui.dp(this, 12.0f);
        e.setPadding(p, p, p, p);
        e.setBackground(Ui.shape(Ui.color(this, R.color.surface), Ui.dp(this, 10.0f)));
        return e;
    }

    private LinearLayout.LayoutParams lp(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(Ui.dp(this, l), Ui.dp(this, t), Ui.dp(this, r), Ui.dp(this, b));
        return p;
    }
}
