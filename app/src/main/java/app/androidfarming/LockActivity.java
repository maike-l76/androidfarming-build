package app.androidfarming;

import android.app.Activity;
import android.content.DialogInterface;
import android.content.Intent;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/* loaded from: classes.dex */
public class LockActivity extends Activity {
    static final String CHANGE = "change";
    /** Ask for the saved PIN to approve an action; returns RESULT_OK and the PIN in EXTRA_PIN. */
    static final String CONFIRM = "confirm";
    /** Ask for a PIN without checking it (opening a backup made with another PIN). */
    static final String ENTER = "enter";
    static final String EXTRA_PIN = "pin";
    static final String DISABLE = "disable";
    static final String MODE = "mode";
    static final String SETUP = "setup";
    private static final int S_CONFIRM = 2;
    private static final int S_NEW = 1;
    private static final int S_VERIFY = 0;
    static final String VERIFY = "verify";
    private LinearLayout dots;
    private String firstPin;
    private TextView hint;
    private TextView title;
    private String mode = VERIFY;
    private int stage = S_VERIFY;
    private final StringBuilder entry = new StringBuilder();
    private int pinLen = AppLock.PIN_LEN;

    @Override // android.app.Activity
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        getWindow().setFlags(8192, 8192);
        String stringExtra = getIntent().getStringExtra(MODE);
        if (stringExtra == null) {
            stringExtra = VERIFY;
        }
        this.mode = stringExtra;
        this.stage = SETUP.equals(this.mode) ? S_NEW : S_VERIFY;
        // New PIN (setup/change) uses the length the user picked; checking uses the saved PIN's length
        this.pinLen = AppLock.clampLength(getIntent().getIntExtra("len", AppLock.pinLength(this)));
        int color = Ui.color(this, R.color.bg);
        getWindow().setStatusBarColor(color);
        getWindow().setNavigationBarColor(color);
        setContentView(build());
        render();
        if (!SETUP.equals(this.mode) && AppLock.biometric(this) && AppLock.biometricHardware(this)) {
            getWindow().getDecorView().postDelayed(new Runnable() { // from class: app.androidfarming.LockActivity.1
                @Override // java.lang.Runnable
                public void run() {
                    LockActivity.this.promptBiometric();
                }
            }, 300L);
        }
    }

    private View build() {
        FrameLayout frameLayout = new FrameLayout(this);
        frameLayout.setBackgroundColor(Ui.color(this, R.color.bg));
        frameLayout.setFilterTouchesWhenObscured(true);
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(S_NEW);
        linearLayout.setGravity(S_NEW);
        linearLayout.setPadding(Ui.dp(this, 28.0f), Ui.dp(this, 48.0f), Ui.dp(this, 28.0f), Ui.dp(this, 24.0f));
        FrameLayout frameLayout2 = new FrameLayout(this);
        frameLayout2.setBackground(Ui.shape(Ui.color(this, R.color.primary_soft), Ui.dp(this, 36.0f)));
        frameLayout2.addView(Ui.icon(this, R.drawable.ic_lock, 32, R.color.primary_text), new FrameLayout.LayoutParams(Ui.dp(this, 32.0f), Ui.dp(this, 32.0f), 17));
        linearLayout.addView(frameLayout2, new LinearLayout.LayoutParams(Ui.dp(this, 72.0f), Ui.dp(this, 72.0f)));
        this.title = Ui.text(this, "", 22.0f, R.color.text, true);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
        layoutParams.topMargin = Ui.dp(this, 20.0f);
        linearLayout.addView(this.title, layoutParams);
        this.hint = Ui.text(this, "", 14.0f, R.color.muted, false);
        this.hint.setGravity(17);
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-2, -2);
        layoutParams2.topMargin = Ui.dp(this, 6.0f);
        linearLayout.addView(this.hint, layoutParams2);
        this.dots = new LinearLayout(this);
        this.dots.setOrientation(S_VERIFY);
        this.dots.setGravity(17);
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(-2, -2);
        layoutParams3.topMargin = Ui.dp(this, 28.0f);
        layoutParams3.bottomMargin = Ui.dp(this, 20.0f);
        linearLayout.addView(this.dots, layoutParams3);
        linearLayout.addView(new View(this), new LinearLayout.LayoutParams(S_NEW, S_VERIFY, 1.0f));
        String[][] strArr = {new String[]{"1", "2", "3"}, new String[]{"4", "5", "6"}, new String[]{"7", "8", "9"}, new String[]{"bio", "0", "del"}};
        int length = strArr.length;
        for (int i = S_VERIFY; i < length; i += S_NEW) {
            String[] strArr2 = strArr[i];
            LinearLayout linearLayout2 = new LinearLayout(this);
            linearLayout2.setOrientation(S_VERIFY);
            linearLayout2.setGravity(17);
            int length2 = strArr2.length;
            for (int i2 = S_VERIFY; i2 < length2; i2 += S_NEW) {
                linearLayout2.addView(key(strArr2[i2]), new LinearLayout.LayoutParams(Ui.dp(this, 76.0f), Ui.dp(this, 64.0f)));
            }
            linearLayout.addView(linearLayout2, new LinearLayout.LayoutParams(-2, -2));
        }
        frameLayout.addView(linearLayout, new FrameLayout.LayoutParams(-1, -1));
        return frameLayout;
    }

    private View key(final String str) {
        if ("bio".equals(str)) {
            if (!SETUP.equals(this.mode) && AppLock.biometric(this) && AppLock.biometricHardware(this)) {
                TextView text = Ui.text(this, "Scan", 15.0f, R.color.primary_text, true);
                text.setGravity(17);
                text.setClickable(true);
                text.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.LockActivity.2
                    @Override // android.view.View.OnClickListener
                    public void onClick(View view) {
                        LockActivity.this.promptBiometric();
                    }
                });
                return text;
            }
            return new View(this);
        }
        TextView text2 = Ui.text(this, "del".equals(str) ? "⌫" : str, 26.0f, R.color.text, false);
        text2.setGravity(17);
        text2.setClickable(true);
        text2.setBackground(Ui.ripple(this, null, 32.0f));
        text2.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.LockActivity.3
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                LockActivity.this.press(str);
            }
        });
        return text2;
    }

    private void render() {
        String str;
        String str2;
        if (this.stage == 0) {
            str2 = "Enter your " + this.pinLen + "-digit PIN";
            if (VERIFY.equals(this.mode)) {
                str = "Android Farming is locked";
            } else if (CONFIRM.equals(this.mode)) {
                str = "Confirm with your PIN";
            } else if (ENTER.equals(this.mode)) {
                str = "Backup PIN";
                str2 = "Enter the " + this.pinLen + "-digit PIN this backup was made with";
            } else {
                str = "Enter current PIN";
            }
        } else if (this.stage == S_NEW) {
            str = "Create a PIN";
            str2 = "Choose a " + this.pinLen + "-digit PIN";
        } else {
            str = "Confirm PIN";
            str2 = "Enter the same PIN again";
        }
        this.title.setText(str);
        long lockedForMs = AppLock.lockedForMs(this);
        if (this.stage == 0 && lockedForMs > 0) {
            str2 = "Too many attempts. Try again in " + ((lockedForMs + 999) / 1000) + "s";
        }
        this.hint.setText(str2);
        this.dots.removeAllViews();
        int i = S_VERIFY;
        while (true) {
            int i2 = i;
            if (i2 < this.pinLen) {
                View view = new View(this);
                view.setBackground(Ui.shape(Ui.color(this, i2 < this.entry.length() ? R.color.primary : R.color.outline), Ui.dp(this, 7.0f)));
                LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(Ui.dp(this, 14.0f), Ui.dp(this, 14.0f));
                layoutParams.leftMargin = Ui.dp(this, 8.0f);
                layoutParams.rightMargin = Ui.dp(this, 8.0f);
                this.dots.addView(view, layoutParams);
                i = i2 + S_NEW;
            } else {
                return;
            }
        }
    }

    public void press(String str) {
        if ("del".equals(str)) {
            if (this.entry.length() > 0) {
                this.entry.setLength(this.entry.length() - 1);
            }
            render();
        } else {
            if (this.stage == 0 && AppLock.lockedForMs(this) > 0) {
                render();
                return;
            }
            if (this.entry.length() < this.pinLen) {
                this.entry.append(str);
                render();
                if (this.entry.length() == this.pinLen) {
                    final String sb = this.entry.toString();
                    getWindow().getDecorView().postDelayed(new Runnable() { // from class: app.androidfarming.LockActivity.4
                        @Override // java.lang.Runnable
                        public void run() {
                            LockActivity.this.submit(sb);
                        }
                    }, 120L);
                }
            }
        }
    }

    public void submit(String str) {
        this.entry.setLength(S_VERIFY);
        if (this.stage == 0) {
            if (ENTER.equals(this.mode)) {
                done(str);
                return;
            }
            if (AppLock.check(this, str)) {
                if (CONFIRM.equals(this.mode)) {
                    AppLock.touch(this);
                    done(str);
                    return;
                }
                if (DISABLE.equals(this.mode)) {
                    AppLock.disable(this);
                    AppLock.touch(this);
                    finish();
                    return;
                } else if (CHANGE.equals(this.mode)) {
                    this.stage = S_NEW;
                    render();
                    return;
                } else {
                    success();
                    return;
                }
            }
            render();
            this.hint.setText(AppLock.lockedForMs(this) > 0 ? "Too many attempts. Try again later" : "Wrong PIN, try again");
            return;
        }
        if (this.stage == S_NEW) {
            this.firstPin = str;
            this.stage = S_CONFIRM;
            render();
        } else if (str.equals(this.firstPin)) {
            AppLock.setPin(this, str);
            AppLock.touch(this);
            done(str);
        } else {
            this.stage = S_NEW;
            this.firstPin = null;
            render();
            this.hint.setText("PINs did not match. Start again");
        }
    }

    private void done(String pin) {
        Intent result = new Intent();
        result.putExtra(EXTRA_PIN, pin);
        setResult(RESULT_OK, result);
        finish();
    }

    public void success() {
        AppLock.touch(this);
        if (CONFIRM.equals(this.mode)) {
            // A fingerprint approval is a PIN-free yes: tell the caller the action is allowed.
            setResult(RESULT_OK);
        }
        finish();
    }

    public void promptBiometric() {
        try {
            new BiometricPrompt.Builder(this).setTitle("Unlock Android Farming").setNegativeButton("Use PIN", getMainExecutor(), new DialogInterface.OnClickListener() { // from class: app.androidfarming.LockActivity.6
                @Override // android.content.DialogInterface.OnClickListener
                public void onClick(DialogInterface dialogInterface, int i) {
                }
            }).build().authenticate(new CancellationSignal(), getMainExecutor(), new BiometricPrompt.AuthenticationCallback() { // from class: app.androidfarming.LockActivity.5
                @Override // android.hardware.biometrics.BiometricPrompt.AuthenticationCallback
                public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult authenticationResult) {
                    LockActivity.this.success();
                }
            });
        } catch (Throwable th) {
        }
    }

    @Override // android.app.Activity
    public void onBackPressed() {
        if (VERIFY.equals(this.mode)) {
            moveTaskToBack(true);
        } else {
            finish();
        }
    }
}
