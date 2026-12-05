package app.androidfarming;

import android.app.Activity;
import android.app.AlertDialog;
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
        return overlay(context) && notifications(context) && battery(context);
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
        final int i;
        String str;
        String str2;
        if (!allGranted(activity)) {
            if (!overlay(activity)) {
                i = 0;
                str = activity.getString(R.string.perm_allow_float);
                str2 = activity.getString(R.string.perm_overlay_desc);
            } else if (!notifications(activity)) {
                i = 1;
                str = activity.getString(R.string.perm_allow_notif);
                str2 = activity.getString(R.string.perm_notif_desc);
            } else {
                i = 2;
                str = activity.getString(R.string.perm_keep_running);
                str2 = activity.getString(R.string.perm_battery_desc);
            }
            new AlertDialog.Builder(activity).setTitle(str).setMessage(str2).setPositiveButton(activity.getString(R.string.perm_allow), new DialogInterface.OnClickListener() { // from class: app.androidfarming.Perms.1
                @Override // android.content.DialogInterface.OnClickListener
                public void onClick(DialogInterface dialogInterface, int i2) {
                    if (i == 0) {
                        Perms.askOverlay(activity);
                    } else if (i == 1) {
                        Perms.askNotifications(activity);
                    } else {
                        Perms.askBattery(activity);
                    }
                }
            }).setNegativeButton(activity.getString(R.string.perm_not_now), (DialogInterface.OnClickListener) null).show();
        }
    }
}
