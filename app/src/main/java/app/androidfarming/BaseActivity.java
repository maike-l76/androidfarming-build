package app.androidfarming;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;

/* loaded from: classes.dex */
abstract class BaseActivity extends Activity {
    protected LoadingView loading;
    private int localeVersion;

    /**
     * The manifest locks most screens to landscape. In normal (phone) mode a screen that is
     * opened on its own must follow the phone's rotation so it shows upright. Screens inside
     * the desktop are never changed here: the desktop sets the orientation for them.
     */
    static void followPhoneRotation(Activity activity) {
        if (activity.getParent() == null && !Prefs.landscape(activity)) {
            activity.setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        }
    }

    protected boolean holdLoading() {
        return false;
    }

    protected boolean useLoader() {
        return true;
    }

    /** Screens that show a web page turn this off, so the page itself is never tilted. */
    protected boolean animateEntrance() {
        return true;
    }

    /** The widest a screen's content may be (dp). 0 means no limit: the screen uses the whole window. */
    protected int readableMaxDp() {
        // Inside the desktop a screen fills its window; on a phone it is kept to a readable width.
        return DesktopActivity.isOpen() ? 0 : 760;
    }

    /** Normal mode on a sideways screen shows a tall, phone-shaped screen. The desktop turns this off. */
    protected boolean phoneFrame() {
        return true;
    }

    private View readable(View view) {
        // Normal mode: the frame decides from the real window size (tall when the phone is sideways).
        boolean tall = phoneFrame() && !Prefs.landscape(this);
        android.util.DisplayMetrics m = getResources().getDisplayMetrics();
        String info = "tall=" + tall + " landscapePref=" + Prefs.landscape(this)
                + " display=" + m.widthPixels + "x" + m.heightPixels + " density=" + m.density;
        if (tall) {
            return new PhoneFrame(this, view, readableMaxDp(), info);
        }
        int max = readableMaxDp();
        FrameLayout column = new FrameLayout(this);
        if (max <= 0) {
            column.addView(view, new FrameLayout.LayoutParams(-1, -1));
        } else {
            ReadableWidthFrame readable = new ReadableWidthFrame(this, Ui.dp(this, max));
            readable.addView(view, new FrameLayout.LayoutParams(-1, -1));
            column.addView(readable, new FrameLayout.LayoutParams(-1, -1));
        }
        column.addView(debugLabel(info), new FrameLayout.LayoutParams(-2, -2, android.view.Gravity.TOP | android.view.Gravity.START));
        return column;
    }

    /** Temporary, on-screen: shows which layout path this screen took (for checking on a phone). */
    android.widget.TextView debugLabel(String text) {
        android.widget.TextView label = new android.widget.TextView(this);
        label.setText(text);
        label.setTextSize(11.0f);
        label.setTextColor(0xFFFF0000);
        label.setBackgroundColor(0xDDFFFFFF);
        label.setPadding(Ui.dp(this, 4.0f), Ui.dp(this, 2.0f), Ui.dp(this, 4.0f), Ui.dp(this, 2.0f));
        return label;
    }

    @Override // android.app.Activity
    public void setContentView(View view) {
        if (!useLoader()) {
            super.setContentView(readable(view));
            if (animateEntrance()) {
                Motion.stagger(view);
            }
            return;
        }
        FrameLayout frameLayout = new FrameLayout(this);
        frameLayout.addView(readable(view), new FrameLayout.LayoutParams(-1, -1));
        final LoadingView loadingView = new LoadingView(this);
        this.loading = loadingView;
        frameLayout.addView(loadingView, new FrameLayout.LayoutParams(-1, -1));
        super.setContentView(frameLayout);
        if (animateEntrance()) {
            Motion.stagger(view);
        }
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
        followPhoneRotation(this);
        super.onCreate(bundle);
        this.localeVersion = LocaleHelper.version;
        if (Prefs.secureScreen(this)) {
            getWindow().setFlags(8192, 8192);
        }
        styleSystemBars();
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
            final Context app = getApplicationContext();
            BgWork.run(() -> Popups.closeAll(app));
            Intent intent = new Intent(this, (Class<?>) LockActivity.class);
            intent.putExtra("mode", "verify");
            startActivity(intent);
        } else {
            getWindow().getDecorView().setVisibility(0);
        }
        if (this.localeVersion != LocaleHelper.version) {
            this.localeVersion = LocaleHelper.version;
            refreshScreen();
        }
    }

    protected boolean isNight() {
        return (getResources().getConfiguration().uiMode & 48) == 32;
    }

    public void styleSystemBars() {
        Ui.styleBars(this);
    }

    /**
     * Rebuilds the screen after a setting changed. A screen that runs inside the desktop cannot be
     * recreated, so there it simply keeps running; the new setting applies when the window is opened again.
     */
    protected void refreshScreen() {
        if (getParent() == null) {
            recreate();
        }
    }
}
