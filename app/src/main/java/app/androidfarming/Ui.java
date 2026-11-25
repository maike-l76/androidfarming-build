package app.androidfarming;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.view.View;
import android.view.Window;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/* loaded from: classes.dex */
final class Ui {
    static final int MATCH = -1;
    static final int WRAP = -2;

    private Ui() {
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static String shortUrl(String str) {
        if (str == null || str.length() == 0 || str.startsWith("about:")) {
            return "";
        }
        try {
            Uri parse = Uri.parse(str);
            String host = parse.getHost();
            if (host == null) {
                return "";
            }
            String path = parse.getPath();
            if (path == null || path.equals("/")) {
                path = "";
            }
            String query = parse.getQuery();
            return host + path + ((query == null || query.length() <= 0) ? "" : "?" + query);
        } catch (Exception e) {
            return "";
        }
    }

    public static int dp(Context context, float f) {
        return Math.round(context.getResources().getDisplayMetrics().density * f);
    }

    public static int color(Context context, int i) {
        return context.getResources().getColor(i, context.getTheme());
    }

    public static GradientDrawable shape(int i, float f) {
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setColor(i);
        gradientDrawable.setCornerRadius(f);
        return gradientDrawable;
    }

    public static GradientDrawable card(Context context, float f) {
        GradientDrawable shape = shape(color(context, R.color.surface), dp(context, f));
        shape.setStroke(Math.max(1, dp(context, 1.0f)), color(context, R.color.outline));
        return shape;
    }

    public static GradientDrawable flat(Context context, float f) {
        return shape(color(context, R.color.surface), dp(context, f));
    }

    public static Drawable ripple(Context context, Drawable drawable, float f) {
        return new RippleDrawable(ColorStateList.valueOf(color(context, R.color.ripple)), drawable, shape(-16777216, dp(context, f)));
    }

    public static TextView text(Context context, CharSequence charSequence, float f, int i, boolean z) {
        TextView textView = new TextView(context);
        textView.setText(charSequence);
        textView.setTextSize(2, f);
        textView.setTextColor(color(context, i));
        textView.setTypeface(Typeface.create(z ? "sans-serif-medium" : "sans-serif", 0));
        return textView;
    }

    public static ImageView icon(Context context, int i, int i2, int i3) {
        ImageView imageView = new ImageView(context);
        imageView.setImageResource(i);
        imageView.setImageTintList(ColorStateList.valueOf(color(context, i3)));
        imageView.setLayoutParams(new LinearLayout.LayoutParams(dp(context, i2), dp(context, i2)));
        return imageView;
    }

    public static ImageButton iconButton(Context context, int i, int i2, int i3) {
        ImageButton imageButton = new ImageButton(context);
        imageButton.setImageResource(i);
        imageButton.setImageTintList(ColorStateList.valueOf(color(context, i3)));
        imageButton.setContentDescription(context.getString(i2));
        imageButton.setScaleType(ImageView.ScaleType.CENTER);
        int dp = dp(context, 10.0f);
        imageButton.setPadding(dp, dp, dp, dp);
        imageButton.setBackground(ripple(context, null, 22.0f));
        imageButton.setLayoutParams(new LinearLayout.LayoutParams(dp(context, 44.0f), dp(context, 44.0f)));
        pressFeedback(imageButton);
        return imageButton;
    }

    /** A small squeeze when the finger goes down, springing back on release. Clicks still work. */
    public static void pressFeedback(final View view) {
        view.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, android.view.MotionEvent event) {
                switch (event.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90L).start();
                        break;
                    case android.view.MotionEvent.ACTION_UP:
                    case android.view.MotionEvent.ACTION_CANCEL:
                        v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(180L)
                                .setInterpolator(new android.view.animation.OvershootInterpolator(1.2f)).start();
                        break;
                    default:
                        break;
                }
                return false;
            }
        });
    }

    /** Entrance: the view rises and fades in; later items start a little after earlier ones. Long lists stay light. */
    public static void enter(View view, int index) {
        if (index >= 8) {
            return;
        }
        view.setAlpha(0.0f);
        view.setTranslationY(dp(view.getContext(), 14.0f));
        view.animate().alpha(1.0f).translationY(0.0f).setStartDelay(index * 45L).setDuration(260L)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
    }

    public static TextView primaryButton(Context context, CharSequence charSequence, int i) {
        boolean z = i == R.color.primary;
        TextView text = text(context, charSequence, 14.0f, z ? R.color.primary_text : R.color.on_primary, true);
        text.setGravity(17);
        text.setClickable(true);
        text.setMinHeight(dp(context, 40.0f));
        text.setPadding(dp(context, 18.0f), dp(context, 8.0f), dp(context, 18.0f), dp(context, 8.0f));
        if (z) {
            i = R.color.primary_light;
        }
        text.setBackground(ripple(context, shape(color(context, i), dp(context, 10.0f)), 10.0f));
        text.setElevation(0.0f);
        pressFeedback(text);
        return text;
    }

    public static int sidePad(Context context, float f) {
        float f2 = context.getResources().getDisplayMetrics().widthPixels / context.getResources().getDisplayMetrics().density;
        return dp(context, (f2 > 640.0f ? (f2 - 640.0f) / 2.0f : 0.0f) + f);
    }

    public static TextView textButton(Context context, CharSequence charSequence, int i) {
        TextView text = text(context, charSequence, 15.0f, i, true);
        text.setGravity(17);
        text.setClickable(true);
        text.setMinHeight(dp(context, 48.0f));
        text.setPadding(dp(context, 18.0f), dp(context, 12.0f), dp(context, 18.0f), dp(context, 12.0f));
        text.setBackground(ripple(context, null, 16.0f));
        return text;
    }

    public static View dot(Context context, int i, int i2) {
        View view = new View(context);
        view.setBackground(shape(color(context, i), dp(context, i2)));
        view.setLayoutParams(new LinearLayout.LayoutParams(dp(context, i2), dp(context, i2)));
        return view;
    }

    public static TextView pill(Context context, CharSequence charSequence, int i, int i2) {
        TextView text = text(context, charSequence, 12.0f, i2, true);
        text.setGravity(17);
        text.setPadding(dp(context, 10.0f), dp(context, 4.0f), dp(context, 10.0f), dp(context, 4.0f));
        text.setBackground(shape(color(context, i), dp(context, 12.0f)));
        return text;
    }

    public static View divider(Context context) {
        View view = new View(context);
        view.setBackgroundColor(color(context, R.color.outline));
        view.setLayoutParams(new LinearLayout.LayoutParams(MATCH, Math.max(1, dp(context, 1.0f))));
        return view;
    }

    static LinearLayout.LayoutParams lp(int i, int i2, float f) {
        return new LinearLayout.LayoutParams(i, i2, f);
    }

    public static void toast(Context context, int i) {
        Toast.makeText(context, i, 0).show();
    }

    public static Dialog modal(Context context, View view) {
        view.setBackground(shape(color(context, R.color.surface), dp(context, 16.0f)));
        Dialog dialog = new Dialog(context, R.style.CenterDialog);
        dialog.setContentView(view);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(Math.min(context.getResources().getDisplayMetrics().widthPixels - dp(context, 40.0f), dp(context, 380.0f)), WRAP);
            window.setGravity(17);
        }
        return dialog;
    }

    public static Dialog sheet(Context context, View view) {
        LinearLayout linearLayout = new LinearLayout(context);
        linearLayout.setOrientation(1);
        float dp = dp(context, 24.0f);
        GradientDrawable shape = shape(color(context, R.color.surface), 0.0f);
        shape.setCornerRadii(new float[]{dp, dp, dp, dp, 0.0f, 0.0f, 0.0f, 0.0f});
        linearLayout.setBackground(shape);
        View view2 = new View(context);
        view2.setBackground(shape(color(context, R.color.muted), dp(context, 2.0f)));
        view2.setAlpha(0.35f);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(dp(context, 36.0f), dp(context, 4.0f));
        layoutParams.gravity = 1;
        layoutParams.topMargin = dp(context, 10.0f);
        linearLayout.addView(view2, layoutParams);
        linearLayout.addView(view, new LinearLayout.LayoutParams(MATCH, WRAP));
        Dialog dialog = new Dialog(context, R.style.BottomSheetDialog);
        dialog.setContentView(linearLayout);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(MATCH, WRAP);
            window.setGravity(80);
        }
        return dialog;
    }
}
