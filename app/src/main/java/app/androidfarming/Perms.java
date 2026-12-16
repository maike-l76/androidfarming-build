package app.androidfarming;

import android.app.Activity;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;

/* JADX INFO: Access modifiers changed from: package-private */
/* loaded from: classes.dex */
public final class Perms {
    static final int REQ_NOTIF = 9101;

    private Perms() {
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static boolean overlay(Context context) {
        return Settings.canDrawOverlays(context);
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static boolean notifications(Context context) {
        return Build.VERSION.SDK_INT < 33 || context.checkSelfPermission("android.permission.POST_NOTIFICATIONS") == 0;
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static boolean battery(Context context) {
        try {
            return ((PowerManager) context.getSystemService("power")).isIgnoringBatteryOptimizations(context.getPackageName());
        } catch (Throwable th) {
            return false;
        }
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static boolean allGranted(Context context) {
        // Floating windows are not used on the desktop, so the overlay permission is not asked for.
        return notifications(context) && battery(context);
    }

    /** Asks for notification permission by itself, once, the first time the app starts. */
    static void autoAskNotifications(Activity activity) {
        android.content.SharedPreferences ui = activity.getSharedPreferences("ui", 0);
        if (!ui.getBoolean("notif_asked", false) && !notifications(activity)) {
            ui.edit().putBoolean("notif_asked", true).apply();
            askNotifications(activity);
        }
    }

    private static boolean start(Context context, Intent intent) {
        try {
            if (!(context instanceof Activity)) {
                intent.addFlags(268435456);
            }
            context.startActivity(intent);
            return true;
        } catch (Throwable th) {
            return false;
        }
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static void askOverlay(Context context) {
        if (!start(context, new Intent("android.settings.action.MANAGE_OVERLAY_PERMISSION", Uri.parse("package:" + context.getPackageName()))) && !start(context, new Intent("android.settings.action.MANAGE_OVERLAY_PERMISSION"))) {
            appDetails(context);
        }
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static void askNotifications(Activity activity) {
        if (Build.VERSION.SDK_INT >= 33 && !notifications(activity)) {
            try {
                activity.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIF);
                return;
            } catch (Throwable th) {
            }
        }
        if (!start(activity, new Intent("android.settings.APP_NOTIFICATION_SETTINGS").putExtra("android.provider.extra.APP_PACKAGE", activity.getPackageName()))) {
            appDetails(activity);
        }
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static void askBattery(Context context) {
        if (!start(context, new Intent("android.settings.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS", Uri.parse("package:" + context.getPackageName()))) && !start(context, new Intent("android.settings.IGNORE_BATTERY_OPTIMIZATION_SETTINGS"))) {
            appDetails(context);
        }
    }

    static void appDetails(Context context) {
        start(context, new Intent("android.settings.APPLICATION_DETAILS_SETTINGS", Uri.parse("package:" + context.getPackageName())));
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static void promptIfNeeded(final Activity activity) {
        String str;
        String str2;
        // Notifications are asked for automatically (autoAskNotifications). Only battery is offered here.
        if (!battery(activity)) {
            str = activity.getString(R.string.perm_keep_running);
            str2 = activity.getString(R.string.perm_battery_desc);
            Prompt.actions(activity, str, str2,
                    new String[]{activity.getString(R.string.perm_not_now), activity.getString(R.string.perm_allow)},
                    new Runnable[]{null, () -> Perms.askBattery(activity)}).show();
        }
    }
}
