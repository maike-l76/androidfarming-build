package app.androidfarming;

import android.app.Activity;
import android.app.Dialog;
import android.content.DialogInterface;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/* loaded from: classes.dex */
final class Dialogs {

    /* loaded from: classes.dex */
    interface CountCallback {
        void onCount(int i);
    }

    /* loaded from: classes.dex */
    /* loaded from: classes.dex */
    interface PlatformCallback {
        void onPlatform(Platform platform);
    }

    private Dialogs() {
    }

    private static LinearLayout box(Activity activity) {
        LinearLayout linearLayout = new LinearLayout(activity);
        linearLayout.setOrientation(1);
        int dp = Ui.dp(activity, 24.0f);
        linearLayout.setPadding(dp, dp, dp, Ui.dp(activity, 12.0f));
        return linearLayout;
    }

    private static LinearLayout buttonRow(Activity activity) {
        LinearLayout linearLayout = new LinearLayout(activity);
        linearLayout.setOrientation(0);
        linearLayout.setGravity(8388629);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = Ui.dp(activity, 16.0f);
        linearLayout.setLayoutParams(layoutParams);
        return linearLayout;
    }

    public static void rename(Activity activity, final Account account, final boolean z, final Runnable runnable) {
        final AccountStore accountStore = AccountStore.get(activity);
        LinearLayout box = box(activity);
        box.addView(Ui.text(activity, activity.getString(z ? R.string.name_new_title : R.string.rename_title), 19.0f, R.color.text, true));
        final EditText editText = new EditText(activity);
        editText.setText(account.name);
        editText.setHint(R.string.name_hint);
        editText.setSingleLine(true);
        editText.setInputType(16385);
        editText.setImeOptions(6);
        editText.setFilters(new InputFilter[]{new InputFilter.LengthFilter(40)});
        editText.setTextSize(16.0f);
        editText.setTextColor(Ui.color(activity, R.color.text));
        editText.setHintTextColor(Ui.color(activity, R.color.muted));
        int dp = Ui.dp(activity, 14.0f);
        editText.setPadding(dp, Ui.dp(activity, 12.0f), dp, Ui.dp(activity, 12.0f));
        editText.setBackground(Ui.card(activity, 14.0f));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = Ui.dp(activity, 16.0f);
        box.addView(editText, layoutParams);
        LinearLayout buttonRow = buttonRow(activity);
        TextView textButton = Ui.textButton(activity, activity.getString(R.string.cancel), R.color.muted);
        TextView primaryButton = Ui.primaryButton(activity, activity.getString(R.string.save), R.color.primary);
        buttonRow.addView(textButton);
        buttonRow.addView(primaryButton);
        box.addView(buttonRow);
        final Dialog modal = Ui.modal(activity, box);
        final Runnable runnable2 = new Runnable() { // from class: app.androidfarming.Dialogs.1
            @Override // java.lang.Runnable
            public void run() {
                String trim = editText.getText().toString().trim();
                if (trim.length() > 0) {
                    account.name = trim;
                }
                account.named = true;
                accountStore.rename(account.id, account.name);
                modal.dismiss();
            }
        };
        primaryButton.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.Dialogs.2
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                runnable2.run();
            }
        });
        textButton.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.Dialogs.3
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                modal.cancel();
            }
        });
        editText.setOnEditorActionListener(new TextView.OnEditorActionListener() { // from class: app.androidfarming.Dialogs.4
            @Override // android.widget.TextView.OnEditorActionListener
            public boolean onEditorAction(TextView textView, int i, KeyEvent keyEvent) {
                runnable2.run();
                return true;
            }
        });
        modal.setOnDismissListener(new DialogInterface.OnDismissListener() { // from class: app.androidfarming.Dialogs.5
            @Override // android.content.DialogInterface.OnDismissListener
            public void onDismiss(DialogInterface dialogInterface) {
                if (z && !account.named) {
                    account.named = true;
                    accountStore.markNamed(account.id);
                }
                if (runnable != null) {
                    runnable.run();
                }
            }
        });
        if (modal.getWindow() != null) {
            modal.getWindow().setSoftInputMode(4);
        }
        modal.show();
        editText.requestFocus();
        editText.selectAll();
    }

    /** "26 Nov 2026, 06:20 PM" for a used account or page, or getString(R.string.dialog_never) when it has not been opened yet. */
    public static String lastUsedText(Activity activity, long time) {
        if (time <= 0) {
            return activity.getString(R.string.credentials_never);
        }
        return new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH).format(new Date(time));
    }

    /** How long ago: "just now", "5 min ago", "3 hr ago", "5 days ago". getString(R.string.dialog_never) when not used yet. */
    public static String lastLoginAgo(Activity activity, long time) {
        if (time <= 0) {
            return activity.getString(R.string.credentials_never);
        }
        long diff = Math.max(0L, System.currentTimeMillis() - time);
        long minutes = diff / 60000L;
        long hours = diff / 3600000L;
        long days = diff / 86400000L;
        if (minutes < 1) {
            return activity.getString(R.string.ago_now);
        }
        if (minutes < 60) {
            return activity.getString(R.string.ago_min, minutes);
        }
        if (hours < 24) {
            return activity.getString(R.string.ago_hr, hours);
        }
        return days == 1 ? activity.getString(R.string.ago_day_one) : activity.getString(R.string.ago_days, days);
    }

    /** A single-line text field styled like the rest of the dialogs. */
    private static EditText plainField(Activity activity, String value, int hintRes, int inputType) {
        EditText field = new EditText(activity);
        field.setText(value == null ? "" : value);
        field.setHint(hintRes);
        field.setSingleLine(true);
        field.setInputType(inputType);
        field.setTextSize(16.0f);
        field.setTextColor(Ui.color(activity, R.color.text));
        field.setHintTextColor(Ui.color(activity, R.color.muted));
        int pad = Ui.dp(activity, 14.0f);
        field.setPadding(pad, Ui.dp(activity, 12.0f), pad, Ui.dp(activity, 12.0f));
        field.setBackground(Ui.card(activity, 14.0f));
        return field;
    }

    /**
     * Shows the account's ID number, last-used time, phone, email and the password the user keeps.
     * Everything is stored only inside the encrypted accounts file (see AccountStore.setCredentials).
     * Callers must unlock the phone first (see MainActivity.askToUnlockCredentials).
     */
    public static void credentials(final Activity activity, final Account account, final Runnable runnable) {
        final AccountStore store = AccountStore.get(activity);
        LinearLayout box = box(activity);
        box.addView(Ui.text(activity, activity.getString(R.string.credentials_title), 19.0f, R.color.text, true));

        String idValue = account.isPage() ? account.pageId : account.userId;
        if (idValue == null || idValue.length() == 0) {
            idValue = activity.getString(R.string.credentials_no_id);
        }
        String idLabel = activity.getString(account.isPage() ? R.string.credentials_page_id : R.string.credentials_user_id);
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(-1, -2);
        gap.topMargin = Ui.dp(activity, 14.0f);
        box.addView(Ui.text(activity, idLabel + ": " + idValue, 16.0f, R.color.text, false), gap);

        LinearLayout.LayoutParams gap2 = new LinearLayout.LayoutParams(-1, -2);
        gap2.topMargin = Ui.dp(activity, 6.0f);
        box.addView(Ui.text(activity, activity.getString(R.string.credentials_last_used) + ": " + lastUsedText(activity, account.lastUsed), 14.0f, R.color.muted, false), gap2);

        final EditText phoneField = plainField(activity, account.phone, R.string.credentials_phone, InputType.TYPE_CLASS_PHONE);
        LinearLayout.LayoutParams phoneParams = new LinearLayout.LayoutParams(-1, -2);
        phoneParams.topMargin = Ui.dp(activity, 16.0f);
        box.addView(phoneField, phoneParams);

        final EditText emailField = plainField(activity, account.email, R.string.credentials_email, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        LinearLayout.LayoutParams emailParams = new LinearLayout.LayoutParams(-1, -2);
        emailParams.topMargin = Ui.dp(activity, 10.0f);
        box.addView(emailField, emailParams);

        final EditText passwordField = new EditText(activity);
        passwordField.setText(account.password == null ? "" : account.password);
        passwordField.setHint(R.string.credentials_password);
        passwordField.setSingleLine(true);
        passwordField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        passwordField.setTextSize(16.0f);
        passwordField.setTextColor(Ui.color(activity, R.color.text));
        passwordField.setHintTextColor(Ui.color(activity, R.color.muted));
        int pad = Ui.dp(activity, 14.0f);
        passwordField.setPadding(pad, Ui.dp(activity, 12.0f), pad, Ui.dp(activity, 12.0f));
        passwordField.setBackground(Ui.card(activity, 14.0f));
        LinearLayout.LayoutParams fieldParams = new LinearLayout.LayoutParams(-1, -2);
        fieldParams.topMargin = Ui.dp(activity, 10.0f);
        box.addView(passwordField, fieldParams);

        final TextView showToggle = Ui.textButton(activity, activity.getString(R.string.credentials_show), R.color.muted);
        final boolean[] visible = {false};
        showToggle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                visible[0] = !visible[0];
                passwordField.setInputType(InputType.TYPE_CLASS_TEXT
                        | (visible[0] ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD : InputType.TYPE_TEXT_VARIATION_PASSWORD));
                passwordField.setSelection(passwordField.getText().length());
                showToggle.setText(visible[0] ? R.string.credentials_hide : R.string.credentials_show);
            }
        });
        LinearLayout toggleRow = new LinearLayout(activity);
        toggleRow.setOrientation(0);
        toggleRow.setGravity(8388629);
        LinearLayout.LayoutParams toggleParams = new LinearLayout.LayoutParams(-1, -2);
        toggleParams.topMargin = Ui.dp(activity, 4.0f);
        toggleRow.addView(showToggle);
        box.addView(toggleRow, toggleParams);

        LinearLayout buttonRow = buttonRow(activity);
        TextView cancel = Ui.textButton(activity, activity.getString(R.string.cancel), R.color.muted);
        TextView save = Ui.primaryButton(activity, activity.getString(R.string.save), R.color.primary);
        buttonRow.addView(cancel);
        buttonRow.addView(save);
        box.addView(buttonRow);

        final Dialog modal = Ui.modal(activity, box);
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                String value = passwordField.getText().toString();
                String phone = phoneField.getText().toString();
                String email = emailField.getText().toString();
                store.setCredentials(account.id, phone, email, value);
                account.phone = phone.trim().length() == 0 ? null : phone.trim();
                account.email = email.trim().length() == 0 ? null : email.trim();
                account.password = value.length() == 0 ? null : value;
                modal.dismiss();
                if (runnable != null) {
                    runnable.run();
                }
            }
        });
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                modal.cancel();
            }
        });
        modal.show();
    }

    public static void confirmRemove(Activity activity, Account account, final Runnable runnable) {
        LinearLayout box = box(activity);
        box.addView(Ui.text(activity, activity.getString(R.string.remove_title), 19.0f, R.color.text, true));
        String bodyText = activity.getString(R.string.remove_body, new Object[]{account.name});
        if (!account.isPage()) {
            int pages = AccountStore.get(activity).pageCountOf(account.id);
            if (pages > 0) {
                bodyText += "\n\n" + pages + (pages == 1 ? " page" : " pages") + " of this account will be removed too.";
            }
        }
        TextView text = Ui.text(activity, bodyText, 15.0f, R.color.muted, false);
        text.setLineSpacing(0.0f, 1.2f);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = Ui.dp(activity, 10.0f);
        box.addView(text, layoutParams);
        LinearLayout buttonRow = buttonRow(activity);
        TextView textButton = Ui.textButton(activity, activity.getString(R.string.cancel), R.color.muted);
        TextView primaryButton = Ui.primaryButton(activity, activity.getString(R.string.remove), R.color.danger);
        buttonRow.addView(textButton);
        buttonRow.addView(primaryButton);
        box.addView(buttonRow);
        final Dialog modal = Ui.modal(activity, box);
        textButton.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.Dialogs.6
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                modal.dismiss();
            }
        });
        primaryButton.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.Dialogs.7
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                modal.dismiss();
                runnable.run();
            }
        });
        modal.show();
    }

    /** Simple title + text + Cancel/OK dialog. */
    public static void confirm(Activity activity, int titleRes, String body, int okRes, final Runnable ok) {
        LinearLayout box = box(activity);
        box.addView(Ui.text(activity, activity.getString(titleRes), 19.0f, R.color.text, true));
        TextView text = Ui.text(activity, body, 15.0f, R.color.muted, false);
        text.setLineSpacing(0.0f, 1.2f);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = Ui.dp(activity, 10.0f);
        box.addView(text, layoutParams);
        LinearLayout buttonRow = buttonRow(activity);
        TextView textButton = Ui.textButton(activity, activity.getString(R.string.cancel), R.color.muted);
        TextView primaryButton = Ui.primaryButton(activity, activity.getString(okRes), R.color.primary);
        buttonRow.addView(textButton);
        buttonRow.addView(primaryButton);
        box.addView(buttonRow);
        final Dialog modal = Ui.modal(activity, box);
        textButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                modal.dismiss();
            }
        });
        primaryButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                modal.dismiss();
                ok.run();
            }
        });
        modal.show();
    }


    public static void language(final Activity activity, final Runnable runnable) {
        LinearLayout box = box(activity);
        char c = 1;
        box.addView(Ui.text(activity, activity.getString(R.string.choose_language), 19.0f, R.color.text, true));
        final Dialog[] dialogArr = new Dialog[1];
        final String lang = Prefs.lang(activity);
        String[][] strArr = {new String[]{"bn", "বাংলা"}, new String[]{"en", "English"}};
        int i = 2;
        for (int i2 = 0; i2 < i; i2++) {
            final String[] strArr2 = strArr[i2];
            LinearLayout linearLayout = new LinearLayout(activity);
            linearLayout.setOrientation(0);
            linearLayout.setGravity(16);
            linearLayout.setPadding(Ui.dp(activity, 14.0f), 0, Ui.dp(activity, 10.0f), 0);
            linearLayout.setBackground(Ui.ripple(activity, null, 14.0f));
            linearLayout.addView(Ui.text(activity, strArr2[c], 17.0f, R.color.text, strArr2[0].equals(lang)), new LinearLayout.LayoutParams(0, -2, 1.0f));
            if (strArr2[0].equals(lang)) {
                linearLayout.addView(Ui.icon(activity, R.drawable.ic_check, 22, R.color.primary_text));
            }
            linearLayout.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.Dialogs.8
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    dialogArr[0].dismiss();
                    if (!strArr2[0].equals(lang)) {
                        LocaleHelper.change(activity, strArr2[0]);
                        runnable.run();
                    }
                }
            });
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, Ui.dp(activity, 52.0f));
            layoutParams.topMargin = Ui.dp(activity, 6.0f);
            box.addView(linearLayout, layoutParams);
            c = 1;
            i = 2;
        }
        dialogArr[0] = Ui.modal(activity, box);
        dialogArr[0].show();
    }

    public static void pickPlatform(Activity activity, final PlatformCallback platformCallback) {
        LinearLayout box = box(activity);
        int i = 1;
        box.addView(Ui.text(activity, activity.getString(R.string.pick_platform_title), 19.0f, R.color.text, true));
        int i2 = 0;
        View text = Ui.text(activity, activity.getString(R.string.pick_platform_sub), 13.0f, R.color.muted, false);
        int i3 = -2;
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
        layoutParams.topMargin = Ui.dp(activity, 4.0f);
        box.addView(text, layoutParams);
        final Dialog[] dialogArr = new Dialog[1];
        List<Platform> all = Platform.all();
        LinearLayout linearLayout = null;
        for (int i4 = 0; i4 < all.size(); i4++) {
            final Platform platform = all.get(i4);
            if (i4 % 2 == 0) {
                linearLayout = new LinearLayout(activity);
                linearLayout.setOrientation(i2);
                LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-1, i3);
                layoutParams2.topMargin = Ui.dp(activity, 10.0f);
                box.addView(linearLayout, layoutParams2);
            }
            LinearLayout linearLayout2 = new LinearLayout(activity);
            linearLayout2.setOrientation(i2);
            linearLayout2.setGravity(16);
            linearLayout2.setClickable(true);
            linearLayout2.setPadding(Ui.dp(activity, 10.0f), Ui.dp(activity, 10.0f), Ui.dp(activity, 10.0f), Ui.dp(activity, 10.0f));
            linearLayout2.setBackground(Ui.ripple(activity, Ui.card(activity, 16.0f), 16.0f));
            TextView text2 = Ui.text(activity, platform.initial(), 16.0f, R.color.text, true);
            text2.setTextColor(-1);
            text2.setGravity(17);
            text2.setBackground(Ui.shape(platform.color, Ui.dp(activity, 20.0f)));
            linearLayout2.addView(text2, new LinearLayout.LayoutParams(Ui.dp(activity, 36.0f), Ui.dp(activity, 36.0f)));
            TextView text3 = Ui.text(activity, platform.name, 14.0f, R.color.text, true);
            text3.setSingleLine(true);
            text3.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(0, -2, 1.0f);
            layoutParams3.leftMargin = Ui.dp(activity, 10.0f);
            linearLayout2.addView(text3, layoutParams3);
            linearLayout2.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.Dialogs.9
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    dialogArr[0].dismiss();
                    platformCallback.onPlatform(platform);
                }
            });
            LinearLayout.LayoutParams layoutParams4 = new LinearLayout.LayoutParams(0, -2, 1.0f);
            if (i4 % 2 == 0) {
                layoutParams4.rightMargin = Ui.dp(activity, 5.0f);
            } else {
                layoutParams4.leftMargin = Ui.dp(activity, 5.0f);
            }
            linearLayout.addView(linearLayout2, layoutParams4);
            i2 = 0;
            i3 = -2;
            i = 1;
        }
        if (all.size() % 2 == i) {
            LinearLayout.LayoutParams layoutParams5 = new LinearLayout.LayoutParams(i2, i, 1.0f);
            layoutParams5.leftMargin = Ui.dp(activity, 5.0f);
            linearLayout.addView(new View(activity), layoutParams5);
        }
        TextView textButton = Ui.textButton(activity, activity.getString(R.string.cancel), R.color.muted);
        LinearLayout buttonRow = buttonRow(activity);
        buttonRow.addView(textButton);
        box.addView(buttonRow);
        dialogArr[i2] = Ui.modal(activity, box);
        textButton.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.Dialogs.10
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                dialogArr[0].cancel();
            }
        });
        dialogArr[i2].show();
    }

    private static EditText field(Activity activity, String str, int i) {
        EditText editText = new EditText(activity);
        editText.setHint(str);
        editText.setSingleLine(true);
        editText.setInputType(i);
        editText.setTextSize(16.0f);
        editText.setTextColor(Ui.color(activity, R.color.text));
        editText.setHintTextColor(Ui.color(activity, R.color.muted));
        int dp = Ui.dp(activity, 14.0f);
        editText.setPadding(dp, Ui.dp(activity, 12.0f), dp, Ui.dp(activity, 12.0f));
        editText.setBackground(Ui.card(activity, 14.0f));
        return editText;
    }

    public static void floatCount(final Activity activity, int i, final CountCallback countCallback) {
        LinearLayout box = box(activity);
        box.addView(Ui.text(activity, activity.getString(R.string.dialog_float_title), 19.0f, R.color.text, true));
        View text = Ui.text(activity, (i > 0 ? i + " pages to float. " : "") + activity.getString(R.string.dialog_float_hint), 14.0f, R.color.muted, false);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = Ui.dp(activity, 8.0f);
        box.addView(text, layoutParams);
        final EditText field = field(activity, "1-16", 2);
        field.setText(String.valueOf(Prefs.floatMax(activity)));
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2)});
        field.setImeOptions(6);
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-1, -2);
        layoutParams2.topMargin = Ui.dp(activity, 14.0f);
        box.addView(field, layoutParams2);
        LinearLayout buttonRow = buttonRow(activity);
        TextView textButton = Ui.textButton(activity, activity.getString(R.string.cancel), R.color.muted);
        TextView primaryButton = Ui.primaryButton(activity, activity.getString(R.string.dialog_start), R.color.primary);
        buttonRow.addView(textButton);
        buttonRow.addView(primaryButton);
        box.addView(buttonRow);
        final Dialog modal = Ui.modal(activity, box);
        final Runnable runnable = new Runnable() { // from class: app.androidfarming.Dialogs.13
            @Override // java.lang.Runnable
            public void run() {
                int i2;
                try {
                    i2 = Integer.parseInt(field.getText().toString().trim());
                } catch (Exception e) {
                    i2 = 0;
                }
                if (i2 < 1 || i2 > 16) {
                    Toast.makeText(activity, activity.getString(R.string.dialog_range_err), 0).show();
                    return;
                }
                Prefs.setFloatMax(activity, i2);
                modal.dismiss();
                countCallback.onCount(i2);
            }
        };
        primaryButton.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.Dialogs.14
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                runnable.run();
            }
        });
        textButton.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.Dialogs.15
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                modal.cancel();
            }
        });
        field.setOnEditorActionListener(new TextView.OnEditorActionListener() { // from class: app.androidfarming.Dialogs.16
            @Override // android.widget.TextView.OnEditorActionListener
            public boolean onEditorAction(TextView textView, int i2, KeyEvent keyEvent) {
                runnable.run();
                return true;
            }
        });
        if (modal.getWindow() != null) {
            modal.getWindow().setSoftInputMode(4);
        }
        modal.show();
        field.requestFocus();
        field.selectAll();
    }
}
