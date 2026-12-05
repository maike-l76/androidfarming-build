package app.androidfarming;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

/** Keeps the customer bot polling while the phone is on. Runs as a foreground service with a visible notice. */
public class BotService extends Service {
    private static final String CHANNEL = "bot_service";
    private static final int NOTE_ID = 4620;

    /** Starts the service when the bot is switched on and has a token. */
    static void ensure(Context c) {
        if (BotStore.enabled(c) && !BotStore.token(c).isEmpty()) {
            Intent i = new Intent(c, BotService.class);
            if (Build.VERSION.SDK_INT >= 26) {
                c.startForegroundService(i);
            } else {
                c.startService(i);
            }
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Telegram bot", NotificationManager.IMPORTANCE_LOW));
            b = new Notification.Builder(this, CHANNEL);
        } else {
            b = new Notification.Builder(this);
        }
        b.setContentTitle("Telegram bot is running")
                .setContentText("Customers can order while this phone is on.")
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .setOngoing(true);
        startForeground(NOTE_ID, b.build());
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!BotStore.enabled(this) || BotStore.token(this).isEmpty()) {
            stopSelf();
            return START_NOT_STICKY;
        }
        BotEngine.start(this);
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        BotEngine.stop();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
