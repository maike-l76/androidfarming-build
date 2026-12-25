package app.androidfarming;

import android.view.View;

/**
 * Classic interface mode: screens appear immediately without decorative stagger or 3D motion.
 * Kept as a compatibility facade because existing screens call Motion.stagger/enter.
 */
public final class Motion {
    private Motion() { }

    public static void stagger(View root) {
        // Intentionally no animation: keep navigation immediate and lightweight.
    }

    public static void enter(View view, int index) {
        // Intentionally no animation in classic mode.
    }
}
