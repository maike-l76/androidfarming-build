package app.androidfarming;

import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.DownloadManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Message;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.PermissionRequest;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.Toast;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONObject;
import org.json.JSONTokener;

/* loaded from: classes.dex */
public abstract class BrowserActivity extends BaseActivity {
    private static final String[] APP_HOSTS = {"facebook.com", "fb.com", "fb.me", "fb.watch", "fbcdn.net", "fbsbx.com", "messenger.com", "facebook.net"};
    static final String EXTRA_ID = "id";
    private static final String HOME_DESKTOP = "https://www.facebook.com/";
    private static final String HOME_MOBILE = "https://m.facebook.com/";
    private static final String MESSENGER = "https://www.messenger.com/";
    /** Reads only the page's own id (set by the page screen itself), never a guessed id, plus its title. */
    private static final String PAGE_META_JS = "(function(){var r=null,m=document.querySelector('meta[property=\"al:android:url\"]');if(m){var x=(m.getAttribute('content')||'').match(/fb:\\/\\/page\\/(\\d+)/);if(x)r=x[1];}var t=document.querySelector('meta[property=\"og:title\"]');var n=t?t.getAttribute('content'):document.title;return JSON.stringify({id:r,title:n});})()";
    private static final String PAGE_JS = "(function(){var r=null,m=document.querySelector('meta[property=\"al:android:url\"]');if(m){var x=(m.getAttribute('content')||'').match(/fb:\\/\\/(?:page|profile)\\/(\\d+)/);if(x)r=x[1];}if(!r){var h=document.documentElement.innerHTML,y=h.match(/\"(?:pageID|page_id)\":\"?(\\d{5,})/);if(y)r=y[1];}if(!r){var u=location.search.match(/[?&]id=(\\d+)/);if(u)r=u[1];}var t=document.querySelector('meta[property=\"og:title\"]');var n=t?t.getAttribute('content'):document.title;return JSON.stringify({id:r,title:n});})()";
    private static final int REQ_FILE = 71;
    private static final int REQ_MEDIA = 72;
    private static final int REQ_STORAGE = 73;
    private String accountId;
    private AvatarView chipAvatar;
    private TextView chipName;
    private boolean clearHistoryPending;
    private WebChromeClient.CustomViewCallback customCallback;
    private View customView;
    private boolean desktop;
    private TextView desktopBadge;
    private String desktopUa;
    private String dlDisposition;
    private String dlMime;
    private String dlUa;
    private String dlUrl;
    private boolean errorShown;
    private View errorView;
    private ValueCallback<Uri[]> fileCallback;
    private FrameLayout fullscreenHost;
    private boolean loaderDone;
    private String mobileUa;
    private ImageButton moreBtn;
    private boolean namePrompted;
    private boolean detectingPage;
    private PermissionRequest pendingMedia;
    private ProgressLine progress;
    private String savedCookies;
    private int savedUiFlags;
    private boolean sessionReady;
    private String startUrl;
    private AccountStore store;
    private WebView web;
    private Platform plat = Platform.FACEBOOK;
    private String accountName = "";
    private String currentUrl = "";

    abstract int slot();

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public /* bridge */ /* synthetic */ void setContentView(View view) {
        super.setContentView(view);
    }

    public void openPageSession() {
        String str;
        Account find = this.store.find(this.accountId);
        if (find == null || (str = find.userId) == null) {
            Ui.toast(this, R.string.sign_in_needed);
        } else {
            startPageSession(str, "New page");
        }
    }

    @Override // app.androidfarming.BaseActivity
    public void styleSystemBars() {
        super.styleSystemBars();
    }

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public void onCreate(Bundle bundle) {
        Compat.dataSuffix("acc" + slot());
        super.onCreate(bundle);
        this.store = AccountStore.get(this);
        Account find = this.store.find(getIntent().getStringExtra(EXTRA_ID));
        if (find == null) {
            finishAndRemoveTask();
            return;
        }
        this.accountId = find.id;
        this.plat = find.plat();
        this.accountName = find.name;
        this.desktop = find.desktop;
        this.savedCookies = find.cookies;
        this.persistedCookies = find.cookies;
        this.startUrl = Links.safe(getIntent().getStringExtra("url"));
        if (this.plat == Platform.FACEBOOK) {
            Compat.warmDns();
        }
        try {
            this.web = new WebView(this);
            Compat.webViewStarted = true;
            buildUi();
            configureWebView();
            clearHttpCache();
            updateChip();
            setTaskDescription(new ActivityManager.TaskDescription(this.accountName));
            this.store.touch(this.accountId);
            startSession(find.cookies);
        } catch (Throwable th) {
            Ui.toast(this, R.string.webview_missing);
            finish();
        }
    }

