package app.androidfarming;

import android.app.Service;
import android.content.Intent;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.webkit.WebView;

/* loaded from: classes.dex */
public abstract class WarmService extends Service {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private WebView web;

    abstract int slot();

    @Override // android.app.Service
    public int onStartCommand(Intent intent, int i, int i2) {
        if (!Compat.webViewStarted) {
            Compat.webViewStarted = true;
            try {
                Compat.dataSuffix("acc" + slot());
                this.web = new WebView(getApplicationContext());
                this.web.getSettings().setAllowFileAccess(false);
            } catch (Throwable th) {
                this.web = null;
            }
        }
        // Drop the stop from an earlier start, so it cannot stop this newer start early.
        this.handler.removeCallbacksAndMessages(null);
        this.handler.postDelayed(new Runnable() { // from class: app.androidfarming.WarmService.1
            @Override // java.lang.Runnable
            public void run() {
                WarmService.this.stopSelf();
            }
        }, 1500L);
        return 2;
    }

    @Override // android.app.Service
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override // android.app.Service
    public void onDestroy() {
        this.handler.removeCallbacksAndMessages(null);
        if (this.web != null) {
            this.web.destroy();
            this.web = null;
        }
        super.onDestroy();
    }
}
