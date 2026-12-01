package app.androidfarming;

import android.app.AlertDialog;
import android.app.Dialog;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Settings → SMM panels: connect each panel's API and add the services you sell, by ID, with your own price. */
public class SmmActivity extends BaseActivity {
    private final Handler ui = new Handler(Looper.getMainLooper());
    /** Panels with a balance request in flight. */
    private final Set<String> busy = new HashSet<>();
    private final Map<String, String> balances = new HashMap<>();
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
        top.setPadding(Ui.dp(this, 10.0f), 0, Ui.dp(this, 16.0f), 0);
        ImageButton back = Ui.iconButton(this, R.drawable.ic_back, R.string.back, R.color.text);
        back.setOnClickListener(v -> finish());
        top.addView(back);
        top.addView(Ui.text(this, getString(R.string.smm_title), 20.0f, R.color.text, true));
        root.addView(top, new LinearLayout.LayoutParams(-1, Ui.dp(this, 56.0f)));

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 16.0f);
        content.setPadding(pad, Ui.dp(this, 4.0f), pad, pad * 2);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        return root;
    }

    private void render() {
        content.removeAllViews();
        TextView add = Ui.primaryButton(this, getString(R.string.smm_add), R.color.primary);
        add.setOnClickListener(v -> showPanelEditor(null));
        content.addView(add, lp(-1, Ui.dp(this, 50.0f), 0, 0, 0, 14));

        content.addView(rateCard(), lp(-1, -2, 0, 0, 0, 14));

        List<SmmStore.Panel> panels = SmmStore.panels(this);
        if (panels.isEmpty()) {
            content.addView(CardUi.label(this, getString(R.string.smm_none), 15.0f, R.color.muted, false));
        }
        for (SmmStore.Panel p : panels) {
            content.addView(panelCard(p), lp(-1, -2, 0, 0, 0, 14));
        }
    }

    private View rateCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.card(this, 18.0f));
        int pad = Ui.dp(this, 16.0f);
        card.setPadding(pad, pad, pad, pad);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(CardUi.label(this, getString(R.string.smm_rate_title), 15.0f, R.color.text, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView change = Ui.tonalButton(this, getString(R.string.smm_change));
        change.setOnClickListener(v -> showRateEditor());
        head.addView(change);
        card.addView(head);

        String value = String.format(java.util.Locale.US, "1 USD = %s BDT", trimRate(SmmStore.usdRate(this)));
        card.addView(CardUi.label(this, value, 14.0f, R.color.primary_text, true), lp(-1, -2, 0, 8, 0, 0));
        card.addView(CardUi.label(this, getString(R.string.smm_rate_hint), 12.0f, R.color.muted, false), lp(-1, -2, 0, 4, 0, 0));
        return card;
    }

    private void showRateEditor() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 20.0f);
        box.setPadding(pad, pad, pad, pad);
        box.addView(CardUi.label(this, getString(R.string.smm_rate_title), 20.0f, R.color.text, true));

        final EditText rate = field(getString(R.string.smm_rate_title), false);
        rate.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        rate.setText(trimRate(SmmStore.usdRate(this)));
        box.addView(rate, lp(-1, -2, 0, 12, 0, 0));

        LinearLayout row = hRow();
        TextView cancel = Ui.textButton(this, getString(R.string.smm_cancel), R.color.muted);
        TextView save = Ui.primaryButton(this, getString(R.string.smm_save), R.color.primary);
        addWeighted(row, cancel, 8);
        addWeighted(row, save, 0);
        box.addView(row, lp(-1, -2, 0, 16, 0, 0));

        final Dialog modal = Ui.modal(this, box);
        cancel.setOnClickListener(v -> modal.dismiss());
        save.setOnClickListener(v -> {
            double value = parseDouble(rate.getText().toString(), -1);
            if (value <= 0 || value > 100000) {
                showText(getString(R.string.smm_bad_rate));
                return;
            }
            SmmStore.setUsdRate(this, value);
            modal.dismiss();
            showText(getString(R.string.smm_rate_saved));
            render();
        });
        modal.show();
    }

    private static String trimRate(double v) {
        return v == Math.floor(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    private View panelCard(final SmmStore.Panel p) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.card(this, 18.0f));
        int pad = Ui.dp(this, 16.0f);
        card.setPadding(pad, pad, pad, pad);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(CardUi.label(this, p.name, 17.0f, R.color.text, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        if (p.hasKey()) {
            head.addView(Ui.pill(this, getString(R.string.smm_key_set), R.color.success_soft, R.color.success));
        } else {
            head.addView(Ui.pill(this, getString(R.string.smm_key_missing), R.color.warn_soft, R.color.warn));
        }
        card.addView(head);
        card.addView(CardUi.label(this, p.url, 12.0f, R.color.muted, false), lp(-1, -2, 0, 4, 0, 0));

        String bal = balances.get(p.id);
        if (bal != null) {
            card.addView(CardUi.label(this, getString(R.string.smm_balance_result, bal), 14.0f, R.color.primary_text, true), lp(-1, -2, 0, 10, 0, 0));
        }

        LinearLayout actions = hRow();
        TextView balanceBtn = Ui.tonalButton(this, getString(R.string.smm_balance));
        balanceBtn.setEnabled(!busy.contains(p.id));
        balanceBtn.setOnClickListener(v -> checkBalance(p));
        addWeighted(actions, balanceBtn, 8);
        TextView editBtn = Ui.tonalButton(this, getString(R.string.smm_edit));
        editBtn.setOnClickListener(v -> showPanelEditor(p));
        addWeighted(actions, editBtn, 8);
        TextView deleteBtn = Ui.textButton(this, getString(R.string.smm_delete), R.color.danger);
        deleteBtn.setOnClickListener(v -> confirmDeletePanel(p));
        addWeighted(actions, deleteBtn, 0);
        card.addView(actions, lp(-1, -2, 0, 12, 0, 0));

        card.addView(divider(), lp(-1, Ui.dp(this, 1.0f), 0, 14, 0, 12));
        card.addView(Ui.sectionTitle(this, getString(R.string.smm_services_title)));
        List<SmmStore.Service> services = SmmStore.services(this, p.id);
        if (services.isEmpty()) {
            card.addView(CardUi.label(this, getString(R.string.smm_no_service_list), 13.0f, R.color.muted, false), lp(-1, -2, 0, 4, 0, 8));
        }
        for (SmmStore.Service s : services) {
            card.addView(serviceRow(s), lp(-1, -2, 0, 8, 0, 0));
        }
        TextView addService = Ui.tonalButton(this, getString(R.string.smm_add_service));
        addService.setOnClickListener(v -> showServiceEditor(p));
        card.addView(addService, lp(-1, -2, 0, 10, 0, 0));
        return card;
    }

    private View serviceRow(final SmmStore.Service s) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setBackground(Ui.shape(colorOf(R.color.chip), Ui.dp(this, 12.0f)));
        int pad = Ui.dp(this, 12.0f);
        row.setPadding(pad, pad, pad, pad);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(CardUi.label(this, s.name, 15.0f, R.color.text, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView remove = Ui.textButton(this, getString(R.string.smm_delete_service), R.color.danger);
        remove.setOnClickListener(v -> confirmDeleteService(s));
        head.addView(remove);
        row.addView(head);
        row.addView(CardUi.label(this, getString(R.string.smm_service_line, s.serviceId, s.price), 13.0f, R.color.muted, false), lp(-1, -2, 0, 2, 0, 0));
        if (s.min > 0 || s.max > 0) {
            String range = getString(R.string.smm_qty_range, String.valueOf(s.min), s.max > 0 ? String.valueOf(s.max) : "-");
            row.addView(CardUi.label(this, range, 12.0f, R.color.muted, false), lp(-1, -2, 0, 2, 0, 0));
        }
        return row;
    }

    // ---- panel connection ----

    private void checkBalance(final SmmStore.Panel p) {
        if (!p.hasKey()) {
            showText(getString(R.string.smm_need_key));
            return;
        }
        if (busy.contains(p.id)) {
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

    private void showPanelEditor(final SmmStore.Panel existing) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 22.0f);
        box.setPadding(pad, pad, pad, pad);
        box.addView(Ui.text(this, getString(existing == null ? R.string.smm_add : R.string.smm_edit),
                Ui.TEXT_HEADLINE, R.color.text, true));
        box.addView(Ui.text(this, getString(R.string.smm_panel_intro), Ui.TEXT_SMALL, R.color.muted, false),
                lp(-1, -2, 0, 6, 0, 0));

        final EditText name = Ui.input(this, getString(R.string.smm_hint_name), false);
        final EditText url = Ui.input(this, getString(R.string.smm_hint_url), false);
        url.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        final EditText key = Ui.input(this, getString(R.string.smm_hint_key), true);
        if (existing != null) {
            name.setText(existing.name);
            url.setText(existing.url);
        }
        addLabelled(box, R.string.smm_label_name, name, 0);
        addLabelled(box, R.string.smm_label_url, url, 0);
        addLabelled(box, R.string.smm_label_key, key, existing == null ? R.string.smm_key_help : R.string.smm_key_keep);

        LinearLayout row = hRow();
        TextView cancel = Ui.textButton(this, getString(R.string.smm_cancel), R.color.muted);
        TextView save = Ui.primaryButton(this, getString(R.string.smm_save), R.color.primary);
        addWeighted(row, cancel, 8);
        addWeighted(row, save, 0);
        box.addView(row, lp(-1, -2, 0, 22, 0, 0));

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

    private void confirmDeletePanel(final SmmStore.Panel p) {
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

    // ---- services added by ID ----

    private void showServiceEditor(final SmmStore.Panel p) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 20.0f);
        box.setPadding(pad, pad, pad, pad);
        box.addView(CardUi.label(this, getString(R.string.smm_add_service), 20.0f, R.color.text, true));
        box.addView(CardUi.label(this, p.name, 13.0f, R.color.muted, false), lp(-1, -2, 0, 4, 0, 0));

        final EditText sid = field(getString(R.string.smm_service_id), false);
        sid.setInputType(InputType.TYPE_CLASS_NUMBER);
        final EditText sname = field(getString(R.string.smm_service_name), false);
        final EditText price = field(getString(R.string.smm_price), false);
        price.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        final EditText min = field(getString(R.string.smm_min_optional), false);
        min.setInputType(InputType.TYPE_CLASS_NUMBER);
        final EditText max = field(getString(R.string.smm_max_optional), false);
        max.setInputType(InputType.TYPE_CLASS_NUMBER);
        box.addView(sid, lp(-1, -2, 0, 12, 0, 0));
        box.addView(sname, lp(-1, -2, 0, 8, 0, 0));
        box.addView(price, lp(-1, -2, 0, 8, 0, 0));
        box.addView(min, lp(-1, -2, 0, 8, 0, 0));
        box.addView(max, lp(-1, -2, 0, 8, 0, 0));

        LinearLayout row = hRow();
        TextView cancel = Ui.textButton(this, getString(R.string.smm_cancel), R.color.muted);
        TextView save = Ui.primaryButton(this, getString(R.string.smm_save), R.color.primary);
        addWeighted(row, cancel, 8);
        addWeighted(row, save, 0);
        box.addView(row, lp(-1, -2, 0, 16, 0, 0));

        final Dialog modal = Ui.modal(this, box);
        cancel.setOnClickListener(v -> modal.dismiss());
        save.setOnClickListener(v -> {
            String id = sid.getText().toString().trim();
            String n = sname.getText().toString().trim();
            String pr = price.getText().toString().trim();
            if (!id.matches("\\d+")) {
                showText(getString(R.string.smm_bad_service_id));
                return;
            }
            if (n.isEmpty()) {
                showText(getString(R.string.smm_service_name_required));
                return;
            }
            if (parseDouble(pr, -1) < 0) {
                showText(getString(R.string.smm_bad_price));
                return;
            }
            for (SmmStore.Service existing : SmmStore.services(this, p.id)) {
                if (existing.serviceId.equals(id)) {
                    showText(getString(R.string.smm_duplicate_service));
                    return;
                }
            }
            SmmStore.Service s = new SmmStore.Service();
            s.id = SmmStore.newId();
            s.panelId = p.id;
            s.serviceId = id;
            s.name = n;
            s.price = pr;
            s.min = parseLong(min.getText().toString().trim(), 0);
            s.max = parseLong(max.getText().toString().trim(), 0);
            SmmStore.addService(this, s);
            modal.dismiss();
            showText(getString(R.string.smm_service_saved));
            render();
        });
        modal.show();
    }

    private void confirmDeleteService(final SmmStore.Service s) {
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.smm_service_delete_title, s.name))
                .setMessage(R.string.smm_service_delete_body)
                .setNegativeButton(R.string.smm_cancel, null)
                .setPositiveButton(R.string.smm_delete_service, (d, w) -> {
                    SmmStore.deleteService(this, s.id);
                    render();
                })
                .show();
    }

    // ---- helpers ----

    private int colorOf(int res) {
        return Ui.color(this, res);
    }

    private View divider() {
        View v = new View(this);
        v.setBackgroundColor(Ui.color(this, R.color.outline));
        return v;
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
        return Ui.input(this, hint, password);
    }

    /** A small label above a field, with an optional line of help under it. */
    private void addLabelled(LinearLayout box, int labelRes, View field, int helpRes) {
        box.addView(Ui.text(this, getString(labelRes), Ui.TEXT_SMALL, R.color.muted, true), lp(-1, -2, 0, 16, 0, 0));
        box.addView(field, lp(-1, -2, 0, 6, 0, 0));
        if (helpRes != 0) {
            box.addView(Ui.text(this, getString(helpRes), 12.0f, R.color.muted, false), lp(-1, -2, 0, 6, 0, 0));
        }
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
