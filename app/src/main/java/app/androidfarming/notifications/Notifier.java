package app.androidfarming.notifications;

import app.androidfarming.R;
import app.androidfarming.AccountCheck;
import app.androidfarming.DriveSync;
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
public final class Notifier {
    public static final String CH_BACKUP = "backup";
    public static final String CH_SYNC = "sync";
    public static final String CH_WINDOWS = "windows";
    public static final String CH_ALERTS = "alerts";

    public static final int ID_BACKUP = 4101;
    public static final int ID_RESTORE = 4102;
    public static final int ID_DRIVE = 4103;
    public static final int ID_WINDOWS = 4104;
    public static final int ID_ALERT = 4105;

    private Notifier() {
    }

    /** A local backup file was written. */
    public static void backupDone(Context context, String detail) {
        show(context, CH_BACKUP, ID_BACKUP, R.drawable.ic_stat_af,
                context.getString(R.string.notif_backup_done), detail, false);
    }

    public static void backupFailed(Context context, String reason) {
        show(context, CH_ALERTS, ID_ALERT, R.drawable.ic_stat_af,
                context.getString(R.string.notif_backup_failed), reason, true);
    }

    /** Data was restored from a backup file or from Google Drive. */
    public static void restoreDone(Context context, String detail) {
        show(context, CH_BACKUP, ID_RESTORE, R.drawable.ic_stat_af,
                context.getString(R.string.notif_restore_done), detail, false);
    }

    public static void restoreFailed(Context context, String reason) {
        show(context, CH_ALERTS, ID_ALERT, R.drawable.ic_stat_af,
                context.getString(R.string.notif_restore_failed), reason, true);
    }

    /** The automatic Google Drive backup finished. */
    public static void driveDone(Context context, String detail) {
        show(context, CH_SYNC, ID_DRIVE, R.drawable.ic_stat_af,
                context.getString(R.string.notif_drive_backup_saved), detail, false);
    }

    /** The automatic Google Drive backup did not finish. The next change will try again. */
    public static void driveFailed(Context context, String reason) {
        DriveSync.markFailed(context, reason);
        show(context, CH_ALERTS, ID_ALERT, R.drawable.ic_stat_af,
                context.getString(R.string.notif_drive_backup_failed), reason, true);
    }

    /** Every floating window opened by one run has finished loading or been closed. */
    public static void runDone(Context context, String title, int opened, int failed) {
        String text = failed == 0
                ? opened + (opened == 1 ? " window finished" : " windows finished")
                : opened + " opened, " + failed + " could not open";
        show(context, CH_WINDOWS, ID_WINDOWS, R.drawable.ic_stat_af,
                title == null || title.isEmpty() ? context.getString(R.string.notif_run_done) : title, text, false);
    }

    /** Clears the notification for one kind of event. */
    public static void clear(Context context, int id) {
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
        manager.createNotificationChannel(new NotificationChannel(CH_ALERTS, context.getString(R.string.notif_problems), NotificationManager.IMPORTANCE_HIGH));
        manager.createNotificationChannel(new NotificationChannel(AccountCheck.CHANNEL, context.getString(R.string.notif_account_check), NotificationManager.IMPORTANCE_DEFAULT));
    }
}
