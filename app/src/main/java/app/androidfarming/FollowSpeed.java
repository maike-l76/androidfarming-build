package app.androidfarming;

/**
 * Three speeds for the Follow click, closing a window and opening the next one:
 * Fast (quickest), Normal (the default, as before), Slow (most reliable on a slow phone or network).
 * The choice is made in New Order, above Start, and saved on the phone.
 */
final class FollowSpeed {
    static final int FAST = 0;
    static final int NORMAL = 1;
    static final int SLOW = 2;
    static final String[] LABELS = {"Fast", "Normal", "Slow"};

    private FollowSpeed() {
    }

    static int clamp(int mode) {
        return Math.max(FAST, Math.min(SLOW, mode));
    }

    static String label(int mode) {
        return LABELS[clamp(mode)];
    }

    /** Pick the value for a mode: fast, normal and slow. */
    static long pick(int mode, long fast, long normal, long slow) {
        switch (clamp(mode)) {
            case FAST:
                return fast;
            case SLOW:
                return slow;
            default:
                return normal;
        }
    }

    /** Pause between opening two windows (ms). */
    static long stagger(int mode) {
        return pick(mode, 300L, 700L, 1200L);
    }
}
