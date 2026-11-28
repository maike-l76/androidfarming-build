package app.androidfarming;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.view.Gravity;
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
        super.onCreate(bundle);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.color(this, R.color.bg));

        // The mark sits at the exact centre of the screen.
        final int markPx = Ui.dp(this, 128.0f);
        final ImageView mark = new ImageView(this);
        mark.setBackgroundResource(R.drawable.ic_launcher_bg);
        mark.setImageResource(R.drawable.ic_launcher_fg);
        mark.setScaleType(ImageView.ScaleType.FIT_CENTER);
        final float radius = markPx * 0.26f;
        mark.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
        });
        mark.setClipToOutline(true);
        root.addView(mark, new FrameLayout.LayoutParams(markPx, markPx, Gravity.CENTER));

        // Name, tagline and spinner sit below the mark.
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView text = Ui.text(this, getString(R.string.app_name), 26.0f, R.color.text, true);
        text.setLetterSpacing(0.02f);
        info.addView(text, new LinearLayout.LayoutParams(-2, -2));
        TextView text2 = Ui.text(this, getString(R.string.tagline), 14.0f, R.color.muted, false);
        LinearLayout.LayoutParams taglineParams = new LinearLayout.LayoutParams(-2, -2);
        taglineParams.topMargin = Ui.dp(this, 4.0f);
        info.addView(text2, taglineParams);
        ProgressBar progressBar = new ProgressBar(this);
        progressBar.setIndeterminate(true);
        progressBar.setIndeterminateTintList(ColorStateList.valueOf(getColor(R.color.primary)));
        LinearLayout.LayoutParams spinParams = new LinearLayout.LayoutParams(Ui.dp(this, 24.0f), Ui.dp(this, 24.0f));
        spinParams.topMargin = Ui.dp(this, 22.0f);
        info.addView(progressBar, spinParams);
        FrameLayout.LayoutParams infoParams = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
        infoParams.bottomMargin = Ui.dp(this, 120.0f);
        root.addView(info, infoParams);

        setContentView(root);
        mark.setAlpha(0.0f);
        mark.setScaleX(0.85f);
        mark.setScaleY(0.85f);
        mark.animate().alpha(1.0f).scaleX(1.0f).scaleY(1.0f).setDuration(520L)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        info.setAlpha(0.0f);
        info.animate().alpha(1.0f).setStartDelay(220L).setDuration(400L).start();
        cleanOldPhotos();
        AccountStore.get(this);
        this.handler.postDelayed(this.go, 900L);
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
            Intent intent = new Intent(this, (Class<?>) MainActivity.class);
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
