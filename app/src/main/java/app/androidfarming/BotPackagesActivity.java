package app.androidfarming;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;
import org.json.JSONObject;

/** The bot's own package list. Each package is a service ID from an SMM panel with its own price for customers. */
public class BotPackagesActivity extends BaseActivity {
    private LinearLayout list;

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
        body.addView(BotUi.muted(this, "Customers see only packages that are switched on. Tap a package to edit it."),
                BotUi.matchWrap(this, 12));
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        body.addView(list, BotUi.matchWrap(this, 8));
        setContentView(root);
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
                LinearLayout card = BotUi.card(this);
                card.setClickable(true);
                card.addView(Ui.text(this, p.optString("name") + (p.optBoolean("on") ? "" : "  (off)"), 16.0f, R.color.text, true));
                card.addView(BotUi.muted(this, BotStore.money(Math.round(p.optDouble("price") * 100)) + " per 1000  -  service ID "
                        + p.optString("sid") + "  -  min " + p.optLong("min") + ", max " + p.optLong("max")));
                card.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        Intent i = new Intent(BotPackagesActivity.this, BotPackageActivity.class);
                        i.putExtra("id", p.optString("id"));
                        startActivity(i);
                    }
                });
                list.addView(card, BotUi.matchWrap(this, 8));
            }
        } catch (Exception e) {
            list.addView(BotUi.muted(this, "Could not read packages."), BotUi.matchWrap(this, 0));
        }
    }
}
