package app.androidfarming;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.TextView;

/**
 * One account's browser, shown as a window on the desktop. The account has its own WebView profile,
 * so its login stays separate from every other account's. With a link it runs the Follow script,
 * and the window closes itself when the page is done.
 */
public class AccountWebActivity extends Activity {
    /** A run window gives up after this long, the same limit the floating windows had. */
    private static final long RUN_LIMIT_MS = 180000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private String winId;
    private boolean run;
    private boolean finished;
    private WebView web;

    @Override
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        final String accountId = getIntent().getStringExtra("accountId");
        final String cookies = getIntent().getStringExtra("cookies");
        final String url = getIntent().getStringExtra("url").replace("://m.facebook.com", "://www.facebook.com");
        this.winId = getIntent().getStringExtra("winId");
        this.run = this.winId != null;

        this.web = new WebView(this);
        WebSettings settings = this.web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        // The whole desktop page fits the small window (scaled down), instead of being cut off.
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        // Run windows show the desktop Facebook site, the same as the floating windows did.
        String ua = settings.getUserAgentString();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("Chrome/([0-9.]+)").matcher(ua);
        settings.setUserAgentString("Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/"
                + (m.find() ? m.group(1) : "124.0.0.0") + " Safari/537.36");
        if (this.run) {
            this.web.addJavascriptInterface(new Bridge(), "AFField");
        }
        this.web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String pageUrl) {
                if (AccountWebActivity.this.run && !AccountWebActivity.this.finished) {
                    view.evaluateJavascript(PopupService.FIELD_SCRIPT, null);
                    view.evaluateJavascript(PopupService.actionScriptFor(AccountWebActivity.this), null);
                }
            }
        });
        setContentView(this.web);

        try {
            ProfileWebs.attach(this.web, accountId);
        } catch (RuntimeException e) {
            // The WebView cannot use profiles on this phone: say so instead of mixing accounts.
            showMessage("This phone's WebView does not support separate profiles.");
            return;
        }
        SessionManager.restoreTo(ProfileWebs.cookies(accountId), Platform.FACEBOOK, cookies, new Runnable() {
            @Override
            public void run() {
                AccountWebActivity.this.web.loadUrl(url);
            }
        });
        if (this.run) {
            this.handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    done("timeout");
                }
            }, RUN_LIMIT_MS);
        }
    }

    @Override
    protected void onDestroy() {
        this.handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    /** Ends a run window once: reports to the desktop, which closes it and opens the next account. */
    private void done(String result) {
        if (this.finished || !this.run) {
            return;
        }
        this.finished = true;
        DesktopActivity.finishRunWindow(this.winId, result);
    }

    private void showMessage(String text) {
        TextView message = new TextView(this);
        message.setText(text);
        message.setGravity(Gravity.CENTER);
        setContentView(message);
    }

    /** The bridge the Follow script calls: taps and the result. Calls come from a background thread. */
    private final class Bridge {
        @JavascriptInterface
        public void done(String result) {
            AccountWebActivity.this.handler.post(new Runnable() {
                @Override
                public void run() {
                    AccountWebActivity.this.done(result);
                }
            });
        }

        @JavascriptInterface
        public void tap(double x, double y) {
            final float vx = (float) (x * AccountWebActivity.this.web.getScale());
            final float vy = (float) (y * AccountWebActivity.this.web.getScale());
            AccountWebActivity.this.handler.post(new Runnable() {
                @Override
                public void run() {
                    sendTap(vx, vy);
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

    private void sendTap(float x, float y) {
        long t = SystemClock.uptimeMillis();
        MotionEvent down = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0);
        MotionEvent up = MotionEvent.obtain(t, t + 60L, MotionEvent.ACTION_UP, x, y, 0);
        this.web.dispatchTouchEvent(down);
        this.web.dispatchTouchEvent(up);
        down.recycle();
        up.recycle();
    }
}
