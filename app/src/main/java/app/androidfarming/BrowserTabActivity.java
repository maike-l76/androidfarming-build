package app.androidfarming;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

/**
 * The Browser tab. Pages and logins stay alive while it is open. It runs in its own process
 * (":browser") with its own WebView data folder, so nothing here touches the account browsers.
 * The bottom bar moves to the other sections without closing this browser.
 */
public class BrowserTabActivity extends BaseActivity {
    private static final String HOME = "https://www.google.com/";
    private static final String BROWSER = "browser";
    private static final String[] NAV_TABS = {"accounts", "pages", "links", BROWSER};
    private static final String[] NAV_LABELS = {"Accounts", "Pages", "Work Place", "Browser"};
    private static final int[] NAV_ICONS = {R.drawable.ic_users, R.drawable.ic_popup, R.drawable.ic_link, R.drawable.ic_globe};

    private EditText address;
    private ImageButton back;
    private ImageButton forward;
    private ProgressBar progress;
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

        root.addView(buildToolbar(), new LinearLayout.LayoutParams(-1, -2));

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setVisibility(View.GONE);
        root.addView(progress, new LinearLayout.LayoutParams(-1, Ui.dp(this, 2.0f)));

        web = new WebView(this);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setSupportMultipleWindows(false);
        CookieManager.getInstance().setAcceptCookie(true);
        web.setWebChromeClient(new WebChromeClient() {
            @Override // android.webkit.WebChromeClient
            public void onProgressChanged(WebView view, int newProgress) {
                progress.setProgress(newProgress);
                progress.setVisibility(newProgress >= 100 ? View.GONE : View.VISIBLE);
            }
        });
        web.setWebViewClient(new WebViewClient() {
            @Override // android.webkit.WebViewClient
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                showUrl(url);
            }

            @Override // android.webkit.WebViewClient
            public void onPageFinished(WebView view, String url) {
                showUrl(url);
            }
        });
        root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1.0f));

        root.addView(buildNavBar(), new LinearLayout.LayoutParams(-1, -2));

        setContentView(root);

        if (bundle != null) {
            web.restoreState(bundle);
        } else {
            web.loadUrl(HOME);
        }
        updateNav();
    }

    private View buildToolbar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(Ui.color(this, R.color.surface));
        int side = Ui.dp(this, 8.0f);
        bar.setPadding(side, Ui.dp(this, 8.0f), side, Ui.dp(this, 8.0f));

        back = toolbarButton(R.drawable.ic_back, new View.OnClickListener() {
            @Override // android.view.View.OnClickListener
            public void onClick(View v) {
                if (web.canGoBack()) {
                    web.goBack();
                }
            }
        });
        forward = toolbarButton(R.drawable.ic_forward, new View.OnClickListener() {
            @Override // android.view.View.OnClickListener
            public void onClick(View v) {
                if (web.canGoForward()) {
                    web.goForward();
                }
            }
        });
        ImageButton reload = toolbarButton(R.drawable.ic_refresh, new View.OnClickListener() {
            @Override // android.view.View.OnClickListener
            public void onClick(View v) {
                web.reload();
            }
        });
        ImageButton home = toolbarButton(R.drawable.ic_globe, new View.OnClickListener() {
            @Override // android.view.View.OnClickListener
            public void onClick(View v) {
                web.loadUrl(HOME);
            }
        });
        bar.addView(back);
        bar.addView(forward);
        bar.addView(reload);
        bar.addView(home);

        address = new EditText(this);
        address.setSingleLine(true);
        address.setTextSize(14.0f);
        address.setTextColor(Ui.color(this, R.color.text));
        address.setHintTextColor(Ui.color(this, R.color.muted));
        address.setHint("Search or enter address");
        address.setPadding(Ui.dp(this, 14.0f), Ui.dp(this, 9.0f), Ui.dp(this, 14.0f), Ui.dp(this, 9.0f));
        address.setBackground(Ui.card(this, 12.0f));
        address.setImeOptions(EditorInfo.IME_ACTION_GO);
        address.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_GO) {
                openTyped();
                return true;
            }
            return false;
        });
        address.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                address.selectAll();
            }
        });
        LinearLayout.LayoutParams addressParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
        addressParams.leftMargin = Ui.dp(this, 4.0f);
        addressParams.rightMargin = Ui.dp(this, 6.0f);
        bar.addView(address, addressParams);

        TextView clear = Ui.text(this, "Clear data", 13.0f, R.color.danger, true);
        clear.setGravity(Gravity.CENTER);
        clear.setPadding(Ui.dp(this, 10.0f), Ui.dp(this, 8.0f), Ui.dp(this, 10.0f), Ui.dp(this, 8.0f));
        clear.setClickable(true);
        clear.setOnClickListener(v -> confirmClear());
        bar.addView(clear, new LinearLayout.LayoutParams(-2, -2));

        return bar;
    }

    private ImageButton toolbarButton(int iconRes, View.OnClickListener listener) {
        ImageButton button = new ImageButton(this);
        button.setImageResource(iconRes);
        button.setColorFilter(Ui.color(this, R.color.text));
        button.setBackgroundColor(0);
        button.setPadding(Ui.dp(this, 8.0f), Ui.dp(this, 8.0f), Ui.dp(this, 8.0f), Ui.dp(this, 8.0f));
        button.setOnClickListener(listener);
        button.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 40.0f), Ui.dp(this, 40.0f)));
        return button;
    }

    private View buildNavBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackgroundColor(Ui.color(this, R.color.surface));
        bar.setPadding(Ui.sidePad(this, 8.0f), Ui.dp(this, 6.0f), Ui.sidePad(this, 8.0f), Ui.dp(this, 8.0f));
        for (int i = 0; i < NAV_TABS.length; i++) {
            final String tab = NAV_TABS[i];
            boolean selected = BROWSER.equals(tab);

            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setClickable(true);
            item.setOnClickListener(v -> navTo(tab));

            ImageView icon = new ImageView(this);
            icon.setImageResource(NAV_ICONS[i]);
            icon.setColorFilter(Ui.color(this, selected ? R.color.primary : R.color.muted));
            item.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 22.0f), Ui.dp(this, 22.0f)));

            TextView label = Ui.text(this, NAV_LABELS[i], 11.0f, selected ? R.color.primary : R.color.muted, true);
            label.setGravity(Gravity.CENTER);
            label.setSingleLine(true);
            item.addView(label, new LinearLayout.LayoutParams(-2, -2));

            bar.addView(item, new LinearLayout.LayoutParams(0, -2, 1.0f));
        }
        return bar;
    }

    /** Moves to another section. The browser stays open underneath, so its pages and logins survive. */
    private void navTo(String tab) {
        if (BROWSER.equals(tab)) {
            return;
        }
        if ("links".equals(tab)) {
            startActivity(new Intent(this, WorkPlaceActivity.class));
            return;
        }
        Prefs.setTab(this, tab);
        Intent intent = new Intent(this, MainActivity.class);
        intent.putExtra("tab", tab);
        intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        startActivity(intent);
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

    private void showUrl(String url) {
        if (url != null && !"about:blank".equals(url) && !address.hasFocus()) {
            address.setText(url);
        }
        updateNav();
    }

    private void updateNav() {
        if (back != null) {
            back.setAlpha(web != null && web.canGoBack() ? 1.0f : 0.35f);
        }
        if (forward != null) {
            forward.setAlpha(web != null && web.canGoForward() ? 1.0f : 0.35f);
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
        address.clearFocus();
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(address.getWindowToken(), 0);
        }
    }

    private void confirmClear() {
        new AlertDialog.Builder(this)
                .setTitle("Clear browser data?")
                .setMessage("This signs out of every site in this browser and deletes its history and cookies. Your accounts and the rest of the app are not affected.")
                .setPositiveButton("Clear", (dialog, which) -> clearAll())
                .setNegativeButton("Cancel", null)
                .show();
    }

    /** Wipes only this browser's data: cookies, storage, cache and history. Nothing else is touched. */
    private void clearAll() {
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
                address.setText("");
                web.loadUrl(HOME);
                updateNav();
                Toast.makeText(BrowserTabActivity.this, "Browser data cleared", Toast.LENGTH_SHORT).show();
            }
        });
    }
}
