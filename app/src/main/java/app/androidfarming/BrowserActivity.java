package app.androidfarming;

import app.androidfarming.authenticator.AuthenticatorActivity;
import android.app.ActivityManager;
import android.app.Dialog;
import android.app.DownloadManager;
import android.content.ClipData;
import android.content.ClipboardManager;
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
import android.util.Log;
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
    @Override
    protected int readableMaxDp() {
        return 0;
    }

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
    /** Set once a wrong login was replaced in this window, so a bad saved login cannot cause a reload loop. */
    private boolean wrongLoginFixed;

    /**
     * When this window's browser is signed in as another Facebook user than the account (or its page's
     * owner), that login is removed and this account's saved login is put back. Returns true when the
     * page is being reloaded, so the rest of the page-load work is skipped.
     */
    private boolean fixWrongLogin() {
        if (this.wrongLoginFixed || this.web == null || this.accountId == null || !ProfileWebs.supported()) {
            return false;
        }
        Account a = this.store.find(this.accountId);
        if (a == null) {
            return false;
        }
        Account root = (a.isPage() && a.parentId != null) ? this.store.find(a.parentId) : a;
        if (root == null || root.userId == null || root.cookies == null || !this.plat.loggedIn(root.cookies)) {
            return false;
        }
        CookieManager jar = ProfileWebs.jarFor(this.accountId);
        String live = SessionManager.captureFrom(jar, this.plat);
        String liveUser = SessionManager.value(live, this.plat.userCookie);
        if (liveUser == null || liveUser.equals(root.userId)) {
            return false;
        }
        this.wrongLoginFixed = true;
        jar.removeAllCookies(null);
        jar.flush();
        final String saved = root.cookies;
        final String home = homeUrl();
        SessionManager.restoreTo(jar, this.plat, saved, new Runnable() {
            @Override
            public void run() {
                if (BrowserActivity.this.web != null) {
                    BrowserActivity.this.web.loadUrl(home);
                }
            }
        });
        android.widget.Toast.makeText(this, "The saved login of this account replaced the other account's login", android.widget.Toast.LENGTH_LONG).show();
        return true;
    }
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
    private boolean sessionLostShown;
    private String startUrl;
    private AccountStore store;
    private WebView web;
    private Platform plat = Platform.FACEBOOK;
    private String accountName = "";
    private String currentUrl = "";
    private String pageCreationName;
    private boolean pageNamePrefillAttempted;
    private final Object pagePhotoLock = new Object();
    private PagePhotoUploadRequest pendingPagePhotoUpload;
    private String completedPagePhotoToken;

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

    /** Browser tabs open now. They share one cookie store, so it is cleared only when the last one closes. */
    static int openTabs;

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public void onCreate(Bundle bundle) {
        openTabs++;
        boolean webViewProcessReady = Compat.dataSuffix("acc" + slot());
        super.onCreate(bundle);
        if (!webViewProcessReady) {
            CrashLog.trace(getApplicationContext(), "account window stopped: isolated WebView process could not be configured");
            Toast.makeText(this, "This account window could not start safely. Please close and reopen it.", Toast.LENGTH_LONG).show();
            finishAndRemoveTask();
            return;
        }
        this.store = AccountStore.get(this);
        Account find = this.store.find(getIntent().getStringExtra(EXTRA_ID));
        if (find == null) {
            finishAndRemoveTask();
            return;
        }
        this.accountId = find.id;
        this.plat = find.plat();
        this.accountName = find.name;
        this.desktop = true; // every window opens in desktop mode by default; the badge can switch it to mobile
        this.savedCookies = find.cookies;
        this.startUrl = Links.safe(getIntent().getStringExtra("url"));
        this.pageCreationName = getIntent().getStringExtra("page_creation_name");
        if (this.plat == Platform.FACEBOOK) {
            Compat.warmDns();
        }
        try {
            this.web = new WebView(this);
            if (this.accountId != null && ProfileWebs.supported()) {
                // Like the popup windows: this account's cookies live in its own profile.
                ProfileWebs.attach(this.web, this.accountId);
            }
        } catch (Throwable th) {
            // Only a real WebView problem gets the "WebView is not available" message.
            CrashLog.record("WebView could not start in an account window", th);
            Ui.toast(this, R.string.webview_missing);
            finish();
            return;
        }
        try {
            buildUi();
            configureWebView();
            clearHttpCache();
            updateChip();
            setTaskDescription(new ActivityManager.TaskDescription(this.accountName));
            this.store.touch(this.accountId);
            startSession(find.cookies);
        } catch (Throwable th) {
            // Any other failure is recorded (Settings > About > Last error) instead of being blamed on WebView.
            CrashLog.record("Account window could not open", th);
            Ui.toast(this, R.string.window_open_failed);
            finish();
        }
    }

    @Override // android.app.Activity
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        String stringExtra = intent.getStringExtra(EXTRA_ID);
        this.pageCreationName = intent.getStringExtra("page_creation_name");
        this.pageNamePrefillAttempted = false;
        if (stringExtra != null && !stringExtra.equals(this.accountId)) {
            setIntent(intent);
            refreshScreen();
        } else if (this.accountId != null) {
            this.store.touch(this.accountId);
            // The window is already open: a target link sent to it must still be opened.
            String target = Links.safe(intent.getStringExtra("url"));
            if (target != null && this.web != null) {
                setIntent(intent);
                hideError();
                this.web.evaluateJavascript("if(window.__afResetPagePhotos)window.__afResetPagePhotos();", null);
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
            // Remember the page on screen, so the next open continues from the same place.
            try {
                Prefs.setResumeUrl(this, this.accountId, this.web.getUrl());
            } catch (Throwable ignored) {
            }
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
        openTabs = Math.max(0, openTabs - 1);
        if (isFinishing() && this.web != null) {
            // Closing the tab always clears its HTTP cache. Logins and cookies are kept.
            clearHttpCache();
            SessionManager.clearOwner(this, "acc" + slot());
            // Clearing the shared cookie store here would log out the other tabs still open.
            if (openTabs == 0 && Popups.floatingOwners(this).isEmpty()) {
                SessionManager.restore(null, null);
            }
        }
        if (this.fileCallback != null) {
            this.fileCallback.onReceiveValue(null);
            this.fileCallback = null;
        }
        cancelPendingPagePhotoUpload();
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

    @Override
    protected boolean animateEntrance() {
        return false;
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
        layoutParams.width = 0;
        layoutParams.weight = 1.0f;
        linearLayout3.addView(this.chipName, layoutParams);
        linearLayout3.addView(Ui.icon(this, R.drawable.ic_chevron_down, 18, R.color.muted));
        linearLayout3.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.BrowserActivity.2
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                BrowserActivity.this.showSwitcher();
            }
        });
        // The URL chip takes all the free width (weight 1) so the buttons on the right always fit.
        linearLayout2.addView(linearLayout3, new LinearLayout.LayoutParams(0, -2, 1.0f));
        this.desktopBadge = Ui.text(this, getString(R.string.desktop_badge), 11.0f, R.color.primary_text, true);
        this.desktopBadge.setPadding(Ui.dp(this, 8.0f), Ui.dp(this, 3.0f), Ui.dp(this, 8.0f), Ui.dp(this, 3.0f));
        this.desktopBadge.setBackground(Ui.ripple(this, Ui.shape(Ui.color(this, R.color.primary_soft), Ui.dp(this, 10.0f)), 10.0f));
        this.desktopBadge.setSingleLine(true);
        this.desktopBadge.setMinWidth(Ui.dp(this, 64.0f));
        this.desktopBadge.setGravity(17);
        this.desktopBadge.setClickable(true);
        this.desktopBadge.setFocusable(true);
        this.desktopBadge.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.BrowserActivity.2b
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                BrowserActivity.this.toggleDesktop();
            }
        });
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-2, -2);
        layoutParams2.leftMargin = Ui.dp(this, 8.0f);
        layoutParams2.rightMargin = Ui.dp(this, 4.0f);
        linearLayout2.addView(this.desktopBadge, layoutParams2);
        updateDesktopBadge();
        updateChipWidth();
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
            // The badge is shown in both modes now (tapping it switches between them), so only
            // the screen width decides whether there is room for it.
            if (this.desktopBadge != null) {
                this.desktopBadge.setVisibility(0);
            }
        }
    }

    /** Keeps the badge's label matching the current mode: "Desktop" or "Mobile". Tapping it toggles the mode. */
    private void updateDesktopBadge() {
        if (this.desktopBadge != null) {
            this.desktopBadge.setText(this.desktop ? R.string.desktop_badge : R.string.mobile_badge);
            this.desktopBadge.setContentDescription(getString(this.desktop ? R.string.desktop_badge_hint : R.string.mobile_badge_hint));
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
        // A picture chosen for an upload comes back as a content:// address; some WebView versions refuse to read
        // it for the page while content access is off. A https page cannot load content:// itself, so this is safe.
        settings.setAllowContentAccess(true);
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
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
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
        this.web.addJavascriptInterface(new NameListBridge(), "AndroidFarmingNames");
        this.web.addJavascriptInterface(new PagePhotoBridge(), "AndroidFarmingPhotos");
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
                    // Retry on its own a few times with growing pauses before showing the retry screen.
                    final BrowserActivity self = BrowserActivity.this;
                    if (self.netRetries < 3 && webResourceRequest.getUrl() != null) {
                        self.netRetries++;
                        final String again = webResourceRequest.getUrl().toString();
                        self.ui.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                if (self.web != null) {
                                    self.web.loadUrl(again);
                                }
                            }
                        }, 2000L * self.netRetries);
                        return;
                    }
                    self.netRetries = 0;
                    self.showError();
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
                    BrowserActivity.this.refreshScreen();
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
                Log.i("AF_PHOTO", "file chooser callback mode=" + (fileChooserParams == null ? -1 : fileChooserParams.getMode())
                        + " accept=" + java.util.Arrays.toString(fileChooserParams == null ? null : fileChooserParams.getAcceptTypes()));
                if (BrowserActivity.this.fileCallback != null) {
                    BrowserActivity.this.fileCallback.onReceiveValue(null);
                }
                PagePhotoUploadRequest automatic = BrowserActivity.this.takePendingPagePhotoUpload(fileChooserParams);
                if (automatic != null) {
                    Log.i("AF_PHOTO", "automatic chooser matched type=" + automatic.type + " filename=" + automatic.filename);
                    Uri automaticUri = PagePhotoLibrary.uri(BrowserActivity.this, automatic.type, automatic.filename);
                    if (automaticUri != null) {
                        try {
                            BrowserActivity.this.grantUriPermission(BrowserActivity.this.getPackageName(), automaticUri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            valueCallback.onReceiveValue(new Uri[]{automaticUri});
                            Log.i("AF_PHOTO", "automatic URI delivered type=" + automatic.type + " uri=" + automaticUri);
                            if (PagePhotoLibrary.PROFILE.equals(automatic.type)) {
                                PagePhotoLibrary.completeProfileReservation(BrowserActivity.this, automatic.reservationToken);
                            }
                            BrowserActivity.this.completePagePhotoRequest(automatic.token, automatic.type);
                            return true;
                        } catch (Throwable uploadError) {
                            BrowserActivity.this.releasePagePhotoRequest(automatic);
                        }
                    } else {
                        BrowserActivity.this.releasePagePhotoRequest(automatic);
                    }
                }
                Log.w("AF_PHOTO", "no automatic request matched; opening manual picker");
                BrowserActivity.this.fileCallback = valueCallback;
                try {
                    BrowserActivity.this.startActivityForResult(fileChooserParams.createIntent(), BrowserActivity.REQ_FILE);
                } catch (Exception e) {
                    // The default picker is missing: the system document picker takes its place.
                    try {
                        Intent alt = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        alt.addCategory(Intent.CATEGORY_OPENABLE);
                        alt.setType("*/*");
                        java.util.List<String> types = new ArrayList<>();
                        if (fileChooserParams.getAcceptTypes() != null) {
                            for (String t : fileChooserParams.getAcceptTypes()) {
                                if (t != null && t.contains("/")) {
                                    types.add(t);
                                }
                            }
                        }
                        if (!types.isEmpty()) {
                            alt.putExtra(Intent.EXTRA_MIME_TYPES, types.toArray(new String[0]));
                        }
                        if (fileChooserParams.getMode() == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
                            alt.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                        }
                        BrowserActivity.this.startActivityForResult(alt, BrowserActivity.REQ_FILE);
                    } catch (Exception e2) {
                        BrowserActivity.this.fileCallback = null;
                        valueCallback.onReceiveValue(null);
                        Ui.toast(BrowserActivity.this, R.string.upload_unavailable);
                    }
                }
                return true;
            }

            @Override // android.webkit.WebChromeClient
            public boolean onCreateWindow(WebView webView, boolean z, boolean z2, Message message) {
                WebView webView2 = new WebView(BrowserActivity.this);
                if (accountId != null && ProfileWebs.supported()) {
                    // A popup opened by this account (login, dialogs) must share its cookies.
                    ProfileWebs.attach(webView2, accountId);
                }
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
        this.web.addJavascriptInterface(new BlobBridge(), "AFBlob");
        // Long-press on a picture offers to save it.
        this.web.setOnLongClickListener(v -> {
            try {
                WebView.HitTestResult hit = this.web.getHitTestResult();
                int type = hit.getType();
                final String src = hit.getExtra();
                if ((type == WebView.HitTestResult.IMAGE_TYPE || type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE)
                        && src != null && (src.startsWith("https://") || src.startsWith("data:") || src.startsWith("blob:"))) {
                    new android.app.AlertDialog.Builder(this)
                            .setItems(new CharSequence[]{getString(R.string.save_image)},
                                    (d, which) -> startDownload(src, this.web.getSettings().getUserAgentString(), null, "image/jpeg"))
                            .show();
                    return true;
                }
            } catch (Throwable ignored) {
            }
            return false;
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

    /**
     * A supplied target link is used for this launch only. A normal account-window
     * launch always starts at Facebook mobile home; saved resume URLs are reserved
     * for the explicit floating-window Restart flow in PopupService.
     */
    private String openTarget() {
        if (this.startUrl != null) {
            return Links.forMode(this.startUrl, this.desktop);
        }
        return HOME_MOBILE;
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
                if (queryParameter == null || !queryParameter.startsWith("https")) {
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
            int other = SessionManager.openInOtherWindow(this, str2, this.accountId);
            if (other > 0) {
                android.widget.Toast.makeText(this, getString(R.string.dup_open_warning, other), android.widget.Toast.LENGTH_LONG).show();
            }
            if (SessionManager.canResume(this, str2, this.accountId, str, this.plat)) {
                this.sessionReady = true;
                this.clearHistoryPending = true;
                this.web.loadUrl(openTarget());
                armLoadWatchdog();
            } else {
                SessionManager.clearOwner(this, str2);
                if (str == null) {
                    // New login: nothing from an earlier account may remain in this window.
                    this.web.clearFormData();
                }
                this.web.loadUrl("about:blank");
                armLoadWatchdog();
                SessionManager.restore(ProfileWebs.jarFor(this.accountId), this.plat, str, new Runnable() { // from class: app.androidfarming.BrowserActivity.9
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
                            homeUrl = BrowserActivity.this.openTarget();
                            webView.loadUrl(homeUrl);
                        }
                    }
                });
            }
        }
    }

    private boolean healTried;
    /** Automatic retries of a page that failed on the network; reset once a page loads. */
    private int netRetries;
    private final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());

    /** After 25 seconds without a page, stop the spinner and show the retry view instead of waiting forever. */
    private void armLoadWatchdog() {
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!BrowserActivity.this.loaderDone && BrowserActivity.this.web != null) {
                    BrowserActivity.this.showError();
                }
            }
        }, 25000L);
    }

    private void saveSession() {
        saveSession(false);
    }

    private void saveSession(boolean fromLoad) {
        if (this.web != null && this.sessionReady) {
            if (SessionManager.ownedByOther(this, "acc" + slot(), this.accountId)) {
                return;
            }
            String capture = SessionManager.captureFrom(ProfileWebs.jarFor(this.accountId), this.plat);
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
                // Restore failed too. Keep the saved login anyway (a transient gap must not erase it); tell the user once.
                if (!this.sessionLostShown) {
                    this.sessionLostShown = true;
                    Ui.toast(this, R.string.session_lost);
                }
                return;
            }
            Account owner = this.store.find(this.accountId);
            boolean otherUser = owner != null && owner.userId != null && !SessionManager.belongsTo(capture, this.plat, owner.userId);
            boolean downgrade = SessionManager.wouldDowngrade(this.savedCookies, capture);
            // Never save another person's login into this account, or a capture that lost its session token.
            if (!otherUser && !downgrade && !capture.equals(this.savedCookies == null ? "" : this.savedCookies)) {
                String candidate = capture.length() == 0 ? null : capture;
                // Only advance the in-memory checkpoint after the encrypted account store confirms
                // the session reached disk. A failed save remains eligible for retry on next pause/load.
                boolean persisted = this.store.updateSession(
                        this.accountId, candidate, SessionManager.value(capture, this.plat.userCookie));
                if (persisted) {
                    this.savedCookies = candidate;
                } else {
                    CrashLog.trace(getApplicationContext(),
                            "account session checkpoint was not saved; keeping the previous known-good session");
                }
            }
            ProfileWebs.jarFor(this.accountId).flush();
        }
    }

    private void healSession() {
        Account latest = this.store.find(this.accountId);
        if (latest != null && latest.cookies != null && this.plat.loggedIn(latest.cookies)) {
            this.savedCookies = latest.cookies;
        } else if (latest != null && latest.goodCookies != null && this.plat.loggedIn(latest.goodCookies)) {
            // The live login is gone: fall back to the last login that worked.
            this.savedCookies = latest.goodCookies;
        }
        final String cookies = this.savedCookies;
        final String url = this.web == null ? null : this.web.getUrl();
        final String str2 = "acc" + slot();
        this.sessionReady = false;
        // Written into this account's own cookie jar only, so the other open windows keep their logins.
        SessionManager.restoreTo(ProfileWebs.jarFor(this.accountId), this.plat, cookies, new Runnable() { // from class: app.androidfarming.BrowserActivity.heal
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

    /**
     * When Facebook shows its login form for this account, fills in the saved email or phone so only the
     * password has to be typed. The password itself is never filled in here.
     */
    private void prefillLogin(String url) {
        // Automatic: a few tries, because the form can be drawn after the page reports done.
        // Only empty fields are filled, so a login the user is typing is never overwritten.
        for (long delay : new long[] {700L, 1800L, 3500L, 6000L}) {
            this.web.postDelayed(new Runnable() {
                @Override
                public void run() {
                    fillSavedLogin(false, false);
                }
            }, delay);
        }
    }

    /** The "Fill saved login" menu item: fills now, overwriting, and says what happened. */
    public void fillSavedLogin() {
        fillSavedLogin(true, true);
    }

    private void fillSavedLogin(final boolean force, final boolean tell) {
        if (this.web == null || this.plat != Platform.FACEBOOK) {
            return;
        }
        Account a = this.store.find(this.accountId);
        if (a == null) {
            return;
        }
        // A page is signed in with its account's login, so the account's saved number and password are used.
        if (a.isPage() && a.parentId != null) {
            Account root = this.store.find(a.parentId);
            if (root != null) {
                a = root;
            }
        }
        String who = (a.email != null && !a.email.isEmpty()) ? a.email : a.phone;
        String pass = a.password;
        if ((who == null || who.isEmpty()) && (pass == null || pass.isEmpty())) {
            if (tell) {
                android.widget.Toast.makeText(this, "This account has no saved number or password", android.widget.Toast.LENGTH_LONG).show();
            }
            return;
        }
        // Fills only when the password box is on the page, so other pages are never touched.
        // The user still presses Log in; nothing is submitted here.
        String js = "(function(){var set=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set;"
                + "function fill(f,v){if(!f||!v)return false;if(f.value&&!" + force + ")return true;"
                + "set.call(f,v);f.dispatchEvent(new Event('input',{bubbles:true}));f.dispatchEvent(new Event('change',{bubbles:true}));return true;}"
                + "var p=document.querySelector('input[type=password]');if(!p)return 'nofield';"
                // Only the real login email/number box is used, never any other text box on the page.
                + "var e=document.querySelector('input[name=email],input#email,input[autocomplete=username]');"
                // Automatic fill runs only on a real login form; a manual tap may fill a lone password box.
                + "if(!e&&!" + force + ")return 'nologin';"
                + "var a=fill(e," + JSONObject.quote(who == null ? "" : who) + ");"
                + "var b=fill(p," + JSONObject.quote(pass == null ? "" : pass) + ");"
                + "return (a&&b)?'both':(b?'password':(a?'number':'nothing'));})();";
        this.web.evaluateJavascript(js, new ValueCallback<String>() {
            @Override
            public void onReceiveValue(String result) {
                if (!tell) {
                    return;
                }
                if (result == null || result.contains("nofield")) {
                    android.widget.Toast.makeText(BrowserActivity.this, "The login form was not found on this page. Open the login page and try again", android.widget.Toast.LENGTH_LONG).show();
                } else {
                    android.widget.Toast.makeText(BrowserActivity.this, "Saved number and password filled in. Press Log in", android.widget.Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    public void onLoaded(String str) {
        Account find;
        netRetries = 0;
        releaseLoader();
        this.progress.setProgress(0);
        if (this.web != null && str != null && !str.startsWith("about:")) {
            if (this.clearHistoryPending) {
                this.clearHistoryPending = false;
                this.web.clearHistory();
            }
            if (fixWrongLogin()) {
                return;
            }
            // Decide before the session is saved: saving the session must not hide a new page from detection.
            Account beforeSave = this.store.find(this.accountId);
            boolean detectPage = beforeSave != null && (beforeSave.draft || isPlaceholderPage(beforeSave));
            saveSession(true);
            prefillLogin(str);
            showPageNameSuggestions(str);
            showPagePhotoAutomation(str);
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

    /**
     * Shows local page-name ideas only on Facebook's Create a Page screen.
     * Suggestions are never inserted automatically; the user chooses Copy or Refresh.
     */

    /** Pending native response for the next Facebook page-photo file chooser. */
    private static final class PagePhotoUploadRequest {
        final String token;
        final String type;
        final String filename;
        final String reservationToken;
        final long expiresAt;

        PagePhotoUploadRequest(String token, String type, String filename, String reservationToken) {
            this.token = token;
            this.type = type;
            this.filename = filename;
            this.reservationToken = reservationToken;
            this.expiresAt = System.currentTimeMillis() + 12000L;
        }
    }

    /** Only the Facebook page-creation observer can request a prepared image. */
    private final class PagePhotoBridge {
        @android.webkit.JavascriptInterface
        public void debug(String message) {
            String safe = message == null ? "" : message.replaceAll("[\\r\\n]", " ");
            if (safe.length() > 240) safe = safe.substring(0, 240);
            Log.i("AF_PHOTO", safe);
        }

        @android.webkit.JavascriptInterface
        public String prepare(String type) {
            Log.i("AF_PHOTO", "prepare requested type=" + type + " url=" + BrowserActivity.this.currentUrl);
            if (BrowserActivity.this.plat != Platform.FACEBOOK || !isFacebookHost(BrowserActivity.this.currentUrl)
                    || (!PagePhotoLibrary.PROFILE.equals(type) && !PagePhotoLibrary.COVER.equals(type))) {
                return "";
            }
            synchronized (pagePhotoLock) {
                if (pendingPagePhotoUpload != null && pendingPagePhotoUpload.expiresAt > System.currentTimeMillis()) {
                    return "";
                }
                if (pendingPagePhotoUpload != null) {
                    releasePagePhotoRequest(pendingPagePhotoUpload);
                    pendingPagePhotoUpload = null;
                }
            }

            String filename;
            String reservationToken = null;
            if (PagePhotoLibrary.PROFILE.equals(type)) {
                PagePhotoLibrary.ProfileReservation reservation = PagePhotoLibrary.reserveNextProfile(BrowserActivity.this);
                if (reservation == null) {
                    Log.w("AF_PHOTO", "prepare failed: no unused profile image");
                    showPhotoLibraryMessage("No unused profile photos remain. Add more in Settings > Page Photos.");
                    return "";
                }
                filename = reservation.filename;
                reservationToken = reservation.token;
            } else {
                filename = PagePhotoLibrary.getSelected(BrowserActivity.this, PagePhotoLibrary.COVER);
                if (filename == null || PagePhotoLibrary.uri(BrowserActivity.this, PagePhotoLibrary.COVER, filename) == null) {
                    showPhotoLibraryMessage("No cover photo is set. Add one in Settings > Page Photos.");
                    return "";
                }
            }

            String token = java.util.UUID.randomUUID().toString();
            PagePhotoUploadRequest request = new PagePhotoUploadRequest(token, type, filename, reservationToken);
            synchronized (pagePhotoLock) {
                if (pendingPagePhotoUpload != null) {
                    releasePagePhotoRequest(request);
                    return "";
                }
                pendingPagePhotoUpload = request;
            }
            Log.i("AF_PHOTO", "prepare ready type=" + type + " filename=" + filename);
            return token;
        }

        /** Return the reserved image bytes only to the active Facebook page-photo flow. */
        @android.webkit.JavascriptInterface
        public String image(String token) {
            PagePhotoUploadRequest request;
            synchronized (pagePhotoLock) {
                request = pendingPagePhotoUpload;
                if (request == null || token == null || !token.equals(request.token)
                        || request.expiresAt <= System.currentTimeMillis()) return "";
            }
            String encoded = PagePhotoLibrary.base64(BrowserActivity.this, request.type, request.filename);
            if (encoded == null || encoded.isEmpty()) return "";
            String lower = request.filename.toLowerCase(Locale.US);
            String mime = lower.endsWith(".png") ? "image/png"
                    : (lower.endsWith(".webp") ? "image/webp"
                    : (lower.endsWith(".gif") ? "image/gif" : "image/jpeg"));
            return mime + "|" + request.filename + "|" + encoded;
        }

        @android.webkit.JavascriptInterface
        public String status(String token) {
            synchronized (pagePhotoLock) {
                if (token != null && token.equals(completedPagePhotoToken)) return "selected";
                if (pendingPagePhotoUpload != null && token != null && token.equals(pendingPagePhotoUpload.token)) return "pending";
                return "expired";
            }
        }

        /**
         * Dispatch a real WebView touch sequence at the detected Facebook upload tile.
         * A DOM element.click() is synthetic and may not open Android's file chooser.
         */
        @android.webkit.JavascriptInterface
        public boolean tap(String type, double cssX, double cssY) {
            synchronized (pagePhotoLock) {
                if (pendingPagePhotoUpload == null || !type.equals(pendingPagePhotoUpload.type)
                        || pendingPagePhotoUpload.expiresAt <= System.currentTimeMillis()) return false;
            }
            if (!Double.isFinite(cssX) || !Double.isFinite(cssY) || cssX < 0 || cssY < 0) return false;
            final WebView targetWeb = BrowserActivity.this.web;
            if (targetWeb == null) return false;
            final float scale = targetWeb.getScale();
            Log.i("AF_PHOTO", "tap requested type=" + type + " css=" + cssX + "," + cssY
                    + " scale=" + scale + " view=" + targetWeb.getWidth() + "x" + targetWeb.getHeight());
            final float x = (float) (cssX * scale);
            final float y = (float) (cssY * scale);
            if (x < 0 || y < 0 || x >= targetWeb.getWidth() || y >= targetWeb.getHeight()) {
                Log.w("AF_PHOTO", "tap rejected: coordinates outside WebView x=" + x + " y=" + y);
                return false;
            }
            targetWeb.post(() -> {
                if (BrowserActivity.this.web == targetWeb && targetWeb.isShown()) {
                    long down = android.os.SystemClock.uptimeMillis();
                    android.view.MotionEvent downEvent = android.view.MotionEvent.obtain(
                            down, down, android.view.MotionEvent.ACTION_DOWN, x, y, 0);
                    downEvent.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
                    targetWeb.dispatchTouchEvent(downEvent);
                    downEvent.recycle();
                    android.view.MotionEvent upEvent = android.view.MotionEvent.obtain(
                            down, android.os.SystemClock.uptimeMillis() + 70,
                            android.view.MotionEvent.ACTION_UP, x, y, 0);
                    upEvent.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
                    targetWeb.dispatchTouchEvent(upEvent);
                    upEvent.recycle();
                    Log.i("AF_PHOTO", "tap dispatched type=" + type + " x=" + x + " y=" + y);
                }
            });
            return true;
        }

        @android.webkit.JavascriptInterface
        public void cancel(String token) {
            PagePhotoUploadRequest request = null;
            synchronized (pagePhotoLock) {
                if (pendingPagePhotoUpload != null && token != null && token.equals(pendingPagePhotoUpload.token)) {
                    request = pendingPagePhotoUpload;
                    pendingPagePhotoUpload = null;
                }
            }
            if (request != null) releasePagePhotoRequest(request);
        }
    }

    private boolean isFacebookHost(String url) {
        try {
            Uri parsed = url == null ? null : Uri.parse(url);
            String host = parsed == null ? null : parsed.getHost();
            return parsed != null && "https".equalsIgnoreCase(parsed.getScheme()) && host != null
                    && (host.equalsIgnoreCase("facebook.com") || host.toLowerCase(Locale.US).endsWith(".facebook.com"));
        } catch (Throwable ignored) {
            return false;
        }
    }

    private boolean acceptsSingleImage(WebChromeClient.FileChooserParams params) {
        if (params == null || params.getMode() == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) return false;
        String[] types = params.getAcceptTypes();
        if (types == null || types.length == 0) return true;
        for (String type : types) {
            if (type == null || type.trim().isEmpty() || "*/*".equals(type.trim())) return true;
            if (type.toLowerCase(Locale.US).startsWith("image/")) return true;
        }
        return false;
    }

    private PagePhotoUploadRequest takePendingPagePhotoUpload(WebChromeClient.FileChooserParams params) {
        PagePhotoUploadRequest request;
        synchronized (pagePhotoLock) {
            request = pendingPagePhotoUpload;
            if (request == null) return null;
            pendingPagePhotoUpload = null;
        }
        if (request.expiresAt < System.currentTimeMillis() || !acceptsSingleImage(params)) {
            releasePagePhotoRequest(request);
            return null;
        }
        return request;
    }

    private void completePagePhotoRequest(String token, String type) {
        synchronized (pagePhotoLock) {
            completedPagePhotoToken = token;
        }
        String message = PagePhotoLibrary.PROFILE.equals(type)
                ? "Profile photo selected automatically" : "Cover photo selected automatically";
        ui.post(() -> Toast.makeText(BrowserActivity.this, message, Toast.LENGTH_SHORT).show());
    }

    private void releasePagePhotoRequest(PagePhotoUploadRequest request) {
        if (request != null && PagePhotoLibrary.PROFILE.equals(request.type) && request.reservationToken != null) {
            PagePhotoLibrary.releaseProfileReservation(this, request.reservationToken);
        }
    }

    private void cancelPendingPagePhotoUpload() {
        PagePhotoUploadRequest request;
        synchronized (pagePhotoLock) {
            request = pendingPagePhotoUpload;
            pendingPagePhotoUpload = null;
        }
        releasePagePhotoRequest(request);
    }

    private void showPhotoLibraryMessage(String message) {
        ui.post(() -> Toast.makeText(BrowserActivity.this, message, Toast.LENGTH_LONG).show());
    }

    /**
     * Detects the two Facebook page-setup layouts shown in the app:
     * Page details has one "Add photo" target; Customise your Page has separate
     * Profile and Cover targets. The browser's normal file picker remains available
     * for every other upload field.
     */
    private void showPagePhotoAutomation(String url) {
        if (plat != Platform.FACEBOOK || web == null || !isFacebookHost(url)) return;
        String js = "(function(){"
            + "if(window.__afPagePhotoObserver){try{window.__afPagePhotoScan&&window.__afPagePhotoScan();}catch(e){}return;}"
            + "window.__afPagePhotoObserver=true;"
            + "var state={profile:'idle',cover:'idle'};"
            + "function dbg(s){try{AndroidFarmingPhotos.debug(s);}catch(e){}}"
            + "function text(e){return ((e&&(e.innerText||e.textContent))||'').replace(/\\s+/g,' ').trim();}"
            + "function visible(e){var r=e.getBoundingClientRect(),s=getComputedStyle(e);return r.width>30&&r.height>25&&s.display!=='none'&&s.visibility!=='hidden'&&Number(s.opacity)!==0&&r.bottom>0&&r.right>0&&r.top<innerHeight&&r.left<innerWidth;}"
            + "function findTarget(re){var root=document.querySelector('[role=main],main')||document.body;"
            + "var nodes=Array.prototype.slice.call(root.querySelectorAll('button,[role=button],label,[tabindex],div,span'));"
            + "nodes=nodes.filter(function(e){var t=text(e);return t&&t.length<100&&re.test(t)&&visible(e);});"
            + "nodes.sort(function(a,b){return text(a).length-text(b).length;});if(!nodes.length)return null;"
            + "var e=nodes[0],p=e;for(var i=0;i<8&&p&&p!==root;i++,p=p.parentElement){"
            + "if(p.matches('button,[role=button],label,[tabindex]'))return p;"
            + "try{if(getComputedStyle(p).cursor==='pointer')return p;}catch(x){}}return e;}"
            + "function send(type,target){if(!target||state[type]!=='idle')return;state[type]='working';"
            + "var token='';try{token=AndroidFarmingPhotos.prepare(type)||'';}catch(e){}"
            + "if(!token){dbg('prepare failed type='+type);state[type]='idle';return;}"
            + "var r=target.getBoundingClientRect(),x=r.left+r.width/2,y=r.top+r.height/2,tapped=false;"
            + "try{tapped=AndroidFarmingPhotos.tap(type,x,y);}catch(e){}"
            + "dbg('target found type='+type+' tag='+target.tagName+' role='+((target.getAttribute('role')||''))+' text='+text(target).slice(0,70));"
            + "if(!tapped){dbg('native tap rejected type='+type);try{AndroidFarmingPhotos.cancel(token);}catch(e){}state[type]='idle';return;}"
            + "dbg('native tap accepted type='+type);"
            + "var checks=0;function verify(){var result='';try{result=AndroidFarmingPhotos.status(token);}catch(e){}"
            + "if(result==='selected'){dbg('chooser delivered type='+type);state[type]='done';return;}"
            + "if(result==='pending'&&checks++<20){setTimeout(verify,500);return;}"
            + "try{AndroidFarmingPhotos.cancel(token);}catch(e){}state[type]='idle';}"
            + "setTimeout(verify,500);}"
            + "function scan(){if(!document.body)return;var body=text(document.body);"
            + "var custom=/customi[sz]e\\s+your\\s+page/i.test(body);"
            + "var details=!custom&&/page\\s+details/i.test(body)&&/add\\s+photo/i.test(body);"
            + "if(custom){var p=findTarget(/add\\s+profile\\s+picture/i);if(p&&state.profile==='idle')send('profile',p);"
            + "var c=findTarget(/add\\s+cover\\s+photo/i);if(c&&state.cover==='idle')send('cover',c);}"
            + "else if(details){var d=findTarget(/^add\\s+photo(?:\\s+or\\s+drag\\s+and\\s+drop)?$/i);if(!d)d=findTarget(/add\\s+photo/i);"
            + "if(dbg&&d)dbg('Page details Add photo target detected');"
            + "if(d&&state.profile==='idle')send('profile',d);}}"
            + "window.__afPagePhotoScan=scan;scan();"
            + "var observer=new MutationObserver(scan);observer.observe(document.body,{childList:true,subtree:true,characterData:true,attributes:true});"
            + "setInterval(scan,700);})();";
        web.evaluateJavascript(js, null);
    }

    private final class NameListBridge {
        @android.webkit.JavascriptInterface
        public String nextName() {
            String u = BrowserActivity.this.currentUrl;
            if (u == null || !(u.contains("facebook.com") || u.contains("fb.com"))) return "{}";
            return NameListStore.nextNameJson(BrowserActivity.this);
        }
        @android.webkit.JavascriptInterface
        public void markUsed(String fileName) {
            String u = BrowserActivity.this.currentUrl;
            if (u != null && (u.contains("facebook.com") || u.contains("fb.com"))) {
                NameListStore.markUsed(BrowserActivity.this, fileName);
            }
        }
    }

    /** Displays a suggestion only on Facebook's Create a Page screen, using imported private TXT files. */
    private void showPageNameSuggestions(String url) {
        if (plat != Platform.FACEBOOK || web == null || url == null) return;
        android.net.Uri uri = android.net.Uri.parse(url);
        String host = uri.getHost();
        if (host == null || !(host.equals("facebook.com") || host.endsWith(".facebook.com"))) return;
        String js = "(function(){"
            + "if(window.__afPageNameObserver)return;window.__afPageNameObserver=true;"
            + "function findField(){var a=Array.prototype.slice.call(document.querySelectorAll('input,textarea,[contenteditable=true]'));return a.find(function(e){var p=((e.getAttribute('placeholder')||'')+' '+(e.getAttribute('aria-label')||'')+' '+(e.getAttribute('name')||'')).toLowerCase();return p.indexOf('page name')>=0||p==='name'||p.indexOf('page_name')>=0;});}"
            + "var dismissed=false;function isCreatePage(){var h=Array.prototype.slice.call(document.querySelectorAll('h1,h2,[role=heading]')).some(function(e){return /create a page/i.test((e.innerText||e.textContent||'').trim());});return h||!!findField()&&/pages?\\/(create|creation)/i.test(location.pathname);}"
            + "function show(){if(dismissed||document.getElementById('af-page-name-suggest'))return true;if(!document.body||!isCreatePage())return false;"
            + "var box=document.createElement('div');box.id='af-page-name-suggest';box.style.cssText='position:fixed;z-index:2147483647;top:48px;left:50%;transform:translateX(-50%);width:min(340px,calc(100vw - 24px));box-sizing:border-box;padding:14px;border-radius:16px;background:#fff;color:#172033;box-shadow:0 6px 28px rgba(0,0,0,.28);font:14px Arial,sans-serif;border:1px solid #d9e0ea;';"
            + "var head=document.createElement('div');head.style.cssText='display:flex;align-items:center;justify-content:space-between;margin-bottom:9px;font-weight:700;font-size:14px;';head.textContent='Page Name Suggestion';"
            + "var close=document.createElement('button');close.type='button';close.textContent='×';close.style.cssText='border:0;background:transparent;font-size:23px;color:#64748b;';close.onclick=function(){dismissed=true;box.remove();};head.appendChild(close);"
            + "var name=document.createElement('div');name.style.cssText='font-size:18px;font-weight:700;line-height:1.45;padding:10px 11px;border-radius:10px;background:#f1f5f9;overflow-wrap:anywhere;';"
            + "var actions=document.createElement('div');actions.style.cssText='display:flex;gap:8px;margin-top:10px;';function button(label){var b=document.createElement('button');b.type='button';b.textContent=label;b.style.cssText='flex:1;border:0;border-radius:9px;padding:10px 8px;background:#e8efff;color:#174ea6;font-weight:700;font-size:14px;';return b;}"
            + "var copy=button('Copy name'),next=button('↻ Change');actions.appendChild(copy);actions.appendChild(next);box.appendChild(head);box.appendChild(name);box.appendChild(actions);"
            + "var current=null;function choose(){try{current=JSON.parse(AndroidFarmingNames.nextName()||'{}');}catch(e){current=null;}name.textContent=current&&current.name?current.name:'No names available. Import a TXT file in Settings.';copy.disabled=!(current&&current.name);}"
            + "next.onclick=choose;copy.onclick=function(){if(!current||!current.name)return;var value=current.name;function done(){try{AndroidFarmingNames.markUsed(current.file);}catch(e){}box.remove();}if(navigator.clipboard&&navigator.clipboard.writeText){navigator.clipboard.writeText(value).then(done,function(){fallback();});}else fallback();function fallback(){var t=document.createElement('textarea');t.value=value;t.style.position='fixed';t.style.opacity='0';document.body.appendChild(t);t.select();try{document.execCommand('copy');done();}catch(e){copy.textContent='Copy failed';}t.remove();}};"
            + "choose();document.body.appendChild(box);return true;}"
            + "var tries=0,timer=setInterval(function(){tries++;if(show()||tries>200)clearInterval(timer);},300);"
            + "if(document.body)new MutationObserver(function(){if(!dismissed&&!document.getElementById('af-page-name-suggest'))show();}).observe(document.body,{childList:true,subtree:true,characterData:true});})();";
        web.evaluateJavascript(js, null);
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
            CrashLog.trace(this, "page id not read: " + e.getMessage());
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
        Dialog saveDialog = Prompt.actions(this, getString(R.string.menu_page_session),
                getString(R.string.browser_save_msg, pageId), new String[]{getString(R.string.save)}, new Runnable[]{() -> {
                    BrowserActivity.this.savePrompting = false;
                    BrowserActivity.this.saveDraft(pageId);
                }});
        saveDialog.setCancelable(false);
        saveDialog.show();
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
            Toast.makeText(this, getString(R.string.browser_save_failed), Toast.LENGTH_LONG).show();
        }
    }

    /** getString(R.string.browser_save_title) in the menu: saves the page this session shows, in the same format as any saved page. */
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
            Ui.toast(this, this.store.pagesBlocked(current) ? R.string.emergency_no_pages : R.string.account_limit);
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
        Dialog existingDialog = Prompt.actions(this, getString(R.string.menu_page_session),
                getString(R.string.page_already_added), new String[]{getString(R.string.open_existing_page)}, new Runnable[]{() -> {
                    if (unsaved != null) {
                        BrowserActivity.this.store.remove(unsaved.id);
                    }
                    Browsers.open(BrowserActivity.this, existing);
                    BrowserActivity.this.finish();
                }});
        existingDialog.setCancelable(false);
        existingDialog.show();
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

    public void showMenu() {
        PopupMenu popupMenu = new PopupMenu(this, this.moreBtn);
        Menu menu = popupMenu.getMenu();
        menu.add(0, 13, 0, R.string.menu_page_session);
        menu.add(0, 14, 0, R.string.menu_save_page);
        menu.add(0, 1, 1, R.string.switch_account);
        menu.add(0, 15, 2, R.string.menu_authenticator);
        menu.add(0, 18, 2, "Fill saved login");
        menu.add(0, 6, 2, R.string.menu_rename);
        // Rarely used actions live in one submenu, so the main menu stays short.
        menu.add(0, 7, 4, R.string.menu_settings);
        menu.add(0, 8, 5, R.string.menu_remove);
        popupMenu.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() { // from class: app.androidfarming.BrowserActivity.11
            /* JADX WARN: Can't fix incorrect switch cases order, some code will duplicate */
            @Override // android.widget.PopupMenu.OnMenuItemClickListener
            public boolean onMenuItemClick(MenuItem menuItem) {
                switch (menuItem.getItemId()) {
                    case 1:
                        BrowserActivity.this.showSwitcher();
                        break;
                    case 2:
                        BrowserActivity.this.toggleDesktop();
                        break;
                    case 3:
                        if (BrowserActivity.this.currentUrl() != null) {
                            BrowserActivity.this.openExternal(BrowserActivity.this.currentUrl());
                            break;
                        }
                        break;
                    case 4:
                        BrowserActivity.this.copyLink();
                        break;
                    case 5:
                        BrowserActivity.this.shareLink();
                        break;
                    case 6:
                        BrowserActivity.this.renameCurrent();
                        break;
                    case 18:
                        BrowserActivity.this.fillSavedLogin();
                        break;
                    case 15:
                        BrowserActivity.this.openAuthenticator();
                        break;
                    case 7:
                        BrowserActivity.this.startActivity(new Intent(BrowserActivity.this, (Class<?>) SettingsActivity.class));
                        break;
                    case 8:
                        BrowserActivity.this.removeCurrent();
                        break;
                    case 9:
                        BrowserActivity.this.saveCurrentLink();
                        break;
                    case 10:
                        BrowserActivity.this.showTargetLinks();
                        break;
                    case 11:
                        try {
                            BrowserActivity.this.startActivity(new Intent("android.intent.action.VIEW_DOWNLOADS"));
                            break;
                        } catch (Exception e) {
                            Ui.toast(BrowserActivity.this, R.string.downloads_none);
                            break;
                        }
                    case 12:
                        BrowserActivity.this.openMessenger();
                        break;
                    case 13:
                        BrowserActivity.this.openPageSession();
                        break;
                    case 14:
                        BrowserActivity.this.savePageNow();
                        break;
                }
                return true;
            }
        });
        popupMenu.show();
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
            Prompt.actions(this, getString(R.string.menu_page_session), getString(R.string.page_confirm, new Object[]{str4, str2}),
                    new String[]{getString(R.string.cancel), getString(R.string.ok)},
                    new Runnable[]{null, () -> BrowserActivity.this.startPageSession(str2, str4)}).show();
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
            Ui.toast(this, this.store.pagesBlocked(find) ? R.string.emergency_no_pages : R.string.account_limit);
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

    /**
     * Switches between the desktop and mobile site. Every window still opens in desktop mode by
     * default (see onCreate); this only changes the mode for the window it is tapped in, for as
     * long as that window stays open.
     */
    public void toggleDesktop() {
        if (this.web == null) {
            return;
        }
        this.desktop = !this.desktop;
        applyUserAgent();
        updateDesktopBadge();
        updateChipWidth();
        hideError();
        String target = Links.forMode(currentUrl(), this.desktop);
        this.web.loadUrl(target != null ? target : homeUrl());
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
                    SessionManager.clearOwner(BrowserActivity.this, "acc" + BrowserActivity.this.slot());
                    try {
                        ProfileWebs.delete(find.id);
                    } catch (Throwable ignored) {
                        // The profile may still be in use by this window; its cookies are cleared below.
                    }
                    SessionManager.restore(null, new Runnable() { // from class: app.androidfarming.BrowserActivity.14.1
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
                    // Number and password first; the login opens only after Save.
                    Dialogs.credentials(BrowserActivity.this, create, new Runnable() {
                        @Override
                        public void run() {
                            Browsers.open(BrowserActivity.this, create);
                        }
                    }, new Runnable() {
                        @Override
                        public void run() {
                            BrowserActivity.this.store.remove(create.id);
                        }
                    });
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

    /** True while the view shows a https Facebook page: only then may its script hand a file to the app. */
    private boolean onFacebookPage() {
        try {
            String url = this.web == null ? null : this.web.getUrl();
            Uri uri = url == null ? null : Uri.parse(url);
            String host = uri == null ? null : uri.getHost();
            return uri != null && "https".equals(uri.getScheme()) && host != null
                    && (host.equals("facebook.com") || host.endsWith(".facebook.com"));
        } catch (Throwable t) {
            return false;
        }
    }

    /** Receives a file the page built in memory (a blob: link), and saves it into Downloads. */
    private final class BlobBridge {
        @android.webkit.JavascriptInterface
        public void save(final String dataUrl, final String name) {
            // A very large file is refused before anything is decoded.
            if (dataUrl == null || dataUrl.length() > 40_000_000) {
                runOnUiThread(() -> toastUi(R.string.download_unsupported));
                return;
            }
            runOnUiThread(() -> {
                if (onFacebookPage()) {
                    // Decoding and writing run in the background, so the screen stays responsive.
                    BgWork.run(() -> saveDataUrl(dataUrl, name));
                }
            });
        }

        @android.webkit.JavascriptInterface
        public void fail() {
            runOnUiThread(() -> Ui.toast(BrowserActivity.this, R.string.download_unsupported));
        }
    }

    /** A toast from any thread: the save runs in the background. */
    private void toastUi(final int text) {
        runOnUiThread(() -> Ui.toast(BrowserActivity.this, text));
    }

    private void saveDataUrl(String dataUrl, String name) {
        try {
            int comma = dataUrl == null ? -1 : dataUrl.indexOf(',');
            if (comma < 0 || !dataUrl.startsWith("data:")) {
                toastUi(R.string.download_unsupported);
                return;
            }
            String head = dataUrl.substring(5, comma);
            String mime = head.contains(";") ? head.substring(0, head.indexOf(';')) : head;
            if (mime.isEmpty()) {
                mime = "application/octet-stream";
            }
            String payload = dataUrl.substring(comma + 1);
            byte[] bytes = head.contains(";base64")
                    ? android.util.Base64.decode(payload, android.util.Base64.DEFAULT)
                    : Uri.decode(payload).getBytes("UTF-8");
            String safe = name == null || name.isEmpty() ? "file" : name.replaceAll("[^A-Za-z0-9._-]", "_");
            if (!safe.contains(".")) {
                String ext = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mime);
                safe += ext == null ? "" : "." + ext;
            }
            saveBytes(safe, mime, bytes);
        } catch (Throwable t) {
            toastUi(R.string.download_unsupported);
        }
    }

    private void saveBytes(final String name, final String mime, final byte[] data) {
        if (Build.VERSION.SDK_INT <= 28 && checkSelfPermission("android.permission.WRITE_EXTERNAL_STORAGE") != 0) {
            toastUi(R.string.download_permission);
            return;
        }
        BgWork.run(() -> {
            boolean ok = false;
            try {
                if (Build.VERSION.SDK_INT >= 29) {
                    android.content.ContentValues v = new android.content.ContentValues();
                    v.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name);
                    v.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime);
                    v.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                    Uri uri = getContentResolver().insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                    try (java.io.OutputStream out = getContentResolver().openOutputStream(uri)) {
                        out.write(data);
                    }
                } else {
                    java.io.File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                    dir.mkdirs();
                    try (java.io.FileOutputStream out = new java.io.FileOutputStream(new java.io.File(dir, name))) {
                        out.write(data);
                    }
                }
                ok = true;
            } catch (Throwable ignored) {
            }
            final boolean saved = ok;
            runOnUiThread(() -> Ui.toast(this, saved ? R.string.download_saved : R.string.download_unsupported));
        });
    }

    public void startDownload(String str, String str2, String str3, String str4) {
        if (str != null && str.startsWith("data:")) {
            saveDataUrl(str, "download");
            return;
        }
        if (str != null && str.startsWith("blob:") && this.web != null && onFacebookPage()) {
            // The file only exists inside the page: the page hands it over as data.
            String js = "(function(u){fetch(u).then(function(r){return r.blob()}).then(function(b){var f=new FileReader();"
                    + "f.onloadend=function(){AFBlob.save(f.result,'facebook-'+Date.now())};f.readAsDataURL(b)})"
                    + ".catch(function(){AFBlob.fail()})})(" + org.json.JSONObject.quote(str) + ");";
            this.web.evaluateJavascript(js, null);
            Ui.toast(this, R.string.download_started);
            return;
        }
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
