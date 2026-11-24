package app.androidfarming;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/* loaded from: classes.dex */
public class OnboardingActivity extends BaseActivity {
    static final String EXTRA_FIRST_RUN = "first_run";
    private static final int[][] PAGES = {new int[]{R.drawable.ic_users, R.string.tour1_title, R.string.tour1_body}, new int[]{R.drawable.ic_globe, R.string.tour2_title, R.string.tour2_body}, new int[]{R.drawable.ic_popup, R.string.tour3_title, R.string.tour3_body}, new int[]{R.drawable.ic_desktop, R.string.tour4_title, R.string.tour4_body}, new int[]{R.drawable.ic_shield, R.string.tour5_title, R.string.tour5_body}};
    private FrameLayout badge;
    private TextView body;
    private LinearLayout dots;
    private TextView next;
    private int page;
    private TextView skip;
    private TextView title;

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
    public void styleSystemBars() {
        super.styleSystemBars();
    }

    @Override // app.androidfarming.BaseActivity
    protected boolean useLoader() {
        return false;
    }

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        setContentView(buildUi());
        show(0);
    }

    private View buildUi() {
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        linearLayout.setBackgroundColor(Ui.color(this, R.color.bg));
        linearLayout.setPadding(Ui.dp(this, 28.0f), Ui.dp(this, 12.0f), Ui.dp(this, 28.0f), Ui.dp(this, 28.0f));
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setGravity(8388613);
        this.skip = Ui.textButton(this, getString(R.string.tour_skip), R.color.muted);
        this.skip.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.OnboardingActivity.1
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                OnboardingActivity.this.finishTour();
            }
        });
        linearLayout2.addView(this.skip);
        linearLayout.addView(linearLayout2, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout linearLayout3 = new LinearLayout(this);
        linearLayout3.setOrientation(1);
        linearLayout3.setGravity(17);
        this.badge = new FrameLayout(this);
        linearLayout3.addView(this.badge, new LinearLayout.LayoutParams(Ui.dp(this, 104.0f), Ui.dp(this, 104.0f)));
        this.title = Ui.text(this, "", 24.0f, R.color.text, true);
        this.title.setGravity(17);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = Ui.dp(this, 36.0f);
        linearLayout3.addView(this.title, layoutParams);
        this.body = Ui.text(this, "", 16.0f, R.color.muted, false);
        this.body.setGravity(17);
        this.body.setLineSpacing(0.0f, 1.3f);
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-1, -2);
        layoutParams2.topMargin = Ui.dp(this, 14.0f);
        linearLayout3.addView(this.body, layoutParams2);
        linearLayout.addView(linearLayout3, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        this.dots = new LinearLayout(this);
        this.dots.setGravity(17);
        linearLayout.addView(this.dots, new LinearLayout.LayoutParams(-1, -2));
        this.next = Ui.primaryButton(this, "", R.color.primary);
        this.next.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.OnboardingActivity.2
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                if (OnboardingActivity.this.page < OnboardingActivity.PAGES.length - 1) {
                    OnboardingActivity.this.show(OnboardingActivity.this.page + 1);
                } else {
                    OnboardingActivity.this.finishTour();
                }
            }
        });
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(-1, Ui.dp(this, 54.0f));
        layoutParams3.topMargin = Ui.dp(this, 22.0f);
        linearLayout.addView(this.next, layoutParams3);
        return linearLayout;
    }

    public void show(int i) {
        this.page = i;
        this.badge.removeAllViews();
        this.badge.setBackground(Ui.shape(Ui.color(this, R.color.primary_soft), Ui.dp(this, 52.0f)));
        this.badge.addView(Ui.icon(this, PAGES[i][0], 48, R.color.primary_text), new FrameLayout.LayoutParams(Ui.dp(this, 48.0f), Ui.dp(this, 48.0f), 17));
        this.title.setText(PAGES[i][1]);
        this.body.setText(PAGES[i][2]);
        View[] viewArr = {this.badge, this.title, this.body};
        for (int i2 = 0; i2 < 3; i2++) {
            View view = viewArr[i2];
            view.setAlpha(0.0f);
            view.setTranslationY(Ui.dp(this, 10.0f));
            view.animate().alpha(1.0f).translationY(0.0f).setDuration(240L).start();
        }
        this.next.setText(i == PAGES.length + (-1) ? R.string.tour_start : R.string.tour_next);
        this.skip.setVisibility(i == PAGES.length + (-1) ? 4 : 0);
        this.dots.removeAllViews();
        int i3 = 0;
        while (i3 < PAGES.length) {
            View view2 = new View(this);
            boolean z = i3 == i;
            view2.setBackground(Ui.shape(Ui.color(this, z ? R.color.primary : R.color.outline), Ui.dp(this, 4.0f)));
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(Ui.dp(this, z ? 22.0f : 8.0f), Ui.dp(this, 8.0f));
            layoutParams.leftMargin = Ui.dp(this, 3.0f);
            layoutParams.rightMargin = Ui.dp(this, 3.0f);
            this.dots.addView(view2, layoutParams);
            i3++;
        }
    }

    public void finishTour() {
        Prefs.setTourSeen(this, true);
        if (getIntent().getBooleanExtra(EXTRA_FIRST_RUN, false)) {
            startActivity(new Intent(this, (Class<?>) MainActivity.class));
        }
        finish();
    }

    @Override // android.app.Activity
    public void onBackPressed() {
        if (this.page <= 0) {
            finishTour();
        } else {
            show(this.page - 1);
        }
    }
}
