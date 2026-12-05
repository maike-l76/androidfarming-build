package app.androidfarming;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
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
        body.addView(add, BotUi.matchWrap(this, 8));

        LinearLayout bulk = new LinearLayout(this);
        bulk.setOrientation(LinearLayout.HORIZONTAL);
        bulk.addView(tonal("Service ID", new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                changeServiceId();
            }
        }), weight());
        bulk.addView(tonal("Turn on", new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                setOn(true);
            }
        }), weightGap());
        bulk.addView(tonal("Turn off", new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                setOn(false);
            }
        }), weightGap());
        body.addView(bulk, BotUi.matchWrap(this, 14));
        TextView restore = Ui.tonalButton(this, "Restore standard packages");
        restore.setOnClickListener(new View.OnClickListener() {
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
        });
        body.addView(restore, BotUi.matchWrap(this, 8));

        LinearLayout second = new LinearLayout(this);
        second.setOrientation(LinearLayout.HORIZONTAL);
        second.addView(tonal("Select all", new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                selectAll();
            }
        }), weight());
        second.addView(tonal("Clear", new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                selected.clear();
                render();
            }
        }), weightGap());
        second.addView(tonal("Delete", new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                confirmDelete();
            }
        }), weightGap());
        body.addView(second, BotUi.matchWrap(this, 8));

        body.addView(BotUi.muted(this, "Customers see only packages that are switched on. Tap a package to edit it."),
                BotUi.matchWrap(this, 12));
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        body.addView(list, BotUi.matchWrap(this, 8));
        setContentView(root);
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
                    }
                });
                card.addView(box, new LinearLayout.LayoutParams(-2, -2));
                LinearLayout text = new LinearLayout(this);
                text.setOrientation(LinearLayout.VERTICAL);
                text.addView(Ui.text(this, p.optString("name") + (p.optBoolean("on") ? "" : "  (off)"), 16.0f, R.color.text, true));
                text.addView(BotUi.muted(this, BotStore.money(Math.round(p.optDouble("price") * 100)) + "  -  "
                        + p.optLong("qty") + " followers  -  service ID " + p.optString("sid")));
                text.addView(BotUi.muted(this, "Position " + p.optInt("order", 0) + "  -  Panel: " + panelName(p)));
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
        new AlertDialog.Builder(this)
                .setTitle("Set service ID for " + selected.size() + " package(s)")
                .setView(input)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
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
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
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
        new AlertDialog.Builder(this)
                .setTitle("Delete " + selected.size() + " package(s)?")
                .setMessage("Customers will no longer see them. Orders already placed are not affected.")
                .setPositiveButton("Delete", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        try {
                            for (String id : chosen()) {
                                BotStore.deletePackage(BotPackagesActivity.this, id);
                            }
                        } catch (Exception e) {
                            Toast.makeText(BotPackagesActivity.this, "Could not delete.", Toast.LENGTH_SHORT).show();
                        }
                        selected.clear();
                        render();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
