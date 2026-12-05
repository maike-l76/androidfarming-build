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
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/** Telegram bot settings for the admin: token, admin ID, prices, payment numbers, on/off, and pending deposits. */
public class BotActivity extends BaseActivity {
    private static final int REQ_SMS = 9411;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextView status;
    private TextView smsStatus;
    private TextView toggle;
    private LinearLayout pendingBox;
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
        top.addView(Ui.text(this, "Admin panel", 20.0f, R.color.text, true));
        root.addView(top, new LinearLayout.LayoutParams(-1, Ui.dp(this, 56.0f)));

        ScrollView scroll = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 16.0f);
        body.setPadding(pad, 0, pad, Ui.dp(this, 32.0f));
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1.0f));

        status = Ui.text(this, "", 15.0f, R.color.text, false);
        body.addView(status, matchWrap(0));
        smsStatus = Ui.text(this, "", 14.0f, R.color.muted, false);
        body.addView(smsStatus, matchWrap(Ui.dp(this, 4.0f)));

        toggle = Ui.primaryButton(this, "", R.color.primary);
        toggle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                switchBot();
            }
        });
        body.addView(toggle, matchWrap(Ui.dp(this, 14.0f)));

        body.addView(Ui.sectionTitle(this, "Manage"), matchWrap(Ui.dp(this, 22.0f)));
        body.addView(navRow("Packages", BotPackagesActivity.class, "Transactions", BotDashboardActivity.class),
                matchWrap(Ui.dp(this, 8.0f)));
        body.addView(navButton("Message customers", BotBroadcastActivity.class),
                matchWrap(Ui.dp(this, 8.0f)));
        body.addView(Ui.sectionTitle(this, "Pending deposits"), matchWrap(Ui.dp(this, 22.0f)));
        pendingBox = new LinearLayout(this);
        pendingBox.setOrientation(LinearLayout.VERTICAL);
        body.addView(pendingBox, matchWrap(Ui.dp(this, 8.0f)));

        body.addView(Ui.sectionTitle(this, "Setup"), matchWrap(Ui.dp(this, 22.0f)));
        tokenField = field("Bot token from BotFather", "", false);
        tokenField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        body.addView(tokenField, matchWrap(Ui.dp(this, 8.0f)));
        adminField = field("Your Telegram ID (admin)", idText(BotStore.adminId(this)), true);
        body.addView(adminField, matchWrap(Ui.dp(this, 8.0f)));
        minField = field("Minimum deposit (BDT)", String.valueOf(BotStore.minDeposit(this)), true);
        body.addView(minField, matchWrap(Ui.dp(this, 8.0f)));
        final TextView defaultPanel = Ui.tonalButton(this, "");
        final java.util.List<SmmStore.Panel> panels = SmmStore.panels(this);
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
        body.addView(defaultPanel, matchWrap(Ui.dp(this, 8.0f)));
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
            body.addView(row, matchWrap(Ui.dp(this, 8.0f)));
        }
        TextView save = Ui.tonalButton(this, "Save settings");
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                saveSettings();
            }
        });
        body.addView(Ui.sectionTitle(this, "Premium emoji"), matchWrap(Ui.dp(this, 22.0f)));
        body.addView(BotUi.muted(this, "Paste the custom emoji ID for each icon. Leave a field empty to use the normal emoji."),
                matchWrap(Ui.dp(this, 4.0f)));
        for (int i = 0; i < BotStore.EMOJI_KEYS.length; i++) {
            emojiFields[i] = field(BotStore.EMOJI_KEYS[i] + " emoji ID", BotStore.emojiId(this, BotStore.EMOJI_KEYS[i]), true);
            body.addView(emojiFields[i], matchWrap(Ui.dp(this, 8.0f)));
        }
        body.addView(save, matchWrap(Ui.dp(this, 12.0f)));
        TextView allowSms = Ui.tonalButton(this, "Allow SMS access");
        allowSms.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                requestPermissions(new String[]{Manifest.permission.READ_SMS}, REQ_SMS);
            }
        });
        body.addView(allowSms, matchWrap(Ui.dp(this, 8.0f)));

        return root;
    }

    private static LinearLayout.LayoutParams matchWrap(int topMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = topMargin;
        return lp;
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

    /** Two navigation buttons on one row. A null target starts the restore of standard packages from the packages screen. */
    private LinearLayout navRow(String first, final Class<?> firstTarget, String second, final Class<?> secondTarget) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(navButton(first, firstTarget), new LinearLayout.LayoutParams(0, -2, 1.0f));
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(0, -2, 1.0f);
        gap.leftMargin = Ui.dp(this, 8.0f);
        row.addView(navButton(second, secondTarget), gap);
        return row;
    }

    private TextView navButton(String label, final Class<?> target) {
        TextView b = Ui.tonalButton(this, label);
        // Raised look: a soft shadow under each action, so the buttons read as separate, pressable surfaces.
        b.setElevation(Ui.dp(this, 6.0f));
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (target != null) {
                    startActivity(new Intent(BotActivity.this, target));
                }
            }
        });
        return b;
    }

    /** Shows the newest pending deposits with Approve and Reject, so they can be handled from this panel. */
    private void renderPending() {
        pendingBox.removeAllViews();
        List<org.json.JSONObject> pending;
        try {
            pending = BotStore.pendingDeposits(this);
        } catch (org.json.JSONException e) {
            pending = new java.util.ArrayList<org.json.JSONObject>();
        }
        if (pending.isEmpty()) {
            pendingBox.addView(Ui.text(this, "No pending deposits.", 14.0f, R.color.muted, false));
            return;
        }
        for (final org.json.JSONObject d : pending) {
            LinearLayout card = BotUi.card(this);
            try {
                final String id = d.getString("id");
                card.addView(Ui.text(this, BotStore.money(d.getLong("paisa")) + "  ·  " + BotStore.methodLabel(d.optString("method"))
                        + "\nTrxID " + d.optString("trx") + "  ·  " + d.optString("name") + " (" + d.getLong("tg") + ")",
                        14.0f, R.color.text, false));
                LinearLayout buttons = new LinearLayout(this);
                buttons.setOrientation(LinearLayout.HORIZONTAL);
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
                buttons.addView(ok, new LinearLayout.LayoutParams(0, -2, 1.0f));
                LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(0, -2, 1.0f);
                gap.leftMargin = Ui.dp(this, 8.0f);
                buttons.addView(no, gap);
                card.addView(buttons, matchWrap(Ui.dp(this, 10.0f)));
            } catch (org.json.JSONException e) {
                continue;
            }
            pendingBox.addView(card, matchWrap(Ui.dp(this, 8.0f)));
        }
    }

    private void decide(final String id, final boolean approve) {
        final android.content.Context app = getApplicationContext();
        BgWork.run(new Runnable() {
            @Override
            public void run() {
                BotEngine.decideFromApp(app, id, approve);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        renderPending();
                    }
                });
            }
        });
    }

    private void refresh() {
        if (pendingBox != null) {
            renderPending();
        }
        boolean on = BotStore.enabled(this);
        boolean hasToken = !BotStore.token(this).isEmpty();
        boolean running = BotEngine.isRunning();
        String state = !on ? "Bot is off." : running ? "Bot is running. Customers can use it while this phone is on."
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
