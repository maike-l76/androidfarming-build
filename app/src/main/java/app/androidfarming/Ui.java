package app.androidfarming;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

/* loaded from: classes.dex */
public final class Ui {
    public static final int MATCH = -1;
    public static final int WRAP = -2;

    // Design tokens (dp / sp). Mirrored in res/values/dimens.xml.
    public static final float SPACE_S = 8f;
    public static final float SPACE_M = 12f;
    public static final float SPACE_L = 16f;
    public static final float RADIUS_M = 10f;
    public static final float RADIUS_CARD = 16f;
    public static final float RADIUS_L = 22f;
    public static final float TOUCH_MIN = 44f;
    public static final float TEXT_CAPTION = 12f;
    public static final float TEXT_SMALL = 13f;
    public static final float TEXT_BODY = 14f;
    public static final float TEXT_LARGE = 16f;
    public static final float TEXT_TITLE = 17f;
    public static final float TEXT_HEADLINE = 20f;
    public static final float TEXT_SCREEN = 22f;
    public static final float TEXT_DISPLAY = 26f;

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

    /** True when the phone is in dark mode. The colour tokens switch with it (values-night); this is for system bar icons. */
    public static boolean isNight(Context context) {
        return (context.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }

    /** False when the user turned animations off in system settings (or the device is in a test harness). */
    public static boolean motionOn() {
        return ValueAnimator.areAnimatorsEnabled();
    }

    public static GradientDrawable shape(int i, float f) {
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setColor(i);
        gradientDrawable.setCornerRadius(f);
        return gradientDrawable;
    }

    /** A white card with a hairline border. */
    public static GradientDrawable card(Context context, float f) {
        GradientDrawable shape = shape(color(context, R.color.surface), dp(context, Math.max(f, RADIUS_CARD)));
        shape.setStroke(Math.max(1, dp(context, 1.0f)), color(context, R.color.outline));
        return shape;
    }

    /** Standard surface elevation for cards across phone, desktop and floating control panels. */
    public static void liftCard(Context context, View view) {
        view.setElevation(dp(context, 2.0f));
        view.setClipToOutline(true);
    }

    /** Consistent screen content inset, with a readable maximum width on large displays. */
    public static int contentInset(Context context) {
        return sidePad(context, 18.0f);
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

    /** Screen header text: the largest size on a screen, one line, bold. */
    public static TextView screenTitle(Context context, CharSequence charSequence) {
        TextView text = text(context, charSequence, TEXT_SCREEN, R.color.text, true);
        text.setSingleLine(true);
        text.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return text;
    }

    /** Group heading above a list of cards or rows: small, muted, medium weight, with air above it. */
    public static TextView sectionTitle(Context context, CharSequence charSequence) {
        TextView text = text(context, charSequence, TEXT_SMALL, R.color.muted, true);
        text.setLetterSpacing(0.01f);
        text.setPadding(dp(context, 4.0f), 0, 0, 0);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(MATCH, WRAP);
        params.topMargin = dp(context, 22.0f);
        params.bottomMargin = dp(context, SPACE_S);
        text.setLayoutParams(params);
        return text;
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
        imageButton.setLayoutParams(new LinearLayout.LayoutParams(dp(context, 48.0f), dp(context, 48.0f)));
        pressFeedback(imageButton);
        return imageButton;
    }

    /** A small squeeze when the finger goes down, springing back on release. Clicks still work. */
    public static void pressFeedback(final View view) {
        view.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                if (event.getActionMasked() == MotionEvent.ACTION_UP && v.isEnabled()
                        && event.getX() >= 0 && event.getX() <= v.getWidth()
                        && event.getY() >= 0 && event.getY() <= v.getHeight()) {
                    Haptics.tick(v);
                }
                if (!motionOn()) {
                    return false;
                }
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        v.setCameraDistance(10000f * v.getResources().getDisplayMetrics().density);
                        v.animate().scaleX(0.97f).scaleY(0.97f).setDuration(90L)
                                .setInterpolator(new DecelerateInterpolator()).start();
                        break;
                    case MotionEvent.ACTION_MOVE:
                        float tx = v.getWidth() > 0 ? (event.getX() / v.getWidth() - 0.5f) * 2f : 0f;
                        float ty = v.getHeight() > 0 ? (event.getY() / v.getHeight() - 0.5f) * 2f : 0f;
                        v.setRotationY(Math.max(-6f, Math.min(6f, tx * 6f)));
                        v.setRotationX(Math.max(-6f, Math.min(6f, -ty * 6f)));
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        v.animate().scaleX(1.0f).scaleY(1.0f).rotationX(0f).rotationY(0f).setDuration(220L)
                                .setInterpolator(new OvershootInterpolator(1.2f)).start();
                        break;
                    default:
                        break;
                }
                return false;
            }
        });
    }

    /** Staggered entrance: the view rises and fades in; later items start a little after earlier ones. */
    public static void enter(View view, int index) {
        enterTo(view, index, 1.0f);
    }

    /** Same as enter, ending at the given alpha (used for dimmed rows during selection). */
    public static void enterTo(View view, int index, float endAlpha) {
        if (!motionOn() || index >= 10) {
            view.setAlpha(endAlpha);
            view.setTranslationY(0.0f);
            return;
        }
        view.setAlpha(0.0f);
        view.setTranslationY(dp(view.getContext(), 12.0f));
        view.animate().alpha(endAlpha).translationY(0.0f).setStartDelay(index * 40L).setDuration(280L)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    /** Main call-to-action: filled with the given colour, white (or night-dark) text. */
    public static TextView primaryButton(Context context, CharSequence charSequence, int i) {
        return button(context, charSequence, R.color.on_primary, i);
    }

    /** Secondary action: soft tint with brand-coloured text. */
    public static TextView tonalButton(Context context, CharSequence charSequence) {
        return button(context, charSequence, R.color.primary_text, R.color.primary_light);
    }

    private static TextView button(Context context, CharSequence charSequence, int textColor, int fillColor) {
        TextView text = text(context, charSequence, TEXT_LARGE - 1f, textColor, true);
        text.setGravity(17);
        text.setClickable(true);
        text.setMinHeight(dp(context, 52.0f));
        text.setLetterSpacing(0.01f);
        text.setPadding(dp(context, 22.0f), dp(context, SPACE_S), dp(context, 22.0f), dp(context, SPACE_S));
        GradientDrawable fill = shape(color(context, fillColor), dp(context, 16.0f));
        if (fillColor == R.color.primary) {
            // Main buttons get a soft top-to-bottom sheen and a little lift.
            int base = color(context, fillColor);
            int top = android.graphics.Color.rgb(Math.min(255, android.graphics.Color.red(base) + 22), Math.min(255, android.graphics.Color.green(base) + 22), Math.min(255, android.graphics.Color.blue(base) + 22));
            fill = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{top, base});
            fill.setCornerRadius(dp(context, 16.0f));
            text.setElevation(dp(context, 2.0f));
        } else {
            text.setElevation(0.0f);
        }
        text.setBackground(ripple(context, fill, 16.0f));
        pressFeedback(text);
        return text;
    }

    public static int sidePad(Context context, float f) {
        float f2 = context.getResources().getDisplayMetrics().widthPixels / context.getResources().getDisplayMetrics().density;
        return dp(context, (f2 > 640.0f ? (f2 - 640.0f) / 2.0f : 0.0f) + f);
    }

    /** The primary logo: the AF mark on a white disc, used in every header, about and floating button. */
    public static void setPrimaryLogo(android.widget.ImageView view, Context context) {
        view.setImageResource(R.drawable.logo_primary);
        view.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        view.setBackground(shape(0xFFFFFFFF, dp(context, 999.0f)));
        int pad = dp(context, 5.0f);
        view.setPadding(pad, pad, pad, pad);
    }

    public static TextView textButton(Context context, CharSequence charSequence, int i) {
        TextView text = text(context, charSequence, TEXT_BODY + 1f, i, true);
        text.setGravity(17);
        text.setClickable(true);
        text.setMinHeight(dp(context, 48.0f));
        text.setPadding(dp(context, 16.0f), dp(context, 10.0f), dp(context, 16.0f), dp(context, 10.0f));
        text.setBackground(ripple(context, null, RADIUS_M));
        pressFeedback(text);
        return text;
    }

    public static View dot(Context context, int i, int i2) {
        View view = new View(context);
        view.setBackground(shape(color(context, i), dp(context, i2)));
        view.setLayoutParams(new LinearLayout.LayoutParams(dp(context, i2), dp(context, i2)));
        return view;
    }

    public static TextView pill(Context context, CharSequence charSequence, int i, int i2) {
        TextView text = text(context, charSequence, TEXT_CAPTION, i2, true);
        text.setGravity(17);
        text.setPadding(dp(context, 10.0f), dp(context, 4.0f), dp(context, 10.0f), dp(context, 4.0f));
        text.setBackground(shape(color(context, i), dp(context, 50.0f)));
        return text;
    }

    public static View divider(Context context) {
        View view = new View(context);
        view.setBackgroundColor(color(context, R.color.outline));
        view.setLayoutParams(new LinearLayout.LayoutParams(MATCH, Math.max(1, dp(context, 1.0f))));
        return view;
    }

    public static LinearLayout.LayoutParams lp(int i, int i2, float f) {
        return new LinearLayout.LayoutParams(i, i2, f);
    }

    public static void toast(Context context, int i) {
        Toast.makeText(context, i, 0).show();
    }

    /**
     * Empty state: a soft badge with an icon, a title and a short explanation, centred.
     * The caller owns the two text views, so it can change their text later (as the Accounts screen does).
     */
    public static LinearLayout emptyState(Context context, int iconRes, TextView title, TextView body) {
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(1);
        box.setGravity(17);
        int pad = dp(context, 24.0f);
        box.setPadding(pad, 0, pad, 0);
        FrameLayout badge = new FrameLayout(context);
        badge.setBackground(shape(color(context, R.color.primary_soft), dp(context, 40.0f)));
        badge.addView(icon(context, iconRes, 36, R.color.primary_text), new FrameLayout.LayoutParams(dp(context, 36.0f), dp(context, 36.0f), 17));
        box.addView(badge, new LinearLayout.LayoutParams(dp(context, 80.0f), dp(context, 80.0f)));
        title.setGravity(17);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(WRAP, WRAP);
        titleParams.topMargin = dp(context, 18.0f);
        box.addView(title, titleParams);
        body.setGravity(17);
        body.setLineSpacing(0.0f, 1.25f);
        LinearLayout.LayoutParams bodyParams = new LinearLayout.LayoutParams(WRAP, WRAP);
        bodyParams.topMargin = dp(context, 6.0f);
        box.addView(body, bodyParams);
        return box;
    }

    /** A loading row: a small spinner in the app colour with a message beside it. */
    public static LinearLayout loading(Context context, CharSequence message) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(0);
        row.setGravity(16);
        ProgressBar spinner = new ProgressBar(context);
        spinner.setIndeterminate(true);
        spinner.setIndeterminateTintList(ColorStateList.valueOf(color(context, R.color.primary)));
        row.addView(spinner, new LinearLayout.LayoutParams(dp(context, 24.0f), dp(context, 24.0f)));
        TextView text = text(context, message, TEXT_BODY, R.color.text, false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
        lp.leftMargin = dp(context, SPACE_M);
        row.addView(text, lp);
        return row;
    }

    /** Busy dialog: a spinner with a message that can be changed while work runs. */
    public static final class Busy {
        private final Dialog dialog;
        private final TextView message;

        Busy(Context context, CharSequence title, CharSequence text) {
            LinearLayout box = new LinearLayout(context);
            box.setOrientation(1);
            box.setPadding(dp(context, 20.0f), dp(context, 20.0f), dp(context, 20.0f), dp(context, 20.0f));
            box.addView(text(context, title, TEXT_TITLE, R.color.text, true));
            LinearLayout row = loading(context, text);
            this.message = (TextView) row.getChildAt(1);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
            lp.topMargin = dp(context, SPACE_L);
            box.addView(row, lp);
            this.dialog = modal(context, box);
            this.dialog.setCancelable(false);
            this.dialog.show();
        }

        void setMessage(CharSequence text) {
            this.message.setText(text);
        }

        void dismiss() {
            if (this.dialog.isShowing()) {
                this.dialog.dismiss();
            }
        }
    }

    public static Dialog modal(Context context, View view) {
        GradientDrawable modalBg = shape(color(context, R.color.surface), dp(context, RADIUS_L));
        modalBg.setStroke(Math.max(1, dp(context, 1.0f)), color(context, R.color.outline));
        view.setBackground(modalBg);
        view.setElevation(dp(context, 8.0f));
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
        float dp = dp(context, 28.0f);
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

    /**
     * Colours the status and navigation bars for the current theme: dark icons on the light
     * background, light icons on the night one. Every activity that shows the app's surface calls this.
     */
    public static void styleBars(Activity activity) {
        Window window = activity.getWindow();
        int bg = color(activity, R.color.bg);
        window.setStatusBarColor(bg);
        window.setNavigationBarColor(bg);
        boolean night = isNight(activity);
        View decor = window.getDecorView();
        int flags = decor.getSystemUiVisibility();
        if (Build.VERSION.SDK_INT >= 23) {
            flags = night ? (flags & ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR) : (flags | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }
        if (Build.VERSION.SDK_INT >= 26) {
            flags = night ? (flags & ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR) : (flags | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
        decor.setSystemUiVisibility(flags);
    }
}
