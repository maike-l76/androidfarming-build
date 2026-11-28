package app.androidfarming;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;

/**
 * Full-screen loading overlay: the brand mark sits in the middle, a thin arc turns around it
 * (its length breathes in and out) and the mark softly pulses. Fades in and out smoothly.
 */
public final class LoadingView extends FrameLayout {
    private static final long FADE_MS = 180L;
    private static final long TURN_MS = 1200L;
    private static final long BREATHE_MS = 900L;

    private final Runnable failSafe = new Runnable() {
        @Override
        public void run() {
            LoadingView.this.hide();
        }
    };
    private final ImageView logo;
    private final Ring ring;
    private ValueAnimator turn;
    private ValueAnimator stretch;
    private ObjectAnimator pulse;

    /** The thin arc: a faint full track with a moving, changing-length arc on top. */
    private static final class Ring extends View {
        float angle;
        float sweepAngle = 90.0f;
        private final RectF box = new RectF();
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);

        Ring(Context context) {
            super(context);
            float stroke = Ui.dp(context, 3.5f);
            track.setStyle(Paint.Style.STROKE);
            track.setStrokeWidth(stroke);
            track.setColor(Ui.color(context, R.color.primary_light));
            arc.setStyle(Paint.Style.STROKE);
            arc.setStrokeCap(Paint.Cap.ROUND);
            arc.setStrokeWidth(stroke);
            arc.setColor(Ui.color(context, R.color.primary));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float inset = arc.getStrokeWidth() / 2.0f;
            box.set(inset, inset, getWidth() - inset, getHeight() - inset);
            canvas.drawArc(box, 0.0f, 360.0f, false, track);
            canvas.drawArc(box, angle, sweepAngle, false, arc);
        }
    }

    public LoadingView(Context context) {
        this(context, 64);
    }

    public LoadingView(Context context, int size) {
        this(context, size, false);
    }

    /** size: logo size in dp. compact: the arc alone, with no logo (used for small waits). */
    public LoadingView(Context context, int size, boolean compact) {
        super(context);
        setClickable(true);
        setBackgroundColor((Ui.color(context, R.color.bg) & 0x00ffffff) | 0xf2000000);

        int logoPx = Ui.dp(context, size);
        int ringPx = Ui.dp(context, compact ? 40 : size + 28);
        this.ring = new Ring(context);
        addView(this.ring, new FrameLayout.LayoutParams(ringPx, ringPx, 17));

        this.logo = new ImageView(context);
        this.logo.setBackgroundResource(R.drawable.ic_launcher_bg);
        this.logo.setImageResource(R.drawable.ic_launcher_fg);
        this.logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        final float radius = logoPx * 0.26f;
        this.logo.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
        });
        this.logo.setClipToOutline(true);
        addView(this.logo, new FrameLayout.LayoutParams(logoPx, logoPx, 17));
        if (compact) {
            this.logo.setVisibility(GONE);
        }
        setVisibility(GONE);
    }

    private void startAnim() {
        if (this.turn == null) {
            this.turn = ValueAnimator.ofFloat(0.0f, 360.0f);
            this.turn.setDuration(TURN_MS);
            this.turn.setInterpolator(new LinearInterpolator());
            this.turn.setRepeatCount(ValueAnimator.INFINITE);
            this.turn.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(ValueAnimator animator) {
                    ring.angle = (Float) animator.getAnimatedValue();
                    ring.invalidate();
                }
            });

            this.stretch = ValueAnimator.ofFloat(40.0f, 280.0f);
            this.stretch.setDuration(BREATHE_MS);
            this.stretch.setInterpolator(new AccelerateDecelerateInterpolator());
            this.stretch.setRepeatMode(ValueAnimator.REVERSE);
            this.stretch.setRepeatCount(ValueAnimator.INFINITE);
            this.stretch.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(ValueAnimator animator) {
                    ring.sweepAngle = (Float) animator.getAnimatedValue();
                    ring.invalidate();
                }
            });

            this.pulse = ObjectAnimator.ofPropertyValuesHolder(this.logo,
                    PropertyValuesHolder.ofFloat(View.SCALE_X, 0.93f, 1.0f),
                    PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.93f, 1.0f));
            this.pulse.setDuration(BREATHE_MS);
            this.pulse.setInterpolator(new AccelerateDecelerateInterpolator());
            this.pulse.setRepeatMode(ValueAnimator.REVERSE);
            this.pulse.setRepeatCount(ValueAnimator.INFINITE);
        }
        if (!this.turn.isStarted()) {
            this.turn.start();
            this.stretch.start();
            this.pulse.start();
        }
    }

    private void stopAnim() {
        if (this.turn != null) {
            this.turn.cancel();
            this.stretch.cancel();
            this.pulse.cancel();
            this.logo.setScaleX(1.0f);
            this.logo.setScaleY(1.0f);
        }
    }

    boolean isShown2() {
        return getVisibility() == VISIBLE;
    }

    /** Fades the overlay in and runs the animation. It hides itself after holdMs if nothing hides it first. */
    public void show(long holdMs) {
        removeCallbacks(this.failSafe);
        if (getVisibility() != VISIBLE) {
            setAlpha(0.0f);
        }
        animate().cancel();
        setVisibility(VISIBLE);
        bringToFront();
        animate().alpha(1.0f).setDuration(FADE_MS).start();
        startAnim();
        postDelayed(this.failSafe, holdMs);
    }

    /** Fades the overlay out, then stops the animation. */
    public void hide() {
        removeCallbacks(this.failSafe);
        if (getVisibility() != VISIBLE) {
            return;
        }
        animate().cancel();
        animate().alpha(0.0f).setDuration(FADE_MS).withEndAction(new Runnable() {
            @Override
            public void run() {
                setVisibility(GONE);
                stopAnim();
            }
        }).start();
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(this.failSafe);
        stopAnim();
        super.onDetachedFromWindow();
    }
}
