package app.androidfarming;

import android.app.Dialog;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;

/** Settings → Own services: the services you sell, each with a name, min and max quantity and your price per 1000. */
public class OwnServicesActivity extends BaseActivity {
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
        ImageView appLogo = new ImageView(this);
        appLogo.setImageResource(R.mipmap.ic_launcher);
        appLogo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(Ui.dp(this, 28.0f), Ui.dp(this, 28.0f));
        logoLp.rightMargin = Ui.dp(this, 8.0f);
        top.addView(appLogo, logoLp);
        top.addView(Ui.text(this, getString(R.string.own_services_title), 20.0f, R.color.text, true));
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
        TextView add = Ui.primaryButton(this, getString(R.string.own_service_add), R.color.primary);
        add.setOnClickListener(v -> showEditor(null));
        content.addView(add, lp(-1, Ui.dp(this, 50.0f), 0, 0, 0, 14));

        List<OwnServices.Service> list = OwnServices.all(this);
        if (list.isEmpty()) {
            content.addView(CardUi.label(this, getString(R.string.own_services_none), 15.0f, R.color.muted, false));
        }
        for (OwnServices.Service s : list) {
            content.addView(serviceCard(s), lp(-1, -2, 0, 0, 0, 14));
        }
    }

    private View serviceCard(final OwnServices.Service s) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.card(this, 18.0f));
        int pad = Ui.dp(this, 16.0f);
        card.setPadding(pad, pad, pad, pad);

        card.addView(CardUi.label(this, s.name, 16.0f, R.color.text, true));
        String range = getString(R.string.own_service_qty_range, String.valueOf(minOf(s)), s.max > 0 ? String.valueOf(s.max) : "-");
        card.addView(CardUi.label(this, s.category + "  ·  " + getString(R.string.own_service_line, OwnServices.priceText(s.price), range),
                13.0f, R.color.muted, false), lp(-1, -2, 0, 4, 0, 0));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END);
        TextView edit = Ui.tonalButton(this, getString(R.string.own_service_edit));
        edit.setOnClickListener(v -> showEditor(s));
        TextView remove = Ui.textButton(this, getString(R.string.own_service_delete), R.color.danger);
        remove.setOnClickListener(v -> confirmDelete(s));
        actions.addView(remove);
        actions.addView(edit, lp(-2, -2, 8, 0, 0, 0));
        card.addView(actions, lp(-1, -2, 0, 10, 0, 0));
        return card;
    }

    private void showEditor(final OwnServices.Service existing) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 20.0f);
        box.setPadding(pad, pad, pad, pad);
        box.setBackground(Ui.card(this, 22.0f));
        box.addView(CardUi.label(this, getString(existing == null ? R.string.own_service_add : R.string.own_service_edit),
                20.0f, R.color.text, true));

        final EditText name = field(getString(R.string.own_service_name));
        if (existing != null) {
            name.setText(existing.name);
        }
        box.addView(name, lp(-1, -2, 0, 12, 0, 0));

        // Category: picked after the name. Required, so the service always knows what it does.
        final String[] chosenCategory = {existing == null ? null : existing.category};
        final TextView categoryBtn = Ui.tonalButton(this, chosenCategory[0] == null
                ? getString(R.string.own_service_pick_category) : chosenCategory[0]);
        categoryBtn.setOnClickListener(v -> {
            LinearLayout list = new LinearLayout(this);
            list.setOrientation(LinearLayout.VERTICAL);
            int lp = Ui.dp(this, 20.0f);
            list.setPadding(lp, lp, lp, lp);
            list.setBackground(Ui.card(this, 22.0f));
            list.addView(CardUi.label(this, getString(R.string.own_service_category), 16.0f, R.color.text, true));
            final Dialog[] pick = new Dialog[1];
            for (final String cat : OwnServices.CATEGORIES) {
                TextView item = Ui.textButton(this, cat, R.color.text);
                item.setOnClickListener(x -> {
                    chosenCategory[0] = cat;
                    categoryBtn.setText(cat);
                    pick[0].dismiss();
                });
                list.addView(item, lp(-1, Ui.dp(this, 48.0f), 0, 4, 0, 0));
            }
            pick[0] = Ui.modal(this, list);
            pick[0].show();
        });
        box.addView(categoryBtn, lp(-1, Ui.dp(this, 48.0f), 0, 10, 0, 0));

        final EditText min = field(getString(R.string.own_service_min));
        min.setInputType(InputType.TYPE_CLASS_NUMBER);
        if (existing != null && existing.min > 0) {
            min.setText(String.valueOf(existing.min));
        }
        box.addView(min, lp(-1, -2, 0, 10, 0, 0));

        final EditText max = field(getString(R.string.own_service_max));
        max.setInputType(InputType.TYPE_CLASS_NUMBER);
        if (existing != null && existing.max > 0) {
            max.setText(String.valueOf(existing.max));
        }
        box.addView(max, lp(-1, -2, 0, 10, 0, 0));

        final EditText price = field(getString(R.string.own_service_price));
        price.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        if (existing != null) {
            price.setText(OwnServices.priceText(existing.price));
        }
        box.addView(price, lp(-1, -2, 0, 10, 0, 0));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        final Dialog[] holder = new Dialog[1];
        TextView cancel = Ui.textButton(this, getString(R.string.own_service_cancel), R.color.muted);
        cancel.setOnClickListener(v -> holder[0].dismiss());
        TextView save = Ui.primaryButton(this, getString(R.string.own_service_save), R.color.primary);
        save.setOnClickListener(v -> {
            String n = name.getText().toString().trim();
            if (n.isEmpty()) {
                showText(getString(R.string.own_service_name_required));
                return;
            }
            if (chosenCategory[0] == null) {
                showText(getString(R.string.own_service_category_required));
                return;
            }
            int lo = parseInt(min.getText().toString(), 0);
            int hi = parseInt(max.getText().toString(), 0);
            if (lo < 0 || hi < 0 || (hi > 0 && hi < lo)) {
                showText(getString(R.string.own_service_bad_range));
                return;
            }
            double p = parseDouble(price.getText().toString());
            if (Double.isNaN(p) || p < 0) {
                showText(getString(R.string.own_service_bad_price));
                return;
            }
            OwnServices.Service s = new OwnServices.Service();
            s.id = existing == null ? OwnServices.newId() : existing.id;
            s.name = n;
            s.min = lo;
            s.max = hi;
            s.price = p;
            s.category = chosenCategory[0];
            OwnServices.save(this, s);
            holder[0].dismiss();
            showText(getString(R.string.own_service_saved));
            render();
        });
        row.addView(cancel, new LinearLayout.LayoutParams(0, -2, 1.0f));
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(0, -2, 1.0f);
        saveLp.leftMargin = Ui.dp(this, 10.0f);
        row.addView(save, saveLp);
        box.addView(row, lp(-1, -2, 0, 18, 0, 0));

        holder[0] = Ui.modal(this, box);
        holder[0].show();
    }

    private void confirmDelete(final OwnServices.Service s) {
        Prompt.confirm(this, getString(R.string.own_service_delete_title, s.name), getString(R.string.own_service_delete_body),
                getString(R.string.own_service_delete), () -> {
                    OwnServices.delete(this, s.id);
                    render();
                });
    }

    private static int minOf(OwnServices.Service s) {
        return s.min > 0 ? s.min : 1;
    }

    private static int parseInt(String text, int fallback) {
        String t = text == null ? "" : text.trim();
        if (t.isEmpty()) {
            return fallback;
        }
        try {
            return Integer.parseInt(t);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static double parseDouble(String text) {
        String t = text == null ? "" : text.trim();
        if (t.isEmpty()) {
            return 0.0;
        }
        try {
            return Double.parseDouble(t);
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    private void showText(String text) {
        android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_LONG).show();
    }

    private EditText field(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setTextColor(Ui.color(this, R.color.text));
        e.setHintTextColor(Ui.color(this, R.color.muted));
        int p = Ui.dp(this, 12.0f);
        e.setPadding(p, p, p, p);
        e.setBackground(Ui.shape(Ui.color(this, R.color.chip), Ui.dp(this, 12.0f)));
        return e;
    }

    private LinearLayout.LayoutParams lp(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(Ui.dp(this, l), Ui.dp(this, t), Ui.dp(this, r), Ui.dp(this, b));
        return p;
    }
}
