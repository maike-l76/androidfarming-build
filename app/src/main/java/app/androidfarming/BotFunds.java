package app.androidfarming;

import android.content.Context;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.json.JSONObject;

/**
 * Orders that a customer placed while the SMM panel account had no balance.
 * The customer keeps a normal "order accepted"; the order waits here, the admin gets an emergency alert
 * (Telegram message, notification and a long vibration), and the order is sent again by itself once the
 * panel accepts it.
 */
final class BotFunds {
    private BotFunds() {
    }

    /** Parks an order the panel refused for lack of balance, and raises the alarm. */
    static void queue(Context app, String token, SmmStore.Order order, String panelName, String service, String link, int qty) {
        SmmStore.setResult(app, order.id, SmmStore.WAIT_FUNDS, null);
        int waiting = waiting(app).size();
        Notifier.fundsEmergency(app, panelName, waiting);
        buzz(app);
        long admin = BotStore.adminId(app);
        if (admin != 0L && token != null && !token.isEmpty()) {
            try {
                TelegramApi.sendHtml(token, admin, "🚨 <b>EMERGENCY · জরুরি</b>\n\n"
                        + "API অ্যাকাউন্টে ব্যালেন্স নেই, তাই একটি অর্ডার পাঠানো যায়নি।\n\n"
                        + "▸ <b>প্যানেল:</b> " + esc(panelName)
                        + "\n▸ <b>প্যাকেজ:</b> " + esc(service) + " × " + qty
                        + "\n▸ <b>লিংক:</b> " + esc(link)
                        + "\n\n⏳ জমা আছে: <b>" + waiting + "</b> টি অর্ডার।\n"
                        + "ব্যালেন্স যোগ করুন। যোগ হলে অর্ডারগুলো নিজে থেকে পাঠানো হবে।",
                        TelegramApi.markup(new String[]{"🔁 Retry now · এখনই আবার পাঠান|fretry"}));
            } catch (Exception ignored) {
                // the notification and vibration above already warned the admin
            }
        }
    }

    /** Orders still waiting for the panel balance, oldest first. */
    static List<SmmStore.Order> waiting(Context app) {
        List<SmmStore.Order> out = new ArrayList<>();
        for (SmmStore.Order o : SmmStore.orders(app)) {
            if (SmmStore.WAIT_FUNDS.equals(o.status)) {
                out.add(o);
            }
        }
        Collections.reverse(out);
        return out;
    }

    /**
     * Tries to send every waiting order again, oldest first. Stops at the first "no balance" or network
     * problem, because the rest would fail the same way. Returns how many orders were sent.
     */
    static synchronized int retry(Context app, String token) {
        List<SmmStore.Order> list = waiting(app);
        int sent = 0;
        for (SmmStore.Order o : list) {
            SmmStore.Panel panel = SmmStore.findPanel(SmmStore.panels(app), o.panelId);
            if (panel == null || !panel.hasKey()) {
                continue;
            }
            try {
                String panelOrder = SmmApi.order(panel.url, SmmStore.key(panel), o.serviceId, o.link, o.qty);
                SmmStore.setResult(app, o.id, SmmStore.ORDERED, panelOrder);
                sent++;
                tellCustomer(app, token, o.id, "🟢 আপনার অর্ডার (" + esc(o.serviceName) + ") এখন প্রসেসে গেছে। "
                        + "অগ্রগতি দেখতে 🧾 আমার অর্ডার বাটনে চাপুন।", false);
            } catch (SmmApi.ApiException e) {
                if (SmmApi.isNoFunds(e) || (e.kind == SmmApi.NETWORK && !e.uncertain)) {
                    break;
                }
                if (e.uncertain) {
                    SmmStore.setResult(app, o.id, SmmStore.UNKNOWN, null);
                    continue;
                }
                // The panel rejected it for another reason: give the customer the money back.
                SmmStore.setResult(app, o.id, SmmStore.FAILED, null);
                tellCustomer(app, token, o.id, "🔴 আপনার অর্ডারটি সম্পন্ন করা যায়নি। টাকা আপনার ব্যালেন্সে ফেরত দেওয়া হয়েছে।", true);
            }
        }
        if (sent > 0) {
            long admin = BotStore.adminId(app);
            if (admin != 0L && token != null && !token.isEmpty()) {
                TelegramApi.sendHtml(token, admin, "✅ জমা থাকা <b>" + sent + "</b> টি অর্ডার API-তে পাঠানো হয়েছে।"
                        + (waiting(app).isEmpty() ? "" : "\n⏳ এখনও জমা আছে: " + waiting(app).size() + " টি।"), null);
            }
        }
        return sent;
    }

    private static void tellCustomer(Context app, String token, String orderId, String text, boolean refund) {
        try {
            for (JSONObject bo : BotStore.botOrders(app)) {
                if (orderId.equals(bo.optString("id"))) {
                    long tg = bo.optLong("tg");
                    if (refund) {
                        BotStore.addBalance(app, tg, bo.optLong("paisa"));
                    }
                    if (tg != 0L && token != null && !token.isEmpty()) {
                        TelegramApi.sendHtml(token, tg, text, null);
                    }
                    return;
                }
            }
        } catch (Exception ignored) {
            // the order itself is already updated; a missed message must not stop the others
        }
    }

    /** A long, unmistakable vibration; it works even when the app's own vibration switch is off. */
    private static void buzz(Context app) {
        try {
            Vibrator v = (Vibrator) app.getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator() && Build.VERSION.SDK_INT >= 26) {
                v.vibrate(VibrationEffect.createWaveform(new long[]{0L, 700L, 250L, 700L, 250L, 1200L}, -1));
            }
        } catch (Throwable ignored) {
            // the notification channel vibrates as well
        }
    }

    private static String esc(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
