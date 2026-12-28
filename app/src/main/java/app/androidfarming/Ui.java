package app.androidfarming;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/* loaded from: classes.dex */
public final class Ui {
    public static final int MATCH = -1;
    public static final int WRAP = -2;

    // Design tokens (dp / sp). Mirrored in res/values/dimens.xml.
    public static final float SPACE_2X = 4f;
    public static final float SPACE_S = 6f;
    public static final float SPACE_M = 10f;
    public static final float SPACE_L = 14f;
    public static final float SPACE_XL = 18f;
    public static final float SPACE_2XL = 22f;
    public static final float RADIUS_S = 8f;
    public static final float RADIUS_M = 10f;
    public static final float RADIUS_CARD = 12f;
    public static final float RADIUS_L = 14f;
    public static final float RADIUS_PILL = 999f;
    public static final float TOUCH_MIN = 48f;
    public static final float TEXT_CAPTION = 11f;
    public static final float TEXT_SMALL = 12f;
    public static final float TEXT_BODY = 14f;
    public static final float TEXT_LARGE = 15f;
    public static final float TEXT_TITLE = 17f;
    public static final float TEXT_HEADLINE = 20f;
    public static final float TEXT_SCREEN = 22f;
    public static final float TEXT_DISPLAY = 28f;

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

    /** A card surface with a hairline border and a modern corner radius. */
    public static GradientDrawable card(Context context, float f) {
        GradientDrawable shape = shape(color(context, R.color.surface), Math.max(RADIUS_M, Math.min(RADIUS_CARD, f)));
        shape.setStroke(Math.max(1, dp(context, 1.0f)), color(context, R.color.outline));
        return shape;
    }

    /** Standard surface elevation for cards across phone, desktop and floating control panels. */
    public static void liftCard(Context context, View view) {
        view.setElevation(0.0f);
        view.setClipToOutline(true);
    }

