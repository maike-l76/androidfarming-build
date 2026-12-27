package app.androidfarming;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.util.ArrayList;
import java.util.List;

/**
 * Opens each saved login one after another in a hidden WebView and records whether it is
 * active, needs verification, is suspended, or has been signed out. Sends a summary notification at the end.
 */
public class AccountCheckService extends Service {
    private static final long TIMEOUT_MS = 30000L;
    /** Time given to late redirects after the page reports it has finished loading. */
    private static final long SETTLE_MS = 2500L;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final List<Account> queue = new ArrayList<>();
    private final List<String> summary = new ArrayList<>();
    private WebView web;
    private Account current;
    /** Changes each time an account starts or finishes, so late callbacks from an older step are ignored. */
    private int token;
    private int activeCount;
    private int problemCount;
    private int total;
    private boolean started;
    /** Accounts already retried once with their last good login in this run. */
    private final java.util.Set<String> retried = new java.util.HashSet<>();

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (started) {
            return START_NOT_STICKY;
        }
        if (AccountCheck.running(this)) {
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        started = true;
        AccountCheck.begin(this);
        AccountStore.get(this).recoverAll();
        for (Account account : AccountStore.get(this).all()) {
            if (!account.isPage()) {
                queue.add(account.copy());
            }
        }
        if (queue.isEmpty()) {
            finishAll();
            return START_NOT_STICKY;
        }
        total = queue.size();
        AccountCheck.setProgress(this, 0, total);
        try {
            web = newCheckWeb();
        } catch (Throwable th) {
            finishAll();
            return START_NOT_STICKY;
        }
        next();
        return START_NOT_STICKY;
    }

