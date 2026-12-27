package app.androidfarming;

import android.app.Activity;
import android.content.Intent;

/**
 * Opens Computer as a separate landscape activity above the normal application.
 * Finishing Computer returns to the same normal screen and preserves its navigation stack.
 */
final class ModeSwitch {
    private ModeSwitch() {
    }

    static void to(Activity from, boolean landscape) {
        if (from == null || from.isFinishing()) {
            return;
        }
        if (!landscape) {
            if (from instanceof DesktopActivity) {
                from.finish();
            }
            return;
        }
        if (from instanceof DesktopActivity && DesktopActivity.isOpen()) {
            return;
        }
        Intent intent = DesktopActivity.homeIntent(from);
        from.startActivity(intent);
        from.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    /** Legacy entry point retained for older callers; Computer always opens in landscape. */
    static void apply(Activity from) {
        to(from, true);
    }
}
