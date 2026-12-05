package app.androidfarming;

import android.content.Context;
import java.util.List;
import org.json.JSONObject;

/**
 * Sends one message to many customers in the background. Paced below Telegram's limit, retries after
 * a "too many requests" reply, and marks customers who blocked the bot so later sends skip them.
 */
final class BotBroadcast {
    private static final long PAUSE_MS = 60L;
    static volatile boolean sending;
    static volatile int done;
    static volatile int failed;
    static volatile int total;

    private BotBroadcast() {
    }

    /** Starts a broadcast. Returns false if one is already running or there is nothing to send. */
    static synchronized boolean start(final Context app, final String text, final String button, final boolean onlyBal) throws Exception {
        if (sending) {
            return false;
        }
        final List<Long> targets = BotStore.broadcastTargets(app, onlyBal);
        if (targets.isEmpty()) {
            return false;
        }
        final JSONObject rec = BotStore.addBroadcast(app, text, button, onlyBal, targets.size());
        final String token = BotStore.token(app);
        sending = true;
        done = 0;
        failed = 0;
        total = targets.size();
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                runAll(app, token, text, button, targets, rec.optString("id"));
            }
        }, "af-broadcast");
        t.start();
        return true;
    }

    private static void runAll(Context app, String token, String text, String button, List<Long> targets, String id) {
        try {
            JSONObject markup = button == null || button.isEmpty() ? null : TelegramApi.markup(new String[]{button + "|menu"});
            for (long tg : targets) {
                sendOne(app, token, tg, text, markup);
                sleepQuietly(PAUSE_MS);
            }
            BotStore.finishBroadcast(app, id, done, failed);
        } catch (Exception e) {
            CrashLog.record("broadcast", e);
        } finally {
            sending = false;
        }
    }

    private static void sendOne(Context app, String token, long tg, String text, JSONObject markup) {
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                TelegramApi.sendChecked(token, tg, text, markup);
                done++;
                return;
            } catch (Exception e) {
                String m = e.getMessage() == null ? "" : e.getMessage();
                if (m.contains("Too Many Requests")) {
                    sleepQuietly(3000L);
                    continue;
                }
                failed++;
                if (m.contains("blocked") || m.contains("deactivated") || m.contains("chat not found")) {
                    try {
                        BotStore.markBlocked(app, tg);
                    } catch (Exception ignored) {
                    }
                }
                return;
            }
        }
        failed++;
    }

    private static void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }
}
