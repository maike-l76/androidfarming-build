package app.androidfarming;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/* loaded from: classes.dex */
public final class ProgressLine extends View {
    private float fraction;
    private final Paint paint;

    public ProgressLine(Context context) {
        super(context);
        this.paint = new Paint();
        this.paint.setColor(Ui.color(context, R.color.primary));
    }

    public void setProgress(int i) {
        this.fraction = Math.max(0, Math.min(100, i)) / 100.0f;
        invalidate();
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        canvas.drawRect(0.0f, 0.0f, getWidth() * this.fraction, getHeight(), this.paint);
    }
}
