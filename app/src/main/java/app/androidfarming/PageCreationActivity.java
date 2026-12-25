package app.androidfarming;

import android.app.AlertDialog;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;

/** Lightweight page setup: choose a name and the signed-in Facebook account. */
public final class PageCreationActivity extends BaseActivity {
    private AccountStore store;
    private EditText name;
    private TextView accountButton;
    private Account selected;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        store = AccountStore.get(this);
        setContentView(buildUi());
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.color.bg));

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 16), Ui.dp(this, 6));
        TextView back = Ui.textButton(this, "‹ Back", R.color.text);
        back.setOnClickListener(v -> finish());
        header.addView(back);
        TextView title = Ui.text(this, "Page Creation", 20, R.color.text, true);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(header, new LinearLayout.LayoutParams(-1, Ui.dp(this, 52)));
        root.addView(Ui.divider(this));

        ScrollView scroll = new ScrollView(this);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.sidePad(this, 18);
        form.setPadding(pad, Ui.dp(this, 14), pad, Ui.dp(this, 18));
        form.addView(Ui.text(this, "Prepare a page", 17, R.color.text, true));
        form.addView(Ui.text(this, "Enter a page name and choose its Facebook account. Add profile or cover photos directly on Facebook when needed.",
                13, R.color.muted, false), lp(-1, -2, 0, 5, 0, 16));

        form.addView(Ui.text(this, "Page name", 14, R.color.text, true));
        name = new EditText(this);
        name.setSingleLine(true);
        name.setHint("Enter page name");
        name.setTextColor(Ui.color(this, R.color.text));
        name.setHintTextColor(Ui.color(this, R.color.muted));
        name.setTextSize(16);
        name.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
        name.setBackground(Ui.card(this, 8));
        form.addView(name, lp(-1, Ui.dp(this, 48), 0, 6, 0, 14));

        form.addView(Ui.text(this, "Facebook account", 14, R.color.text, true));
        accountButton = Ui.tonalButton(this, "Select one signed-in account");
        accountButton.setOnClickListener(v -> chooseAccount());
        form.addView(accountButton, lp(-1, Ui.dp(this, 46), 0, 6, 0, 18));

        TextView create = Ui.primaryButton(this, "Continue to Facebook", R.color.primary);
        create.setOnClickListener(v -> launch());
        form.addView(create, lp(-1, Ui.dp(this, 50), 0, 0, 0, 0));

        scroll.addView(form);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        return root;
    }

    private void chooseAccount() {
        List<Account> choices = new ArrayList<>();
        for (Account account : store.all()) {
            if (account.plat() == Platform.FACEBOOK && !account.isPage() && account.signedIn()
                    && !account.disabled && !store.pagesBlocked(account)) {
                choices.add(account);
            }
        }
        if (choices.isEmpty()) {
            new AlertDialog.Builder(this)
                    .setMessage("No eligible signed-in Facebook account. Sign in first.")
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }
        String[] labels = new String[choices.size()];
        for (int i = 0; i < choices.size(); i++) {
            labels[i] = choices.get(i).name == null ? "Facebook account" : choices.get(i).name;
        }
        new AlertDialog.Builder(this)
                .setTitle("Select one Facebook account")
                .setSingleChoiceItems(labels, -1, (dialog, which) -> {
                    selected = choices.get(which);
                    accountButton.setText(labels[which]);
                    dialog.dismiss();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void launch() {
        String value = name.getText().toString().trim();
        if (value.isEmpty()) {
            name.setError("Enter page name");
            name.requestFocus();
            return;
        }
        if (selected == null) {
            Toast.makeText(this, "Select one Facebook account", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!Browsers.openPageCreation(this, selected, value)) {
            Toast.makeText(this, "This account cannot be used. Select another account.", Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(this, "Facebook page creation opened.", Toast.LENGTH_SHORT).show();
        }
    }

    private LinearLayout.LayoutParams lp(int width, int height, int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(width, height);
        params.setMargins(Ui.dp(this, left), Ui.dp(this, top), Ui.dp(this, right), Ui.dp(this, bottom));
        return params;
    }
}