    /** A fresh WebView for one account: it takes that account's own cookie jar before it loads anything. */
    private WebView newCheckWeb() {
        WebView w = new WebView(getApplicationContext());
            android.webkit.WebSettings settings = w.getSettings();
            settings.setJavaScriptEnabled(true);
            settings.setDomStorageEnabled(true);
            settings.setAllowFileAccess(false);
            settings.setAllowContentAccess(false);
            settings.setAllowFileAccessFromFileURLs(false);
            settings.setAllowUniversalAccessFromFileURLs(false);
            settings.setMixedContentMode(android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW);
            Compat.safeBrowsing(settings);
            w.setWebViewClient(new WebViewClient() {
                @Override
                public void onPageFinished(WebView view, String url) {
                    onLoaded(url);
                }

                @Override
                public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                    if (request != null && request.isForMainFrame()) {
                        settle(token, AccountCheck.ERROR);
                    }
                }
            });
        return w;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        destroyWeb();
        AccountCheck.end(this);
        super.onDestroy();
    }

    private boolean lockSign;

    private void next() {
        if (queue.isEmpty()) {
            ui.post(new Runnable() {
                @Override
                public void run() {
                    finishAll();
                }
            });
            return;
        }
        current = queue.remove(0);
        final int my = ++token;
        AccountCheck.save(this, current.id, AccountCheck.CHECKING);
        if (!current.signedIn()) {
            settle(my, AccountCheck.LOGGED_OUT);
            return;
        }
        // Each account is checked in its own WebView and cookie jar, so the check never logs out
        // another account or a window that is open on the phone.
        if (!ProfileWebs.supported()) {
            settle(my, AccountCheck.ERROR);
            return;
        }
        destroyWeb();
        try {
            web = newCheckWeb();
            ProfileWebs.attach(web, current.id);
        } catch (RuntimeException e) {
            settle(my, AccountCheck.ERROR);
            return;
        }
        ui.postDelayed(new Runnable() {
            @Override
            public void run() {
                settle(my, AccountCheck.ERROR);
            }
        }, TIMEOUT_MS);
        final Account account = current;
        Runnable open = new Runnable() {
            @Override
            public void run() {
                if (my == token && web != null) {
                    web.loadUrl(account.plat().homeMobile);
                }
            }
        };
        // Facebook rotates the cookies of a live login. When this profile is already logged in as the same
        // user, keep those fresh cookies; writing the older saved copy over them can log the account out.
        String live = SessionManager.captureFrom(ProfileWebs.cookies(account.id), account.plat());
        boolean alreadyIn = account.cookies != null && account.plat().loggedIn(live)
                && SessionManager.sameUser(live, account.cookies);
        if (alreadyIn) {
            open.run();
        } else {
            SessionManager.restoreTo(ProfileWebs.cookies(account.id), account.plat(), account.cookies, open);
        }
    }

    private void onLoaded(final String url) {
        final int my = token;
        final Account account = current;
        ui.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (my != token || web == null) {
                    return;
                }
                web.evaluateJavascript(
                        "(function(){return (document.body ? document.body.innerText : '').slice(0,4000);})()",
                        new android.webkit.ValueCallback<String>() {
                            @Override
                            public void onReceiveValue(String value) {
                                String status = AccountCheck.classify(account.plat(), account.cookies, url, value);
                                // Words in a feed can look like a warning; only the address or an explicit
                                // "locked" notice closes the account's pages.
                                lockSign = (url != null && url.contains("/checkpoint"))
                                        || (value != null && value.toLowerCase(java.util.Locale.US).contains("your account has been locked"));
                                settle(my, status);
                            }
                        });
            }
        }, SETTLE_MS);
    }

    /** Records the result for the account that is being checked, then moves to the next one. */
    private void settle(int my, String status) {
        if (my != token || current == null) {
            return;
        }
        token++;
        ui.removeCallbacksAndMessages(null);
        // A login reported as gone may only have lost its cookies: retry once with the last good login.
        if (AccountCheck.LOGGED_OUT.equals(status) && current.goodCookies != null
                && !retried.contains(current.id)
                && current.plat().loggedIn(current.goodCookies)
                && SessionManager.sameUser(current.goodCookies, current.cookies)
                && !current.goodCookies.equals(current.cookies)) {
            retried.add(current.id);
            current.cookies = current.goodCookies;
            queue.add(0, current);
            next();
            return;
        }
        if (AccountCheck.ACTIVE.equals(status) && retried.contains(current.id)) {
            // The good login works: make it the saved login so it survives the next run.
            AccountStore.get(this).updateSession(current.id, current.cookies, null);
        }
        AccountCheck.save(this, current.id, status);
        if (AccountCheck.LOGGED_OUT.equals(status)) {
            AccountStore.get(this).markLoginRequired(current.id);
        }
        if (AccountCheck.CHECKPOINT.equals(status) && lockSign) {
            AccountStore.get(this).setLocked(current.id, true);
        }
        lockSign = false;
        if (AccountCheck.ACTIVE.equals(status)) {
            activeCount++;
        } else {
            problemCount++;
            summary.add((current.name == null ? "Account" : current.name) + ": " + AccountCheck.label(this, status));
        }
        AccountCheck.setProgress(this, activeCount + problemCount, total);
        next();
    }

    private void destroyWeb() {
        if (web != null) {
            web.stopLoading();
            web.destroy();
            web = null;
        }
    }

    private void finishAll() {
        destroyWeb();
        AccountCheck.end(this);
        notifySummary();
        stopSelf();
    }

    private void notifySummary() {
        NotificationManager manager = (NotificationManager) getSystemService("notification");
        String title;
        String text;
        if (activeCount + problemCount == 0) {
            title = getString(R.string.account_check);
            text = getString(R.string.account_check_none);
        } else if (problemCount == 0) {
            title = getString(R.string.account_check_all_good);
            text = getString(R.string.account_check_counts, activeCount, problemCount);
        } else {
            title = getString(R.string.account_check_problems);
            text = getString(R.string.account_check_counts, activeCount, problemCount);
        }
        String detail = summary.isEmpty() ? text : android.text.TextUtils.join("\n", summary);
        if (manager == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(new NotificationChannel(
                    AccountCheck.CHANNEL, getString(R.string.account_check), NotificationManager.IMPORTANCE_DEFAULT));
        }
        Intent open = new Intent(this, AccountCheckActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pending = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, AccountCheck.CHANNEL)
                : new Notification.Builder(this);
        builder.setSmallIcon(R.drawable.ic_stat_af)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(detail))
                .setContentIntent(pending)
                .setAutoCancel(true);
        manager.notify(AccountCheck.NOTIFICATION_ID, builder.build());
    }
}
