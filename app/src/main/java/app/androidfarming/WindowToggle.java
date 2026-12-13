package app.androidfarming;

import android.content.Context;
import java.util.Set;

/**
 * The one floating button. A tap closes every open window and remembers which links they belonged to.
 * The next tap opens the links again, so the windows that were closed run again.
 *
 * Backed by {@link FloatState}, not SharedPreferences: this flag is read from PopupService's own
 * process (to decide whether the panel/button should still show after every window closes) as well
 * as from the main screen, and SharedPreferences does not keep every process's cached copy in sync.
 */
final class WindowToggle {
    private WindowToggle() {
    }

    /** True after a tap closed the windows and before the next tap opened them again. */
    static boolean paused(Context c) {
        return FloatState.togglePaused(c);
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
        FloatState.setTogglePaused(c, true, links);
        Popups.stopAll(c);
    }

    private static void resume(Context c) {
        Set<String> saved = FloatState.togglePausedLinks(c);
        FloatState.setTogglePaused(c, false, null);
        for (String link : saved) {
            if (link != null && !link.isEmpty()) {
                Popups.restartLink(c, link, true);
            }
        }
    }
}
