package app.androidfarming;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

/**
 * Normal mode keeps a tall, phone-shaped screen even when the phone is turned sideways. The screen is laid
 * out at phone size (360 x 780 dp) and scaled to fit the window, centred. On an upright screen it is shown
 * at full size, exactly as before.
 */
final class PhoneFrame extends FrameLayout {
    private static final int PHONE_W_DP = 360;
    private static final int PHONE_H_DP = 780;

    private final FrameLayout stage;

    PhoneFrame(Context context, View content) {
        super(context);
        this.stage = new FrameLayout(context);
        this.stage.addView(content, new FrameLayout.LayoutParams(-1, -1));
        addView(this.stage, new FrameLayout.LayoutParams(-1, -1));
        setBackgroundColor(Ui.color(context, R.color.bg));
    }

    private boolean upright(int w, int h) {
        return w <= h;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        int h = MeasureSpec.getSize(heightSpec);
        setMeasuredDimension(w, h);
        int pw = Ui.dp(getContext(), PHONE_W_DP);
        int ph = Ui.dp(getContext(), PHONE_H_DP);
        boolean up = upright(w, h);
        this.stage.measure(
                MeasureSpec.makeMeasureSpec(up ? w : pw, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(up ? h : ph, MeasureSpec.EXACTLY));
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int w = right - left;
        int h = bottom - top;
        if (upright(w, h)) {
            this.stage.setScaleX(1f);
            this.stage.setScaleY(1f);
            this.stage.setTranslationX(0f);
            this.stage.setTranslationY(0f);
            this.stage.layout(0, 0, w, h);
            return;
        }
        int pw = Ui.dp(getContext(), PHONE_W_DP);
        int ph = Ui.dp(getContext(), PHONE_H_DP);
        float scale = Math.min(w / (float) pw, h / (float) ph);
        this.stage.layout(0, 0, pw, ph);
        this.stage.setPivotX(0f);
        this.stage.setPivotY(0f);
        this.stage.setScaleX(scale);
        this.stage.setScaleY(scale);
        this.stage.setTranslationX((w - pw * scale) / 2f);
        this.stage.setTranslationY((h - ph * scale) / 2f);
    }
}
