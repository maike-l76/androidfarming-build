package app.androidfarming;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * One place for every notification the app shows. Each kind of event has its own channel,
 * so the user can mute one kind (backup, sync, floating windows) from Android settings without losing the others.
 */
final class Notifier {
    static final String CH_BACKUP = "backup";
    static final String CH_SYNC = "sync";
    static final String CH_WINDOWS = "windows";
    static final String CH_ALERTS = "alerts";
    static final String CH_ORDERS = "orders";
    static final String CH_EMERGENCY = "emergency";

    static final int ID_BACKUP = 4101;
    static final int ID_RESTORE = 4102;
    static final int ID_DRIVE = 4103;
    static final int ID_WINDOWS = 4104;
    static final int ID_ALERT = 4105;

    private Notifier() {
    }

    /** A local backup file was written. */
    static void backupDone(Context context, String detail) {
        show(context, CH_BACKUP, ID_BACKUP, android.R.drawable.stat_sys_upload_done,
                context.getString(R.string.notif_backup_done), detail, false);
    }

    static void backupFailed(Context context, String reason) {
        show(context, CH_ALERTS, ID_ALERT, android.R.drawable.stat_notify_error,
                context.getString(R.string.notif_backup_failed), reason, true);
    }

    /** Data was restored from a backup file or from Google Drive. */
    static void restoreDone(Context context, String detail) {
        show(context, CH_BACKUP, ID_RESTORE, android.R.drawable.stat_sys_download_done,
                context.getString(R.string.notif_restore_done), detail, false);
    }

    static void restoreFailed(Context context, String reason) {
        show(context, CH_ALERTS, ID_ALERT, android.R.drawable.stat_notify_error,
                context.getString(R.string.notif_restore_failed), reason, true);
    }

    /** The automatic Google Drive backup finished. */
    static void driveDone(Context context, String detail) {
        show(context, CH_SYNC, ID_DRIVE, android.R.drawable.stat_notify_sync_noanim,
                context.getString(R.string.notif_drive_backup_saved), detail, false);
    }

    /** The automatic Google Drive backup did not finish. The next change will try again. */
    static void driveFailed(Context context, String reason) {
        DriveSync.markFailed(context, reason);
        show(context, CH_ALERTS, ID_ALERT, android.R.drawable.stat_notify_error,
                context.getString(R.string.notif_drive_backup_failed), reason, true);
    }

    /** Every floating window opened by one run has finished loading or been closed. */
    static void runDone(Context context, String title, int opened, int failed) {
        String text = failed == 0
                ? opened + (opened == 1 ? " window finished" : " windows finished")
                : opened + " opened, " + failed + " could not open";
        show(context, CH_WINDOWS, ID_WINDOWS, android.R.drawable.ic_menu_view,
                title == null || title.isEmpty() ? context.getString(R.string.notif_run_done) : title, text, false);
    }

    /** An SMM order reached completed on the panel. */
    static void orderDone(Context context, String service, String orderId) {
        int id = 4300 + Math.abs(orderId.hashCode() % 1000);
        show(context, CH_ORDERS, id, android.R.drawable.stat_sys_upload_done,
                context.getString(R.string.notif_order_done),
                context.getString(R.string.notif_order_done_text, service, orderId), true);
    }

    /** A customer ordered from the own server: says what to work on and how many are pending. */
    static void ownOrder(Context context, String service, String link, int qty, int pending) {
        int id = 4400 + Math.abs((link == null ? 0 : link.hashCode()) % 1000);
        show(context, CH_ORDERS, id, android.R.drawable.stat_sys_upload_done,
                "নতুন নিজস্ব অর্ডার (" + pending + " পেন্ডিং)",
                service + "  \u00B7  " + qty + " টি  \u00B7  " + (link == null ? "" : link), true);
    }

    /** An SMM panel has no balance and a customer order is waiting: the loudest alert the app has. */
    static void fundsEmergency(Context context, String panel, int waiting) {
        show(context, CH_EMERGENCY, 4500, android.R.drawable.stat_notify_error,
                "🚨 জরুরি: API ব্যালেন্স শেষ",
                (panel == null ? "" : panel + "  \u00B7  ") + waiting + " টি অর্ডার জমা আছে। ব্যালেন্স যোগ করলে নিজে থেকে পাঠানো হবে।", true);
    }

    /** Clears the notification for one kind of event. */
    static void clear(Context context, int id) {
        NotificationManager manager = manager(context);
        if (manager != null) {
            manager.cancel(id);
        }
    }

    private static NotificationManager manager(Context context) {
        return (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
    }

    private static void show(Context context, String channel, int id, int icon, String title, String text, boolean alert) {
        try {
            NotificationManager manager = manager(context);
            if (manager == null) {
                return;
            }
            if (Build.VERSION.SDK_INT >= 26) {
                createChannels(manager, context);
            }
            Intent open = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
            PendingIntent pending = null;
            if (open != null) {
                open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                pending = PendingIntent.getActivity(context, id, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            }
            Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(context, channel)
                    : new Notification.Builder(context);
            builder.setSmallIcon(icon)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setStyle(new Notification.BigTextStyle().bigText(text))
                    .setAutoCancel(true)
                    .setOnlyAlertOnce(!alert)
                    .setShowWhen(true);
            if (pending != null) {
                builder.setContentIntent(pending);
            }
            manager.notify(id, builder.build());
        } catch (Throwable ignored) {
            // A notification must never break the action that caused it.
        }
    }

    private static void createChannels(NotificationManager manager, Context context) {
        manager.createNotificationChannel(new NotificationChannel(CH_BACKUP, context.getString(R.string.notif_backups), NotificationManager.IMPORTANCE_LOW));
        manager.createNotificationChannel(new NotificationChannel(CH_SYNC, "Google Drive", NotificationManager.IMPORTANCE_LOW));
        manager.createNotificationChannel(new NotificationChannel(CH_WINDOWS, "Floating windows", NotificationManager.IMPORTANCE_LOW));
        manager.createNotificationChannel(new NotificationChannel(CH_ORDERS, context.getString(R.string.notif_orders), NotificationManager.IMPORTANCE_HIGH));
        NotificationChannel emergency = new NotificationChannel(CH_EMERGENCY, "Emergency (no API balance)", NotificationManager.IMPORTANCE_HIGH);
        emergency.enableVibration(true);
        emergency.setVibrationPattern(new long[]{0L, 700L, 250L, 700L, 250L, 1200L});
        manager.createNotificationChannel(emergency);
        manager.createNotificationChannel(new NotificationChannel(CH_ALERTS, context.getString(R.string.notif_problems), NotificationManager.IMPORTANCE_HIGH));
        manager.createNotificationChannel(new NotificationChannel(AccountCheck.CHANNEL, context.getString(R.string.notif_account_check), NotificationManager.IMPORTANCE_DEFAULT));
    }
}
