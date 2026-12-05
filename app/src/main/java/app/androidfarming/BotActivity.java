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

/** Admin panel: bot status, figures, pending deposits, shortcuts and every setting, all in one place. */
public class BotActivity extends BaseActivity {
    private static final int REQ_SMS = 9411;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private LinearLayout statsBox;
    private LinearLayout pendingBox;
    private LinearLayout emojiBox;
    private TextView status;
    private TextView smsStatus;
    private TextView toggle;
    private EditText tokenField;
    private EditText adminField;
    private EditText minField;
    private final EditText[] numberFields = new EditText[3];
    private final EditText[] emojiFields = new EditText[BotStore.EMOJI_KEYS.length];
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

        // Status: bot on/off and SMS access in one card.
        LinearLayout statusCard = BotUi.card(this);
        statusCard.setElevation(Ui.dp(this, 3.0f));
        status = Ui.text(this, "", 16.0f, R.color.text, true);
        statusCard.addView(status);
        smsStatus = Ui.text(this, "", 13.0f, R.color.muted, false);
        statusCard.addView(smsStatus, BotUi.matchWrap(this, 4));
        toggle = Ui.primaryButton(this, "", R.color.primary);
        toggle.setElevation(Ui.dp(this, 4.0f));
        toggle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                switchBot();
            }
        });
        statusCard.addView(toggle, BotUi.matchWrap(this, 12));
        body.addView(statusCard, BotUi.matchWrap(this, 0));

        // Overview: the figures that used to be on the separate dashboard.
        body.addView(Ui.sectionTitle(this, "Overview"), BotUi.matchWrap(this, 20));
        statsBox = new LinearLayout(this);
        statsBox.setOrientation(LinearLayout.VERTICAL);
        body.addView(statsBox, BotUi.matchWrap(this, 0));

        // Manage: shortcuts to the other screens.
        body.addView(Ui.sectionTitle(this, "Manage"), BotUi.matchWrap(this, 20));
        body.addView(twoAcross(navButton("Packages", BotPackagesActivity.class),
                navButton("Transactions", BotDashboardActivity.class)), BotUi.matchWrap(this, 0));
        body.addView(navButton("Message customers", BotBroadcastActivity.class), BotUi.matchWrap(this, 10));

        // Pending deposits: approve or reject straight from here.
        body.addView(Ui.sectionTitle(this, "Pending deposits"), BotUi.matchWrap(this, 20));
        pendingBox = new LinearLayout(this);
        pendingBox.setOrientation(LinearLayout.VERTICAL);
        body.addView(pendingBox, BotUi.matchWrap(this, 0));

        // Settings, grouped in cards.
        body.addView(Ui.sectionTitle(this, "Settings"), BotUi.matchWrap(this, 20));

        LinearLayout telegramCard = group("Telegram");
        tokenField = field("Bot token from BotFather", "", false);
        tokenField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        telegramCard.addView(tokenField, BotUi.matchWrap(this, 10));
        adminField = field("Your Telegram ID (admin)", idText(BotStore.adminId(this)), true);
        telegramCard.addView(adminField, BotUi.matchWrap(this, 8));
        body.addView(telegramCard, BotUi.matchWrap(this, 0));

        LinearLayout depositCard = group("Deposits");
        minField = field("Minimum deposit (BDT)", String.valueOf(BotStore.minDeposit(this)), true);
        depositCard.addView(minField, BotUi.matchWrap(this, 10));
        depositCard.addView(defaultPanelButton(), BotUi.matchWrap(this, 8));
        String[] labels = {"bKash number", "Nagad number", "Rocket number"};
        for (int i = 0; i < BotStore.METHODS.length; i++) {
            numberFields[i] = field(labels[i], BotStore.number(this, BotStore.METHODS[i]), true);
            final int idx = i;
            paymentFlags[i] = BotStore.isPaymentNumber(this, BotStore.METHODS[i]);
            final TextView typeBtn = Ui.tonalButton(this, "");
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
            depositCard.addView(row, BotUi.matchWrap(this, 8));
        }
        body.addView(depositCard, BotUi.matchWrap(this, 10));

        // Premium emoji: optional, so it stays folded until needed.
        final TextView emojiToggle = Ui.tonalButton(this, "Premium emoji (optional)  ▾");
        emojiBox = group("Premium emoji");
        emojiBox.setVisibility(View.GONE);
        emojiBox.addView(BotUi.muted(this, "Paste the custom emoji ID for each icon. Leave a field empty to use the normal emoji."));
        for (int i = 0; i < BotStore.EMOJI_KEYS.length; i++) {
            emojiFields[i] = field(BotStore.EMOJI_KEYS[i] + " emoji ID", BotStore.emojiId(this, BotStore.EMOJI_KEYS[i]), true);
            emojiBox.addView(emojiFields[i], BotUi.matchWrap(this, 8));
        }
        emojiToggle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                boolean open = emojiBox.getVisibility() == View.VISIBLE;
                emojiBox.setVisibility(open ? View.GONE : View.VISIBLE);
                emojiToggle.setText(open ? "Premium emoji (optional)  ▾" : "Premium emoji (optional)  ▴");
            }
        });
        body.addView(emojiToggle, BotUi.matchWrap(this, 10));
        body.addView(emojiBox, BotUi.matchWrap(this, 8));

        TextView save = Ui.primaryButton(this, "Save settings", R.color.primary);
        save.setElevation(Ui.dp(this, 4.0f));
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                saveSettings();
            }
        });
        body.addView(save, BotUi.matchWrap(this, 18));
        TextView allowSms = Ui.tonalButton(this, "Allow SMS access");
        allowSms.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                requestPermissions(new String[]{Manifest.permission.READ_SMS}, REQ_SMS);
            }
        });
        body.addView(allowSms, BotUi.matchWrap(this, 8));

        return root;
    }

    /** A titled white card that groups related settings. */
    private LinearLayout group(String title) {
        LinearLayout card = BotUi.card(this);
        card.setElevation(Ui.dp(this, 3.0f));
        card.addView(Ui.text(this, title, 15.0f, R.color.text, true));
        return card;
    }

    private TextView defaultPanelButton() {
        final TextView defaultPanel = Ui.tonalButton(this, "");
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
                defaultPanel.setText(panels.isEmpty() ? "No SMM panel yet" : "Default SMM panel: " + panels.get(panelIdx[0]).name + "  -  tap to change");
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

    private TextView navButton(String label, final Class<?> target) {
        TextView b = Ui.tonalButton(this, label);
        b.setElevation(Ui.dp(this, 4.0f));
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                startActivity(new Intent(BotActivity.this, target));
            }
        });
        return b;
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

    /** Rebuilds the overview figures: confirmed deposits, pending, customers, balances held. */
    private void renderStats() {
        statsBox.removeAllViews();
        try {
            long[] s = BotStore.summary(this);
            statsBox.addView(twoAcross(stat("Confirmed deposits", BotStore.money(s[0])), stat("Pending", String.valueOf(s[1]))),
                    BotUi.matchWrap(this, 0));
            statsBox.addView(twoAcross(stat("Customers", String.valueOf(s[2])), stat("Balances held", BotStore.money(s[3]))),
                    BotUi.matchWrap(this, 10));
        } catch (Exception e) {
            statsBox.addView(BotUi.muted(this, "Could not read the figures."), BotUi.matchWrap(this, 0));
        }
    }

    private View stat(String label, String value) {
        LinearLayout card = BotUi.card(this);
        card.setElevation(Ui.dp(this, 3.0f));
        card.addView(Ui.text(this, value, 17.0f, R.color.text, true));
        card.addView(BotUi.muted(this, label), BotUi.matchWrap(this, 2));
        return card;
    }

    /** Shows the newest pending deposits with Approve and Reject. */
    private void renderPending() {
        pendingBox.removeAllViews();
        List<JSONObject> pending;
        try {
            pending = BotStore.pendingDeposits(this);
        } catch (Exception e) {
            pendingBox.addView(BotUi.muted(this, "Could not read deposits."), BotUi.matchWrap(this, 0));
            return;
        }
        if (pending.isEmpty()) {
            pendingBox.addView(BotUi.muted(this, "No pending deposits."), BotUi.matchWrap(this, 0));
            return;
        }
        for (JSONObject d : pending) {
            final String id = d.optString("id");
            LinearLayout card = BotUi.card(this);
            card.setElevation(Ui.dp(this, 3.0f));
            card.addView(Ui.text(this, BotStore.money(d.optLong("paisa")) + " via " + BotStore.methodLabel(d.optString("method")),
                    15.0f, R.color.text, true));
            card.addView(BotUi.muted(this, "TrxID " + d.optString("trx") + " - " + d.optString("name") + " (" + d.optLong("tg") + ")"),
                    BotUi.matchWrap(this, 2));
            TextView ok = Ui.primaryButton(this, "Approve", R.color.primary);
            ok.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    decide(id, true);
                }
            });
            TextView no = Ui.tonalButton(this, "Reject");
            no.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    decide(id, false);
                }
            });
            card.addView(twoAcross(ok, no), BotUi.matchWrap(this, 10));
            pendingBox.addView(card, BotUi.matchWrap(this, 8));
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
        renderStats();
        renderPending();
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
        for (int i = 0; i < BotStore.EMOJI_KEYS.length; i++) {
            String id = emojiFields[i].getText().toString().trim();
            if (id.isEmpty() || id.matches("[0-9]{5,30}")) {
                BotStore.setEmoji(this, BotStore.EMOJI_KEYS[i], id);
            }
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
