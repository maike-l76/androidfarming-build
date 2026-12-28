package app.androidfarming;

import android.app.Activity;
import android.content.Intent;

/**
 * Legacy internal orientation helper for the Landscape run workspace opened by Order Page.
 * Finishing that workspace returns to the same normal screen and preserves its navigation stack.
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

    /** Legacy entry point retained for older callers; the run workspace always opens in landscape. */
    static void apply(Activity from) {
        to(from, true);
    }
}
