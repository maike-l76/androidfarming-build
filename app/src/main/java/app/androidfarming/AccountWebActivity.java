package app.androidfarming;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.TextView;

/**
 * One account's browser, shown as a window on the desktop. The account has its own WebView profile,
 * so its login stays separate from every other account's.
 */
public class AccountWebActivity extends Activity {
    @Override
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        final String accountId = getIntent().getStringExtra("accountId");
        final String cookies = getIntent().getStringExtra("cookies");
        final String url = getIntent().getStringExtra("url");

        final WebView web = new WebView(this);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        web.setWebViewClient(new WebViewClient());
        setContentView(web);

        try {
            ProfileWebs.attach(web, accountId);
        } catch (RuntimeException e) {
            // The WebView cannot use profiles on this phone: say so instead of mixing accounts.
            showMessage("This phone's WebView does not support separate profiles.");
            return;
        }
        SessionManager.restoreTo(ProfileWebs.cookies(accountId), Platform.FACEBOOK, cookies, new Runnable() {
            @Override
            public void run() {
                web.loadUrl(url);
            }
        });
    }

    private void showMessage(String text) {
        TextView message = new TextView(this);
        message.setText(text);
        message.setGravity(Gravity.CENTER);
        setContentView(message);
    }
}
