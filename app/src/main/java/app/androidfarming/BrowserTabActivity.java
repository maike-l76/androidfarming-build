package app.androidfarming;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * The Browser tab. A plain browser that keeps its pages and logins while it stays open.
 * It runs in its own process (":browser") with its own WebView data folder, so its cookies and
 * storage never touch the account browsers. "Close Browser" wipes only this browser's data.
 */
public class BrowserTabActivity extends BaseActivity {
    private static final String HOME = "https://www.google.com/";

    private EditText address;
    private WebView web;

    @Override // app.androidfarming.BaseActivity
    protected boolean useLoader() {
        return false;
    }

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public void onCreate(Bundle bundle) {
        // Must run before any WebView is created in this process: gives this browser its own data folder.
        Compat.dataSuffix("browser");
        super.onCreate(bundle);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.color.bg));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(Ui.sidePad(this, 16.0f), Ui.dp(this, 10.0f), Ui.sidePad(this, 16.0f), Ui.dp(this, 10.0f));

        address = new EditText(this);
        address.setSingleLine(true);
        address.setTextSize(15.0f);
        address.setTextColor(Ui.color(this, R.color.text));
        address.setHintTextColor(Ui.color(this, R.color.muted));
        address.setHint("Search or type a web address");
        address.setPadding(Ui.dp(this, 14.0f), Ui.dp(this, 10.0f), Ui.dp(this, 14.0f), Ui.dp(this, 10.0f));
        address.setBackground(Ui.card(this, 14.0f));
        address.setImeOptions(EditorInfo.IME_ACTION_GO);
        address.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_GO) {
                openTyped();
                return true;
            }
            return false;
        });
        top.addView(address, new LinearLayout.LayoutParams(0, -2, 1.0f));

        TextView go = Ui.text(this, "Go", 14.0f, R.color.primary_text, true);
        go.setGravity(Gravity.CENTER);
        go.setPadding(Ui.dp(this, 14.0f), Ui.dp(this, 10.0f), Ui.dp(this, 14.0f), Ui.dp(this, 10.0f));
        go.setBackground(Ui.shape(Ui.color(this, R.color.primary_soft), Ui.dp(this, 14.0f)));
        go.setOnClickListener(v -> openTyped());
        LinearLayout.LayoutParams goParams = new LinearLayout.LayoutParams(-2, -2);
        goParams.leftMargin = Ui.dp(this, 8.0f);
        top.addView(go, goParams);

        root.addView(top, new LinearLayout.LayoutParams(-1, -2));

        web = new WebView(this);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setSupportMultipleWindows(false);
        CookieManager.getInstance().setAcceptCookie(true);
        web.setWebViewClient(new WebViewClient() {
            @Override // android.webkit.WebViewClient
            public void onPageFinished(WebView view, String url) {
                if (url != null && !"about:blank".equals(url)) {
                    address.setText(url);
                }
            }
        });
        root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1.0f));

        TextView close = Ui.text(this, "Close Browser & clear all data", 14.0f, R.color.primary_text, true);
        close.setGravity(Gravity.CENTER);
        close.setPadding(Ui.dp(this, 16.0f), Ui.dp(this, 14.0f), Ui.dp(this, 16.0f), Ui.dp(this, 14.0f));
        close.setBackground(Ui.shape(Ui.color(this, R.color.primary_soft), Ui.dp(this, 14.0f)));
        close.setOnClickListener(v -> closeAndClear());
        LinearLayout.LayoutParams closeParams = new LinearLayout.LayoutParams(-1, -2);
        closeParams.setMargins(Ui.sidePad(this, 16.0f), Ui.dp(this, 8.0f), Ui.sidePad(this, 16.0f), Ui.dp(this, 12.0f));
        root.addView(close, closeParams);

        setContentView(root);

        if (bundle != null) {
            web.restoreState(bundle);
        } else {
            web.loadUrl(HOME);
        }
    }

    @Override // android.app.Activity
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        web.saveState(outState);
    }

    @Override // android.app.Activity
    public void onBackPressed() {
        if (web.canGoBack()) {
            web.goBack();
        } else {
            // Keep the browser open (and its logins) by moving it behind the app instead of closing it.
            moveTaskToBack(true);
        }
    }

    private void openTyped() {
        String text = address.getText().toString().trim();
        if (text.isEmpty()) {
            return;
        }
        String url;
        if (text.startsWith("http://") || text.startsWith("https://")) {
            url = text;
        } else if (text.contains(".") && !text.contains(" ")) {
            url = "https://" + text;
        } else {
            url = "https://www.google.com/search?q=" + android.net.Uri.encode(text);
        }
        web.loadUrl(url);
        hideKeyboard(address);
    }

    private void hideKeyboard(View view) {
        android.view.inputmethod.InputMethodManager imm =
                (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
        }
    }

    /** Wipes only this browser's data: its cookies, storage, cache and history. Nothing else is touched. */
    private void closeAndClear() {
        web.stopLoading();
        web.clearHistory();
        web.clearFormData();
        web.clearCache(true);
        final CookieManager cookies = CookieManager.getInstance();
        cookies.removeAllCookies(new ValueCallback<Boolean>() {
            @Override // android.webkit.ValueCallback
            public void onReceiveValue(Boolean removed) {
                cookies.flush();
                WebStorage.getInstance().deleteAllData();
                web.loadUrl("about:blank");
                address.setText("");
                Toast.makeText(BrowserTabActivity.this, "Browser data cleared", Toast.LENGTH_SHORT).show();
            }
        });
    }
}