    /**
     * Gives an elevated view a rounded outline, so its shadow follows the card corners even when the
     * background is a ripple (ripples do not provide an outline of their own).
     */
    public static void roundOutline(View view, float radiusDp) {
        view.setClipToOutline(true);
        view.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View host, Outline outline) {
                outline.setRoundRect(0, 0, Math.max(1, host.getWidth()), Math.max(1, host.getHeight()),
                        dp(host.getContext(), radiusDp));
            }
        });
    }

    /** Consistent screen content inset, with a readable maximum width on large displays. */
    public static int contentInset(Context context) {
        return sidePad(context, 12.0f);
    }

    /** Width of the window in dp, without scaling by the screen size. */
    public static float widthDp(Context context) {
        return context.getResources().getDisplayMetrics().widthPixels
                / context.getResources().getDisplayMetrics().density;
    }

    /** Height of the window in dp. */
    public static float heightDp(Context context) {
        return context.getResources().getDisplayMetrics().heightPixels
                / context.getResources().getDisplayMetrics().density;
    }

    /** True in landscape, including freeform windows and desktop mode. */
    public static boolean isLandscape(Context context) {
        return (context.getResources().getConfiguration().orientation
                & android.content.res.Configuration.ORIENTATION_LANDSCAPE) != 0;
    }

    /** True on tablets/foldables and large landscape phones. */
    public static boolean isTablet(Context context) {
        return context.getResources().getConfiguration().smallestScreenWidthDp >= 600;
    }

    /**
     * Number of equal columns that fit when every item needs at least minItemDp of width.
     * Used by cards, rows and code lists so a phone stays one column and a tablet widens gracefully.
     */
    public static int columnsFor(Context context, int minItemDp) {
        float side = contentInset(context) / context.getResources().getDisplayMetrics().density;
        float available = Math.max(0f, widthDp(context) - side * 2f);
        int columns = Math.max(1, Math.round(available / minItemDp));
        return Math.min(columns, 4);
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

    /**
     * Consistent activity header for secondary sections. The caller owns the title view so
     * screens with live counts or a two-line title can keep updating it after the header is built.
     */
    public static LinearLayout screenHeader(Context context, View titleContent, Runnable onBack, View trailing) {
        LinearLayout shell = new LinearLayout(context);
        shell.setOrientation(LinearLayout.VERTICAL);

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(dp(context, 8.0f), 0, dp(context, 12.0f), 0);

        ImageButton back = iconButton(context, R.drawable.ic_back, R.string.back, R.color.text);
        if (onBack == null) {
            back.setVisibility(View.GONE);
        } else {
            back.setOnClickListener(v -> onBack.run());
        }
        row.addView(back, new LinearLayout.LayoutParams(dp(context, 44.0f), dp(context, 44.0f)));

        if (titleContent != null) {
            LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0, WRAP, 1.0f);
            titleParams.leftMargin = dp(context, 8.0f);
            row.addView(titleContent, titleParams);
        }
        if (trailing != null) {
            LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(WRAP, dp(context, TOUCH_MIN + 4.0f));
            actionParams.leftMargin = dp(context, 8.0f);
            row.addView(trailing, actionParams);
        }

        shell.addView(row, new LinearLayout.LayoutParams(MATCH, dp(context, 48.0f)));
        shell.addView(divider(context), new LinearLayout.LayoutParams(MATCH, Math.max(1, dp(context, 1.0f))));
        return shell;
    }

    /** Group heading above a list of cards or rows: small, muted, medium weight, with air above it. */
    public static TextView sectionTitle(Context context, CharSequence charSequence) {
        TextView text = text(context, charSequence, TEXT_SMALL, R.color.muted, true);
        text.setLetterSpacing(0.06f);
        text.setPadding(0, 0, 0, 0);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(MATCH, WRAP);
        params.topMargin = dp(context, 10.0f);
        params.bottomMargin = dp(context, 5.0f);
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
        imageButton.setLayoutParams(new LinearLayout.LayoutParams(dp(context, 44.0f), dp(context, 44.0f)));
        pressFeedback(imageButton);
        return imageButton;
    }

    /** A small squeeze when the finger goes down, springing back on release. Clicks still work. */
    public static void pressFeedback(final View view) {
        // Classic controls use the platform's flat pressed/ripple state; no scaling or 3D tilt.
        view.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                if (event.getActionMasked() == MotionEvent.ACTION_UP && v.isEnabled()
                        && event.getX() >= 0 && event.getX() <= v.getWidth()
                        && event.getY() >= 0 && event.getY() <= v.getHeight()) {
                    Haptics.tick(v);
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
        if (!motionOn()) {
            view.setAlpha(endAlpha);
            view.setTranslationY(0.0f);
            return;
        }
        view.setAlpha(0f);
        view.setTranslationY(dp(view.getContext(), 8f));
        view.animate()
                .alpha(endAlpha)
                .translationY(0f)
                .setDuration(220L)
                .setStartDelay(Math.min(60L * Math.max(0, index), 180L))
                .start();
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
        text.setMinHeight(dp(context, TOUCH_MIN));
        text.setLetterSpacing(0.01f);
        text.setPadding(dp(context, 14.0f), dp(context, 8.0f), dp(context, 14.0f), dp(context, 8.0f));
        GradientDrawable fill = shape(color(context, fillColor), dp(context, RADIUS_M));
        fill.setStroke(Math.max(1, dp(context, 1.0f)), color(context, R.color.outline));
        text.setElevation(0.0f);
        text.setLetterSpacing(0.0f);
        text.setBackground(ripple(context, fill, 3.0f));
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
        // The transparent AF mark follows the active theme: black in light mode, white in dark mode.
        view.setImageTintList(ColorStateList.valueOf(color(context, R.color.primary_text)));
        GradientDrawable logoSurface = shape(color(context, R.color.surface), dp(context, RADIUS_PILL));
        logoSurface.setStroke(Math.max(1, dp(context, 1.0f)), color(context, R.color.outline));
        view.setBackground(logoSurface);
        int pad = dp(context, 5.0f);
        view.setPadding(pad, pad, pad, pad);
    }

    public static TextView textButton(Context context, CharSequence charSequence, int i) {
        TextView text = text(context, charSequence, TEXT_BODY, i, true);
        text.setGravity(17);
        text.setClickable(true);
        text.setMinHeight(dp(context, TOUCH_MIN));
        text.setPadding(dp(context, 12.0f), dp(context, 8.0f), dp(context, 12.0f), dp(context, 8.0f));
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
        text.setPadding(dp(context, 9.0f), dp(context, 3.0f), dp(context, 9.0f), dp(context, 3.0f));
        text.setBackground(shape(color(context, i), dp(context, RADIUS_PILL)));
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
        int pad = dp(context, 18.0f);
        box.setPadding(pad, 0, pad, 0);
        FrameLayout badge = new FrameLayout(context);
        badge.setBackground(shape(color(context, R.color.primary_soft), dp(context, 44.0f)));
        badge.addView(icon(context, iconRes, 32, R.color.primary_text), new FrameLayout.LayoutParams(dp(context, 32.0f), dp(context, 32.0f), 17));
        box.addView(badge, new LinearLayout.LayoutParams(dp(context, 64.0f), dp(context, 64.0f)));
        title.setGravity(17);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(WRAP, WRAP);
        titleParams.topMargin = dp(context, 12.0f);
        box.addView(title, titleParams);
        body.setGravity(17);
        body.setLineSpacing(0.0f, 1.3f);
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
        view.setElevation(0.0f);
        Dialog dialog = new Dialog(context, R.style.CenterDialog);
        dialog.setContentView(view);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(Math.min(context.getResources().getDisplayMetrics().widthPixels - dp(context, 32.0f), dp(context, 560.0f)), WRAP);
            window.setGravity(Gravity.CENTER);
        }
        return dialog;
    }

    /**
     * A modal for long forms: the card is capped at a readable width and at 92% of the screen,
     * and its content scrolls so buttons and fields never sit below the fold on small phones.
     */
    public static Dialog modalScroll(Context context, View view) {
        int width = Math.min(context.getResources().getDisplayMetrics().widthPixels - dp(context, 32.0f), dp(context, 560.0f));
        int maxHeight = Math.min(context.getResources().getDisplayMetrics().heightPixels - dp(context, 48.0f), dp(context, 640.0f));
        ScrollView scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(false);
        scroll.setClipToOutline(true);
        scroll.addView(view, new ScrollView.LayoutParams(MATCH, WRAP));
        Dialog dialog = modal(context, scroll);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(width, maxHeight);
            window.setGravity(Gravity.CENTER);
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

        int maxHeight = Math.min(context.getResources().getDisplayMetrics().heightPixels - dp(context, 48.0f), dp(context, 900.0f));
        ScrollView scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setBackgroundColor(color(context, R.color.surface));
        scroll.setClipToOutline(true);
        scroll.addView(linearLayout, new ScrollView.LayoutParams(MATCH, WRAP));

        Dialog dialog = new Dialog(context, R.style.BottomSheetDialog);
        dialog.setContentView(scroll);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(MATCH, maxHeight);
            window.setGravity(80);
        }
        return dialog;
    }

    /**
     * Colours the status and navigation bars for the current theme: dark icons on the light
     * background, light icons on the night one. Every activity that shows the app's surface calls this.
     */
    /**
     * Immersive app mode: hide the status bar and navigation bar on every screen.
     * Users can reveal system UI temporarily with a swipe; Android hides it again automatically.
     */
    public static void styleBars(Activity activity) {
        Window window = activity.getWindow();
        int bg = color(activity, R.color.bg);
        window.setStatusBarColor(bg);
        window.setNavigationBarColor(bg);
        boolean night = isNight(activity);
        View decor = window.getDecorView();
        int flags = decor.getSystemUiVisibility();
        flags |= View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
        if (Build.VERSION.SDK_INT >= 23) {
            flags = night ? (flags & ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR) : (flags | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }
        if (Build.VERSION.SDK_INT >= 26) {
            flags = night ? (flags & ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR) : (flags | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
        decor.setSystemUiVisibility(flags);
        if (Build.VERSION.SDK_INT >= 30) {
            android.view.WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                controller.setSystemBarsBehavior(
                        android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                controller.hide(android.view.WindowInsets.Type.statusBars()
                        | android.view.WindowInsets.Type.navigationBars());
            }
        }
    }
}
