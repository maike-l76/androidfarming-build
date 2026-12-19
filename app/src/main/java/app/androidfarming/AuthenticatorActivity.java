package app.androidfarming;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PersistableBundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Login codes (6 digits, every 30 seconds) for the user's own accounts.
 * Entries are kept in the encrypted authenticator store, not inside the account, so they stay
 * with the phone and in the encrypted backup. Opened from an account's menu or the browser menu;
 * the app PIN (when set) is asked first through {@link #open}.
 */
public class AuthenticatorActivity extends BaseActivity {
    static final String EXTRA_ACCOUNT_ID = "account_id";
    /** Request code for the app PIN that guards this screen. */
    static final int REQ_PIN = 93;
    private static final int WARN_SECONDS = 5;
    private static final int NO_ACCOUNT = 0;
    /** How long a copied code stays on the clipboard before it is cleared. */
    private static final long CLIPBOARD_CLEAR_MS = 30000L;

    private static final String PIN_ACCOUNT = "afAccount";

    private final Handler handler = new Handler(Looper.getMainLooper());
    /** The code most recently copied from this screen; null once it has been cleared or replaced. */
    private String copiedCode;
    private final Runnable clearCopied = new Runnable() {
        @Override
        public void run() {
            clearCopiedCode();
        }
    };
    private final List<Row> rows = new ArrayList<>();
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            refreshCodes();
            handler.postDelayed(this, 250L);
        }
    };
    private String focusAccountId;
    private LinearLayout body;
    private TextView countdownText;
    private View barFill;
    private View barRest;
    private long shownPeriod = -1;
    private boolean warning;

    /** One saved entry on screen, with the code that is currently shown for it. */
    private static final class Row {
        final AuthStore.Entry entry;
        final TextView code;
        String current;
        /** The code step this row was last computed for (time / its own period). */
        long step = -1L;

        Row(AuthStore.Entry entry, TextView code) {
            this.entry = entry;
            this.code = code;
        }
    }

    /** Opens the screen, asking for the app PIN first when one is set. */
    static void open(Activity from, String accountId) {
        if (!AppLock.enabled(from)) {
            start(from, accountId);
            return;
        }
        android.content.Intent pin = AppLock.pinIntent(from);
        pin.putExtra(PIN_ACCOUNT, accountId == null ? "" : accountId);
        try {
            from.startActivityForResult(pin, REQ_PIN);
        } catch (Exception e) {
            // The PIN screen could not open: nothing is started.
        }
    }

    /** Call from the caller's onActivityResult. Returns true when the request was this screen's PIN. */
    static boolean handlePinResult(Activity from, int requestCode, int resultCode, android.content.Intent data) {
        if (requestCode != REQ_PIN) {
            return false;
        }
        String id = data == null ? null : data.getStringExtra(PIN_ACCOUNT);
        if (resultCode == Activity.RESULT_OK && id != null) {
            start(from, id.isEmpty() ? null : id);
        }
        return true;
    }

    /**
     * Moves the older per-account keys (from the 1.9.24 build) into the authenticator store, once.
     * Keys already in the store are never overwritten.
     */
    static void migrateAccountKeys(Context context) {
        for (Account account : AccountStore.get(context).all()) {
            if (account.totpSecret == null || account.totpSecret.length() == 0) {
                continue;
            }
            boolean hasEntry = !AuthStore.forAccount(context, account.id).isEmpty();
            if (hasEntry || AuthStore.add(context, account.id, account.name, account.totpSecret)) {
                AccountStore.get(context).setTotpSecret(account.id, null);
            }
        }
    }

    private static void start(Activity from, String accountId) {
        Intent intent = new Intent(from, AuthenticatorActivity.class);
        if (accountId != null) {
            intent.putExtra(EXTRA_ACCOUNT_ID, accountId);
        }
        from.startActivity(intent);
    }

    @Override // app.androidfarming.BaseActivity
    protected boolean useLoader() {
        return false;
    }

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        this.focusAccountId = getIntent().getStringExtra(EXTRA_ACCOUNT_ID);
        setContentView(buildUi());
    }

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public void onResume() {
        super.onResume();
        reload();
        handler.post(ticker);
    }

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public void onPause() {
        handler.removeCallbacks(ticker);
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
        header.setPadding(Ui.dp(this, 8.0f), 0, Ui.dp(this, 12.0f), 0);
        ImageButton back = Ui.iconButton(this, R.drawable.ic_back, R.string.back, R.color.text);
        back.setOnClickListener(view -> finish());
        header.addView(back);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(Ui.text(this, getString(R.string.auth_title), 20.0f, R.color.text, true));
        titles.addView(Ui.text(this, getString(R.string.auth_subtitle), 12.0f, R.color.muted, false));
        header.addView(titles, new LinearLayout.LayoutParams(0, -2, 1.0f));
        ImageButton add = Ui.iconButton(this, R.drawable.ic_plus, R.string.auth_add, R.color.primary);
        add.setOnClickListener(view -> showEditor());
        header.addView(add);
        column.addView(header, new LinearLayout.LayoutParams(-1, -2));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        this.body = new LinearLayout(this);
        this.body.setOrientation(LinearLayout.VERTICAL);
        int side = Ui.sidePad(this, 16.0f);
        this.body.setPadding(side, Ui.dp(this, 8.0f), side, Ui.dp(this, 28.0f));
        scroll.addView(this.body, new FrameLayout.LayoutParams(-1, -2));
        column.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        frame.addView(column, new FrameLayout.LayoutParams(-1, -1));
        return frame;
    }

    /** Rebuilds the list: a summary, a countdown, then one section per account. */
    private void reload() {
        this.body.removeAllViews();
        this.rows.clear();
        this.shownPeriod = -1;
        this.barFill = null;

        List<AuthStore.Entry> entries = AuthStore.all(this);
        List<Account> accounts = AccountStore.get(this).all();
        Map<String, List<AuthStore.Entry>> byAccount = new HashMap<>();
        List<AuthStore.Entry> loose = new ArrayList<>();
        for (AuthStore.Entry entry : entries) {
            if (entry.accountId == null || entry.accountId.isEmpty() || findAccount(accounts, entry.accountId) == null) {
                loose.add(entry);
            } else {
                List<AuthStore.Entry> list = byAccount.get(entry.accountId);
                if (list == null) {
                    list = new ArrayList<>();
                    byAccount.put(entry.accountId, list);
                }
                list.add(entry);
            }
        }

        int needSignIn = 0;
        for (Account account : accounts) {
            if (!account.signedIn() && byAccount.containsKey(account.id)) {
                needSignIn++;
            }
        }
        this.body.addView(summaryCard(entries.size(), byAccount.size() + (loose.isEmpty() ? 0 : 1), needSignIn), spaced(14.0f));

        if (entries.isEmpty()) {
            this.body.addView(emptyCard(), spaced(12.0f));
            return;
        }

        // The account the screen was opened from comes first, then the rest in list order.
        if (focusAccountId != null) {
            Account focus = findAccount(accounts, focusAccountId);
            if (focus != null) {
                this.body.addView(section(focus, byAccount.get(focus.id)));
            }
        }
        for (Account account : accounts) {
            if (account.id.equals(focusAccountId) || !byAccount.containsKey(account.id)) {
                continue;
            }
            this.body.addView(section(account, byAccount.get(account.id)));
        }
        if (!loose.isEmpty()) {
            this.body.addView(looseSection(loose));
        }
        this.body.addView(footer(), spaced(0.0f, 8.0f));
    }

    private View summaryCard(int codes, int accountCount, int needSignIn) {
        LinearLayout card = cardLayout(16.0f);
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout stats = new LinearLayout(this);
        stats.setOrientation(LinearLayout.VERTICAL);
        stats.addView(Ui.text(this, getString(R.string.auth_summary, codes, accountCount), 15.0f, R.color.text, true));
        if (needSignIn > 0) {
            TextView warn = Ui.text(this, getString(R.string.auth_needs_sign_in, needSignIn), 12.0f, R.color.danger, true);
            LinearLayout.LayoutParams warnParams = new LinearLayout.LayoutParams(-2, -2);
            warnParams.topMargin = Ui.dp(this, 2.0f);
            stats.addView(warn, warnParams);
        }
        top.addView(stats, new LinearLayout.LayoutParams(0, -2, 1.0f));
        this.countdownText = Ui.text(this, "", 12.0f, R.color.muted, true);
        top.addView(this.countdownText);
        card.addView(top, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackground(Ui.shape(Ui.color(this, R.color.chip), Ui.dp(this, 3.0f)));
        this.barFill = new View(this);
        this.barFill.setBackground(Ui.shape(Ui.color(this, R.color.primary), Ui.dp(this, 3.0f)));
        this.barRest = new View(this);
        bar.addView(this.barFill, new LinearLayout.LayoutParams(0, -1, Totp.STEP_SECONDS));
        bar.addView(this.barRest, new LinearLayout.LayoutParams(0, -1, 0.0f));
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(-1, Ui.dp(this, 4.0f));
        barParams.topMargin = Ui.dp(this, 12.0f);
        card.addView(bar, barParams);
        return card;
    }

    private View section(Account account, List<AuthStore.Entry> entries) {
        LinearLayout section = new LinearLayout(this);
        section.setOrientation(LinearLayout.VERTICAL);
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = Ui.text(this, account.name, 14.0f, R.color.text, true);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        head.addView(name, new LinearLayout.LayoutParams(0, -2, 1.0f));
        if (!account.signedIn()) {
            head.addView(statusPill(getString(R.string.auth_signin_needed), R.color.danger));
        }
        section.addView(head, spaced(8.0f, 2.0f));
        if (entries == null || entries.isEmpty()) {
            section.addView(hintCard(getString(R.string.auth_group_empty)), spaced(10.0f));
            return section;
        }
        for (AuthStore.Entry entry : entries) {
            section.addView(entryCard(entry), spaced(10.0f));
        }
        return section;
    }

    private View looseSection(List<AuthStore.Entry> entries) {
        LinearLayout section = new LinearLayout(this);
        section.setOrientation(LinearLayout.VERTICAL);
        TextView head = Ui.text(this, getString(R.string.auth_group_unlinked), 14.0f, R.color.muted, true);
        section.addView(head, spaced(8.0f, 2.0f));
        for (AuthStore.Entry entry : entries) {
            section.addView(entryCard(entry), spaced(10.0f));
        }
        return section;
    }

    private View entryCard(AuthStore.Entry entry) {
        LinearLayout card = cardLayout(14.0f);
        card.setOrientation(LinearLayout.VERTICAL);
        TextView label = Ui.text(this, entry.label == null || entry.label.isEmpty() ? getString(R.string.auth_no_name) : entry.label, 13.0f, R.color.muted, true);
        label.setSingleLine(true);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(label);
        TextView code = Ui.text(this, "--- ---", 26.0f, R.color.primary_text, true);
        code.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        code.setLetterSpacing(0.06f);
        LinearLayout.LayoutParams codeParams = new LinearLayout.LayoutParams(-2, -2);
        codeParams.topMargin = Ui.dp(this, 4.0f);
        card.addView(code, codeParams);
        Row row = new Row(entry, code);
        this.rows.add(row);
        card.setOnClickListener(view -> copy(row));
        card.setOnLongClickListener(view -> {
            confirmDelete(entry);
            return true;
        });
        Ui.pressFeedback(card);
        return card;
    }

    private View emptyCard() {
        LinearLayout card = cardLayout(22.0f);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        ImageButton icon = Ui.iconButton(this, R.drawable.ic_shield, R.string.auth_title, R.color.primary);
        icon.setClickable(false);
        card.addView(icon);
        TextView title = Ui.text(this, getString(R.string.auth_empty_title), 17.0f, R.color.text, true);
        title.setGravity(Gravity.CENTER_HORIZONTAL);
        card.addView(title, spaced(10.0f));
        TextView text = Ui.text(this, getString(R.string.auth_empty), 14.0f, R.color.muted, false);
        text.setGravity(Gravity.CENTER_HORIZONTAL);
        card.addView(text, spaced(6.0f));
        TextView add = Ui.primaryButton(this, getString(R.string.auth_add), R.color.primary);
        add.setOnClickListener(view -> showEditor());
        LinearLayout.LayoutParams addParams = new LinearLayout.LayoutParams(-1, Ui.dp(this, 46.0f));
        addParams.topMargin = Ui.dp(this, 16.0f);
        card.addView(add, addParams);
        return card;
    }

    private View hintCard(String text) {
        LinearLayout card = cardLayout(14.0f);
        card.addView(Ui.text(this, text, 13.0f, R.color.muted, false));
        return card;
    }

    private TextView footer() {
        TextView tip = Ui.text(this, getString(R.string.auth_tip), 12.0f, R.color.muted, false);
        tip.setGravity(Gravity.CENTER_HORIZONTAL);
        return tip;
    }

    private TextView statusPill(String text, int colorRes) {
        TextView pill = Ui.text(this, text, 11.0f, colorRes, true);
        int padH = Ui.dp(this, 8.0f);
        int padV = Ui.dp(this, 3.0f);
        pill.setPadding(padH, padV, padH, padV);
        pill.setBackground(Ui.shape(Ui.color(this, colorRes) & 0x22FFFFFF, Ui.dp(this, 10.0f)));
        return pill;
    }

    /** Updates every shown code when the 30-second period changes, and moves the countdown. */
    private void refreshCodes() {
        long now = System.currentTimeMillis();
        for (Row row : rows) {
            // Each entry has its own period (30 s by default, or the period from its otpauth link).
            long step = now / 1000L / row.entry.period;
            if (step != row.step) {
                row.step = step;
                try {
                    row.current = row.entry.code(now);
                    row.code.setText(group(row.current));
                } catch (Exception e) {
                    row.current = null;
                    row.code.setText("--- ---");
                }
            }
        }
        int left = Totp.secondsLeft(now);
        if (countdownText != null) {
            countdownText.setText(getString(R.string.auth_refresh, left));
            countdownText.setTextColor(Ui.color(this, left <= WARN_SECONDS ? R.color.danger : R.color.muted));
        }
        if (barFill != null) {
            ((LinearLayout.LayoutParams) barFill.getLayoutParams()).weight = left;
            ((LinearLayout.LayoutParams) barRest.getLayoutParams()).weight = Totp.STEP_SECONDS - left;
            barFill.requestLayout();
            boolean nowWarning = left <= WARN_SECONDS;
            if (nowWarning != warning) {
                warning = nowWarning;
                barFill.setBackground(Ui.shape(Ui.color(this, nowWarning ? R.color.danger : R.color.primary), Ui.dp(this, 3.0f)));
            }
        }
    }

    private void copy(Row row) {
        if (row.current == null) {
            return;
        }
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            ClipData clip = ClipData.newPlainText("code", row.current);
            if (Build.VERSION.SDK_INT >= 33) {
                // Keeps the code out of the clipboard preview and clipboard-sync suggestions (Android 13+)
                PersistableBundle flags = new PersistableBundle();
                flags.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true);
                clip.getDescription().setExtras(flags);
            }
            clipboard.setPrimaryClip(clip);
            this.copiedCode = row.current;
            this.handler.removeCallbacks(this.clearCopied);
            this.handler.postDelayed(this.clearCopied, CLIPBOARD_CLEAR_MS);
        }
        Toast.makeText(this, R.string.auth_copied, Toast.LENGTH_SHORT).show();
    }

    /** Empties the clipboard about 30 seconds after a copy, but only while it still holds that same code. */
    private void clearCopiedCode() {
        String code = this.copiedCode;
        this.copiedCode = null;
        if (code == null) {
            return;
        }
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null || !clipboard.hasPrimaryClip()) {
            return;
        }
        ClipData current = clipboard.getPrimaryClip();
        if (current == null || current.getItemCount() == 0 || current.getItemAt(0).getText() == null) {
            return;
        }
        if (code.equals(current.getItemAt(0).getText().toString())) {
            clipboard.setPrimaryClip(ClipData.newPlainText("", ""));
        }
    }

    /** Adds an entry: label, setup key and the account it belongs to. The key is never shown again. */
    private void showEditor() {
        final List<Account> accounts = AccountStore.get(this).all();
        LinearLayout box = dialogBox();
        box.addView(Ui.text(this, getString(R.string.auth_add_title), 19.0f, R.color.text, true));

        final EditText label = field(getString(R.string.auth_label_hint), InputType.TYPE_CLASS_TEXT);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(-1, -2);
        labelParams.topMargin = Ui.dp(this, 14.0f);
        box.addView(label, labelParams);

        final EditText secret = field(getString(R.string.auth_secret_hint),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        secret.setTypeface(Typeface.MONOSPACE);
        LinearLayout.LayoutParams secretParams = new LinearLayout.LayoutParams(-1, -2);
        secretParams.topMargin = Ui.dp(this, 10.0f);
        box.addView(secret, secretParams);

        List<String> names = new ArrayList<>();
        names.add(getString(R.string.auth_no_account));
        int preselect = NO_ACCOUNT;
        for (int i = 0; i < accounts.size(); i++) {
            names.add(accounts.get(i).name);
            if (accounts.get(i).id.equals(focusAccountId)) {
                preselect = i + 1;
            }
        }
        final Spinner account = new Spinner(this);
        account.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, names));
        account.setSelection(preselect);
        LinearLayout.LayoutParams spinnerParams = new LinearLayout.LayoutParams(-1, -2);
        spinnerParams.topMargin = Ui.dp(this, 10.0f);
        box.addView(account, spinnerParams);

        LinearLayout buttons = buttonRow();
        final TextView cancel = Ui.textButton(this, getString(R.string.cancel), R.color.muted);
        final TextView save = Ui.primaryButton(this, getString(R.string.save), R.color.primary);
        buttons.addView(cancel);
        buttons.addView(save);
        box.addView(buttons);

        final Dialog modal = Ui.modal(this, box);
        cancel.setOnClickListener(view -> modal.dismiss());
        save.setOnClickListener(view -> {
            String typed = secret.getText().toString().trim();
            Totp.Spec spec = Totp.parseUri(typed);
            if (spec == null) {
                spec = new Totp.Spec();
                spec.secret = typed;
            }
            if (!Totp.validSecret(spec.secret)) {
                Toast.makeText(this, R.string.auth_invalid, Toast.LENGTH_SHORT).show();
                return;
            }
            String name = label.getText().toString().trim();
            if (name.isEmpty()) {
                name = !spec.issuer.isEmpty() ? spec.issuer : !spec.label.isEmpty() ? spec.label : getString(R.string.auth_no_name);
            }
            int index = account.getSelectedItemPosition();
            String accountId = index <= NO_ACCOUNT ? "" : accounts.get(index - 1).id;
            if (!AuthStore.add(this, accountId, name, spec)) {
                Toast.makeText(this, R.string.auth_save_failed, Toast.LENGTH_SHORT).show();
                return;
            }
            modal.dismiss();
            reload();
        });
        modal.show();
        label.requestFocus();
    }

    private void confirmDelete(final AuthStore.Entry entry) {
        LinearLayout box = dialogBox();
        box.addView(Ui.text(this, getString(R.string.auth_delete_title), 19.0f, R.color.text, true));
        TextView desc = Ui.text(this, getString(R.string.auth_delete_body, entry.label), 14.0f, R.color.muted, false);
        LinearLayout.LayoutParams descParams = new LinearLayout.LayoutParams(-1, -2);
        descParams.topMargin = Ui.dp(this, 8.0f);
        box.addView(desc, descParams);

        LinearLayout buttons = buttonRow();
        final TextView cancel = Ui.textButton(this, getString(R.string.cancel), R.color.muted);
        final TextView delete = Ui.primaryButton(this, getString(R.string.auth_delete), R.color.danger);
        buttons.addView(cancel);
        buttons.addView(delete);
        box.addView(buttons);

        final Dialog modal = Ui.modal(this, box);
        cancel.setOnClickListener(view -> modal.dismiss());
        delete.setOnClickListener(view -> {
            AuthStore.remove(this, entry.id);
            modal.dismiss();
            reload();
        });
        modal.show();
    }

    private static Account findAccount(List<Account> accounts, String id) {
        if (id == null) {
            return null;
        }
        for (Account account : accounts) {
            if (id.equals(account.id)) {
                return account;
            }
        }
        return null;
    }

    private static String group(String code) {
        if (code == null || code.length() != 6) {
            return code;
        }
        return code.substring(0, 3) + " " + code.substring(3);
    }

    private EditText field(String hint, int inputType) {
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setHint(hint);
        field.setHintTextColor(Ui.color(this, R.color.muted));
        field.setTextColor(Ui.color(this, R.color.text));
        field.setTextSize(16.0f);
        field.setInputType(inputType);
        int padH = Ui.dp(this, 14.0f);
        field.setPadding(padH, Ui.dp(this, 12.0f), padH, Ui.dp(this, 12.0f));
        field.setBackground(Ui.card(this, 14.0f));
        return field;
    }

    private LinearLayout dialogBox() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 20.0f);
        box.setPadding(pad, pad, pad, Ui.dp(this, 16.0f));
        return box;
    }

    private LinearLayout buttonRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.END);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = Ui.dp(this, 16.0f);
        row.setLayoutParams(params);
        return row;
    }

    private LinearLayout cardLayout(float padDp) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.card(this, 18.0f));
        int pad = Ui.dp(this, padDp);
        card.setPadding(pad, pad, pad, pad);
        return card;
    }

    private LinearLayout.LayoutParams spaced(float bottomDp) {
        return spaced(bottomDp, 0.0f);
    }

    private LinearLayout.LayoutParams spaced(float bottomDp, float topDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = Ui.dp(this, bottomDp);
        params.topMargin = Ui.dp(this, topDp);
        return params;
    }

}
