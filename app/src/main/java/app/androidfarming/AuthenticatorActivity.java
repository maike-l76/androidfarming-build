package app.androidfarming;

import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;

/**
 * Shows the one-time login codes of every saved authenticator entry. Opened from an account's
 * three-dot menu, after the app PIN (or biometric) has been approved. Tap a code to copy it,
 * long-press an entry to delete it, and use "+" to add a new entry.
 */
public class AuthenticatorActivity extends BaseActivity {
    static final String EXTRA_ACCOUNT_ID = "account_id";
    static final String EXTRA_ACCOUNT_NAME = "account_name";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<Row> rows = new ArrayList<>();
    private String accountId;
    private String accountName;
    private LinearLayout list;
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            updateCodes();
            handler.postDelayed(this, 1000L);
        }
    };

    /** One card on screen, kept so the code can be refreshed every second. */
    private static final class Row {
        final AuthStore.Entry entry;
        final TextView code;
        final TextView timer;

        Row(AuthStore.Entry entry, TextView code, TextView timer) {
            this.entry = entry;
            this.code = code;
            this.timer = timer;
        }
    }

    @Override
    protected boolean useLoader() {
        return false;
    }

    @Override
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        accountId = getIntent().getStringExtra(EXTRA_ACCOUNT_ID);
        accountName = getIntent().getStringExtra(EXTRA_ACCOUNT_NAME);
        setContentView(buildUi());
        reload();
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(tick);
        super.onPause();
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.color.bg));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);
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
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(side, 0, side, Ui.dp(this, Ui.SPACE_L));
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
            TextView empty = Ui.text(this, getString(R.string.auth_empty), Ui.TEXT_BODY, R.color.muted, false);
            empty.setGravity(android.view.Gravity.CENTER);
            empty.setPadding(0, Ui.dp(this, 48.0f), 0, 0);
            list.addView(empty);
            return;
        }
        for (AuthStore.Entry entry : ordered) {
            list.addView(card(entry));
        }
        updateCodes();
    }

    private View card(final AuthStore.Entry entry) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setClickable(true);
        int pad = Ui.dp(this, Ui.SPACE_L);
        box.setPadding(pad, Ui.dp(this, 14.0f), pad, Ui.dp(this, 14.0f));
        box.setBackground(Ui.ripple(this, Ui.card(this, Ui.RADIUS_L), Ui.RADIUS_L));
        LinearLayout.LayoutParams boxParams = new LinearLayout.LayoutParams(-1, -2);
        boxParams.bottomMargin = Ui.dp(this, Ui.SPACE_M);
        box.setLayoutParams(boxParams);

        String label = entry.label == null || entry.label.length() == 0 ? getString(R.string.auth_no_name) : entry.label;
        box.addView(Ui.text(this, label, Ui.TEXT_TITLE, R.color.text, true));

        LinearLayout codeRow = new LinearLayout(this);
        codeRow.setOrientation(LinearLayout.HORIZONTAL);
        codeRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView code = Ui.text(this, "", 28.0f, R.color.primary, true);
        code.setLetterSpacing(0.08f);
        codeRow.addView(code);
        TextView timer = Ui.text(this, "", Ui.TEXT_CAPTION, R.color.muted, false);
        LinearLayout.LayoutParams timerParams = new LinearLayout.LayoutParams(-2, -2);
        timerParams.leftMargin = Ui.dp(this, Ui.SPACE_M);
        codeRow.addView(timer, timerParams);
        box.addView(codeRow);

        rows.add(new Row(entry, code, timer));

        box.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                copyCode(entry);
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
        for (Row row : rows) {
            try {
                row.code.setText(group(row.entry.code(now)));
            } catch (Exception e) {
                row.code.setText("------");
            }
            row.timer.setText(left + "s");
        }
    }

    /** "123456" is shown as "123 456" so it is easy to read. */
    private static String group(String code) {
        if (code.length() != 6) {
            return code;
        }
        return code.substring(0, 3) + " " + code.substring(3);
    }

    private void copyCode(AuthStore.Entry entry) {
        try {
            String code = entry.code(System.currentTimeMillis());
            ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(ClipData.newPlainText("code", code));
                Toast.makeText(this, R.string.auth_copied, Toast.LENGTH_SHORT).show();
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

        final EditText label = field(getString(R.string.auth_label_hint), InputType.TYPE_CLASS_TEXT);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(-1, -2);
        labelParams.topMargin = Ui.dp(this, Ui.SPACE_M);
        box.addView(label, labelParams);

        final EditText secret = field(getString(R.string.auth_secret_hint), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        LinearLayout.LayoutParams secretParams = new LinearLayout.LayoutParams(-1, -2);
        secretParams.topMargin = Ui.dp(this, Ui.SPACE_S);
        box.addView(secret, secretParams);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(android.view.Gravity.END);
        LinearLayout.LayoutParams buttonsParams = new LinearLayout.LayoutParams(-1, -2);
        buttonsParams.topMargin = Ui.dp(this, Ui.SPACE_L);
        box.addView(buttons, buttonsParams);

        TextView cancel = Ui.textButton(this, getString(R.string.cancel), R.color.muted);
        TextView save = Ui.primaryButton(this, getString(R.string.save), R.color.primary);
        buttons.addView(cancel);
        buttons.addView(save);

        final Dialog modal = Ui.modal(this, box);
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
                    Ui.toast(AuthenticatorActivity.this, R.string.auth_invalid);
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
