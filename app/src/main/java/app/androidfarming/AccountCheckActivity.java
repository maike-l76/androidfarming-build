package app.androidfarming;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Lists every saved login with its last check result, and starts a new check in the background. */
public class AccountCheckActivity extends BaseActivity {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private LinearLayout list;
    private TextView button;
    private TextView hint;
    /** Keeps the list refreshing for a little while after a check starts, even before the service flag is set. */
    private int ticksLeft;
    private static final int REQ_PIN_REMOVE = 4311;
    /** The account waiting for the app PIN before it is removed. */
    private Account pendingRemove;

    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            render();
            boolean running = AccountCheck.running(AccountCheckActivity.this);
            if (running || --ticksLeft > 0) {
                ui.postDelayed(this, 1000L);
            }
        }
    };

    @Override
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        setContentView(buildUi());
    }

    @Override
    public void onResume() {
        super.onResume();
        ui.removeCallbacks(refresh);
        ui.post(refresh);
    }

    @Override
    public void onPause() {
        ui.removeCallbacks(refresh);
        super.onPause();
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.color.bg));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(Ui.dp(this, 10.0f), 0, Ui.dp(this, 10.0f), 0);
        ImageButton back = Ui.iconButton(this, R.drawable.ic_back, R.string.back, R.color.text);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                finish();
            }
        });
        top.addView(back);
        top.addView(Ui.text(this, getString(R.string.account_check), 20.0f, R.color.text, true));
        root.addView(top, new LinearLayout.LayoutParams(-1, Ui.dp(this, 56.0f)));

        ScrollView scroll = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 16.0f);
        body.setPadding(pad, Ui.dp(this, 8.0f), pad, pad);

        hint = Ui.text(this, "", 13.0f, R.color.muted, false);
        body.addView(hint);

        button = Ui.primaryButton(this, getString(R.string.account_check_start), R.color.primary);
        button.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                startCheck();
            }
        });
        LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(-1, -2);
        buttonParams.topMargin = Ui.dp(this, 12.0f);
        buttonParams.bottomMargin = Ui.dp(this, 16.0f);
        body.addView(button, buttonParams);

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        body.addView(list, new LinearLayout.LayoutParams(-1, -2));

        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        return root;
    }

    private void startCheck() {
        if (AccountCheck.running(this)) {
            return;
        }
        ticksLeft = 60;
        startService(new Intent(this, AccountCheckService.class));
        ui.removeCallbacks(refresh);
        ui.post(refresh);
    }

    private void render() {
        boolean running = AccountCheck.running(this);
        button.setEnabled(!running);
        button.setAlpha(running ? 0.5f : 1.0f);
        button.setText(running ? R.string.account_check_running : R.string.account_check_start);
        if (running && AccountCheck.progressTotal(this) > 0) {
            hint.setText(getString(R.string.account_check_progress, AccountCheck.progressDone(this), AccountCheck.progressTotal(this)));
        } else {
            hint.setText(running ? R.string.account_check_running : R.string.account_check_hint);
        }

        list.removeAllViews();
        List<Account> accounts = new ArrayList<>();
        for (Account account : AccountStore.get(this).all()) {
            if (!account.isPage()) {
                accounts.add(account);
            }
        }
        if (accounts.isEmpty()) {
            list.addView(Ui.text(this, getString(R.string.account_check_none), 14.0f, R.color.muted, false));
            return;
        }
        // Broken accounts come first: Repair brings the login back to normal, Remove deletes the account.
        List<Account> problems = new ArrayList<>();
        int active = 0;
        int unchecked = 0;
        for (Account account : accounts) {
            String status = AccountCheck.status(this, account.id);
            if (isProblem(status)) {
                problems.add(account);
            } else if (AccountCheck.ACTIVE.equals(status)) {
                active++;
            } else if (status == null) {
                unchecked++;
            }
        }
        list.addView(Ui.text(this, getString(R.string.account_check_summary, accounts.size(), active, problems.size(), unchecked),
                13.0f, R.color.muted, false), summaryParams());
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(-1, -2);
        titleParams.bottomMargin = Ui.dp(this, 8.0f);
        if (!problems.isEmpty()) {
            list.addView(Ui.sectionTitle(this, getString(R.string.account_check_problem_list, problems.size())), titleParams);
            for (Account account : problems) {
                list.addView(problemCard(account));
            }
        }
        // Everything else: active accounts first, then the ones not checked yet.
        List<Account> rest = new ArrayList<>();
        for (Account account : accounts) {
            if (!problems.contains(account)) {
                rest.add(account);
            }
        }
        Collections.sort(rest, new Comparator<Account>() {
            @Override
            public int compare(Account x, Account y) {
                return rank(AccountCheck.status(AccountCheckActivity.this, x.id)) - rank(AccountCheck.status(AccountCheckActivity.this, y.id));
            }
        });
        list.addView(Ui.sectionTitle(this, getString(R.string.account_check_all_title, rest.size())), titleParams);
        for (Account account : rest) {
            list.addView(card(account));
        }
    }

    private LinearLayout.LayoutParams summaryParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = Ui.dp(this, 12.0f);
        return params;
    }

    /** Sort order in the list: active first, then accounts not checked yet, then the rest. */
    private static int rank(String status) {
        if (AccountCheck.ACTIVE.equals(status)) {
            return 0;
        }
        return status == null ? 1 : 2;
    }

    private static boolean isProblem(String status) {
        return AccountCheck.CHECKPOINT.equals(status)
                || AccountCheck.SUSPENDED.equals(status)
                || AccountCheck.LOGGED_OUT.equals(status);
    }

    private View problemCard(final Account account) {
        String status = AccountCheck.status(this, account.id);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 14.0f);
        row.setPadding(pad, Ui.dp(this, 12.0f), pad, Ui.dp(this, 12.0f));
        row.setBackground(Ui.card(this, Ui.RADIUS_M));

        String name = account.name == null || account.name.isEmpty() ? getString(R.string.account_check_unnamed) : account.name;
        row.addView(Ui.text(this, name, 15.0f, R.color.text, true));

        TextView statusText = Ui.text(this, AccountCheck.label(this, status), 13.0f, colorOf(status), false);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(-1, -2);
        statusParams.topMargin = Ui.dp(this, 4.0f);
        row.addView(statusText, statusParams);

        TextView repair = Ui.primaryButton(this, getString(R.string.account_check_repair), R.color.primary);
        repair.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                repair(account);
            }
        });
        TextView remove = Ui.primaryButton(this, getString(R.string.remove), R.color.danger);
        remove.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                confirmRemove(account);
            }
        });
        List<View> buttons = new ArrayList<>();
        String problem = AccountCheck.status(this, account.id);
        if (AccountCheck.SUSPENDED.equals(problem) || AccountCheck.CHECKPOINT.equals(problem)) {
            TextView openButton = Ui.tonalButton(this, getString(R.string.open_account));
            openButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    Browsers.open(AccountCheckActivity.this, account);
                }
            });
            buttons.add(openButton);
        }
        buttons.add(repair);
        buttons.add(remove);
        row.addView(actionRow(buttons));

        LinearLayout.LayoutParams outer = new LinearLayout.LayoutParams(-1, -2);
        outer.bottomMargin = Ui.dp(this, 10.0f);
        row.setLayoutParams(outer);
        return row;
    }

    /**
     * Brings a broken account back to normal: its last working login is restored when there is one,
     * and its problem result is cleared, so it is used in Follow runs again and checked on the next run.
     */
    private void repair(Account account) {
        AccountStore.get(this).restoreGoodSession(account.id);
        AccountCheck.clear(this, account.id);
        render();
    }

    /** A row of buttons of equal width, spaced apart. */
    private View actionRow(List<View> views) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (int k = 0; k < views.size(); k++) {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, Ui.dp(this, 44.0f), 1.0f);
            params.topMargin = Ui.dp(this, 10.0f);
            if (k > 0) {
                params.leftMargin = Ui.dp(this, 8.0f);
            }
            row.addView(views.get(k), params);
        }
        return row;
    }

    /** Same confirmation as the Accounts list: it names the pages that go with the account. */
    private void confirmRemove(final Account account) {
        Dialogs.confirmRemove(this, account, new Runnable() {
            @Override
            public void run() {
                // Asks for the app PIN only when the user has set one.
                if (!AppLock.enabled(AccountCheckActivity.this)) {
                    removeNow(account);
                    return;
                }
                pendingRemove = account;
                try {
                    startActivityForResult(AppLock.pinIntent(AccountCheckActivity.this), REQ_PIN_REMOVE);
                } catch (Exception e) {
                    pendingRemove = null;
                }
            }
        });
    }

    /** Removes the account and its pages (AccountStore does both), then refreshes the list. */
    private void removeNow(Account account) {
        AccountStore.get(this).remove(account.id);
        render();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PIN_REMOVE) {
            Account account = pendingRemove;
            pendingRemove = null;
            if (resultCode == RESULT_OK && account != null) {
                removeNow(account);
            }
        }
    }

    private View card(Account account) {
        String status = AccountCheck.status(this, account.id);
        long when = AccountCheck.time(this, account.id);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 14.0f);
        row.setPadding(pad, Ui.dp(this, 12.0f), pad, Ui.dp(this, 12.0f));
        row.setBackground(Ui.card(this, Ui.RADIUS_M));

        String name = account.name == null || account.name.isEmpty() ? getString(R.string.account_check_unnamed) : account.name;
        row.addView(Ui.text(this, name, 15.0f, R.color.text, true));

        String line = AccountCheck.label(this, status);
        if (when > 0) {
            line = line + "  ·  " + android.text.format.DateFormat.format("dd MMM yyyy, HH:mm", when);
        }
        TextView statusText = Ui.text(this, line, 13.0f, colorOf(status), false);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = Ui.dp(this, 4.0f);
        row.addView(statusText, params);

        LinearLayout.LayoutParams outer = new LinearLayout.LayoutParams(-1, -2);
        outer.bottomMargin = Ui.dp(this, 10.0f);
        row.setLayoutParams(outer);
        return row;
    }

    private int colorOf(String status) {
        if (AccountCheck.ACTIVE.equals(status)) {
            return R.color.success;
        }
        if (AccountCheck.CHECKPOINT.equals(status)) {
            return R.color.warn;
        }
        if (AccountCheck.SUSPENDED.equals(status) || AccountCheck.LOGGED_OUT.equals(status) || AccountCheck.ERROR.equals(status)) {
            return R.color.danger;
        }
        return R.color.muted;
    }
}
