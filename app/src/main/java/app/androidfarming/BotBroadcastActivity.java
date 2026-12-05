package app.androidfarming;

import android.content.DialogInterface;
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
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import org.json.JSONObject;

/** Message all customers, or only those with a balance. Optional button for an offer. Shows progress and history. */
public class BotBroadcastActivity extends BaseActivity {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final SimpleDateFormat when = new SimpleDateFormat("dd MMM HH:mm", Locale.US);
    private EditText message;
    private EditText button;
    private TextView audience;
    private TextView progress;
    private TextView onlyBalButton;
    private LinearLayout history;
    private boolean onlyBal;

    @Override
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        LinearLayout[] out = new LinearLayout[1];
        LinearLayout root = BotUi.screen(this, "Message customers", out);
        LinearLayout body = out[0];

        body.addView(BotUi.muted(this, "Send an offer or news to your customers on Telegram. Customers who sent /stop, "
                + "and customers who blocked the bot, are skipped."), BotUi.matchWrap(this, 4));

        message = BotUi.field(this, "Message text", "", BotUi.TEXT);
        message.setSingleLine(false);
        message.setMinLines(5);
        message.setGravity(Gravity.TOP);
        body.addView(message, BotUi.matchWrap(this, 12));

        button = BotUi.field(this, "Button text (optional), e.g. Order now", "", BotUi.TEXT);
        body.addView(button, BotUi.matchWrap(this, 8));

        onlyBalButton = Ui.tonalButton(this, "");
        onlyBalButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                onlyBal = !onlyBal;
                showAudience();
            }
        });
        body.addView(onlyBalButton, BotUi.matchWrap(this, 8));

        audience = BotUi.muted(this, "");
        body.addView(audience, BotUi.matchWrap(this, 8));

        TextView send = Ui.primaryButton(this, "Send to customers", R.color.primary);
        send.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                confirmSend();
            }
        });
        body.addView(send, BotUi.matchWrap(this, 12));

        progress = Ui.text(this, "", 14.0f, R.color.text, false);
        body.addView(progress, BotUi.matchWrap(this, 12));

        body.addView(Ui.sectionTitle(this, "History"), BotUi.matchWrap(this, 22));
        history = new LinearLayout(this);
        history.setOrientation(LinearLayout.VERTICAL);
        body.addView(history, BotUi.matchWrap(this, 0));
        setContentView(root);
    }

    @Override
    public void onResume() {
        super.onResume();
        showAudience();
        renderHistory();
        tick();
    }

    @Override
    public void onPause() {
        ui.removeCallbacksAndMessages(null);
        super.onPause();
    }

    private void showAudience() {
        onlyBalButton.setText(onlyBal ? "Audience: customers with a balance" : "Audience: all customers");
        final android.content.Context app = getApplicationContext();
        final boolean bal = onlyBal;
        BgWork.run(new Runnable() {
            @Override
            public void run() {
                final String line;
                try {
                    line = "Will reach " + BotStore.broadcastTargets(app, bal).size() + " customer(s) right now.";
                } catch (Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            audience.setText("Could not count customers.");
                        }
                    });
                    return;
                }
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        audience.setText(line);
                    }
                });
            }
        });
    }

    private static final java.util.regex.Pattern LINK = java.util.regex.Pattern.compile(
            "(?i)(https?://|www\\.)\\S+|\\b[a-z0-9-]+\\.(com|net|org|info|me|link|io|co|xyz|bd|shop|site)(/\\S*)?");

    /** True when the text holds a link that is not a Facebook link. */
    static boolean hasNonFacebookLink(String text) {
        java.util.regex.Matcher m = LINK.matcher(text);
        while (m.find()) {
            String l = m.group().toLowerCase(Locale.US);
            if (!(l.contains("facebook.com") || l.contains("fb.com") || l.contains("fb.me"))) {
                return true;
            }
        }
        return false;
    }

    private void confirmSend() {
        final String text = message.getText().toString().trim();
        if (text.isEmpty()) {
            Toast.makeText(this, "Write the message first.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (BotBroadcast.sending) {
            Toast.makeText(this, "A broadcast is already sending.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!BotStore.enabled(this) || BotStore.token(this).isEmpty()) {
            Toast.makeText(this, "Turn the bot on with a token first.", Toast.LENGTH_LONG).show();
            return;
        }
        if (hasNonFacebookLink(text)) {
            Prompt.actions(this, "Only Facebook links", "This message has a link that is not Facebook. "
                    + "Replace it with a Facebook link, then send.", new String[]{"OK"}, null).show();
            return;
        }
        Prompt.confirm(this, "Send this message?", text, "Send", () -> start(text)).show();
    }

    private void start(String text) {
        try {
            boolean started = BotBroadcast.start(getApplicationContext(), text, button.getText().toString().trim(), onlyBal);
            if (!started) {
                Toast.makeText(this, "No customers to reach.", Toast.LENGTH_SHORT).show();
                return;
            }
            message.setText("");
            button.setText("");
            tick();
        } catch (Exception e) {
            Toast.makeText(this, "Could not start the broadcast.", Toast.LENGTH_SHORT).show();
        }
    }

    /** Refreshes progress every second while a broadcast runs. */
    private void tick() {
        ui.removeCallbacksAndMessages(null);
        if (BotBroadcast.sending) {
            progress.setText("Sending... " + (BotBroadcast.done + BotBroadcast.failed) + " of " + BotBroadcast.total
                    + "  (sent " + BotBroadcast.done + ", skipped " + BotBroadcast.failed + ")");
            ui.postDelayed(new Runnable() {
                @Override
                public void run() {
                    tick();
                }
            }, 1000L);
        } else {
            progress.setText("");
            renderHistory();
        }
    }

    private void renderHistory() {
        final android.content.Context app = getApplicationContext();
        BgWork.run(new Runnable() {
            @Override
            public void run() {
                List<JSONObject> list;
                try {
                    list = BotStore.broadcasts(app);
                } catch (Exception e) {
                    list = null;
                }
                final List<JSONObject> data = list;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        drawHistory(data);
                    }
                });
            }
        });
    }

    private void drawHistory(List<JSONObject> list) {
        history.removeAllViews();
        try {
            if (list.isEmpty()) {
                history.addView(BotUi.muted(this, "No messages sent yet."), BotUi.matchWrap(this, 0));
                return;
            }
            for (JSONObject b : list) {
                LinearLayout card = BotUi.card(this);
                String text = b.optString("text");
                card.addView(Ui.text(this, text.length() > 120 ? text.substring(0, 120) + "..." : text, 15.0f, R.color.text, false));
                String line = when.format(new Date(b.optLong("at"))) + "  -  sent " + b.optInt("sent") + ", skipped " + b.optInt("failed")
                        + (b.optBoolean("bal") ? "  -  with balance" : "");
                card.addView(BotUi.muted(this, line));
                history.addView(card, BotUi.matchWrap(this, 8));
            }
        } catch (Exception e) {
            history.addView(BotUi.muted(this, "Could not read history."), BotUi.matchWrap(this, 0));
        }
    }
}
