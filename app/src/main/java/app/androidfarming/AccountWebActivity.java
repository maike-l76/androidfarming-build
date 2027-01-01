package app.androidfarming;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * One account's browser, shown as a window on the desktop. The account has its own WebView profile,
 * so its login stays separate from every other account's. With a link it runs the Follow script,
 * and the window closes itself when the page is done.
 */
public class AccountWebActivity extends Activity {
    /** The desktop page is laid out at this width (CSS px) and then scaled to fit the window. */
    private static final double REFERENCE_WIDTH = 800.0;

    private final Handler handler = new Handler(Looper.getMainLooper());
    /** Set once the window is closed: its page is gone and late callbacks do nothing. */
    private volatile boolean gone;
    private int fitW = -1;
    private int fitH = -1;
    private double fitScale = -1;
    private String winId;
    private int runGeneration;
    private String accountId;
    private String initialUrl;
    private boolean run;
    /** Use the desktop site only when the activity has enough width to render it at readable size. */
    private boolean desktopPage;
    /** True in a Remove followers run: the window presses Unfollow instead of Follow. */
    private boolean unfollow;
    private boolean finished;
    /** How many times this window reloaded the page to try the Follow again. */
    private int retries;
    /** Bounded retries for transient main-frame network failures. */
    private int networkRetries;
    /** Prevent an error-page onPageFinished callback from clearing the retry count. */
    private boolean mainFrameError;
    /** Avoid running a full DOM scan every 350 ms in every window while Facebook hydrates. */
    private long readyPollDelayMs = 500L;
    private int lastReportedProgress = -1;
    private WebView web;
    private FrameLayout container;
    private LoadingView loader;
    private long loadStartedAt;
    private boolean polling;
    /** The follow script is put on a page only once, and only after "Connecting to server" has gone. */
    private boolean injected;

    private void injectRunScripts() {
        if (this.injected || this.gone || this.web == null || !this.run || this.finished) {
            return;
        }
        this.injected = true;
        WebView view = this.web;
        view.evaluateJavascript("window.__afTok='" + this.afToken + "';", null);
        view.evaluateJavascript(PopupService.FIELD_SCRIPT, null);
        view.evaluateJavascript(this.unfollow
                ? PopupService.unfollowScriptFor(this)
                : PopupService.actionScriptFor(this), null);
    }

    /** 1 once the page shows a Follow / Following (or friend) button, so the window is really ready. */
    private static final String READY_JS = "(function(){function ok(s){s=(s||'').trim().toLowerCase();"
            + "return s==='follow'||s==='following'||s==='follow back'"
            + "||s==='\\u09ab\\u09b2\\u09cb'||s==='\\u09ab\\u09b2\\u09cb\\u09af\\u09bc\\u09bf\\u0982';}"
            + "var n=document.querySelectorAll('[role=button],button,a');"
            + "for(var i=0;i<n.length;i++){var e=n[i];if(e.disabled||e.getAttribute('aria-disabled')==='true'||e.getClientRects().length===0)continue;"
            + "if(ok(e.getAttribute('aria-label'))||ok(e.innerText))return 1;}return 0;})()";

