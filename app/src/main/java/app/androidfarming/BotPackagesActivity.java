package app.androidfarming;

import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONObject;

/**
 * The bot's package list. Tick packages to change several at once: service ID, on/off, or delete.
 * Tap a package to edit it.
 */
public class BotPackagesActivity extends BaseActivity {
    private LinearLayout list;
    private LinearLayout bar;
    private TextView barTitle;
    private final Set<String> selected = new HashSet<>();

    @Override
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        LinearLayout[] out = new LinearLayout[1];
        LinearLayout root = BotUi.screen(this, "Packages", out);
        LinearLayout body = out[0];

        TextView add = Ui.primaryButton(this, "Add package", R.color.primary);
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                startActivity(new Intent(BotPackagesActivity.this, BotPackageActivity.class));
            }
        });
        body.addView(add, BotUi.matchWrap(this, 4));

        // Page Follow: customers pick how many of the server's pages follow them; you set the price of one follow.
        body.addView(BotUi.muted(this, "Own services section in the bot: packages set to \"own server\" and Page Follow appear there, apart from the SMM panel packages. Customers choose how many of your pages follow them, up to the number of Pages in this app (now "
                + BotEngine.pageCount(this) + "). Set the price of one follow in BDT. 0 hides it."), BotUi.matchWrap(this, 8));
        double currentFollow = BotStore.pageFollowPrice(this);
        final EditText ownName = BotUi.field(this, "Section name for own services", BotStore.ownLabel(this), InputType.TYPE_CLASS_TEXT);
        final EditText followName = BotUi.field(this, "Page Follow button name", BotStore.followLabel(this), InputType.TYPE_CLASS_TEXT);
        final EditText followPrice = BotUi.field(this, "Price per page follow (BDT)",
                currentFollow <= 0 ? "" : (currentFollow == Math.floor(currentFollow) ? String.valueOf((long) currentFollow) : String.valueOf(currentFollow)),
                BotUi.DECIMAL);
        body.addView(ownName, BotUi.matchWrap(this, 6));
        body.addView(followName, BotUi.matchWrap(this, 6));
        body.addView(followPrice, BotUi.matchWrap(this, 6));
        TextView saveFollow = Ui.tonalButton(this, "Save own services");
        saveFollow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                String text = followPrice.getText().toString().trim();
                double value = 0.0;
                if (!text.isEmpty()) {
                    try {
                        value = Double.parseDouble(text);
                    } catch (NumberFormatException e) {
                        Toast.makeText(BotPackagesActivity.this, "Enter a number.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                }
                BotStore.setPageFollowPrice(BotPackagesActivity.this, value);
                BotStore.setLabels(BotPackagesActivity.this, ownName.getText().toString(), followName.getText().toString());
                Toast.makeText(BotPackagesActivity.this, "Saved.", Toast.LENGTH_SHORT).show();
            }
        });
        body.addView(saveFollow, BotUi.matchWrap(this, 12));

        // Shown only while packages are ticked: every bulk action lives here.
        bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setBackground(Ui.card(this, Ui.RADIUS_CARD));
        int pad = Ui.dp(this, 12.0f);
        bar.setPadding(pad, pad, pad, pad);
        bar.setVisibility(View.GONE);
        LinearLayout barTop = new LinearLayout(this);
        barTop.setOrientation(LinearLayout.HORIZONTAL);
        barTop.setGravity(Gravity.CENTER_VERTICAL);
        barTitle = Ui.text(this, "", 14.0f, R.color.text, true);
        barTop.addView(barTitle, new LinearLayout.LayoutParams(0, -2, 1.0f));
        barTop.addView(textAction("Clear", new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                selected.clear();
                render();
            }
        }));
        bar.addView(barTop, BotUi.matchWrap(this, 0));
        LinearLayout barRow = new LinearLayout(this);
        barRow.setOrientation(LinearLayout.HORIZONTAL);
        barRow.addView(tonal("Turn on", new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                setOn(true);
            }
        }), weight());
        barRow.addView(tonal("Turn off", new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                setOn(false);
            }
        }), weightGap());
        barRow.addView(tonal("Service ID", new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                changeServiceId();
            }
        }), weightGap());
        bar.addView(barRow, BotUi.matchWrap(this, 10));
        TextView delete = Ui.tonalButton(this, "Delete selected");
        delete.setTextColor(Ui.color(this, R.color.danger));
        delete.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                confirmDelete();
            }
        });
        bar.addView(delete, BotUi.matchWrap(this, 8));
        body.addView(bar, BotUi.matchWrap(this, 12));

        // Always visible: the less frequent actions, as quiet text links.
        LinearLayout tools = new LinearLayout(this);
        tools.setOrientation(LinearLayout.HORIZONTAL);
        tools.setGravity(Gravity.CENTER_VERTICAL);
        tools.addView(textAction("Select all", new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                selectAll();
            }
        }));
        tools.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1.0f));
        tools.addView(textAction("Restore standard", new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                try {
                    BotStore.restoreStandardPackages(BotPackagesActivity.this);
                    Toast.makeText(BotPackagesActivity.this, "Standard packages restored.", Toast.LENGTH_SHORT).show();
                } catch (Exception e) {
                    Toast.makeText(BotPackagesActivity.this, "Could not restore.", Toast.LENGTH_SHORT).show();
                }
                render();
            }
        }));
        body.addView(tools, BotUi.matchWrap(this, 8));

        body.addView(BotUi.muted(this, "Customers see only packages that are switched on. Tap a package to edit it."),
                BotUi.matchWrap(this, 8));
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        body.addView(list, BotUi.matchWrap(this, 12));
        setContentView(root);
    }

    /** A small text action with the app's tap feedback. */
    private TextView textAction(String label, View.OnClickListener click) {
        TextView t = Ui.text(this, label, 14.0f, R.color.primary_text, true);
        t.setPadding(Ui.dp(this, 10.0f), Ui.dp(this, 8.0f), Ui.dp(this, 10.0f), Ui.dp(this, 8.0f));
        t.setClickable(true);
        t.setOnClickListener(click);
        android.util.TypedValue tv = new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        t.setBackgroundResource(tv.resourceId);
        return t;
    }

    private void updateBar() {
        int n = selected.size();
        bar.setVisibility(n == 0 ? View.GONE : View.VISIBLE);
        barTitle.setText(n + (n == 1 ? " package selected" : " packages selected"));
    }

    private TextView tonal(String label, View.OnClickListener click) {
        TextView t = Ui.tonalButton(this, label);
        t.setOnClickListener(click);
        return t;
    }

    private static LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(0, -2, 1.0f);
    }

    private LinearLayout.LayoutParams weightGap() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1.0f);
        lp.leftMargin = Ui.dp(this, 8.0f);
        return lp;
    }

    @Override
    public void onResume() {
        super.onResume();
        render();
    }

    private void render() {
        updateBar();
        list.removeAllViews();
        try {
            List<JSONObject> packages = BotStore.packages(this);
            if (packages.isEmpty()) {
                list.addView(BotUi.muted(this, "No packages yet. Add one to start selling."), BotUi.matchWrap(this, 0));
                return;
            }
            for (final JSONObject p : packages) {
                final String id = p.optString("id");
                LinearLayout card = BotUi.card(this);
                card.setOrientation(LinearLayout.HORIZONTAL);
                card.setClickable(true);
                CheckBox box = new CheckBox(this);
                box.setChecked(selected.contains(id));
                box.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton button, boolean checked) {
                        if (checked) {
                            selected.add(id);
                        } else {
                            selected.remove(id);
                        }
                        updateBar();
                    }
                });
                card.addView(box, new LinearLayout.LayoutParams(-2, -2));
                LinearLayout text = new LinearLayout(this);
                text.setOrientation(LinearLayout.VERTICAL);
                text.addView(Ui.text(this, p.optString("name") + (p.optBoolean("on") ? "" : "  (off)"), 16.0f, R.color.text, true));
                text.addView(BotUi.muted(this, BotStore.money(Math.round(p.optDouble("price") * 100)) + "  ·  "
                        + p.optLong("qty") + " followers"));
                text.addView(BotUi.muted(this, "Service " + p.optString("sid") + "  ·  " + panelName(p)));
                if (!p.optString("offer", "").trim().isEmpty()) {
                    text.addView(BotUi.muted(this, "Offer: " + p.optString("offer").trim()));
                }
                card.addView(text, new LinearLayout.LayoutParams(0, -2, 1.0f));
                TextView edit = Ui.tonalButton(this, "Edit");
                LinearLayout.LayoutParams editLp = new LinearLayout.LayoutParams(-2, -2);
                editLp.leftMargin = Ui.dp(this, 8.0f);
                card.addView(edit, editLp);
                View.OnClickListener openEditor = new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        Intent i = new Intent(BotPackagesActivity.this, BotPackageActivity.class);
                        i.putExtra("id", id);
                        startActivity(i);
                    }
                };
                edit.setOnClickListener(openEditor);
                card.setOnClickListener(openEditor);
                list.addView(card, BotUi.matchWrap(this, 8));
            }
        } catch (Exception e) {
            list.addView(BotUi.muted(this, "Could not read packages."), BotUi.matchWrap(this, 0));
        }
    }

    private String panelName(JSONObject p) {
        String id = p.optString("panel", "");
        if (id.isEmpty()) {
            id = BotStore.defaultPanel(this);
        }
        SmmStore.Panel panel = SmmStore.findPanel(SmmStore.panels(this), id);
        if (panel != null) {
            return panel.name + (p.optString("panel", "").isEmpty() ? " (default)" : "");
        }
        return "first panel (default)";
    }

    private void selectAll() {
        try {
            for (JSONObject p : BotStore.packages(this)) {
                selected.add(p.optString("id"));
            }
        } catch (Exception ignored) {
        }
        render();
    }

    private List<String> chosen() {
        return new ArrayList<>(selected);
    }

    private void changeServiceId() {
        if (selected.isEmpty()) {
            Toast.makeText(this, "Tick the packages first.", Toast.LENGTH_SHORT).show();
            return;
        }
        final EditText input = BotUi.field(this, "New service ID", "", BotUi.NUMBER);
        Prompt.form(this, "Set service ID for " + selected.size() + " package(s)", input, "Save", () -> {
            String value = input.getText().toString().trim();
            if (value.isEmpty()) {
                return;
            }
            try {
                for (JSONObject p : BotStore.packages(BotPackagesActivity.this)) {
                    if (selected.contains(p.optString("id"))) {
                        p.put("sid", value);
                        BotStore.savePackage(BotPackagesActivity.this, p);
                    }
                }
            } catch (Exception e) {
                Toast.makeText(BotPackagesActivity.this, "Could not update.", Toast.LENGTH_SHORT).show();
            }
            render();
        }).show();
    }

    private void setOn(boolean on) {
        if (selected.isEmpty()) {
            Toast.makeText(this, "Tick the packages first.", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            for (JSONObject p : BotStore.packages(this)) {
                if (selected.contains(p.optString("id"))) {
                    p.put("on", on);
                    BotStore.savePackage(this, p);
                }
            }
        } catch (Exception e) {
            Toast.makeText(this, "Could not update.", Toast.LENGTH_SHORT).show();
        }
        render();
    }

    private void confirmDelete() {
        if (selected.isEmpty()) {
            Toast.makeText(this, "Tick the packages first.", Toast.LENGTH_SHORT).show();
            return;
        }
        Prompt.confirm(this, "Delete " + selected.size() + " package(s)?",
                "Customers will no longer see them. Orders already placed are not affected.", "Delete", () -> {
            try {
                for (String id : chosen()) {
                    BotStore.deletePackage(BotPackagesActivity.this, id);
                }
            } catch (Exception e) {
                Toast.makeText(BotPackagesActivity.this, "Could not delete.", Toast.LENGTH_SHORT).show();
            }
            selected.clear();
            render();
        }).show();
    }
}
