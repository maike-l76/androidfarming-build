package app.androidfarming;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.Property;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

/* JADX INFO: Access modifiers changed from: package-private */
/* loaded from: classes.dex */
public final class LoadingView extends FrameLayout {
    private final Runnable failSafe;
    private final ImageView logo;
    private ObjectAnimator pulseX;
    private ObjectAnimator pulseY;
    private final Ring ring;
    private ValueAnimator spin;
    private TextView caption;
    private String captionText;
    private int dots;
    private final Runnable dotTick = new Runnable() {
        @Override
        public void run() {
            if (caption == null) {
                return;
            }
            dots = (dots + 1) % 4;
            drawCaption();
            postDelayed(this, 380L);
        }
    };

    /* loaded from: classes.dex */
    private static final class Ring extends View {
        float angle;
        private final RectF box;
        private final Paint paint;

        Ring(Context context) {
            super(context);
            this.paint = new Paint(1);
            this.box = new RectF();
            this.paint.setStyle(Paint.Style.STROKE);
            this.paint.setStrokeCap(Paint.Cap.ROUND);
            this.paint.setStrokeWidth(Ui.dp(context, 3.0f));
            this.paint.setColor(Ui.color(context, R.color.primary));
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            float strokeWidth = this.paint.getStrokeWidth();
            this.box.set(strokeWidth, strokeWidth, getWidth() - strokeWidth, getHeight() - strokeWidth);
            this.paint.setAlpha(60);
            canvas.drawArc(this.box, 0.0f, 360.0f, false, this.paint);
            this.paint.setAlpha(255);
            canvas.drawArc(this.box, this.angle, 100.0f, false, this.paint);
        }
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public LoadingView(Context context) {
        this(context, 64);
    }

    LoadingView(Context context, int i) {
        this(context, i, false);
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public LoadingView(Context context, int i, boolean z) {
        super(context);
        this.failSafe = new Runnable() { // from class: app.androidfarming.LoadingView.1
            @Override // java.lang.Runnable
            public void run() {
                LoadingView.this.hide();
            }
        };
        setClickable(true);
        setBackgroundColor((Ui.color(context, R.color.bg) & 16777215) | (-234881024));
        int dp = Ui.dp(context, i);
        int dp2 = Ui.dp(context, i + 28);
        this.ring = new Ring(context);
        addView(this.ring, new FrameLayout.LayoutParams(dp2, dp2, 17));
        this.logo = new ImageView(context);
        this.logo.setBackgroundResource(R.drawable.ic_launcher_bg);
        this.logo.setImageResource(R.drawable.ic_launcher_af);
        this.logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        final float f = dp * 0.24f;
        this.logo.setOutlineProvider(new ViewOutlineProvider() { // from class: app.androidfarming.LoadingView.2
            @Override // android.view.ViewOutlineProvider
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), f);
            }
        });
        this.logo.setClipToOutline(true);
        addView(this.logo, new FrameLayout.LayoutParams(dp, dp, 17));
        if (z) {
            this.logo.setVisibility(8);
            this.ring.getLayoutParams().width = Ui.dp(context, 40.0f);
            this.ring.getLayoutParams().height = Ui.dp(context, 40.0f);
        }
        setVisibility(8);
    }

    private boolean textOnly;

    /** Only the caption: no logo, no ring, and touches pass through, so it is purely a loading effect. */
    LoadingView textOnly() {
        textOnly = true;
        ring.setVisibility(GONE);
        logo.setVisibility(GONE);
        setClickable(false);
        if (caption != null) {
            applyTextOnlyLook();
        }
        return this;
    }

    private void applyTextOnlyLook() {
        caption.setTextSize(15.0f);
        caption.setTextColor(Ui.color(getContext(), R.color.text));
        ((FrameLayout.LayoutParams) caption.getLayoutParams()).topMargin = 0;
        caption.requestLayout();
    }

    /** A short line under the ring ("Connecting to server...") whose dots count up while the view is shown. */
    void setCaption(String text) {
        captionText = text;
        if (caption == null) {
            caption = Ui.text(getContext(), text, 13.0f, R.color.muted, true);
            caption.setGravity(Gravity.CENTER);
            caption.setLetterSpacing(0.02f);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, 17);
            lp.topMargin = ring.getLayoutParams().height / 2 + Ui.dp(getContext(), 26.0f);
            addView(caption, lp);
            if (textOnly) {
                applyTextOnlyLook();
            }
        }
        drawCaption();
    }

    private void drawCaption() {
        if (caption == null || captionText == null) {
            return;
        }
        SpannableString sp = new SpannableString(captionText + "...");
        int from = captionText.length() + dots;
        if (from < sp.length()) {
            sp.setSpan(new ForegroundColorSpan(0), from, sp.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        caption.setText(sp);
    }

    private void startAnim() {
        if (caption != null) {
            removeCallbacks(dotTick);
            postDelayed(dotTick, 380L);
        }
        if (this.spin == null) {
            this.spin = ValueAnimator.ofFloat(0.0f, 360.0f);
            this.spin.setDuration(1000L);
            this.spin.setInterpolator(new LinearInterpolator());
            this.spin.setRepeatCount(-1);
            this.spin.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: app.androidfarming.LoadingView.3
                @Override // android.animation.ValueAnimator.AnimatorUpdateListener
                public void onAnimationUpdate(ValueAnimator valueAnimator) {
                    LoadingView.this.ring.angle = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                    LoadingView.this.ring.invalidate();
                }
            });
            this.pulseX = ObjectAnimator.ofFloat((View) this.logo, View.SCALE_X, 1.0f, 1.08f);
            this.pulseY = ObjectAnimator.ofFloat((View) this.logo, View.SCALE_Y, 1.0f, 1.08f);
            for (ObjectAnimator objectAnimator : new ObjectAnimator[]{this.pulseX, this.pulseY}) {
                objectAnimator.setDuration(650L);
                objectAnimator.setRepeatMode(2);
                objectAnimator.setRepeatCount(-1);
            }
        }
        if (!this.spin.isStarted()) {
            this.spin.start();
            this.pulseX.start();
            this.pulseY.start();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void stopAnim() {
        removeCallbacks(dotTick);
        if (this.spin != null) {
            this.spin.cancel();
            this.pulseX.cancel();
            this.pulseY.cancel();
            this.logo.setScaleX(1.0f);
            this.logo.setScaleY(1.0f);
        }
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public void show(long j) {
        removeCallbacks(this.failSafe);
        animate().cancel();
        setAlpha(1.0f);
        setVisibility(0);
        bringToFront();
        startAnim();
        postDelayed(this.failSafe, j);
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public void hide() {
        removeCallbacks(this.failSafe);
        if (getVisibility() == 0) {
            animate().alpha(0.0f).setDuration(160L).withEndAction(new Runnable() { // from class: app.androidfarming.LoadingView.4
                @Override // java.lang.Runnable
                public void run() {
                    LoadingView.this.setVisibility(8);
                    LoadingView.this.stopAnim();
                }
            }).start();
        }
    }

    @Override // android.view.ViewGroup, android.view.View
    protected void onDetachedFromWindow() {
        removeCallbacks(this.failSafe);
        stopAnim();
        super.onDetachedFromWindow();
    }
}
