package app.androidfarming;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;
import java.util.Set;

/**
 * The one floating button. A tap closes every open window and remembers which links they belonged to.
 * The next tap opens the links again, so the windows that were closed run again.
 */
final class WindowToggle {
    private static final String PREFS = "window_toggle";
    private static final String K_PAUSED = "paused";
    private static final String K_LINKS = "links";

    private WindowToggle() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, 0);
    }

    /** True after a tap closed the windows and before the next tap opened them again. */
    static boolean paused(Context c) {
        return prefs(c).getBoolean(K_PAUSED, false);
    }

    static synchronized void toggle(Context c) {
        if (paused(c)) {
            resume(c);
        } else {
            pause(c);
        }
    }

    private static void pause(Context c) {
        Set<String> links = Popups.activeLinks(c);
        if (links.isEmpty()) {
            return; // nothing is open: nothing to close or to bring back
        }
        prefs(c).edit().putString(K_LINKS, TextUtils.join(",", links)).putBoolean(K_PAUSED, true).commit();
        Popups.stopAll(c);
    }

    private static void resume(Context c) {
        String saved = prefs(c).getString(K_LINKS, "");
        prefs(c).edit().putBoolean(K_PAUSED, false).remove(K_LINKS).commit();
        if (saved.isEmpty()) {
            return;
        }
        for (String link : saved.split(",")) {
            if (!link.isEmpty()) {
                Popups.restartLink(c, link, true);
            }
        }
    }
}
