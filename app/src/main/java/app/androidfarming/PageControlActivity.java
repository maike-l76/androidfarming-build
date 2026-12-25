package app.androidfarming;

import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import app.androidfarming.Dialogs;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/* loaded from: classes.dex */
public final class PageControlActivity extends BaseActivity {
    private int pageTotal;
    private LinearLayout rows;
    private final Set<String> selected = new HashSet();
    private AccountStore store;
    private TextView summary;
    private EditText target;

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public /* bridge */ /* synthetic */ void onPause() {
        super.onPause();
    }

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public /* bridge */ /* synthetic */ void setContentView(View view) {
        super.setContentView(view);
    }

    private final Handler openHandler = new Handler(Looper.getMainLooper());

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public void onResume() {
        super.onResume();
        refreshPages();
    }

    @Override // android.app.Activity
    protected void onDestroy() {
        // Cancel the staggered opens still waiting in the queue so they do not run after leaving this screen.
        openHandler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override // app.androidfarming.BaseActivity
    public void styleSystemBars() {
        super.styleSystemBars();
    }

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        this.store = AccountStore.get(this);
        setContentView(buildUi());
        refreshPages();
    }

    private View buildUi() {
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        linearLayout.setBackgroundColor(Ui.color(this, R.color.bg));
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setGravity(16);
        linearLayout2.setPadding(Ui.dp(this, 16.0f), Ui.dp(this, 14.0f), Ui.dp(this, 16.0f), Ui.dp(this, 14.0f));
        ImageButton iconButton = Ui.iconButton(this, R.drawable.ic_back, R.string.back, R.color.text);
        iconButton.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.PageControlActivity.1
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                PageControlActivity.this.lambda$buildUi$0(view);
            }
        });
        linearLayout2.addView(iconButton, new LinearLayout.LayoutParams(Ui.dp(this, 44.0f), Ui.dp(this, 44.0f)));
        TextView text = Ui.text(this, getString(R.string.page_control_title), 24.0f, R.color.text, true);
        text.setTypeface(Typeface.create("sans-serif-medium", 1));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
        layoutParams.leftMargin = Ui.dp(this, 8.0f);
        linearLayout2.addView(text, layoutParams);
        TextView createPage = Ui.textButton(this, "Create Page", R.color.primary_text);
        createPage.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) {
                startActivity(new android.content.Intent(PageControlActivity.this, PageCreationActivity.class));
            }
        });
        linearLayout2.addView(createPage);
        linearLayout.addView(linearLayout2);
        linearLayout.addView(Ui.divider(this));
        LinearLayout linearLayout3 = new LinearLayout(this);
        linearLayout3.setOrientation(1);
        linearLayout3.setPadding(Ui.dp(this, 16.0f), Ui.dp(this, 16.0f), Ui.dp(this, 16.0f), Ui.dp(this, 18.0f));
        this.target = new EditText(this);
        this.target.setSingleLine(true);
        this.target.setHint(R.string.page_control_target_hint);
        this.target.setInputType(17);
        this.target.setPadding(Ui.dp(this, 16.0f), 0, Ui.dp(this, 16.0f), 0);
        this.target.setTextSize(2, 16.0f);
        this.target.setTextColor(Ui.color(this, R.color.text));
        this.target.setBackground(Ui.card(this, Ui.RADIUS_M));
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-1, Ui.dp(this, 54.0f));
        layoutParams2.topMargin = Ui.dp(this, 14.0f);
        linearLayout3.addView(this.target, layoutParams2);
        LinearLayout linearLayout4 = new LinearLayout(this);
        linearLayout4.setGravity(16);
        TextView textButton = Ui.textButton(this, getString(R.string.page_control_select_all), R.color.primary_text);
        textButton.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.PageControlActivity.2
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                PageControlActivity.this.lambda$buildUi$1(view);
            }
        });
        TextView textButton2 = Ui.textButton(this, getString(R.string.page_control_clear), R.color.muted);
        textButton2.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.PageControlActivity.3
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                PageControlActivity.this.lambda$buildUi$2(view);
            }
        });
        linearLayout4.addView(textButton);
        linearLayout4.addView(textButton2);
        this.summary = Ui.text(this, "", 15.0f, R.color.muted, true);
        this.summary.setGravity(5);
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(0, -2, 1.0f);
        layoutParams3.gravity = 16;
        linearLayout4.addView(this.summary, layoutParams3);
        linearLayout3.addView(linearLayout4);
        ScrollView scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        this.rows = new LinearLayout(this);
        this.rows.setOrientation(1);
        this.rows.setPadding(0, Ui.dp(this, 8.0f), 0, Ui.dp(this, 12.0f));
        scrollView.addView(this.rows, new FrameLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams layoutParams4 = new LinearLayout.LayoutParams(-1, 0, 1.0f);
        layoutParams4.topMargin = Ui.dp(this, 4.0f);
        linearLayout3.addView(scrollView, layoutParams4);
        LinearLayout linearLayout5 = new LinearLayout(this);
        linearLayout5.setGravity(16);
        TextView primaryButton = Ui.primaryButton(this, getString(R.string.page_control_open_floating), R.color.primary);
        primaryButton.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.PageControlActivity.4
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                PageControlActivity.this.lambda$buildUi$3(view);
            }
        });
        linearLayout5.addView(primaryButton, new LinearLayout.LayoutParams(0, Ui.dp(this, 56.0f), 1.0f));
        TextView textButton3 = Ui.textButton(this, getString(R.string.page_control_open_browser), R.color.primary_text);
        textButton3.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.PageControlActivity.5
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                PageControlActivity.this.lambda$buildUi$4(view);
            }
        });
        LinearLayout.LayoutParams layoutParams5 = new LinearLayout.LayoutParams(-2, Ui.dp(this, 56.0f));
        layoutParams5.leftMargin = Ui.dp(this, 8.0f);
        linearLayout5.addView(textButton3, layoutParams5);
        linearLayout3.addView(linearLayout5);
        linearLayout.addView(linearLayout3, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        return linearLayout;
    }

    public void lambda$buildUi$0(View view) {
        finish();
    }

    public void lambda$buildUi$1(View view) {
        setAll(true);
    }

    public void lambda$buildUi$2(View view) {
        setAll(false);
    }

    public void lambda$buildUi$3(View view) {
        openSelected(true);
    }

    public void lambda$buildUi$4(View view) {
        openSelected(false);
    }

    void refreshPages() {
        this.rows.removeAllViews();
        ArrayList arrayList = new ArrayList();
        for (Account account : this.store.all()) {
            if (account.plat() == Platform.FACEBOOK && account.isPage()) {
                arrayList.add(account);
            }
        }
        this.pageTotal = arrayList.size();
        this.selected.retainAll(ids(arrayList));
        if (arrayList.isEmpty()) {
            TextView text = Ui.text(this, getString(R.string.page_control_empty), 16.0f, R.color.muted, true);
            text.setPadding(Ui.dp(this, 10.0f), Ui.dp(this, 24.0f), Ui.dp(this, 10.0f), Ui.dp(this, 24.0f));
            this.rows.addView(text);
        } else {
            Iterator<Account> it = arrayList.iterator();
            while (it.hasNext()) {
                addRow(it.next());
            }
        }
        updateSummary(arrayList.size());
    }

    private Set<String> ids(List<Account> list) {
        HashSet hashSet = new HashSet();
        Iterator<Account> it = list.iterator();
        while (it.hasNext()) {
            hashSet.add(it.next().id);
        }
        return hashSet;
    }

    private void addRow(final Account account) {
        boolean contains = this.selected.contains(account.id);
        boolean signedIn = account.signedIn();
        LinearLayout build = CardUi.build(this, account, "Page ID: ", (account.pageId == null || account.pageId.length() == 0) ? "—" : account.pageId, signedIn, getString(signedIn ? R.string.status_signed_in : R.string.sign_in_needed), null, CardUi.check(this, contains), contains);
        build.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.PageControlActivity.6
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                if (!PageControlActivity.this.selected.remove(account.id)) {
                    PageControlActivity.this.selected.add(account.id);
                }
                PageControlActivity.this.refreshPages();
            }
        });
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.bottomMargin = Ui.dp(this, 14.0f);
        this.rows.addView(build, layoutParams);
    }

    private void setAll(boolean z) {
        for (Account account : this.store.all()) {
            if (account.plat() == Platform.FACEBOOK && account.isPage()) {
                if (z) {
                    this.selected.add(account.id);
                } else {
                    this.selected.remove(account.id);
                }
            }
        }
        refreshPages();
    }

    private void updateSummary(int i) {
        if (this.summary != null) {
            this.summary.setText(getString(R.string.page_control_selected, new Object[]{Integer.valueOf(this.selected.size()), Integer.valueOf(i)}));
        }
    }

    private List<Account> selectedAccounts() {
        ArrayList arrayList = new ArrayList();
        Iterator<String> it = this.selected.iterator();
        while (it.hasNext()) {
            Account find = this.store.find(it.next());
            if (find != null && find.isPage() && find.signedIn()) {
                arrayList.add(find);
            }
        }
        return arrayList;
    }

    private void openSelected(boolean z) {
        final List<Account> selectedAccounts = selectedAccounts();
        if (selectedAccounts.isEmpty()) {
            Ui.toast(this, R.string.page_control_select_signed_in);
            return;
        }
        final String safe = this.target == null ? null : Links.safe(this.target.getText().toString());
        if (this.target != null && this.target.getText().toString().trim().length() > 0 && safe == null) {
            Ui.toast(this, R.string.link_invalid);
            return;
        }
        if (z) {
            if (!Popups.supported()) {
                Ui.toast(this, R.string.popup_old_android);
                return;
            } else if (!Popups.canDraw(this)) {
                Ui.toast(this, R.string.popup_need_permission);
                Popups.askPermission(this);
                return;
            } else {
                Dialogs.floatCount(this, selectedAccounts.size(), new Dialogs.CountCallback() { // from class: app.androidfarming.PageControlActivity.7
                    @Override // app.androidfarming.Dialogs.CountCallback
                    public void onCount(int i) {
                        int[] startRun = Popups.startRun(PageControlActivity.this, "control", "Page control", safe, null, selectedAccounts);
                        if (startRun[0] != 0) {
                            if (startRun[0] > i) {
                                Toast.makeText(PageControlActivity.this, getString(R.string.main_float_started, startRun[0], i), 1).show();
                                return;
                            } else {
                                Ui.toast(PageControlActivity.this, R.string.page_control_opened);
                                return;
                            }
                        }
                        Ui.toast(PageControlActivity.this, R.string.page_control_select_signed_in);
                    }
                });
                return;
            }
        }
        Handler handler = openHandler;
        int i = 0;
        while (true) {
            int i2 = i;
            if (i2 < selectedAccounts.size()) {
                final Account account = selectedAccounts.get(i2);
                handler.postDelayed(new Runnable() { // from class: app.androidfarming.PageControlActivity.8
                    @Override // java.lang.Runnable
                    public final void run() {
                        PageControlActivity.this.lambda$openSelected$6(account, safe);
                    }
                }, i2 * 350);
                i = i2 + 1;
            } else {
                Ui.toast(this, R.string.page_control_opened);
                return;
            }
        }
    }

    public void lambda$openSelected$6(Account account, String str) {
        Browsers.open(this, account, str);
    }
}
