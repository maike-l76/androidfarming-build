package app.androidfarming;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;

/* loaded from: classes.dex */
public abstract class BaseActivity extends Activity {
    protected LoadingView loading;
    private int localeVersion;
    private NetGuard netGuard;

    /**
     * Every normal app screen follows the saved application-wide display mode.
     * The running-window workspace always owns its separate Landscape orientation.
     */
    public static void followPhoneRotation(Activity activity) {
        if (activity == null || activity.getParent() != null || activity instanceof DesktopActivity) {
            return;
        }
        // Ordinary app screens use manifest orientation="behind". They must inherit the
        // already-correct orientation from the previous app screen, not request portrait /
        // landscape again during every Activity creation (which causes a visible rotation flash).
        if (activity.getRequestedOrientation()
                == android.content.pm.ActivityInfo.SCREEN_ORIENTATION_BEHIND) {
            return;
        }
        applyDisplayMode(activity, Prefs.landscape(activity));
    }

    /** Apply a real mode change only when the user changes the saved app-wide display mode. */
    public static void applyDisplayMode(Activity activity, boolean landscape) {
        if (activity == null || activity.getParent() != null || activity instanceof DesktopActivity) {
            return;
        }
        int orientation = landscape
                ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
        if (activity.getRequestedOrientation() != orientation) {
            activity.setRequestedOrientation(orientation);
        }
    }

    /**
     * Persist and apply a user-requested display-mode change exactly once.
     * MainActivity and SettingsActivity consume orientation config changes themselves,
     * so they need an explicit rebuild. Other screens let Android perform its normal
     * single configuration recreation; calling recreate() as well would rebuild twice.
     */
    public static void changeDisplayMode(Activity activity, boolean landscape) {
        if (activity == null || activity.getParent() != null || activity instanceof DesktopActivity) {
            return;
        }
        if (Prefs.landscape(activity) == landscape) {
            return;
        }
        Prefs.setLandscape(activity, landscape);
        applyDisplayMode(activity, landscape);
        // Settings consumes orientation configuration changes itself, so rebuild it explicitly.
        // MainActivity and OrderPageActivity allow Android to perform one normal recreation after
        // the orientation changes; an extra recreate here caused a second visual transition.
        if (activity instanceof SettingsActivity) {
            activity.recreate();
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
        // Landscape mode is a full-canvas app layout; Normal mode keeps a readable phone column.
        return getParent() != null || Prefs.landscape(this) ? 0 : 760;
    }

    /** Normal mode keeps a phone frame on wide displays; Landscape mode uses the full canvas. */
    protected boolean phoneFrame() {
        return !Prefs.landscape(this);
    }

    private View readable(View view) {
        // Run-workspace screens fill their landscape window; standalone Activities keep the phone frame.
        boolean hostedInComputer = getParent() != null;
        if (phoneFrame() && !hostedInComputer) {
            return new PhoneFrame(this, view, readableMaxDp());
        }
        int max = readableMaxDp();
        if (max <= 0) {
            return view;
        }
        ReadableWidthFrame column = new ReadableWidthFrame(this, Ui.dp(this, max));
        column.addView(view, new FrameLayout.LayoutParams(-1, -1));
        return column;
    }

    @Override // android.app.Activity
    public void setContentView(View view) {
        // A screen that is ready at once gets no cover at all: the cover used to swallow the first taps and
        // looked like a black flash. Only screens that wait for a web page keep the loading cover.
        View appView = view;
        if (getParent() == null && !(this instanceof DesktopActivity)
                && !(this instanceof SplashActivity) && Prefs.landscape(this)) {
            appView = Navigation.wrapLandscape(this, view);
        }
        if (!useLoader() || !holdLoading()) {
            super.setContentView(readable(appView));
            return;
        }
        FrameLayout frameLayout = new FrameLayout(this);
        frameLayout.addView(readable(appView), new FrameLayout.LayoutParams(-1, -1));
        final LoadingView loadingView = new LoadingView(this).textOnly();
        loadingView.setCaption("Connecting to server");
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
        styleSystemBars();
    }

    @Override // android.app.Activity
    protected void onStart() {
        super.onStart();
        if (netGuard == null) {
            netGuard = new NetGuard(this);
        }
        netGuard.start();
    }

    @Override // android.app.Activity
    protected void onStop() {
        super.onStop();
        if (netGuard != null) {
            netGuard.stop();
        }
    }

    @Override // android.app.Activity
    public void onResume() {
        super.onResume();
        followPhoneRotation(this);
        styleSystemBars();
        if (this.localeVersion != LocaleHelper.version) {
            this.localeVersion = LocaleHelper.version;
            refreshScreen();
        }
    }

    @Override // android.app.Activity
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            styleSystemBars();
        }
    }

    /** Apply the same native transition to every normal screen in the app task. */
    @Override
    public void startActivity(Intent intent) {
        super.startActivity(intent);
        // Use the shared transition for app-to-app navigation only. System screens
        // (installer, chooser, permission settings) keep their native Android animation.
        if (getParent() == null && intent != null && intent.getComponent() != null
                && getPackageName().equals(intent.getComponent().getPackageName())) {
            // Android selects the matching res/anim-land version automatically in Landscape.
            overridePendingTransition(R.anim.nav_enter, R.anim.nav_exit);
        }
    }

    /** All top-level screens leave with the same reverse transition. */
    @Override
    public void finish() {
        super.finish();
        if (getParent() == null) {
            // Android selects the matching res/anim-land version automatically in Landscape.
            overridePendingTransition(R.anim.nav_pop_enter, R.anim.nav_pop_exit);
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
