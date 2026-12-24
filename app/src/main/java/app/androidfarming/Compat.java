package app.androidfarming;

import android.webkit.WebSettings;
import android.webkit.WebView;
import android.os.Build;
import java.net.InetAddress;
import java.util.concurrent.atomic.AtomicBoolean;

/* loaded from: classes.dex */
final class Compat {
    static final int OVERLAY_TYPE = 2038;
    private static String configuredSuffix;
    private static final AtomicBoolean DNS_WARMING = new AtomicBoolean(false);

    private Compat() {
    }

    public static synchronized boolean dataSuffix(String suffix) {
        if (Build.VERSION.SDK_INT < 28) {
            return true;
        }
        if (suffix == null || !suffix.matches("[A-Za-z0-9_.-]{1,64}")) {
            CrashLog.trace(AppContext.get(), "WebView data suffix rejected");
            return false;
        }
        if (configuredSuffix != null) {
            return configuredSuffix.equals(suffix);
        }
        try {
            WebView.setDataDirectorySuffix(suffix);
            configuredSuffix = suffix;
            return true;
        } catch (Throwable error) {
            CrashLog.record("WebView data directory suffix could not be configured", error);
            return false;
        }
    }

    public static void safeBrowsing(WebSettings webSettings) {
        try {
            WebSettings.class.getMethod("setSafeBrowsingEnabled", Boolean.TYPE).invoke(webSettings, true);
        } catch (Throwable th) {
        }
    }

    public static void warmDns() {
        if (!DNS_WARMING.compareAndSet(false, true)) {
            return;
        }
        Thread thread = new Thread(new Runnable() { // from class: app.androidfarming.Compat.1
            @Override // java.lang.Runnable
            public void run() {
                try {
                    InetAddress.getAllByName("m.facebook.com");
                    InetAddress.getAllByName("static.xx.fbcdn.net");
                } catch (Throwable th) {
                    // DNS warmup is best-effort and must never affect window startup.
                }
            }
        });
        thread.setDaemon(true);
        thread.start();
    }
}
