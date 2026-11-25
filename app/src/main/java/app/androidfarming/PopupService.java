package app.androidfarming;

import android.animation.ValueAnimator;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.animation.DecelerateInterpolator;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.ContextThemeWrapper;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewOutlineProvider;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import app.androidfarming.RunStore;
import java.io.FileOutputStream;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/* loaded from: classes.dex */
public abstract class PopupService extends Service {
    private static final String[] APP_HOSTS = {"facebook.com", "fb.com", "fb.me", "fb.watch", "fbcdn.net", "fbsbx.com", "messenger.com", "facebook.net"};
    static final String EXTRA_COOKIES = "cookies";
    static final String EXTRA_DESKTOP = "desktop";
    static final String EXTRA_ID = "id";
    static final String EXTRA_NAME = "name";
    static final String EXTRA_URL = "url";
    private static final String HOME_DESKTOP = "https://www.facebook.com/";
    private static final String HOME_MOBILE = "https://m.facebook.com/";
    private static final long SAVE_GAP_MS = 5000;
    private String accountId;
    private String accountName;
    private FrameLayout bubble;
    private WindowManager.LayoutParams bubbleParams;
    private boolean bubbleShown;
    private FrameLayout content;
    private String cookies;
    private boolean desktop;
    private ImageButton desktopBtn;
    private String desktopUa;
    private boolean hold;
    private long lastCapture;
    /** Full-screen layer behind the floating window: blurs (Android 12+) or dims (older) what is underneath. */
    private View scrim;
    private WindowManager.LayoutParams scrimParams;
    private boolean scrimShown;
    private ValueAnimator scrimAnim;
    private ValueAnimator openAnim;
    private static final int BLUR_DP = 28;
    private LoadingView loader;
    private String mobileUa;
    private ProgressLine progress;
    private String runId;
    private String startUrl;
    private TextView titleView;
    private Context ui;
    private WebView web;
    private WindowManager.LayoutParams winParams;
    private LinearLayout window;
    private boolean windowShown;
    private WindowManager wm;
    private final Runnable statsTick = new Runnable() { // from class: app.androidfarming.PopupService.1
        @Override // java.lang.Runnable
        public void run() {
            PopupService.this.updateStats();
            PopupService.this.handler.postDelayed(this, 2000L);
        }
    };
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int sizeStep = 1;

    abstract int slot();

    @Override // android.app.Service, android.content.ContextWrapper
    protected void attachBaseContext(Context context) {
        super.attachBaseContext(LocaleHelper.wrap(context));
    }

    @Override // android.app.Service
    public void onCreate() {
        super.onCreate();
        Compat.dataSuffix("pop" + slot());
        this.ui = new ContextThemeWrapper(this, R.style.AppTheme);
        this.wm = (WindowManager) getSystemService("window");
        Compat.warmDns();
    }

    @Override // android.app.Service
    public int onStartCommand(Intent intent, int i, int i2) {
        String stringExtra = intent == null ? null : intent.getStringExtra(EXTRA_ID);
        if (stringExtra == null) {
            stopSelf();
        } else {
            String safe = Links.safe(intent.getStringExtra(EXTRA_URL));
            this.runId = intent.getStringExtra("run");
            boolean booleanExtra = intent.getBooleanExtra("hold", false);
            if (stringExtra.equals(this.accountId) && this.web != null) {
                if (!booleanExtra) {
                    unhide();
                }
                showWindow();
                updateStats();
                if (safe != null) {
                    this.web.loadUrl(Links.forMode(safe, this.desktop));
                }
            } else {
                closeViews();
                this.accountId = stringExtra;
                this.desktop = intent.getBooleanExtra(EXTRA_DESKTOP, false);
                this.startUrl = safe;
                this.accountName = intent.getStringExtra(EXTRA_NAME);
                if (this.accountName == null) {
                    this.accountName = "";
                }
                this.cookies = intent.getStringExtra(EXTRA_COOKIES);
                this.hold = booleanExtra;
                writeSlotFile();
                if (!build()) {
                    stopSelf();
                } else {
                    this.handler.removeCallbacks(this.statsTick);
                    this.handler.post(this.statsTick);
                }
            }
        }
        return 2;
    }

    @Override // android.app.Service
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override // android.app.Service
    public void onDestroy() {
        closeViews();
        try {
            SessionManager.restore(null, null);
        } catch (Throwable th) {
        }
        Popups.slotFile(this, slot()).delete();
        Popups.pump(this, slot());
        super.onDestroy();
    }

