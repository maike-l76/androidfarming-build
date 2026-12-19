package app.androidfarming;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import java.io.File;

/* loaded from: classes.dex */
public class SplashActivity extends BaseActivity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable go = new Runnable() { // from class: app.androidfarming.SplashActivity.1
        @Override // java.lang.Runnable
        public void run() {
            SplashActivity.this.next();
        }
    };

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public /* bridge */ /* synthetic */ void onPause() {
        super.onPause();
    }

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public /* bridge */ /* synthetic */ void setContentView(View view) {
        super.setContentView(view);
    }

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public void onResume() {
        super.onResume();
    }

    @Override // app.androidfarming.BaseActivity
    protected boolean useLoader() {
        return false;
    }

    @Override // app.androidfarming.BaseActivity
    public void styleSystemBars() {
        getWindow().setStatusBarColor(0);
        getWindow().setNavigationBarColor(0);
        getWindow().getDecorView().setSystemUiVisibility(1792);
    }

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public void onCreate(Bundle bundle) {
        // Lock to the mode chosen in Settings before the first frame, so the splash never turns on opening.
        setRequestedOrientation(Prefs.landscape(this)
                ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        super.onCreate(bundle);
        FrameLayout frameLayout = new FrameLayout(this);
        frameLayout.setBackgroundResource(R.drawable.ic_launcher_bg);
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        linearLayout.setGravity(1);
        ImageView imageView = new ImageView(this);
        imageView.setImageResource(R.drawable.ic_launcher_af);
        linearLayout.addView(imageView, new LinearLayout.LayoutParams(Ui.dp(this, 150.0f), Ui.dp(this, 150.0f)));
        TextView text = Ui.text(this, getString(R.string.app_name), 30.0f, R.color.text, true);
        text.setLetterSpacing(0.02f);
        linearLayout.addView(text, new LinearLayout.LayoutParams(-2, -2));
        TextView text2 = Ui.text(this, getString(R.string.tagline), 14.0f, R.color.muted, false);
        text2.setAlpha(0.8f);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
        layoutParams.topMargin = Ui.dp(this, 6.0f);
        linearLayout.addView(text2, layoutParams);
        ProgressBar progressBar = new ProgressBar(this);
        progressBar.setIndeterminate(true);
        progressBar.setIndeterminateTintList(ColorStateList.valueOf(getColor(R.color.primary)));
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(Ui.dp(this, 28.0f), Ui.dp(this, 28.0f));
        layoutParams2.topMargin = Ui.dp(this, 28.0f);
        linearLayout.addView(progressBar, layoutParams2);
        frameLayout.addView(linearLayout, new FrameLayout.LayoutParams(-2, -2, 17));
        setContentView(frameLayout);
        linearLayout.setAlpha(0.0f);
        linearLayout.setScaleX(0.88f);
        linearLayout.setScaleY(0.88f);
        linearLayout.animate().alpha(1.0f).scaleX(1.0f).scaleY(1.0f).setDuration(450L).start();
        cleanOldPhotos();
        AccountStore.get(this);
        this.handler.postDelayed(this.go, 400L);
    }

    private void cleanOldPhotos() {
        try {
            File[] listFiles = getFilesDir().listFiles();
            if (listFiles != null) {
                for (File file : listFiles) {
                    if (file.getName().startsWith("avatar_")) {
                        file.delete();
                    }
                }
            }
        } catch (Exception e) {
        }
    }

    public void next() {
        if (!isFinishing()) {
            Intent intent = DesktopActivity.homeIntent(this);
            intent.putExtra("first_run", true);
            startActivity(intent);
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            finish();
        }
    }

    @Override // android.app.Activity
    protected void onDestroy() {
        this.handler.removeCallbacks(this.go);
        super.onDestroy();
    }

    @Override // android.app.Activity
    public void onBackPressed() {
    }
}
