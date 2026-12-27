package app.androidfarming;

import android.app.Dialog;
import android.os.Bundle;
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

        TextView headerTitle = Ui.screenTitle(this, getString(R.string.own_services_title));
        root.addView(Ui.screenHeader(this, headerTitle, () -> finish(), null),
                new LinearLayout.LayoutParams(-1, -2));

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 20.0f);
        content.setPadding(pad, Ui.dp(this, 8.0f), pad, pad * 2);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        return root;
    }

    private void render() {
        content.removeAllViews();
        TextView add = Ui.primaryButton(this, getString(R.string.own_service_add), R.color.primary);
        add.setMinHeight(Ui.dp(this, 52.0f));
        add.setElevation(Ui.dp(this, 2.0f));
        add.setClipToOutline(true);
        Ui.roundOutline(this, 16.0f);
        add.setOnClickListener(v -> showEditor(null));
        content.addView(add, lp(-1, Ui.dp(this, 52.0f), 0, 0, 0, 16));

        List<OwnServices.Service> list = OwnServices.all(this);
        if (list.isEmpty()) {
            TextView title = Ui.text(this, "No services yet", Ui.TEXT_HEADLINE, R.color.text, true);
            title.setGravity(17);
            TextView body = Ui.text(this, "Add the service you sell, then use it in a New Order.", Ui.TEXT_BODY, R.color.muted, false);
            body.setGravity(17);
            body.setLineSpacing(0.0f, 1.3f);
            content.addView(Ui.emptyState(this, R.drawable.ic_users, title, body),
                    new LinearLayout.LayoutParams(-1, -2));
        }
        for (OwnServices.Service s : list) {
            content.addView(serviceCard(s), lp(-1, -2, 0, 0, 0, 14));
        }
    }

    private View serviceCard(final OwnServices.Service s) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.ripple(this, Ui.card(this, Ui.RADIUS_L), Ui.RADIUS_L));
        card.setElevation(Ui.dp(this, 2.0f));
        Ui.roundOutline(this, 20.0f);
        int pad = Ui.dp(this, 20.0f);
        card.setPadding(pad, pad, pad, pad);

        TextView name = CardUi.label(this, s.name, 18.0f, R.color.text, true);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(name);
        card.addView(CardUi.label(this, s.category, 13.0f, R.color.muted, false), lp(-1, -2, 0, 4, 0, 0));
        String range = s.min + " – " + (s.max > 0 ? String.valueOf(s.max) : "∞");
        String price = s.price > 0 ? String.valueOf(s.price) + " per 1000" : "Price not set";
        card.addView(CardUi.label(this, "Min/max: " + range + "   ·   " + price, 13.0f, R.color.muted, false),
                lp(-1, -2, 0, 2, 0, 0));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        TextView remove = Ui.textButton(this, getString(R.string.own_service_delete), R.color.danger);
        remove.setOnClickListener(v -> confirmDelete(s));
        TextView edit = Ui.tonalButton(this, getString(R.string.own_service_edit));
        edit.setOnClickListener(v -> showEditor(s));
        actions.addView(remove, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams editLp = new LinearLayout.LayoutParams(-2, -2);
        editLp.leftMargin = Ui.dp(this, 8.0f);
        actions.addView(edit, editLp);
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(-1, -2);
        actionParams.topMargin = Ui.dp(this, 16.0f);
        card.addView(actions, actionParams);
        return card;
    }

    private void showEditor(final OwnServices.Service existing) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 24.0f);
        box.setPadding(pad, pad, pad, pad);
        box.setBackground(Ui.card(this, 22.0f));
        box.addView(CardUi.label(this, getString(existing == null ? R.string.own_service_add : R.string.own_service_edit),
                20.0f, R.color.text, true));

        final EditText name = field(getString(R.string.own_service_name));
        if (existing != null) {
            name.setText(existing.name);
        }
        box.addView(name, lp(-1, -2, 0, 14, 0, 0));

        // Category: picked after the name. Required, so the service always knows what it does.
        final String[] chosenCategory = {existing == null ? null : existing.category};
        final TextView categoryBtn = Ui.tonalButton(this, chosenCategory[0] == null
                ? getString(R.string.own_service_pick_category) : chosenCategory[0]);
        categoryBtn.setMinHeight(Ui.dp(this, 52.0f));
        categoryBtn.setOnClickListener(v -> {
            LinearLayout list = new LinearLayout(this);
            list.setOrientation(LinearLayout.VERTICAL);
            int lp = Ui.dp(this, 24.0f);
            list.setPadding(lp, lp, lp, lp);
            list.setBackground(Ui.card(this, 22.0f));
            list.addView(CardUi.label(this, getString(R.string.own_service_category), 18.0f, R.color.text, true));
            final Dialog[] pick = new Dialog[1];
            for (final String cat : OwnServices.CATEGORIES) {
                TextView item = Ui.textButton(this, cat, R.color.text);
                item.setMinHeight(Ui.dp(this, 52.0f));
                item.setOnClickListener(x -> {
                    chosenCategory[0] = cat;
                    categoryBtn.setText(cat);
                    pick[0].dismiss();
                });
                list.addView(item, lp(-1, Ui.dp(this, 52.0f), 0, 6, 0, 0));
            }
            pick[0] = Ui.modal(this, list);
            pick[0].show();
        });
        box.addView(categoryBtn, lp(-1, Ui.dp(this, 52.0f), 0, 12, 0, 0));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        final Dialog[] holder = new Dialog[1];
        TextView cancel = Ui.textButton(this, getString(R.string.own_service_cancel), R.color.muted);
        cancel.setMinHeight(Ui.dp(this, 52.0f));
        cancel.setOnClickListener(v -> holder[0].dismiss());
        TextView save = Ui.primaryButton(this, getString(R.string.own_service_save), R.color.primary);
        save.setMinHeight(Ui.dp(this, 52.0f));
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
            OwnServices.Service s = new OwnServices.Service();
            s.id = existing == null ? OwnServices.newId() : existing.id;
            s.name = n;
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
        box.addView(row, lp(-1, -2, 0, 20, 0, 0));

        holder[0] = Ui.modalScroll(this, box);
        holder[0].show();
    }

    private void confirmDelete(final OwnServices.Service s) {
        Prompt.confirm(this, getString(R.string.own_service_delete_title, s.name), getString(R.string.own_service_delete_body),
                getString(R.string.own_service_delete), () -> {
                    OwnServices.delete(this, s.id);
                    render();
                }).show();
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
        e.setTextSize(16.0f);
        e.setTextColor(Ui.color(this, R.color.text));
        e.setHintTextColor(Ui.color(this, R.color.muted));
        e.setMinHeight(Ui.dp(this, 52.0f));
        int p = Ui.dp(this, 18.0f);
        e.setPadding(p, Ui.dp(this, 14.0f), p, Ui.dp(this, 14.0f));
        e.setBackground(Ui.ripple(this, Ui.card(this, 14.0f), 14.0f));
        return e;
    }

    private LinearLayout.LayoutParams lp(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(Ui.dp(this, l), Ui.dp(this, t), Ui.dp(this, r), Ui.dp(this, b));
        return p;
    }
}
