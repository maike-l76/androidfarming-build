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
                "Backup complete", detail, false);
    }

    static void backupFailed(Context context, String reason) {
        show(context, CH_ALERTS, ID_ALERT, android.R.drawable.stat_notify_error,
                "Backup failed", reason, true);
    }

    /** Data was restored from a backup file or from Google Drive. */
    static void restoreDone(Context context, String detail) {
        show(context, CH_BACKUP, ID_RESTORE, android.R.drawable.stat_sys_download_done,
                "Restore complete", detail, false);
    }

    static void restoreFailed(Context context, String reason) {
        show(context, CH_ALERTS, ID_ALERT, android.R.drawable.stat_notify_error,
                "Restore failed", reason, true);
    }

    /** The automatic Google Drive backup finished. */
    static void driveDone(Context context, String detail) {
        show(context, CH_SYNC, ID_DRIVE, android.R.drawable.stat_notify_sync_noanim,
                "Drive backup saved", detail, false);
    }

    /** The automatic Google Drive backup did not finish. The next change will try again. */
    static void driveFailed(Context context, String reason) {
        show(context, CH_ALERTS, ID_ALERT, android.R.drawable.stat_notify_error,
                "Drive backup failed", reason, true);
    }

    /** Every floating window opened by one run has finished loading or been closed. */
    static void runDone(Context context, String title, int opened, int failed) {
        String text = failed == 0
                ? opened + (opened == 1 ? " window finished" : " windows finished")
                : opened + " opened, " + failed + " could not open";
        show(context, CH_WINDOWS, ID_WINDOWS, android.R.drawable.ic_menu_view,
                title == null || title.isEmpty() ? "Run complete" : title, text, false);
    }

    /** An SMM order reached Completed on the panel. Shown once, when the status changes. */
    static void orderCompleted(Context context, String service, String orderId) {
        String name = service == null || service.isEmpty() ? "Order" : service;
        show(context, CH_ALERTS, 4100 + Math.abs(orderId == null ? 0 : orderId.hashCode() % 1000),
                android.R.drawable.stat_notify_chat, "Order completed",
                name + " · Order ID " + (orderId == null ? "" : orderId), true);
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
        manager.createNotificationChannel(new NotificationChannel(CH_BACKUP, "Backups", NotificationManager.IMPORTANCE_LOW));
        manager.createNotificationChannel(new NotificationChannel(CH_SYNC, "Google Drive", NotificationManager.IMPORTANCE_LOW));
        manager.createNotificationChannel(new NotificationChannel(CH_WINDOWS, "Floating windows", NotificationManager.IMPORTANCE_LOW));
        manager.createNotificationChannel(new NotificationChannel(CH_ALERTS, "Problems", NotificationManager.IMPORTANCE_HIGH));
        manager.createNotificationChannel(new NotificationChannel(AccountCheck.CHANNEL, "Account check", NotificationManager.IMPORTANCE_DEFAULT));
    }
}
