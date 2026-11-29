package app.androidfarming;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Locale;

/**
 * Account health check: status values, their labels, and the small store that keeps the last result per account.
 * The work itself is done by AccountCheckService.
 */
final class AccountCheck {
    static final String ACTIVE = "active";
    static final String CHECKPOINT = "checkpoint";
    static final String SUSPENDED = "suspended";
    static final String LOGGED_OUT = "logged_out";
    static final String ERROR = "error";
    static final String CHECKING = "checking";

    static final String CHANNEL = "account_check";
    static final int NOTIFICATION_ID = 4201;

    private static final String PREFS = "account_check";
    private static final String KEY_RUNNING = "running";
    private static final String KEY_STARTED = "started";
    private static final String PREFIX = "s_";
    /** A run older than this is treated as dead (process was killed), so a new run can start. */
    private static final long STALE_MS = 10L * 60L * 1000L;

    private AccountCheck() {
    }

    private static SharedPreferences sp(Context context) {
        return context.getSharedPreferences(PREFS, 0);
    }

    static boolean running(Context context) {
        SharedPreferences prefs = sp(context);
        return prefs.getBoolean(KEY_RUNNING, false)
                && System.currentTimeMillis() - prefs.getLong(KEY_STARTED, 0L) < STALE_MS;
    }

    static void begin(Context context) {
        sp(context).edit()
                .putBoolean(KEY_RUNNING, true)
                .putLong(KEY_STARTED, System.currentTimeMillis())
                .commit();
    }

    static void end(Context context) {
        sp(context).edit().putBoolean(KEY_RUNNING, false).commit();
    }

    static void save(Context context, String accountId, String status) {
        sp(context).edit()
                .putString(PREFIX + accountId, status + "|" + System.currentTimeMillis())
                .commit();
    }

    /** The last saved status for an account, or null when it was never checked. */
    static String status(Context context, String accountId) {
        String raw = sp(context).getString(PREFIX + accountId, null);
        if (raw == null) {
            return null;
        }
        int bar = raw.lastIndexOf('|');
        return bar > 0 ? raw.substring(0, bar) : null;
    }

    /** When the account was last checked, in millis, or 0. */
    static long time(Context context, String accountId) {
        String raw = sp(context).getString(PREFIX + accountId, null);
        if (raw == null) {
            return 0L;
        }
        int bar = raw.lastIndexOf('|');
        try {
            return bar > 0 ? Long.parseLong(raw.substring(bar + 1)) : 0L;
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    /**
     * Decides the status from what the login page showed.
     * url: the address the WebView ended on. body: the visible text of that page.
     */
    static String classify(Platform platform, String cookies, String url, String body) {
        if (!platform.loggedIn(cookies)) {
            return LOGGED_OUT;
        }
        String u = url == null ? "" : url.toLowerCase(Locale.US);
        String t = body == null ? "" : body.toLowerCase(Locale.US);
        if (u.isEmpty() || u.startsWith("about:") || u.startsWith("data:")) {
            return ERROR;
        }
        if (u.contains("disabled") || u.contains("suspend")
                || t.contains("your account has been disabled")
                || t.contains("account has been disabled")
                || t.contains("your account has been suspended")
                || t.contains("account has been suspended")
                || t.contains("account is suspended")
                || t.contains("disabled your account")) {
            return SUSPENDED;
        }
        if (u.contains("checkpoint") || t.contains("confirm your identity") || t.contains("security check")) {
            return CHECKPOINT;
        }
        if (u.contains("login") || u.contains("recover")) {
            return LOGGED_OUT;
        }
        return ACTIVE;
    }

    static String label(String status) {
        if (ACTIVE.equals(status)) {
            return "Active";
        }
        if (CHECKPOINT.equals(status)) {
            return "Needs verification";
        }
        if (SUSPENDED.equals(status)) {
            return "Suspended / disabled";
        }
        if (LOGGED_OUT.equals(status)) {
            return "Signed out";
        }
        if (CHECKING.equals(status)) {
            return "Checking...";
        }
        if (ERROR.equals(status)) {
            return "Could not check";
        }
        return "Not checked yet";
    }
}
