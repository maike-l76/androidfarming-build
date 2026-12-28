package app.androidfarming;

import app.androidfarming.update.AppUpdate;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.text.DateFormat;
import java.util.Date;

/** Application profile and verified installation details. */
public final class AppProfileActivity extends BaseActivity {
    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(buildUi());
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.color.bg));

        TextView title = Ui.screenTitle(this, "Application profile");
        root.addView(Ui.screenHeader(this, title, this::finish, Navigation.menuButton(this)),
                new LinearLayout.LayoutParams(-1, -2));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        int inset = Ui.contentInset(this);
        body.setPadding(inset, Ui.dp(this, 12), inset, Ui.dp(this, 20));

        LinearLayout identity = new LinearLayout(this);
        identity.setOrientation(LinearLayout.HORIZONTAL);
        identity.setGravity(Gravity.CENTER_VERTICAL);
        identity.setBackground(Ui.card(this, Ui.RADIUS_CARD));
        identity.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14));
        ImageView logo = new ImageView(this);
        Ui.setPrimaryLogo(logo, this);
        identity.addView(logo, new LinearLayout.LayoutParams(Ui.dp(this, 58), Ui.dp(this, 58)));
        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams brandParams = new LinearLayout.LayoutParams(0, -2, 1);
        brandParams.leftMargin = Ui.dp(this, 14);
        identity.addView(brand, brandParams);
        brand.addView(CardUi.label(this, getString(R.string.app_name), 19, R.color.text, true));
        brand.addView(Ui.text(this, "Application profile and installation details", Ui.TEXT_SMALL, R.color.muted, false));
        body.addView(identity);

        body.addView(Ui.sectionTitle(this, "APPLICATION DETAILS"));
        LinearLayout details = detailCard();
        PackageInfo info = null;
        try {
            info = getPackageManager().getPackageInfo(getPackageName(), 0);
        } catch (Exception ignored) {
        }
        String version = info == null || info.versionName == null ? AppUpdate.installed(this) : info.versionName;
        String code = info == null ? "—" : String.valueOf(Build.VERSION.SDK_INT >= 28
                ? info.getLongVersionCode() : info.versionCode);
        details.addView(detailRow("App name", getString(R.string.app_name)));
        details.addView(detailRow("Version", version));
        details.addView(detailRow("Version code", code));
        details.addView(detailRow("Package ID", getPackageName()));
        if (info != null && info.firstInstallTime > 0) {
            details.addView(detailRow("Installed", DateFormat.getDateTimeInstance().format(new Date(info.firstInstallTime))));
        }
        if (info != null && info.lastUpdateTime > 0) {
            details.addView(detailRow("Last updated", DateFormat.getDateTimeInstance().format(new Date(info.lastUpdateTime))));
        }
        body.addView(details);

        body.addView(Ui.sectionTitle(this, "DEVICE DETAILS"));
        LinearLayout device = detailCard();
        String manufacturer = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER;
        String model = Build.MODEL == null ? "" : Build.MODEL;
        device.addView(detailRow("Device", (manufacturer + " " + model).trim()));
        device.addView(detailRow("Android", Build.VERSION.RELEASE == null ? "—" : Build.VERSION.RELEASE));
        device.addView(detailRow("Android API", String.valueOf(Build.VERSION.SDK_INT)));
        device.addView(detailRow("Current mode", Prefs.landscape(this) ? "Landscape mode" : "Normal mode"));
        body.addView(device);

        TextView update = Ui.primaryButton(this, "Check for updates", R.color.primary);
        LinearLayout.LayoutParams updateParams = new LinearLayout.LayoutParams(-1, -2);
        updateParams.topMargin = Ui.dp(this, 14);
        update.setOnClickListener(v -> AppUpdate.check(this, true, found -> {
            if (isFinishing()) return;
            if (found != null) {
                AppUpdate.offer(this, found);
            } else if (AppUpdate.lastError != null) {
                Toast.makeText(this, "Could not check for updates: " + AppUpdate.lastError, Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(this, "You have the latest version (" + AppUpdate.installed(this) + ").", Toast.LENGTH_SHORT).show();
            }
        }));
        body.addView(update, updateParams);

        TextView copyright = Ui.text(this, "© Android Farming", Ui.TEXT_CAPTION, R.color.muted, false);
        copyright.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams copyrightParams = new LinearLayout.LayoutParams(-1, -2);
        copyrightParams.topMargin = Ui.dp(this, 18);
        body.addView(copyright, copyrightParams);

        scroll.addView(body, new ScrollView.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        return root;
    }

    private LinearLayout detailCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.card(this, Ui.RADIUS_CARD));
        card.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
        return card;
    }

    private View detailRow(String label, String value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.dp(this, 7), 0, Ui.dp(this, 7));
        TextView key = CardUi.label(this, label, Ui.TEXT_SMALL, R.color.muted, false);
        row.addView(key, new LinearLayout.LayoutParams(Ui.dp(this, 112), -2));
        TextView val = CardUi.label(this, value == null || value.length() == 0 ? "—" : value,
                Ui.TEXT_SMALL, R.color.text, true);
        val.setSingleLine(false);
        val.setMaxLines(3);
        val.setTextIsSelectable(true);
        row.addView(val, new LinearLayout.LayoutParams(0, -2, 1));
        return row;
    }
}
