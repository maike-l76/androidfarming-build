package app.androidfarming;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * Remove followers: opens every page this link followed, one after another, presses Unfollow,
 * then closes the page and moves on. Runs in this app's own window, one page at a time.
 */
public class UnfollowActivity extends Activity {
    private static final long STEP_TIMEOUT_MS = 50000L;
    private static final long BETWEEN_MS = 1200L;

    /** Work handed over by the caller: one account and one page URL per item. */
    private static final List<Account> queueAccounts = new ArrayList<>();
    private static String queueUrl;
    private static volatile boolean running;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private WebView web;
    private TextView status;
    private List<Account> accounts;
    private int index = -1;
    private int unfollowed;
    private int failed;
    private boolean armed;
    private boolean finishedAll;
    private final Runnable watchdog = () -> report("timeout");

    /** Starts the pass. Returns false when a pass is already running or nothing can be done. */
    public static boolean start(Context context, String url, List<Account> pages) {
        if (running || pages == null || pages.isEmpty() || url == null) {
            return false;
        }
        synchronized (queueAccounts) {
            queueAccounts.clear();
            queueAccounts.addAll(pages);
            queueUrl = url;
        }
        running = true;
        Intent intent = new Intent(context, UnfollowActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
        return true;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        synchronized (queueAccounts) {
            accounts = new ArrayList<>(queueAccounts);
        }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getResources().getColor(R.color.bg));
        status = new TextView(this);
        status.setTextColor(getResources().getColor(R.color.text));
        status.setTextSize(15f);
        status.setGravity(Gravity.CENTER);
        int pad = Ui.dp(this, 14f);
        status.setPadding(pad, pad, pad, pad);
        root.addView(status, new LinearLayout.LayoutParams(-1, -2));
        web = new WebView(this);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        web.addJavascriptInterface(new Bridge(), "AFUnfollow");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                if (armed && !finishedAll && url != null && !url.startsWith("about:")) {
                    armed = false;
                    view.evaluateJavascript(SCRIPT, null);
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return false;
            }
        });
        root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
        next();
    }

    private void next() {
        index++;
        if (accounts == null || index >= accounts.size()) {
            finishAll();
            return;
        }
        Account account = accounts.get(index);
        status.setText("Removing followers  " + (index + 1) + " / " + accounts.size()
                + "\nUnfollowed " + unfollowed + "  ·  Not found " + failed);
        armed = false;
        web.stopLoading();
        web.loadUrl("about:blank");
        handler.removeCallbacks(watchdog);
        handler.postDelayed(watchdog, STEP_TIMEOUT_MS);
        // Each page gets its own account's sign-in, then the link is opened.
        SessionManager.restore(account.plat(), account.cookies, () -> runOnUiThread(() -> {
            armed = true;
            web.loadUrl(Links.forMode(queueUrl, false));
        }));
    }

    private void report(String result) {
        if (finishedAll) {
            return;
        }
        handler.removeCallbacks(watchdog);
        if ("ok".equals(result)) {
            unfollowed++;
        } else {
            failed++;
        }
        handler.postDelayed(this::next, BETWEEN_MS);
    }

    private void finishAll() {
        finishedAll = true;
        running = false;
        status.setText("Done. Unfollowed " + unfollowed + " of " + (accounts == null ? 0 : accounts.size()));
        Toast.makeText(this, "Remove followers finished", Toast.LENGTH_SHORT).show();
        handler.postDelayed(this::finish, 1500L);
    }

    @Override
    protected void onDestroy() {
        finishedAll = true;
        running = false;
        handler.removeCallbacksAndMessages(null);
        if (web != null) {
            web.destroy();
        }
        super.onDestroy();
    }

    private final class Bridge {
        @JavascriptInterface
        public void done(final String result) {
            runOnUiThread(() -> report(result));
        }
    }

    /** Unfollow step: presses Following, then Unfollow in its menu, then reports what it saw. */
    private static final String SCRIPT = "(function(){\n" +
            "if(window.__afUnf)return;window.__afUnf=true;\n" +
            "var FOLLOW=['follow','\\u09AB\\u09B2\\u09CB'];\n" +
            "var FOLLOWING=['following','\\u09AB\\u09B2\\u09CB\\u09AF\\u09BC\\u09BF\\u0982'];\n" +
            "var UNFOLLOW=['unfollow','\\u0986\\u09A8\\u09AB\\u09B2\\u09CB'];\n" +
            "var started=Date.now(),lastTap=0,clickedUnfollow=false,reported=false,timer=null;\n" +
            "function norm(s){return (s||'').split(' ').filter(function(x){return x.length>0;}).join(' ').toLowerCase();}\n" +
            "function find(list){var els=document.querySelectorAll('button,a,[role=button],[role=menuitem],[role=option],span,div');\n" +
            "for(var i=0;i<els.length&&i<3000;i++){var el=els[i];var t=norm(el.textContent);\n" +
            "if(t.length>0&&t.length<=20&&list.indexOf(t)>=0&&el.getClientRects().length>0)return el;}\n" +
            "return null;}\n" +
            "function report(s){if(reported)return;reported=true;if(timer)clearInterval(timer);try{AFUnfollow.done(s);}catch(e){}}\n" +
            "function tap(el){try{el.scrollIntoView({block:'center'});}catch(e){}try{el.click();}catch(e){}lastTap=Date.now();}\n" +
            "function tick(){\n" +
            "if(reported)return;\n" +
            "if(Date.now()-started>45000){report('timeout');return;}\n" +
            "var u=find(UNFOLLOW);\n" +
            "if(u){clickedUnfollow=true;tap(u);return;}\n" +
            "if(clickedUnfollow&&find(FOLLOW)){report('ok');return;}\n" +
            "if(Date.now()-lastTap<2500)return;\n" +
            "var f=find(FOLLOWING);\n" +
            "if(f){tap(f);return;}\n" +
            "if(find(FOLLOW)){report('ok');return;}\n" +
            "if(Date.now()-started>25000){report('notfound');}\n" +
            "}\n" +
            "timer=setInterval(tick,1500);\n" +
            "})();\n";
}