    /** Keeps the "Connecting to server" cover on until the page has its Follow button (or 25 seconds passed). */
    private void waitUntilReady() {
        if (this.polling || this.gone || this.finished) {
            return;
        }
        this.polling = true;
        this.handler.post(new Runnable() {
            @Override
            public void run() {
                if (AccountWebActivity.this.gone || AccountWebActivity.this.finished
                        || AccountWebActivity.this.web == null) {
                    AccountWebActivity.this.polling = false;
                    return;
                }
                AccountWebActivity.this.web.evaluateJavascript(READY_JS, new android.webkit.ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String value) {
                        boolean timeout = System.currentTimeMillis() - AccountWebActivity.this.loadStartedAt > 25000L;
                        if (AccountWebActivity.this.gone) {
                            return;
                        }
                        if ("1".equals(value) || timeout) {
                            AccountWebActivity.this.polling = false;
                            if (AccountWebActivity.this.loader != null) {
                                AccountWebActivity.this.loader.hide();
                            }
                            // Only now does the window look at the page: find Follow, press it, then close.
                            AccountWebActivity.this.injectRunScripts();
                        } else {
                            long delay = AccountWebActivity.this.readyPollDelayMs;
                            AccountWebActivity.this.readyPollDelayMs = Math.min(1500L,
                                    AccountWebActivity.this.readyPollDelayMs + 250L);
                            AccountWebActivity.this.handler.postDelayed(AccountWebActivity.this.pollAgain, delay);
                        }
                    }
                });
            }
        });
    }

    private final Runnable pollAgain = new Runnable() {
        @Override
        public void run() {
            AccountWebActivity.this.polling = false;
            AccountWebActivity.this.waitUntilReady();
        }
    };

    @Override
    protected void onCreate(Bundle bundle) {
        BaseActivity.followPhoneRotation(this);
        super.onCreate(bundle);
        this.accountId = getIntent().getStringExtra("accountId");
        final String accountId = this.accountId;
        final String cookies = getIntent().getStringExtra("cookies");
        String rawUrl = getIntent().getStringExtra("url");
        if (rawUrl == null) {
            // Opened without a page address: close the window rather than crash.
            finish();
            return;
        }
        // Run windows must use Facebook's desktop DOM: the existing Auto Clicker locates
        // the desktop Follow button and confirms the resulting Following state.
        this.desktopPage = true;
        final String url = Links.forMode(rawUrl, this.desktopPage);
        this.initialUrl = url;
        this.winId = getIntent().getStringExtra("winId");
        this.runGeneration = getIntent().getIntExtra("runGeneration", 0);
        this.run = this.winId != null;
        this.unfollow = getIntent().getBooleanExtra("unfollow", false);

        this.web = new WebView(this);
        this.web.setBackgroundColor(Ui.color(this, R.color.bg));
        WebSettings settings = this.web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        // Every run frame must load the page's actual network resources and images.
        settings.setLoadsImagesAutomatically(true);
        settings.setBlockNetworkImage(false);
        settings.setBlockNetworkLoads(false);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        settings.setSupportMultipleWindows(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        Compat.safeBrowsing(settings);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        // Match BrowserActivity's desktop Chrome identity so Facebook serves the desktop
        // layout and the Auto Clicker sees the same Follow controls as a normal desktop window.
        String browserUa = settings.getUserAgentString().replace("; wv", "").replace(" Version/4.0", "");
        String chromeVersion = "124.0.0.0";
        int chromeAt = browserUa.indexOf("Chrome/");
        if (chromeAt >= 0) {
            int versionStart = chromeAt + "Chrome/".length();
            int versionEnd = browserUa.indexOf(' ', versionStart);
            if (versionEnd > versionStart) {
                chromeVersion = browserUa.substring(versionStart, versionEnd);
            }
        }
        settings.setUserAgentString("Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 "
                + "(KHTML, like Gecko) Chrome/" + chromeVersion + " Safari/537.36");
        CookieManager cookieManager = CookieManager.getInstance();
        cookieManager.setAcceptCookie(true);
        cookieManager.setAcceptThirdPartyCookies(this.web, true);
        if (this.run) {
            this.web.addJavascriptInterface(new Bridge(), "AFField");
        }
        this.web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean onRenderProcessGone(WebView view, android.webkit.RenderProcessGoneDetail detail) {
                // The page's process was killed (for example under low memory). Without this the whole app
                // would be killed with it; instead this window reports a failure and the others go on.
                if (!AccountWebActivity.this.gone) {
                    AccountWebActivity.this.handler.post(new Runnable() {
                        @Override
                        public void run() {
                            AccountWebActivity.this.failed("error");
                        }
                    });
                }
                return true;
            }

            @Override
            public void onPageStarted(WebView view, String pageUrl, android.graphics.Bitmap icon) {
                AccountWebActivity.this.loadStartedAt = System.currentTimeMillis();
                AccountWebActivity.this.readyPollDelayMs = 500L;
                AccountWebActivity.this.mainFrameError = false;
                AccountWebActivity.this.lastReportedProgress = -1;
                AccountWebActivity.this.reportLoadState("Loading 0%");
                final String usedId = AccountWebActivity.this.accountId;
                if (usedId != null) {
                    BgWork.run(() -> AccountStore.get(AccountWebActivity.this.getApplicationContext()).touch(usedId));
                }
                AccountWebActivity.this.injected = false;
                // No blocking server overlay: the WebView remains visible while navigation proceeds.
            }

            @Override
            public void onPageFinished(WebView view, String pageUrl) {
                if (!AccountWebActivity.this.mainFrameError) {
                    AccountWebActivity.this.networkRetries = 0;
                }
                AccountWebActivity.this.reportLoadState("Loaded");
                waitUntilReady();
                fitPage();
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request == null || !request.isForMainFrame() || AccountWebActivity.this.gone) {
                    return;
                }
                AccountWebActivity.this.mainFrameError = true;
                if (BrowserActivity.isNetworkError(error.getErrorCode())) {
                    AccountWebActivity.this.retryMainFrame(request.getUrl() == null
                            ? AccountWebActivity.this.initialUrl : request.getUrl().toString());
                } else {
                    AccountWebActivity.this.reportLoadState("Load error");
                    AccountWebActivity.this.failed("error");
                }
            }
        });
        this.web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (newProgress >= 100) {
                    AccountWebActivity.this.reportLoadState("Loaded");
                    AccountWebActivity.this.fitPage();
                } else if (newProgress / 10 != AccountWebActivity.this.lastReportedProgress / 10) {
                    AccountWebActivity.this.lastReportedProgress = newProgress;
                    AccountWebActivity.this.reportLoadState("Loading " + newProgress + "%");
                }
            }
        });
        this.container = new FrameLayout(this);
        this.container.setBackgroundColor(Ui.color(this, R.color.bg));
        this.web.setBackgroundColor(Ui.color(this, R.color.bg));
        this.container.addView(this.web, new FrameLayout.LayoutParams(-1, -1));
        // Keep the page visible during navigation; readiness polling still gates the automated action.
        this.loader = null;
        this.loadStartedAt = System.currentTimeMillis();
        setContentView(this.container);
        // Whenever the window changes size (windows opened or closed, or resized) the page is fitted again.
        this.container.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                if ((r - l) != (or - ol) || (b - t) != (ob - ot)) {
                    fitPage();
                }
            }
        });

        try {
            ProfileWebs.attach(this.web, accountId);
        } catch (RuntimeException e) {
            // The WebView cannot use profiles on this phone: say so instead of mixing accounts.
            showMessage("This phone's WebView does not support separate profiles.");
            reportLoadState("Load error");
            failed("error");
            return;
        }
        this.sessionAccount = accountId;
        SessionManager.restoreIfNeeded(this, accountId, Platform.FACEBOOK, cookies, new Runnable() {
            @Override
            public void run() {
                if (!AccountWebActivity.this.gone && AccountWebActivity.this.web != null) {
                    AccountWebActivity.this.web.loadUrl(url);
                }
            }
        });
        if (this.run) {
        }
    }

    /** Sends lightweight per-window load feedback to the run workspace without blocking WebView I/O. */
    private void reportLoadState(final String state) {
        if (!this.run || this.winId == null || this.accountId == null) {
            return;
        }
        DesktopActivity.updateRunWindowLoadState(this.winId, this.accountId, this.runGeneration, state);
    }

    /** Retries only the main document after transient connectivity failures; subresources remain browser-managed. */
    private void retryMainFrame(final String url) {
        if (url == null || this.gone || this.finished) {
            return;
        }
        if (this.networkRetries >= 3) {
            reportLoadState("Load error");
            failed("error");
            return;
        }
        final int attempt = ++this.networkRetries;
        final long slotOffset = this.winId == null ? 0L : Math.floorMod(this.winId.hashCode(), 5) * 110L;
        reportLoadState("Retry " + attempt + "/3");
        this.handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!AccountWebActivity.this.gone && !AccountWebActivity.this.finished
                        && AccountWebActivity.this.web != null) {
                    AccountWebActivity.this.web.loadUrl(url);
                }
            }
        }, 650L * attempt + slotOffset);
    }

    /**
     * Mobile-first run windows use the viewport supplied by their frame. Desktop scaling stays available
     * for any future wide-window mode, but is not used for the compact phone run workspace.
     */
    private void fitPage() {
        if (this.gone || this.web == null || this.container == null || this.container.getWidth() <= 0) {
            return;
        }
        // Mobile pages fill the cell at a 1:1 scale. Only the desktop layout needs the
        // fixed-width scale-to-fit calculation used on wider displays.
        if (!this.desktopPage) {
            return;
        }
        double density = getResources().getDisplayMetrics().density;
        int phonePx = (int) Math.round(REFERENCE_WIDTH * density);
        int winW = this.container.getWidth();
        // The page is always exactly as wide as the window, so it fills it and never spills to one side.
        // A window at least phone-wide shows the page at its real size; a narrower one shrinks the phone-width
        // page to fit (scaled from its own origin, so the scaled width equals the window width).
        double scale = winW >= phonePx ? 1.0 : winW / (double) phonePx;
        int layoutW = winW >= phonePx ? winW : phonePx;
        int heightPx = (int) Math.round(this.container.getHeight() / scale);
        // Unchanged size: nothing to do. A new layout makes the whole page render again, which is costly.
        if (layoutW == this.fitW && heightPx == this.fitH && scale == this.fitScale) {
            return;
        }
        this.fitW = layoutW;
        this.fitH = heightPx;
        this.fitScale = scale;
        this.web.setLayoutParams(new FrameLayout.LayoutParams(layoutW, heightPx));
        this.web.setPivotX(0f);
        this.web.setPivotY(0f);
        this.web.setScaleX((float) scale);
        this.web.setScaleY((float) scale);
    }

    /**
     * Called by the desktop when this window is minimised (off-screen / not the focused window): the
     * page's rendering and JS timers are paused to save CPU and battery, while the WebView itself, its
     * cookies and its DOM state are kept, so the page is exactly as it was when the window comes back.
     */
    void suspend() {
        if (this.gone || this.web == null) {
            return;
        }
        try {
            this.web.onPause();
            this.web.pauseTimers();
        } catch (Throwable ignored) {
            // Suspending is a best-effort optimisation: it must never stop the window from working.
        }
    }

    /** Called when this window is brought back into view: resumes rendering and JS timers. */
    void resume() {
        if (this.gone || this.web == null) {
            return;
        }
        try {
            this.web.onResume();
            this.web.resumeTimers();
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onDestroy() {
        keepLogin();
        this.gone = true;
        this.handler.removeCallbacksAndMessages(null);
        // A closed window releases its page. A WebView that is only detached keeps the whole page in memory,
        // which adds up quickly when many windows are opened and closed.
        if (this.web != null) {
            try {
                if (this.container != null) {
                    this.container.removeView(this.web);
                }
                this.web.stopLoading();
                this.web.loadUrl("about:blank");
                this.web.destroy();
            } catch (Throwable ignored) {
                // Releasing the page must never stop the window from closing.
            }
        }
        super.onDestroy();
    }

    private String sessionAccount;

    /** Saves the login Facebook refreshed in this window, only for the same user and never a weaker one. */
    private void keepLogin() {
        final String id = this.sessionAccount;
        if (id == null) {
            return;
        }
        final android.content.Context app = getApplicationContext();
        final String capture;
        try {
            capture = SessionManager.captureFrom(ProfileWebs.jarFor(id), Platform.FACEBOOK);
        } catch (RuntimeException e) {
            return;
        }
        BgWork.run(() -> {
            Account stored = AccountStore.get(app).find(id);
            if (stored == null || !Platform.FACEBOOK.loggedIn(capture) || capture.equals(stored.cookies)) {
                return;
            }
            String user = SessionManager.value(capture, "c_user");
            String known = stored.userId != null ? stored.userId : SessionManager.value(stored.cookies, "c_user");
            if (user == null || (known != null && !known.equals(user))
                    || SessionManager.wouldDowngrade(stored.cookies, capture)) {
                return;
            }
            if (AccountStore.get(app).updateSession(id, capture, null)) {
                SessionManager.markSynced(app, id, Platform.FACEBOOK, capture);
            }
        });
    }

    /** Ends a run window once: reports to the desktop, which closes it and opens the next account. */
    private void done(String result) {
        if (this.gone || this.finished || !this.run) {
            return;
        }
        this.finished = true;
        keepLogin();
        DesktopActivity.finishRunWindow(this.winId, result, this.accountId, this.runGeneration);
    }

    /** Reasons that point at the account or its page: the page is flagged, the way a problem page always was. */
    private static boolean flagsAccount(String reason) {
        return "login".equals(reason) || "checkpoint".equals(reason) || "blocked".equals(reason);
    }

    /** Ends a run window that could not finish. Only a Follow counts; the desktop decides what happens next. */
    private void failed(String reason) {
        if (this.gone || this.finished || !this.run) {
            return;
        }
        // The click did not register: reload the page once and try again, before giving up on it.
        if ("not-confirmed".equals(reason) && this.retries < 1) {
            this.retries++;
            this.web.reload();
            return;
        }
        this.finished = true;
        if (flagsAccount(reason)) {
            DesktopActivity.flagRunWindow(this.winId, this.accountId, reason, this.runGeneration);
        } else {
            DesktopActivity.failRunWindow(this.winId, reason, this.accountId, this.runGeneration);
        }
    }

    private void showMessage(String text) {
        TextView message = new TextView(this);
        message.setText(text);
        message.setGravity(Gravity.CENTER);
        setContentView(message);
    }

    /** A secret for this page: only the page's own Follow script is given it, so a frame cannot report a result. */
    private final String afToken = java.util.UUID.randomUUID().toString();

    /** The bridge the Follow script calls: taps and the result. Calls come from a background thread. */
    private final class Bridge {
        @JavascriptInterface
        public void doneSafe(final String result, final String token) {
            // Only a call carrying this page's token counts; a frame without it is ignored.
            if (AccountWebActivity.this.gone || token == null || !AccountWebActivity.this.afToken.equals(token)) {
                return;
            }
            report(result);
        }

        private void report(final String result) {
            final String r = result == null ? "" : result;
            boolean followed = !AccountWebActivity.this.unfollow && "follow".equals(r);
            boolean unfollowed = AccountWebActivity.this.unfollow
                    && ("unfollowed".equals(r) || "not-following".equals(r));
            AccountWebActivity.this.handler.post(new Runnable() {
                @Override
                public void run() {
                    if (followed || unfollowed) {
                        AccountWebActivity.this.done(r);
                    } else {
                        // Anything else (wrong page, login, an error after the click, no confirmation) is
                        // reported with its reason: the desktop flags the page or marks the window as failed.
                        AccountWebActivity.this.failed(r);
                    }
                }
            });
        }

        @JavascriptInterface
        public void tap(double x, double y) {
            AccountWebActivity.this.handler.post(new Runnable() {
                @Override
                public void run() {
                    // Only a Facebook page may receive a synthetic tap. Any other page this WebView
                    // navigates to must not be able to click for the user.
                    if (!AccountWebActivity.this.onFacebookPage()) {
                        return;
                    }
                    // The scale is read on the UI thread, where the WebView may be used.
                    float scale = AccountWebActivity.this.web.getScale();
                    sendTap((float) (x * scale), (float) (y * scale));
                }
            });
        }

        @JavascriptInterface
        public void pointer(double x, double y) {
            // The pointer picture is not drawn inside the desktop yet.
        }

        @JavascriptInterface
        public void clickPointer() {
            // Nothing to do: tap() already presses the button.
        }

        @JavascriptInterface
        public void field(boolean editing) {
            // Keyboard handling is not needed for Follow.
        }

        @JavascriptInterface
        public boolean gate() {
            return true;
        }
    }

    /** True only while the window shows an https page on facebook.com (or a subdomain). Call on the UI thread. */
    private boolean onFacebookPage() {
        try {
            String url = this.web == null ? null : this.web.getUrl();
            android.net.Uri uri = url == null ? null : android.net.Uri.parse(url);
            String host = uri == null ? null : uri.getHost();
            return uri != null && "https".equalsIgnoreCase(uri.getScheme()) && host != null
                    && (host.equalsIgnoreCase("facebook.com") || host.toLowerCase(java.util.Locale.US).endsWith(".facebook.com"));
        } catch (Throwable t) {
            return false;
        }
    }

    private void sendTap(float x, float y) {
        final long t = SystemClock.uptimeMillis();
        press(MotionEvent.ACTION_DOWN, t, t, x, y);
        this.handler.postDelayed(() -> press(MotionEvent.ACTION_UP, t, SystemClock.uptimeMillis(), x, y), 70L);
    }

    private void press(int action, long downAt, long at, float x, float y) {
        if (this.gone || this.web == null) {
            return;
        }
        MotionEvent event = MotionEvent.obtain(downAt, at, action, x, y, 0);
        event.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
        this.web.dispatchTouchEvent(event);
        event.recycle();
    }
}
