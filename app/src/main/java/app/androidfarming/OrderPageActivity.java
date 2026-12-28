package app.androidfarming;

import app.androidfarming.authenticator.AuthenticatorActivity;
import app.androidfarming.update.AppUpdate;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * The normal portrait landing screen. The order form stays here until Start is pressed;
 * OrderPanelView then hands the selected run to DesktopActivity, which owns landscape windows.
 */
public final class OrderPageActivity extends BaseActivity {
    private OrderPanelView orderForm;
    private TextView versionChip;

    @Override
    protected int readableMaxDp() {
        return Prefs.landscape(this) ? 0 : 760;
    }

    @Override
    public void onCreate(Bundle state) {
        followPhoneRotation(this);
        super.onCreate(state);

        // Keep the same account/session recovery that previously ran on the first home screen.
        AuthenticatorActivity.migrateAccountKeys(this);
        AccountStore accounts = AccountStore.get(this);
        accounts.discardDrafts();
        accounts.recoverAll();
        AccountCheck.schedule(this);
        DriveSync.startPeriodic(this);
        Perms.autoAskNotifications(this);

        AppUpdate.check(this, true, new AppUpdate.Callback() {
            @Override
            public void done(AppUpdate.Found found) {
                if (isFinishing()) {
                    return;
                }
                if (versionChip != null) {
                    if (found != null) {
                        versionChip.setText("Update available");
                        versionChip.setContentDescription("Update available. Tap to install version " + found.version);
                        versionChip.setOnClickListener(v -> AppUpdate.offer(OrderPageActivity.this, found));
                    } else if (AppUpdate.lastError != null) {
                        versionChip.setText("Retry update");
                        versionChip.setOnClickListener(v -> checkForUpdateFromChip());
                    } else {
                        versionChip.setText("v" + AppUpdate.installed(OrderPageActivity.this));
                        versionChip.setOnClickListener(v -> checkForUpdateFromChip());
                    }
                }
            }
        });

        setContentView(buildUi());
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        if (state == null) {
            getWindow().getDecorView().postDelayed(() -> {
                if (!isFinishing()) {
                    Perms.promptIfNeeded(OrderPageActivity.this);
                }
            }, 600L);
        }
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.color.bg));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(Ui.contentInset(this), Ui.dp(this, 4.0f), Ui.contentInset(this), Ui.dp(this, 4.0f));
        header.setBackgroundColor(Ui.color(this, R.color.surface));

        ImageButton menuButton = Navigation.menuButton(this);
        header.addView(menuButton, new LinearLayout.LayoutParams(Ui.dp(this, 40.0f), Ui.dp(this, 44.0f)));

        // The brand logo is a fixed header mark; it has no click action.
        ImageView logo = new ImageView(this);
        Ui.setPrimaryLogo(logo, this);
        logo.setContentDescription(getString(R.string.app_name));
        logo.setClickable(false);
        header.addView(logo, new LinearLayout.LayoutParams(Ui.dp(this, 36.0f), Ui.dp(this, 36.0f)));

        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        titleBox.setGravity(Gravity.CENTER_VERTICAL);
        titleBox.setPadding(Ui.dp(this, 8.0f), 0, 0, 0);
        titleBox.addView(Ui.text(this, "Order Page", Ui.TEXT_HEADLINE, R.color.text, true));
        titleBox.addView(Ui.text(this, getString(R.string.app_name), Ui.TEXT_CAPTION, R.color.muted, false));
        header.addView(titleBox, new LinearLayout.LayoutParams(0, -2, 1.0f));

        versionChip = Ui.text(this, "v" + AppUpdate.installed(this), Ui.TEXT_CAPTION, R.color.muted, false);
        versionChip.setSingleLine(true);
        versionChip.setPadding(Ui.dp(this, 7.0f), Ui.dp(this, 3.0f), Ui.dp(this, 7.0f), Ui.dp(this, 3.0f));
        versionChip.setBackground(Ui.shape(Ui.color(this, R.color.chip), Ui.dp(this, Ui.RADIUS_PILL)));
        versionChip.setClickable(true);
        versionChip.setFocusable(true);
        versionChip.setContentDescription("Check for app updates");
        versionChip.setOnClickListener(v -> checkForUpdateFromChip());
        header.addView(versionChip, new LinearLayout.LayoutParams(-2, -2));

        ImageButton profileButton = Ui.iconButton(this, R.drawable.ic_profile, R.string.app_profile, R.color.text);
        profileButton.setOnClickListener(v -> Navigation.openProfile(this));
        header.addView(profileButton, new LinearLayout.LayoutParams(Ui.dp(this, 40.0f), Ui.dp(this, 44.0f)));

        ImageButton historyButton = Ui.iconButton(this, R.drawable.ic_history, R.string.order_history, R.color.text);
        historyButton.setOnClickListener(v -> Navigation.openHistory(this));
        header.addView(historyButton, new LinearLayout.LayoutParams(Ui.dp(this, 40.0f), Ui.dp(this, 44.0f)));

        root.addView(header, new LinearLayout.LayoutParams(-1, Ui.dp(this, 54.0f)));
        root.addView(Ui.divider(this));

        orderForm = new OrderPanelView(this, false);
        root.addView(orderForm, new LinearLayout.LayoutParams(-1, 0, 1.0f));

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.VERTICAL);
        footer.setPadding(Ui.contentInset(this), Ui.dp(this, 5.0f), Ui.contentInset(this), Ui.dp(this, 6.0f));
        footer.setBackgroundColor(Ui.color(this, R.color.surface));
        footer.addView(Ui.divider(this));
        View start = orderForm.startButton();
        LinearLayout.LayoutParams startParams = new LinearLayout.LayoutParams(-1, Ui.dp(this, 48.0f));
        startParams.topMargin = Ui.dp(this, 6.0f);
        footer.addView(start, startParams);
        root.addView(footer, new LinearLayout.LayoutParams(-1, -2));
        return root;
    }

    private void checkForUpdateFromChip() {
        if (versionChip == null || isFinishing()) {
            return;
        }
        versionChip.setText("Checking...");
        versionChip.setEnabled(false);
        AppUpdate.check(this, true, new AppUpdate.Callback() {
            @Override
            public void done(AppUpdate.Found found) {
                if (isFinishing() || versionChip == null) {
                    return;
                }
                versionChip.setEnabled(true);
                if (found != null) {
                    versionChip.setText("Update available");
                    versionChip.setContentDescription("Update available. Tap to install version " + found.version);
                    versionChip.setOnClickListener(v -> AppUpdate.offer(OrderPageActivity.this, found));
                    AppUpdate.offer(OrderPageActivity.this, found);
                } else if (AppUpdate.lastError != null) {
                    versionChip.setText("Retry update");
                    versionChip.setOnClickListener(v -> checkForUpdateFromChip());
                    Toast.makeText(OrderPageActivity.this, "Could not check for updates. Tap Retry update to try again.",
                            Toast.LENGTH_LONG).show();
                } else {
                    versionChip.setText("v" + AppUpdate.installed(OrderPageActivity.this));
                    versionChip.setOnClickListener(v -> checkForUpdateFromChip());
                    Toast.makeText(OrderPageActivity.this, "You have the latest version.",
                            Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        if (orderForm != null) {
            orderForm.activate();
        }
    }

    @Override
    public void onBackPressed() {
        finish();
    }
}
