package app.androidfarming;

import android.Manifest;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import org.json.JSONObject;

/** Admin panel: bot status, overview figures, manage shortcuts, pending deposits and settings, in one place. */
public class BotActivity extends BaseActivity {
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
    private EditText minField;
    private final EditText[] numberFields = new EditText[3];
    private final boolean[] paymentFlags = new boolean[3];
    private final TextView[] typeButtons = new TextView[3];

    @Override
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        setContentView(buildUi());
    }

    @Override
    public void onResume() {
        super.onResume();
        refresh();
    }

    private View buildUi() {
        LinearLayout[] out = new LinearLayout[1];
        LinearLayout root = BotUi.screen(this, "Admin panel", out);
        LinearLayout body = out[0];

        // Status: bot on/off and SMS access.
        LinearLayout statusCard = card();
        status = Ui.text(this, "", 16.0f, R.color.text, true);
        statusCard.addView(status);
        smsStatus = Ui.text(this, "", 13.0f, R.color.muted, false);
        statusCard.addView(smsStatus, BotUi.matchWrap(this, 4));
        toggle = button("", true);
        toggle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                switchBot();
            }
        });
        statusCard.addView(toggle, BotUi.matchWrap(this, 12));
        body.addView(statusCard, BotUi.matchWrap(this, 0));

        // Overview: confirmed deposits, pending, customers, balances held.
        body.addView(Ui.sectionTitle(this, "Overview"), BotUi.matchWrap(this, 20));
        statsBox = new LinearLayout(this);
        statsBox.setOrientation(LinearLayout.VERTICAL);
        body.addView(statsBox, BotUi.matchWrap(this, 0));

        // Quick actions: one tile per screen, two per row.
        body.addView(Ui.sectionTitle(this, "Manage"), BotUi.matchWrap(this, 20));
        body.addView(twoAcross(tile("Packages", "Prices and services", BotPackagesActivity.class),
                tile("Orders", "Orders and transactions", BotDashboardActivity.class)), BotUi.matchWrap(this, 0));
        body.addView(twoAcross(tile("Customers", "Send a message", BotBroadcastActivity.class),
                tile("Settings", "Telegram and deposits", null)), BotUi.matchWrap(this, 10));

        // Pending deposits: approve or reject from here.
        body.addView(Ui.sectionTitle(this, "Pending deposits"), BotUi.matchWrap(this, 20));
        pendingBox = new LinearLayout(this);
        pendingBox.setOrientation(LinearLayout.VERTICAL);
        body.addView(pendingBox, BotUi.matchWrap(this, 0));

        // Telegram settings (shown when the Settings tile is tapped).
        settingsBox = new LinearLayout(this);
        settingsBox.setOrientation(LinearLayout.VERTICAL);
        settingsBox.setVisibility(View.GONE);
        body.addView(settingsBox, BotUi.matchWrap(this, 0));
        settingsBox.addView(Ui.sectionTitle(this, "Telegram"), BotUi.matchWrap(this, 20));
        LinearLayout telegramCard = card();
        tokenField = field("Bot token from BotFather", "", false);
        tokenField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        telegramCard.addView(tokenField, BotUi.matchWrap(this, 0));
        adminField = field("Your Telegram ID (admin)", idText(BotStore.adminId(this)), true);
        telegramCard.addView(adminField, BotUi.matchWrap(this, 10));
        String group = BotStore.group(this);
        groupField = field("Group link customers must join (optional)", group.isEmpty() ? "" : "t.me/" + group.substring(1), false);
        telegramCard.addView(groupField, BotUi.matchWrap(this, 10));
        telegramCard.addView(BotUi.muted(this, "Use a public group, such as t.me/yourgroup. Add the bot to that group, "
                + "so it can check who has joined. Leave empty for no group step."), BotUi.matchWrap(this, 6));
        settingsBox.addView(telegramCard, BotUi.matchWrap(this, 0));

        // Deposit settings.
        settingsBox.addView(Ui.sectionTitle(this, "Deposits"), BotUi.matchWrap(this, 20));
        LinearLayout depositCard = card();
        minField = field("Minimum deposit (BDT)", String.valueOf(BotStore.minDeposit(this)), true);
        depositCard.addView(minField, BotUi.matchWrap(this, 0));
        depositCard.addView(defaultPanelButton(), BotUi.matchWrap(this, 10));
        String[] labels = {"bKash number", "Nagad number", "Rocket number"};
        for (int i = 0; i < BotStore.METHODS.length; i++) {
            numberFields[i] = field(labels[i], BotStore.number(this, BotStore.METHODS[i]), true);
            final int idx = i;
            paymentFlags[i] = BotStore.isPaymentNumber(this, BotStore.METHODS[i]);
            final TextView typeBtn = button("", false);
            typeBtn.setMinWidth(Ui.dp(this, 120.0f));
            typeButtons[i] = typeBtn;
            showType(i);
            typeBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    paymentFlags[idx] = !paymentFlags[idx];
                    showType(idx);
                }
            });
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(numberFields[i], new LinearLayout.LayoutParams(0, -2, 1.0f));
            LinearLayout.LayoutParams typeParams = new LinearLayout.LayoutParams(-2, -2);
            typeParams.leftMargin = Ui.dp(this, 8.0f);
            row.addView(typeBtn, typeParams);
            depositCard.addView(row, BotUi.matchWrap(this, 10));
        }
        settingsBox.addView(depositCard, BotUi.matchWrap(this, 0));

        TextView save = button("Save settings", true);
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                saveSettings();
            }
        });
        settingsBox.addView(save, BotUi.matchWrap(this, 20));
        TextView allowSms = button("Allow SMS access", false);
        allowSms.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                requestPermissions(new String[]{Manifest.permission.READ_SMS}, REQ_SMS);
            }
        });
        settingsBox.addView(allowSms, BotUi.matchWrap(this, 10));

        return root;
    }

    /** One quick-action tile: a title and a short line. Opens its screen, or opens the settings box. */
    private View tile(String title, String subtitle, final Class<?> target) {
        LinearLayout t = card();
        t.setMinimumHeight(Ui.dp(this, 84.0f));
        t.addView(Ui.text(this, title, 16.0f, R.color.text, true));
        t.addView(BotUi.muted(this, subtitle), BotUi.matchWrap(this, 2));
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (target == null) {
                    settingsBox.setVisibility(settingsBox.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
                } else {
                    startActivity(new Intent(BotActivity.this, target));
                }
            }
        });
        return t;
    }

    /** The settings box, shown from the Settings tile. */
    private LinearLayout settingsBox;

    private LinearLayout card() {
        LinearLayout c = BotUi.card(this);
        c.setElevation(Ui.dp(this, 3.0f));
        return c;
    }

    /** Every action button in this panel: same height, same text size, same look. Primary is the filled one. */
    private TextView button(String label, boolean primary) {
        TextView b = primary ? Ui.primaryButton(this, label, R.color.primary) : Ui.tonalButton(this, label);
        b.setMinHeight(Ui.dp(this, 48.0f));
        b.setGravity(Gravity.CENTER);
        b.setTextSize(15.0f);
        b.setElevation(Ui.dp(this, 3.0f));
        return b;
    }

    private TextView navButton(String label, final Class<?> target) {
        TextView b = button(label, false);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                startActivity(new Intent(BotActivity.this, target));
            }
        });
        return b;
    }

    private TextView defaultPanelButton() {
        final TextView defaultPanel = button("", false);
        final List<SmmStore.Panel> panels = SmmStore.panels(this);
        final int[] panelIdx = {0};
        for (int i = 0; i < panels.size(); i++) {
            if (panels.get(i).id.equals(BotStore.defaultPanel(this))) {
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
                BotStore.setDefaultPanel(BotActivity.this, panels.get(panelIdx[0]).id);
                showDefault.run();
            }
        });
        return defaultPanel;
    }

    /** Two buttons side by side with equal width. */
    private LinearLayout twoAcross(View first, View second) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(first, new LinearLayout.LayoutParams(0, -2, 1.0f));
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(0, -2, 1.0f);
        gap.leftMargin = Ui.dp(this, 10.0f);
        row.addView(second, gap);
        return row;
    }

    private EditText field(String hint, String value, boolean numeric) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setSingleLine(true);
        if (numeric) {
            e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        }
        e.setTextColor(Ui.color(this, R.color.text));
        e.setHintTextColor(Ui.color(this, R.color.muted));
        e.setBackground(Ui.shape(Ui.color(this, R.color.chip), Ui.dp(this, 10.0f)));
        int p = Ui.dp(this, 12.0f);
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

    /** Rebuilds the overview figures. */
    private void renderStats(long[] s) {
        statsBox.removeAllViews();
        try {
            statsBox.addView(twoAcross(stat("Confirmed deposits", BotStore.money(s[0])), stat("Pending", String.valueOf(s[1]))),
                    BotUi.matchWrap(this, 0));
            statsBox.addView(twoAcross(stat("Telegram users", String.valueOf(s[2])),
                    stat("Can receive messages", String.valueOf(s[4]))), BotUi.matchWrap(this, 10));
            statsBox.addView(twoAcross(stat("Balances held", BotStore.money(s[3])), new LinearLayout(this)),
                    BotUi.matchWrap(this, 10));
        } catch (Exception e) {
            statsBox.addView(BotUi.muted(this, "Could not read the figures."), BotUi.matchWrap(this, 0));
        }
    }

    private View stat(String label, String value) {
        LinearLayout card = card();
        card.addView(Ui.text(this, value, 17.0f, R.color.text, true));
        card.addView(BotUi.muted(this, label), BotUi.matchWrap(this, 2));
        return card;
    }

    /** Lists the newest pending deposits with Approve and Reject. */
    private void renderPending(List<JSONObject> pending) {
        pendingBox.removeAllViews();
        if (pending == null) {
            pendingBox.addView(BotUi.muted(this, "Could not read deposits."), BotUi.matchWrap(this, 0));
            return;
        }
        if (pending.isEmpty()) {
            pendingBox.addView(BotUi.muted(this, "No pending deposits."), BotUi.matchWrap(this, 0));
            return;
        }
        // Ten at a time, so the screen stays short.
        int shown = 0;
        for (JSONObject d : pending) {
            if (shown++ >= 10) {
                pendingBox.addView(BotUi.muted(this, "Showing 10 of " + pending.size() + ". Open Orders for the rest."),
                        BotUi.matchWrap(this, 8));
                break;
            }
            final String id = d.optString("id");
            LinearLayout card = card();
            card.addView(Ui.text(this, BotStore.money(d.optLong("paisa")) + " via " + BotStore.methodLabel(d.optString("method")),
                    15.0f, R.color.text, true));
            card.addView(BotUi.muted(this, "TrxID " + d.optString("trx") + " - " + d.optString("name") + " (" + d.optLong("tg") + ")"),
                    BotUi.matchWrap(this, 2));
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
            card.addView(twoAcross(ok, no), BotUi.matchWrap(this, 10));
            pendingBox.addView(card, BotUi.matchWrap(this, 10));
        }
    }

    private void decide(final String id, final boolean approve) {
        final android.content.Context app = getApplicationContext();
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
        final android.content.Context app = getApplicationContext();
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
                runOnUiThread(new Runnable() {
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
        boolean on = BotStore.enabled(this);
        boolean hasToken = !BotStore.token(this).isEmpty();
        boolean running = BotEngine.isRunning();
        String state = !on ? "Bot is off."
                : running ? "Bot is running. Customers can use it while this phone is on."
                : hasToken ? "Bot is starting..." : "Bot is on but has no token yet.";
        status.setText(state);
        toggle.setText(on ? "Turn bot off" : "Turn bot on");
        boolean granted = checkSelfPermission(Manifest.permission.READ_SMS) == android.content.pm.PackageManager.PERMISSION_GRANTED;
        smsStatus.setText(granted ? "SMS access: allowed. Payments are matched automatically."
                : "SMS access: not allowed. Deposits will need manual approval.");
    }

    private void switchBot() {
        boolean on = !BotStore.enabled(this);
        if (on && BotStore.token(this).isEmpty()) {
            Toast.makeText(this, "Save a bot token first.", Toast.LENGTH_LONG).show();
            return;
        }
        BotStore.setEnabled(this, on);
        if (on) {
            BotService.ensure(this);
        } else {
            BotEngine.stop();
            stopService(new Intent(this, BotService.class));
        }
        ui.postDelayed(new Runnable() {
            @Override
            public void run() {
                refresh();
            }
        }, 800L);
        refresh();
    }

    private void saveSettings() {
        String groupText = groupField.getText().toString().trim();
        String group = groupText.isEmpty() ? "" : BotStore.groupRef(groupText);
        if (!groupText.isEmpty() && group.isEmpty()) {
            Toast.makeText(this, "Enter a public group link, such as t.me/yourgroup.", Toast.LENGTH_LONG).show();
            return;
        }
        BotStore.setGroup(this, group);
        String token = tokenField.getText().toString().trim();
        if (!token.isEmpty()) {
            BotStore.setToken(this, token);
            tokenField.setText("");
        }
        try {
            BotStore.setAdminId(this, Long.parseLong(adminField.getText().toString().trim()));
        } catch (NumberFormatException e) {
            BotStore.setAdminId(this, 0L);
        }
        try {
            BotStore.setMinDeposit(this, Integer.parseInt(minField.getText().toString().trim()));
        } catch (NumberFormatException ignored) {
        }
        for (int i = 0; i < BotStore.METHODS.length; i++) {
            BotStore.setNumber(this, BotStore.METHODS[i], numberFields[i].getText().toString());
            BotStore.setPaymentNumber(this, BotStore.METHODS[i], paymentFlags[i]);
        }
        Toast.makeText(this, "Saved.", Toast.LENGTH_SHORT).show();
        refresh();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        refresh();
    }
}