    @Override // android.app.Activity
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        String stringExtra = intent.getStringExtra(EXTRA_ID);
        if (stringExtra != null && !stringExtra.equals(this.accountId)) {
            setIntent(intent);
            recreate();
        } else if (this.accountId != null) {
            this.store.touch(this.accountId);
            // The window is already open: a target link sent to it must still be opened.
            String target = Links.safe(intent.getStringExtra("url"));
            if (target != null && this.web != null) {
                hideError();
                this.web.loadUrl(Links.forMode(target, this.desktop));
            }
        }
    }

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public void onResume() {
        super.onResume();
        if (this.web != null) {
            Account find = this.store.find(this.accountId);
            if (find == null) {
                finishAndRemoveTask();
                return;
            }
            if (!find.name.equals(this.accountName)) {
                this.accountName = find.name;
                updateChip();
                setTaskDescription(new ActivityManager.TaskDescription(this.accountName));
            }
            applyDataSaver();
            this.web.onResume();
        }
    }

    @Override // android.app.Activity, android.content.ComponentCallbacks
    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        updateChipWidth();
    }

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public void onPause() {
        if (this.web != null) {
            saveSession();
            this.web.onPause();
            // Cache only (pages and images). Cookies and login data stay, so the account remains signed in.
            clearHttpCache();
        }
        super.onPause();
    }

    /**
     * Clears this browser's HTTP cache automatically (at open and when leaving). Cookies, saved
     * logins and local storage are left untouched, so every account stays signed in.
     */
    private void clearHttpCache() {
        try {
            if (this.web != null) {
                this.web.clearCache(true);
            }
        } catch (Throwable ignored) {
            // A cache that cannot be cleared must never stop the browser.
        }
    }

    @Override // android.app.Activity
    protected void onDestroy() {
        if (isFinishing() && this.web != null) {
            SessionManager.wipe(this, "acc" + slot(), null);
        }
        if (this.fileCallback != null) {
            this.fileCallback.onReceiveValue(null);
            this.fileCallback = null;
        }
        if (this.web != null) {
            ViewGroup viewGroup = (ViewGroup) this.web.getParent();
            if (viewGroup != null) {
                viewGroup.removeView(this.web);
            }
            this.web.stopLoading();
            this.web.destroy();
            this.web = null;
        }
        super.onDestroy();
    }

    @Override // android.app.Activity
    public void onBackPressed() {
        if (this.customView != null) {
            exitFullscreen();
        } else if (this.web != null && !this.errorShown && this.web.canGoBack()) {
            this.web.goBack();
        } else {
            goHome();
        }
    }

    public void goHome() {
        Intent intent = new Intent(this, (Class<?>) MainActivity.class);
        intent.addFlags(872415232);
        startActivity(intent);
    }

    @Override // app.androidfarming.BaseActivity
    protected boolean holdLoading() {
        return true;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void releaseLoader() {
        if (!this.loaderDone) {
            this.loaderDone = true;
            hideLoading();
        }
    }

    private void buildUi() {
        FrameLayout frameLayout = new FrameLayout(this);
        frameLayout.setBackgroundColor(Ui.color(this, R.color.bg));
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        linearLayout.addView(buildTopBar(), new LinearLayout.LayoutParams(-1, Ui.dp(this, 56.0f)));
        FrameLayout frameLayout2 = new FrameLayout(this);
        this.web.setBackgroundColor(Ui.color(this, R.color.bg));
        frameLayout2.addView(this.web, new FrameLayout.LayoutParams(-1, -1));
        this.progress = new ProgressLine(this);
        frameLayout2.addView(this.progress, new FrameLayout.LayoutParams(-1, Ui.dp(this, 3.0f)));
        this.errorView = buildErrorView();
        this.errorView.setVisibility(8);
        frameLayout2.addView(this.errorView, new FrameLayout.LayoutParams(-1, -1));
        linearLayout.addView(frameLayout2, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        frameLayout.addView(linearLayout, new FrameLayout.LayoutParams(-1, -1));
        this.fullscreenHost = new FrameLayout(this);
        this.fullscreenHost.setBackgroundColor(-16777216);
        this.fullscreenHost.setVisibility(8);
        frameLayout.addView(this.fullscreenHost, new FrameLayout.LayoutParams(-1, -1));
        setContentView(frameLayout);
    }

    private View buildTopBar() {
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        linearLayout.setBackgroundColor(Ui.color(this, R.color.surface));
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setOrientation(0);
        linearLayout2.setGravity(16);
        linearLayout2.setPadding(Ui.dp(this, 4.0f), 0, Ui.dp(this, 4.0f), 0);
        ImageButton iconButton = Ui.iconButton(this, R.drawable.ic_back, R.string.back, R.color.text);
        iconButton.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.BrowserActivity.1
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                BrowserActivity.this.goHome();
            }
        });
        linearLayout2.addView(iconButton);
        LinearLayout linearLayout3 = new LinearLayout(this);
        linearLayout3.setOrientation(0);
        linearLayout3.setGravity(16);
        linearLayout3.setClickable(true);
        linearLayout3.setPadding(Ui.dp(this, 5.0f), Ui.dp(this, 5.0f), Ui.dp(this, 10.0f), Ui.dp(this, 5.0f));
        linearLayout3.setBackground(Ui.ripple(this, Ui.shape(Ui.color(this, R.color.chip), Ui.dp(this, 20.0f)), 20.0f));
        this.chipAvatar = new AvatarView(this);
        linearLayout3.addView(this.chipAvatar, new LinearLayout.LayoutParams(Ui.dp(this, 32.0f), Ui.dp(this, 32.0f)));
        this.chipName = Ui.text(this, "", 15.0f, R.color.text, true);
        this.chipName.setSingleLine(true);
        this.chipName.setEllipsize(TextUtils.TruncateAt.END);
        updateChipWidth();
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
        layoutParams.leftMargin = Ui.dp(this, 8.0f);
        layoutParams.rightMargin = Ui.dp(this, 2.0f);
        linearLayout3.addView(this.chipName, layoutParams);
        linearLayout3.addView(Ui.icon(this, R.drawable.ic_chevron_down, 18, R.color.muted));
        linearLayout3.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.BrowserActivity.2
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                BrowserActivity.this.showSwitcher();
            }
        });
        linearLayout2.addView(linearLayout3);
        this.desktopBadge = Ui.text(this, getString(R.string.desktop_badge), 11.0f, R.color.primary_text, true);
        this.desktopBadge.setPadding(Ui.dp(this, 8.0f), Ui.dp(this, 3.0f), Ui.dp(this, 8.0f), Ui.dp(this, 3.0f));
        this.desktopBadge.setBackground(Ui.shape(Ui.color(this, R.color.primary_soft), Ui.dp(this, 10.0f)));
        this.desktopBadge.setVisibility(this.desktop ? 0 : 8);
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-2, -2);
        layoutParams2.leftMargin = Ui.dp(this, 8.0f);
        linearLayout2.addView(this.desktopBadge, layoutParams2);
        updateChipWidth();
        linearLayout2.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1.0f));
        ImageButton iconButton2 = Ui.iconButton(this, R.drawable.ic_refresh, R.string.refresh, R.color.text);
        iconButton2.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.BrowserActivity.3
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                BrowserActivity.this.reload();
            }
        });
        linearLayout2.addView(iconButton2);
        this.moreBtn = Ui.iconButton(this, R.drawable.ic_more, R.string.more, R.color.text);
        this.moreBtn.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.BrowserActivity.4
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                BrowserActivity.this.showMenu();
            }
        });
        linearLayout2.addView(this.moreBtn);
        linearLayout.addView(linearLayout2, new LinearLayout.LayoutParams(-1, Ui.dp(this, 55.0f)));
        linearLayout.addView(Ui.divider(this));
        return linearLayout;
    }

    private View buildErrorView() {
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        linearLayout.setGravity(17);
        linearLayout.setClickable(true);
        linearLayout.setBackgroundColor(Ui.color(this, R.color.bg));
        int dp = Ui.dp(this, 32.0f);
        linearLayout.setPadding(dp, dp, dp, dp);
        FrameLayout frameLayout = new FrameLayout(this);
        frameLayout.setBackground(Ui.shape(Ui.color(this, R.color.primary_soft), Ui.dp(this, 44.0f)));
        frameLayout.addView(Ui.icon(this, R.drawable.ic_alert, 40, R.color.primary_text), new FrameLayout.LayoutParams(Ui.dp(this, 40.0f), Ui.dp(this, 40.0f), 17));
        linearLayout.addView(frameLayout, new LinearLayout.LayoutParams(Ui.dp(this, 88.0f), Ui.dp(this, 88.0f)));
        TextView text = Ui.text(this, getString(R.string.error_title), 19.0f, R.color.text, true);
        text.setGravity(17);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
        layoutParams.topMargin = Ui.dp(this, 22.0f);
        linearLayout.addView(text, layoutParams);
        TextView text2 = Ui.text(this, getString(R.string.error_body), 15.0f, R.color.muted, false);
        text2.setGravity(17);
        text2.setLineSpacing(0.0f, 1.2f);
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-2, -2);
        layoutParams2.topMargin = Ui.dp(this, 8.0f);
        linearLayout.addView(text2, layoutParams2);
        TextView primaryButton = Ui.primaryButton(this, getString(R.string.try_again), R.color.primary);
        primaryButton.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.BrowserActivity.5
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                BrowserActivity.this.reload();
            }
        });
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(-2, -2);
        layoutParams3.topMargin = Ui.dp(this, 24.0f);
        linearLayout.addView(primaryButton, layoutParams3);
        return linearLayout;
    }

    private void updateChipWidth() {
        if (this.chipName != null) {
            DisplayMetrics displayMetrics = getResources().getDisplayMetrics();
            boolean z = this.desktop && ((float) displayMetrics.widthPixels) / displayMetrics.density >= 400.0f;
            if (this.desktopBadge != null) {
                this.desktopBadge.setVisibility(z ? 0 : 8);
            }
            this.chipName.setMaxWidth(Math.max(Ui.dp(this, 48.0f), displayMetrics.widthPixels - Ui.dp(this, (z ? 76 : 0) + 223)));
        }
    }

    public void updateChip() {
        if (this.chipAvatar != null) {
            this.chipAvatar.bind(this.accountId, this.accountName, null);
            String shortUrl = Ui.shortUrl(this.currentUrl);
            TextView textView = this.chipName;
            if (shortUrl.isEmpty()) {
                shortUrl = this.accountName;
            }
            textView.setText(shortUrl);
        }
    }

    private static String displayUrl(String str) {
        if (str == null || str.isEmpty() || str.startsWith("about:")) {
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
            return host + path;
        } catch (Exception e) {
            return "";
        }
    }

    public void setCurrentUrl(String str) {
        if (str != null && !str.startsWith("about:")) {
            this.currentUrl = str;
            updateChip();
        }
    }

    public void showError() {
        releaseLoader();
        this.errorShown = true;
        this.errorView.setVisibility(0);
        this.progress.setProgress(0);
    }

    public void hideError() {
        this.errorShown = false;
        this.errorView.setVisibility(8);
    }

    private void configureWebView() {
        WebSettings settings = this.web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setCacheMode(-1);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setGeolocationEnabled(false);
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
        settings.setMixedContentMode(1);
        settings.setSupportMultipleWindows(true);
        settings.setOffscreenPreRaster(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(true);
        Compat.safeBrowsing(settings);
        WebView.setWebContentsDebuggingEnabled(false);
        String userAgentString = settings.getUserAgentString();
        this.mobileUa = userAgentString.replace("; wv", "").replace(" Version/4.0", "");
        Matcher matcher = Pattern.compile("Chrome/([0-9.]+)").matcher(userAgentString);
        this.desktopUa = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/" + (matcher.find() ? matcher.group(1) : "124.0.0.0") + " Safari/537.36";
        applyUserAgent();
        applyDataSaver();
        this.web.setOverScrollMode(2);
        CookieManager cookieManager = CookieManager.getInstance();
        cookieManager.setAcceptCookie(true);
        cookieManager.setAcceptThirdPartyCookies(this.web, true);
        this.web.setWebViewClient(new WebViewClient() { // from class: app.androidfarming.BrowserActivity.6
            @Override // android.webkit.WebViewClient
            public boolean shouldOverrideUrlLoading(WebView webView, String str) {
                return BrowserActivity.this.handleUrl(str);
            }

            @Override // android.webkit.WebViewClient
            public void onPageStarted(WebView webView, String str, Bitmap bitmap) {
                BrowserActivity.this.setCurrentUrl(str);
                if (str != null && !str.startsWith("about:")) {
                    BrowserActivity.this.hideError();
                }
            }

            @Override // android.webkit.WebViewClient
            public void onPageFinished(WebView webView, String str) {
                BrowserActivity.this.setCurrentUrl(str);
                BrowserActivity.this.onLoaded(str);
            }

            @Override // android.webkit.WebViewClient
            public void doUpdateVisitedHistory(WebView webView, String str, boolean z) {
                BrowserActivity.this.setCurrentUrl(str);
            }

            @Override // android.webkit.WebViewClient
            public void onReceivedError(WebView webView, WebResourceRequest webResourceRequest, WebResourceError webResourceError) {
                if (webResourceRequest.isForMainFrame() && BrowserActivity.isNetworkError(webResourceError.getErrorCode())) {
                    BrowserActivity.this.showError();
                }
            }

            @Override // android.webkit.WebViewClient
            public boolean onRenderProcessGone(WebView webView, RenderProcessGoneDetail renderProcessGoneDetail) {
                if (BrowserActivity.this.web == webView) {
                    ViewGroup viewGroup = (ViewGroup) BrowserActivity.this.web.getParent();
                    if (viewGroup != null) {
                        viewGroup.removeView(BrowserActivity.this.web);
                    }
                    BrowserActivity.this.web.destroy();
                    BrowserActivity.this.web = null;
                    BrowserActivity.this.sessionReady = false;
                    BrowserActivity.this.recreate();
                }
                return true;
            }
        });
        this.web.setWebChromeClient(new WebChromeClient() { // from class: app.androidfarming.BrowserActivity.7
            @Override // android.webkit.WebChromeClient
            public void onProgressChanged(WebView webView, int i) {
                ProgressLine progressLine = BrowserActivity.this.progress;
                if (i >= 70) {
                    BrowserActivity.this.releaseLoader();
                }
                if (i >= 100) {
                    i = 0;
                }
                progressLine.setProgress(i);
            }

            @Override // android.webkit.WebChromeClient
            public void onPermissionRequest(final PermissionRequest permissionRequest) {
                BrowserActivity.this.runOnUiThread(new Runnable() { // from class: app.androidfarming.BrowserActivity.7.1
                    @Override // java.lang.Runnable
                    public void run() {
                        BrowserActivity.this.askMedia(permissionRequest);
                    }
                });
            }

            @Override // android.webkit.WebChromeClient
            public void onPermissionRequestCanceled(PermissionRequest permissionRequest) {
                if (BrowserActivity.this.pendingMedia == permissionRequest) {
                    BrowserActivity.this.pendingMedia = null;
                }
            }

            @Override // android.webkit.WebChromeClient
            public boolean onShowFileChooser(WebView webView, ValueCallback<Uri[]> valueCallback, WebChromeClient.FileChooserParams fileChooserParams) {
                if (BrowserActivity.this.fileCallback != null) {
                    BrowserActivity.this.fileCallback.onReceiveValue(null);
                }
                BrowserActivity.this.fileCallback = valueCallback;
                try {
                    BrowserActivity.this.startActivityForResult(fileChooserParams.createIntent(), BrowserActivity.REQ_FILE);
                } catch (Exception e) {
                    BrowserActivity.this.fileCallback = null;
                    valueCallback.onReceiveValue(null);
                }
                return true;
            }

            @Override // android.webkit.WebChromeClient
            public boolean onCreateWindow(WebView webView, boolean z, boolean z2, Message message) {
                WebView webView2 = new WebView(BrowserActivity.this);
                webView2.setWebViewClient(new WebViewClient() { // from class: app.androidfarming.BrowserActivity.7.2
                    @Override // android.webkit.WebViewClient
                    public boolean shouldOverrideUrlLoading(final WebView webView3, String str) {
                        // Only real https pages go into the main view; about:, blob: and data: popups are ignored.
                        if (!BrowserActivity.this.handleUrl(str) && BrowserActivity.this.web != null && BrowserActivity.isHttps(str)) {
                            BrowserActivity.this.web.loadUrl(str);
                        }
                        webView3.post(new Runnable() { // from class: app.androidfarming.BrowserActivity.7.2.1
                            @Override // java.lang.Runnable
                            public void run() {
                                webView3.destroy();
                            }
                        });
                        return true;
                    }
                });
                ((WebView.WebViewTransport) message.obj).setWebView(webView2);
                message.sendToTarget();
                return true;
            }

            @Override // android.webkit.WebChromeClient
            public void onShowCustomView(View view, WebChromeClient.CustomViewCallback customViewCallback) {
                if (BrowserActivity.this.customView == null) {
                    BrowserActivity.this.customView = view;
                    BrowserActivity.this.customCallback = customViewCallback;
                    BrowserActivity.this.fullscreenHost.addView(view, new FrameLayout.LayoutParams(-1, -1));
                    BrowserActivity.this.fullscreenHost.setVisibility(0);
                    BrowserActivity.this.savedUiFlags = BrowserActivity.this.getWindow().getDecorView().getSystemUiVisibility();
                    BrowserActivity.this.getWindow().getDecorView().setSystemUiVisibility(5894);
                    return;
                }
                customViewCallback.onCustomViewHidden();
            }

            @Override // android.webkit.WebChromeClient
            public void onHideCustomView() {
                BrowserActivity.this.exitFullscreen();
            }

            @Override // android.webkit.WebChromeClient
            public Bitmap getDefaultVideoPoster() {
                return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
            }
        });
        this.web.setDownloadListener(new DownloadListener() { // from class: app.androidfarming.BrowserActivity.8
            @Override // android.webkit.DownloadListener
            public void onDownloadStart(String str, String str2, String str3, String str4, long j) {
                BrowserActivity.this.startDownload(str, str2, str3, str4);
            }
        });
    }

    public void exitFullscreen() {
        if (this.customView != null) {
            this.fullscreenHost.removeView(this.customView);
            this.fullscreenHost.setVisibility(8);
            this.customView = null;
            getWindow().getDecorView().setSystemUiVisibility(this.savedUiFlags);
            if (this.customCallback != null) {
                this.customCallback.onCustomViewHidden();
                this.customCallback = null;
            }
        }
    }

    private void applyUserAgent() {
        WebSettings settings = this.web.getSettings();
        settings.setUserAgentString(this.desktop ? this.desktopUa : this.mobileUa);
        settings.setUseWideViewPort(this.desktop);
        settings.setLoadWithOverviewMode(this.desktop);
    }

    private void applyDataSaver() {
        boolean dataSaver = Prefs.dataSaver(this);
        WebSettings settings = this.web.getSettings();
        settings.setLoadsImagesAutomatically(!dataSaver);
        settings.setBlockNetworkImage(dataSaver);
    }

    public String homeUrl() {
        return this.desktop ? this.plat.homeDesktop : this.plat.homeMobile;
    }

    public void reload() {
        if (this.web != null) {
            hideError();
            String url = this.web.getUrl();
            if (url != null && !url.startsWith("about:")) {
                this.web.reload();
            } else {
                this.web.loadUrl(homeUrl());
            }
        }
    }

    public static boolean isNetworkError(int i) {
        return i == -2 || i == -6 || i == -8 || i == -7 || i == -11;
    }

    public boolean handleUrl(String str) {
        Uri parse;
        String scheme;
        if (str == null || (scheme = (parse = Uri.parse(str)).getScheme()) == null) {
            return false;
        }
        String lowerCase = scheme.toLowerCase(Locale.US);
        if (lowerCase.equals("https")) {
            String lowerCase2 = parse.getHost() == null ? "" : parse.getHost().toLowerCase(Locale.US);
            if (lowerCase2.equals("l.facebook.com") || lowerCase2.equals("lm.facebook.com") || lowerCase2.equals("l.instagram.com")) {
                String queryParameter = parse.getQueryParameter("u");
                String target = Links.safe(queryParameter);
                if (target == null || !target.startsWith("https://")) {
                    return false;
                }
                openExternal(target);
                return true;
            }
            if (isAppHost(lowerCase2)) {
                return false;
            }
            openExternal(str);
            return true;
        }
        if (lowerCase.equals("http")) {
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

    private boolean isAppHost(String str) {
        return this.plat.isAppHost(str);
    }

    public void openExternal(String str) {
        try {
            Intent intent = new Intent("android.intent.action.VIEW", Uri.parse(str));
            intent.addCategory("android.intent.category.BROWSABLE");
            startActivity(intent);
        } catch (Exception e) {
            Ui.toast(this, R.string.no_browser);
        }
    }

    private void startSession(final String str) {
        if (this.web != null) {
            this.sessionReady = false;
            this.namePrompted = false;
            hideError();
            this.web.stopLoading();
            final String str2 = "acc" + slot();
            if (SessionManager.canResume(this, str2, this.accountId, str, this.plat)) {
                this.sessionReady = true;
                this.clearHistoryPending = true;
                this.web.loadUrl(this.startUrl != null ? Links.forMode(this.startUrl, this.desktop) : homeUrl());
            } else {
                SessionManager.clearOwner(this, str2);
                this.web.loadUrl("about:blank");
                SessionManager.restore(this.plat, str, new Runnable() { // from class: app.androidfarming.BrowserActivity.9
                    @Override // java.lang.Runnable
                    public void run() {
                        String homeUrl;
                        if (BrowserActivity.this.web != null) {
                            if (str != null) {
                                SessionManager.markOwner(BrowserActivity.this, str2, BrowserActivity.this.accountId);
                            }
                            BrowserActivity.this.sessionReady = true;
                            BrowserActivity.this.clearHistoryPending = true;
                            WebView webView = BrowserActivity.this.web;
                            if (BrowserActivity.this.startUrl != null) {
                                homeUrl = Links.forMode(BrowserActivity.this.startUrl, BrowserActivity.this.desktop);
                            } else {
                                homeUrl = BrowserActivity.this.homeUrl();
                            }
                            webView.loadUrl(homeUrl);
                        }
                    }
                });
            }
        }
    }

    private boolean healTried;
    /** Cookies last written to the account store (null = signed out). Writes are compared against this, not the in-memory copy. */
    private String persistedCookies;
    private long lastSessionWrite;
    /** While a page keeps loading, routine cookie refreshes are written at most this often. Logins, sign-outs and pausing write at once. */
    private static final long SESSION_WRITE_GAP_MS = 15000L;

    private void saveSession() {
        saveSession(false);
    }

    private void saveSession(boolean fromLoad) {
        if (this.web != null && this.sessionReady) {
            String capture = SessionManager.capture(this.plat);
            boolean hadLogin = this.savedCookies != null && this.plat.loggedIn(this.savedCookies);
            boolean hasLogin = this.plat.loggedIn(capture);
            if (hasLogin) {
                this.healTried = false;
            } else if (hadLogin) {
                // The login cookie vanished from the WebView. Never overwrite the saved
                // login with an empty/logged-out capture right away: try to bring the
                // saved session back once. Only if it is still logged out after that
                // (the server really ended the session) is the logged-out state saved.
                if (!this.healTried) {
                    if (fromLoad) {
                        this.healTried = true;
                        healSession();
                    }
                    return;
                }
            }
            String next = capture.length() == 0 ? null : capture;
            this.savedCookies = next;
            if (!java.util.Objects.equals(next, this.persistedCookies)) {
                // Logins, sign-outs and pausing are written at once. Routine refreshes while a page loads
                // are written at most every 15 seconds; the next pause writes whatever is still pending.
                boolean urgent = !fromLoad || !hasLogin || !hadLogin;
                long now = System.currentTimeMillis();
                if (urgent || now - this.lastSessionWrite >= SESSION_WRITE_GAP_MS) {
                    this.lastSessionWrite = now;
                    this.persistedCookies = next;
                    final String id = this.accountId;
                    final String userId = SessionManager.value(capture, this.plat.userCookie);
                    // The write touches the encrypted account file: keep it off the UI thread.
                    BgWork.run(() -> this.store.updateSession(id, next, userId));
                }
            }
            CookieManager.getInstance().flush();
        }
    }

    private void healSession() {
        Account latest = this.store.find(this.accountId);
        if (latest != null && latest.cookies != null && this.plat.loggedIn(latest.cookies)) {
            this.savedCookies = latest.cookies;
        }
        final String cookies = this.savedCookies;
        final String url = this.web == null ? null : this.web.getUrl();
        final String str2 = "acc" + slot();
        this.sessionReady = false;
        SessionManager.restore(this.plat, cookies, new Runnable() { // from class: app.androidfarming.BrowserActivity.heal
            @Override // java.lang.Runnable
            public void run() {
                if (BrowserActivity.this.web != null) {
                    SessionManager.markOwner(BrowserActivity.this, str2, BrowserActivity.this.accountId);
                    BrowserActivity.this.sessionReady = true;
                    BrowserActivity.this.web.loadUrl((url == null || url.startsWith("about:")) ? BrowserActivity.this.homeUrl() : url);
                }
            }
        });
    }

    public void onLoaded(String str) {
        Account find;
        releaseLoader();
        this.progress.setProgress(0);
        if (this.web != null && str != null && !str.startsWith("about:")) {
            if (this.clearHistoryPending) {
                this.clearHistoryPending = false;
                this.web.clearHistory();
            }
            // Decide before the session is saved: saving the session must not hide a new page from detection.
            Account beforeSave = this.store.find(this.accountId);
            boolean detectPage = beforeSave != null && (beforeSave.draft || isPlaceholderPage(beforeSave));
            saveSession(true);
            if (!isFinishing() && this.savedCookies != null && this.plat.loggedIn(this.savedCookies) && detectPage) {
                autoDetectPage();
            } else if (!this.namePrompted && !isFinishing() && this.savedCookies != null && this.plat.loggedIn(this.savedCookies) && (find = this.store.find(this.accountId)) != null && !find.named && !find.draft) {
                this.namePrompted = true;
                Dialogs.rename(this, find, true, new Runnable() { // from class: app.androidfarming.BrowserActivity.10
                    @Override // java.lang.Runnable
                    public void run() {
                        Account find2 = BrowserActivity.this.store.find(BrowserActivity.this.accountId);
                        if (find2 != null) {
                            BrowserActivity.this.accountName = find2.name;
                        }
                        BrowserActivity.this.updateChip();
                        BrowserActivity.this.setTaskDescription(new ActivityManager.TaskDescription(BrowserActivity.this.accountName));
                    }
                });
            }
        }
    }

    private static boolean isPlaceholderPage(Account account) {
        return AccountStore.isPlaceholder(account);
    }

    private void autoDetectPage() {
        if (this.web == null || this.detectingPage) {
            return;
        }
        this.detectingPage = true;
        this.web.evaluateJavascript(PAGE_META_JS, new ValueCallback<String>() { // from class: app.androidfarming.BrowserActivity.20
            @Override // android.webkit.ValueCallback
            public void onReceiveValue(String str) {
                BrowserActivity.this.detectingPage = false;
                BrowserActivity.this.adoptDetectedPage(str);
            }
        });
    }

    private void adoptDetectedPage(String str) {
        String pageId = null;
        try {
            Object nextValue = new JSONTokener(str).nextValue();
            if (nextValue instanceof String) {
                JSONObject jSONObject = new JSONObject((String) nextValue);
                pageId = jSONObject.isNull(EXTRA_ID) ? null : jSONObject.optString(EXTRA_ID);
            }
        } catch (Exception e) {
            return;
        }
        if (pageId == null || !pageId.matches("\\d{5,}")) {
            // The page's own screen may not show its id; the session cookie holds the page it acts as.
            pageId = actingPageId();
        }
        if (pageId == null) {
            return;
        }
        Account current = this.store.find(this.accountId);
        if (current != null && pageId.equals(current.userId)) {
            return;
        }
        if (current != null && current.draft) {
            // A new session asks the user to save the page it found. Save is the only way out.
            Account existing = existingPage(current, pageId);
            if (existing != null) {
                showAlreadyAdded(current, existing);
            } else {
                askToSaveDraft(pageId);
            }
            return;
        }
        if (this.store.adoptPage(this.accountId, pageId, "Page " + pageId)) {
            Account updated = this.store.find(this.accountId);
            if (updated != null) {
                this.accountName = updated.name;
                updateChip();
                setTaskDescription(new ActivityManager.TaskDescription(this.accountName));
            }
        }
    }

    private boolean savePrompting;

    /** Shows the page id and asks the user to save it. Only Save closes it, and Save saves the page. */
    private void askToSaveDraft(final String pageId) {
        if (this.savePrompting || isFinishing()) {
            return;
        }
        this.savePrompting = true;
        new AlertDialog.Builder(this)
                .setTitle(R.string.menu_page_session)
                .setMessage("Page ID: " + pageId + "\n\nSave this page?")
                .setCancelable(false)
                .setPositiveButton(R.string.save, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialogInterface, int i) {
                        BrowserActivity.this.savePrompting = false;
                        BrowserActivity.this.saveDraft(pageId);
                    }
                })
                .show();
    }

    private void saveDraft(String pageId) {
        if (this.store.adoptPage(this.accountId, pageId, "Page " + pageId)) {
            Account saved = this.store.find(this.accountId);
            if (saved != null) {
                this.accountName = saved.name;
                updateChip();
                setTaskDescription(new ActivityManager.TaskDescription(this.accountName));
            }
            Toast.makeText(this, R.string.save_page_done, Toast.LENGTH_LONG).show();
        } else {
            // Not saved: the draft stays and the save prompt comes back on the next load.
            this.savePrompting = false;
            Toast.makeText(this, "Could not save this page. Try again.", Toast.LENGTH_LONG).show();
        }
    }

    /** "Save this page" in the menu: saves the page this session shows, in the same format as any saved page. */
    private void savePageNow() {
        if (this.web == null) {
            Ui.toast(this, R.string.page_not_found);
            return;
        }
        this.web.evaluateJavascript(PAGE_JS, new ValueCallback<String>() {
            @Override
            public void onReceiveValue(String str) {
                BrowserActivity.this.savePageFrom(str);
            }
        });
    }

    /** The page this session acts as, from its session cookie (set when the user switches to a page). */
    private String actingPageId() {
        String cookies = this.savedCookies;
        if (cookies == null) {
            return null;
        }
        String value = SessionManager.value(cookies, "i_user");
        return (value != null && value.matches("\\d{5,}")) ? value : null;
    }

    private void savePageFrom(String str) {
        String pageId = pageIdFrom(str);
        if (pageId == null || !pageId.matches("\\d{5,}")) {
            pageId = actingPageId();
        }
        if (pageId == null || !pageId.matches("\\d{5,}")) {
            Ui.toast(this, R.string.page_not_found);
            return;
        }
        Account current = this.store.find(this.accountId);
        if (current == null) {
            Ui.toast(this, R.string.sign_in_needed);
            return;
        }
        Account existing = existingPage(current, pageId);
        if (current.draft) {
            if (existing != null) {
                showAlreadyAdded(current, existing);
            } else {
                saveDraft(pageId);
            }
            return;
        }
        if (existing != null) {
            if (existing.id.equals(current.id)) {
                Ui.toast(this, R.string.save_page_exists);
            } else {
                showAlreadyAdded(null, existing);
            }
            return;
        }
        if (this.store.createPage(current, pageId, "Page " + pageId) == null) {
            Ui.toast(this, R.string.account_limit);
        } else {
            Ui.toast(this, R.string.save_page_done);
        }
    }

    /** The saved page with this id under the same login as the session, or null. */
    private Account existingPage(Account current, String pageId) {
        String parent = (current.isPage() && current.parentId != null) ? current.parentId : current.id;
        for (Account a : this.store.all()) {
            if (a.isPage() && pageId.equals(a.pageId) && parent.equals(a.parentId)) {
                return a;
            }
        }
        return null;
    }

    /** The page is already added: offers to open its own saved session instead of adding it twice. */
    private void showAlreadyAdded(final Account unsaved, final Account existing) {
        if (isFinishing()) {
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.menu_page_session)
                .setMessage(R.string.page_already_added)
                .setCancelable(false)
                .setPositiveButton(R.string.open_existing_page, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialogInterface, int i) {
                        if (unsaved != null) {
                            BrowserActivity.this.store.remove(unsaved.id);
                        }
                        Browsers.open(BrowserActivity.this, existing);
                        BrowserActivity.this.finish();
                    }
                })
                .show();
    }

    /** The page id from a page-info result (a JSON string holding {"id": ..., "title": ...}), or null. */
    private static String pageIdFrom(String str) {
        try {
            Object nextValue = new JSONTokener(str).nextValue();
            if (nextValue instanceof String) {
                JSONObject jSONObject = new JSONObject((String) nextValue);
                return jSONObject.isNull(EXTRA_ID) ? null : jSONObject.optString(EXTRA_ID);
            }
        } catch (Exception e) {
            // not a page
        }
        return null;
    }

    /** Opens this account's login codes from the browser; the app PIN is asked first when one is set. */
    private void openAuthenticator() {
        AuthenticatorActivity.open(this, this.accountId);
    }

    /** The page menu: grouped actions in one sheet, in the app's style. Each action is the one the old popup ran. */
    public void showMenu() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 22.0f), Ui.dp(this, 8.0f), Ui.dp(this, 22.0f), Ui.dp(this, 24.0f));
        box.addView(Ui.text(this, this.accountName, Ui.TEXT_TITLE, R.color.text, true));
        boolean signedIn = this.savedCookies != null && this.plat.loggedIn(this.savedCookies);
        box.addView(Ui.text(this, getString(signedIn ? R.string.session_signed_in : R.string.session_signed_out),
                Ui.TEXT_SMALL, signedIn ? R.color.success : R.color.muted, false));
        final Dialog[] holder = new Dialog[1];

        box.addView(Ui.sectionTitle(this, getString(R.string.menu_section_page)));
        menuRow(box, holder, R.string.menu_page_session, R.color.text, () -> openPageSession());
        menuRow(box, holder, R.string.menu_save_page, R.color.text, () -> savePageNow());
        menuRow(box, holder, R.string.menu_copy_link, R.color.text, () -> copyLink());
        menuRow(box, holder, R.string.menu_share_link, R.color.text, () -> shareLink());
        menuRow(box, holder, R.string.menu_save_link, R.color.text, () -> saveCurrentLink());
        menuRow(box, holder, R.string.menu_saved_links, R.color.text, () -> showTargetLinks());
        menuRow(box, holder, R.string.page_control_open_browser, R.color.text, () -> {
            if (currentUrl() != null) {
                openExternal(currentUrl());
            }
        });

        box.addView(Ui.sectionTitle(this, getString(R.string.menu_section_account)));
        menuRow(box, holder, R.string.switch_account, R.color.text, () -> showSwitcher());
        menuRow(box, holder, R.string.menu_authenticator, R.color.text, () -> openAuthenticator());
        menuRow(box, holder, R.string.menu_rename, R.color.text, () -> renameCurrent());
        menuRow(box, holder, R.string.menu_settings, R.color.text,
                () -> startActivity(new Intent(this, (Class<?>) SettingsActivity.class)));

        box.addView(Ui.sectionTitle(this, getString(R.string.menu_section_session)));
        menuRow(box, holder, this.desktop ? R.string.menu_mobile_site : R.string.menu_desktop_site, R.color.text, () -> toggleDesktop());
        menuRow(box, holder, R.string.menu_sign_out, R.color.text, () -> signOut());
        menuRow(box, holder, R.string.menu_remove, R.color.danger, () -> removeCurrent());

        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.addView(box);
        holder[0] = Ui.sheet(this, scroll);
        holder[0].show();
    }

    private void menuRow(LinearLayout box, final Dialog[] holder, int labelRes, int colorRes, final Runnable action) {
        TextView row = Ui.text(this, getString(labelRes), Ui.TEXT_LARGE, colorRes, false);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setMinHeight(Ui.dp(this, 50.0f));
        row.setPadding(Ui.dp(this, 4.0f), 0, Ui.dp(this, 4.0f), 0);
        row.setBackground(Ui.ripple(this, null, Ui.RADIUS_CARD));
        row.setClickable(true);
        row.setOnClickListener(v -> {
            holder[0].dismiss();
            action.run();
        });
        box.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    /** Asks first, then signs this account out on this phone. The account and its pages stay. */
    public void signOut() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 20.0f);
        box.setPadding(pad, pad, pad, pad);
        box.addView(Ui.text(this, getString(R.string.sign_out_title), Ui.TEXT_HEADLINE, R.color.text, true));
        LinearLayout.LayoutParams bodyParams = new LinearLayout.LayoutParams(-1, -2);
        bodyParams.topMargin = Ui.dp(this, 8.0f);
        box.addView(Ui.text(this, getString(R.string.sign_out_body), Ui.TEXT_BODY, R.color.muted, false), bodyParams);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        TextView cancel = Ui.textButton(this, getString(R.string.cancel), R.color.muted);
        TextView ok = Ui.primaryButton(this, getString(R.string.sign_out_ok), R.color.danger);
        row.addView(cancel, new LinearLayout.LayoutParams(0, -2, 1.0f));
        LinearLayout.LayoutParams okParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
        okParams.leftMargin = Ui.dp(this, 8.0f);
        row.addView(ok, okParams);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
        rowParams.topMargin = Ui.dp(this, 22.0f);
        box.addView(row, rowParams);
        final Dialog modal = Ui.modal(this, box);
        cancel.setOnClickListener(v -> modal.dismiss());
        ok.setOnClickListener(v -> {
            modal.dismiss();
            performSignOut();
        });
        modal.show();
    }

    private void performSignOut() {
        this.sessionReady = false;
        this.savedCookies = null;
        this.persistedCookies = null;
        final String id = this.accountId;
        BgWork.run(() -> this.store.updateSession(id, null, null));
        SessionManager.wipe(this, "acc" + slot(), () -> runOnUiThread(() -> {
            if (this.web != null) {
                hideError();
                this.sessionReady = true;
                this.clearHistoryPending = true;
                this.web.loadUrl(homeUrl());
            }
            updateChip();
            Ui.toast(this, R.string.sign_out_done);
        }));
    }

    public String currentUrl() {
        String url = this.web == null ? null : this.web.getUrl();
        if (url == null || url.startsWith("about:")) {
            return null;
        }
        return url;
    }

    /* renamed from: app.androidfarming.BrowserActivity$AnonymousClass12, reason: case insensitive filesystem */
    /* loaded from: classes.dex */
    class C0001AnonymousClass12 implements ValueCallback<String> {
        C0001AnonymousClass12() {
        }

        @Override // android.webkit.ValueCallback
        public void onReceiveValue(String str) {
            BrowserActivity.this.onPageInfo(str);
        }
    }

    public void onPageInfo(String str) {
        final String str2;
        String str3 = "";
        String pageId = null;
        try {
            Object nextValue = new JSONTokener(str).nextValue();
            if (nextValue instanceof String) {
                JSONObject jSONObject = new JSONObject((String) nextValue);
                pageId = jSONObject.isNull(EXTRA_ID) ? null : jSONObject.optString(EXTRA_ID);
                str3 = jSONObject.isNull("title") ? "" : jSONObject.optString("title");
            }
        } catch (Exception e) {
            // fall through: treated as "page not found" below
        }
        str2 = pageId;
        if (str2 == null || !str2.matches("\\d{5,}")) {
            Ui.toast(this, R.string.page_not_found);
            return;
        }
        String trim = str3.replace(" | Facebook", "").replace(" - Facebook", "").trim();
        final String str4 = trim.length() == 0 ? "Page " + str2 : trim;
        if (!isFinishing()) {
            new AlertDialog.Builder(this).setTitle(R.string.menu_page_session).setMessage(getString(R.string.page_confirm, new Object[]{str4, str2})).setNegativeButton(R.string.cancel, (DialogInterface.OnClickListener) null).setPositiveButton(R.string.ok, new DialogInterface.OnClickListener() { // from class: app.androidfarming.BrowserActivity.12
                @Override // android.content.DialogInterface.OnClickListener
                public void onClick(DialogInterface dialogInterface, int i) {
                    BrowserActivity.this.startPageSession(str2, str4);
                }
            }).show();
        }
    }

    public void startPageSession(String str, String str2) {
        saveSession();
        Account find = this.store.find(this.accountId);
        if (find == null || find.cookies == null) {
            Ui.toast(this, R.string.sign_in_needed);
            return;
        }
        Account createPage = this.store.createPage(find, str, str2);
        if (createPage == null) {
            Ui.toast(this, R.string.account_limit);
        } else {
            Browsers.open(this, createPage);
        }
    }

    public void openMessenger() {
        if (this.web != null) {
            if (!this.desktop) {
                toggleDesktop();
            }
            hideError();
            this.web.loadUrl(MESSENGER);
        }
    }

    public void toggleDesktop() {
        if (this.web != null) {
            this.desktop = !this.desktop;
            this.store.setDesktop(this.accountId, this.desktop);
            updateChipWidth();
            applyUserAgent();
            String currentUrl = currentUrl();
            if (currentUrl == null) {
                this.web.loadUrl(homeUrl());
                return;
            }
            String desktop = this.desktop ? this.plat.toDesktop(currentUrl) : this.plat.toMobile(currentUrl);
            hideError();
            this.web.loadUrl(desktop);
        }
    }

    public void copyLink() {
        ClipboardManager clipboardManager;
        String currentUrl = currentUrl();
        if (currentUrl != null && (clipboardManager = (ClipboardManager) getSystemService("clipboard")) != null) {
            clipboardManager.setPrimaryClip(ClipData.newPlainText("link", currentUrl));
            Ui.toast(this, R.string.link_copied);
        }
    }

    public void saveCurrentLink() {
        int i;
        String safe = Links.safe(currentUrl());
        if (safe == null) {
            Ui.toast(this, R.string.link_cant_save);
            return;
        }
        int add = LinkStore.get(this).add(null, safe, WorkPlaceStore.currentId(this));
        if (add == 1) {
            i = R.string.link_saved;
        } else {
            i = add == LinkStore.EXISTS ? R.string.link_exists : add == LinkStore.FULL ? R.string.link_full : R.string.link_save_failed;
        }
        Ui.toast(this, i);
    }

    public void shareLink() {
        String currentUrl = currentUrl();
        if (currentUrl != null) {
            Intent intent = new Intent("android.intent.action.SEND");
            intent.setType("text/plain");
            intent.putExtra("android.intent.extra.TEXT", currentUrl);
            startActivity(Intent.createChooser(intent, getString(R.string.menu_share_link)));
        }
    }

    public void renameCurrent() {
        Account find = this.store.find(this.accountId);
        if (find != null) {
            Dialogs.rename(this, find, false, new Runnable() { // from class: app.androidfarming.BrowserActivity.13
                @Override // java.lang.Runnable
                public void run() {
                    Account find2 = BrowserActivity.this.store.find(BrowserActivity.this.accountId);
                    if (find2 != null) {
                        BrowserActivity.this.accountName = find2.name;
                    }
                    BrowserActivity.this.updateChip();
                    BrowserActivity.this.setTaskDescription(new ActivityManager.TaskDescription(BrowserActivity.this.accountName));
                }
            });
        }
    }

    public void removeCurrent() {
        final Account find = this.store.find(this.accountId);
        if (find != null) {
            Dialogs.confirmRemove(this, find, new Runnable() { // from class: app.androidfarming.BrowserActivity.14
                @Override // java.lang.Runnable
                public void run() {
                    BrowserActivity.this.sessionReady = false;
                    BrowserActivity.this.store.remove(find.id);
                    SessionManager.wipe(BrowserActivity.this, "acc" + BrowserActivity.this.slot(), new Runnable() { // from class: app.androidfarming.BrowserActivity.14.1
                        @Override // java.lang.Runnable
                        public void run() {
                            BrowserActivity.this.finishAndRemoveTask();
                            BrowserActivity.this.goHome();
                        }
                    });
                }
            });
        }
    }

    public void showSwitcher() {
        List<Account> all = this.store.all();
        int i = 1;
        final Dialog[] dialogArr = new Dialog[1];
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        linearLayout.setPadding(Ui.dp(this, 14.0f), Ui.dp(this, 8.0f), Ui.dp(this, 14.0f), Ui.dp(this, 16.0f));
        TextView text = Ui.text(this, getString(R.string.switch_account), 18.0f, R.color.text, true);
        float f = 10.0f;
        text.setPadding(Ui.dp(this, 10.0f), Ui.dp(this, 10.0f), Ui.dp(this, 10.0f), Ui.dp(this, 10.0f));
        linearLayout.addView(text);
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setOrientation(1);
        Iterator<Account> it = all.iterator();
        while (true) {
            float f2 = f;
            if (!it.hasNext()) {
                break;
            }
            final Account next = it.next();
            final boolean equals = next.id.equals(this.accountId);
            LinearLayout linearLayout3 = new LinearLayout(this);
            linearLayout3.setOrientation(0);
            linearLayout3.setGravity(16);
            linearLayout3.setClickable(true);
            linearLayout3.setPadding(Ui.dp(this, f2), 0, Ui.dp(this, 12.0f), 0);
            linearLayout3.setBackground(Ui.ripple(this, null, 16.0f));
            AvatarView avatarView = new AvatarView(this);
            avatarView.bind(next.id, next.name, null);
            linearLayout3.addView(avatarView, new LinearLayout.LayoutParams(Ui.dp(this, 40.0f), Ui.dp(this, 40.0f)));
            LinearLayout linearLayout4 = new LinearLayout(this);
            linearLayout4.setOrientation(i);
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
            layoutParams.leftMargin = Ui.dp(this, 12.0f);
            TextView text2 = Ui.text(this, next.name, 16.0f, R.color.text, equals);
            text2.setSingleLine(true);
            text2.setEllipsize(TextUtils.TruncateAt.END);
            linearLayout4.addView(text2);
            if (next.signedIn()) {
                linearLayout4.addView(Ui.text(this, next.isPage() ? getString(R.string.tag_page) : next.plat().name, 12.0f, R.color.muted, false));
            } else {
                linearLayout4.addView(Ui.text(this, getString(R.string.sign_in_needed), 12.0f, R.color.warn, false));
            }
            linearLayout3.addView(linearLayout4, layoutParams);
            if (equals) {
                linearLayout3.addView(Ui.icon(this, R.drawable.ic_check, 22, R.color.primary_text));
            }
            linearLayout3.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.BrowserActivity.15
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    dialogArr[0].dismiss();
                    if (!equals) {
                        Browsers.open(BrowserActivity.this, next);
                    }
                }
            });
            linearLayout2.addView(linearLayout3, new LinearLayout.LayoutParams(-1, Ui.dp(this, 60.0f)));
            i = 1;
            f = 10.0f;
        }
        ScrollView scrollView = new ScrollView(this);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.addView(linearLayout2);
        int i2 = (int) (getResources().getDisplayMetrics().heightPixels * 0.45f);
        if (all.size() * Ui.dp(this, 60.0f) <= i2) {
            i2 = -2;
        }
        linearLayout.addView(scrollView, new LinearLayout.LayoutParams(-1, i2));
        LinearLayout linearLayout5 = new LinearLayout(this);
        linearLayout5.setOrientation(0);
        linearLayout5.setGravity(16);
        linearLayout5.setClickable(true);
        linearLayout5.setPadding(Ui.dp(this, 10.0f), 0, Ui.dp(this, 12.0f), 0);
        linearLayout5.setBackground(Ui.ripple(this, null, 16.0f));
        FrameLayout frameLayout = new FrameLayout(this);
        frameLayout.setBackground(Ui.shape(Ui.color(this, R.color.primary_soft), Ui.dp(this, 20.0f)));
        frameLayout.addView(Ui.icon(this, R.drawable.ic_plus, 22, R.color.primary_text), new FrameLayout.LayoutParams(Ui.dp(this, 22.0f), Ui.dp(this, 22.0f), 17));
        linearLayout5.addView(frameLayout, new LinearLayout.LayoutParams(Ui.dp(this, 40.0f), Ui.dp(this, 40.0f)));
        TextView text3 = Ui.text(this, getString(R.string.add_account), 16.0f, R.color.primary_text, true);
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-2, -2);
        layoutParams2.leftMargin = Ui.dp(this, 12.0f);
        linearLayout5.addView(text3, layoutParams2);
        linearLayout5.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.BrowserActivity.16
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                dialogArr[0].dismiss();
                Account create = BrowserActivity.this.store.create(BrowserActivity.this, BrowserActivity.this.plat.id);
                if (create != null) {
                    Browsers.open(BrowserActivity.this, create);
                } else {
                    Ui.toast(BrowserActivity.this, R.string.account_limit);
                }
            }
        });
        linearLayout.addView(linearLayout5, new LinearLayout.LayoutParams(-1, Ui.dp(this, 60.0f)));
        dialogArr[0] = Ui.sheet(this, linearLayout);
        dialogArr[0].show();
    }

    public void showTargetLinks() {
        List<SavedLink> all = LinkStore.inPlace(LinkStore.get(this).all(), WorkPlaceStore.currentId(this));
        LinearLayout linearLayout = new LinearLayout(this);
        int i = 1;
        linearLayout.setOrientation(1);
        linearLayout.setPadding(Ui.dp(this, 20.0f), Ui.dp(this, 20.0f), Ui.dp(this, 20.0f), Ui.dp(this, 16.0f));
        linearLayout.addView(Ui.text(this, getString(R.string.menu_saved_links), 19.0f, R.color.text, true));
        final Dialog[] dialogArr = new Dialog[1];
        float f = 10.0f;
        if (all.isEmpty()) {
            View text = Ui.text(this, getString(R.string.links_empty_body), 14.0f, R.color.muted, false);
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
            layoutParams.topMargin = Ui.dp(this, 10.0f);
            linearLayout.addView(text, layoutParams);
        } else {
            LinearLayout linearLayout2 = new LinearLayout(this);
            linearLayout2.setOrientation(1);
            Iterator<SavedLink> it = all.iterator();
            while (true) {
                float f2 = f;
                if (!it.hasNext()) {
                    break;
                }
                final SavedLink next = it.next();
                LinearLayout linearLayout3 = new LinearLayout(this);
                linearLayout3.setOrientation(i);
                linearLayout3.setGravity(16);
                linearLayout3.setClickable(true);
                linearLayout3.setPadding(Ui.dp(this, f2), Ui.dp(this, 8.0f), Ui.dp(this, f2), Ui.dp(this, 8.0f));
                linearLayout3.setBackground(Ui.ripple(this, null, 16.0f));
                TextView text2 = Ui.text(this, next.display(), 16.0f, R.color.text, true);
                text2.setSingleLine(true);
                text2.setEllipsize(TextUtils.TruncateAt.END);
                linearLayout3.addView(text2);
                TextView text3 = Ui.text(this, Links.label(next.url), 12.0f, R.color.muted, false);
                text3.setSingleLine(true);
                text3.setEllipsize(TextUtils.TruncateAt.MIDDLE);
                linearLayout3.addView(text3);
                linearLayout3.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.BrowserActivity.17
                    @Override // android.view.View.OnClickListener
                    public void onClick(View view) {
                        dialogArr[0].dismiss();
                        String safe = Links.safe(next.url);
                        if (safe != null && BrowserActivity.this.web != null) {
                            BrowserActivity.this.hideError();
                            BrowserActivity.this.web.loadUrl(Links.forMode(safe, BrowserActivity.this.desktop));
                        }
                    }
                });
                linearLayout2.addView(linearLayout3, new LinearLayout.LayoutParams(-1, Ui.dp(this, 60.0f)));
                i = 1;
                f = 10.0f;
            }
            ScrollView scrollView = new ScrollView(this);
            scrollView.setVerticalScrollBarEnabled(false);
            scrollView.addView(linearLayout2);
            int i2 = (int) (getResources().getDisplayMetrics().heightPixels * 0.5f);
            if (all.size() * Ui.dp(this, 60.0f) <= i2) {
                i2 = -2;
            }
            LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-1, i2);
            layoutParams2.topMargin = Ui.dp(this, 8.0f);
            linearLayout.addView(scrollView, layoutParams2);
        }
        TextView textButton = Ui.textButton(this, getString(R.string.links_manage), R.color.primary);
        textButton.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.BrowserActivity.18
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                dialogArr[0].dismiss();
                BrowserActivity.this.startActivity(new Intent(BrowserActivity.this, (Class<?>) LinksActivity.class));
            }
        });
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(-2, -2);
        layoutParams3.topMargin = Ui.dp(this, 8.0f);
        layoutParams3.gravity = 8388613;
        linearLayout.addView(textButton, layoutParams3);
        dialogArr[0] = Ui.sheet(this, linearLayout);
        dialogArr[0].show();
    }

    @Override // android.app.Activity
    protected void onActivityResult(int i, int i2, Intent intent) {
        AuthenticatorActivity.handlePinResult(this, i, i2);
        if (i == REQ_FILE) {
            if (this.fileCallback != null) {
                this.fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(i2, intent));
                this.fileCallback = null;
                return;
            }
            return;
        }
        super.onActivityResult(i, i2, intent);
    }

    public void startDownload(String str, String str2, String str3, String str4) {
        if (str == null || !str.startsWith("https://")) {
            Ui.toast(this, R.string.download_unsupported);
            return;
        }
        if (Build.VERSION.SDK_INT <= 28 && checkSelfPermission("android.permission.WRITE_EXTERNAL_STORAGE") != 0) {
            this.dlUrl = str;
            this.dlUa = str2;
            this.dlDisposition = str3;
            this.dlMime = str4;
            requestPermissions(new String[]{"android.permission.WRITE_EXTERNAL_STORAGE"}, REQ_STORAGE);
            return;
        }
        try {
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(str));
            String cookie = CookieManager.getInstance().getCookie(str);
            if (cookie != null) {
                request.addRequestHeader("Cookie", cookie);
            }
            if (str2 != null) {
                request.addRequestHeader("User-Agent", str2);
            }
            if (str4 != null && str4.length() > 0) {
                request.setMimeType(str4);
            }
            request.setNotificationVisibility(1);
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, URLUtil.guessFileName(str, str3, str4));
            ((DownloadManager) getSystemService("download")).enqueue(request);
            Ui.toast(this, R.string.download_started);
        } catch (Exception e) {
            Ui.toast(this, R.string.download_unsupported);
        }
    }

    private static String[] mediaResources(PermissionRequest permissionRequest) {
        ArrayList arrayList = new ArrayList();
        for (String str : permissionRequest.getResources()) {
            if (str.equals("android.webkit.resource.VIDEO_CAPTURE") || str.equals("android.webkit.resource.AUDIO_CAPTURE")) {
                arrayList.add(str);
            }
        }
        return (String[]) arrayList.toArray(new String[0]);
    }

    public void askMedia(PermissionRequest permissionRequest) {
        Uri origin = permissionRequest.getOrigin();
        String[] mediaResources = mediaResources(permissionRequest);
        if (origin != null && "https".equals(origin.getScheme()) && isTrustedMediaOrigin(origin) && mediaResources.length != 0) {
            ArrayList arrayList = new ArrayList();
            for (String str : mediaResources) {
                String str2 = str.equals("android.webkit.resource.VIDEO_CAPTURE") ? "android.permission.CAMERA" : "android.permission.RECORD_AUDIO";
                if (checkSelfPermission(str2) != 0) {
                    arrayList.add(str2);
                }
            }
            if (arrayList.isEmpty()) {
                permissionRequest.grant(mediaResources);
                return;
            }
            if (this.pendingMedia != null) {
                this.pendingMedia.deny();
            }
            this.pendingMedia = permissionRequest;
            requestPermissions((String[]) arrayList.toArray(new String[0]), REQ_MEDIA);
            return;
        }
        permissionRequest.deny();
    }

    @Override // android.app.Activity
    public void onRequestPermissionsResult(int i, String[] strArr, int[] iArr) {
        super.onRequestPermissionsResult(i, strArr, iArr);
        if (i == REQ_MEDIA) {
            PermissionRequest permissionRequest = this.pendingMedia;
            this.pendingMedia = null;
            if (permissionRequest != null) {
                ArrayList arrayList = new ArrayList();
                for (String str : mediaResources(permissionRequest)) {
                    if (checkSelfPermission(str.equals("android.webkit.resource.VIDEO_CAPTURE") ? "android.permission.CAMERA" : "android.permission.RECORD_AUDIO") == 0) {
                        arrayList.add(str);
                    }
                }
                try {
                    if (arrayList.isEmpty()) {
                        permissionRequest.deny();
                    } else {
                        permissionRequest.grant((String[]) arrayList.toArray(new String[0]));
                    }
                    return;
                } catch (RuntimeException e) {
                    return;
                }
            }
            return;
        }
        if (i == REQ_STORAGE) {
            String str2 = this.dlUrl;
            this.dlUrl = null;
            if (str2 != null && iArr.length > 0 && iArr[0] == 0) {
                startDownload(str2, this.dlUa, this.dlDisposition, this.dlMime);
            } else {
                Ui.toast(this, R.string.download_permission);
            }
        }
    }

    static boolean isHttps(String str) {
        if (str == null) {
            return false;
        }
        Uri parse = Uri.parse(str);
        return "https".equalsIgnoreCase(parse.getScheme());
    }

    private boolean isTrustedMediaOrigin(Uri uri) {
        if (uri == null || !"https".equalsIgnoreCase(uri.getScheme())) {
            return false;
        }
        String host = uri.getHost();
        String current = this.web == null ? null : this.web.getUrl();
        Uri parse = current == null ? null : Uri.parse(current);
        String host2 = parse != null ? parse.getHost() : null;
        return host != null && host2 != null && host.equalsIgnoreCase(host2) && isAppHost(host.toLowerCase(Locale.US));
    }
}
