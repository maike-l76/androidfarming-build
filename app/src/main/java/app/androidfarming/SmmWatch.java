package app.androidfarming;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import java.util.List;
import java.util.Locale;
import org.json.JSONObject;

/**
 * Watches open SMM orders in the background, so an order that completes raises a notification
 * even when the app is closed. Runs from a repeating alarm that exists only while an order is open.
 */
final class SmmWatch {
    static final long EVERY_MS = 15L * 60L * 1000L;
    private static final int REQUEST = 4210;

    private SmmWatch() {
    }

    /** True once the panel reports a final state: completed, canceled, refunded, failed or partial. */
    static boolean finished(SmmStore.Order o) {
        if (o == null || o.lastStatus == null) {
            return false;
        }
        String ls = o.lastStatus.toLowerCase(Locale.US);
        return ls.contains("complet") || ls.contains("cancel") || ls.contains("refund")
                || ls.contains("fail") || ls.contains("partial");
    }

    static boolean completed(String status) {
        return status != null && status.toLowerCase(Locale.US).contains("complet");
    }

    static boolean hasOpenOrders(Context c) {
        for (SmmStore.Order o : SmmStore.orders(c)) {
            if (o.panelOrderId != null && o.panelId != null && !finished(o)) {
                return true;
            }
        }
        return false;
    }

    /** Arms the repeating check while any order is still open; cancels it otherwise. */
    static void schedule(Context c) {
        try {
            AlarmManager alarms = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (alarms == null) {
                return;
            }
            PendingIntent pending = PendingIntent.getBroadcast(c, REQUEST, new Intent(c, SmmWatchReceiver.class),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            if (!hasOpenOrders(c)) {
                alarms.cancel(pending);
                return;
            }
            alarms.setInexactRepeating(AlarmManager.RTC, System.currentTimeMillis() + EVERY_MS, EVERY_MS, pending);
        } catch (Throwable ignored) {
        }
    }

    /** Asks each panel for the status of every open order; a newly completed order raises a notification. */
    static void check(Context c) {
        List<SmmStore.Panel> all = SmmStore.panels(c);
        for (SmmStore.Order o : SmmStore.orders(c)) {
            if (o.panelOrderId == null || o.panelId == null || finished(o)) {
                continue;
            }
            SmmStore.Panel p = SmmStore.findPanel(all, o.panelId);
            if (p == null || !p.hasKey()) {
                continue;
            }
            try {
                JSONObject st = SmmApi.status(p.url, SmmStore.key(p), o.panelOrderId);
                String raw = st.optString("status");
                if (raw.isEmpty()) {
                    continue;
                }
                boolean wasDone = completed(o.lastStatus);
                SmmStore.setStatusInfo(c, o.id, raw, st.optString("charge"));
                if (!wasDone && completed(raw)) {
                    Notifier.orderDone(c, o.serviceName, o.panelOrderId);
                    BotEngine.orderCompleted(c, o);
                }
            } catch (Exception ignored) {
                // keep the last known status; the next check tries again
            }
        }
        SmmStore.markChecked(c);
        schedule(c);
    }
}
