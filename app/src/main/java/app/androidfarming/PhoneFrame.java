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
    /** On an upright screen the content keeps this readable width (dp); 0 means no limit. */
    private final int uprightMaxDp;

    private final android.widget.TextView info;

    PhoneFrame(BaseActivity context, View content, int uprightMaxDp, String info) {
        super(context);
        this.uprightMaxDp = uprightMaxDp;
        this.stage = new FrameLayout(context);
        this.stage.addView(content, new FrameLayout.LayoutParams(-1, -1));
        addView(this.stage, new FrameLayout.LayoutParams(-1, -1));
        this.info = context.debugLabel(info);
        addView(this.info, new FrameLayout.LayoutParams(-2, -2, android.view.Gravity.TOP | android.view.Gravity.START));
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
        this.info.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED);
        boolean up = upright(w, h);
        int uw = w;
        if (up && this.uprightMaxDp > 0) {
            uw = Math.min(w, Ui.dp(getContext(), this.uprightMaxDp));
        }
        this.stage.measure(
                MeasureSpec.makeMeasureSpec(up ? uw : pw, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(up ? h : ph, MeasureSpec.EXACTLY));
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int w = right - left;
        int h = bottom - top;
        this.info.setText(this.info.getText().toString().split(" frame=")[0] + " frame=" + w + "x" + h);
        this.info.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED);
        this.info.layout(0, 0, this.info.getMeasuredWidth(), this.info.getMeasuredHeight());
        if (upright(w, h)) {
            int uw = w;
            if (this.uprightMaxDp > 0) {
                uw = Math.min(w, Ui.dp(getContext(), this.uprightMaxDp));
            }
            this.stage.setScaleX(1f);
            this.stage.setScaleY(1f);
            this.stage.setTranslationX(0f);
            this.stage.setTranslationY(0f);
            this.stage.setBackgroundColor(0x00000000);
            this.stage.layout((w - uw) / 2, 0, (w - uw) / 2 + uw, h);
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
        // Visible mark while the tall phone screen is active (kept until the layout is confirmed on a phone).
        this.stage.setBackgroundColor(0xFFDDEBFF);
    }
}
