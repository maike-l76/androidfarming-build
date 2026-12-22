package app.androidfarming;

import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.ScrollView;

/**
 * Light 3D motion: the cards of a screen tilt in from the top one after another and settle flat.
 * Only short transforms on the cards themselves, so scrolling and typing stay smooth.
 * Off when the system has animations turned off.
 */
public final class Motion {
    private static final int MAX_ITEMS = 12;
    private static final long STEP_MS = 45L;
    private static final long DURATION_MS = 420L;

    private Motion() {
    }

    /** Animates the main content of a screen in: the children of its scrolling list, or of the root. */
    public static void stagger(View root) {
        if (root == null || !Ui.motionOn()) {
            return;
        }
        View target = findScrollContent(root);
        if (target == null) {
            target = root;
        }
        if (!(target instanceof ViewGroup)) {
            return;
        }
        ViewGroup group = (ViewGroup) target;
        int n = Math.min(group.getChildCount(), MAX_ITEMS);
        for (int i = 0; i < n; i++) {
            enter(group.getChildAt(i), i);
        }
    }

    private static View findScrollContent(View v) {
        if (v instanceof ScrollView) {
            return ((ScrollView) v).getChildCount() > 0 ? ((ScrollView) v).getChildAt(0) : null;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View r = findScrollContent(g.getChildAt(i));
                if (r != null) {
                    return r;
                }
            }
        }
        return null;
    }

    public static void enter(final View v, int index) {
        float d = v.getResources().getDisplayMetrics().density;
        v.setCameraDistance(10000f * d);
        v.setPivotY(0f);
        v.setAlpha(0f);
        v.setRotationX(16f);
        v.setTranslationY(24f * d);
        v.animate().alpha(1f).rotationX(0f).translationY(0f)
                .setStartDelay(Math.min(index, MAX_ITEMS) * STEP_MS)
                .setDuration(DURATION_MS)
                .setInterpolator(new DecelerateInterpolator(1.6f))
                .start();
    }
}
