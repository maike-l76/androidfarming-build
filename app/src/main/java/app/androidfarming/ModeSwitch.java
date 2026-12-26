package app.androidfarming;

import android.app.Activity;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.Toast;

/**
 * Switches between the normal (admin panel) mode and the landscape (order) mode without leaving the app:
 * a branded cover fades in, the new mode opens on top of it with a cross-fade, and the old screens are closed.
 */
final class ModeSwitch {
    private static boolean busy;

    private ModeSwitch() {
    }

    /** The app now stays in desktop mode; legacy entry points can only open that workspace. */
    static void to(Activity from, boolean landscape) {
        if (!landscape) {
            Toast.makeText(from, "Desktop workspace is enabled throughout the app.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (from instanceof DesktopActivity && DesktopActivity.isOpen()) {
            return;
        }
        Prefs.setLandscape(from, true);
        apply(from);
    }

    /** Opens the mode that is chosen in Prefs right now, with the switching animation. */
    static void apply(final Activity from) {
        if (busy || from.isFinishing()) {
            return;
        }
        busy = true;
        boolean landscape = Prefs.landscape(from);
        LoadingView cover = new LoadingView(from);
        cover.setCaption(landscape ? "Switching to landscape mode" : "Opening admin panel");
        ViewGroup content = from.findViewById(android.R.id.content);
        content.addView(cover, new FrameLayout.LayoutParams(-1, -1));
        cover.show(6000L);
        Haptics.click(from.getWindow().getDecorView());
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            try {
                DesktopActivity.detach();
                Intent intent = DesktopActivity.homeIntent(from.getApplicationContext());
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                from.startActivity(intent);
                from.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                from.finish();
            } finally {
                busy = false;
            }
        }, 520L);
    }
}
