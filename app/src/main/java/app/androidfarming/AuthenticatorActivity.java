package app.androidfarming;

import android.app.Dialog;
import android.app.KeyguardManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Login codes for one of the user's own accounts. The screen opens only after the phone's own unlock,
 * the same way the ID and password screen does.
 */
public class AuthenticatorActivity extends BaseActivity {
    static final String EXTRA_ID = "id";
    private static final int REQ_UNLOCK = 94;
    private static final int WARN_SECONDS = 5;

    private Account account;
    private LinearLayout body;
    private TextView codeView;
    private TextView secondsView;
    private View barFill;
    private View barRest;
    private String shownCode;
    private long shownPeriod = -1;
    private boolean warning;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            updateCode();
            handler.postDelayed(this, 250L);
        }
    };

    @Override // app.androidfarming.BaseActivity
    protected boolean useLoader() {
        return false;
    }

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        this.account = AccountStore.get(this).find(getIntent().getStringExtra(EXTRA_ID));
        if (this.account == null) {
            finish();
            return;
        }
        KeyguardManager keyguard = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        if (keyguard == null || !keyguard.isDeviceSecure()) {
            Ui.toast(this, R.string.credentials_need_lock);
            finish();
            return;
        }
        Intent intent = keyguard.createConfirmDeviceCredentialIntent(
                getString(R.string.auth_unlock_title), getString(R.string.auth_unlock_desc));
        if (intent == null) {
            Ui.toast(this, R.string.credentials_need_lock);
            finish();
            return;
        }
        try {
            startActivityForResult(intent, REQ_UNLOCK);
        } catch (Exception e) {
            Ui.toast(this, R.string.credentials_need_lock);
            finish();
        }
    }

    @Override // android.app.Activity
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_UNLOCK) {
            return;
        }
        if (resultCode != RESULT_OK) {
            finish();
            return;
        }
        setContentView(buildUi());
        render();
    }

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public void onResume() {
        super.onResume();
        startTicker();
    }

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public void onPause() {
        stopTicker();
        super.onPause();
    }

    private View buildUi() {
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(Ui.color(this, R.color.bg));
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(Ui.dp(this, 10.0f), 0, Ui.dp(this, 20.0f), 0);
        ImageButton back = Ui.iconButton(this, R.drawable.ic_back, R.string.back, R.color.text);
        back.setOnClickListener(view -> finish());
        header.addView(back);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
        titleParams.leftMargin = Ui.dp(this, 8.0f);
        header.addView(Ui.text(this, getString(R.string.auth_title), 20.0f, R.color.text, true), titleParams);
        column.addView(header, new LinearLayout.LayoutParams(-1, Ui.dp(this, 56.0f)));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        this.body = new LinearLayout(this);
        this.body.setOrientation(LinearLayout.VERTICAL);
        this.body.setPadding(Ui.sidePad(this, 16.0f), Ui.dp(this, 8.0f), Ui.sidePad(this, 16.0f), Ui.dp(this, 24.0f));
        scroll.addView(this.body, new FrameLayout.LayoutParams(-1, -2));
        column.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        frame.addView(column, new FrameLayout.LayoutParams(-1, -1));
        return frame;
    }

    /** Rebuilds the body for the account's current state: with a key (code) or without one. */
    private void render() {
        stopTicker();
        this.account = AccountStore.get(this).find(this.account == null ? null : this.account.id);
        if (this.account == null) {
            finish();
            return;
        }
        this.body.removeAllViews();
        this.codeView = null;
        this.secondsView = null;
        this.barFill = null;
        this.barRest = null;
        this.shownPeriod = -1;

        this.body.addView(accountCard(), wrapWithBottom(12.0f));
        if (this.account.totpSecret == null) {
            this.body.addView(emptyCard(), wrapWithBottom(12.0f));
        } else {
            this.body.addView(codeCard(), wrapWithBottom(12.0f));
            this.body.addView(keyCard(), wrapWithBottom(12.0f));
        }
        TextView footer = Ui.text(this, getString(R.string.auth_footer), 12.0f, R.color.muted, false);
        footer.setGravity(Gravity.CENTER_HORIZONTAL);
        this.body.addView(footer, wrapWithBottom(0.0f));
        updateCode();
        startTicker();
    }

    private View accountCard() {
        LinearLayout card = cardLayout(16.0f);
        card.addView(Ui.text(this, this.account.name, 17.0f, R.color.text, true));
        LinearLayout.LayoutParams sub = new LinearLayout.LayoutParams(-2, -2);
        sub.topMargin = Ui.dp(this, 3.0f);
        card.addView(Ui.text(this, getString(R.string.auth_subtitle), 13.0f, R.color.muted, false), sub);
        return card;
    }

    private View emptyCard() {
        LinearLayout card = cardLayout(20.0f);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView title = Ui.text(this, getString(R.string.auth_empty_title), 17.0f, R.color.text, true);
        title.setGravity(Gravity.CENTER_HORIZONTAL);
        card.addView(title);
        TextView body = Ui.text(this, getString(R.string.auth_empty_body), 14.0f, R.color.muted, false);
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams bodyParams = new LinearLayout.LayoutParams(-1, -2);
        bodyParams.topMargin = Ui.dp(this, 6.0f);
        card.addView(body, bodyParams);
        TextView add = Ui.primaryButton(this, getString(R.string.auth_add), R.color.primary);
        add.setOnClickListener(view -> showKeyDialog());
        LinearLayout.LayoutParams addParams = new LinearLayout.LayoutParams(-1, Ui.dp(this, 44.0f));
        addParams.topMargin = Ui.dp(this, 16.0f);
        card.addView(add, addParams);
        return card;
    }

    private View codeCard() {
        LinearLayout card = cardLayout(20.0f);
        card.setGravity(Gravity.CENTER_HORIZONTAL);

        this.codeView = Ui.text(this, "------", 40.0f, R.color.primary_text, true);
        this.codeView.setGravity(Gravity.CENTER_HORIZONTAL);
        this.codeView.setLetterSpacing(0.08f);
        this.codeView.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
        card.addView(this.codeView, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackground(Ui.shape(Ui.color(this, R.color.chip), Ui.dp(this, 3.0f)));
        this.barFill = new View(this);
        this.barFill.setBackground(Ui.shape(Ui.color(this, R.color.primary), Ui.dp(this, 3.0f)));
        this.barRest = new View(this);
        bar.addView(this.barFill, new LinearLayout.LayoutParams(0, -1, Totp.PERIOD_S));
        bar.addView(this.barRest, new LinearLayout.LayoutParams(0, -1, 0.0f));
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(-1, Ui.dp(this, 6.0f));
        barParams.topMargin = Ui.dp(this, 12.0f);
        card.addView(bar, barParams);

        this.secondsView = Ui.text(this, "", 12.0f, R.color.muted, false);
        this.secondsView.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams secondsParams = new LinearLayout.LayoutParams(-1, -2);
        secondsParams.topMargin = Ui.dp(this, 8.0f);
        card.addView(this.secondsView, secondsParams);

        TextView copy = Ui.primaryButton(this, getString(R.string.auth_copy), R.color.primary);
        copy.setOnClickListener(view -> copyCode());
        LinearLayout.LayoutParams copyParams = new LinearLayout.LayoutParams(-1, Ui.dp(this, 44.0f));
        copyParams.topMargin = Ui.dp(this, 14.0f);
        card.addView(copy, copyParams);
        return card;
    }

    private View keyCard() {
        LinearLayout card = cardLayout(16.0f);
        card.addView(Ui.text(this, getString(R.string.auth_key_masked, Totp.masked(this.account.totpSecret)), 14.0f, R.color.muted, false));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.END);
        TextView change = Ui.textButton(this, getString(R.string.auth_change), R.color.primary_text);
        change.setOnClickListener(view -> showKeyDialog());
        TextView remove = Ui.textButton(this, getString(R.string.auth_remove), R.color.danger);
        remove.setOnClickListener(view -> confirmRemoveKey());
        row.addView(change);
        row.addView(remove);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
        rowParams.topMargin = Ui.dp(this, 6.0f);
        card.addView(row, rowParams);
        return card;
    }

    private void startTicker() {
        handler.removeCallbacks(ticker);
        if (codeView != null) {
            handler.post(ticker);
        }
    }

    private void stopTicker() {
        handler.removeCallbacks(ticker);
    }

    /** Recomputes the code when the 30-second period changes and moves the countdown bar. */
    private void updateCode() {
        if (codeView == null || account == null || account.totpSecret == null) {
            return;
        }
        long now = System.currentTimeMillis();
        long period = (now / 1000L) / Totp.PERIOD_S;
        if (period != shownPeriod) {
            shownPeriod = period;
            try {
                shownCode = Totp.code(account.totpSecret, now);
                codeView.setText(Totp.grouped(shownCode));
            } catch (Exception e) {
                shownCode = null;
                codeView.setText("------");
            }
        }
        int left = Totp.secondsLeft(now);
        secondsView.setText(getString(R.string.auth_expires, left));
        ((LinearLayout.LayoutParams) barFill.getLayoutParams()).weight = left;
        ((LinearLayout.LayoutParams) barRest.getLayoutParams()).weight = Totp.PERIOD_S - left;
        barFill.requestLayout();
        boolean nowWarning = left <= WARN_SECONDS;
        if (nowWarning != warning) {
            warning = nowWarning;
            barFill.setBackground(Ui.shape(Ui.color(this, nowWarning ? R.color.warn : R.color.primary), Ui.dp(this, 3.0f)));
            secondsView.setTextColor(Ui.color(this, nowWarning ? R.color.warn : R.color.muted));
        }
    }

    private void copyCode() {
        if (shownCode == null) {
            return;
        }
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("code", shownCode));
        }
        Ui.toast(this, R.string.auth_copied);
    }

    /** Set up or change the key. Accepts the setup key or an otpauth:// link. */
    private void showKeyDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 20.0f), Ui.dp(this, 20.0f), Ui.dp(this, 20.0f), Ui.dp(this, 16.0f));
        box.addView(Ui.text(this, getString(R.string.auth_key_title), 19.0f, R.color.text, true));
        TextView desc = Ui.text(this, getString(R.string.auth_key_desc), 13.0f, R.color.muted, false);
        LinearLayout.LayoutParams descParams = new LinearLayout.LayoutParams(-1, -2);
        descParams.topMargin = Ui.dp(this, 6.0f);
        box.addView(desc, descParams);

        final EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setHint(R.string.auth_key_hint);
        field.setHintTextColor(Ui.color(this, R.color.muted));
        field.setTextColor(Ui.color(this, R.color.text));
        field.setTextSize(16.0f);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        int pad = Ui.dp(this, 14.0f);
        field.setPadding(pad, Ui.dp(this, 12.0f), pad, Ui.dp(this, 12.0f));
        field.setBackground(Ui.card(this, 14.0f));
        LinearLayout.LayoutParams fieldParams = new LinearLayout.LayoutParams(-1, -2);
        fieldParams.topMargin = Ui.dp(this, 14.0f);
        box.addView(field, fieldParams);

        LinearLayout buttons = buttonRow();
        final TextView cancel = Ui.textButton(this, getString(R.string.cancel), R.color.muted);
        final TextView save = Ui.primaryButton(this, getString(R.string.save), R.color.primary);
        buttons.addView(cancel);
        buttons.addView(save);
        box.addView(buttons);

        final Dialog modal = Ui.modal(this, box);
        cancel.setOnClickListener(view -> modal.dismiss());
        save.setOnClickListener(view -> {
            String key = Totp.normalize(field.getText().toString());
            if (key == null) {
                Toast.makeText(this, R.string.auth_key_invalid, Toast.LENGTH_SHORT).show();
                return;
            }
            AccountStore.get(this).setTotpSecret(account.id, key);
            account.totpSecret = key;
            modal.dismiss();
            render();
        });
        modal.show();
        field.requestFocus();
    }

    private void confirmRemoveKey() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 20.0f), Ui.dp(this, 20.0f), Ui.dp(this, 20.0f), Ui.dp(this, 16.0f));
        box.addView(Ui.text(this, getString(R.string.auth_remove_title), 19.0f, R.color.text, true));
        TextView desc = Ui.text(this, getString(R.string.auth_remove_body), 14.0f, R.color.muted, false);
        LinearLayout.LayoutParams descParams = new LinearLayout.LayoutParams(-1, -2);
        descParams.topMargin = Ui.dp(this, 8.0f);
        box.addView(desc, descParams);

        LinearLayout buttons = buttonRow();
        final TextView cancel = Ui.textButton(this, getString(R.string.cancel), R.color.muted);
        final TextView remove = Ui.primaryButton(this, getString(R.string.auth_remove), R.color.danger);
        buttons.addView(cancel);
        buttons.addView(remove);
        box.addView(buttons);

        final Dialog modal = Ui.modal(this, box);
        cancel.setOnClickListener(view -> modal.dismiss());
        remove.setOnClickListener(view -> {
            AccountStore.get(this).setTotpSecret(account.id, null);
            account.totpSecret = null;
            modal.dismiss();
            render();
        });
        modal.show();
    }

    private LinearLayout buttonRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.END);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = Ui.dp(this, 14.0f);
        row.setLayoutParams(params);
        return row;
    }

    private LinearLayout cardLayout(float padDp) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.card(this, 20.0f));
        int pad = Ui.dp(this, padDp);
        card.setPadding(pad, pad, pad, pad);
        return card;
    }

    private LinearLayout.LayoutParams wrapWithBottom(float bottomDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = Ui.dp(this, bottomDp);
        return params;
    }
}
