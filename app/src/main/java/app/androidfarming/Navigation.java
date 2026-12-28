package app.androidfarming;

import android.app.Activity;
import android.content.Intent;
import android.widget.ImageButton;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shared navigation actions used by every top-level app screen. */
public final class Navigation {
    private Navigation() {
    }

    public static ImageButton menuButton(Activity host) {
        ImageButton button = Ui.iconButton(host, R.drawable.ic_menu, R.string.menu_navigation, R.color.text);
        button.setContentDescription("Open app menu");
        button.setOnClickListener(v -> openMenu(host));
        return button;
    }

    /** Returns to the single MainActivity navigation host and opens its drawer. */
    public static void openMenu(Activity from) {
        if (from == null || from.isFinishing()) {
            return;
        }
        Intent intent = new Intent(from, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        intent.putExtra("show_drawer", true);
        from.startActivity(intent);
    }

    public static void openHistory(Activity from) {
        openSingle(from, HistoryActivity.class);
    }

    public static void openAccountCheck(Activity from) {
        openSingle(from, AccountCheckActivity.class);
    }

    public static void openSettings(Activity from) {
        openSingle(from, SettingsActivity.class);
    }

    private static void openSingle(Activity from, Class<? extends Activity> screen) {
        if (from == null || from.isFinishing()) {
            return;
        }
        Intent intent = new Intent(from, screen);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        from.startActivity(intent);
    }

    public static void openProfile(Activity from) {
        if (from == null || from.isFinishing()) {
            return;
        }
        openSingle(from, AppProfileActivity.class);
    }

    /**
     * Shared wide-screen app shell. It is applied at BaseActivity so every top-level screen
     * (Accounts, Pages, Order Page, History, Check, Settings and Profile) gets the same rail.
     */
    static View wrapLandscape(Activity host, View content) {
        LinearLayout shell = new LinearLayout(host);
        shell.setOrientation(LinearLayout.HORIZONTAL);
        shell.setBackgroundColor(Ui.color(host, R.color.bg));
        shell.addView(landscapeRail(host),
                new LinearLayout.LayoutParams(Ui.dp(host, 72), -1));
        shell.addView(content, new LinearLayout.LayoutParams(0, -1, 1.0f));
        return shell;
    }

    private static View landscapeRail(Activity host) {
        android.widget.ScrollView scroll = new android.widget.ScrollView(host);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);

        LinearLayout rail = new LinearLayout(host);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        rail.setPadding(Ui.dp(host, 4), Ui.dp(host, 6), Ui.dp(host, 4), Ui.dp(host, 8));
        rail.setBackgroundColor(Ui.color(host, R.color.surface));

        ImageView mark = new ImageView(host);
        Ui.setPrimaryLogo(mark, host);
        mark.setClickable(false);
        rail.addView(mark, new LinearLayout.LayoutParams(Ui.dp(host, 34), Ui.dp(host, 34)));
        rail.addView(Ui.divider(host), new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(host, 1))));

        addRailItem(host, rail, R.drawable.ic_link, "Order", host instanceof OrderPageActivity,
                () -> openOrderPage(host));
        addRailItem(host, rail, R.drawable.ic_accounts, "Accounts",
                host instanceof MainActivity && ((MainActivity) host).isNavigationTab("accounts"),
                () -> openAccounts(host, "accounts"));
        addRailItem(host, rail, R.drawable.ic_pages, "Pages",
                host instanceof MainActivity && ((MainActivity) host).isNavigationTab("pages"),
                () -> openAccounts(host, "pages"));
        addRailItem(host, rail, R.drawable.ic_history, "History", host instanceof HistoryActivity,
                () -> openHistory(host));
        addRailItem(host, rail, R.drawable.ic_account_check, "Check", host instanceof AccountCheckActivity,
                () -> openAccountCheck(host));
        addRailItem(host, rail, R.drawable.ic_profile, "Profile", host instanceof AppProfileActivity,
                () -> openProfile(host));
        addRailItem(host, rail, R.drawable.ic_settings, "Settings", host instanceof SettingsActivity,
                () -> openSettings(host));

        rail.addView(Ui.divider(host), new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(host, 1))));
        addRailItem(host, rail, R.drawable.ic_refresh, "Normal", false, () -> {
            Prefs.setLandscape(host, false);
            host.recreate();
        });
        scroll.addView(rail, new android.widget.ScrollView.LayoutParams(-1, -2));
        return scroll;
    }

    private static void openAccounts(Activity host, String tab) {
        Intent intent = new Intent(host, MainActivity.class);
        intent.putExtra("tab", tab);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        host.startActivity(intent);
    }

    private static void addRailItem(Activity host, LinearLayout rail, int icon, String label,
                                    boolean selected, Runnable action) {
        LinearLayout item = new LinearLayout(host);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER);
        item.setMinimumHeight(Ui.dp(host, 46));
        item.setPadding(Ui.dp(host, 2), Ui.dp(host, 3), Ui.dp(host, 2), Ui.dp(host, 3));
        item.setBackground(Ui.ripple(host,
                Ui.shape(Ui.color(host, selected ? R.color.primary_soft : R.color.surface), Ui.dp(host, 10)), 10));

        ImageView glyph = new ImageView(host);
        glyph.setImageResource(icon);
        glyph.setColorFilter(Ui.color(host, selected ? R.color.primary_text : R.color.muted));
        glyph.setScaleType(ImageView.ScaleType.FIT_CENTER);
        item.addView(glyph, new LinearLayout.LayoutParams(Ui.dp(host, 18), Ui.dp(host, 18)));

        TextView caption = Ui.text(host, label, 9.0f,
                selected ? R.color.primary_text : R.color.muted, selected);
        caption.setGravity(Gravity.CENTER);
        caption.setSingleLine(true);
        caption.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams captionParams = new LinearLayout.LayoutParams(-1, -2);
        captionParams.topMargin = Ui.dp(host, 2);
        item.addView(caption, captionParams);

        item.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = Ui.dp(host, 2);
        params.bottomMargin = Ui.dp(host, 2);
        rail.addView(item, params);
    }

    public static void openOrderPage(Activity from) {
        if (from == null || from.isFinishing()) {
            return;
        }
        Intent intent = new Intent(from, OrderPageActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        from.startActivity(intent);
    }
}
