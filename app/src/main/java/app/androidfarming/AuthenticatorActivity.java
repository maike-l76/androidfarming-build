package app.androidfarming;

import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/**
 * Shows the one-time login codes of every saved authenticator entry. Opened from the three-dot
 * menu of an account (home list or the browser of a logged-in account), after the app PIN (or
 * biometric) has been approved. Tap a code to copy it, long-press an entry to delete it, and
 * use "+" to add a new entry.
 *
 * An entry whose account was removed, or whose account needs to sign in again, gets a red mark.
 * Its code keeps working, so the account can still be recovered; when it cannot, the entry can
 * be removed from here.
 */
public class AuthenticatorActivity extends BaseActivity {
    static final String EXTRA_ACCOUNT_ID = "account_id";
    static final String EXTRA_ACCOUNT_NAME = "account_name";

    private static final long TICK_MS = 250L;
    private static final long COPIED_MS = 1400L;
    private static final int OK = 0;
    private static final int SIGNED_OUT = 1;
    private static final int REMOVED = 2;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<Row> rows = new ArrayList<>();
    private String accountId;
    private String accountName;
    private LinearLayout list;
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            updateCodes();
            handler.postDelayed(this, TICK_MS);
        }
    };

    /** One card on screen, kept so its code and countdown can be refreshed. */
    private static final class Row {
        final AuthStore.Entry entry;
        final TextView code;
        final TextView caption;
        final Ring ring;
        final int status;
        final String captionText;
        String shownCode = "";
        long copiedUntil;

        Row(AuthStore.Entry entry, TextView code, TextView caption, Ring ring, int status, String captionText) {
            this.entry = entry;
            this.code = code;
            this.caption = caption;
            this.ring = ring;
            this.status = status;
            this.captionText = captionText;
        }
    }

    /** The countdown: a ring that empties over 30 seconds, with the seconds left in the middle. */
    private static final class Ring extends View {
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint number = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();
        private final int normal;
        private final int urgent;
        private float fraction = 1.0f;
        private int seconds = 30;

        Ring(Context context) {
            super(context);
            float stroke = Ui.dp(context, 3.0f);
            this.normal = Ui.color(context, R.color.primary);
            this.urgent = Ui.color(context, R.color.danger);
            this.track.setStyle(Paint.Style.STROKE);
            this.track.setStrokeWidth(stroke);
            this.track.setColor(Ui.color(context, R.color.outline));
            this.arc.setStyle(Paint.Style.STROKE);
            this.arc.setStrokeWidth(stroke);
            this.arc.setStrokeCap(Paint.Cap.ROUND);
            this.number.setTextAlign(Paint.Align.CENTER);
            this.number.setTextSize(Ui.dp(context, 12.0f));
            this.number.setFakeBoldText(true);
        }

        void set(float fraction, int seconds) {
            this.fraction = fraction;
            this.seconds = seconds;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float pad = this.arc.getStrokeWidth();
            this.box.set(pad, pad, getWidth() - pad, getHeight() - pad);
            boolean low = this.seconds <= 5;
            this.arc.setColor(low ? this.urgent : this.normal);
            this.number.setColor(low ? this.urgent : Ui.color(getContext(), R.color.muted));
            canvas.drawArc(this.box, 0.0f, 360.0f, false, this.track);
            canvas.drawArc(this.box, -90.0f, 360.0f * this.fraction, false, this.arc);
            float y = getHeight() / 2.0f - (this.number.descent() + this.number.ascent()) / 2.0f;
            canvas.drawText(String.valueOf(this.seconds), getWidth() / 2.0f, y, this.number);
        }
    }

    @Override
    protected boolean useLoader() {
        return false;
    }

    @Override
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        // One-time codes must not end up in screenshots or the recent-apps preview.
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE);
        accountId = getIntent().getStringExtra(EXTRA_ACCOUNT_ID);
        accountName = getIntent().getStringExtra(EXTRA_ACCOUNT_NAME);
        setContentView(buildUi());
        reload();
    }

    @Override
    public void onResume() {
        super.onResume();
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    @Override
    public void onPause() {
        handler.removeCallbacks(tick);
        super.onPause();
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.color.bg));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        int side = Ui.dp(this, Ui.SPACE_L);
        header.setPadding(side, Ui.dp(this, Ui.SPACE_S), side, Ui.dp(this, Ui.SPACE_S));

        ImageButton back = Ui.iconButton(this, R.drawable.ic_back, R.string.back, R.color.text);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                finish();
            }
        });
        header.addView(back);

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(Ui.text(this, getString(R.string.auth_title), Ui.TEXT_HEADLINE, R.color.text, true));
        if (accountName != null && accountName.length() > 0) {
            titles.addView(Ui.text(this, accountName, Ui.TEXT_CAPTION, R.color.muted, false));
        }
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0, -2, 1f);
        titleParams.leftMargin = Ui.dp(this, Ui.SPACE_S);
        header.addView(titles, titleParams);

        ImageButton add = Ui.iconButton(this, R.drawable.ic_plus, R.string.auth_add, R.color.primary);
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                showAddDialog();
            }
        });
        header.addView(add);
        root.addView(header);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(side, Ui.dp(this, 4.0f), side, Ui.dp(this, 28.0f));
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        return root;
    }

    /** Rebuilds the cards. The entries of this account come first. */
    private void reload() {
        rows.clear();
        list.removeAllViews();
        List<AuthStore.Entry> all = AuthStore.all(this);
        List<AuthStore.Entry> ordered = new ArrayList<>();
        for (AuthStore.Entry entry : all) {
            if (accountId != null && accountId.equals(entry.accountId)) {
                ordered.add(entry);
            }
        }
        for (AuthStore.Entry entry : all) {
            if (!ordered.contains(entry)) {
                ordered.add(entry);
            }
        }
        if (ordered.isEmpty()) {
            list.addView(emptyState());
            return;
        }
        int index = 0;
        for (AuthStore.Entry entry : ordered) {
            View card = card(entry);
            list.addView(card);
            Ui.enter(card, index++);
        }
        TextView tip = Ui.text(this, getString(R.string.auth_tip), Ui.TEXT_CAPTION, R.color.muted, false);
        tip.setGravity(Gravity.CENTER);
        tip.setPadding(0, Ui.dp(this, 8.0f), 0, 0);
        list.addView(tip);
        updateCodes();
    }

    private View emptyState() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(Ui.dp(this, 12.0f), Ui.dp(this, 56.0f), Ui.dp(this, 12.0f), 0);

        FrameLayout badge = new FrameLayout(this);
        badge.setBackground(Ui.shape(Ui.color(this, R.color.primary_soft), Ui.dp(this, 36.0f)));
        badge.addView(Ui.icon(this, R.drawable.ic_shield, 32, R.color.primary_text),
                new FrameLayout.LayoutParams(Ui.dp(this, 32.0f), Ui.dp(this, 32.0f), Gravity.CENTER));
        box.addView(badge, new LinearLayout.LayoutParams(Ui.dp(this, 72.0f), Ui.dp(this, 72.0f)));

        TextView title = Ui.text(this, getString(R.string.auth_empty_title), 19.0f, R.color.text, true);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(-2, -2);
        titleParams.topMargin = Ui.dp(this, 18.0f);
        box.addView(title, titleParams);

        TextView body = Ui.text(this, getString(R.string.auth_empty), Ui.TEXT_BODY, R.color.muted, false);
        body.setGravity(Gravity.CENTER);
        body.setLineSpacing(0.0f, 1.2f);
        LinearLayout.LayoutParams bodyParams = new LinearLayout.LayoutParams(-2, -2);
        bodyParams.topMargin = Ui.dp(this, 8.0f);
        box.addView(body, bodyParams);

        TextView add = Ui.primaryButton(this, getString(R.string.auth_add), R.color.primary);
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                showAddDialog();
            }
        });
        LinearLayout.LayoutParams addParams = new LinearLayout.LayoutParams(-2, -2);
        addParams.topMargin = Ui.dp(this, 22.0f);
        box.addView(add, addParams);
        Ui.enter(badge, 0);
        Ui.enter(title, 1);
        Ui.enter(body, 2);
        Ui.enter(add, 3);
        return box;
    }

    /** OK, signed out, or removed: what the account of an entry looks like right now. */
    private int statusOf(AuthStore.Entry entry) {
        if (entry.accountId == null || entry.accountId.length() == 0) {
            return OK;
        }
        Account account = AccountStore.get(this).find(entry.accountId);
        if (account == null) {
            return REMOVED;
        }
        return account.signedIn() ? OK : SIGNED_OUT;
    }

    private String accountNameOf(AuthStore.Entry entry) {
        Account account = entry.accountId == null ? null : AccountStore.get(this).find(entry.accountId);
        return account == null ? null : account.name;
    }

    private View card(final AuthStore.Entry entry) {
        final int status = statusOf(entry);
        boolean marked = status != OK;

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setClickable(true);
        int pad = Ui.dp(this, Ui.SPACE_L);
        box.setPadding(pad, Ui.dp(this, 14.0f), pad, Ui.dp(this, 14.0f));
        box.setBackground(Ui.ripple(this, Ui.card(this, Ui.RADIUS_L), Ui.RADIUS_L));
        LinearLayout.LayoutParams boxParams = new LinearLayout.LayoutParams(-1, -2);
        boxParams.bottomMargin = Ui.dp(this, Ui.SPACE_M);
        box.setLayoutParams(boxParams);
        Ui.pressFeedback(box);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        box.addView(top);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        top.addView(left, new LinearLayout.LayoutParams(0, -2, 1f));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        if (marked) {
            // The red mark: this account was removed or needs to sign in again.
            View mark = new View(this);
            mark.setBackground(Ui.shape(Ui.color(this, R.color.danger), Ui.dp(this, 5.0f)));
            LinearLayout.LayoutParams markParams = new LinearLayout.LayoutParams(Ui.dp(this, 10.0f), Ui.dp(this, 10.0f));
            markParams.rightMargin = Ui.dp(this, 8.0f);
            titleRow.addView(mark, markParams);
        }
        String label = entry.label == null || entry.label.length() == 0 ? getString(R.string.auth_no_name) : entry.label;
        TextView name = Ui.text(this, label, Ui.TEXT_TITLE, R.color.text, true);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titleRow.addView(name);
        left.addView(titleRow);

        String captionText;
        if (status == REMOVED) {
            captionText = getString(R.string.auth_account_removed);
        } else if (status == SIGNED_OUT) {
            captionText = getString(R.string.auth_account_signed_out);
        } else {
            String owner = accountNameOf(entry);
            captionText = owner == null ? "" : owner;
        }
        TextView caption = Ui.text(this, captionText, Ui.TEXT_CAPTION, marked ? R.color.danger : R.color.muted, false);
        caption.setSingleLine(true);
        caption.setEllipsize(android.text.TextUtils.TruncateAt.END);
        left.addView(caption);

        TextView code = Ui.text(this, "", 30.0f, R.color.primary, true);
        code.setLetterSpacing(0.08f);
        LinearLayout.LayoutParams codeParams = new LinearLayout.LayoutParams(-2, -2);
        codeParams.topMargin = Ui.dp(this, 6.0f);
        left.addView(code, codeParams);

        Ring ring = new Ring(this);
        LinearLayout.LayoutParams ringParams = new LinearLayout.LayoutParams(Ui.dp(this, 44.0f), Ui.dp(this, 44.0f));
        ringParams.leftMargin = Ui.dp(this, Ui.SPACE_M);
        top.addView(ring, ringParams);

        if (status == REMOVED) {
            TextView remove = Ui.textButton(this, getString(R.string.auth_remove_entry), R.color.danger);
            remove.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    confirmDelete(entry);
                }
            });
            LinearLayout.LayoutParams removeParams = new LinearLayout.LayoutParams(-2, -2);
            removeParams.gravity = Gravity.END;
            removeParams.topMargin = Ui.dp(this, 4.0f);
            box.addView(remove, removeParams);
        }

        final Row row = new Row(entry, code, caption, ring, status, captionText);
        rows.add(row);

        box.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                copyCode(row, view);
            }
        });
        box.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View view) {
                confirmDelete(entry);
                return true;
            }
        });
        return box;
    }

    private void updateCodes() {
        long now = System.currentTimeMillis();
        int left = Totp.secondsLeft(now);
        float fraction = (Totp.STEP_SECONDS * 1000L - (now % (Totp.STEP_SECONDS * 1000L))) / (float) (Totp.STEP_SECONDS * 1000L);
        for (Row row : rows) {
            String next;
            try {
                next = group(row.entry.code(now));
            } catch (Exception e) {
                next = "------";
            }
            if (!next.equals(row.shownCode)) {
                boolean first = row.shownCode.length() == 0;
                row.shownCode = next;
                row.code.setText(next);
                if (!first) {
                    // A new code: it fades in so the change is noticed.
                    row.code.setAlpha(0.15f);
                    row.code.animate().alpha(1.0f).setDuration(260L).start();
                }
            }
            row.ring.set(fraction, left);
            boolean copied = now < row.copiedUntil;
            row.caption.setText(copied ? getString(R.string.auth_copied) : row.captionText);
            row.caption.setTextColor(Ui.color(this, copied ? R.color.success : (row.status == OK ? R.color.muted : R.color.danger)));
        }
    }

    /** "123456" is shown as "123 456" so it is easy to read. */
    private static String group(String code) {
        if (code.length() != 6) {
            return code;
        }
        return code.substring(0, 3) + " " + code.substring(3);
    }

    private void copyCode(Row row, View view) {
        try {
            String code = row.entry.code(System.currentTimeMillis());
            ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(ClipData.newPlainText("code", code));
                row.copiedUntil = System.currentTimeMillis() + COPIED_MS;
                view.performHapticFeedback(Build.VERSION.SDK_INT >= 30
                        ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.KEYBOARD_TAP);
                updateCodes();
            }
        } catch (Exception e) {
            Ui.toast(this, R.string.auth_invalid);
        }
    }

    private void confirmDelete(final AuthStore.Entry entry) {
        String label = entry.label == null || entry.label.length() == 0 ? getString(R.string.auth_no_name) : entry.label;
        Dialogs.confirm(this, R.string.auth_delete_title, getString(R.string.auth_delete_body, label), R.string.remove, new Runnable() {
            @Override
            public void run() {
                AuthStore.remove(AuthenticatorActivity.this, entry.id);
                reload();
            }
        });
    }

    private void showAddDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, Ui.SPACE_L);
        box.setPadding(pad, pad, pad, pad);

        box.addView(Ui.text(this, getString(R.string.auth_add_title), 19.0f, R.color.text, true));
        if (accountName != null && accountName.length() > 0) {
            box.addView(Ui.text(this, getString(R.string.auth_add_for, accountName), Ui.TEXT_CAPTION, R.color.muted, false));
        }

        final EditText label = field(getString(R.string.auth_label_hint), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        if (accountName != null && accountName.length() > 0) {
            label.setText(accountName);
            label.setSelection(label.length());
        }
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(-1, -2);
        labelParams.topMargin = Ui.dp(this, Ui.SPACE_M);
        box.addView(label, labelParams);

        final EditText secret = field(getString(R.string.auth_secret_hint),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        LinearLayout.LayoutParams secretParams = new LinearLayout.LayoutParams(-1, -2);
        secretParams.topMargin = Ui.dp(this, Ui.SPACE_S);
        box.addView(secret, secretParams);

        // Live check: a valid key shows the code it makes, so a typing mistake is seen at once.
        final TextView preview = Ui.text(this, "", Ui.TEXT_BODY, R.color.muted, false);
        LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(-2, -2);
        previewParams.topMargin = Ui.dp(this, Ui.SPACE_S);
        previewParams.leftMargin = Ui.dp(this, 4.0f);
        box.addView(preview, previewParams);
        secret.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                String text = s.toString();
                if (text.trim().length() == 0) {
                    preview.setText("");
                } else if (Totp.validSecret(text)) {
                    preview.setTextColor(Ui.color(AuthenticatorActivity.this, R.color.success));
                    preview.setText(getString(R.string.auth_preview, group(Totp.code(Totp.decodeSecret(text), System.currentTimeMillis()))));
                } else {
                    preview.setTextColor(Ui.color(AuthenticatorActivity.this, R.color.danger));
                    preview.setText(R.string.auth_invalid);
                }
            }
        });

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.END);
        LinearLayout.LayoutParams buttonsParams = new LinearLayout.LayoutParams(-1, -2);
        buttonsParams.topMargin = Ui.dp(this, Ui.SPACE_M);
        box.addView(buttons, buttonsParams);

        TextView cancel = Ui.textButton(this, getString(R.string.cancel), R.color.muted);
        TextView save = Ui.primaryButton(this, getString(R.string.save), R.color.primary);
        buttons.addView(cancel);
        buttons.addView(save);

        final Dialog modal = Ui.modal(this, box);
        if (modal.getWindow() != null) {
            modal.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
                    | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                modal.dismiss();
            }
        });
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                String key = secret.getText().toString();
                if (!Totp.validSecret(key)) {
                    preview.setTextColor(Ui.color(AuthenticatorActivity.this, R.color.danger));
                    preview.setText(R.string.auth_invalid);
                    secret.animate().translationX(Ui.dp(AuthenticatorActivity.this, 8.0f)).setDuration(60L)
                            .withEndAction(new Runnable() {
                                @Override
                                public void run() {
                                    secret.animate().translationX(0.0f).setDuration(220L)
                                            .setInterpolator(new android.view.animation.OvershootInterpolator(4.0f)).start();
                                }
                            }).start();
                    return;
                }
                if (AuthStore.all(AuthenticatorActivity.this).size() >= AuthStore.MAX) {
                    Ui.toast(AuthenticatorActivity.this, R.string.auth_full);
                    return;
                }
                boolean saved = AuthStore.add(AuthenticatorActivity.this, accountId, label.getText().toString().trim(), key);
                if (!saved) {
                    Ui.toast(AuthenticatorActivity.this, R.string.auth_save_failed);
                    return;
                }
                modal.dismiss();
                reload();
            }
        });
        modal.show();
    }

    private EditText field(String hint, int inputType) {
        EditText editText = new EditText(this);
        editText.setHint(hint);
        editText.setSingleLine(true);
        editText.setInputType(inputType);
        editText.setTextSize(16.0f);
        editText.setTextColor(Ui.color(this, R.color.text));
        editText.setHintTextColor(Ui.color(this, R.color.muted));
        int dp = Ui.dp(this, 14.0f);
        editText.setPadding(dp, Ui.dp(this, 12.0f), dp, Ui.dp(this, 12.0f));
        editText.setBackground(Ui.card(this, 14.0f));
        return editText;
    }

    /** Opens this screen; the caller must have approved the app PIN first. */
    static Intent intentFor(Context context, String accountId, String accountName) {
        Intent intent = new Intent(context, AuthenticatorActivity.class);
        intent.putExtra(EXTRA_ACCOUNT_ID, accountId);
        intent.putExtra(EXTRA_ACCOUNT_NAME, accountName);
        return intent;
    }
}