    private void writeSlotFile() {
        try {
            FileOutputStream fileOutputStream = new FileOutputStream(Popups.slotFile(this, slot()));
            try {
                fileOutputStream.write(this.accountId.getBytes("UTF-8"));
                fileOutputStream.close();
            } catch (Throwable th) {
                fileOutputStream.close();
                throw th;
            }
        } catch (Exception e) {
        }
    }

    private boolean build() {
        try {
            buildWindow();
            buildBubble();
            createWeb();
            if (!showWindow()) {
                return false;
            }
            startSession();
            return true;
        } catch (Throwable th) {
            Ui.toast(this.ui, R.string.webview_missing);
            return false;
        }
    }

    public DisplayMetrics screen() {
        return getResources().getDisplayMetrics();
    }

    private int overlayType() {
        return 2038;
    }

    private void buildWindow() {
        DisplayMetrics screen = screen();
        this.window = new LinearLayout(this.ui);
        this.window.setOrientation(1);
        this.window.setBackground(Ui.card(this.ui, 16.0f));
        this.window.setClipToOutline(true);
        this.window.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        LinearLayout linearLayout = new LinearLayout(this.ui);
        linearLayout.setOrientation(0);
        linearLayout.setGravity(16);
        linearLayout.setBackgroundColor(Ui.color(this.ui, R.color.surface));
        linearLayout.setPadding(Ui.dp(this.ui, 10.0f), 0, Ui.dp(this.ui, 2.0f), 0);
        AvatarView avatarView = new AvatarView(this.ui);
        avatarView.bind(this.accountId, this.accountName, null);
        linearLayout.addView(avatarView, new LinearLayout.LayoutParams(Ui.dp(this.ui, 26.0f), Ui.dp(this.ui, 26.0f)));
        TextView text = Ui.text(this.ui, this.runId == null ? this.accountName : "", 14.0f, R.color.text, true);
        this.titleView = text;
        text.setSingleLine(true);
        text.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
        layoutParams.leftMargin = Ui.dp(this.ui, 8.0f);
        linearLayout.addView(text, layoutParams);
        ImageButton barButton = barButton(R.drawable.ic_refresh, R.string.refresh, R.color.text);
        barButton.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.PopupService.2
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                if (PopupService.this.web != null) {
                    PopupService.this.web.reload();
                }
            }
        });
        linearLayout.addView(barButton);
        this.desktopBtn = barButton(R.drawable.ic_desktop, R.string.menu_desktop, this.desktop ? R.color.primary_text : R.color.text);
        this.desktopBtn.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.PopupService.3
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                PopupService.this.toggleDesktop();
            }
        });
        linearLayout.addView(this.desktopBtn);
        ImageButton barButton2 = barButton(R.drawable.ic_resize, R.string.popup_size, R.color.text);
        barButton2.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.PopupService.4
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                PopupService.this.sizeStep = (PopupService.this.sizeStep + 1) % 3;
                PopupService.this.applyPreset(PopupService.this.sizeStep);
            }
        });
        linearLayout.addView(barButton2);
        ImageButton barButton3 = barButton(R.drawable.ic_minimize, R.string.minimize, R.color.text);
        barButton3.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.PopupService.5
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                PopupService.this.minimize();
            }
        });
        linearLayout.addView(barButton3);
        ImageButton barButton4 = barButton(R.drawable.ic_close, R.string.close, R.color.text);
        barButton4.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.PopupService.6
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                PopupService.this.stopSelf();
            }
        });
        linearLayout.addView(barButton4);
        linearLayout.setOnTouchListener(new View.OnTouchListener() { // from class: app.androidfarming.PopupService.7
            private float downX;
            private float downY;
            private int startX;
            private int startY;

            @Override // android.view.View.OnTouchListener
            public boolean onTouch(View view, MotionEvent motionEvent) {
                switch (motionEvent.getActionMasked()) {
                    case 0:
                        this.downX = motionEvent.getRawX();
                        this.downY = motionEvent.getRawY();
                        this.startX = PopupService.this.winParams.x;
                        this.startY = PopupService.this.winParams.y;
                        return true;
                    case 1:
                    default:
                        return true;
                    case 2:
                        PopupService.this.moveTo(PopupService.this.window, PopupService.this.winParams, this.startX + ((int) (motionEvent.getRawX() - this.downX)), this.startY + ((int) (motionEvent.getRawY() - this.downY)));
                        return true;
                }
            }
        });
        this.window.addView(linearLayout, new LinearLayout.LayoutParams(-1, Ui.dp(this.ui, 44.0f)));
        this.window.addView(Ui.divider(this.ui));
        this.content = new FrameLayout(this.ui);
        this.progress = new ProgressLine(this.ui);
        this.content.addView(this.progress, new FrameLayout.LayoutParams(-1, Ui.dp(this.ui, 3.0f)));
        this.loader = new LoadingView(this.ui, 52, true);
        ImageView imageView = new ImageView(this.ui);
        GradientDrawable shape = Ui.shape(Ui.color(this.ui, R.color.primary), Ui.dp(this.ui, 20.0f));
        shape.setAlpha(215);
        imageView.setBackground(shape);
        imageView.setImageResource(R.drawable.ic_grip);
        imageView.setImageTintList(ColorStateList.valueOf(Ui.color(this.ui, R.color.on_primary)));
        imageView.setScaleType(ImageView.ScaleType.CENTER);
        imageView.setContentDescription(getString(R.string.popup_size));
        imageView.setOnTouchListener(new View.OnTouchListener() { // from class: app.androidfarming.PopupService.8
            private float downX;
            private float downY;
            private int startH;
            private int startW;

            @Override // android.view.View.OnTouchListener
            public boolean onTouch(View view, MotionEvent motionEvent) {
                DisplayMetrics screen2 = PopupService.this.screen();
                switch (motionEvent.getActionMasked()) {
                    case 0:
                        this.downX = motionEvent.getRawX();
                        this.downY = motionEvent.getRawY();
                        this.startW = PopupService.this.winParams.width;
                        this.startH = PopupService.this.winParams.height;
                        return true;
                    case 1:
                    case 3:
                        PopupService.this.rememberSize();
                        return true;
                    case 2:
                        int rawX = this.startW + ((int) (motionEvent.getRawX() - this.downX));
                        int rawY = this.startH + ((int) (motionEvent.getRawY() - this.downY));
                        PopupService.this.winParams.width = Math.max(PopupService.this.minWidth(), Math.min(rawX, screen2.widthPixels - PopupService.this.winParams.x));
                        PopupService.this.winParams.height = Math.max(PopupService.this.minHeight(), Math.min(rawY, screen2.heightPixels - PopupService.this.winParams.y));
                        if (PopupService.this.windowShown) {
                            PopupService.this.wm.updateViewLayout(PopupService.this.window, PopupService.this.winParams);
                            return true;
                        }
                        return true;
                    default:
                        return true;
                }
            }
        });
        FrameLayout.LayoutParams layoutParams2 = new FrameLayout.LayoutParams(Ui.dp(this.ui, 40.0f), Ui.dp(this.ui, 40.0f), 8388693);
        layoutParams2.setMargins(0, 0, Ui.dp(this.ui, 6.0f), Ui.dp(this.ui, 6.0f));
        this.content.addView(this.loader, new FrameLayout.LayoutParams(-1, -1));
        this.loader.show(12000L);
        this.content.addView(imageView, layoutParams2);
        this.window.addView(this.content, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        int slot = slot() - 1;
        // Regular size: a comfortable phone-sized window, same as the "regular" preset below.
        int min = Math.min(Math.round(screen.widthPixels * 0.84f), Ui.dp(this.ui, 400.0f));
        int round = Math.round(screen.heightPixels * 0.56f);
        int popupW = Prefs.popupW(this);
        int popupH = Prefs.popupH(this);
        if (popupW > 0 && popupH > 0) {
            min = Ui.dp(this.ui, popupW);
            round = Ui.dp(this.ui, popupH);
        }
        int max = Math.max(minWidth(), Math.min(min, screen.widthPixels));
        int max2 = Math.max(minHeight(), Math.min(round, screen.heightPixels));
        this.winParams = new WindowManager.LayoutParams(max, max2, overlayType(), 16777248, -3);
        this.winParams.gravity = 8388659;
        this.winParams.softInputMode = 32;
        centerWindow();
    }

    /** Puts the window exactly in the middle of the visible screen (between status bar and navigation bar). */
    private void centerWindow() {
        if (this.winParams == null) {
            return;
        }
        DisplayMetrics s = screen();
        int top = systemBar("status_bar_height");
        int bottom = systemBar("navigation_bar_height");
        int availH = s.heightPixels - top - bottom;
        this.winParams.x = Math.max(0, (s.widthPixels - this.winParams.width) / 2);
        this.winParams.y = Math.max(0, top + (availH - this.winParams.height) / 2);
    }

    private int systemBar(String name) {
        int id = getResources().getIdentifier(name, "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : 0;
    }

    private void buildBubble() {
        DisplayMetrics screen = screen();
        int dp = Ui.dp(this.ui, 54.0f);
        this.bubble = new FrameLayout(this.ui);
        this.bubble.setBackground(Ui.card(this.ui, 27.0f));
        this.bubble.setElevation(Ui.dp(this.ui, 6.0f));
        AvatarView avatarView = new AvatarView(this.ui);
        avatarView.bind(this.accountId, this.accountName, null);
        this.bubble.addView(avatarView, new FrameLayout.LayoutParams(dp - Ui.dp(this.ui, 10.0f), dp - Ui.dp(this.ui, 10.0f), 17));
        final int scaledTouchSlop = ViewConfiguration.get(this.ui).getScaledTouchSlop();
        this.bubble.setOnTouchListener(new View.OnTouchListener() { // from class: app.androidfarming.PopupService.9
            private float downX;
            private float downY;
            private boolean moved;
            private int startX;
            private int startY;

            /* JADX WARN: Can't fix incorrect switch cases order, some code will duplicate */
            /* JADX WARN: Code restructure failed: missing block: B:3:0x0008, code lost:
            
                return true;
             */
            @Override // android.view.View.OnTouchListener
            /*
                Code decompiled incorrectly, please refer to instructions dump.
            */
            public boolean onTouch(View view, MotionEvent motionEvent) {
                switch (motionEvent.getActionMasked()) {
                    case 0:
                        this.downX = motionEvent.getRawX();
                        this.downY = motionEvent.getRawY();
                        this.startX = PopupService.this.bubbleParams.x;
                        this.startY = PopupService.this.bubbleParams.y;
                        this.moved = false;
                        break;
                    case 1:
                        if (!this.moved) {
                            PopupService.this.showWindow();
                            break;
                        }
                        break;
                    case 2:
                        float rawX = motionEvent.getRawX() - this.downX;
                        float rawY = motionEvent.getRawY() - this.downY;
                        if (Math.abs(rawX) > scaledTouchSlop || Math.abs(rawY) > scaledTouchSlop) {
                            this.moved = true;
                        }
                        if (this.moved) {
                            PopupService.this.moveTo(PopupService.this.bubble, PopupService.this.bubbleParams, ((int) rawX) + this.startX, ((int) rawY) + this.startY);
                            break;
                        }
                        break;
                }
                return true;
            }
        });
        this.bubbleParams = new WindowManager.LayoutParams(dp, dp, overlayType(), 40, -3);
        this.bubbleParams.gravity = 8388659;
        this.bubbleParams.x = (screen.widthPixels - dp) - Ui.dp(this.ui, 8.0f);
        this.bubbleParams.y = Math.min(Ui.dp(this.ui, 120.0f) + ((slot() - 1) * (Ui.dp(this.ui, 10.0f) + dp)), (screen.heightPixels - dp) - Ui.dp(this.ui, 16.0f));
    }

    private ImageButton barButton(int i, int i2, int i3) {
        ImageButton iconButton = Ui.iconButton(this.ui, i, i2, i3);
        int dp = Ui.dp(this.ui, 8.0f);
        iconButton.setPadding(dp, dp, dp, dp);
        iconButton.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this.ui, 38.0f), Ui.dp(this.ui, 38.0f)));
        return iconButton;
    }

    public int minWidth() {
        return Ui.dp(this.ui, 280.0f);
    }

    public int minHeight() {
        return Ui.dp(this.ui, 200.0f);
    }

    public void applyPreset(int i) {
        float f;
        float f2;
        if (this.winParams != null) {
            DisplayMetrics screen = screen();
            if (i == 0) {
                f = 0.68f;
            } else {
                f = i == 1 ? 0.84f : 1.0f;
            }
            if (i == 0) {
                f2 = 0.36f;
            } else {
                f2 = i == 1 ? 0.56f : 0.86f;
            }
            int round = Math.round(f * screen.widthPixels);
            int round2 = Math.round(f2 * screen.heightPixels);
            this.winParams.width = Math.max(minWidth(), Math.min(i == 1 ? Math.min(round, Ui.dp(this.ui, 400.0f)) : round, screen.widthPixels));
            this.winParams.height = Math.max(minHeight(), Math.min(round2, screen.heightPixels));
            this.winParams.x = Math.max(0, Math.min(this.winParams.x, screen.widthPixels - this.winParams.width));
            this.winParams.y = Math.max(0, Math.min(this.winParams.y, screen.heightPixels - this.winParams.height));
            if (this.windowShown) {
                try {
                    this.wm.updateViewLayout(this.window, this.winParams);
                } catch (Exception e) {
                }
            }
            rememberSize();
        }
    }

    public void rememberSize() {
        if (this.winParams != null) {
            float f = screen().density;
            Prefs.setPopupSize(this, Math.round(this.winParams.width / f), Math.round(this.winParams.height / f));
        }
    }

    public void moveTo(View view, WindowManager.LayoutParams layoutParams, int i, int i2) {
        DisplayMetrics screen = screen();
        layoutParams.x = Math.max(0, Math.min(i, screen.widthPixels - Ui.dp(this.ui, 60.0f)));
        layoutParams.y = Math.max(0, Math.min(i2, screen.heightPixels - Ui.dp(this.ui, 60.0f)));
        try {
            this.wm.updateViewLayout(view, layoutParams);
        } catch (Exception e) {
        }
    }

    public boolean showWindow() {
        if (this.bubbleShown) {
            try {
                this.wm.removeView(this.bubble);
            } catch (Exception e) {
            }
            this.bubbleShown = false;
        }
        if (!this.windowShown && this.window != null) {
            try {
                boolean animate = !this.hold && this.bubbleParams != null;
                if (!this.hold) {
                    centerWindow();
                }
                int toX = this.winParams.x;
                int toY = this.winParams.y;
                int toW = this.winParams.width;
                int toH = this.winParams.height;
                if (this.hold) {
                    this.winParams.alpha = 0.0f;
                    this.winParams.flags |= 16;
                }
                if (animate) {
                    // Start on the floating button and grow out of it to the window's own place.
                    this.winParams.x = this.bubbleParams.x;
                    this.winParams.y = this.bubbleParams.y;
                    this.winParams.width = this.bubbleParams.width;
                    this.winParams.height = this.bubbleParams.height;
                    this.winParams.alpha = 0.0f;
                    showScrim();
                }
                this.wm.addView(this.window, this.winParams);
                this.windowShown = true;
                if (animate) {
                    animateOpen(toX, toY, toW, toH);
                }
            } catch (Throwable th) {
                removeScrim();
                Ui.toast(this.ui, R.string.popup_need_permission);
                return false;
            }
        }
        return true;
    }

    /**
     * Fades the blur layer for t from 0 (none) to 1 (full). The blur radius is set once when the
     * layer is created and never changed afterwards: changing it every frame made Android drop
     * the blur after the first frames, so only the layer's alpha moves.
     */
    private void setScrimStrength(float t) {
        if (this.scrimParams == null) {
            return;
        }
        this.scrimParams.alpha = t;
        if (this.scrimShown && this.scrim != null) {
            try {
                this.wm.updateViewLayout(this.scrim, this.scrimParams);
            } catch (Throwable ignored) {
            }
        }
    }

    /** Puts the blur layer under the floating window. The open animation drives its strength. */
    private void showScrim() {
        try {
            if (this.scrimAnim != null) {
                this.scrimAnim.cancel();
            }
            if (this.scrim == null) {
                this.scrim = new View(this.ui);
                // A near-invisible colour keeps the layer "drawn", so the system keeps blurring behind it.
                this.scrim.setBackgroundColor(0x01000000);
                int flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | (Build.VERSION.SDK_INT >= 31 ? WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                                : WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                this.scrimParams = new WindowManager.LayoutParams(-1, -1, overlayType(), flags, PixelFormat.TRANSLUCENT);
                if (Build.VERSION.SDK_INT >= 31) {
                    this.scrimParams.setBlurBehindRadius(Math.round(Ui.dp(this.ui, BLUR_DP)));
                } else {
                    this.scrimParams.dimAmount = 0.45f;
                }
            }
            setScrimStrength(0.0f);
            if (!this.scrimShown) {
                this.wm.addView(this.scrim, this.scrimParams);
                this.scrimShown = true;
            }
        } catch (Throwable ignored) {
            this.scrimShown = false;
        }
    }

    /** Fades the blur out and removes the layer. */
    private void hideScrim() {
        if (!this.scrimShown) {
            return;
        }
        if (this.scrimAnim != null) {
            this.scrimAnim.cancel();
        }
        this.scrimAnim = ValueAnimator.ofFloat(1.0f, 0.0f);
        this.scrimAnim.setDuration(180L);
        this.scrimAnim.setInterpolator(new DecelerateInterpolator());
        this.scrimAnim.addUpdateListener(a -> setScrimStrength((Float) a.getAnimatedValue()));
        this.scrimAnim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                removeScrim();
            }
        });
        this.scrimAnim.start();
    }

    private void removeScrim() {
        if (this.scrimAnim != null) {
            this.scrimAnim.cancel();
            this.scrimAnim = null;
        }
        if (this.scrimShown && this.scrim != null) {
            try {
                this.wm.removeView(this.scrim);
            } catch (Throwable ignored) {
            }
        }
        this.scrimShown = false;
    }

    /** Grows the window from the floating button's rectangle to its final place and size. */
    private void animateOpen(final int toX, final int toY, final int toW, final int toH) {
        if (this.openAnim != null) {
            this.openAnim.cancel();
        }
        final int fromX = this.winParams.x;
        final int fromY = this.winParams.y;
        final int fromW = this.winParams.width;
        final int fromH = this.winParams.height;
        this.openAnim = ValueAnimator.ofFloat(0.0f, 1.0f);
        this.openAnim.setDuration(320L);
        this.openAnim.setInterpolator(new DecelerateInterpolator(1.6f));
        this.openAnim.addUpdateListener(a -> {
            float t = (Float) a.getAnimatedValue();
            this.winParams.x = Math.round(fromX + (toX - fromX) * t);
            this.winParams.y = Math.round(fromY + (toY - fromY) * t);
            this.winParams.width = Math.max(1, Math.round(fromW + (toW - fromW) * t));
            this.winParams.height = Math.max(1, Math.round(fromH + (toH - fromH) * t));
            this.winParams.alpha = Math.min(1.0f, t * 2.5f);
            setScrimStrength(t);
            if (this.windowShown && this.window != null) {
                try {
                    this.wm.updateViewLayout(this.window, this.winParams);
                } catch (Throwable ignored) {
                }
            }
        });
        this.openAnim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                winParams.x = toX;
                winParams.y = toY;
                winParams.width = toW;
                winParams.height = toH;
                winParams.alpha = 1.0f;
                if (windowShown && window != null) {
                    try {
                        wm.updateViewLayout(window, winParams);
                    } catch (Throwable ignored) {
                    }
                }
            }
        });
        this.openAnim.start();
    }

    private void unhide() {
        if (this.hold) {
            this.hold = false;
            if (this.winParams != null) {
                this.winParams.alpha = 1.0f;
                this.winParams.flags &= -17;
                if (this.windowShown && this.window != null) {
                    try {
                        this.wm.updateViewLayout(this.window, this.winParams);
                    } catch (Throwable th) {
                    }
                }
            }
        }
    }

    public void minimize() {
        if (this.openAnim != null) {
            this.openAnim.cancel();
        }
        hideScrim();
        if (this.windowShown) {
            try {
                this.wm.removeView(this.window);
            } catch (Exception e) {
            }
            this.windowShown = false;
        }
        if (!this.bubbleShown && this.bubble != null) {
            try {
                this.wm.addView(this.bubble, this.bubbleParams);
                this.bubbleShown = true;
            } catch (Throwable th) {
                stopSelf();
            }
        }
    }

    private void closeViews() {
        this.handler.removeCallbacks(this.statsTick);
        if (this.openAnim != null) {
            this.openAnim.cancel();
        }
        removeScrim();
        if (this.windowShown) {
            try {
                this.wm.removeView(this.window);
            } catch (Exception e) {
            }
            this.windowShown = false;
        }
        if (this.bubbleShown) {
            try {
                this.wm.removeView(this.bubble);
            } catch (Exception e2) {
            }
            this.bubbleShown = false;
        }
        if (this.web != null) {
            if (this.content != null) {
                this.content.removeView(this.web);
            }
            this.web.stopLoading();
            this.web.destroy();
            this.web = null;
        }
        this.window = null;
        this.bubble = null;
        this.content = null;
    }

    private void createWeb() {
        this.web = new WebView(this.ui);
        this.web.setBackgroundColor(Ui.color(this.ui, R.color.bg));
        configureWeb();
        this.content.addView(this.web, 0, new FrameLayout.LayoutParams(-1, -1));
    }

    private void startSession() {
        final WebView webView = this.web;
        SessionManager.restore(this.cookies, new Runnable() { // from class: app.androidfarming.PopupService.10
            @Override // java.lang.Runnable
            public void run() {
                String homeUrl;
                if (PopupService.this.web != null && PopupService.this.web == webView) {
                    WebView webView2 = PopupService.this.web;
                    if (PopupService.this.startUrl != null) {
                        homeUrl = Links.forMode(PopupService.this.startUrl, PopupService.this.desktop);
                    } else {
                        homeUrl = PopupService.this.homeUrl();
                    }
                    webView2.loadUrl(homeUrl);
                }
            }
        });
    }

    private void configureWeb() {
        WebSettings settings = this.web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setSaveFormData(false);
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setMixedContentMode(1);
        settings.setSupportMultipleWindows(false);
        Compat.safeBrowsing(settings);
        String userAgentString = settings.getUserAgentString();
        this.mobileUa = userAgentString.replace("; wv", "").replace(" Version/4.0", "");
        Matcher matcher = Pattern.compile("Chrome/([0-9.]+)").matcher(userAgentString);
        this.desktopUa = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/" + (matcher.find() ? matcher.group(1) : "124.0.0.0") + " Safari/537.36";
        applyUserAgent();
        settings.setOffscreenPreRaster(false);
        boolean dataSaver = Prefs.dataSaver(this);
        settings.setLoadsImagesAutomatically(!dataSaver);
        settings.setBlockNetworkImage(dataSaver);
        this.web.setOverScrollMode(2);
        CookieManager cookieManager = CookieManager.getInstance();
        cookieManager.setAcceptCookie(true);
        cookieManager.setAcceptThirdPartyCookies(this.web, true);
        this.web.setWebViewClient(new WebViewClient() { // from class: app.androidfarming.PopupService.11
            @Override // android.webkit.WebViewClient
            public boolean shouldOverrideUrlLoading(WebView webView, String str) {
                return PopupService.this.handleUrl(str);
            }

            @Override // android.webkit.WebViewClient
            public void onPageFinished(WebView webView, String str) {
                PopupService.this.showUrl(str);
                PopupService.this.progress.setProgress(0);
                PopupService.this.loader.hide();
                long currentTimeMillis = System.currentTimeMillis();
                if (str != null && !str.startsWith("about:") && currentTimeMillis - PopupService.this.lastCapture > PopupService.SAVE_GAP_MS) {
                    PopupService.this.lastCapture = currentTimeMillis;
                    String capture = SessionManager.capture();
                    if (capture.length() > 0) {
                        PopupService.this.cookies = capture;
                        // keep the saved login fresh if this window refreshed it
                        if (Platform.FACEBOOK.loggedIn(capture) && PopupService.this.accountId != null) {
                            try {
                                Account stored = AccountStore.get(PopupService.this).find(PopupService.this.accountId);
                                if (stored != null && stored.signedIn() && !capture.equals(stored.cookies)
                                        && SessionManager.value(capture, "c_user") != null
                                        && SessionManager.value(capture, "c_user").equals(SessionManager.value(stored.cookies, "c_user"))) {
                                    AccountStore.get(PopupService.this).updateSession(PopupService.this.accountId, capture, null);
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                }
            }

            @Override // android.webkit.WebViewClient
            public void doUpdateVisitedHistory(WebView webView, String str, boolean z) {
                PopupService.this.showUrl(str);
            }

            @Override // android.webkit.WebViewClient
            public void onReceivedError(WebView webView, WebResourceRequest webResourceRequest, WebResourceError webResourceError) {
                if (webResourceRequest.isForMainFrame()) {
                    PopupService.this.progress.setProgress(0);
                    PopupService.this.loader.hide();
                }
            }

            @Override // android.webkit.WebViewClient
            public boolean onRenderProcessGone(WebView webView, RenderProcessGoneDetail renderProcessGoneDetail) {
                if (PopupService.this.web == webView) {
                    PopupService.this.handler.post(new Runnable() { // from class: app.androidfarming.PopupService.11.1
                        @Override // java.lang.Runnable
                        public void run() {
                            PopupService.this.rebuildWeb();
                        }
                    });
                }
                return true;
            }
        });
        this.web.setWebChromeClient(new WebChromeClient() { // from class: app.androidfarming.PopupService.12
            @Override // android.webkit.WebChromeClient
            public void onProgressChanged(WebView webView, int i) {
                ProgressLine progressLine = PopupService.this.progress;
                if (i >= 70) {
                    PopupService.this.loader.hide();
                }
                if (i >= 100) {
                    i = 0;
                }
                progressLine.setProgress(i);
            }

            @Override // android.webkit.WebChromeClient
            public boolean onShowFileChooser(WebView webView, ValueCallback<Uri[]> valueCallback, WebChromeClient.FileChooserParams fileChooserParams) {
                valueCallback.onReceiveValue(null);
                Ui.toast(PopupService.this.ui, R.string.popup_use_full);
                return true;
            }

            @Override // android.webkit.WebChromeClient
            public Bitmap getDefaultVideoPoster() {
                return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
            }
        });
        this.web.setDownloadListener(new DownloadListener() { // from class: app.androidfarming.PopupService.13
            @Override // android.webkit.DownloadListener
            public void onDownloadStart(String str, String str2, String str3, String str4, long j) {
                Ui.toast(PopupService.this.ui, R.string.popup_use_full);
            }
        });
    }

    private void applyUserAgent() {
        WebSettings settings = this.web.getSettings();
        settings.setUserAgentString(this.desktop ? this.desktopUa : this.mobileUa);
        settings.setUseWideViewPort(this.desktop);
        settings.setLoadWithOverviewMode(this.desktop);
    }

    public String homeUrl() {
        return this.desktop ? HOME_DESKTOP : HOME_MOBILE;
    }

    public void toggleDesktop() {
        if (this.web != null) {
            this.desktop = !this.desktop;
            AccountStore.get(this).setDesktop(this.accountId, this.desktop);
            if (this.desktopBtn != null) {
                this.desktopBtn.setImageTintList(ColorStateList.valueOf(Ui.color(this.ui, this.desktop ? R.color.primary_text : R.color.text)));
            }
            applyUserAgent();
            String url = this.web.getUrl();
            if (url != null && !url.startsWith("about:")) {
                this.web.loadUrl(Links.forMode(url, this.desktop));
            } else {
                this.web.loadUrl(homeUrl());
            }
        }
    }

    public void rebuildWeb() {
        if (this.web != null && this.content != null) {
            this.content.removeView(this.web);
            this.web.destroy();
            this.web = null;
            try {
                createWeb();
                startSession();
            } catch (Throwable th) {
                stopSelf();
            }
        }
    }

    public boolean handleUrl(String str) {
        Uri parse;
        String scheme;
        if (str == null || (scheme = (parse = Uri.parse(str)).getScheme()) == null) {
            return false;
        }
        String lowerCase = scheme.toLowerCase(Locale.US);
        if (lowerCase.equals("http") || lowerCase.equals("https")) {
            String lowerCase2 = parse.getHost() == null ? "" : parse.getHost().toLowerCase(Locale.US);
            if (lowerCase2.equals("l.facebook.com") || lowerCase2.equals("lm.facebook.com")) {
                String queryParameter = parse.getQueryParameter("u");
                if (queryParameter == null || !queryParameter.startsWith("http")) {
                    return false;
                }
                openExternal(queryParameter);
                return true;
            }
            if (isAppHost(lowerCase2)) {
                return false;
            }
            openExternal(str);
            return true;
        }
        if (lowerCase.equals("about") || lowerCase.equals("blob") || lowerCase.equals("data")) {
            return false;
        }
        if (!lowerCase.equals("tel") && !lowerCase.equals("mailto") && !lowerCase.equals("sms")) {
            return true;
        }
        openExternal(str);
        return true;
    }

    private static boolean isAppHost(String str) {
        for (String str2 : APP_HOSTS) {
            if (str.equals(str2) || str.endsWith("." + str2)) {
                return true;
            }
        }
        return false;
    }

    private void openExternal(String str) {
        try {
            Intent intent = new Intent("android.intent.action.VIEW", Uri.parse(str));
            intent.addCategory("android.intent.category.BROWSABLE");
            intent.addFlags(268435456);
            startActivity(intent);
        } catch (Exception e) {
            Ui.toast(this.ui, R.string.no_browser);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void updateStats() {
        int i = 0;
        if (this.titleView != null && this.runId != null) {
            try {
                RunStore.Run find = RunStore.find(this, this.runId);
                if (find != null) {
                    int max = Math.max(0, getSharedPreferences("target_run", 4).getInt("start_" + this.runId, 1));
                    Set<String> floatingOwners = Popups.floatingOwners(this);
                    for (String str : find.ids) {
                        i = (find.opened.contains(str) && floatingOwners.contains(str)) ? i + 1 : i;
                    }
                    this.titleView.setText("Start " + max + " - " + (Math.max(0, find.openedCount() - i) + max));
                }
            } catch (Throwable th) {
            }
        }
    }

    public void showUrl(String str) {
    }
}
