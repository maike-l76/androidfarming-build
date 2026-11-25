package app.androidfarming;

import android.animation.ObjectAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.CycleInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * PIN screen. The PIN is typed with the phone's own keyboard (a numeric keyboard opens by itself)
 * and is 4 or 6 digits long; the length is chosen when a PIN is created. The PIN is checked
 * as soon as the last digit is typed.
 */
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
    static final String VERIFY = "verify";

    private static final int S_VERIFY = 0;
    private static final int S_NEW = 1;
    private static final int S_CONFIRM = 2;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private LinearLayout dots;
    private LinearLayout selector;
    private TextView seg4;
    private TextView seg6;
    private TextView bio;
    private TextView hint;
    private TextView title;
    private EditText input;
    private ObjectAnimator pulse;
    private String firstPin;
    private String mode = VERIFY;
    private int stage = S_VERIFY;
    /** Number of digits the PIN on screen needs. */
    private int len = AppLock.PIN_LEN;
    /** True while a PIN is being checked or saved: typing is ignored until the result is in. */
    private boolean busy;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            render();
        }
    };

    @Override
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        getWindow().setFlags(8192, 8192);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        String stringExtra = getIntent().getStringExtra(MODE);
        if (stringExtra == null) {
            stringExtra = VERIFY;
        }
        this.mode = stringExtra;
        this.stage = SETUP.equals(this.mode) ? S_NEW : S_VERIFY;
        this.len = AppLock.enabled(this) ? AppLock.pinLength(this) : AppLock.PIN_LEN;
        int color = Ui.color(this, R.color.bg);
        getWindow().setStatusBarColor(color);
        getWindow().setNavigationBarColor(color);
        setContentView(build());
        applyLength();
        render();
        if (VERIFY.equals(this.mode) && AppLock.biometric(this)) {
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    promptBiometric();
                }
            }, 300L);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            showKeyboard();
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        stopPulse();
        super.onDestroy();
    }

    // ---------------------------------------------------------------- layout

    private View build() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.color(this, R.color.bg));
        root.setFilterTouchesWhenObscured(true);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        column.setPadding(Ui.dp(this, 28.0f), Ui.dp(this, 56.0f), Ui.dp(this, 28.0f), Ui.dp(this, 24.0f));
        scroll.addView(column, new FrameLayout.LayoutParams(-1, -2));

        FrameLayout badge = new FrameLayout(this);
        badge.setBackground(Ui.shape(Ui.color(this, R.color.primary_soft), Ui.dp(this, 36.0f)));
        badge.addView(Ui.icon(this, R.drawable.ic_lock, 32, R.color.primary_text),
                new FrameLayout.LayoutParams(Ui.dp(this, 32.0f), Ui.dp(this, 32.0f), Gravity.CENTER));
        column.addView(badge, new LinearLayout.LayoutParams(Ui.dp(this, 72.0f), Ui.dp(this, 72.0f)));

        this.title = Ui.text(this, "", 22.0f, R.color.text, true);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(-2, -2);
        titleParams.topMargin = Ui.dp(this, 20.0f);
        column.addView(this.title, titleParams);

        this.hint = Ui.text(this, "", 14.0f, R.color.muted, false);
        this.hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(-2, -2);
        hintParams.topMargin = Ui.dp(this, 6.0f);
        column.addView(this.hint, hintParams);

        this.dots = new LinearLayout(this);
        this.dots.setOrientation(LinearLayout.HORIZONTAL);
        this.dots.setGravity(Gravity.CENTER);
        this.dots.setPadding(Ui.dp(this, 12.0f), Ui.dp(this, 12.0f), Ui.dp(this, 12.0f), Ui.dp(this, 12.0f));
        this.dots.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                showKeyboard();
            }
        });
        LinearLayout.LayoutParams dotsParams = new LinearLayout.LayoutParams(-2, -2);
        dotsParams.topMargin = Ui.dp(this, 24.0f);
        column.addView(this.dots, dotsParams);

        this.selector = new LinearLayout(this);
        this.selector.setOrientation(LinearLayout.HORIZONTAL);
        this.selector.setPadding(Ui.dp(this, 4.0f), Ui.dp(this, 4.0f), Ui.dp(this, 4.0f), Ui.dp(this, 4.0f));
        this.selector.setBackground(Ui.shape(Ui.color(this, R.color.outline), Ui.dp(this, 22.0f)));
        this.seg4 = segment(4);
        this.seg6 = segment(6);
        this.selector.addView(this.seg4);
        this.selector.addView(this.seg6);
        LinearLayout.LayoutParams selectorParams = new LinearLayout.LayoutParams(-2, -2);
        selectorParams.topMargin = Ui.dp(this, 20.0f);
        column.addView(this.selector, selectorParams);

        this.bio = Ui.text(this, "Use biometrics", 14.0f, R.color.primary_text, true);
        this.bio.setGravity(Gravity.CENTER);
        this.bio.setClickable(true);
        this.bio.setMinHeight(Ui.dp(this, Ui.TOUCH_MIN));
        this.bio.setPadding(Ui.dp(this, 16.0f), Ui.dp(this, 10.0f), Ui.dp(this, 16.0f), Ui.dp(this, 10.0f));
        this.bio.setBackground(Ui.ripple(this, null, 22.0f));
        this.bio.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                promptBiometric();
            }
        });
        LinearLayout.LayoutParams bioParams = new LinearLayout.LayoutParams(-2, -2);
        bioParams.topMargin = Ui.dp(this, 12.0f);
        column.addView(this.bio, bioParams);

        // The phone's keyboard types into this field. It is a single invisible pixel: the
        // digits are shown as the dots above and never as text.
        this.input = new EditText(this);
        this.input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        this.input.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING | EditorInfo.IME_ACTION_DONE
                | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        this.input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        this.input.setCursorVisible(false);
        this.input.setBackground(null);
        this.input.setTextColor(0);
        this.input.setLongClickable(false);
        this.input.setTextIsSelectable(false);
        this.input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                onDigits(s.toString());
            }
        });
        column.addView(this.input, new LinearLayout.LayoutParams(1, 1));
        return root;
    }

    private TextView segment(final int digits) {
        TextView text = Ui.text(this, digits + " digits", 14.0f, R.color.muted, true);
        text.setGravity(Gravity.CENTER);
        text.setClickable(true);
        text.setMinWidth(Ui.dp(this, 96.0f));
        text.setMinHeight(Ui.dp(this, 38.0f));
        text.setPadding(Ui.dp(this, 14.0f), Ui.dp(this, 8.0f), Ui.dp(this, 14.0f), Ui.dp(this, 8.0f));
        text.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                pickLength(digits);
            }
        });
        return text;
    }

    // ---------------------------------------------------------------- state

    /** Starts the number of boxes and the input limit over for the length in {@link #len}. */
    private void applyLength() {
        this.input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(this.len)});
        this.input.setText("");
        this.dots.removeAllViews();
        for (int i = 0; i < this.len; i++) {
            View dot = new View(this);
            dot.setBackground(Ui.shape(Ui.color(this, R.color.outline), Ui.dp(this, 7.0f)));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(Ui.dp(this, 14.0f), Ui.dp(this, 14.0f));
            params.leftMargin = Ui.dp(this, 9.0f);
            params.rightMargin = Ui.dp(this, 9.0f);
            this.dots.addView(dot, params);
        }
        paintSegments();
    }

    private void paintSegments() {
        paintSegment(this.seg4, this.len == 4);
        paintSegment(this.seg6, this.len == 6);
    }

    private void paintSegment(TextView segment, boolean selected) {
        segment.setTextColor(Ui.color(this, selected ? R.color.primary_text : R.color.muted));
        segment.setBackground(selected
                ? Ui.shape(Ui.color(this, R.color.surface), Ui.dp(this, 18.0f)) : null);
        segment.setElevation(selected ? Ui.dp(this, 1.0f) : 0.0f);
    }

    private void pickLength(int digits) {
        if (digits == this.len || this.busy) {
            return;
        }
        this.len = digits;
        applyLength();
        render();
        this.dots.setScaleX(0.9f);
        this.dots.setScaleY(0.9f);
        this.dots.animate().scaleX(1.0f).scaleY(1.0f).setDuration(220L)
                .setInterpolator(new OvershootInterpolator(1.6f)).start();
    }

    private boolean lengthChoosable() {
        return this.stage == S_NEW || (this.stage == S_VERIFY && ENTER.equals(this.mode));
    }

    /** Titles, hint line and which controls are visible for the current step. */
    private void render() {
        String titleText;
        String hintText;
        String digits = this.len + "-digit";
        if (this.stage == S_VERIFY) {
            hintText = "Enter your " + digits + " PIN";
            if (VERIFY.equals(this.mode)) {
                titleText = "Android Farming is locked";
            } else if (CONFIRM.equals(this.mode)) {
                titleText = "Confirm with your PIN";
            } else if (ENTER.equals(this.mode)) {
                titleText = "Backup PIN";
                hintText = "Enter the PIN this backup was made with";
            } else {
                titleText = "Enter current PIN";
            }
        } else if (this.stage == S_NEW) {
            titleText = "Create a PIN";
            hintText = "Choose a 4 or 6-digit PIN";
        } else {
            titleText = "Confirm PIN";
            hintText = "Enter the same PIN again";
        }
        this.title.setText(titleText);
        handler.removeCallbacks(tick);
        long locked = AppLock.lockedForMs(this);
        if (this.stage == S_VERIFY && locked > 0) {
            hintText = "Too many attempts. Try again in " + ((locked + 999) / 1000) + "s";
            handler.postDelayed(tick, 1000L);
        }
        this.hint.setTextColor(Ui.color(this, R.color.muted));
        this.hint.setText(hintText);
        this.selector.setVisibility(lengthChoosable() ? View.VISIBLE : View.GONE);
        this.bio.setVisibility(this.stage == S_VERIFY && VERIFY.equals(this.mode) && AppLock.biometric(this)
                ? View.VISIBLE : View.GONE);
        paintDots(false);
    }

    private void paintDots(boolean pop) {
        int filled = this.input.length();
        for (int i = 0; i < this.dots.getChildCount(); i++) {
            View dot = this.dots.getChildAt(i);
            boolean on = i < filled;
            dot.setBackground(Ui.shape(Ui.color(this, on ? R.color.primary : R.color.outline), Ui.dp(this, 7.0f)));
            if (pop && on && i == filled - 1) {
                dot.setScaleX(0.4f);
                dot.setScaleY(0.4f);
                dot.animate().scaleX(1.0f).scaleY(1.0f).setDuration(180L)
                        .setInterpolator(new OvershootInterpolator(2.2f)).start();
            } else if (!on) {
                dot.setScaleX(1.0f);
                dot.setScaleY(1.0f);
            }
        }
    }

    private void onDigits(String digits) {
        if (this.busy) {
            return;
        }
        if (this.stage == S_VERIFY && AppLock.lockedForMs(this) > 0) {
            if (digits.length() > 0) {
                this.input.setText("");
                shake();
            }
            return;
        }
        paintDots(true);
        if (digits.length() == this.len) {
            final String pin = digits;
            this.busy = true;
            startPulse();
            // A short beat, so the last dot is seen filling before the check starts.
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    submit(pin);
                }
            }, 160L);
        }
    }

    // ---------------------------------------------------------------- effects

    /** The dots breathe while a PIN is being checked or saved. */
    private void startPulse() {
        stopPulse();
        this.pulse = ObjectAnimator.ofFloat(this.dots, "alpha", 1.0f, 0.35f);
        this.pulse.setDuration(420L);
        this.pulse.setRepeatCount(ObjectAnimator.INFINITE);
        this.pulse.setRepeatMode(ObjectAnimator.REVERSE);
        this.pulse.start();
    }

    private void stopPulse() {
        if (this.pulse != null) {
            this.pulse.cancel();
            this.pulse = null;
        }
        if (this.dots != null) {
            this.dots.setAlpha(1.0f);
        }
    }

    private void shake() {
        ObjectAnimator shake = ObjectAnimator.ofFloat(this.dots, "translationX", 0.0f, Ui.dp(this, 14.0f));
        shake.setDuration(380L);
        shake.setInterpolator(new CycleInterpolator(3.0f));
        shake.start();
        this.dots.performHapticFeedback(Build.VERSION.SDK_INT >= 30
                ? HapticFeedbackConstants.REJECT : HapticFeedbackConstants.LONG_PRESS);
    }

    /** The title and hint slide in again when the step changes. */
    private void nextStep() {
        for (View view : new View[]{this.title, this.hint}) {
            view.setAlpha(0.0f);
            view.setTranslationY(Ui.dp(this, 10.0f));
            view.animate().alpha(1.0f).translationY(0.0f).setDuration(240L).start();
        }
    }

    // ---------------------------------------------------------------- logic

    private void submit(final String pin) {
        if (this.input.length() != this.len || isFinishing()) {
            this.busy = false;
            stopPulse();
            return;
        }
        if (this.stage == S_VERIFY) {
            if (ENTER.equals(this.mode)) {
                done(pin);
                return;
            }
            final Context app = getApplicationContext();
            new Thread(new Runnable() {
                @Override
                public void run() {
                    final boolean ok = AppLock.check(app, pin);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            afterCheck(pin, ok);
                        }
                    });
                }
            }).start();
            return;
        }
        if (this.stage == S_NEW) {
            this.firstPin = pin;
            this.stage = S_CONFIRM;
            finishStep();
            return;
        }
        if (pin.equals(this.firstPin)) {
            final Context app = getApplicationContext();
            new Thread(new Runnable() {
                @Override
                public void run() {
                    AppLock.setPin(app, pin);
                    AppLock.touch(app);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (!isFinishing() && !isDestroyed()) {
                                done(pin);
                            }
                        }
                    });
                }
            }).start();
        } else {
            this.stage = S_NEW;
            this.firstPin = null;
            finishStep();
            shake();
            this.hint.setTextColor(Ui.color(this, R.color.danger));
            this.hint.setText("PINs did not match. Start again");
        }
    }

    /** Back to an empty field for the next step (the length stays as it is). */
    private void finishStep() {
        this.busy = false;
        stopPulse();
        applyLength();
        render();
        nextStep();
    }

    private void afterCheck(String pin, boolean ok) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        this.busy = false;
        stopPulse();
        if (!ok) {
            this.input.setText("");
            render();
            shake();
            this.hint.setTextColor(Ui.color(this, R.color.danger));
            if (AppLock.lockedForMs(this) <= 0) {
                this.hint.setText("Wrong PIN, try again");
            }
            return;
        }
        if (CONFIRM.equals(this.mode)) {
            AppLock.touch(this);
            done(pin);
        } else if (DISABLE.equals(this.mode)) {
            AppLock.disable(this);
            AppLock.touch(this);
            finish();
        } else if (CHANGE.equals(this.mode)) {
            this.stage = S_NEW;
            finishStep();
        } else {
            success();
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
        finish();
    }

    private void showKeyboard() {
        if (this.input == null || this.busy) {
            return;
        }
        this.input.requestFocus();
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.showSoftInput(this.input, InputMethodManager.SHOW_IMPLICIT);
        }
    }

    public void promptBiometric() {
        try {
            new BiometricPrompt.Builder(this).setTitle("Unlock Android Farming").setNegativeButton("Use PIN", getMainExecutor(), new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialogInterface, int i) {
                }
            }).build().authenticate(new CancellationSignal(), getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
                @Override
                public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult authenticationResult) {
                    LockActivity.this.success();
                }
            });
        } catch (Throwable th) {
        }
    }

    @Override
    public void onBackPressed() {
        if (VERIFY.equals(this.mode)) {
            moveTaskToBack(true);
        } else {
            finish();
        }
    }
}
