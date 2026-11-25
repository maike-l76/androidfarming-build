package app.androidfarming;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.widget.FrameLayout;

/* loaded from: classes.dex */
abstract class BaseActivity extends Activity {
    protected LoadingView loading;
    private int localeVersion;

    protected boolean holdLoading() {
        return false;
    }

    protected boolean useLoader() {
        return true;
    }

    @Override // android.app.Activity
    public void setContentView(View view) {
        if (!useLoader()) {
            super.setContentView(view);
            return;
        }
        FrameLayout frameLayout = new FrameLayout(this);
        frameLayout.addView(view, new FrameLayout.LayoutParams(-1, -1));
        final LoadingView loadingView = new LoadingView(this);
        this.loading = loadingView;
        frameLayout.addView(loadingView, new FrameLayout.LayoutParams(-1, -1));
        super.setContentView(frameLayout);
        loadingView.show(holdLoading() ? 12000L : 600L);
        if (!holdLoading()) {
            frameLayout.postDelayed(new Runnable() { // from class: app.androidfarming.BaseActivity.1
                @Override // java.lang.Runnable
                public void run() {
                    loadingView.hide();
                }
            }, 260L);
        }
    }

    protected void showLoading(long j) {
        if (this.loading != null) {
            this.loading.show(j);
        }
    }

    /* JADX INFO: Access modifiers changed from: protected */
    public void hideLoading() {
        if (this.loading != null) {
            this.loading.hide();
        }
    }

    @Override // android.app.Activity, android.view.ContextThemeWrapper, android.content.ContextWrapper
    protected void attachBaseContext(Context context) {
        super.attachBaseContext(LocaleHelper.wrap(context));
    }

    @Override // android.app.Activity
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        this.localeVersion = LocaleHelper.version;
        if (Prefs.secureScreen(this)) {
            getWindow().setFlags(8192, 8192);
        }
        styleSystemBars();
        transition(true);
    }

    /** A short slide-and-fade when a screen opens or closes. The splash screen has its own animation. */
    private void transition(boolean open) {
        if (this instanceof SplashActivity) {
            return;
        }
        int enter = open ? R.anim.screen_in : R.anim.screen_hold;
        int exit = open ? R.anim.screen_hold : R.anim.screen_out;
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(open ? OVERRIDE_TRANSITION_OPEN : OVERRIDE_TRANSITION_CLOSE, enter, exit);
        } else {
            overridePendingTransition(enter, exit);
        }
    }

    @Override // android.app.Activity
    public void finish() {
        super.finish();
        transition(false);
    }

    @Override // android.app.Activity
    public void onPause() {
        super.onPause();
        if (AppLock.enabled(this) && !AppLock.needsUnlock(this)) {
            AppLock.touch(this);
        }
    }

    @Override // android.app.Activity
    public void onResume() {
        super.onResume();
        if (!(this instanceof SplashActivity) && !(this instanceof OnboardingActivity) && AppLock.needsUnlock(this)) {
            getWindow().getDecorView().setVisibility(4);
            Intent intent = new Intent(this, (Class<?>) LockActivity.class);
            intent.putExtra("mode", "verify");
            startActivity(intent);
        } else {
            getWindow().getDecorView().setVisibility(0);
        }
        if (this.localeVersion != LocaleHelper.version) {
            this.localeVersion = LocaleHelper.version;
            recreate();
        }
    }

    protected boolean isNight() {
        return (getResources().getConfiguration().uiMode & 48) == 32;
    }

    public void styleSystemBars() {
        Window window = getWindow();
        int color = Ui.color(this, R.color.bg);
        window.setStatusBarColor(color);
        window.setNavigationBarColor(color);
        View decorView = window.getDecorView();
        int systemUiVisibility = decorView.getSystemUiVisibility();
        decorView.setSystemUiVisibility(isNight() ? systemUiVisibility & (-17) : systemUiVisibility | 16);
    }
}
