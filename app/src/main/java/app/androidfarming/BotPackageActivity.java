package app.androidfarming;

import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.List;
import java.util.UUID;
import org.json.JSONObject;

/** Add or edit one package: name, quantity, customer price, service ID, optional panel, and on/off. */
public class BotPackageActivity extends BaseActivity {
    private JSONObject original;
    private EditText name;
    private EditText sid;
    private EditText qty;
    private EditText price;
    private EditText position;
    private EditText offer;
    private TextView panelButton;
    /** The two clear choices: the own server, or an SMM panel. */
    private TextView ownChoice;
    private TextView panelChoice;
    private TextView onButton;
    private List<SmmStore.Panel> panels;
    /** 0 = default panel (the package keeps no panel of its own), 1..n = that panel. */
    private int panelIndex;
    private boolean on = true;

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
        qty = BotUi.field(this, "Followers in this package", "", BotUi.NUMBER);
        price = BotUi.field(this, "Price for customers (BDT)", "", BotUi.DECIMAL);
        sid = BotUi.field(this, "Service ID on the SMM panel", "18858", BotUi.NUMBER);
        position = BotUi.field(this, "Position in the list (1 = first)", String.valueOf(BotStore.nextOrder(this)), BotUi.NUMBER);
        offer = BotUi.field(this, "Offer text shown to customers (optional)", "", BotUi.TEXT);

        panelButton = Ui.tonalButton(this, "");
        panelButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                panelIndex = (panelIndex + 1) % (panels.size() + 2);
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
            qty.setText(String.valueOf(original.optLong("qty")));
            price.setText(String.valueOf(original.optDouble("price")));
            on = original.optBoolean("on", true);
            position.setText(String.valueOf(original.optInt("order", 1)));
            offer.setText(original.optString("offer", ""));
            String own = original.optString("panel", "");
            for (int i = 0; i < panels.size(); i++) {
                if (panels.get(i).id.equals(own)) {
                    panelIndex = i + 1;
                }
            }
            if (SmmStore.OWN.equals(own)) {
                panelIndex = ownIndex();
            }
        }
        body.addView(BotUi.muted(this, "Name, followers and price are what customers see. The service ID is the one on your SMM panel."),
                BotUi.matchWrap(this, 4));
        body.addView(name, BotUi.matchWrap(this, 12));
        body.addView(qty, BotUi.matchWrap(this, 8));
        body.addView(price, BotUi.matchWrap(this, 8));
        body.addView(sid, BotUi.matchWrap(this, 8));
        body.addView(BotUi.muted(this, "Position sets the order in the customer list. The offer is shown under the package."),
                BotUi.matchWrap(this, 12));
        body.addView(position, BotUi.matchWrap(this, 4));
        body.addView(offer, BotUi.matchWrap(this, 8));
        body.addView(BotUi.muted(this, "Where does this order go?"), BotUi.matchWrap(this, 12));
        ownChoice = Ui.tonalButton(this, "নিজের সার্ভার (Own server)");
        ownChoice.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                panelIndex = ownIndex();
                showPanel();
            }
        });
        panelChoice = Ui.tonalButton(this, "SMM panel");
        panelChoice.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (ownSelected()) {
                    panelIndex = 0;
                }
                showPanel();
            }
        });
        LinearLayout choices = new LinearLayout(this);
        choices.setOrientation(LinearLayout.VERTICAL);
        choices.addView(ownChoice, BotUi.matchWrap(this, 4));
        choices.addView(panelChoice, BotUi.matchWrap(this, 6));
        body.addView(choices, BotUi.matchWrap(this, 4));
        body.addView(BotUi.muted(this, "SMM panel for this package (only when the order goes to a panel)"), BotUi.matchWrap(this, 8));
        body.addView(panelButton, BotUi.matchWrap(this, 4));
        body.addView(onButton, BotUi.matchWrap(this, 14));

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

    /** The last choice in the cycle: the own server (no SMM panel, no service ID). */
    private int ownIndex() {
        return panels.size() + 1;
    }

    private boolean ownSelected() {
        return panelIndex == ownIndex();
    }

    private void showPanel() {
        boolean own = ownSelected();
        sid.setVisibility(own ? View.GONE : View.VISIBLE);
        panelButton.setVisibility(own ? View.GONE : View.VISIBLE);
        // The selected choice is filled; the other one is a plain outline-like button.
        ownChoice.setAlpha(own ? 1.0f : 0.55f);
        panelChoice.setAlpha(own ? 0.55f : 1.0f);
        ownChoice.setText(own ? "\u2713  নিজের সার্ভার (Own server)" : "নিজের সার্ভার (Own server)");
        panelChoice.setText(own ? "SMM panel" : "\u2713  SMM panel");
        if (own) {
            return;
        }
        if (panelIndex == 0) {
            String def = BotStore.defaultPanel(this);
            SmmStore.Panel d = SmmStore.findPanel(panels, def);
            panelButton.setText("Default" + (d == null ? "" : " (" + d.name + ")") + "  -  tap to change");
            return;
        }
        panelButton.setText(panels.get(panelIndex - 1).name + "  -  tap to change");
    }

    private void showOn() {
        onButton.setText(on ? "Shown to customers: On" : "Shown to customers: Off");
    }

    private void save() {
        String nm = name.getText().toString().trim();
        String service = sid.getText().toString().trim();
        if (nm.isEmpty() || (!ownSelected() && service.isEmpty())) {
            Toast.makeText(this, "Enter a name and a service ID.", Toast.LENGTH_LONG).show();
            return;
        }
        double p;
        long q;
        int pos;
        try {
            p = Double.parseDouble(price.getText().toString().trim());
            q = Long.parseLong(qty.getText().toString().trim());
            pos = Integer.parseInt(position.getText().toString().trim());
        } catch (NumberFormatException e) {
            Toast.makeText(this, "Price, followers and position must be numbers.", Toast.LENGTH_LONG).show();
            return;
        }
        if (p <= 0 || q < 1 || pos < 1) {
            Toast.makeText(this, "Price, followers and position must be more than zero.", Toast.LENGTH_LONG).show();
            return;
        }
        try {
            JSONObject pkg = new JSONObject();
            pkg.put("id", original == null ? UUID.randomUUID().toString().replace("-", "").substring(0, 12) : original.optString("id"));
            pkg.put("name", nm);
            pkg.put("panel", ownSelected() ? SmmStore.OWN : panelIndex == 0 ? "" : panels.get(panelIndex - 1).id);
            pkg.put("sid", service);
            pkg.put("qty", q);
            pkg.put("price", p);
            pkg.put("on", on);
            pkg.put("order", pos);
            pkg.put("offer", offer.getText().toString().trim());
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
