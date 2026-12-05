package app.androidfarming;

import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.UUID;
import org.json.JSONObject;

/** Add or edit one bot package: name, SMM panel, service ID from that panel, customer price, limits, on/off. */
public class BotPackageActivity extends BaseActivity {
    private JSONObject original;
    private EditText name;
    private EditText sid;
    private EditText price;
    private EditText min;
    private EditText max;
    private TextView panelButton;
    private TextView onButton;
    private int panelIndex;
    private boolean on = true;
    private String panelId = "";
    private java.util.List<SmmStore.Panel> panels;

    @Override
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        String id = getIntent().getStringExtra("id");
        try {
            original = id == null ? null : BotStore.packageById(this, id);
        } catch (Exception e) {
            original = null;
        }
        panels = SmmStore.panels(this);
        LinearLayout[] out = new LinearLayout[1];
        LinearLayout root = BotUi.screen(this, original == null ? "New package" : "Edit package", out);
        LinearLayout body = out[0];

        name = BotUi.field(this, "Package name shown to customers", "", BotUi.TEXT);
        sid = BotUi.field(this, "Service ID from the SMM panel", "", BotUi.NUMBER);
        price = BotUi.field(this, "Price per 1000 for customers (BDT)", "", BotUi.DECIMAL);
        min = BotUi.field(this, "Minimum quantity", "100", BotUi.NUMBER);
        max = BotUi.field(this, "Maximum quantity (0 = no limit)", "0", BotUi.NUMBER);

        panelButton = Ui.tonalButton(this, "");
        panelButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (panels.isEmpty()) {
                    return;
                }
                panelIndex = (panelIndex + 1) % panels.size();
                showPanel();
            }
        });
        onButton = Ui.tonalButton(this, "");
        onButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                on = !on;
                showOn();
            }
        });

        if (original != null) {
            name.setText(original.optString("name"));
            sid.setText(original.optString("sid"));
            price.setText(String.valueOf(original.optDouble("price")));
            min.setText(String.valueOf(original.optLong("min")));
            max.setText(String.valueOf(original.optLong("max")));
            on = original.optBoolean("on", true);
            panelId = original.optString("panel");
            for (int i = 0; i < panels.size(); i++) {
                if (panels.get(i).id.equals(panelId)) {
                    panelIndex = i;
                }
            }
        }
        body.addView(BotUi.muted(this, "SMM panel"), BotUi.matchWrap(this, 8));
        body.addView(panelButton, BotUi.matchWrap(this, 4));
        body.addView(name, BotUi.matchWrap(this, 12));
        body.addView(sid, BotUi.matchWrap(this, 8));
        body.addView(price, BotUi.matchWrap(this, 8));
        body.addView(min, BotUi.matchWrap(this, 8));
        body.addView(max, BotUi.matchWrap(this, 8));
        body.addView(onButton, BotUi.matchWrap(this, 12));

        TextView save = Ui.primaryButton(this, "Save package", R.color.primary);
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                save();
            }
        });
        body.addView(save, BotUi.matchWrap(this, 16));
        if (original != null) {
            TextView delete = Ui.tonalButton(this, "Delete package");
            delete.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    remove();
                }
            });
            body.addView(delete, BotUi.matchWrap(this, 8));
        }
        showPanel();
        showOn();
        setContentView(root);
    }

    private void showPanel() {
        if (panels.isEmpty()) {
            panelButton.setText("No SMM panel yet. Add one in SMM panels first.");
            return;
        }
        SmmStore.Panel p = panels.get(panelIndex);
        panelId = p.id;
        panelButton.setText(p.name + "  (tap to change)");
    }

    private void showOn() {
        onButton.setText(on ? "Shown to customers: On" : "Shown to customers: Off");
    }

    private void save() {
        String nm = name.getText().toString().trim();
        String service = sid.getText().toString().trim();
        if (nm.isEmpty() || service.isEmpty() || panelId.isEmpty()) {
            Toast.makeText(this, "Enter a name, a service ID and choose a panel.", Toast.LENGTH_LONG).show();
            return;
        }
        double p;
        long lo;
        long hi;
        try {
            p = Double.parseDouble(price.getText().toString().trim());
            lo = Long.parseLong(min.getText().toString().trim());
            hi = Long.parseLong(max.getText().toString().trim());
        } catch (NumberFormatException e) {
            Toast.makeText(this, "Price and quantities must be numbers.", Toast.LENGTH_LONG).show();
            return;
        }
        if (p <= 0 || lo < 1 || (hi > 0 && hi < lo)) {
            Toast.makeText(this, "Check the price and the quantity limits.", Toast.LENGTH_LONG).show();
            return;
        }
        try {
            JSONObject pkg = new JSONObject();
            pkg.put("id", original == null ? UUID.randomUUID().toString().replace("-", "").substring(0, 12) : original.optString("id"));
            pkg.put("name", nm);
            pkg.put("panel", panelId);
            pkg.put("sid", service);
            pkg.put("price", p);
            pkg.put("min", lo);
            pkg.put("max", hi);
            pkg.put("on", on);
            BotStore.savePackage(this, pkg);
            finish();
        } catch (Exception e) {
            Toast.makeText(this, "Could not save the package.", Toast.LENGTH_LONG).show();
        }
    }

    private void remove() {
        try {
            BotStore.deletePackage(this, original.optString("id"));
            finish();
        } catch (Exception e) {
            Toast.makeText(this, "Could not delete the package.", Toast.LENGTH_LONG).show();
        }
    }
}
