package app.androidfarming;

import android.content.Context;
import android.graphics.Outline;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;

/**
 * Normal mode keeps a tall, phone-shaped screen even when the phone is turned sideways. The screen is laid
 * out at phone size (360 x 780 dp) inside a phone body (a rounded frame with a thin edge), scaled to fit the
 * window and centred. On an upright screen the content is shown at full size, with no body, as before.
 */
final class PhoneFrame extends FrameLayout {
    private static final int PHONE_W_DP = 360;
    private static final int PHONE_H_DP = 780;
    /** Thickness of the phone body around the screen (sideways only). */
    private static final int BODY_PAD_DP = 10;
    private static final int BODY_RADIUS_DP = 40;
    private static final int SCREEN_RADIUS_DP = 30;
    private static final int BODY_FILL = 0xFF0F1725;
    private static final int BODY_EDGE = 0xFF26324A;
    private static final int SURROUND = 0xFF05080F;

    /** The phone body: holds the screen, with its padding as the bezel. */
    private final FrameLayout body;
    private final FrameLayout stage;
    /** On an upright screen the content keeps this readable width (dp); 0 means no limit. */
    private final int uprightMaxDp;
    private boolean sideways;

    PhoneFrame(Context context, View content, int uprightMaxDp) {
        super(context);
        this.uprightMaxDp = uprightMaxDp;
        this.body = new FrameLayout(context);
        this.stage = new FrameLayout(context);
        this.stage.addView(content, new FrameLayout.LayoutParams(-1, -1));
        this.body.addView(this.stage, new FrameLayout.LayoutParams(-1, -1));
        addView(this.body, new FrameLayout.LayoutParams(-1, -1));
        setBackgroundColor(Ui.color(context, R.color.bg));
        this.stage.setClipToOutline(true);
        this.stage.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                // Only the sideways phone body has rounded screen corners; upright the screen fills the window.
                int radius = PhoneFrame.this.sideways ? Ui.dp(view.getContext(), SCREEN_RADIUS_DP) : 0;
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
        });
    }

    private boolean upright(int w, int h) {
        return w <= h;
    }

    /** The size of the body (the screen plus its bezel) for the given window shape. */
    private int bodyWidth(boolean up, int w) {
        if (!up) {
            return Ui.dp(getContext(), PHONE_W_DP) + 2 * Ui.dp(getContext(), BODY_PAD_DP);
        }
        return this.uprightMaxDp > 0 ? Math.min(w, Ui.dp(getContext(), this.uprightMaxDp)) : w;
    }

    private int bodyHeight(boolean up, int h) {
        return up ? h : Ui.dp(getContext(), PHONE_H_DP) + 2 * Ui.dp(getContext(), BODY_PAD_DP);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        int h = MeasureSpec.getSize(heightSpec);
        setMeasuredDimension(w, h);
        boolean up = upright(w, h);
        this.body.measure(
                MeasureSpec.makeMeasureSpec(bodyWidth(up, w), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(bodyHeight(up, h), MeasureSpec.EXACTLY));
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int w = right - left;
        int h = bottom - top;
        boolean up = upright(w, h);
        this.sideways = !up;
        int pad = up ? 0 : Ui.dp(getContext(), BODY_PAD_DP);
        int bw = bodyWidth(up, w);
        int bh = bodyHeight(up, h);
        this.body.setPadding(pad, pad, pad, pad);
        this.body.setPivotX(0f);
        this.body.setPivotY(0f);
        if (up) {
            setBackgroundColor(Ui.color(getContext(), R.color.bg));
            this.body.setBackground(null);
            this.body.setScaleX(1f);
            this.body.setScaleY(1f);
            this.body.setTranslationX(0f);
            this.body.setTranslationY(0f);
            this.body.layout((w - bw) / 2, 0, (w - bw) / 2 + bw, bh);
        } else {
            setBackgroundColor(SURROUND);
            GradientDrawable shape = Ui.shape(BODY_FILL, Ui.dp(getContext(), BODY_RADIUS_DP));
            shape.setStroke(Math.max(1, Ui.dp(getContext(), 2.0f)), BODY_EDGE);
            this.body.setBackground(shape);
            float scale = Math.min(w / (float) bw, h / (float) bh);
            this.body.layout(0, 0, bw, bh);
            this.body.setScaleX(scale);
            this.body.setScaleY(scale);
            this.body.setTranslationX((w - bw * scale) / 2f);
            this.body.setTranslationY((h - bh * scale) / 2f);
        }
        this.stage.invalidateOutline();
    }
}
