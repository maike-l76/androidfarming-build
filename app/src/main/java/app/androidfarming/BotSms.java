package app.androidfarming;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.util.Log;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONObject;

/**
 * Reads incoming bKash / Nagad / Rocket money-received SMS on this phone, remembers their TrxID and amount,
 * and confirms a customer's deposit when the TrxID and amount match.
 */
final class BotSms {
    /** Only the first look goes back this far, so an old inbox is not scanned in full. */
    private static final long FIRST_LOOK_MS = 24L * 60 * 60 * 1000;

    private static final Pattern SENDER = Pattern.compile("bkash|nagad|rocket", Pattern.CASE_INSENSITIVE);
    private static final Pattern RECEIVED = Pattern.compile("received", Pattern.CASE_INSENSITIVE);
    private static final Pattern AMOUNT = Pattern.compile("(?:Tk|TK|BDT|Taka)\\.?\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)");
    private static final Pattern TRX = Pattern.compile("(?:TrxID|TxnID|Trx ID|Transaction ID|TransactionID)\\s*[:#]?\\s*([A-Za-z0-9]{6,20})", Pattern.CASE_INSENSITIVE);

    private BotSms() {
    }

    private static final class Payment {
        final String trx;
        final long paisa;

        Payment(String trx, long paisa) {
            this.trx = trx;
            this.paisa = paisa;
        }
    }

    /** Looks for new payment SMS and confirms any pending deposits they match. */
    static void scan(Context app, String token) {
        if (app.checkSelfPermission(Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        long now = System.currentTimeMillis();
        long since = BotStore.smsSince(app);
        if (since == 0L) {
            since = now - FIRST_LOOK_MS;
        }
        long newest = since;
        Cursor cur = null;
        try {
            cur = app.getContentResolver().query(Uri.parse("content://sms/inbox"),
                    new String[]{"address", "body", "date"}, "date > ?", new String[]{String.valueOf(since)}, "date ASC");
            if (cur == null) {
                return;
            }
            while (cur.moveToNext()) {
                String sender = cur.getString(0) == null ? "" : cur.getString(0);
                String body = cur.getString(1) == null ? "" : cur.getString(1);
                long date = cur.getLong(2);
                Payment p = parse(sender, body);
                if (p != null) {
                    BotStore.addSms(app, p.trx, p.paisa, sender, date);
                    JSONObject dep = BotStore.confirmByTrx(app, p.trx, p.paisa);
                    if (dep != null) {
                        BotEngine.depositConfirmed(app, token, dep);
                    }
                }
                newest = Math.max(newest, date);
            }
        } catch (Throwable t) {
            Log.w("BotSms", "scan failed: " + t.getClass().getSimpleName());
        } finally {
            if (cur != null) {
                cur.close();
            }
            BotStore.setSmsSince(app, newest);
        }
    }

    /** Returns the TrxID and amount for a money-received SMS from a supported service, or null. */
    private static Payment parse(String sender, String body) {
        if (!SENDER.matcher(sender).find() && !SENDER.matcher(body).find()) {
            return null;
        }
        if (!RECEIVED.matcher(body).find()) {
            return null;
        }
        // The amount is the Tk figure closest to the word "received", so a balance or fee figure cannot win.
        Matcher received = RECEIVED.matcher(body);
        int at = received.find() ? received.start() : -1;
        Matcher amount = AMOUNT.matcher(body);
        String figure = null;
        int bestDistance = Integer.MAX_VALUE;
        while (amount.find()) {
            int distance = at < 0 ? amount.start() : Math.abs(amount.start() - at);
            if (distance < bestDistance) {
                bestDistance = distance;
                figure = amount.group(1);
            }
        }
        Matcher trx = TRX.matcher(body);
        if (figure == null || !trx.find()) {
            return null;
        }
        try {
            long paisa = Math.round(Double.parseDouble(figure.replace(",", "")) * 100.0);
            return paisa <= 0 ? null : new Payment(trx.group(1).toUpperCase(java.util.Locale.US), paisa);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
