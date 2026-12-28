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
        // Start in the normal portrait Order Page. The run workspace opens in landscape only after Start.
        Prefs.setLandscape(this, false);
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        super.onCreate(bundle);
        FrameLayout frameLayout = new FrameLayout(this);
        frameLayout.setBackgroundColor(Ui.color(this, R.color.bg));
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        linearLayout.setGravity(1);
        ImageView imageView = new ImageView(this);
        Ui.setPrimaryLogo(imageView, this);
        linearLayout.addView(imageView, new LinearLayout.LayoutParams(Ui.dp(this, 104.0f), Ui.dp(this, 104.0f)));
        TextView text = Ui.text(this, getString(R.string.app_name), Ui.TEXT_SCREEN, R.color.text, true);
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
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(Ui.dp(this, 24.0f), Ui.dp(this, 24.0f));
        layoutParams2.topMargin = Ui.dp(this, 18.0f);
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
            startActivity(new Intent(this, OrderPageActivity.class));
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
