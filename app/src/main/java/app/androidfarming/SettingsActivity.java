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
        linearLayout3.addView(sectionTitleText(getString(R.string.st_floating)));
        LinearLayout group = group();
        group.addView(permRow(getString(R.string.st_overlay), getString(R.string.st_overlay_desc), Perms.overlay(this), new View.OnClickListener() { // from class: app.androidfarming.SettingsActivity.2
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                Perms.askOverlay(SettingsActivity.this);
            }
        }));
        group.addView(Ui.divider(this));
        group.addView(permRow(getString(R.string.st_notifications), getString(R.string.st_notifications_desc), Perms.notifications(this), new View.OnClickListener() { // from class: app.androidfarming.SettingsActivity.3
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                Perms.askNotifications(SettingsActivity.this);
            }
        }));
        group.addView(Ui.divider(this));
        group.addView(permRow(getString(R.string.st_battery), getString(R.string.st_battery_desc), Perms.battery(this), new View.OnClickListener() { // from class: app.androidfarming.SettingsActivity.4
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                Perms.askBattery(SettingsActivity.this);
            }
        }));
        linearLayout3.addView(group);
        linearLayout3.addView(sectionTitleText(getString(R.string.st_security)));
        LinearLayout group2 = group();
        final boolean enabled = AppLock.enabled(this);
        Switch r6 = new Switch(this);
        r6.setChecked(enabled);
        r6.setClickable(false);
        group2.addView(row(getString(R.string.st_app_lock), getString(R.string.st_app_lock_desc), r6, new View.OnClickListener() { // from class: app.androidfarming.SettingsActivity.5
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
            group2.addView(row(getString(R.string.st_change_pin), null, null, new View.OnClickListener() { // from class: app.androidfarming.SettingsActivity.6
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    pickPinLengthThen("change");
                }
            }));
            if (AppLock.biometricHardware(this)) {
                group2.addView(Ui.divider(this));
                final Switch r5 = new Switch(this);
                r5.setChecked(AppLock.biometric(this));
                r5.setClickable(false);
                group2.addView(row(getString(R.string.st_biometric), getString(R.string.st_biometric_desc), r5, new View.OnClickListener() { // from class: app.androidfarming.SettingsActivity.7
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
        final Switch r52 = new Switch(this);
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
        linearLayout3.addView(sectionTitleText(getString(R.string.st_website_version)));
        LinearLayout group3 = group();
        boolean desktopMode = Prefs.desktopMode(this);
        group3.addView(modeRow(getString(R.string.st_desktop), getString(R.string.st_desktop_desc), desktopMode, new View.OnClickListener() { // from class: app.androidfarming.SettingsActivity.10
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                SettingsActivity.this.chooseMode(true);
            }
        }));
        group3.addView(Ui.divider(this));
        group3.addView(modeRow(getString(R.string.st_mobile), getString(R.string.st_mobile_desc), !desktopMode, new View.OnClickListener() { // from class: app.androidfarming.SettingsActivity.11
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                SettingsActivity.this.chooseMode(false);
            }
        }));
        linearLayout3.addView(group3);
        linearLayout3.addView(sectionTitle(R.string.section_general));
        LinearLayout group4 = group();
        final Switch r53 = new Switch(this);
        r53.setChecked(Prefs.dataSaver(this));
        r53.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: app.androidfarming.SettingsActivity.12
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public void onCheckedChanged(CompoundButton compoundButton, boolean z) {
                Prefs.setDataSaver(SettingsActivity.this, z);
            }
        });
        final Switch windowSwitch = new Switch(this);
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
        group4.addView(row(getString(R.string.account_check_auto), currentName + "  ·  " + lastCheckText(), null, new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                new android.app.AlertDialog.Builder(SettingsActivity.this)
                        .setTitle(R.string.account_check_auto_pick)
                        .setItems(names, new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface dialog, int which) {
                                AccountCheck.setInterval(SettingsActivity.this, intervals[which]);
                                recreate();
                            }
                        })
                        .show();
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
        group4.addView(row(getString(R.string.smm_settings_row), smmCheckText(), null, new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                startActivity(new Intent(SettingsActivity.this, SmmActivity.class));
            }
        }));
        group4.addView(Ui.divider(this));
        group4.addView(row("Telegram bot", botStatusText(), null, new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                startActivity(new Intent(SettingsActivity.this, BotDashboardActivity.class));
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
        linearLayout3.addView(sectionTitleText(getString(R.string.st_drive_section)));
        LinearLayout group6 = group();
        final boolean connected = DriveSync.signedIn(this) != null;
        final boolean unlocked = connected && DriveSync.hasPassphrase(this);
        group6.addView(row(connected ? getString(R.string.st_drive_connected) : getString(R.string.st_connect_google),
                connected
                        ? getString(R.string.st_connected_as) + DriveSync.email(this) + (unlocked ? "" : ". Locked on this device")
                        : getString(R.string.st_drive_signin_desc),
                googleBadge(), new View.OnClickListener() { // from class: app.androidfarming.SettingsActivity.drive
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                SettingsActivity.this.driveTap();
            }
        }));
        if (unlocked) {
            final Switch autoSwitch = new Switch(this);
            autoSwitch.setChecked(DriveSync.autoBackup(this));
            autoSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton compoundButton, boolean z) {
                    DriveSync.setAutoBackup(SettingsActivity.this, z);
                }
            });
            group6.addView(Ui.divider(this));
            group6.addView(row(getString(R.string.st_auto_backup), getString(R.string.st_auto_backup_desc), autoSwitch, new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    autoSwitch.toggle();
                }
            }));
            group6.addView(Ui.divider(this));
            group6.addView(row(getString(R.string.st_backup_now), backupHealthText(), null, new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    SettingsActivity.this.backupNow();
                }
            }));
            group6.addView(Ui.divider(this));
            group6.addView(row(getString(R.string.st_restore), getString(R.string.st_restore_desc), null, new View.OnClickListener() {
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
            group6.addView(row(getString(R.string.st_drive_lock), getString(R.string.st_drive_lock_desc), null, new View.OnClickListener() {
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
        linearLayout5.addView(Ui.text(this, getString(R.string.app_name), 18.0f, R.color.text, true));
        linearLayout5.addView(Ui.text(this, getString(R.string.version, new Object[]{versionName()}), 13.0f, R.color.muted, false));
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
        return row(str, str2, Ui.pill(this, z ? getString(R.string.st_allowed) : getString(R.string.st_allow), z ? R.color.chip : R.color.primary_soft, z ? R.color.success : R.color.primary_text), onClickListener);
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


    /** Shows the last recorded error so it can be copied or shared with support. Nothing is sent automatically. */
    private void showLastError() {
        String text = CrashLog.last(this);
        final String body = text == null ? getString(R.string.last_error_none) : text;
        new android.app.AlertDialog.Builder(this)
                .setTitle(R.string.last_error_title)
                .setMessage(body)
                .setPositiveButton(R.string.last_error_share, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        android.content.Intent send = new android.content.Intent(android.content.Intent.ACTION_SEND);
                        send.setType("text/plain");
                        send.putExtra(android.content.Intent.EXTRA_TEXT, body);
                        startActivity(android.content.Intent.createChooser(send, getString(R.string.last_error_share)));
                    }
                })
                .setNegativeButton(R.string.close, null)
                .show();
    }

    private View row(String str, String str2, View view, View.OnClickListener onClickListener) {
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(0);
        linearLayout.setGravity(16);
        linearLayout.setClickable(true);
        linearLayout.setMinimumHeight(Ui.dp(this, 56.0f));
        linearLayout.setPadding(Ui.dp(this, 16.0f), Ui.dp(this, 10.0f), Ui.dp(this, 16.0f), Ui.dp(this, 10.0f));
        linearLayout.setBackground(Ui.ripple(this, null, Ui.RADIUS_CARD));
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setOrientation(1);
        linearLayout2.addView(Ui.text(this, str, Ui.TEXT_LARGE, R.color.text, false));
        if (str2 != null) {
            TextView text = Ui.text(this, str2, 13.0f, R.color.muted, false);
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
            layoutParams.topMargin = Ui.dp(this, 2.0f);
            linearLayout2.addView(text, layoutParams);
        }
        linearLayout.addView(linearLayout2, new LinearLayout.LayoutParams(0, -2, 1.0f));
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
    /** One line under "Back up now": the last good save, or the last failure with its reason. */
    private String backupHealthText() {
        long ok = DriveSync.lastOk(this);
        long fail = DriveSync.lastFail(this);
        if (fail > 0 && fail >= ok) {
            return getString(R.string.drv_health_fail, Dialogs.lastLoginAgo(this, fail), DriveSync.lastFailMessage(this));
        }
        if (ok > 0) {
            return getString(R.string.drv_health_ok, Dialogs.lastLoginAgo(this, ok));
        }
        return getString(R.string.st_backup_now_desc);
    }

    /** When the SMM order statuses were last checked. */
    private String botStatusText() {
        if (!BotStore.enabled(this)) {
            return "Off";
        }
        return BotEngine.isRunning() ? "Running" : "On";
    }

    private String smmCheckText() {
        long t = SmmStore.lastChecked(this);
        return t > 0 ? getString(R.string.smm_last_check, Dialogs.lastLoginAgo(this, t)) : getString(R.string.smm_never_checked);
    }

    /** When the account check last ran for any account. */
    private String lastCheckText() {
        long last = 0L;
        for (Account a : AccountStore.get(this).all()) {
            last = Math.max(last, AccountCheck.time(this, a.id));
        }
        return last > 0 ? getString(R.string.auto_last_check, Dialogs.lastLoginAgo(this, last)) : getString(R.string.auto_never);
    }

    private void backupNow() {
        driveToast(getString(R.string.st_backing_up));
        final Context appContext = getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    DriveSync.upload(SettingsActivity.this);
                    Notifier.backupDone(appContext, getString(R.string.st_saved_to_drive));
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            driveToast(getString(R.string.st_backup_saved));
                        }
                    });
                } catch (final Exception e) {
                    String reason = e.getMessage() == null ? getString(R.string.st_unknown_error) : e.getMessage();
                    DriveSync.markFailed(appContext, reason);
                    Notifier.backupFailed(appContext, reason);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            driveToast(getString(R.string.st_backup_failed) + e.getMessage());
                        }
                    });
                }
            }
        }).start();
    }

    /** Forgets the passphrase on this device; the next backup or restore asks for it again. */
    /** Asks whether the new PIN should be 4 or 6 digits, then opens the PIN screen in the given mode. */
    private void pickPinLengthThen(final String mode) {
        new android.app.AlertDialog.Builder(this)
                .setTitle(R.string.pin_length_title)
                .setItems(new String[]{getString(R.string.pin_length_4), getString(R.string.pin_length_6)}, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        Intent intent = new Intent(SettingsActivity.this, (Class<?>) LockActivity.class);
                        intent.putExtra("mode", mode);
                        intent.putExtra("len", which == 0 ? AppLock.PIN_LEN_SHORT : AppLock.PIN_LEN);
                        SettingsActivity.this.startActivity(intent);
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void lockDrive() {
        DriveSync.forgetPassphrase(this);
        driveToast(getString(R.string.st_drive_locked));
        recreate();
    }

    private void driveTap() {
        if (DriveSync.signedIn(this) == null) {
            startActivityForResult(DriveSync.signInIntent(this), REQ_DRIVE_SIGN_IN);
        } else if (DriveSync.passphrase(this) == null) {
            askDrivePassphrase();
        } else {
            driveToast(getString(R.string.st_already_connected));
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
            driveToast(getString(R.string.st_signin_failed_paren) + code + ", code " + e.getStatusCode()
                    + "). The app's signing certificate (SHA-1) may not be registered for this Google account — see Settings.");
            return;
        } catch (Exception e) {
            driveToast(getString(R.string.st_signin_failed) + e.getMessage());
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
        final Ui.Busy dialog = new Ui.Busy(this, "Google Drive", getString(R.string.st_connecting));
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
                            ? getString(R.string.st_connected_backup)
                            : getString(R.string.st_connected_prefix) + result[0] + " accounts restored, "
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
                            driveToast(getString(R.string.st_wrong_pass));
                            askDrivePassphrase();
                        }
                    });
                    return;
                } catch (Exception e) {
                    Notifier.restoreFailed(appContext, e.getMessage() == null ? getString(R.string.st_unknown_error) : e.getMessage());
                    SettingsActivity.this.ui.post(new Runnable() {
                        @Override
                        public void run() {
                            dialog.dismiss();
                            driveToast(getString(R.string.st_could_not_connect) + e.getMessage());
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
        final android.widget.EditText input = new android.widget.EditText(this);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setHint(getString(R.string.st_team_pass));
        new android.app.AlertDialog.Builder(this)
                .setTitle(getString(R.string.st_team_backup_pass))
                .setMessage(getString(R.string.st_unlock_drive_desc))
                .setView(input)
                .setPositiveButton(getString(R.string.st_save), new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        // Any passphrase that opens the existing backup is accepted; the length rule applies only when creating one
                        String pass = input.getText().toString();
                        if (pass.isEmpty()) {
                            driveToast(getString(R.string.st_enter_pass));
                            return;
                        }
                        runDriveConnect(pass);
                    }
                })
                .setNegativeButton(getString(R.string.st_cancel), null)
                .show();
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
