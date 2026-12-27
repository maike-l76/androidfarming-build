package app.androidfarming;

import android.animation.ValueAnimator;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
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
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.DownloadListener;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.graphics.Typeface;
import android.widget.TextView;
import app.androidfarming.RunStore;
import java.io.File;
import java.io.FileOutputStream;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/* loaded from: classes.dex */
public abstract class PopupService extends Service {
    private static final String[] APP_HOSTS = {"facebook.com", "fb.com", "fb.me", "fb.watch", "fbcdn.net", "fbsbx.com", "messenger.com", "facebook.net"};
    static final String EXTRA_COOKIES = "cookies";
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
    /** True while the window is minimised to the bubble. It stays so until the user taps the bubble. */
    private boolean minimized;
    private static final String MIN_PREFS = "float_minimized";

    /** Remembered per window slot, so a page change (the service restarts) keeps the window minimised. */
    static void setMinimizedFor(Context c, int slot, boolean on) {
        try {
            c.getSharedPreferences(MIN_PREFS, 0).edit().putBoolean("s" + slot, on).apply();
        } catch (Throwable ignored) {
            // not saved: the window opens at its normal size
        }
    }

    static boolean minimizedFor(Context c, int slot) {
        try {
            return c.getSharedPreferences(MIN_PREFS, 0).getBoolean("s" + slot, false);
        } catch (Throwable ignored) {
            return false;
        }
    }
    private FrameLayout content;
    /** A page whose window was closed is finished for its link: the run does not open it again. */
    private static void markFinished(final Context app, final String runId, final String accountId) {
        if (runId == null || accountId == null) {
            return;
        }
        BgWork.run(() -> {
            RunStore.Run run = RunStore.find(app, runId);
            if (run != null && run.linkId != null) {
                OpenedStore.add(app, run.linkId, java.util.Collections.singletonList(accountId));
            }
        });
    }

    /** Automatic retries of a page that failed on the network; reset once a page loads. */
    private int netRetries;
    /** True while the page has a text field focused: the window then stays focusable. */
    private boolean fieldEditing;
    private String cookies;
    private boolean desktop;
    private String desktopUa;
    private boolean hold;
    private long lastCapture;
    private ValueAnimator openAnim;
    private LoadingView loader;
    private String mobileUa;
    private ProgressLine progress;
    private String runId;
    private String startUrl;
    private TextView titleView;
    private Context ui;
    private WebView web;
    private WindowManager.LayoutParams winParams;
    private FrameLayout window;
    /** The full-screen layout of the window; the window scales it down into its grid cell. */
    private View stage;
    /** Zoom of the page in percent: the page width in this window relative to the full screen. */
    private View dim;
    /** This window's number on screen: 1, 2, 3 ... in the order the links run. */
    private int windowNum;
    /** The mouse pointer that shows the automatic clicks. */
    private ImageView pointer;
    /** The window's number on screen: 1 for the first window, 2 for the second, and so on. */
    private android.widget.TextView badge;
    /** The window's number, shown in its header in place of the account's initial. */
    private android.widget.TextView headerNumber;
    /** The header buttons; their size follows the window's width so they always fit. */
    private ImageButton closeButton;
    /** True once the Follow button was pressed and seen as Following in this window. */
    private boolean followDone;
    /** How many "Following" labels the last finished page showed (0 when none). */
    private int followSeen;
    /** True for a "Remove followers" window: it presses Unfollow instead of Follow. */
    private boolean unfollowMode;
    /** True when the user closed this window with its X button: the page then stays closed for its link. */
    private boolean closedByUser;
    /** True when the user has enlarged this window to the top half of the screen. */
    private boolean expanded;
    /** True once the user has dragged this window to its own size; the grid then keeps that size. */
    private boolean customSize;
    /** True once the user has dragged this window: its place is then kept when the windows are laid out again. */
    private boolean customPos;
    /** True when the page kept redirecting to itself: the page goes back to the queue, and the link is paused. */
    private boolean setAside;
    /** How many times a page may close without its Follow before it is set aside for good. */
    private static final int MAX_TRIES = 3;
    /** Place in the grid of windows that run side by side. */
    private int gridCols = 1;
    private int gridRows = 1;
    private int gridCell = 0;
    private boolean windowShown;
    private WindowManager wm;
    /** A window must not create WebView if Android rejected its isolated process data directory. */
    private boolean webViewProcessReady;
    private final Runnable statsTick = new Runnable() { // from class: app.androidfarming.PopupService.1
        @Override // java.lang.Runnable
        public void run() {
            // Only while the window is on screen: a hidden window has nothing to show.
            if (PopupService.this.windowShown) {
                PopupService.this.updateStats();
            }
            PopupService.this.handler.postDelayed(this, 15000L);
        }
    };
    private final Handler handler = new Handler(Looper.getMainLooper());
    private static final long REBUILD_WINDOW_MS = 60000L;
    /** Times of the last three renderer rebuilds; used to stop a page that keeps crashing. */
    private final long[] rebuildTimes = new long[3];
    private int rebuildNext;

    abstract int slot();

    @Override // android.app.Service, android.content.ContextWrapper
    protected void attachBaseContext(Context context) {
        super.attachBaseContext(LocaleHelper.wrap(context));
    }

    @Override // android.app.Service
    public void onCreate() {
        super.onCreate();
        this.webViewProcessReady = Compat.dataSuffix("pop" + slot());
        this.ui = new ContextThemeWrapper(this, R.style.AppTheme);
        this.wm = (WindowManager) getSystemService("window");
        Compat.warmDns();
    }

    @Override // android.app.Service
    public int onStartCommand(Intent intent, int i, int i2) {
        if (!this.webViewProcessReady) {
            CrashLog.trace(getApplicationContext(), "floating window stopped: isolated WebView process could not be configured");
            stopSelf(i2);
            return START_NOT_STICKY;
        }
        if (intent != null && intent.getBooleanExtra("relayout", false)) {
            readGrid(intent);
            this.windowNum = intent.getIntExtra("num", this.windowNum);
            updateStats();
            if (intent.getBooleanExtra("reset", false)) {
                // Shrink or enlarge from the panel: the window goes back to its grid place and size.
                this.expanded = false;
                this.customSize = false;
                this.customPos = false;
            }
            // A relayout only moves a window that is on screen; it never stops one that is still starting.
            if (this.window != null && !this.minimized) {
                centerWindow();
                applyWindowBounds();
            }
            return 2;
        }
        // A batch gate is needed only when a page is opened or restarted. A pure relayout
        // should not take the batch lock or schedule cross-process work again.
        final Context gateCtx = getApplicationContext();
        final int gateSlot = slot();
        final String gateLink = Prefs.slotLink(gateCtx, gateSlot);
        BgWork.run(() -> BatchGate.join(gateCtx, gateLink, gateSlot));
        readGrid(intent);
        String stringExtra = intent == null ? null : intent.getStringExtra(EXTRA_ID);
        if (stringExtra == null) {
            stopWith("L181");
        } else {
            String safe = Links.safe(intent.getStringExtra(EXTRA_URL));
            String incomingRun = intent.getStringExtra("run");
            // A window keeps the link it was opened for: a start for another link never loads into it.
            boolean otherLink = this.runId != null && incomingRun != null && !incomingRun.equals(this.runId);
            if (otherLink && stringExtra.equals(this.accountId) && this.web != null) {
                CrashLog.trace(getApplicationContext(), "link lock: slot " + slot() + " keeps its own link");
                return 2;
            }
            this.runId = incomingRun;
            boolean booleanExtra = intent.getBooleanExtra("hold", false);
            if (stringExtra.equals(this.accountId) && this.web != null) {
                // A minimised window is not brought back by another window's start or a relayout.
                if (!this.minimized) {
                    if (!booleanExtra) {
                        unhide();
                    }
                    showWindow();
                }
                updateStats();
                if (intent.getBooleanExtra("restart", false) && this.web != null) {
                    CrashLog.trace(getApplicationContext(), "restart: slot " + slot() + " loads its page again");
                    this.web.loadUrl(Links.forMode(this.startUrl != null ? this.startUrl : homeUrl(), this.desktop));
                }
                if (safe != null) {
                    this.web.loadUrl(Links.forMode(safe, this.desktop));
                }
            } else {
                closeViews();
                this.accountId = stringExtra;
                this.windowNum = intent.getIntExtra("num", 0);
                this.desktop = true; // always desktop: the mobile version is not offered
                this.unfollowMode = intent.getBooleanExtra("unfollow", false);
                this.startUrl = safe;
                this.accountName = intent.getStringExtra(EXTRA_NAME);
                if (this.accountName == null) {
                    this.accountName = "";
                }
                this.cookies = intent.getStringExtra(EXTRA_COOKIES);
                if (this.cookies == null) {
                    // A reveal from a preloaded window may not carry the login: read it from the saved account
                    Account stored = AccountStore.get(this).find(stringExtra);
                    if (stored != null) {
                        this.cookies = stored.cookies;
                    }
                }
                this.hold = booleanExtra;
                writeSlotFile();
                if (!build()) {
                    CrashLog.trace(getApplicationContext(), "window could not be built; closed");
                    stopWith("L222");
                } else {
                    this.handler.removeCallbacks(this.statsTick);
                    this.handler.post(this.statsTick);
                }
            }
        }
        return 2;
    }

    /** Closes this window and writes the reason in the trace, so a close is never silent. */
    private void stopWith(String reason) {
        CrashLog.trace(getApplicationContext(), "close: slot " + slot() + " reason " + reason);
        stopSelf();
    }

