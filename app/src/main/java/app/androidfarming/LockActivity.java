package app.androidfarming;

import android.app.Activity;
import android.content.DialogInterface;
import android.content.Intent;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/* loaded from: classes.dex */
public class LockActivity extends Activity {
    static final String CHANGE = "change";
    /** Ask for the saved PIN to approve an action; returns RESULT_OK (the PIN itself is never handed back). */
    static final String CONFIRM = "confirm";
    /** Ask for a PIN without checking it (opening a backup made with another PIN). */
    static final String ENTER = "enter";
    static final String EXTRA_PIN = "pin";
    static final String DISABLE = "disable";
    static final String MODE = "mode";
    static final String SETUP = "setup";
    static final String VERIFY = "verify";
    private static final int S_CONFIRM = 2;
    private static final int S_NEW = 1;
    private static final int S_VERIFY = 0;
    private LinearLayout dots;
    private String firstPin;
    private TextView hint;
    private TextView title;
    /** Fingerprint/face key; only shown while biometrics are on and the PIN is not locked out. */
    private View bioKey;
    private String mode = VERIFY;
    private int stage = S_VERIFY;
    private final StringBuilder entry = new StringBuilder();
    private int pinLen = AppLock.PIN_LEN;
    /** The PIN is typed on the phone's own keyboard into this field; the dots only show how many digits are in. */
    private EditText input;
    private boolean syncing;
    /** How many dots were filled on the last draw, so only a newly typed digit animates. */
    private int shownFilled;
    /** Redraws once a second while the PIN is locked out, so the countdown and keys stay current. */
    private final Runnable lockTick = new Runnable() {
        @Override
        public void run() {
            render();
        }
    };

