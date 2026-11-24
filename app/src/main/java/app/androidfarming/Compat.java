package app.androidfarming;

import android.webkit.WebSettings;
import android.webkit.WebView;
import java.net.InetAddress;

/* loaded from: classes.dex */
final class Compat {
    static final int OVERLAY_TYPE = 2038;
    static volatile boolean webViewStarted;

    private Compat() {
    }

    public static void dataSuffix(String str) {
        try {
            WebView.class.getMethod("setDataDirectorySuffix", String.class).invoke(null, str);
        } catch (Throwable th) {
        }
    }

    public static void safeBrowsing(WebSettings webSettings) {
        try {
            WebSettings.class.getMethod("setSafeBrowsingEnabled", Boolean.TYPE).invoke(webSettings, true);
        } catch (Throwable th) {
        }
    }

    public static void warmDns() {
        Thread thread = new Thread(new Runnable() { // from class: app.androidfarming.Compat.1
            @Override // java.lang.Runnable
            public void run() {
                try {
                    InetAddress.getAllByName("m.facebook.com");
                    InetAddress.getAllByName("static.xx.fbcdn.net");
                } catch (Throwable th) {
                }
            }
        });
        thread.setDaemon(true);
        thread.start();
    }
}
