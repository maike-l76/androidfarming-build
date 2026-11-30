package app.androidfarming;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/** SMM panels: connect each panel's API, load its services, and place orders from this app. */
public class SmmActivity extends BaseActivity {
    private static final int MAX_SHOWN_ORDERS = 50;

    private final Handler ui = new Handler(Looper.getMainLooper());
    /** Panels with a balance or service request in flight. */
    private final Set<String> busy = new HashSet<>();
    private final Map<String, String> balances = new HashMap<>();
    private boolean refreshing;
    private LinearLayout content;

    @Override
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        setContentView(buildUi());
    }

    @Override
    public void onResume() {
        super.onResume();
        render();
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.color.bg));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(Ui.dp(this, 10.0f), 0, Ui.dp(this, 10.0f), 0);
        ImageButton back = Ui.iconButton(this, R.drawable.ic_back, R.string.back, R.color.text);
        back.setOnClickListener(v -> finish());
        top.addView(back);
        top.addView(Ui.text(this, getString(R.string.smm_title), 20.0f, R.color.text, true));
        root.addView(top, new LinearLayout.LayoutParams(-1, Ui.dp(this, 56.0f)));

        ScrollView scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 16.0f);
        content.setPadding(pad, Ui.dp(this, 8.0f), pad, pad * 2);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        return root;
    }

    private void render() {
        content.removeAllViews();
        TextView add = Ui.primaryButton(this, getString(R.string.smm_add), R.color.primary);
        add.setOnClickListener(v -> showEditor(null));
        content.addView(add, lp(-1, -2, 0, 0, 0, 12));

        List<SmmStore.Panel> panels = SmmStore.panels(this);
        if (panels.isEmpty()) {
            content.addView(CardUi.label(this, getString(R.string.smm_none), 15.0f, R.color.muted, false));
        }
        for (SmmStore.Panel p : panels) {
            content.addView(panelCard(p), lp(-1, -2, 0, 0, 0, 12));
        }

        content.addView(Ui.sectionTitle(this, getString(R.string.smm_orders_title)), lp(-1, -2, 0, 16, 0, 8));
        List<SmmStore.Order> orders = SmmStore.orders(this);
        if (orders.isEmpty()) {
            content.addView(CardUi.label(this, getString(R.string.smm_no_orders), 15.0f, R.color.muted, false));
        }
        int shown = 0;
        for (SmmStore.Order o : orders) {
            if (shown++ >= MAX_SHOWN_ORDERS) {
                break;
            }
            content.addView(orderCard(o), lp(-1, -2, 0, 0, 0, 8));
        }
        if (!orders.isEmpty()) {
            TextView refresh = Ui.tonalButton(this, getString(R.string.smm_refresh));
            refresh.setEnabled(!refreshing);
            refresh.setOnClickListener(v -> refreshStatuses());
            content.addView(refresh, lp(-1, -2, 0, 8, 0, 0));
        }
    }

    private View panelCard(final SmmStore.Panel p) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.card(this, 16.0f));
        int pad = Ui.dp(this, 16.0f);
        card.setPadding(pad, pad, pad, pad);

        card.addView(CardUi.label(this, p.name, 17.0f, R.color.text, true));
        card.addView(CardUi.label(this, p.url, 13.0f, R.color.muted, false));

        JSONArray svc = SmmStore.services(this, p.id);
        String keyState = p.hasKey() ? getString(R.string.smm_key_set) : getString(R.string.smm_key_missing);
        String svcState = svc == null ? getString(R.string.smm_no_services) : getString(R.string.smm_services_count, svc.length());
        String line = keyState + "  ·  " + svcState;
        String bal = balances.get(p.id);
        if (bal != null) {
            line = line + "\n" + getString(R.string.smm_balance_result, bal);
        }
        card.addView(CardUi.label(this, line, 13.0f, R.color.muted, false), lp(-1, -2, 0, 6, 0, 0));

        boolean idle = !busy.contains(p.id);
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        TextView balanceBtn = Ui.tonalButton(this, getString(R.string.smm_balance));
        balanceBtn.setEnabled(idle);
        balanceBtn.setOnClickListener(v -> checkBalance(p));
        addWeighted(row1, balanceBtn, 8);
        TextView servicesBtn = Ui.tonalButton(this, getString(R.string.smm_fetch_services));
        servicesBtn.setEnabled(idle);
        servicesBtn.setOnClickListener(v -> loadServices(p));
        addWeighted(row1, servicesBtn, 0);
        card.addView(row1, lp(-1, -2, 0, 12, 0, 0));

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        TextView orderBtn = Ui.primaryButton(this, getString(R.string.smm_order), R.color.primary);
        orderBtn.setOnClickListener(v -> chooseService(p));
        addWeighted(row2, orderBtn, 8);
        TextView editBtn = Ui.tonalButton(this, getString(R.string.smm_edit));
        editBtn.setOnClickListener(v -> showEditor(p));
        addWeighted(row2, editBtn, 8);
        TextView deleteBtn = Ui.textButton(this, getString(R.string.smm_delete), R.color.danger);
        deleteBtn.setOnClickListener(v -> confirmDelete(p));
        addWeighted(row2, deleteBtn, 0);
        card.addView(row2, lp(-1, -2, 0, 8, 0, 0));
        return card;
    }

    private View orderCard(SmmStore.Order o) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.card(this, 12.0f));
        int pad = Ui.dp(this, 12.0f);
        card.setPadding(pad, pad, pad, pad);
        card.addView(CardUi.label(this, o.serviceName + "  ·  " + o.qty, 15.0f, R.color.text, true));
        card.addView(CardUi.label(this, o.panelName, 13.0f, R.color.muted, false));
        String st = statusText(o.status);
        if (o.panelOrderId != null) {
            st = st + "  ·  #" + o.panelOrderId;
        }
        if (o.lastStatus != null) {
            st = st + "  ·  " + o.lastStatus;
        }
        card.addView(CardUi.label(this, st, 13.0f, statusColor(o.status), true), lp(-1, -2, 0, 4, 0, 0));
        return card;
    }

    private String statusText(String status) {
        if (SmmStore.PENDING.equals(status)) {
            return getString(R.string.smm_status_pending);
        }
        if (SmmStore.ORDERED.equals(status)) {
            return getString(R.string.smm_status_ordered);
        }
        if (SmmStore.FAILED.equals(status)) {
            return getString(R.string.smm_status_failed);
        }
        return getString(R.string.smm_status_unknown);
    }

    private int statusColor(String status) {
        if (SmmStore.ORDERED.equals(status)) {
            return R.color.success;
        }
        if (SmmStore.FAILED.equals(status)) {
            return R.color.danger;
        }
        if (SmmStore.PENDING.equals(status)) {
            return R.color.muted;
        }
        return R.color.primary;
    }

    private void checkBalance(final SmmStore.Panel p) {
        if (!requireKey(p) || busy.contains(p.id)) {
            return;
        }
        busy.add(p.id);
        render();
        final String key = SmmStore.key(p);
        BgWork.run(() -> {
            String result = null;
            String error = null;
            try {
                result = SmmApi.balance(p.url, key);
            } catch (SmmApi.ApiException e) {
                error = errorText(e);
            }
            final String r = result;
            final String err = error;
            ui.post(() -> {
                busy.remove(p.id);
                if (isFinishing()) {
                    return;
                }
                if (r != null) {
                    balances.put(p.id, r);
                    showText(getString(R.string.smm_balance_result, r));
                } else {
                    showText(err);
                }
                render();
            });
        });
    }

    private void loadServices(final SmmStore.Panel p) {
        if (!requireKey(p) || busy.contains(p.id)) {
            return;
        }
        busy.add(p.id);
        render();
        final String key = SmmStore.key(p);
        final Context app = getApplicationContext();
        BgWork.run(() -> {
            JSONArray list = null;
            String error = null;
            try {
                list = SmmApi.services(p.url, key);
                SmmStore.saveServices(app, p.id, list);
            } catch (SmmApi.ApiException e) {
                error = errorText(e);
            }
            final JSONArray done = list;
            final String err = error;
            ui.post(() -> {
                busy.remove(p.id);
                if (isFinishing()) {
                    return;
                }
                if (done != null) {
                    showText(getString(R.string.smm_services_loaded, done.length()));
                } else {
                    showText(err);
                }
                render();
            });
        });
    }

    private void chooseService(final SmmStore.Panel p) {
        final JSONArray arr = SmmStore.services(this, p.id);
        if (arr == null || arr.length() == 0) {
            showText(getString(R.string.smm_need_services));
            return;
        }
        if (!requireKey(p)) {
            return;
        }
        final List<JSONObject> items = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject s = arr.optJSONObject(i);
            if (s == null) {
                continue;
            }
            items.add(s);
            labels.add(s.optString("service") + "  " + s.optString("name") + "\n" + getString(R.string.smm_rate, s.optString("rate")));
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.smm_pick_service)
                .setItems(labels.toArray(new String[0]), (d, which) -> showOrderForm(p, items.get(which)))
                .show();
    }

    private void showOrderForm(final SmmStore.Panel p, final JSONObject svc) {
        final String serviceId = svc.optString("service");
        final String serviceName = svc.optString("name");
        final long min = parseLong(svc.optString("min"), 1);
        final long max = parseLong(svc.optString("max"), 0);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 20.0f);
        box.setPadding(pad, pad, pad, pad);
        box.addView(CardUi.label(this, serviceName, 18.0f, R.color.text, true));
        box.addView(CardUi.label(this, "#" + serviceId + "  ·  " + getString(R.string.smm_rate, svc.optString("rate")), 13.0f, R.color.muted, false));
        String range = getString(R.string.smm_qty_range, String.valueOf(min), max > 0 ? String.valueOf(max) : "-");
        box.addView(CardUi.label(this, range, 13.0f, R.color.muted, false), lp(-1, -2, 0, 4, 0, 0));

        final EditText link = field(getString(R.string.smm_link), false);
        link.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        final EditText qty = field(getString(R.string.smm_quantity), false);
        qty.setInputType(InputType.TYPE_CLASS_NUMBER);
        box.addView(link, lp(-1, -2, 0, 12, 0, 0));
        box.addView(qty, lp(-1, -2, 0, 8, 0, 0));

        LinearLayout row = hRow();
        TextView cancel = Ui.textButton(this, getString(R.string.smm_cancel), R.color.muted);
        TextView submit = Ui.primaryButton(this, getString(R.string.smm_order), R.color.primary);
        addWeighted(row, cancel, 8);
        addWeighted(row, submit, 0);
        box.addView(row, lp(-1, -2, 0, 16, 0, 0));

        final Dialog modal = Ui.modal(this, box);
        cancel.setOnClickListener(v -> modal.dismiss());
        submit.setOnClickListener(v -> {
            String l = link.getText().toString().trim();
            long q = parseLong(qty.getText().toString().trim(), -1);
            if (!(l.startsWith("http://") || l.startsWith("https://"))) {
                showText(getString(R.string.smm_bad_link));
                return;
            }
            if (q < min || (max > 0 && q > max)) {
                showText(getString(R.string.smm_bad_qty));
                return;
            }
            modal.dismiss();
            confirm(p, serviceId, serviceName, l, (int) Math.min(q, Integer.MAX_VALUE));
        });
        modal.show();
    }

    private void confirm(final SmmStore.Panel p, final String serviceId, final String serviceName, final String link, final int qty) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.smm_confirm_title)
                .setMessage(getString(R.string.smm_confirm_body, serviceName, String.valueOf(qty), link))
                .setNegativeButton(R.string.smm_cancel, null)
                .setPositiveButton(R.string.smm_confirm_yes, (d, w) -> submit(p, serviceId, serviceName, link, qty))
                .show();
    }

    private void submit(final SmmStore.Panel p, final String serviceId, final String serviceName, final String link, final int qty) {
        if (!requireKey(p)) {
            return;
        }
        final SmmStore.Order order = SmmStore.addOrder(this, p, serviceId, serviceName, link, qty);
        render();
        final String key = SmmStore.key(p);
        final Context app = getApplicationContext();
        BgWork.run(() -> {
            String message;
            try {
                String panelId = SmmApi.order(p.url, key, serviceId, link, qty);
                SmmStore.setResult(app, order.id, SmmStore.ORDERED, panelId);
                message = getString(R.string.smm_ordered, panelId);
            } catch (SmmApi.ApiException e) {
                SmmStore.setResult(app, order.id, e.uncertain ? SmmStore.UNKNOWN : SmmStore.FAILED, null);
                message = e.uncertain
                        ? getString(R.string.smm_unknown, errorText(e))
                        : getString(R.string.smm_failed, errorText(e));
            }
            final String m = message;
            ui.post(() -> {
                if (isFinishing()) {
                    return;
                }
                showText(m);
                render();
            });
        });
    }

    private void refreshStatuses() {
        if (refreshing) {
            return;
        }
        final List<SmmStore.Order> targets = new ArrayList<>();
        for (SmmStore.Order o : SmmStore.orders(this)) {
            if (o.panelOrderId != null && o.panelId != null) {
                targets.add(o);
            }
        }
        if (targets.isEmpty()) {
            return;
        }
        refreshing = true;
        render();
        final List<SmmStore.Panel> panels = SmmStore.panels(this);
        final Context app = getApplicationContext();
        BgWork.run(() -> {
            int updated = 0;
            for (SmmStore.Order o : targets) {
                SmmStore.Panel p = SmmStore.findPanel(panels, o.panelId);
                if (p == null || !p.hasKey()) {
                    continue;
                }
                try {
                    JSONObject st = SmmApi.status(p.url, SmmStore.key(p), o.panelOrderId);
                    String text = st.optString("status");
                    String remains = st.optString("remains");
                    if (!remains.isEmpty()) {
                        text = text + " · " + getString(R.string.smm_remains, remains);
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
                if (isFinishing()) {
                    return;
                }
                showText(getString(R.string.smm_refreshed, done));
                render();
            });
        });
    }

    private void confirmDelete(final SmmStore.Panel p) {
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.smm_delete_title, p.name))
                .setMessage(R.string.smm_delete_body)
                .setNegativeButton(R.string.smm_cancel, null)
                .setPositiveButton(R.string.smm_delete, (d, w) -> {
                    SmmStore.deletePanel(this, p.id);
                    balances.remove(p.id);
                    render();
                })
                .show();
    }

    private void showEditor(final SmmStore.Panel existing) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 20.0f);
        box.setPadding(pad, pad, pad, pad);
        box.addView(CardUi.label(this, getString(existing == null ? R.string.smm_add : R.string.smm_edit), 20.0f, R.color.text, true));

        final EditText name = field(getString(R.string.smm_name), false);
        final EditText url = field(getString(R.string.smm_url), false);
        url.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        final EditText key = field(getString(R.string.smm_key), true);
        if (existing != null) {
            name.setText(existing.name);
            url.setText(existing.url);
        }
        box.addView(name, lp(-1, -2, 0, 12, 0, 0));
        box.addView(url, lp(-1, -2, 0, 8, 0, 0));
        box.addView(key, lp(-1, -2, 0, 8, 0, 0));

        LinearLayout row = hRow();
        TextView cancel = Ui.textButton(this, getString(R.string.smm_cancel), R.color.muted);
        TextView save = Ui.primaryButton(this, getString(R.string.smm_save), R.color.primary);
        addWeighted(row, cancel, 8);
        addWeighted(row, save, 0);
        box.addView(row, lp(-1, -2, 0, 16, 0, 0));

        final Dialog modal = Ui.modal(this, box);
        cancel.setOnClickListener(v -> modal.dismiss());
        save.setOnClickListener(v -> {
            String n = name.getText().toString().trim();
            String u = url.getText().toString().trim();
            String k = key.getText().toString().trim();
            if (n.isEmpty()) {
                showText(getString(R.string.smm_name_required));
                return;
            }
            if (!u.startsWith("https://") || u.length() < 12) {
                showText(getString(R.string.smm_invalid_url));
                return;
            }
            SmmStore.Panel p = new SmmStore.Panel();
            p.id = existing == null ? SmmStore.newId() : existing.id;
            p.name = n;
            p.url = u;
            if (k.isEmpty()) {
                p.keyEnc = existing == null ? "" : existing.keyEnc;
            } else {
                p.keyEnc = SecureStore.protect(k);
            }
            SmmStore.savePanel(this, p);
            modal.dismiss();
            render();
        });
        modal.show();
    }

    private boolean requireKey(SmmStore.Panel p) {
        if (!p.hasKey()) {
            showText(getString(R.string.smm_need_key));
            return false;
        }
        return true;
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
        e.setBackground(Ui.shape(Ui.color(this, R.color.bg), Ui.dp(this, 10.0f)));
        return e;
    }

    private LinearLayout hRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        return row;
    }

    private void addWeighted(LinearLayout row, View v, int rightDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1.0f);
        p.setMargins(0, 0, Ui.dp(this, rightDp), 0);
        row.addView(v, p);
    }

    private LinearLayout.LayoutParams lp(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(Ui.dp(this, l), Ui.dp(this, t), Ui.dp(this, r), Ui.dp(this, b));
        return p;
    }
}