    @Override // android.app.Activity
    public void onCreate(Bundle bundle) {
        BaseActivity.followPhoneRotation(this);
        super.onCreate(bundle);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE);
        String stringExtra = getIntent().getStringExtra(MODE);
        if (stringExtra == null) {
            stringExtra = VERIFY;
        }
        this.mode = stringExtra;
        this.stage = SETUP.equals(this.mode) ? S_NEW : S_VERIFY;
        // New PIN (setup/change) uses the length the user picked; checking uses the saved PIN's length
        this.pinLen = AppLock.clampLength(getIntent().getIntExtra("len", AppLock.pinLength(this)));
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        Ui.styleBars(this);
        setContentView(build());
        render();
        if (VERIFY.equals(this.mode) && AppLock.biometric(this) && AppLock.lockedForMs(this) <= 0) {
            getWindow().getDecorView().postDelayed(new Runnable() { // from class: app.androidfarming.LockActivity.1
                @Override // java.lang.Runnable
                public void run() {
                    LockActivity.this.promptBiometric();
                }
            }, 300L);
        }
    }

    @Override // android.app.Activity
    protected void onDestroy() {
        getWindow().getDecorView().removeCallbacks(this.lockTick);
        super.onDestroy();
    }

    private View build() {
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(Ui.color(this, R.color.bg));
        frame.setFilterTouchesWhenObscured(true);

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        column.setPadding(Ui.dp(this, 28.0f), Ui.dp(this, 40.0f), Ui.dp(this, 28.0f), Ui.dp(this, 20.0f));

        FrameLayout badge = new FrameLayout(this);
        badge.setBackground(Ui.shape(Ui.color(this, R.color.primary_soft), Ui.dp(this, 36.0f)));
        badge.addView(Ui.icon(this, R.drawable.ic_lock, 32, R.color.primary_text),
                new FrameLayout.LayoutParams(Ui.dp(this, 32.0f), Ui.dp(this, 32.0f), Gravity.CENTER));
        column.addView(badge, new LinearLayout.LayoutParams(Ui.dp(this, 72.0f), Ui.dp(this, 72.0f)));

        this.title = Ui.text(this, "", Ui.TEXT_SCREEN, R.color.text, true);
        this.title.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        titleParams.topMargin = Ui.dp(this, 20.0f);
        column.addView(this.title, titleParams);

        this.hint = Ui.text(this, "", Ui.TEXT_BODY, R.color.muted, false);
        this.hint.setGravity(Gravity.CENTER_HORIZONTAL);
        this.hint.setLineSpacing(0.0f, 1.2f);
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hintParams.topMargin = Ui.dp(this, 6.0f);
        column.addView(this.hint, hintParams);

        this.dots = new LinearLayout(this);
        this.dots.setOrientation(LinearLayout.HORIZONTAL);
        this.dots.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams dotsParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dotsParams.topMargin = Ui.dp(this, 28.0f);
        dotsParams.bottomMargin = Ui.dp(this, 20.0f);
        column.addView(this.dots, dotsParams);

        this.dots.setOnClickListener(v -> showKeyboard());

        // Fingerprint / face key, shown only while biometrics may be used. The PIN itself is typed on the phone's keyboard.
        LinearLayout.LayoutParams bioParams = new LinearLayout.LayoutParams(Ui.dp(this, 64.0f), Ui.dp(this, 64.0f));
        bioParams.topMargin = Ui.dp(this, 8.0f);
        column.addView(key("bio"), bioParams);

        // Pushes everything to the top so the keyboard never covers the dots
        column.addView(new View(this), new LinearLayout.LayoutParams(Ui.MATCH, 0, 1.0f));

        this.input = new EditText(this);
        this.input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        this.input.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_ACTION_DONE);
        this.input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(this.pinLen)});
        this.input.setCursorVisible(false);
        this.input.setBackground(null);
        this.input.setTextColor(0);
        this.input.setLongClickable(false);
        this.input.setTextIsSelectable(false);
        this.input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence cs, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence cs, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable e) {
                if (!LockActivity.this.syncing) {
                    LockActivity.this.typed(e.toString());
                }
            }
        });
        frame.addView(this.input, new FrameLayout.LayoutParams(Ui.dp(this, 1.0f), Ui.dp(this, 1.0f), Gravity.BOTTOM));
        frame.addView(column, new FrameLayout.LayoutParams(-1, -1));
        return frame;
    }

    private View key(final String str) {
        if ("bio".equals(str)) {
            if (!VERIFY.equals(this.mode) || !AppLock.biometric(this)) {
                return new View(this);
            }
            FrameLayout cell = keyCell(Ui.icon(this, R.drawable.ic_fingerprint, 28, R.color.primary_text), R.color.primary_soft);
            cell.setContentDescription(getString(R.string.lock_biometric));
            cell.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.LockActivity.2
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    LockActivity.this.promptBiometric();
                }
            });
            this.bioKey = cell;
            return cell;
        }
        boolean delete = "del".equals(str);
        TextView glyph = Ui.text(this, delete ? "⌫" : str, Ui.TEXT_DISPLAY, R.color.text, false);
        glyph.setGravity(Gravity.CENTER);
        FrameLayout cell = keyCell(glyph, delete ? 0 : R.color.chip);
        cell.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.LockActivity.3
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                LockActivity.this.press(str);
            }
        });
        return cell;
    }

    /** A round key: a filled circle (or none, for delete) with a ripple and a press squeeze. */
    private FrameLayout keyCell(View content, int fillRes) {
        FrameLayout cell = new FrameLayout(this);
        cell.setClickable(true);
        cell.setBackground(Ui.ripple(this, fillRes == 0 ? null : Ui.shape(Ui.color(this, fillRes), Ui.dp(this, 36.0f)), 36.0f));
        cell.addView(content, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        Ui.pressFeedback(cell);
        return cell;
    }

    /** Biometrics may be used only in the verify step, with no PIN lockout running. */
    private boolean biometricAllowed() {
        return VERIFY.equals(this.mode) && this.stage == S_VERIFY && AppLock.biometric(this) && AppLock.lockedForMs(this) <= 0;
    }

    private void render() {
        String str;
        String str2;
        if (this.stage == S_VERIFY) {
            str2 = getString(R.string.lock_enter_your, this.pinLen);
            if (VERIFY.equals(this.mode)) {
                str = getString(R.string.lock_title);
            } else if (CONFIRM.equals(this.mode)) {
                str = getString(R.string.lock_confirm_with_pin);
            } else if (ENTER.equals(this.mode)) {
                str = getString(R.string.lock_backup_pin);
                str2 = getString(R.string.lock_enter_backup, this.pinLen);
            } else {
                str = getString(R.string.lock_enter_current);
            }
        } else if (this.stage == S_NEW) {
            str = getString(R.string.lock_create_pin);
            str2 = getString(R.string.lock_choose, this.pinLen);
        } else {
            str = getString(R.string.lock_confirm_pin);
            str2 = getString(R.string.lock_enter_same);
        }
        this.title.setText(str);
        long lockedForMs = AppLock.lockedForMs(this);
        boolean locked = this.stage == S_VERIFY && lockedForMs > 0;
        if (locked) {
            str2 = getString(R.string.lock_too_many_wait, (lockedForMs + 999) / 1000);
            View decor = getWindow().getDecorView();
            decor.removeCallbacks(this.lockTick);
            decor.postDelayed(this.lockTick, 1000L);
        }
        this.hint.setText(str2);
        this.hint.setTextColor(Ui.color(this, locked ? R.color.danger : R.color.muted));
        if (this.bioKey != null) {
            this.bioKey.setVisibility(biometricAllowed() ? View.VISIBLE : View.INVISIBLE);
        }

        int filled = this.entry.length();
        boolean grew = filled > this.shownFilled;
        this.shownFilled = filled;
        this.dots.removeAllViews();
        for (int i = 0; i < this.pinLen; i++) {
            View dot = new View(this);
            dot.setBackground(Ui.shape(Ui.color(this, i < filled ? R.color.primary : R.color.outline_strong), Ui.dp(this, 7.0f)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 14.0f), Ui.dp(this, 14.0f));
            lp.leftMargin = Ui.dp(this, 8.0f);
            lp.rightMargin = Ui.dp(this, 8.0f);
            this.dots.addView(dot, lp);
            if (grew && i == filled - 1 && Ui.motionOn()) {
                dot.setScaleX(0.4f);
                dot.setScaleY(0.4f);
                dot.animate().scaleX(1.0f).scaleY(1.0f).setDuration(180L)
                        .setInterpolator(new OvershootInterpolator(2.0f)).start();
            }
        }
    }

    private void showError(String message) {
        this.hint.setText(message);
        this.hint.setTextColor(Ui.color(this, R.color.danger));
    }

    private void showKeyboard() {
        try {
            this.input.requestFocus();
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            imm.showSoftInput(this.input, InputMethodManager.SHOW_IMPLICIT);
        } catch (Throwable ignored) {
        }
    }

    private void clearInput() {
        this.syncing = true;
        this.input.setText("");
        this.syncing = false;
    }

    /** Digits typed on the phone's keyboard: updates the dots and submits when the PIN is complete. */
    private void typed(String text) {
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < text.length() && digits.length() < this.pinLen; i++) {
            if (Character.isDigit(text.charAt(i))) {
                digits.append(text.charAt(i));
            }
        }
        if (this.stage == S_VERIFY && AppLock.lockedForMs(this) > 0) {
            clearInput();
            this.entry.setLength(0);
            render();
            return;
        }
        this.entry.setLength(0);
        this.entry.append(digits);
        render();
        if (this.entry.length() == this.pinLen) {
            final String sb = this.entry.toString();
            getWindow().getDecorView().postDelayed(() -> submit(sb), 120L);
        }
    }

    @Override // android.app.Activity
    protected void onResume() {
        super.onResume();
        getWindow().getDecorView().postDelayed(this::showKeyboard, 200L);
    }

    public void press(String str) {
        if ("del".equals(str)) {
            if (this.entry.length() > 0) {
                this.entry.setLength(this.entry.length() - 1);
            }
            render();
        } else {
            if (this.stage == S_VERIFY && AppLock.lockedForMs(this) > 0) {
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
        clearInput();
        if (this.stage == S_VERIFY) {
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
            showError(AppLock.lockedForMs(this) > 0 ? getString(R.string.lock_too_many) : getString(R.string.lock_wrong));
            return;
        }
        if (this.stage == S_NEW) {
            this.firstPin = str;
            this.stage = S_CONFIRM;
            render();
        } else if (str.equals(this.firstPin)) {
            // Only a PIN that was really saved may be handed back to the caller
            if (AppLock.setPin(this, str)) {
                AppLock.touch(this);
                done(str);
            } else {
                this.firstPin = null;
                this.stage = S_NEW;
                render();
                showError(getString(R.string.pin_save_failed));
            }
        } else {
            this.stage = S_NEW;
            this.firstPin = null;
            render();
            showError(getString(R.string.lock_mismatch));
        }
    }

    private void done(String pin) {
        // The PIN is not handed back to the caller; only the caller's own request tag is echoed.
        Intent result = new Intent();
        String echo = getIntent().getStringExtra("afAccount");
        if (echo != null) {
            result.putExtra("afAccount", echo);
        }
        setResult(RESULT_OK, result);
        finish();
    }

    public void success() {
        AppLock.touch(this);
        finish();
    }

    public void promptBiometric() {
        // Biometrics never bypass a PIN lockout, whatever the caller
        if (!biometricAllowed()) {
            render();
            return;
        }
        try {
            new BiometricPrompt.Builder(this).setTitle(getString(R.string.lock_unlock_title)).setNegativeButton(getString(R.string.lock_use_pin), getMainExecutor(), new DialogInterface.OnClickListener() { // from class: app.androidfarming.LockActivity.6
                @Override // android.content.DialogInterface.OnClickListener
                public void onClick(DialogInterface dialogInterface, int i) {
                }
            }).build().authenticate(new CancellationSignal(), getMainExecutor(), new BiometricPrompt.AuthenticationCallback() { // from class: app.androidfarming.LockActivity.5
                @Override // android.hardware.biometrics.BiometricPrompt.AuthenticationCallback
                public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult authenticationResult) {
                    if (AppLock.lockedForMs(LockActivity.this) > 0) {
                        LockActivity.this.render();
                        return;
                    }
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
