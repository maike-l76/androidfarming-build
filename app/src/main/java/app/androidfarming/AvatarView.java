package app.androidfarming;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;
import java.util.Locale;

/* loaded from: classes.dex */
public final class AvatarView extends View {
    private static final int[] PALETTE = {-10193781, -12102295, -11378579, -10785921, -9735552, -11838613, -10982790};
    private Bitmap bitmap;
    private int color;
    private final Paint fill;
    private String initial;
    private final Matrix matrix;
    private final Paint photo;
    private BitmapShader shader;
    private final Paint text;

    public AvatarView(Context context) {
        super(context);
        this.fill = new Paint(1);
        this.text = new Paint(1);
        this.photo = new Paint(3);
        this.matrix = new Matrix();
        this.initial = "?";
        this.color = PALETTE[0];
        this.text.setColor(-1);
        this.text.setTextAlign(Paint.Align.CENTER);
        this.text.setTypeface(Typeface.create("sans-serif-medium", 0));
    }

    public void bind(String str, String str2, Bitmap bitmap) {
        String upperCase;
        String trim = str2 == null ? "" : str2.trim();
        if (trim.length() == 0) {
            upperCase = "?";
        } else {
            upperCase = new String(Character.toChars(trim.codePointAt(0))).toUpperCase(Locale.getDefault());
        }
        this.initial = upperCase;
        this.color = PALETTE[((str != null ? str.hashCode() : 0) & Integer.MAX_VALUE) % PALETTE.length];
        this.bitmap = null;
        this.shader = null;
        invalidate();
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        float width = getWidth();
        float height = getHeight();
        float min = Math.min(width, height) / 2.0f;
        if (this.bitmap != null) {
            if (this.shader == null) {
                this.shader = new BitmapShader(this.bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            }
            float max = Math.max(width / this.bitmap.getWidth(), height / this.bitmap.getHeight());
            this.matrix.setScale(max, max);
            this.shader.setLocalMatrix(this.matrix);
            this.photo.setShader(this.shader);
            canvas.drawCircle(width / 2.0f, height / 2.0f, min, this.photo);
            return;
        }
        this.fill.setColor(this.color);
        canvas.drawCircle(width / 2.0f, height / 2.0f, min, this.fill);
        this.text.setTextSize(min * 0.95f);
        canvas.drawText(this.initial, width / 2.0f, (height / 2.0f) - ((this.text.descent() + this.text.ascent()) / 2.0f), this.text);
    }
}
