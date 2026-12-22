package app.androidfarming.notifications;

import app.androidfarming.CrashLog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;

/**
 * Sends an order update to a customer's WhatsApp number, if one was given for that order.
 * Opens WhatsApp directly with the message pre-filled (api.whatsapp.com/send); the user still
 * presses Send themselves inside WhatsApp, so nothing is sent without them seeing it first.
 */
public final class WhatsAppNotify {
    private WhatsAppNotify() {
    }

    /** Opens WhatsApp with a message built for this order, picked by the caller (started or completed). */
    public static void open(Context context, String number, String message) {
        send(context, number, message);
    }

    public static boolean has(String number) {
        return number != null && number.trim().length() >= 6;
    }

    /** "Order started" message, with the order id and link so the customer knows what it is for. */
    public static void started(Context context, String number, String orderId, String linkTitle) {
        send(context, number, "Hi, your order " + orderId + " (" + safe(linkTitle) + ") has started.");
    }

    /** "Order completed" message, with the order id and the final count. */
    public static void completed(Context context, String number, String orderId, String linkTitle, int opened) {
        send(context, number, "Hi, your order " + orderId + " (" + safe(linkTitle) + ") is complete. " + opened + " delivered.");
    }

    private static String safe(String s) {
        return s == null || s.length() == 0 ? "your order" : s;
    }

    private static void send(Context context, String number, String message) {
        if (!has(number)) {
            return;
        }
        try {
            String digits = number.replaceAll("[^0-9+]", "");
            String url = "https://api.whatsapp.com/send?phone=" + Uri.encode(digits) + "&text=" + Uri.encode(message);
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.getApplicationContext().startActivity(intent);
        } catch (Throwable th) {
            Log.e("WhatsAppNotify", "could not open WhatsApp", th);
            CrashLog.trace(context, "whatsapp notify failed: " + th.getMessage());
        }
    }
}
