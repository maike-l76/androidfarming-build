package app.androidfarming;

import android.content.Context;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.View;

/**
 * Short vibration feedback. tick = ordinary tap, click = a choice or switch, heavy = an important action
 * (stop, close, remove). Uses the vibrator directly, so it works even when the system "touch vibration"
 * is off; the user can switch it off in Settings.
 */
public final class Haptics {
    private static long last;

    private Haptics() {
    }

    public static void tick(View view) {
        fire(view.getContext(), 0);
    }

    public static void click(View view) {
        fire(view.getContext(), 1);
    }

    public static void heavy(View view) {
        fire(view.getContext(), 2);
    }

    private static void fire(Context context, int level) {
        try {
            if (context == null || !Prefs.vibration(context)) {
                return;
            }
            long now = android.os.SystemClock.uptimeMillis();
            if (now - last < 40L) {
                return; // one buzz per touch, even when two handlers react
            }
            last = now;
            Vibrator vibrator = (Vibrator) context.getApplicationContext().getSystemService(Context.VIBRATOR_SERVICE);
            if (vibrator == null || !vibrator.hasVibrator()) {
                return;
            }
            VibrationEffect effect;
            if (Build.VERSION.SDK_INT >= 29) {
                effect = VibrationEffect.createPredefined(level == 0 ? VibrationEffect.EFFECT_TICK
                        : level == 1 ? VibrationEffect.EFFECT_CLICK : VibrationEffect.EFFECT_HEAVY_CLICK);
            } else {
                effect = VibrationEffect.createOneShot(level == 0 ? 12L : level == 1 ? 20L : 35L,
                        level == 0 ? 70 : level == 1 ? 120 : 200);
            }
            vibrator.vibrate(effect);
        } catch (Throwable ignored) {
            // vibration is only a nicety: never let it break a tap
        }
    }
}
