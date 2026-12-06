package app.androidfarming;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.ScrollView;
import android.widget.Toast;

import java.util.List;
import org.json.JSONObject;

/** Admin panel, shown inside the main screen's Admin tab, the same way the Pages and Accounts tabs are shown. */
final class BotAdminView extends ScrollView {
    private static final int REQ_SMS = 9411;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private LinearLayout statsBox;
    private LinearLayout pendingBox;
    private TextView status;
    private TextView smsStatus;
    private TextView toggle;
    private EditText tokenField;
    private EditText adminField;
    private EditText groupField;
    private EditText supportField;
    private EditText minField;
    private final EditText[] numberFields = new EditText[3];
    private final boolean[] paymentFlags = new boolean[3];
    private final TextView[] typeButtons = new TextView[3];

    BotAdminView(Activity host) {
        super(host);
        setFillViewport(true);
        setVerticalScrollBarEnabled(false);
        addView(buildUi(), new LinearLayout.LayoutParams(-1, -2));
    }

    private Activity host() {
        return (Activity) getContext();
    }

    /** Called when the Admin tab is shown: reloads the figures and the status. */
    void activate() {
        refresh();
    }

    private LinearLayout buildUi() {
        LinearLayout body = new LinearLayout(getContext());
        body.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(getContext(), 16.0f);
        body.setPadding(pad, Ui.dp(getContext(), 8.0f), pad, Ui.dp(getContext(), 32.0f));

        // Status: one row with the bot state, SMS access, and a compact on/off button.
        LinearLayout statusCard = card();
        LinearLayout statusRow = new LinearLayout(getContext());
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout statusText = new LinearLayout(getContext());
        statusText.setOrientation(LinearLayout.VERTICAL);
        status = Ui.text(getContext(), "", 16.0f, R.color.text, true);
        statusText.addView(status);
        smsStatus = Ui.text(getContext(), "", 13.0f, R.color.muted, false);
        statusText.addView(smsStatus, BotUi.matchWrap(getContext(), 3));
        statusRow.addView(statusText, new LinearLayout.LayoutParams(0, -2, 1.0f));
        toggle = Ui.tonalButton(getContext(), "");
        toggle.setMinHeight(Ui.dp(getContext(), 40.0f));
        toggle.setTextSize(14.0f);
        toggle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                switchBot();
            }
        });
        statusRow.addView(toggle, new LinearLayout.LayoutParams(-2, -2));
        statusCard.addView(statusRow);
        body.addView(statusCard, BotUi.matchWrap(getContext(), 0));

        // Overview: one card, one row per figure.
        body.addView(Ui.sectionTitle(getContext(), "Overview"), BotUi.matchWrap(getContext(), 22));
        statsBox = new LinearLayout(getContext());
        statsBox.setOrientation(LinearLayout.VERTICAL);
        body.addView(statsBox, BotUi.matchWrap(getContext(), 0));

        // Manage: one grouped list, each row opens its screen.
        body.addView(Ui.sectionTitle(getContext(), "Manage"), BotUi.matchWrap(getContext(), 22));
        LinearLayout manage = card();
        manage.addView(navRow("Packages", "Prices, services and on/off", BotPackagesActivity.class), BotUi.matchWrap(getContext(), 0));
        manage.addView(divider(), BotUi.matchWrap(getContext(), 0));
        manage.addView(navRow("Orders", "Orders and transactions", BotDashboardActivity.class), BotUi.matchWrap(getContext(), 0));
        manage.addView(divider(), BotUi.matchWrap(getContext(), 0));
        manage.addView(navRow("Customers", "Send a message to customers", BotBroadcastActivity.class), BotUi.matchWrap(getContext(), 0));
        manage.addView(divider(), BotUi.matchWrap(getContext(), 0));
        manage.addView(navRow("Settings", "Telegram, group and deposits", null), BotUi.matchWrap(getContext(), 0));
        body.addView(manage, BotUi.matchWrap(getContext(), 0));

        // Pending deposits: approve or reject from here.
        body.addView(Ui.sectionTitle(getContext(), "Pending deposits"), BotUi.matchWrap(getContext(), 20));
        pendingBox = new LinearLayout(getContext());
        pendingBox.setOrientation(LinearLayout.VERTICAL);
        body.addView(pendingBox, BotUi.matchWrap(getContext(), 0));

        // Telegram settings (shown when the Settings tile is tapped).
        settingsBox = new LinearLayout(getContext());
        settingsBox.setOrientation(LinearLayout.VERTICAL);
        settingsBox.setVisibility(View.GONE);
        body.addView(settingsBox, BotUi.matchWrap(getContext(), 0));
        settingsBox.addView(Ui.sectionTitle(getContext(), "Telegram"), BotUi.matchWrap(getContext(), 20));
        LinearLayout telegramCard = card();
        tokenField = field("Bot token from BotFather", "", false);
        tokenField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        telegramCard.addView(tokenField, BotUi.matchWrap(getContext(), 0));
        adminField = field("Your Telegram ID (admin)", idText(BotStore.adminId(getContext())), true);
        telegramCard.addView(adminField, BotUi.matchWrap(getContext(), 10));
        String group = BotStore.group(getContext());
        groupField = field("Group link customers must join (optional)", group.isEmpty() ? "" : "t.me/" + group.substring(1), false);
        telegramCard.addView(groupField, BotUi.matchWrap(getContext(), 10));
        telegramCard.addView(BotUi.muted(getContext(), "Public group only. Add the bot to it as an admin."), BotUi.matchWrap(getContext(), 6));
        supportField = field("Support message (optional)", BotStore.supportText(getContext()), false);
        telegramCard.addView(supportField, BotUi.matchWrap(getContext(), 10));
        settingsBox.addView(telegramCard, BotUi.matchWrap(getContext(), 0));

        // Deposit settings.
        settingsBox.addView(Ui.sectionTitle(getContext(), "Deposits"), BotUi.matchWrap(getContext(), 20));
        LinearLayout depositCard = card();
        minField = field("Minimum deposit (BDT)", String.valueOf(BotStore.minDeposit(getContext())), true);
        depositCard.addView(minField, BotUi.matchWrap(getContext(), 0));
        depositCard.addView(defaultPanelButton(), BotUi.matchWrap(getContext(), 10));
        String[] labels = {"bKash number", "Nagad number", "Rocket number"};
        for (int i = 0; i < BotStore.METHODS.length; i++) {
            numberFields[i] = field(labels[i], BotStore.number(getContext(), BotStore.METHODS[i]), true);
            final int idx = i;
            paymentFlags[i] = BotStore.isPaymentNumber(getContext(), BotStore.METHODS[i]);
            final TextView typeBtn = button("", false);
            typeBtn.setMinWidth(Ui.dp(getContext(), 120.0f));
            typeButtons[i] = typeBtn;
            showType(i);
            typeBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    paymentFlags[idx] = !paymentFlags[idx];
                    showType(idx);
                }
            });
            LinearLayout row = new LinearLayout(getContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(numberFields[i], new LinearLayout.LayoutParams(0, -2, 1.0f));
            LinearLayout.LayoutParams typeParams = new LinearLayout.LayoutParams(-2, -2);
            typeParams.leftMargin = Ui.dp(getContext(), 8.0f);
            row.addView(typeBtn, typeParams);
            depositCard.addView(row, BotUi.matchWrap(getContext(), 10));
        }
        settingsBox.addView(depositCard, BotUi.matchWrap(getContext(), 0));

        // Customer balance: add or deduct for one Telegram ID. The customer is told in the bot.
        settingsBox.addView(Ui.sectionTitle(getContext(), "Customer balance"), BotUi.matchWrap(getContext(), 20));
        LinearLayout balanceCard = card();
        final EditText balanceId = field("Telegram ID", "", true);
        balanceCard.addView(balanceId, BotUi.matchWrap(getContext(), 0));
        final EditText balanceAmount = field("Amount (BDT)", "", true);
        balanceCard.addView(balanceAmount, BotUi.matchWrap(getContext(), 10));
        final TextView balanceResult = BotUi.muted(getContext(), "");
        balanceCard.addView(balanceResult, BotUi.matchWrap(getContext(), 10));
        TextView addBalance = button("Add balance", true);
        addBalance.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                adjustBalance(balanceId, balanceAmount, balanceResult, true);
            }
        });
        TextView takeBalance = button("Deduct", false);
        takeBalance.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                adjustBalance(balanceId, balanceAmount, balanceResult, false);
            }
        });
        balanceCard.addView(twoAcross(addBalance, takeBalance), BotUi.matchWrap(getContext(), 10));
        settingsBox.addView(balanceCard, BotUi.matchWrap(getContext(), 0));

        TextView save = button("Save settings", true);
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                saveSettings();
            }
        });
        settingsBox.addView(save, BotUi.matchWrap(getContext(), 20));
        TextView allowSms = button("Allow SMS access", false);
        allowSms.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                host().requestPermissions(new String[]{Manifest.permission.READ_SMS}, REQ_SMS);
            }
        });
        settingsBox.addView(allowSms, BotUi.matchWrap(getContext(), 10));

        return body;
    }

    /** One figure in the overview: a label on the left, the value on the right. */
    private LinearLayout statRow(String label, String value) {
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(Ui.text(getContext(), label, 14.0f, R.color.muted, false), new LinearLayout.LayoutParams(0, -2, 1.0f));
        row.addView(Ui.text(getContext(), value, 16.0f, R.color.text, true));
        return row;
    }

    /** A row in the Manage list: title, short line, and a chevron. Opens the screen, or the settings box. */
    private LinearLayout navRow(String title, String subtitle, final Class<?> target) {
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.dp(getContext(), 10.0f), 0, Ui.dp(getContext(), 10.0f));
        row.setClickable(true);
        android.util.TypedValue tv = new android.util.TypedValue();
        getContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        row.setBackgroundResource(tv.resourceId);
        LinearLayout text = new LinearLayout(getContext());
        text.setOrientation(LinearLayout.VERTICAL);
        text.addView(Ui.text(getContext(), title, 16.0f, R.color.text, true));
        text.addView(BotUi.muted(getContext(), subtitle), BotUi.matchWrap(getContext(), 2));
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1.0f));
        row.addView(Ui.text(getContext(), "\u203A", 22.0f, R.color.muted, false));
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (target == null) {
                    settingsBox.setVisibility(settingsBox.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
                } else {
                    host().startActivity(new Intent(getContext(), target));
                }
            }
        });
        return row;
    }

    private View divider() {
        View v = new View(getContext());
        v.setBackgroundColor(Ui.color(getContext(), R.color.outline));
        v.setLayoutParams(new LinearLayout.LayoutParams(-1, Ui.dp(getContext(), 1.0f)));
        return v;
    }

    /** The settings box, shown from the Settings tile. */
    private LinearLayout settingsBox;

    private LinearLayout card() {
        LinearLayout c = BotUi.card(getContext());
        c.setElevation(Ui.dp(getContext(), 3.0f));
        return c;
    }

    /** Every action button in this panel: same height, same text size, same look. Primary is the filled one. */
    private TextView button(String label, boolean primary) {
        TextView b = primary ? Ui.primaryButton(getContext(), label, R.color.primary) : Ui.tonalButton(getContext(), label);
        b.setMinHeight(Ui.dp(getContext(), 48.0f));
        b.setGravity(Gravity.CENTER);
        b.setTextSize(15.0f);
        b.setElevation(Ui.dp(getContext(), 3.0f));
        return b;
    }

    private TextView navButton(String label, final Class<?> target) {
        TextView b = button(label, false);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                host().startActivity(new Intent(getContext(), target));
            }
        });
        return b;
    }

    private TextView defaultPanelButton() {
        final TextView defaultPanel = button("", false);
        final List<SmmStore.Panel> panels = SmmStore.panels(getContext());
        final int[] panelIdx = {0};
        for (int i = 0; i < panels.size(); i++) {
            if (panels.get(i).id.equals(BotStore.defaultPanel(getContext()))) {
                panelIdx[0] = i;
            }
        }
        final Runnable showDefault = new Runnable() {
            @Override
            public void run() {
                defaultPanel.setText(panels.isEmpty() ? "No SMM panel yet" : "Default SMM panel: " + panels.get(panelIdx[0]).name);
            }
        };
        showDefault.run();
        defaultPanel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (panels.isEmpty()) {
                    return;
                }
                panelIdx[0] = (panelIdx[0] + 1) % panels.size();
                BotStore.setDefaultPanel(getContext(), panels.get(panelIdx[0]).id);
                showDefault.run();
            }
        });
        return defaultPanel;
    }

    /** Two buttons side by side with equal width. */
    private LinearLayout twoAcross(View first, View second) {
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(first, new LinearLayout.LayoutParams(0, -2, 1.0f));
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(0, -2, 1.0f);
        gap.leftMargin = Ui.dp(getContext(), 10.0f);
        row.addView(second, gap);
        return row;
    }

    private EditText field(String hint, String value, boolean numeric) {
        EditText e = new EditText(getContext());
        e.setHint(hint);
        e.setText(value);
        e.setSingleLine(true);
        if (numeric) {
            e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        }
        e.setTextColor(Ui.color(getContext(), R.color.text));
        e.setHintTextColor(Ui.color(getContext(), R.color.muted));
        e.setBackground(Ui.shape(Ui.color(getContext(), R.color.chip), Ui.dp(getContext(), 10.0f)));
        int p = Ui.dp(getContext(), 12.0f);
        e.setPadding(p, p, p, p);
        return e;
    }

    /** Shows whether a deposit number is a merchant Payment number or a personal Send Money number. */
    private void showType(int i) {
        typeButtons[i].setText(paymentFlags[i] ? "Payment" : "Personal");
    }

    private static String idText(long id) {
        return id == 0L ? "" : String.valueOf(id);
    }

    /** Rebuilds the overview figures: one card, one row per figure. */
    private void renderStats(long[] s) {
        statsBox.removeAllViews();
        try {
            LinearLayout card = card();
            card.addView(statRow("Confirmed deposits", BotStore.money(s[0])), BotUi.matchWrap(getContext(), 0));
            card.addView(divider(), BotUi.matchWrap(getContext(), 10));
            card.addView(statRow("Pending deposits", String.valueOf(s[1])), BotUi.matchWrap(getContext(), 10));
            card.addView(divider(), BotUi.matchWrap(getContext(), 10));
            card.addView(statRow("Telegram users", String.valueOf(s[2])), BotUi.matchWrap(getContext(), 10));
            card.addView(divider(), BotUi.matchWrap(getContext(), 10));
            card.addView(statRow("Can receive messages", String.valueOf(s[4])), BotUi.matchWrap(getContext(), 10));
            card.addView(divider(), BotUi.matchWrap(getContext(), 10));
            card.addView(statRow("Balances held", BotStore.money(s[3])), BotUi.matchWrap(getContext(), 10));
            statsBox.addView(card, BotUi.matchWrap(getContext(), 0));
        } catch (Exception e) {
            statsBox.addView(BotUi.muted(getContext(), "Could not read the figures."), BotUi.matchWrap(getContext(), 0));
        }
    }

    /** Lists the newest pending deposits with Approve and Reject. */
    private void renderPending(List<JSONObject> pending) {
        pendingBox.removeAllViews();
        if (pending == null) {
            pendingBox.addView(BotUi.muted(getContext(), "Could not read deposits."), BotUi.matchWrap(getContext(), 0));
            return;
        }
        if (pending.isEmpty()) {
            pendingBox.addView(BotUi.muted(getContext(), "No pending deposits."), BotUi.matchWrap(getContext(), 0));
            return;
        }
        // Ten at a time, so the screen stays short.
        int shown = 0;
        for (JSONObject d : pending) {
            if (shown++ >= 10) {
                pendingBox.addView(BotUi.muted(getContext(), "Showing 10 of " + pending.size() + ". Open Orders for the rest."),
                        BotUi.matchWrap(getContext(), 8));
                break;
            }
            final String id = d.optString("id");
            LinearLayout card = card();
            card.addView(Ui.text(getContext(), BotStore.money(d.optLong("paisa")) + " via " + BotStore.methodLabel(d.optString("method")),
                    15.0f, R.color.text, true));
            card.addView(BotUi.muted(getContext(), "TrxID " + d.optString("trx") + " - " + d.optString("name") + " (" + d.optLong("tg") + ")"),
                    BotUi.matchWrap(getContext(), 2));
            TextView ok = button("Approve", true);
            ok.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    decide(id, true);
                }
            });
            TextView no = button("Reject", false);
            no.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    decide(id, false);
                }
            });
            card.addView(twoAcross(ok, no), BotUi.matchWrap(getContext(), 10));
            pendingBox.addView(card, BotUi.matchWrap(getContext(), 10));
        }
    }

    private void decide(final String id, final boolean approve) {
        final android.content.Context app = getContext().getApplicationContext();
        BgWork.run(new Runnable() {
            @Override
            public void run() {
                BotEngine.decideFromApp(app, id, approve);
            }
        });
        ui.postDelayed(new Runnable() {
            @Override
            public void run() {
                refresh();
            }
        }, 1500L);
    }

    private void refresh() {
        if (statsBox == null) {
            return;
        }
        final android.content.Context app = getContext().getApplicationContext();
        // The figures and the pending deposits are read in the background; the screen is drawn on the UI thread.
        BgWork.run(new Runnable() {
            @Override
            public void run() {
                long[] figures;
                List<JSONObject> pending;
                try {
                    figures = BotStore.summary(app);
                } catch (Exception e) {
                    figures = null;
                }
                try {
                    pending = BotStore.pendingDeposits(app);
                } catch (Exception e) {
                    pending = null;
                }
                final long[] f = figures;
                final List<JSONObject> p = pending;
                host().runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        renderStats(f);
                        renderPending(p);
                    }
                });
            }
        });
        renderStatus();
    }

    private void renderStatus() {
        boolean on = BotStore.enabled(getContext());
        boolean hasToken = !BotStore.token(getContext()).isEmpty();
        boolean running = BotEngine.isRunning();
        String state = !on ? "Bot is off"
                : running ? "Bot is running"
                : hasToken ? "Starting..." : "Add a bot token in Settings";
        status.setText(state);
        toggle.setText(on ? "Turn bot off" : "Turn bot on");
        boolean granted = host().checkSelfPermission(Manifest.permission.READ_SMS) == android.content.pm.PackageManager.PERMISSION_GRANTED;
        smsStatus.setText(granted ? "SMS access on. Payments match automatically."
                : "SMS access off. Deposits need approval.");
    }

    private void switchBot() {
        boolean on = !BotStore.enabled(getContext());
        if (on && BotStore.token(getContext()).isEmpty()) {
            Toast.makeText(getContext(), "Save a bot token first.", Toast.LENGTH_LONG).show();
            return;
        }
        BotStore.setEnabled(getContext(), on);
        if (on) {
            BotService.ensure(getContext());
        } else {
            BotEngine.stop();
            getContext().stopService(new Intent(getContext(), BotService.class));
        }
        ui.postDelayed(new Runnable() {
            @Override
            public void run() {
                refresh();
            }
        }, 800L);
        refresh();
    }

    /** Adds or deducts balance for one customer, then tells the customer in the bot. */
    private void adjustBalance(EditText idField, EditText amountField, final TextView result, final boolean add) {
        long parsedId;
        long parsedPaisa;
        try {
            parsedId = Long.parseLong(idField.getText().toString().trim());
            parsedPaisa = Math.round(Double.parseDouble(amountField.getText().toString().trim()) * 100.0);
        } catch (NumberFormatException e) {
            result.setText("Enter a valid Telegram ID and amount.");
            return;
        }
        if (parsedId <= 0L || parsedPaisa <= 0L) {
            result.setText("Enter a valid Telegram ID and amount.");
            return;
        }
        final long tg = parsedId;
        final long paisa = parsedPaisa;
        final android.content.Context app = getContext().getApplicationContext();
        BgWork.run(new Runnable() {
            @Override
            public void run() {
                String message;
                try {
                    if (add) {
                        long bal = BotStore.addBalance(app, tg, paisa);
                        message = "Added. Balance now " + BotStore.money(bal);
                        TelegramApi.send(BotStore.token(app), tg, "✅ আপনার ব্যালেন্সে " + BotStore.money(paisa)
                                + " যোগ হয়েছে। বর্তমান ব্যালেন্স: " + BotStore.money(bal), null);
                    } else if (BotStore.takeBalance(app, tg, paisa)) {
                        long bal = BotStore.balance(app, tg);
                        message = "Deducted. Balance now " + BotStore.money(bal);
                        TelegramApi.send(BotStore.token(app), tg, "ℹ️ আপনার ব্যালেন্স থেকে " + BotStore.money(paisa)
                                + " কাটা হয়েছে। বর্তমান ব্যালেন্স: " + BotStore.money(bal), null);
                    } else {
                        message = "Not enough balance to deduct.";
                    }
                } catch (Exception e) {
                    message = "Could not update the balance.";
                }
                final String text = message;
                host().runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        result.setText(text);
                    }
                });
            }
        });
    }

    private void saveSettings() {
        String groupText = groupField.getText().toString().trim();
        String group = groupText.isEmpty() ? "" : BotStore.groupRef(groupText);
        if (!groupText.isEmpty() && group.isEmpty()) {
            Toast.makeText(getContext(), "Enter a public group link, such as t.me/yourgroup.", Toast.LENGTH_LONG).show();
            return;
        }
        BotStore.setGroup(getContext(), group);
        BotStore.setSupportText(getContext(), supportField.getText().toString());
        String token = tokenField.getText().toString().trim();
        if (!token.isEmpty()) {
            BotStore.setToken(getContext(), token);
            tokenField.setText("");
        }
        try {
            BotStore.setAdminId(getContext(), Long.parseLong(adminField.getText().toString().trim()));
        } catch (NumberFormatException e) {
            BotStore.setAdminId(getContext(), 0L);
        }
        try {
            BotStore.setMinDeposit(getContext(), Integer.parseInt(minField.getText().toString().trim()));
        } catch (NumberFormatException ignored) {
        }
        for (int i = 0; i < BotStore.METHODS.length; i++) {
            BotStore.setNumber(getContext(), BotStore.METHODS[i], numberFields[i].getText().toString());
            BotStore.setPaymentNumber(getContext(), BotStore.METHODS[i], paymentFlags[i]);
        }
        Toast.makeText(getContext(), "Saved.", Toast.LENGTH_SHORT).show();
        refresh();
    }

}