    @Override // android.app.Service
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override // android.app.Service
    public void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // Rotation or a screen-size change: this window resizes at once, and the grid is worked out again
        // for every window on screen (the grid depends on the screen's shape).
        if (this.window != null && !this.minimized) {
            centerWindow();
            applyWindowBounds();
        }
        final Context app = getApplicationContext();
        BgWork.run(() -> Popups.pump(app, 0));
    }

    public void onDestroy() {
        // statsTick re-posts itself every 15 seconds; cancel it before releasing this service.
        this.handler.removeCallbacks(this.statsTick);
        if (this.openAnim != null) {
            this.openAnim.cancel();
            this.openAnim = null;
        }
        final Context gateCtx = getApplicationContext();
        final int gateSlot = slot();
        final String gateLink = Prefs.slotLink(gateCtx, gateSlot);
        BgWork.run(() -> BatchGate.leave(gateCtx, gateLink, gateSlot));
        CrashLog.trace(getApplicationContext(), "closed: slot " + slot() + " account closed"
                + (this.followDone ? " follow-done" : this.closedByUser ? " closed-by-user" : " other"));
        removeStopCard();
        CrashLog.trace(getApplicationContext(), "closed: slot " + slot() + " followed=" + this.followDone + " setAside=" + this.setAside);
        // Only a page whose Follow was done counts as finished (and as started); a window that goes away
        // before that goes back to the queue, so the counts always match the real Follow clicks.
        if (this.followDone) {
            markFinished(getApplicationContext(), this.runId, this.accountId);
        } else if (this.runId != null && this.accountId != null) {
            final Context app = getApplicationContext();
            final String run = this.runId;
            final String account = this.accountId;
            final boolean loop = this.setAside;
            final boolean skipped = this.closedByUser;
            BgWork.run(() -> {
                // The page goes back into the queue, so no page is lost when a window closes early.
                RunStore.unclaim(app, run, account);
                RunStore.Run found = RunStore.find(app, run);
                if (found == null) {
                    return;
                }
                if (skipped) {
                    // Closed by the user before Follow: skipped for this link, and never counted as followed.
                    Prefs.addAside(app, found.linkId, account);
                    CrashLog.trace(app, "page skipped: closed by you before Follow");
                    return;
                }
                if (Prefs.isLinkHeld(app, found.linkId)) {
                    // Stopped or paused on purpose: the page waits in the queue and no try is used up.
                    CrashLog.trace(app, "page back in the queue: link stopped or paused");
                    return;
                }
                int tries = Prefs.bumpTry(app, found.linkId, account);
                if (tries >= MAX_TRIES) {
                    // Failed again and again: only now is the page set aside (and counted as skipped).
                    Prefs.addAside(app, found.linkId, account);
                    // A real, repeated problem: flag it so the operator notices, instead of it
                    // quietly dropping out of the queue unseen.
                    AccountStore.get(app).setFlagged(account, true);
                    CrashLog.trace(app, "page set aside and flagged after " + tries + " tries");
                } else {
                    CrashLog.trace(app, "page back in the queue (try " + tries + " of " + MAX_TRIES + ")");
                }
                int streak = Prefs.asideStreak(app, found.linkId) + 1;
                Prefs.setAsideStreak(app, found.linkId, streak);
                if (streak >= 5) {
                    // Pages keep failing in a row: stop the link, do not open every page one by one.
                    Prefs.setLinkHeld(app, found.linkId, true);
                    CrashLog.trace(app, "link paused: 5 pages in a row closed without Follow; check the accounts' login, then Restart");
                } else {
                    CrashLog.trace(app, "page back in the queue: closed without Follow (" + streak + " in a row, loop=" + loop + ")");
                }
            });
        }
        // Keep the login before the popup's cookies are wiped below.
        final String savedId = this.accountId;
        String captured = null;
        if (savedId != null && this.web != null) {
            try {
                captured = SessionManager.captureFrom(ProfileWebs.jarFor(savedId), Platform.FACEBOOK);
            } catch (Throwable ignored) {
            }
            try {
                // Remember the page on screen, so a Restart continues from the same place.
                Prefs.setResumeUrl(this, savedId, this.web.getUrl());
            } catch (Throwable ignored) {
            }
        }
        closeViews();
        // Cookies are shared by every open window: only clear them when this is the last window.
        java.util.Set<String> others = Popups.floatingOwners(this);
        if (savedId != null) {
            others.remove(savedId);
        }
        if (others.isEmpty() && BrowserActivity.openTabs == 0) {
            try {
                SessionManager.restore(null, null);
            } catch (Throwable th) {
            }
        }
        saveLogin(savedId, captured);
        final File slotFile = Popups.slotFile(this, slot());
        // Queued on the same background thread as the slot file write, so the order is kept.
        BgWork.run(() -> slotFile.delete());
        final Context app = getApplicationContext();
        final int mySlot = slot();
        // The next window opens at once when this one closes: the start gap does not hold it back.
        Prefs.clearGateAll(app);
        BgWork.run(() -> Popups.pump(app, mySlot));
        // A second queue check a moment later: a queue waiting on the start gap is never left stuck.
        this.handler.postDelayed(() -> BgWork.run(() -> Popups.pump(app, 0)), 2000L);
        Prefs.clearGate(this, this.accountId);
        final int leavingSlot = slot();
        BgWork.run(() -> Popups.advance(app, leavingSlot));
        super.onDestroy();
    }

    /** Writes this slot's owner to a temp file and renames it, so a reader never sees a partial file. */
    private void writeSlotFile() {
        final File target = Popups.slotFile(this, slot());
        final String id = this.accountId;
        if (id == null) {
            return;
        }
        BgWork.run(() -> {
            File tmp = new File(target.getPath() + ".tmp");
            try {
                FileOutputStream out = new FileOutputStream(tmp);
                try {
                    out.write(id.getBytes("UTF-8"));
                    out.getFD().sync();
                } finally {
                    out.close();
                }
                if (!tmp.renameTo(target)) {
                    tmp.delete();
                }
            } catch (Exception e) {
                tmp.delete();
            }
        });
    }

    private boolean build() {
        try {
            this.minimized = minimizedFor(getApplicationContext(), slot());
            buildWindow();
            buildBubble();
            createWeb();
            if (!showWindow()) {
                return false;
            }
            startSession();
            return true;
        } catch (Throwable th) {
            CrashLog.record("Page window could not open", th);
            Ui.toast(this.ui, R.string.window_open_failed);
            return false;
        }
    }

    public DisplayMetrics screen() {
        return getResources().getDisplayMetrics();
    }

    private int overlayType() {
        return 2038;
    }

    /** The Stop confirmation card. It is an overlay window like the floating windows, added last, so it shows above them. */
    private View stopCard;

    private void showStopConfirm(final String linkId) {
        if (this.stopCard != null || this.wm == null) {
            return;
        }
        final Context app = getApplicationContext();
        LinearLayout card = new LinearLayout(this.ui);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.card(this.ui, 22.0f));
        int pad = Ui.dp(this.ui, 22.0f);
        card.setPadding(pad, pad, pad, pad);
        card.addView(Ui.text(this.ui, "Stop all floating?", 19.0f, R.color.text, true));
        TextView message = Ui.text(this.ui, "Every open floating window will close and no new one will open. "
                + "Pages already opened are remembered; you can restart a link later from History.", 14.0f, R.color.muted, false);
        LinearLayout.LayoutParams msgLp = new LinearLayout.LayoutParams(-1, -2);
        msgLp.topMargin = Ui.dp(this.ui, 10.0f);
        card.addView(message, msgLp);

        LinearLayout row = new LinearLayout(this.ui);
        row.setOrientation(LinearLayout.HORIZONTAL);
        TextView cancel = Ui.tonalButton(this.ui, "Cancel");
        TextView stop = Ui.primaryButton(this.ui, "Stop all", R.color.primary);
        cancel.setOnClickListener(v -> removeStopCard());
        stop.setOnClickListener(v -> {
            removeStopCard();
            // Stop closes every floating window and holds every link; the work runs off the UI thread.
            BgWork.runNow(() -> Popups.stopAll(app));
        });
        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(0, -2, 1.0f);
        row.addView(cancel, cancelLp);
        LinearLayout.LayoutParams stopLp = new LinearLayout.LayoutParams(0, -2, 1.0f);
        stopLp.leftMargin = Ui.dp(this.ui, 10.0f);
        row.addView(stop, stopLp);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
        rowLp.topMargin = Ui.dp(this.ui, 20.0f);
        card.addView(row, rowLp);

        int margin = Ui.dp(this.ui, 16.0f);
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                screen().widthPixels - 2 * margin, -2, overlayType(), 256 | 2, -3);
        params.gravity = 17;
        params.dimAmount = 0.6f;
        try {
            this.wm.addView(card, params);
            this.stopCard = card;
        } catch (RuntimeException e) {
            // The overlay could not be added: nothing is closed, the user can try Stop again.
            this.stopCard = null;
        }
    }

    private void removeStopCard() {
        if (this.stopCard == null || this.wm == null) {
            return;
        }
        try {
            this.wm.removeView(this.stopCard);
        } catch (RuntimeException ignored) {
            // already gone
        }
        this.stopCard = null;
    }

    private void buildWindow() {
        this.window = new FrameLayout(this.ui);
        this.window.setBackground(Ui.card(this.ui, 0.0f));
        // The page is laid out at full screen size and scaled down into the grid cell,
        // so the window must not clip its content to the (smaller) cell before scaling.
        this.window.setClipChildren(false);
        this.window.setClipToPadding(false);
        LinearLayout column = new LinearLayout(this.ui);
        this.stage = column;
        column.setOrientation(1);
        LinearLayout linearLayout = new LinearLayout(this.ui);
        linearLayout.setOrientation(0);
        linearLayout.setGravity(16);
        linearLayout.setBackgroundColor(Ui.color(this.ui, R.color.surface));
        linearLayout.setPadding(Ui.dp(this.ui, 10.0f), 0, Ui.dp(this.ui, 2.0f), 0);
        this.headerNumber = new android.widget.TextView(this.ui);
        this.headerNumber.setText(String.valueOf(this.windowNum > 0 ? this.windowNum : this.gridCell + 1));
        this.headerNumber.setTextColor(android.graphics.Color.WHITE);
        this.headerNumber.setTextSize(12.0f);
        this.headerNumber.setTypeface(null, android.graphics.Typeface.BOLD);
        this.headerNumber.setGravity(Gravity.CENTER);
        this.headerNumber.setBackground(Ui.shape(Ui.color(this.ui, R.color.primary), Ui.dp(this.ui, 13.0f)));
        linearLayout.addView(this.headerNumber, new LinearLayout.LayoutParams(Ui.dp(this.ui, 26.0f), Ui.dp(this.ui, 26.0f)));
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
        ImageButton flagButton = barButton(R.drawable.ic_flag, R.string.flag_page, R.color.text);
        flagButton.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.PopupService.flag
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                PopupService.this.flagCurrentPage();
            }
        });
        linearLayout.addView(flagButton);
        ImageButton stopButton = barButton(R.drawable.ic_stop, R.string.float_stop, R.color.text);
        stopButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                // Stop closes every floating window and blocks new ones, after a confirmation.
                Haptics.heavy(view);
                final Context app = PopupService.this.getApplicationContext();
                final String id = PopupService.this.accountId;
                final String linkId = Popups.linkOf(app, id);
                PopupService.this.showStopConfirm(linkId);
            }
        });
        linearLayout.addView(stopButton);
        ImageButton expandButton = barButton(R.drawable.ic_resize, R.string.expand, R.color.text);
        expandButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                PopupService.this.toggleExpand();
            }
        });
        linearLayout.addView(expandButton);
        ImageButton barButton3 = barButton(R.drawable.ic_minimize, R.string.minimize, R.color.text);
        barButton3.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.PopupService.5
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                PopupService.this.minimize();
            }
        });
        linearLayout.addView(barButton3);
        ImageButton barButton4 = barButton(R.drawable.ic_close, R.string.close, R.color.text);
        this.closeButton = barButton4;
        barButton4.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.PopupService.6
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                Haptics.heavy(view);
                // The user closed this page: it stays closed for its link instead of coming back from the queue.
                PopupService.this.closedByUser = true;
                PopupService.setMinimizedFor(PopupService.this.getApplicationContext(), PopupService.this.slot(), false);
                PopupService.this.stopWith("L522");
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
                        PopupService.this.bringToFront();
                        this.startX = PopupService.this.winParams.x;
                        this.startY = PopupService.this.winParams.y;
                        return true;
                    case 1:
                    default:
                        return true;
                    case 2:
                        PopupService.this.customPos = true;
                        PopupService.this.moveTo(PopupService.this.window, PopupService.this.winParams, this.startX + ((int) (motionEvent.getRawX() - this.downX)), this.startY + ((int) (motionEvent.getRawY() - this.downY)));
                        return true;
                }
            }
        });
        column.addView(linearLayout, new LinearLayout.LayoutParams(-1, Ui.dp(this.ui, 44.0f)));
        column.addView(Ui.divider(this.ui));
        this.content = new FrameLayout(this.ui);
        this.progress = new ProgressLine(this.ui);
        this.content.addView(this.progress, new FrameLayout.LayoutParams(-1, Ui.dp(this.ui, 3.0f)));
        this.loader = null; // Page progress is shown by ProgressLine; no blocking Connecting overlay.
        column.addView(this.content, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        this.window.addView(column, new FrameLayout.LayoutParams(-1, -1));
        this.pointer = pointerView();
        this.window.addView(this.pointer, new FrameLayout.LayoutParams(Ui.dp(this.ui, 30.0f), Ui.dp(this.ui, 30.0f)));
        // The window's number (1, 2, 3 ...) in its top-left corner, so each window can be told apart.
        this.badge = new android.widget.TextView(this.ui);
        this.badge.setTextColor(android.graphics.Color.WHITE);
        this.badge.setTextSize(12.0f);
        this.badge.setTypeface(null, android.graphics.Typeface.BOLD);
        this.badge.setGravity(android.view.Gravity.CENTER);
        this.badge.setClickable(true);
        this.badge.setFocusable(true);
        this.badge.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                PopupService.this.toggleExpand();
            }
        });
        this.badge.setBackground(Ui.shape(Ui.color(this.ui, R.color.primary), Ui.dp(this.ui, 13.0f)));
        FrameLayout.LayoutParams badgeLp = new FrameLayout.LayoutParams(Ui.dp(this.ui, 26.0f), Ui.dp(this.ui, 26.0f));
        badgeLp.gravity = android.view.Gravity.TOP | android.view.Gravity.START;
        badgeLp.leftMargin = Ui.dp(this.ui, 6.0f);
        badgeLp.topMargin = Ui.dp(this.ui, 6.0f);
        // The number is shown in the header; the separate corner badge is not added.
        updateBadge();
        // Drag this corner to make the window bigger or smaller.
        ImageView grip = new ImageView(this.ui);
        grip.setImageResource(R.drawable.ic_resize);
        grip.setColorFilter(Ui.color(this.ui, R.color.text));
        grip.setBackground(Ui.shape(Ui.color(this.ui, R.color.chip), Ui.dp(this.ui, 10.0f)));
        int gripPad = Ui.dp(this.ui, 5.0f);
        grip.setPadding(gripPad, gripPad, gripPad, gripPad);
        grip.setOnTouchListener(new View.OnTouchListener() {
            private float downX;
            private float downY;
            private int startW;
            private int startH;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (PopupService.this.winParams == null) {
                    return true;
                }
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        this.downX = e.getRawX();
                        this.downY = e.getRawY();
                        this.startW = PopupService.this.winParams.width;
                        this.startH = PopupService.this.winParams.height;
                        break;
                    case MotionEvent.ACTION_MOVE:
                        PopupService.this.resizeTo(
                                this.startW + (int) (e.getRawX() - this.downX),
                                this.startH + (int) (e.getRawY() - this.downY));
                        break;
                    default:
                        break;
                }
                return true;
            }
        });
        this.window.addView(grip, new FrameLayout.LayoutParams(Ui.dp(this.ui, 30.0f), Ui.dp(this.ui, 30.0f), Gravity.BOTTOM | Gravity.END));
        int slot = slot() - 1;
        // Always full screen: the window covers the whole usable screen, like a phone screen.
        DisplayMetrics fullScreen = screen();
        int fullH = Math.max(minHeight(), fullScreen.heightPixels - systemBar("status_bar_height") - systemBar("navigation_bar_height"));
        // NOT_FOCUSABLE by default: the window never takes the keyboard away from the phone.
        // It becomes focusable only while a text field on the page is being edited (see FieldBridge).
        this.winParams = new WindowManager.LayoutParams(fullScreen.widthPixels, fullH, overlayType(), 16777248 | 8, -3);
        this.winParams.gravity = 8388659;
        this.winParams.softInputMode = 32;
        centerWindow();
    }

    /** Where this window sits in the grid of windows (one full screen when it is the only one). */
    private void readGrid(Intent intent) {
        if (intent == null || !intent.hasExtra("cols")) {
            return;
        }
        this.gridCols = Math.max(1, intent.getIntExtra("cols", 1));
        this.gridRows = Math.max(1, intent.getIntExtra("rows", 1));
        this.gridCell = Math.max(0, intent.getIntExtra("cell", 0));
        this.hasArea = intent.hasExtra("ax");
        this.areaX = intent.getIntExtra("ax", 0);
        this.areaY = intent.getIntExtra("ay", 0);
        this.areaW = intent.getIntExtra("aw", 0);
        this.areaH = intent.getIntExtra("ah", 0);
    }

    /** True when the windows sit inside the centre card of the group frame. */
    private boolean hasArea;
    private int areaX;
    private int areaY;
    private int areaW;
    private int areaH;

    /** Pushes the grid position to the window that is already on screen. */
    private void applyWindowBounds() {
        try {
            if (this.wm != null && this.window != null && this.winParams != null) {
                this.wm.updateViewLayout(this.window, this.winParams);
            }
        } catch (Throwable ignored) {
            // the window may be minimised to the bubble right now
        }
    }

    /** Facebook can send a page to itself again and again (the _rdc counter keeps rising). After a few rounds the page is set aside. */
    private boolean redirectLoop(String url) {
        if (url == null) {
            return false;
        }
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("_rdc=(\\d+)").matcher(url);
        if (!m.find()) {
            return false;
        }
        int round;
        try {
            round = Integer.parseInt(m.group(1));
        } catch (NumberFormatException e) {
            return false;
        }
        if (round < 3) {
            return false;
        }
        CrashLog.trace(getApplicationContext(), "redirect loop after " + round + " redirects: window stays open");
        this.setAside = true;
        if (this.web != null) {
            this.web.stopLoading();
        }
        if (this.loader != null) {
            this.loader.hide();
        }
        // The window stays on screen for the user to check; it is closed only by the user's Close.
        android.widget.Toast.makeText(getApplicationContext(),
                "Facebook keeps redirecting this page. Check it, then press Close.", android.widget.Toast.LENGTH_LONG).show();
        return true;
    }

    /**
     * Touching a window brings it above the others. It stays in its place in the grid.
     */
    private void bringToFront() {
        if (this.minimized || this.window == null || this.wm == null || this.winParams == null) {
            return;
        }
        Context app = getApplicationContext();
        if (Prefs.frontSlot(app) == slot()) {
            return;
        }
        Prefs.setFrontSlot(app, slot());
        raiseWindow();
    }

    /** Re-adds the window so it is drawn above every other window (and above the dim layer while enlarged). */
    private void raiseWindow() {
        if (this.minimized || !this.windowShown) {
            return;
        }
        try {
            this.wm.removeView(this.window);
            this.wm.addView(this.window, this.winParams);
        } catch (Throwable ignored) {
            // the window may be minimised right now
        }
        // The control panel always stays above the windows.
        Popups.ensurePanel(getApplicationContext());
    }

    /**
     * Places the window. In the grid, windows are phone-sized cards, several side by side, in rows that
     * scroll. Enlarged, the window fills most of the screen above a dim layer.
     */
    private void centerWindow() {
        if (this.winParams == null) {
            return;
        }
        final int keptX = this.winParams.x;
        final int keptY = this.winParams.y;
        DisplayMetrics s = screen();
        int top = systemBar("status_bar_height");
        int bottom = systemBar("navigation_bar_height");
        int fullW = s.widthPixels;
        int fullH = Math.max(minHeight(), s.heightPixels - top - bottom);
        int gap = Ui.dp(this.ui, 6.0f);
        int cols = Math.max(1, this.gridCols);
        int rows = Math.max(1, this.gridRows);
        int cell = Math.max(0, this.gridCell);
        // Inside the centre card of the group frame, when it is on.
        int baseX = 0;
        int baseY = top;
        int areaW = fullW;
        int areaH = fullH;
        if (this.hasArea && !this.expanded && !this.customSize) {
            baseX = this.areaX;
            baseY = this.areaY;
            areaW = this.areaW;
            areaH = this.areaH;
            fullW = areaW;
            fullH = areaH;
        }
        // Grid: every window is a real, full-size window that fills its cell (stacked one below another, no
        // shrinking or empty space). Enlarged or resized windows keep their own scaled size.
        int w;
        int h;
        if (this.expanded) {
            w = Math.round(fullW * 0.96f);
            h = Math.round(fullH * 0.96f);
        } else if (this.customSize) {
            float scale = this.winParams.width / (float) fullW;
            w = Math.round(fullW * scale);
            h = Math.round(fullH * scale);
        } else {
            w = Math.max(1, Math.round((fullW - gap * (cols + 1)) / (float) cols));
            h = Math.max(1, Math.round((fullH - gap * (rows + 1)) / (float) rows));
        }
        this.winParams.width = w;
        this.winParams.height = h;
        if (this.expanded) {
            this.winParams.x = baseX + (fullW - w) / 2;
            this.winParams.y = baseY + (fullH - h) / 2;
        } else if (this.customPos) {
            // Dragged by the user: keep the place inside the usable group area, not just inside
            // the whole display. This prevents a relayout from leaving a window half outside its card.
            this.winParams.x = Math.max(baseX, Math.min(keptX, baseX + fullW - w));
            this.winParams.y = Math.max(baseY, Math.min(keptY, baseY + fullH - h));
        } else {
            int row = cell / cols;
            int col = cell % cols;
            int gridW = cols * w + (cols - 1) * gap;
            int offX = Math.max(0, (fullW - gridW) / 2);
            // Windows start at the top of the area and fill it row by row, never from the middle.
            this.winParams.x = baseX + offX + col * (w + gap);
            this.winParams.y = baseY + row * (h + gap);
        }
        updateBadge();
        applyScale();
    }

    /** The window shows its order number; its grid cell only when no order number is known. */
    private void updateBadge() {
        String label = String.valueOf(this.windowNum > 0 ? this.windowNum : this.gridCell + 1);
        if (this.badge != null) {
            this.badge.setText(label);
        }
        if (this.headerNumber != null) {
            this.headerNumber.setText(label);
            // Longer order numbers get a smaller type so they stay inside the round badge.
            this.headerNumber.setTextSize(label.length() <= 2 ? 12.0f : label.length() == 3 ? 10.0f : 8.0f);
        }
    }

    /**
     * The whole window is laid out at the phone screen's size and then scaled down (or up) to the window's size.
     * The page itself is never reloaded when the size changes, and taps land exactly where the page shows them.
     */
    private void applyScale() {
        if (this.winParams == null || this.stage == null) {
            return;
        }
        if (!this.expanded && !this.customSize) {
            // Grid window: the page is laid out at the window's real size, so it reads normally (no shrinking).
            this.stage.setLayoutParams(new FrameLayout.LayoutParams(this.winParams.width, this.winParams.height));
            this.stage.setPivotX(0.0f);
            this.stage.setPivotY(0.0f);
            this.stage.setScaleX(1.0f);
            this.stage.setScaleY(1.0f);
            return;
        }
        DisplayMetrics s = screen();
        int top = systemBar("status_bar_height");
        int bottom = systemBar("navigation_bar_height");
        int fullW = s.widthPixels;
        int fullH = Math.max(minHeight(), s.heightPixels - top - bottom);
        float k = this.winParams.width / (float) fullW;
        this.stage.setLayoutParams(new FrameLayout.LayoutParams(fullW, fullH));
        this.stage.setPivotX(0.0f);
        this.stage.setPivotY(0.0f);
        this.stage.setScaleX(k);
        this.stage.setScaleY(k);
    }

    /** Sets the window's size from the grip, within the screen and a readable minimum. */
    private void resizeTo(int width, int height) {
        if (this.winParams == null) {
            return;
        }
        DisplayMetrics s = screen();
        int minW = Ui.dp(this.ui, 120.0f);
        int w = Math.max(minW, Math.min(width, s.widthPixels - this.winParams.x));
        this.winParams.width = w;
        this.winParams.height = Math.round(Math.max(minHeight(), s.heightPixels) * (w / (float) s.widthPixels));
        this.customSize = true;
        applyScale();
        applyWindowBounds();
    }

    /** Tapping the window's number enlarges it; tapping anywhere outside it (the dim layer) puts it back in its place. */
    private void toggleExpand() {
        this.expanded = !this.expanded;
        if (!this.expanded) {
            this.customSize = false;
            this.customPos = false;
        }
        centerWindow();
        if (this.wm == null || this.window == null) {
            return;
        }
        if (this.expanded) {
            showDimLayer();
        } else {
            hideDimLayer();
        }
        raiseWindow();
    }

    private void showDimLayer() {
        if (this.dim != null) {
            return;
        }
        View v = new View(this.ui);
        v.setBackgroundColor(0x99000000);
        v.setOnClickListener(view -> toggleExpand());
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(-1, -1, overlayType(), 776, -3);
        lp.gravity = 8388659;
        try {
            this.wm.addView(v, lp);
            this.dim = v;
        } catch (Throwable ignored) {
            // the dim layer is optional; the window still enlarges
        }
    }

    private void hideDimLayer() {
        if (this.dim == null) {
            return;
        }
        try {
            this.wm.removeView(this.dim);
        } catch (Throwable ignored) {
            // already gone
        }
        this.dim = null;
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
                            PopupService.this.restoreFromBubble();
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

    /** Copies this page's id to the clipboard and marks the page, so it can be found and fixed later. */
    private void flagCurrentPage() {
        Account account = this.accountId == null ? null : AccountStore.get(this).find(this.accountId);
        if (account == null || !account.isPage() || account.pageId.equals(account.userId)) {
            android.widget.Toast.makeText(this, R.string.flag_need_saved, 1).show();
            return;
        }
        AccountStore.get(this).setFlagged(account.id, true);
        android.content.ClipboardManager clipboard = (android.content.ClipboardManager) getSystemService("clipboard");
        if (clipboard != null) {
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Page ID", account.pageId));
        }
        android.widget.Toast.makeText(this, getString(R.string.page_id_copied, account.pageId), 1).show();
    }

    private ImageButton barButton(int i, int i2, int i3) {
        ImageButton iconButton = Ui.iconButton(this.ui, i, i2, i3);
        int dp = Ui.dp(this.ui, 5.0f);
        iconButton.setPadding(dp, dp, dp, dp);
        // Compact, even buttons that always fit inside the header, so none of them is pushed out of view.
        iconButton.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this.ui, 28.0f), Ui.dp(this.ui, 28.0f)));
        return iconButton;
    }

    public int minHeight() {
        return Ui.dp(this.ui, 200.0f);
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

    /** The user tapped the bubble: the window opens again at its own place. */
    public void restoreFromBubble() {
        this.minimized = false;
        setMinimizedFor(getApplicationContext(), slot(), false);
        if (this.window != null && this.winParams != null) {
            centerWindow();
        }
        showWindow();
    }

    public boolean showWindow() {
        if (this.minimized) {
            showBubbleOnly();
            return true;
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
                    // A hidden (held) window must never take keyboard focus: NOT_FOCUSABLE | NOT_TOUCHABLE.
                    this.winParams.flags |= 24;
                    if (this.web != null) {
                        this.web.onPause();
                    }
                }
                if (animate) {
                    // Start on the floating button and grow out of it to the window's own place.
                    this.winParams.x = this.bubbleParams.x;
                    this.winParams.y = this.bubbleParams.y;
                    this.winParams.width = this.bubbleParams.width;
                    this.winParams.height = this.bubbleParams.height;
                    this.winParams.alpha = 0.0f;
                }
                this.wm.addView(this.window, this.winParams);
                this.windowShown = true;
                Popups.ensurePanel(getApplicationContext());
                if (animate) {
                    animateOpen(toX, toY, toW, toH);
                }
            } catch (Throwable th) {
                Ui.toast(this.ui, R.string.popup_need_permission);
                return false;
            }
        }
        // The bubble goes away only once the window is really on screen.
        if (this.windowShown && this.bubbleShown) {
            try {
                this.wm.removeView(this.bubble);
            } catch (Exception e) {
            }
            this.bubbleShown = false;
        }
        return true;
    }

    /** Shows the window at its final place and size at once. No growing animation, so it is ready sooner. */
    private void animateOpen(final int toX, final int toY, final int toW, final int toH) {
        if (this.openAnim != null) {
            this.openAnim.cancel();
            this.openAnim = null;
        }
        this.winParams.x = toX;
        this.winParams.y = toY;
        this.winParams.width = toW;
        this.winParams.height = toH;
        this.winParams.alpha = 1.0f;
        if (this.windowShown && this.window != null) {
            try {
                this.wm.updateViewLayout(this.window, this.winParams);
            } catch (Throwable ignored) {
            }
        }
    }

    private void unhide() {
        if (this.web != null) {
            this.web.onResume();
        }
        if (this.hold) {
            this.hold = false;
            if (this.winParams != null) {
                this.winParams.alpha = 1.0f;
                // Visible again: clear NOT_TOUCHABLE. The window stays NOT_FOCUSABLE until a text field is edited.
                this.winParams.flags &= -17;
                this.winParams.flags |= 8;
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
        this.minimized = true;
        setMinimizedFor(getApplicationContext(), slot(), true);
        if (this.openAnim != null) {
            this.openAnim.cancel();
        }
        // Minimised means small: an enlarged window goes back to its grid size and the dim layer is removed.
        this.expanded = false;
        this.customSize = false;
        hideDimLayer();
        if (this.web != null) {
            this.web.onPause();
        }
        if (this.windowShown) {
            try {
                this.wm.removeView(this.window);
            } catch (Exception e) {
            }
            this.windowShown = false;
        }
        showBubbleOnly();
    }

    /** Shows only the bubble (the window stays minimised). */
    private void showBubbleOnly() {
        if (!this.bubbleShown && this.bubble != null) {
            try {
                this.wm.addView(this.bubble, this.bubbleParams);
                this.bubbleShown = true;
            } catch (Throwable th) {
                stopWith("L1073");
            }
        }
    }

    private void closeViews() {
        this.handler.removeCallbacks(this.statsTick);
        if (this.openAnim != null) {
            this.openAnim.cancel();
        }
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

    /** Keeps the window focusable only while the page is editing a text field, so the keyboard works. */
    private void setFocusable(boolean on) {
        if (this.winParams == null) {
            return;
        }
        if (on) {
            this.winParams.flags &= ~8;
        } else {
            this.winParams.flags |= 8;
        }
        if (this.windowShown && this.window != null && this.wm != null) {
            try {
                this.wm.updateViewLayout(this.window, this.winParams);
            } catch (Throwable ignored) {
            }
        }
    }

    /** Sends a finger tap to the page. The window is made focusable for the moment, because a page ignores touches while its window has no focus. */
    private void touchPage(final float x, final float y) {
        final WebView w = this.web;
        if (w == null || this.winParams == null) {
            return;
        }
        setFocusable(true);
        w.requestFocus();
        this.handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                WebView current = PopupService.this.web;
                if (current == null) {
                    return;
                }
                float scale = current.getScale();
                float px = x * scale;
                float py = y * scale;
                long now = android.os.SystemClock.uptimeMillis();
                MotionEvent down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, px, py, 0);
                MotionEvent up = MotionEvent.obtain(now, now + 90L, MotionEvent.ACTION_UP, px, py, 0);
                current.dispatchTouchEvent(down);
                current.dispatchTouchEvent(up);
                down.recycle();
                up.recycle();
            }
        }, 250L);
        this.handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!PopupService.this.fieldEditing) {
                    PopupService.this.setFocusable(false);
                }
            }
        }, 1000L);
    }

    /** Receives "a text field got focus / lost focus" from the page's script. */
    /**
     * The JS bridge is only answered while the window shows a Facebook page over https. A page the window was
     * sent to from elsewhere cannot fake a finished action or send taps through it.
     */
    private boolean onTrustedPage() {
        try {
            String url = this.web == null ? null : this.web.getUrl();
            if (url == null) {
                return false;
            }
            android.net.Uri uri = android.net.Uri.parse(url);
            String host = uri.getHost();
            return "https".equals(uri.getScheme()) && host != null
                    && (host.equals("facebook.com") || host.endsWith(".facebook.com"));
        } catch (Throwable t) {
            return false;
        }
    }

    private final class FieldBridge {
        /** True when this window may press Follow: its batch has loaded (or the wait ran out). */
        @JavascriptInterface
        public boolean gate() {
            Context app = PopupService.this.getApplicationContext();
            return BatchGate.isOpen(app, Prefs.slotLink(app, PopupService.this.slot()), PopupService.this.slot());
        }

        /** A finished action was seen on the page: the window closes by itself. */
        /** The page asks for a real tap at these page coordinates (CSS pixels): sent as a touch, like a finger. */
        @JavascriptInterface
        public void tap(final float x, final float y) {
            PopupService.this.handler.post(new Runnable() {
                @Override
                public void run() {
                    if (!PopupService.this.onTrustedPage()) {
                        return;
                    }
                    PopupService.this.touchPage(x, y);
                }
            });
        }

        @JavascriptInterface
        public void done(final String what) {
            PopupService.this.handler.post(new Runnable() {
                @Override
                public void run() {
                    final Context app = PopupService.this.getApplicationContext();
                    if (!PopupService.this.onTrustedPage()) {
                        CrashLog.trace(app, "page result ignored: not a Facebook page, slot " + PopupService.this.slot());
                        return;
                    }
                    if ("suspended".equals(what)) {
                        // Facebook suspended this page: flag it at once, so it is seen and not run again unnoticed.
                        Account suspended = PopupService.this.accountId == null ? null
                                : AccountStore.get(app).find(PopupService.this.accountId);
                        if (suspended != null && suspended.isPage()) {
                            AccountStore.get(app).setFlagged(suspended.id, true);
                        }
                        CrashLog.trace(app, "page suspended by Facebook: flagged, slot " + PopupService.this.slot());
                        android.widget.Toast.makeText(app, "Facebook suspended this page. It is flagged.",
                                android.widget.Toast.LENGTH_LONG).show();
                        return;
                    }
                    if ("checkpoint".equals(what) && PopupService.this.accountId != null) {
                        AccountStore.get(app).setLocked(PopupService.this.accountId, true);
                    }
                    // A Follow window finishes only when Following is seen; an unfollow window only on a finished Unfollow.
                    boolean ok = "follow".equals(what)
                            || (PopupService.this.unfollowMode
                                && ("unfollowed".equals(what) || "not-following".equals(what)));
                    CrashLog.trace(app, "page result: slot " + PopupService.this.slot() + " " + what + (ok ? "" : " (window stays open)"));
                    if (!ok) {
                        // Not finished: the window stays on screen until the user checks it and presses Close.
                        // Nothing is counted as opened.
                        android.widget.Toast.makeText(app,
                                "This page could not be finished (" + what + "). Check it, then press Close.",
                                android.widget.Toast.LENGTH_LONG).show();
                        return;
                    }
                    PopupService.this.followDone = true;
                    final String runId = PopupService.this.runId;
                    final String account = PopupService.this.accountId;
                    if (runId != null && account != null) {
                        BgWork.run(() -> {
                            RunStore.Run found = RunStore.find(app, runId);
                            if (found != null) {
                                Prefs.setAsideStreak(app, found.linkId, 0);
                            }
                        });
                    }
                    Prefs.clearGate(PopupService.this, PopupService.this.accountId);
                    final int leavingSlot = PopupService.this.slot();
                    BgWork.run(() -> Popups.advance(app, leavingSlot));
                    PopupService.this.closeWithPointer();
                }
            });
        }

        @JavascriptInterface
        public void pointer(final float x, final float y) {
            PopupService.this.handler.post(() -> {
                PopupService service = PopupService.this;
                if (service.web == null) {
                    return;
                }
                int[] at = new int[2];
                service.web.getLocationInWindow(at);
                float k = service.web.getScale();
                service.glide(at[0] + x * k, at[1] + y * k, null);
            });
        }

        @JavascriptInterface
        public void clickPointer() {
            PopupService.this.handler.post(() -> PopupService.this.pulse());
        }

        /** How many "Following" labels the page shows: traced and shown in the window title. */
        @JavascriptInterface
        public void count(final int n) {
            PopupService.this.handler.post(new Runnable() {
                @Override
                public void run() {
                    PopupService.this.followSeen = n;
                    CrashLog.trace(PopupService.this.getApplicationContext(),
                            "following seen: " + n + ", slot " + PopupService.this.slot());
                    PopupService.this.updateStats();
                }
            });
        }

        @JavascriptInterface
        public void field(final boolean editing) {
            PopupService.this.handler.post(new Runnable() {
                @Override
                public void run() {
                    PopupService.this.fieldEditing = editing;
                    PopupService.this.setFocusable(editing);
                }
            });
        }
    }

    // Reports text fields to FieldBridge. Waits briefly on focus loss so moving between fields does not flicker.
    static final String FIELD_SCRIPT = "(function(){if(window.__afField)return;window.__afField=true;"
            + "var t=null;function isField(el){if(!el)return false;var n=(el.tagName||'').toLowerCase();"
            + "if(el.disabled||el.readOnly||el.getAttribute('aria-disabled')==='true')return false;"
            + "if(el.closest&&el.closest('button,a,[role=button],[role=link],[role=menuitem]'))return false;"
            + "if(n==='textarea')return true;"
            + "if(el.isContentEditable)return el.getAttribute('role')==='textbox'||el.getAttribute('contenteditable')==='true';"
            + "return n==='input'&&/^(text|search|email|url|tel|password|number)$/i.test(el.type||'text')&&el.getClientRects().length>0;}"
            + "document.addEventListener('focusin',function(e){if(t){clearTimeout(t);t=null;}"
            + "if(isField(e.target)&&window.AFField)AFField.field(true);},true);"
            + "document.addEventListener('focusout',function(){if(t)clearTimeout(t);"
            + "t=setTimeout(function(){t=null;if(!isField(document.activeElement)&&window.AFField)AFField.field(false);},250);},true);})();";

    /** The Follow script with the timing of the chosen speed (Fast, Normal or Slow). */
    static String actionScriptFor(Context context) {
        return withSpeed(ACTION_SCRIPT, Prefs.followMode(context));
    }

    /** The Unfollow script with the timing of the chosen speed. */
    static String unfollowScriptFor(Context context) {
        return withSpeed(UNFOLLOW_SCRIPT, Prefs.followMode(context));
    }

    private static String withSpeed(String script, int mode) {
        return script
                .replace("@ARM@", String.valueOf(FollowSpeed.pick(mode, 300L, 1200L, 2000L)))
                .replace("@CHECK@", String.valueOf(FollowSpeed.pick(mode, 900L, 2000L, 3000L)))
                .replace("@CLICK1@", String.valueOf(FollowSpeed.pick(mode, 80L, 260L, 500L)))
                .replace("@CLICKN@", String.valueOf(FollowSpeed.pick(mode, 40L, 120L, 250L)))
                .replace("@VERIFY@", String.valueOf(FollowSpeed.pick(mode, 900L, 2000L, 3500L)))
                .replace("@AUTO@", String.valueOf(FollowSpeed.pick(mode, 120L, 400L, 800L)))
                .replace("@NAVARM@", String.valueOf(FollowSpeed.pick(mode, 800L, 2000L, 3000L)))
                .replace("@NAVWAIT@", String.valueOf(FollowSpeed.pick(mode, 15000L, 25000L, 35000L)))
                .replace("@TAP@", String.valueOf(FollowSpeed.pick(mode, 80L, 260L, 500L)));
    }

    /**
     * Follow window: opens the page, presses Follow by itself and checks the result. It reports once:
     * "follow" when the button reads Following, or the reason it could not (wrong page, login, checkpoint,
     * an error shown by Facebook, no confirmation). It stops itself after 3 minutes (4 in a small window).
     *
     * Viewport-aware: a small window gets its own timing, the button is scrolled into view first, up to six
     * ranked candidates are tried, and the press escalates from a real touch to synthetic events to a DOM
     * click, re-finding the button after every failure instead of reloading the page.
     */
    private static final String ACTION_SCRIPT = "(function(){\n" +
            "if(window.__afFollow2)return;window.__afFollow2=true;\n" +
            "var FOLLOW=['follow','follow back','follow page','\\u09AB\\u09B2\\u09CB'],FOLLOWING=['following','following page','\\u09AB\\u09B2\\u09CB\\u09AF\\u09BC\\u09BF\\u0982'];\n" +
            "var done=false,reported=false,busy=false,armedAt=Date.now()+@ARM@,basePath=location.pathname,startedAt=Date.now(),lastNav=Date.now(),loadedAt=0,timer=null,obs=null,lastRun=0,lastClickAt=0,clickTries=0,reportedSeen=-1;\n" +
            "var RELOADS=2,reloads=0;\n" +
            "try{reloads=parseInt(sessionStorage.getItem('__afR2')||'0',10)||0;var st=parseInt(sessionStorage.getItem('__afT2')||'0',10);if(st>0&&Date.now()-st<200000)startedAt=st;else sessionStorage.setItem('__afT2',String(startedAt));}catch(e){}\n" +
            "function small(){return innerHeight<480||innerWidth<380;}\n" +
            "function lim(){return small()?240000:180000;}\n" +
            "function reloadPage(){try{sessionStorage.setItem('__afR2',String(reloads+1));}catch(e){}stop();location.reload();}\n" +
            "function norm(s){return (s||'').replace(/[\\u00a0\\u200b\\u200e\\u200f]/g,' ').split(' ').filter(function(x){return x.length>0;}).join(' ').toLowerCase();}\n" +
            "function stop(){done=true;if(timer)clearInterval(timer);try{if(obs){obs.disconnect();obs=null;}}catch(e){}}\n" +
            "function sendDone(r){try{if(window.AFField){if(window.__afTok&&AFField.doneSafe)AFField.doneSafe(r,window.__afTok);else AFField.done(r);}}catch(e){}}\n" +
            "function report(r){if(reported)return;reported=true;busy=false;stop();sendDone(r);}\n" +
            "function visible(el){if(!el.getClientRects().length)return false;var r=el.getBoundingClientRect();return r.width>1&&r.height>1;}\n" +
            "function centerOk(el){var r=el.getBoundingClientRect();var cx=r.left+r.width/2,cy=r.top+r.height/2;return r.width>1&&r.height>1&&cx>1&&cy>1&&cx<innerWidth-1&&cy<innerHeight-1;}\n" +
            "function hitTest(el){if(!centerOk(el))return false;var r=el.getBoundingClientRect();var t=document.elementFromPoint(r.left+r.width/2,r.top+r.height/2);return !!t&&(t===el||el.contains(t)||t.contains(el));}\n" +
            "function matches(el,list){if(el.getAttribute('aria-disabled')==='true'||el.disabled)return false;var t=norm(el.textContent);if(t.length>0&&t.length<=24&&list.indexOf(t)>=0)return true;var a=norm(el.getAttribute('aria-label'));if(a.length>0&&a.length<=24&&list.indexOf(a)>=0)return true;var v=norm(el.getAttribute('value'));return v.length>0&&v.length<=24&&list.indexOf(v)>=0;}\n" +
            "function rank(el){var r=el.getBoundingClientRect(),s=0;s-=Math.max(0,Math.min(r.top,4000))/30;if(centerOk(el))s+=60;if(el.closest('[role=main]'))s+=140;if(el.closest('[role=article]'))s+=25;if(el.closest('[role=navigation],[role=banner],[role=complementary],nav,aside,footer'))s-=220;if(el.closest('[role=dialog]'))s-=70;if((el.getAttribute('role')||'')==='button')s+=15;if(el.tagName==='BUTTON')s+=10;return s;}\n" +
            "function collect(list){var out=[];var sel='[role=button],button,a,[role=link],[role=menuitem],[aria-label]';var pools=[document.querySelector('[role=main]'),document.querySelector('[role=article]'),document.body];\n" +
            "for(var p=0;p<pools.length;p++){if(!pools[p])continue;var els=pools[p].querySelectorAll(sel);for(var i=0;i<els.length&&i<900;i++){var el=els[i];if(!visible(el)||!matches(el,list))continue;if(out.indexOf(el)>=0)continue;out.push(el);}}\n" +
            "var leaves=document.querySelectorAll('span,div');for(var j=0;j<leaves.length&&j<1600&&out.length<12;j++){var d=leaves[j];if(d.childElementCount>0||!visible(d)||!matches(d,list))continue;var box=d.closest('[role=button],button,a,[aria-label],div[tabindex]')||d;if(out.indexOf(box)>=0)continue;out.push(box);}\n" +
            "out.sort(function(a,b){return rank(b)-rank(a);});return out.slice(0,6);}\n" +
            "function countFollowing(){var main=document.querySelector('[role=main]')||document.body;var els=main.querySelectorAll('[role=button],button,a,[role=link],[aria-label]');var n=0;\n" +
            "for(var i=0;i<els.length&&i<1200;i++){var el=els[i];if(!visible(el))continue;if(!matches(el,FOLLOWING))continue;var r=el.getBoundingClientRect();if(r.top>innerHeight*0.95)continue;n++;if(n>=5)break;}return n;}\n" +
            "function problem(){var p=location.pathname||'';if(/checkpoint/.test(p))return 'checkpoint';if(/^\\/(login|recover)/.test(p)||document.querySelector('input[name=pass]'))return 'login';\n" +
            "var t=((document.body&&document.body.innerText)||'').slice(0,5000).toLowerCase();\n" +
            "if(/your account has been locked|account is locked/.test(t))return 'checkpoint';\n" +
            "if(/temporarily blocked|confirm your identity/.test(t))return 'blocked';\n" +
            "if(/this content isn't available|link you followed may be broken|something went wrong|try again later"
            + "|\\u0995\\u09BF\\u099B\\u09C1 \\u09AD\\u09C1\\u09B2 \\u09B9\\u09AF\\u09BC\\u09C7\\u099B\\u09C7"
            + "|\\u098F\\u0987 \\u0995\\u09A8\\u09CD\\u099F\\u09C7\\u09A8\\u09CD\\u099F \\u09AC\\u09B0\\u09CD\\u09A4\\u09AE\\u09BE\\u09A8\\u09C7 \\u0989\\u09AA\\u09B2\\u09AC\\u09CD\\u09A7 \\u09A8\\u09C7\\u0987/.test(t))return 'error';\n" +
            "return null;}\n" +
            "function fire(el){var r=el.getBoundingClientRect();var o={bubbles:true,cancelable:true,view:window,clientX:r.left+r.width/2,clientY:r.top+r.height/2,button:0};\n" +
            "try{['pointerdown','mousedown','pointerup','mouseup','click'].forEach(function(t){var E=(t.indexOf('pointer')===0&&window.PointerEvent)?PointerEvent:MouseEvent;el.dispatchEvent(new E(t,o));});}catch(e){}\n" +
            "try{el.click();}catch(e){}}\n" +
            "function pointTo(el){var r=el.getBoundingClientRect();try{if(window.AFField)AFField.pointer(r.left+r.width/2,r.top+r.height/2);}catch(e){}}\n" +
            "function confirm(){var k=0;(function poll(){if(done)return;if(countFollowing()>0){report('follow');return;}if(++k<6){setTimeout(poll,Math.round(@VERIFY@/2));return;}busy=false;retry();})();}\n" +
            "function retry(){if(done)return;busy=false;var p=problem();if(p){report(p);return;}\n" +
            "if(reloads<RELOADS&&clickTries<3){reloadPage();return;}\n" +
            "report('not-confirmed');}\n" +
            "function press(el){if(done)return;busy=true;var r=el.getBoundingClientRect();\n" +
            "if(!centerOk(el)){try{el.scrollIntoView({block:'center'});}catch(e){}r=el.getBoundingClientRect();}\n" +
            "if(!centerOk(el)){try{window.scrollBy(0,Math.round(r.top-innerHeight*0.35));}catch(e){}r=el.getBoundingClientRect();}\n" +
            "if(!centerOk(el)){clickTries++;if(clickTries>10){report('covered');return;}\n" +
            "setTimeout(function(){var again=collect(FOLLOW)[0];if(again)press(again);else retry();},@VERIFY@);return;}\n" +
            "var x=r.left+r.width/2,y=r.top+r.height/2;\n" +
            "pointTo(el);\n" +
            "try{if(window.AFField)AFField.clickPointer();}catch(e){}\n" +
            "var tapped=false;\n" +
            "if(hitTest(el)){try{if(window.AFField){AFField.tap(x,y);tapped=true;}}catch(e){}}\n" +
            "if(!tapped||clickTries%2===1)fire(el);\n" +
            "clickTries++;lastClickAt=Date.now();\n" +
            "if(clickTries>14){report('not-confirmed');return;}\n" +
            "setTimeout(function(){if(done)return;if(countFollowing()>0){report('follow');return;}\n" +
            "var live=collect(FOLLOW)[0];if(live){press(live);return;}confirm();},@VERIFY@);}\n" +
            "function check(){if(done||busy)return;var now=Date.now();\n" +
            "if(now-startedAt>lim()){report('timeout');return;}\n" +
            "if(location.pathname!==basePath){basePath=location.pathname;armedAt=now+@NAVARM@;lastNav=now;loadedAt=0;clickTries=0;return;}\n" +
            "if(now<armedAt)return;\n" +
            "if(window.AFField&&!AFField.gate())return;\n" +
            "var n=countFollowing();\n" +
            "if(n>0){if(n!==reportedSeen){reportedSeen=n;try{if(window.AFField&&AFField.count)AFField.count(n);}catch(e){}}report('follow');return;}\n" +
            "if(now-lastClickAt<@CLICKN@)return;\n" +
            "var cands=collect(FOLLOW);\n" +
            "if(cands.length){busy=true;setTimeout(function(){if(!done&&busy&&!reported)press(cands[0]);},@AUTO@);return;}\n" +
            "var p=problem();if(p){report(p);return;}\n" +
            "if(document.readyState==='complete'){if(!loadedAt)loadedAt=now;if(now-loadedAt>@NAVARM@*3)report('wrong-page');}\n" +
            "}\n" +
            "timer=setInterval(check,@CHECK@);\n" +
            "try{obs=new MutationObserver(function(){var now=Date.now();if(now-lastRun<200)return;lastRun=now;check();});obs.observe(document,{subtree:true,childList:true,attributes:true,attributeFilter:['aria-label','aria-disabled','disabled']});}catch(e){}\n" +
            "})();\n";

    /** Unfollow window: presses Following on the page button, picks Unfollow in the settings sheet, presses Update once it is enabled, then reports. */
    static final String UNFOLLOW_SCRIPT =
            "(function(){\n" +
            "if(window.__afUnf)return;window.__afUnf=true;\n" +
            "var FOLLOW=['follow','\\u09AB\\u09B2\\u09CB'];\n" +
            "var FOLLOWING=['following','\\u09AB\\u09B2\\u09CB\\u09AF\\u09BC\\u09BF\\u0982'];\n" +
            "var UNFOLLOW=['unfollow','\\u0986\\u09A8\\u09AB\\u09B2\\u09CB'];\n" +
            "var UPDATE=['update','\\u0986\\u09AA\\u09A1\\u09C7\\u099F'];\n" +
            "var started=Date.now(),lastTap=0,sheetOpened=false,picked=false,updated=false,updatedAt=0,done=false,timer=null,tries=0;\n" +
            "function norm(s){return (s||'').split(' ').filter(function(x){return x.length>0;}).join(' ').toLowerCase();}\n" +
            "function findIn(sel,list,leafOnly){var els=document.querySelectorAll(sel);\n" +
            "for(var i=0;i<els.length&&i<800;i++){var el=els[i];if(leafOnly&&el.childElementCount>0)continue;var t=norm(el.textContent);\n" +
            "if(t.length>0&&t.length<=20&&list.indexOf(t)>=0&&el.getClientRects().length>0)return el;}\n" +
            "return null;}\n" +
            "function find(list){var hit=findIn('button,a,[role=button],[role=radio],[role=menuitem],[role=option]',list,false);\n" +
            "return hit||findIn('span,div',list,true);}\n" +
            "function findUn(){var u=find(UNFOLLOW);if(u)return u;var rs=document.querySelectorAll('[role=radio],[role=option],label,input[type=radio]');\n" +
            "for(var i=0;i<rs.length&&i<200;i++){var t=norm(rs[i].textContent);if(rs[i].getClientRects().length>0&&(t.indexOf('unfollow')===0||t.indexOf('\\u0986\\u09A8\\u09AB\\u09B2\\u09CB')===0))return rs[i];}return null;}\n" +
            "var sheetSeen=0;\n" +
            "function sendDone(r){try{if(window.AFField){if(window.__afTok&&AFField.doneSafe)AFField.doneSafe(r,window.__afTok);else AFField.done(r);}}catch(e){}}\n" +
            "function fire(r){if(done)return;done=true;if(timer)clearInterval(timer);sendDone(r);}\n" +
            "function rowOf(el){return (el.closest&&el.closest('[role=radio],[role=option],label,[role=button]'))||el;}\n" +
            "function isOff(el){return el.disabled||el.getAttribute('aria-disabled')==='true';}\n" +
            "function press(t){var b=t.getBoundingClientRect();var o={bubbles:true,cancelable:true,view:window,clientX:b.left+b.width/2,clientY:b.top+b.height/2,button:0};\n" +
            "try{['pointerdown','mousedown','pointerup','mouseup','click'].forEach(function(n){var E=(n.indexOf('pointer')===0&&window.PointerEvent)?PointerEvent:MouseEvent;t.dispatchEvent(new E(n,o));});}catch(e){try{t.click();}catch(e2){}}}\n" +
            "function hit(el){try{el.scrollIntoView({block:'center'});}catch(e){}\n" +
            "if(window.__afJsClick){lastTap=Date.now();setTimeout(function(){press(el);var rd=el.querySelector&&el.querySelector('input[type=radio],[role=radio]');if(rd&&rd!==el)press(rd);},@TAP@);return;}\n" +
            "var r=el.getBoundingClientRect();var x=r.left+r.width/2,y=r.top+r.height/2;\n" +
            "try{if(window.AFField)AFField.pointer(x,y);}catch(e){}\n" +
            "lastTap=Date.now();\n" +
            "setTimeout(function(){try{if(window.AFField){AFField.tap(x,y);AFField.clickPointer();return;}}catch(e){}try{el.click();}catch(e){}},@TAP@);}\n" +
            "var pickTries=0,reopen=0;\n" +
            "function isChecked(r){try{if(r.getAttribute('aria-checked')==='true')return true;var i=r.querySelector('input[type=radio]');if(i&&i.checked)return true;var c=r.querySelector('[aria-checked=true]');return !!c;}catch(e){return false;}}\n" +
            "function choose(r,n){lastTap=Date.now()-400;try{r.scrollIntoView({block:'center'});}catch(e){}var m=n%4;var inner=r.querySelector('input[type=radio],[role=radio]')||r.lastElementChild||r;\n" +
            "if(m===1)press(r);else if(m===2)press(inner);else if(m===3){try{r.click();}catch(e){}try{inner.click();}catch(e){}}else{try{r.focus();['keydown','keyup'].forEach(function(k){r.dispatchEvent(new KeyboardEvent(k,{key:' ',code:'Space',keyCode:32,which:32,bubbles:true}));});}catch(e){}press(r);}}\n" +
            "function tick(){\n" +
            "if(done)return;\n" +
            "var tx=(document.body&&document.body.innerText)||'';if(tx.indexOf('suspended your Page')>=0||tx.indexOf('Page has been suspended')>=0){fire('suspended');return;}\n" +
            "var now=Date.now();\n" +
            "if(now-started>120000){fire(find(FOLLOW)&&!find(FOLLOWING)?'unfollowed':'timeout');return;}\n" +
            "if(updated){\n" +
            "if(find(FOLLOW)){fire('unfollowed');return;}\n" +
            "if(now-updatedAt>8000){fire(find(FOLLOWING)?'still-following':'unverified');}\n" +
            "return;}\n" +
            "if(now-lastTap<700)return;\n" +
            "if(picked){var up=find(UPDATE);\n" +
            "if(up&&!isOff(up)){hit(up);updated=true;updatedAt=Date.now();return;}\n" +
            "if(find(FOLLOW)&&!find(FOLLOWING)){fire('unfollowed');return;}\n" +
            "if(now-lastTap>4000){picked=false;if(++tries>3){fire('update-disabled');return;}}}\n" +
            "if(sheetOpened&&!picked){var un=findUn();if(un){sheetSeen=now;var ur=rowOf(un);if(isChecked(ur)){picked=true;lastTap=Date.now();return;}if(++pickTries>12){fire('no-unfollow-option');return;}choose(ur,pickTries);return;}}\n" +
            "if(!sheetOpened){var f=find(FOLLOWING);if(f){hit(f);sheetOpened=true;return;}\n" +
            "if(find(FOLLOW)){fire('not-following');return;}\n" +
            "if(now-started>25000){fire('notfound');return;}}\n" +
            "if(sheetOpened&&!picked){if(!sheetSeen)sheetSeen=now;if(now-lastTap>3500&&!findUn()){sheetOpened=false;sheetSeen=0;if(++reopen>4){fire('no-unfollow-option');return;}}else if(now-sheetSeen>25000){fire('no-unfollow-option');}}\n" +
            "}\n" +
            "timer=setInterval(tick,800);\n" +
            "})();\n";

    private ImageView pointerView() {
        ImageView view = new ImageView(this.ui);
        view.setImageResource(R.drawable.ic_pointer);
        view.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        view.setPivotX(0f);
        view.setPivotY(0f);
        view.setVisibility(View.GONE);
        view.setClickable(false);
        view.setFocusable(false);
        return view;
    }

    /** Moves the pointer to a window position (its tip lands there), then pulses like a click and runs the next step. */
    private void glide(final float x, final float y, final Runnable then) {
        final ImageView cursor = this.pointer;
        if (cursor == null || this.window == null) {
            if (then != null) {
                then.run();
            }
            return;
        }
        if (cursor.getVisibility() != View.VISIBLE) {
            cursor.setTranslationX(this.window.getWidth() / 2f);
            cursor.setTranslationY(this.window.getHeight() / 2f);
            cursor.setVisibility(View.VISIBLE);
        }
        cursor.animate().cancel();
        cursor.animate().translationX(x).translationY(y).setDuration(220L)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> {
                    pulse();
                    if (then != null) {
                        this.handler.postDelayed(then, 90L);
                    }
                }).start();
    }

    /** A short press effect on the pointer, shown at every automatic click. */
    private void pulse() {
        final ImageView cursor = this.pointer;
        if (cursor == null || cursor.getVisibility() != View.VISIBLE) {
            return;
        }
        cursor.animate().cancel();
        cursor.animate().scaleX(0.8f).scaleY(0.8f).setDuration(60L).withEndAction(() ->
                cursor.animate().scaleX(1f).scaleY(1f).setDuration(100L).start()).start();
    }

    /** Moves the pointer onto the close button, clicks it, then closes the window with the completion card. */
    private void closeWithPointer() {
        final ImageButton close = this.closeButton;
        if (close == null || this.window == null || this.pointer == null) {
            finishWithCard();
            return;
        }
        int[] at = new int[2];
        close.getLocationInWindow(at);
        glide(at[0] + close.getWidth() / 2f, at[1] + close.getHeight() / 2f, this::finishWithCard);
    }

    /** Shows a short completion card at the bottom of the window, then closes the window. */
    private void finishWithCard() {
        if (this.content == null) {
            stopWith("L1400");
            return;
        }
        final TextView card = new TextView(this.ui);
        card.setText(R.string.action_auto_closed);
        card.setTextSize(14f);
        card.setTypeface(Typeface.create("sans-serif-medium", 0));
        card.setTextColor(Ui.color(this.ui, R.color.text));
        card.setGravity(Gravity.CENTER);
        int padH = Ui.dp(this.ui, 20f);
        int padV = Ui.dp(this.ui, 11f);
        card.setPadding(padH, padV, padH, padV);
        GradientDrawable shape = Ui.shape(Ui.color(this.ui, R.color.surface), Ui.dp(this.ui, 14f));
        shape.setStroke(Ui.dp(this.ui, 1f), Ui.color(this.ui, R.color.success));
        card.setBackground(shape);
        card.setElevation(Ui.dp(this.ui, 6f));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = Ui.dp(this.ui, 28f);
        this.content.addView(card, lp);
        card.setAlpha(0f);
        card.setTranslationY(Ui.dp(this.ui, 12f));
        card.animate().alpha(1f).translationY(0f).setDuration(240L).start();
        this.handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                card.animate().alpha(0f).setDuration(FollowSpeed.pick(Prefs.followMode(getApplicationContext()), 120L, 220L, 300L)).withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        PopupService.this.stopWith("L1428");
                    }
                }).start();
            }
        }, FollowSpeed.pick(Prefs.followMode(getApplicationContext()), 400L, 1200L, 2000L));
    }

    private void createWeb() {
        this.web = new WebView(this.ui);
        if (this.accountId != null && ProfileWebs.supported()) {
            // Each account has its own cookie jar: this window cannot log out another account.
            ProfileWebs.attach(this.web, this.accountId);
        }
        this.web.setBackgroundColor(Ui.color(this.ui, R.color.bg));
        configureWeb();
        this.web.addJavascriptInterface(new FieldBridge(), "AFField");
        // A touch on the page brings this window to the front (the page still gets the touch).
        this.web.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                bringToFront();
            }
            return false;
        });
        this.content.addView(this.web, 0, new FrameLayout.LayoutParams(-1, -1));
    }

    private void startSession() {
        final WebView webView = this.web;
        final String resume = takeResume();
        SessionManager.restoreIfNeeded(this, this.accountId, Platform.FACEBOOK, this.cookies, new Runnable() { // from class: app.androidfarming.PopupService.10
            @Override // java.lang.Runnable
            public void run() {
                String homeUrl;
                if (PopupService.this.web != null && PopupService.this.web == webView) {
                    WebView webView2 = PopupService.this.web;
                    if (resume != null) {
                        homeUrl = Links.forMode(resume, PopupService.this.desktop);
                    } else if (PopupService.this.startUrl != null) {
                        homeUrl = Links.forMode(PopupService.this.startUrl, PopupService.this.desktop);
                    } else {
                        // Each page opens its own page, not the same home address for every window.
                        String own = PopupService.this.ownPageUrl();
                        homeUrl = own != null ? own : PopupService.this.homeUrl();
                    }
                    try {
                        // Diagnostic: is the saved login there, and did the browser accept it before the page loads?
                        boolean saved = PopupService.this.cookies != null && Platform.FACEBOOK.loggedIn(PopupService.this.cookies);
                        boolean live = Platform.FACEBOOK.loggedIn(SessionManager.captureFrom(ProfileWebs.jarFor(PopupService.this.accountId), Platform.FACEBOOK));
                        CrashLog.trace(PopupService.this.getApplicationContext(), "session: saved login " + (saved ? "ok" : "missing")
                                + ", browser " + (live ? "logged in" : "not logged in"));
                    } catch (Throwable ignored) {
                    }
                    webView2.loadUrl(homeUrl);
                }
            }
        });
    }

    /** After a Restart, the window continues from the page it last showed. Taken once. */
    private String takeResume() {
        String id = this.accountId;
        if (id == null || !Prefs.consumeResume(this, id)) {
            return null;
        }
        return Links.safe(Prefs.resumeUrl(this, id));
    }

    private void configureWeb() {
        WebView.setWebContentsDebuggingEnabled(false);
        WebSettings settings = this.web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setSaveFormData(false);
        // Keep the phone's password manager (Google) out of the login form: logins are saved and
        // used from the app's own ID & password screen instead, so its suggestion sheet is not shown.
        if (Build.VERSION.SDK_INT >= 26) {
            this.web.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        }
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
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
            public void onPageStarted(WebView webView, String str, android.graphics.Bitmap bitmap) {
                CrashLog.trace(PopupService.this.getApplicationContext(), "page started: slot " + PopupService.this.slot());
                // Keep the page interactive while it loads; ProgressLine reports network progress.
                // A page that opens now is in use now: its "last used" time moves forward.
                final String usedId = PopupService.this.accountId;
                if (usedId != null) {
                    BgWork.run(() -> AccountStore.get(PopupService.this.getApplicationContext()).touch(usedId));
                }
            }

            @Override // android.webkit.WebViewClient
            public void onPageFinished(WebView webView, String str) {
                CrashLog.trace(PopupService.this.getApplicationContext(), "page finished: slot " + PopupService.this.slot());
                if (PopupService.this.redirectLoop(str)) {
                    return;
                }
                if (str != null && !str.startsWith("about:")) {
                    final Context gateCtx = PopupService.this.getApplicationContext();
                    final int gateSlot = PopupService.this.slot();
                    final String gateLink = Prefs.slotLink(gateCtx, gateSlot);
                    BgWork.run(() -> BatchGate.loaded(gateCtx, gateLink, gateSlot));
                }
                PopupService.this.netRetries = 0;
                webView.evaluateJavascript(PopupService.FIELD_SCRIPT, null);
                webView.evaluateJavascript(PopupService.this.unfollowMode ? PopupService.unfollowScriptFor(PopupService.this.getApplicationContext()) : PopupService.actionScriptFor(PopupService.this.getApplicationContext()), null);
                PopupService.this.showUrl(str);
                PopupService.this.progress.setProgress(0);
                PopupService.this.loader.hide();
                long currentTimeMillis = System.currentTimeMillis();
                if (str != null && !str.startsWith("about:") && currentTimeMillis - PopupService.this.lastCapture > PopupService.SAVE_GAP_MS) {
                    PopupService.this.lastCapture = currentTimeMillis;
                    String capture = PopupService.this.accountId == null ? SessionManager.capture()
                            : SessionManager.captureFrom(ProfileWebs.jarFor(PopupService.this.accountId), Platform.FACEBOOK);
                    Account owner = PopupService.this.accountId == null ? null : AccountStore.get(PopupService.this).find(PopupService.this.accountId);
                    if (capture.length() > 0 && SessionManager.belongsTo(capture, Platform.FACEBOOK, owner == null ? null : owner.userId)) {
                        PopupService.this.cookies = capture;
                        // keep the saved login fresh if this window refreshed it
                        PopupService.this.saveLogin(PopupService.this.accountId, capture);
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
                    CrashLog.trace(PopupService.this.getApplicationContext(), "page error: slot " + PopupService.this.slot() + " code " + webResourceError.getErrorCode());
                    // A network problem (mobile data too) is retried on its own, a few times, before giving up.
                    if (BrowserActivity.isNetworkError(webResourceError.getErrorCode()) && PopupService.this.netRetries < 3
                            && webResourceRequest.getUrl() != null) {
                        PopupService.this.netRetries++;
                        final String again = webResourceRequest.getUrl().toString();
                        PopupService.this.handler.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                if (PopupService.this.web != null) {
                                    PopupService.this.web.loadUrl(again);
                                }
                            }
                        }, 2000L * PopupService.this.netRetries);
                        return;
                    }
                    PopupService.this.progress.setProgress(0);
                    PopupService.this.loader.hide();
                }
            }

            @Override // android.webkit.WebViewClient
            public void onReceivedHttpError(WebView webView, WebResourceRequest webResourceRequest, android.webkit.WebResourceResponse webResourceResponse) {
                if (webResourceRequest.isForMainFrame()) {
                    CrashLog.trace(PopupService.this.getApplicationContext(), "page http error: slot " + PopupService.this.slot() + " status " + webResourceResponse.getStatusCode());
                }
            }

            @Override // android.webkit.WebViewClient
            public boolean onRenderProcessGone(WebView webView, RenderProcessGoneDetail renderProcessGoneDetail) {
                CrashLog.trace(PopupService.this.getApplicationContext(), "render process gone: slot " + PopupService.this.slot());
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
        this.web.setInitialScale(100);
    }

    /** Saves a captured login for this account, only when it belongs to the same user. Runs off the UI thread. */
    private void saveLogin(final String id, final String capture) {
        if (id == null || capture == null || capture.isEmpty()) {
            return;
        }
        BgWork.run(() -> {
            try {
                Account stored = AccountStore.get(this).find(id);
                String storedUser = stored == null ? null : SessionManager.value(stored.cookies, "c_user");
                String user = SessionManager.value(capture, "c_user");
                // A signed-out account may take its new login back (the same person, or no person known yet).
                boolean samePerson = user != null && (storedUser == null ? (stored != null && (stored.userId == null || user.equals(stored.userId))) : user.equals(storedUser));
                if (stored != null && Platform.FACEBOOK.loggedIn(capture)
                        && !capture.equals(stored.cookies) && samePerson && !SessionManager.wouldDowngrade(stored.cookies, capture)) {
                    if (AccountStore.get(this).updateSession(id, capture, null)) {
                        SessionManager.markSynced(this, id, Platform.FACEBOOK, capture);
                    }
                }
            } catch (Throwable ignored) {
            }
        });
    }

    /** The page's own address for a Facebook Page account, or null for a personal account. */
    private String ownPageUrl() {
        if (this.accountId == null) {
            return null;
        }
        for (Account a : AccountStore.get(this).all()) {
            if (this.accountId.equals(a.id) && a.isPage() && a.pageId != null && !a.pageId.isEmpty()
                    && !a.pageId.equals(a.userId)) {
                return Links.forMode("https://www.facebook.com/" + a.pageId + "/", this.desktop);
            }
        }
        return null;
    }

    public String homeUrl() {
        return this.desktop ? HOME_DESKTOP : HOME_MOBILE;
    }

    public void rebuildWeb() {
        if (this.web != null && this.content != null) {
            long now = System.currentTimeMillis();
            long oldest = this.rebuildTimes[this.rebuildNext];
            this.rebuildTimes[this.rebuildNext] = now;
            this.rebuildNext = (this.rebuildNext + 1) % this.rebuildTimes.length;
            if (oldest != 0 && now - oldest < REBUILD_WINDOW_MS) {
                // The page keeps crashing its renderer: stop here instead of rebuilding forever.
                Ui.toast(this.ui, R.string.error_title);
                stopWith("L1697");
                return;
            }
            this.content.removeView(this.web);
            this.web.destroy();
            this.web = null;
            try {
                createWeb();
                startSession();
            } catch (Throwable th) {
                stopWith("L1707");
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
            if (this.desktop && (lowerCase2.equals("m.facebook.com") || lowerCase2.equals("touch.facebook.com"))) {
                // A desktop window never follows a link into the mobile site.
                String desktopUrl = Links.forMode(str, true);
                if (desktopUrl != null && !desktopUrl.equals(str) && this.web != null) {
                    this.web.loadUrl(desktopUrl);
                    return true;
                }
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
        final TextView view = this.titleView;
        final String id = this.runId;
        if (view == null || id == null) {
            return;
        }
        final int num = this.windowNum;
        final int seen = this.followSeen;
        BgWork.run(() -> {
            String text = null;
            try {
                RunStore.Run find = RunStore.find(this, id);
                if (find != null) {
                    int max = Math.max(0, getSharedPreferences("target_run", 4).getInt("start_" + id, 1));
                    Set<String> floatingOwners = Popups.floatingOwners(this);
                    int i = 0;
                    for (String str : find.ids) {
                        i = (find.opened.contains(str) && floatingOwners.contains(str)) ? i + 1 : i;
                    }
                    text = "Start " + max + " - " + (Math.max(0, find.openedCount() - i) + max);
                }
            } catch (Throwable th) {
            }
            if (text != null && seen > 0) {
                // "Following" was seen on the page: show the count next to the window's numbers.
                text = text + "  ·  " + seen + " following";
            }
            if (text != null) {
                final String result = text;
                handler.post(() -> view.setText((num > 0 ? num + "  ·  " : "") + result));
            }
        });
    }

    public void showUrl(String str) {
    }
}