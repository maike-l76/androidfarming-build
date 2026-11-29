package app.androidfarming;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import java.util.Calendar;

/**
 * Daily work window. When it ends, the floating windows close and the queue waits; when it starts, the queue
 * continues where it stopped (pages already opened are not opened again).
 */
final class FloatSchedule {
    private static final int REQUEST = 4203;

    private FloatSchedule() {
    }

    /** Sets the next alarm at the next window start or end. Cancels it when the window is off. */
    static void reschedule(Context c) {
        AlarmManager alarms = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) {
            return;
        }
        PendingIntent pending = pending(c);
        if (!Prefs.windowOn(c)) {
            alarms.cancel(pending);
            return;
        }
        alarms.set(AlarmManager.RTC_WAKEUP, nextBoundary(c), pending);
    }

    /** Applies the window now: outside it, floating windows close and the queue waits; inside it, the queue resumes. */
    static void apply(Context c) {
        if (!Prefs.windowOn(c)) {
            return;
        }
        final Context app = c.getApplicationContext();
        final boolean inside = Popups.inWindow(c);
        BgWork.run(() -> {
            if (inside) {
                Popups.pump(app, 0);
            } else {
                Popups.closeAll(app);
            }
        });
    }

    private static PendingIntent pending(Context c) {
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getBroadcast(c, REQUEST, new Intent(c, FloatScheduleReceiver.class), flags);
    }

    /** The next moment (today or tomorrow) when the window starts or ends. */
    static long nextBoundary(Context c) {
        long now = System.currentTimeMillis();
        long best = Long.MAX_VALUE;
        for (int day = 0; day <= 1; day++) {
            for (int minute : new int[]{Prefs.windowStart(c), Prefs.windowEnd(c)}) {
                Calendar at = Calendar.getInstance();
                at.add(Calendar.DAY_OF_YEAR, day);
                at.set(Calendar.HOUR_OF_DAY, minute / 60);
                at.set(Calendar.MINUTE, minute % 60);
                at.set(Calendar.SECOND, 0);
                at.set(Calendar.MILLISECOND, 0);
                long t = at.getTimeInMillis();
                if (t > now && t < best) {
                    best = t;
                }
            }
        }
        return best == Long.MAX_VALUE ? now + 60L * 60L * 1000L : best;
    }
}
