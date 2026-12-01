package app.androidfarming;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.webkit.WebView;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.app.Dialog;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import app.androidfarming.Dialogs;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/* loaded from: classes.dex */
public class SettingsActivity extends BaseActivity {
    private static final int MAX_BACKUP_BYTES = 8388608;
    private static final int REQ_DRIVE_SIGN_IN = 85;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean created = false;

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public /* bridge */ /* synthetic */ void setContentView(View view) {
        super.setContentView(view);
    }

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public void onPause() {
        super.onPause();
    }

    @Override // app.androidfarming.BaseActivity
    public void styleSystemBars() {
        super.styleSystemBars();
    }

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        setContentView(buildUi());
    }

    private View buildUi() {
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        linearLayout.setBackgroundColor(Ui.color(this, R.color.bg));
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setOrientation(0);
        linearLayout2.setGravity(16);
        linearLayout2.setPadding(Ui.dp(this, 10.0f), 0, Ui.dp(this, 10.0f), 0);
        ImageButton iconButton = Ui.iconButton(this, R.drawable.ic_back, R.string.back, R.color.text);
        iconButton.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.SettingsActivity.1
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                SettingsActivity.this.finish();
            }
        });
        linearLayout2.addView(iconButton);
        TextView text = Ui.screenTitle(this, getString(R.string.settings));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
        layoutParams.leftMargin = Ui.dp(this, 8.0f);
        linearLayout2.addView(text, layoutParams);
        linearLayout.addView(linearLayout2, new LinearLayout.LayoutParams(-1, Ui.dp(this, 56.0f)));
        ScrollView scrollView = new ScrollView(this);
        scrollView.setVerticalScrollBarEnabled(false);
        LinearLayout linearLayout3 = new LinearLayout(this);
        linearLayout3.setOrientation(1);
        linearLayout3.setPadding(Ui.sidePad(this, 16.0f), Ui.dp(this, 4.0f), Ui.sidePad(this, 16.0f), Ui.dp(this, 32.0f));
        scrollView.addView(linearLayout3, new FrameLayout.LayoutParams(-1, -2));
        linearLayout.addView(scrollView, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        linearLayout3.addView(sectionTitleText("Floating windows"));
        LinearLayout group = group();
        group.addView(permRow("Display over other apps", "Required to show floating windows", Perms.overlay(this), new View.OnClickListener() { // from class: app.androidfarming.SettingsActivity.2
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                Perms.askOverlay(SettingsActivity.this);
            }
        }));
        group.addView(Ui.divider(this));
        group.addView(permRow("Notifications", "Keeps floating windows alive in the background", Perms.notifications(this), new View.OnClickListener() { // from class: app.androidfarming.SettingsActivity.3
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                Perms.askNotifications(SettingsActivity.this);
            }
        }));
        group.addView(Ui.divider(this));
        group.addView(permRow("Unrestricted battery", "Stops the system from closing floating windows", Perms.battery(this), new View.OnClickListener() { // from class: app.androidfarming.SettingsActivity.4
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                Perms.askBattery(SettingsActivity.this);
            }
        }));
        linearLayout3.addView(group);
        linearLayout3.addView(sectionTitleText("Security"));
        LinearLayout group2 = group();
        final boolean enabled = AppLock.enabled(this);
        Switch r6 = Ui.toggle(this);
        r6.setChecked(enabled);
        r6.setClickable(false);
        group2.addView(row("App lock", "Ask for a PIN when Android Farming is opened", r6, new View.OnClickListener() { // from class: app.androidfarming.SettingsActivity.5
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                if (enabled) {
                    Intent intent = new Intent(SettingsActivity.this, (Class<?>) LockActivity.class);
                    intent.putExtra("mode", "disable");
                    SettingsActivity.this.startActivity(intent);
                } else {
                    pickPinLengthThen("setup");
                }
            }
        }));
        if (enabled) {
            group2.addView(Ui.divider(this));
            group2.addView(row("Change PIN", null, null, new View.OnClickListener() { // from class: app.androidfarming.SettingsActivity.6
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    pickPinLengthThen("change");
                }
            }));
            if (AppLock.biometricHardware(this)) {
                group2.addView(Ui.divider(this));
                final Switch r5 = Ui.toggle(this);
                r5.setChecked(AppLock.biometric(this));
                r5.setClickable(false);
                group2.addView(row("Unlock with biometrics", "Fingerprint or face, PIN stays as backup", r5, new View.OnClickListener() { // from class: app.androidfarming.SettingsActivity.7
                    @Override // android.view.View.OnClickListener
                    public void onClick(View view) {
                        boolean z = !AppLock.biometric(SettingsActivity.this);
                        AppLock.setBiometric(SettingsActivity.this, z);
                        r5.setChecked(z);
                    }
                }));
            }
        }
        group2.addView(Ui.divider(this));
        final Switch r52 = Ui.toggle(this);
        r52.setChecked(Prefs.secureScreen(this));
        r52.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: app.androidfarming.SettingsActivity.8
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public void onCheckedChanged(CompoundButton compoundButton, boolean z) {
                Prefs.setSecureScreen(SettingsActivity.this, z);
                SettingsActivity.this.recreate();
            }
        });
        group2.addView(row(getString(R.string.screen_protect), getString(R.string.screen_protect_desc), r52, new View.OnClickListener() { // from class: app.androidfarming.SettingsActivity.9
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                r52.toggle();
            }
        }));
        linearLayout3.addView(group2);
        linearLayout3.addView(sectionTitleText("Website version"));
        LinearLayout group3 = group();
        boolean desktopMode = Prefs.desktopMode(this);
        group3.addView(modeRow("Desktop Version", "Open every page of every account as the desktop website", desktopMode, new View.OnClickListener() { // from class: app.androidfarming.SettingsActivity.10
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                SettingsActivity.this.chooseMode(true);
            }
        }));
        group3.addView(Ui.divider(this));
        group3.addView(modeRow("Mobile Version", "Open every page of every account as the mobile website", !desktopMode, new View.OnClickListener() { // from class: app.androidfarming.SettingsActivity.11
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                SettingsActivity.this.chooseMode(false);
            }
        }));
        linearLayout3.addView(group3);
        linearLayout3.addView(sectionTitle(R.string.section_general));
        LinearLayout group4 = group();
        final Switch r53 = Ui.toggle(this);
        r53.setChecked(Prefs.dataSaver(this));
        r53.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: app.androidfarming.SettingsActivity.12
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public void onCheckedChanged(CompoundButton compoundButton, boolean z) {
                Prefs.setDataSaver(SettingsActivity.this, z);
            }
        });
        final Switch windowSwitch = Ui.toggle(this);
        windowSwitch.setChecked(Prefs.windowOn(this));
        final int from = Prefs.windowStart(this);
        final int to = Prefs.windowEnd(this);
        windowSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton compoundButton, boolean z) {
                Prefs.setWindow(SettingsActivity.this, z, Prefs.windowStart(SettingsActivity.this), Prefs.windowEnd(SettingsActivity.this));
                final Context app = getApplicationContext();
                BgWork.run(new Runnable() {
                    @Override
                    public void run() {
                        FloatSchedule.apply(app);
                        FloatSchedule.reschedule(app);
                    }
                });
            }
        });
        group4.addView(row(getString(R.string.work_window), getString(R.string.work_window_desc), windowSwitch, new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                windowSwitch.toggle();
            }
        }));
        group4.addView(row(getString(R.string.work_window_time), String.format(java.util.Locale.US, "%02d:%02d – %02d:%02d", from / 60, from % 60, to / 60, to % 60), null, new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                pickWindow();
            }
        }));
        group4.addView(row(getString(R.string.data_saver), getString(R.string.data_saver_desc), r53, new View.OnClickListener() { // from class: app.androidfarming.SettingsActivity.13
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                r53.toggle();
            }
        }));
        group4.addView(Ui.divider(this));
        final long[] intervals = {0L, 6L * 3600000L, 24L * 3600000L};
        final String[] names = {getString(R.string.account_check_auto_off), getString(R.string.account_check_auto_6h), getString(R.string.account_check_auto_24h)};
        long current = AccountCheck.interval(this);
        String currentName = current == intervals[1] ? names[1] : current == intervals[2] ? names[2] : names[0];
        group4.addView(row(getString(R.string.account_check_auto), currentName, null, new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                int chosen = current == intervals[1] ? 1 : current == intervals[2] ? 2 : 0;
                Ui.choice(SettingsActivity.this, getString(R.string.account_check_auto_pick), names, chosen, new Ui.Pick() {
                    @Override
                    public void onPick(int which) {
                        AccountCheck.setInterval(SettingsActivity.this, intervals[which]);
                        SettingsActivity.this.setContentView(SettingsActivity.this.buildUi());
                    }
                });
            }
        }));
        group4.addView(Ui.divider(this));
        group4.addView(row(getString(R.string.account_check), getString(R.string.account_check_desc), null, new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                startActivity(new Intent(SettingsActivity.this, AccountCheckActivity.class));
            }
        }));
        group4.addView(Ui.divider(this));
        group4.addView(row(getString(R.string.smm_settings_row), getString(R.string.smm_settings_desc), null, new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                startActivity(new Intent(SettingsActivity.this, SmmActivity.class));
            }
        }));
        group4.addView(Ui.divider(this));
        group4.addView(row(getString(R.string.last_error_title), getString(R.string.last_error_desc), null, new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                showLastError();
            }
        }));
        group4.addView(row(getString(R.string.clear_cache), getString(R.string.clear_cache_desc), null, new View.OnClickListener() { // from class: app.androidfarming.SettingsActivity.14
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                SettingsActivity.this.clearCache();
            }
        }));
        linearLayout3.addView(group4);
        linearLayout3.addView(sectionTitleText("Google Drive"));
        LinearLayout group6 = group();
        final boolean connected = DriveSync.signedIn(this) != null;
        final boolean unlocked = connected && DriveSync.hasPassphrase(this);
        group6.addView(row(connected ? "Google Drive connected" : "Connect Google",
                connected
                        ? "Connected as " + DriveSync.email(this) + (unlocked ? "" : ". Locked on this device")
                        : "Sign in with the team Gmail to load and back up all data",
                googleBadge(), new View.OnClickListener() { // from class: app.androidfarming.SettingsActivity.drive
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                SettingsActivity.this.driveTap();
            }
        }));
        if (unlocked) {
            final Switch autoSwitch = Ui.toggle(this);
            autoSwitch.setChecked(DriveSync.autoBackup(this));
            autoSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton compoundButton, boolean z) {
                    DriveSync.setAutoBackup(SettingsActivity.this, z);
                }
            });
            group6.addView(Ui.divider(this));
            group6.addView(row("Automatic backup", "Backs up after changes. Only the encrypted file goes to Drive", autoSwitch, new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    autoSwitch.toggle();
                }
            }));
            group6.addView(Ui.divider(this));
            group6.addView(row("Back up now", "Save the current accounts and pages to Drive", null, new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    SettingsActivity.this.backupNow();
                }
            }));
            group6.addView(Ui.divider(this));
            group6.addView(row("Restore from Drive", "Load accounts and pages from the Drive backup", null, new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    // A saved passphrase that cannot be read on this device (for example after a reinstall) is asked for again
                    String saved = DriveSync.passphrase(SettingsActivity.this);
                    if (saved == null) {
                        askDrivePassphrase();
                    } else {
                        runDriveConnect(saved);
                    }
                }
            }));
            group6.addView(Ui.divider(this));
            group6.addView(row("Lock Drive on this device", "Asks for the passphrase again before the next backup or restore", null, new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    SettingsActivity.this.lockDrive();
                }
            }));
        }
        linearLayout3.addView(group6);
        linearLayout3.addView(sectionTitle(R.string.section_about));
        LinearLayout group7 = group();
        group7.setPadding(Ui.dp(this, 18.0f), Ui.dp(this, 18.0f), Ui.dp(this, 18.0f), Ui.dp(this, 18.0f));
        LinearLayout linearLayout4 = new LinearLayout(this);
        linearLayout4.setOrientation(0);
        linearLayout4.setGravity(16);
        ImageView imageView = new ImageView(this);
        imageView.setImageResource(R.mipmap.ic_launcher);
        linearLayout4.addView(imageView, new LinearLayout.LayoutParams(Ui.dp(this, 52.0f), Ui.dp(this, 52.0f)));
        LinearLayout linearLayout5 = new LinearLayout(this);
        linearLayout5.setOrientation(1);
        linearLayout5.addView(Ui.text(this, getString(R.string.app_name), Ui.TEXT_HEADLINE, R.color.text, true));
        linearLayout5.addView(Ui.text(this, getString(R.string.version, new Object[]{versionName()}), Ui.TEXT_SMALL, R.color.muted, false));
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-2, -2);
        layoutParams2.leftMargin = Ui.dp(this, 14.0f);
        linearLayout4.addView(linearLayout5, layoutParams2);
        group7.addView(linearLayout4);
        linearLayout3.addView(group7);
        return linearLayout;
    }

    public void chooseMode(boolean z) {
        if (Prefs.desktopMode(this) != z) {
            Prefs.setDesktopMode(this, z);
            setContentView(buildUi());
        }
    }

    private View modeRow(String str, String str2, boolean z, View.OnClickListener onClickListener) {
        FrameLayout frameLayout = new FrameLayout(this);
        int color = Ui.color(this, R.color.primary);
        GradientDrawable shape = Ui.shape(0, Ui.dp(this, 12.0f));
        shape.setStroke(Ui.dp(this, 2.0f), z ? color : Ui.color(this, R.color.muted));
        frameLayout.setBackground(shape);
        if (z) {
            View view = new View(this);
            view.setBackground(Ui.shape(color, Ui.dp(this, 7.0f)));
            frameLayout.addView(view, new FrameLayout.LayoutParams(Ui.dp(this, 12.0f), Ui.dp(this, 12.0f), 17));
        }
        frameLayout.setMinimumWidth(Ui.dp(this, 24.0f));
        frameLayout.setMinimumHeight(Ui.dp(this, 24.0f));
        return row(str, str2, frameLayout, onClickListener);
    }

    private TextView sectionTitleText(String str) {
        return Ui.sectionTitle(this, str);
    }

    private View permRow(String str, String str2, boolean z, View.OnClickListener onClickListener) {
        return row(str, str2, Ui.pill(this, z ? "Allowed" : "Allow", z ? R.color.chip : R.color.primary_soft, z ? R.color.success : R.color.primary_text), onClickListener);
    }

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public void onResume() {
        super.onResume();
        if (this.created) {
            setContentView(buildUi());
        }
        this.created = true;
    }

    private TextView sectionTitle(int i) {
        return Ui.sectionTitle(this, getString(i));
    }

    private LinearLayout group() {
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        linearLayout.setBackground(Ui.card(this, Ui.RADIUS_CARD));
        return linearLayout;
    }

    private TextView valueText(String str) {
        return Ui.text(this, str, Ui.TEXT_LARGE, R.color.primary_text, true);
    }

    /** Shows the last recorded error so it can be copied or shared with support. Nothing is sent automatically. */
    private void showLastError() {
        String text = CrashLog.last(this);
        final String body = text == null ? getString(R.string.last_error_none) : text;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 20.0f), Ui.dp(this, 20.0f), Ui.dp(this, 20.0f), Ui.dp(this, 16.0f));
        box.addView(Ui.text(this, getString(R.string.last_error_title), Ui.TEXT_TITLE, R.color.text, true));
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        TextView msg = Ui.text(this, body, Ui.TEXT_SMALL, R.color.muted, false);
        msg.setTextIsSelectable(true);
        scroll.addView(msg);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 240.0f));
        sp.topMargin = Ui.dp(this, 10.0f);
        box.addView(scroll, sp);
        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(android.view.Gravity.END);
        final android.app.Dialog dialog = Ui.modal(this, box);
        TextView close = Ui.textButton(this, getString(R.string.close), R.color.muted);
        close.setOnClickListener(v -> dialog.dismiss());
        TextView share = Ui.primaryButton(this, getString(R.string.last_error_share), R.color.primary);
        share.setOnClickListener(v -> {
            dialog.dismiss();
            android.content.Intent send = new android.content.Intent(android.content.Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(android.content.Intent.EXTRA_TEXT, body);
            startActivity(android.content.Intent.createChooser(send, getString(R.string.last_error_share)));
        });
        buttons.addView(close);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-2, -2);
        bp.leftMargin = Ui.dp(this, 8.0f);
        buttons.addView(share, bp);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, -2);
        box.addView(buttons, bl);
        dialog.show();
    }

    private View row(String str, String str2, View view, View.OnClickListener onClickListener) {
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(0);
        linearLayout.setGravity(16);
        linearLayout.setClickable(true);
        linearLayout.setMinimumHeight(Ui.dp(this, 60.0f));
        linearLayout.setPadding(Ui.dp(this, 16.0f), Ui.dp(this, 12.0f), Ui.dp(this, 16.0f), Ui.dp(this, 12.0f));
        linearLayout.setBackground(Ui.ripple(this, null, Ui.RADIUS_CARD));
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setOrientation(1);
        linearLayout2.addView(Ui.text(this, str, Ui.TEXT_LARGE, R.color.text, false));
        if (str2 != null) {
            TextView text = Ui.text(this, str2, Ui.TEXT_SMALL, R.color.muted, false);
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
            layoutParams.topMargin = Ui.dp(this, 2.0f);
            linearLayout2.addView(text, layoutParams);
        }
        linearLayout.addView(linearLayout2, new LinearLayout.LayoutParams(0, -2, 1.0f));
        if (view == null && onClickListener != null) {
            TextView chevron = Ui.text(this, "\u203A", 22.0f, R.color.muted, false);
            chevron.setPadding(Ui.dp(this, 8.0f), 0, 0, 0);
            linearLayout.addView(chevron, new LinearLayout.LayoutParams(-2, -2));
        }
        if (view != null) {
            LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-2, -2);
            layoutParams2.leftMargin = Ui.dp(this, 12.0f);
            linearLayout.addView(view, layoutParams2);
        }
        linearLayout.setOnClickListener(onClickListener);
        return linearLayout;
    }

    public void clearCache() {
        try {
            WebView webView = new WebView(this);
            webView.clearCache(true);
            webView.destroy();
        } catch (Throwable th) {
        }
        Ui.toast(this, R.string.cache_cleared);
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "";
        }
    }

    @Override // android.app.Activity
    protected void onActivityResult(int i, int i2, Intent intent) {
        super.onActivityResult(i, i2, intent);
        if (i == REQ_DRIVE_SIGN_IN) {
            // BUG FIX: this used to run only when i2 == RESULT_OK. The Google account picker
            // finishes with RESULT_CANCELED (not RESULT_OK) whenever sign-in itself fails after
            // an account is picked — wrong/missing SHA-1 on the OAuth client, no network, the
            // account not added as a test user, etc. With the old check, that failure was
            // thrown away right here and the user saw nothing happen at all. Now every outcome
            // reaches onDriveSignIn(), which already knows how to report a real failure.
            onDriveSignIn(intent);
        }
    }

    /** Google "G" on a white circle: logo drawn at 24dp, centred in a 40dp badge. */
    private View googleBadge() {
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_google);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setAdjustViewBounds(false);
        logo.setContentDescription("Google");
        int pad = Ui.dp(this, 8);
        logo.setPadding(pad, pad, pad, pad);
        android.graphics.drawable.GradientDrawable circle = new android.graphics.drawable.GradientDrawable();
        circle.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        circle.setColor(0xFFFFFFFF);
        circle.setStroke(Ui.dp(this, 1), 0xFFDADCE0);
        logo.setBackground(circle);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40));
        lp.gravity = android.view.Gravity.CENTER_VERTICAL;
        logo.setLayoutParams(lp);
        return logo;
    }

    /** Uploads the backup now, off the UI thread, and reports the result (toast and notification). */
    private void backupNow() {
        driveToast("Backing up...");
        final Context appContext = getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    DriveSync.upload(SettingsActivity.this);
                    Notifier.backupDone(appContext, "Accounts and pages saved to Google Drive");
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            driveToast("Backup saved to Google Drive");
                        }
                    });
                } catch (final Exception e) {
                    Notifier.backupFailed(appContext, e.getMessage() == null ? "Unknown error" : e.getMessage());
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            driveToast("Backup failed: " + e.getMessage());
                        }
                    });
                }
            }
        }).start();
    }

    /** Forgets the passphrase on this device; the next backup or restore asks for it again. */
    /** Asks whether the new PIN should be 4 or 6 digits, then opens the PIN screen in the given mode. */
    private void pickPinLengthThen(final String mode) {
        Ui.choice(this, getString(R.string.pin_length_title),
                new String[]{getString(R.string.pin_length_4), getString(R.string.pin_length_6)}, -1, new Ui.Pick() {
                    @Override
                    public void onPick(int which) {
                        Intent intent = new Intent(SettingsActivity.this, (Class<?>) LockActivity.class);
                        intent.putExtra("mode", mode);
                        intent.putExtra("len", which == 0 ? AppLock.PIN_LEN_SHORT : AppLock.PIN_LEN);
                        SettingsActivity.this.startActivity(intent);
                    }
                });
    }

    private void lockDrive() {
        DriveSync.forgetPassphrase(this);
        driveToast("Drive locked on this device");
        recreate();
    }

    private void driveTap() {
        if (DriveSync.signedIn(this) == null) {
            startActivityForResult(DriveSync.signInIntent(this), REQ_DRIVE_SIGN_IN);
        } else if (DriveSync.passphrase(this) == null) {
            askDrivePassphrase();
        } else {
            driveToast("Already connected. Backups run automatically.");
        }
    }

    private void onDriveSignIn(Intent intent) {
        try {
            com.google.android.gms.auth.api.signin.GoogleSignIn.getSignedInAccountFromIntent(intent)
                    .getResult(com.google.android.gms.common.api.ApiException.class);
        } catch (com.google.android.gms.common.api.ApiException e) {
            // The user closing the account picker without picking anything is not an error.
            if (e.getStatusCode() == com.google.android.gms.common.api.CommonStatusCodes.CANCELED) {
                return;
            }
            String code = com.google.android.gms.auth.api.signin.GoogleSignInStatusCodes.getStatusCodeString(e.getStatusCode());
            driveToast("Google sign-in failed (" + code + ", code " + e.getStatusCode()
                    + "). The app's signing certificate (SHA-1) may not be registered for this Google account — see Settings.");
            return;
        } catch (Exception e) {
            driveToast("Google sign-in failed: " + e.getMessage());
            return;
        }
        String saved = DriveSync.passphrase(this);
        if (saved == null) {
            askDrivePassphrase();
        } else {
            runDriveConnect(saved);
        }
    }

    /** Verifies the passphrase against Drive and loads the data, showing each step. */
    private void runDriveConnect(final String pass) {
        final Ui.Busy dialog = new Ui.Busy(this, "Google Drive", "Connecting...");
        final Context appContext = getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String message;
                final boolean ok;
                final boolean wrong;
                try {
                    int[] result = DriveSync.connectAndLoad(SettingsActivity.this, pass, new DriveSync.Progress() {
                        @Override
                        public void step(final String text) {
                            SettingsActivity.this.ui.post(new Runnable() {
                                @Override
                                public void run() {
                                    dialog.setMessage(text);
                                }
                            });
                        }
                    });
                    ok = true;
                    wrong = false;
                    message = result[1] == 1
                            ? "Google Drive connected. Backup created from this device."
                            : "Google Drive connected. " + result[0] + " accounts restored, "
                              + result[2] + " still signed in, " + result[3] + " Work Places and "
                              + result[4] + " links restored.";
                    if (result[1] != 1) {
                        // Data was loaded from Drive: that is a restore
                        Notifier.restoreDone(appContext, result[0] + " accounts and " + result[4] + " links restored from Google Drive");
                    }
                } catch (DriveSync.WrongPassphrase e) {
                    DriveSync.forgetPassphrase(SettingsActivity.this);
                    SettingsActivity.this.ui.post(new Runnable() {
                        @Override
                        public void run() {
                            dialog.dismiss();
                            driveToast("Wrong passphrase. Please try again.");
                            askDrivePassphrase();
                        }
                    });
                    return;
                } catch (Exception e) {
                    Notifier.restoreFailed(appContext, e.getMessage() == null ? "Unknown error" : e.getMessage());
                    SettingsActivity.this.ui.post(new Runnable() {
                        @Override
                        public void run() {
                            dialog.dismiss();
                            driveToast("Could not connect: " + e.getMessage());
                        }
                    });
                    return;
                }
                SettingsActivity.this.ui.post(new Runnable() {
                    @Override
                    public void run() {
                        dialog.dismiss();
                        driveToast(message);
                        SettingsActivity.this.recreate();
                    }
                });
            }
        }).start();
    }

    private void driveToast(final String text) {
        this.ui.post(new Runnable() {
            @Override
            public void run() {
                android.widget.Toast.makeText(SettingsActivity.this, text, 1).show();
            }
        });
    }

    private void askDrivePassphrase() {
        final android.widget.EditText input = Ui.input(this, "Team passphrase", true);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 20.0f);
        box.setPadding(pad, pad, pad, pad);
        box.addView(Ui.text(this, "Team backup passphrase", Ui.TEXT_HEADLINE, R.color.text, true));
        TextView hint = Ui.text(this, "Enter the team passphrase to unlock the Drive backup on this device.", Ui.TEXT_SMALL, R.color.muted, false);
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(-1, -2);
        hintParams.topMargin = Ui.dp(this, 6.0f);
        box.addView(hint, hintParams);
        LinearLayout.LayoutParams fieldParams = new LinearLayout.LayoutParams(-1, -2);
        fieldParams.topMargin = Ui.dp(this, 16.0f);
        box.addView(input, fieldParams);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        TextView cancel = Ui.textButton(this, "Cancel", R.color.muted);
        TextView save = Ui.primaryButton(this, "Save", R.color.primary);
        row.addView(cancel, new LinearLayout.LayoutParams(0, -2, 1.0f));
        LinearLayout.LayoutParams saveParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
        saveParams.leftMargin = Ui.dp(this, 8.0f);
        row.addView(save, saveParams);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
        rowParams.topMargin = Ui.dp(this, 22.0f);
        box.addView(row, rowParams);
        final Dialog modal = Ui.modal(this, box);
        cancel.setOnClickListener(v -> modal.dismiss());
        save.setOnClickListener(v -> {
            // Any passphrase that opens the existing backup is accepted; the length rule applies only when creating one
            String pass = input.getText().toString();
            if (pass.isEmpty()) {
                driveToast("Enter the passphrase");
                return;
            }
            modal.dismiss();
            runDriveConnect(pass);
        });
        modal.show();
    }

    /** Asks for the window start and then its end, saves it, and applies it. */
    private void pickWindow() {
        final int start = Prefs.windowStart(this);
        new android.app.TimePickerDialog(this, new android.app.TimePickerDialog.OnTimeSetListener() {
            @Override
            public void onTimeSet(android.widget.TimePicker picker, final int h1, final int m1) {
                final int startMinutes = h1 * 60 + m1;
                new android.app.TimePickerDialog(SettingsActivity.this, new android.app.TimePickerDialog.OnTimeSetListener() {
                    @Override
                    public void onTimeSet(android.widget.TimePicker p2, int h2, int m2) {
                        Prefs.setWindow(SettingsActivity.this, Prefs.windowOn(SettingsActivity.this), startMinutes, h2 * 60 + m2);
                        final Context app = getApplicationContext();
                        BgWork.run(new Runnable() {
                            @Override
                            public void run() {
                                FloatSchedule.apply(app);
                                FloatSchedule.reschedule(app);
                            }
                        });
                        recreate();
                    }
                }, Prefs.windowEnd(SettingsActivity.this) / 60, Prefs.windowEnd(SettingsActivity.this) % 60, true).show();
            }
        }, start / 60, start % 60, true).show();
    }
}
