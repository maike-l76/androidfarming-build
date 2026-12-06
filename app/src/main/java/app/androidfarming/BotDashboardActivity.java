package app.androidfarming;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Toast;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.json.JSONObject;

/** Admin dashboard for the Telegram bot: figures, pending deposits, every transaction, and links to packages and settings. */
public class BotDashboardActivity extends BaseActivity {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private LinearLayout body;
    private LinearLayout pendingBox;
    private LinearLayout txBox;
    private LinearLayout statsBox;
    private final SimpleDateFormat when = new SimpleDateFormat("dd MMM HH:mm", Locale.US);

    @Override
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        LinearLayout[] out = new LinearLayout[1];
        LinearLayout root = BotUi.screen(this, "Telegram bot", out);
        body = out[0];
        TextView packages = Ui.tonalButton(this, "Packages");
        packages.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                startActivity(new Intent(BotDashboardActivity.this, BotPackagesActivity.class));
            }
        });
        TextView messages = Ui.tonalButton(this, "Message customers");
        messages.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                startActivity(new Intent(BotDashboardActivity.this, BotBroadcastActivity.class));
            }
        });
        body.addView(messages, BotUi.matchWrap(this, 8));
        TextView settings = Ui.tonalButton(this, "Bot settings");
        settings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                startActivity(new Intent(BotDashboardActivity.this, BotActivity.class));
            }
        });
        body.addView(packages, BotUi.matchWrap(this, 8));
        body.addView(settings, BotUi.matchWrap(this, 8));
        statsBox = new LinearLayout(this);
        statsBox.setOrientation(LinearLayout.VERTICAL);
        body.addView(statsBox, BotUi.matchWrap(this, 16));
        body.addView(Ui.sectionTitle(this, "Pending deposits"), BotUi.matchWrap(this, 22));
        pendingBox = new LinearLayout(this);
        pendingBox.setOrientation(LinearLayout.VERTICAL);
        body.addView(pendingBox, BotUi.matchWrap(this, 0));
        body.addView(Ui.sectionTitle(this, "Transactions"), BotUi.matchWrap(this, 22));
        txBox = new LinearLayout(this);
        txBox.setOrientation(LinearLayout.VERTICAL);
        body.addView(txBox, BotUi.matchWrap(this, 0));
        setContentView(root);
    }

    @Override
    public void onResume() {
        super.onResume();
        ui.post(new Runnable() {
            @Override
            public void run() {
                render();
            }
        });
    }

    private void render() {
        final android.content.Context app = getApplicationContext();
        // The figures, deposits and transactions are read in the background; the cards are drawn on the UI thread.
        BgWork.run(new Runnable() {
            @Override
            public void run() {
                long[] figures;
                List<JSONObject> pending;
                List<Object[]> rows;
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
                try {
                    rows = transactionRows(app);
                } catch (Exception e) {
                    rows = null;
                }
                final long[] f = figures;
                final List<JSONObject> p = pending;
                final List<Object[]> r = rows;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        renderStats(f);
                        renderPending(p);
                        renderTransactions(r);
                    }
                });
            }
        });
    }

    /** Reads the transaction rows (deposits and bot orders, newest first). Runs in the background. */
    static List<Object[]> transactionRows(android.content.Context c) throws Exception {
            List<Object[]> rows = new ArrayList<>();
            for (JSONObject d : BotStore.allDeposits(c)) {
                long at = d.optLong("at");
                String line = "Deposit " + BotStore.money(d.optLong("paisa")) + " via " + BotStore.methodLabel(d.optString("method"));
                String detail = d.optString("name") + " (" + d.optLong("tg") + ") - TrxID " + d.optString("trx") + " - " + d.optString("status");
                rows.add(new Object[]{at, line, detail});
            }
            java.util.Map<String, SmmStore.Order> byId = new java.util.HashMap<>();
            for (SmmStore.Order o : SmmStore.orders(c)) {
                byId.put(o.id, o);
            }
            for (JSONObject o : BotStore.botOrders(c)) {
                SmmStore.Order so = byId.get(o.optString("id"));
                String st = so == null ? "unknown" : SmmStore.isOwn(so)
                        ? (SmmStore.isOwnDone(so) ? "own server: completed" : "own server: pending")
                        : SmmStore.FAILED.equals(so.status) ? "failed (refunded)"
                        : SmmStore.ORDERED.equals(so.status) ? "ordered" : "checking";
                String line = "Order " + o.optString("name") + " x " + o.optLong("qty") + " - " + BotStore.money(o.optLong("paisa"));
                String detail = "Customer " + o.optLong("tg") + " - " + st;
                // Own-server orders open their details; failed or never-submitted orders can be removed.
                SmmStore.Order tap = so;
                rows.add(new Object[]{o.optLong("at"), line, detail, tap, o.optString("id")});
            }
            Collections.sort(rows, new Comparator<Object[]>() {
                @Override
                public int compare(Object[] a, Object[] b) {
                    return Long.compare((Long) b[0], (Long) a[0]);
                }
            });
        return rows;
    }



    private void renderStats(long[] data) {
        statsBox.removeAllViews();
        try {
            long[] s = data;
            String state = BotStore.enabled(this) ? (BotEngine.isRunning() ? "Bot is running" : "Bot is on, starting...") : "Bot is off";
            statsBox.addView(Ui.text(this, state, 14.0f, R.color.muted, false), BotUi.matchWrap(this, 0));
            LinearLayout row1 = new LinearLayout(this);
            row1.setOrientation(LinearLayout.HORIZONTAL);
            row1.addView(stat("Confirmed deposits", BotStore.money(s[0])), weight());
            row1.addView(stat("Pending", String.valueOf(s[1])), weightGap());
            LinearLayout row2 = new LinearLayout(this);
            row2.setOrientation(LinearLayout.HORIZONTAL);
            row2.addView(stat("Customers", String.valueOf(s[2])), weight());
            row2.addView(stat("Balances held", BotStore.money(s[3])), weightGap());
            statsBox.addView(row1, BotUi.matchWrap(this, 10));
            statsBox.addView(row2, BotUi.matchWrap(this, 10));
        } catch (Exception e) {
            statsBox.addView(BotUi.muted(this, "Could not read the figures."), BotUi.matchWrap(this, 0));
        }
    }

    private View stat(String label, String value) {
        LinearLayout card = BotUi.card(this);
        card.addView(Ui.text(this, value, 17.0f, R.color.text, true));
        card.addView(BotUi.muted(this, label));
        return card;
    }

    private static LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(0, -2, 1.0f);
    }

    private LinearLayout.LayoutParams weightGap() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1.0f);
        lp.leftMargin = Ui.dp(this, 10.0f);
        return lp;
    }

    private void renderPending(List<JSONObject> data) {
        pendingBox.removeAllViews();
        try {
            List<JSONObject> pending = data;
            if (pending.isEmpty()) {
                pendingBox.addView(BotUi.muted(this, "No pending deposits."), BotUi.matchWrap(this, 0));
                return;
            }
            for (JSONObject d : pending) {
                final String id = d.optString("id");
                LinearLayout card = BotUi.card(this);
                card.addView(Ui.text(this, BotStore.money(d.optLong("paisa")) + " via " + BotStore.methodLabel(d.optString("method")),
                        15.0f, R.color.text, true));
                card.addView(BotUi.muted(this, "TrxID " + d.optString("trx") + " - " + d.optString("name") + " (" + d.optLong("tg") + ")"));
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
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
                row.addView(ok, weight());
                row.addView(no, weightGap());
                card.addView(row, BotUi.matchWrap(this, 10));
                pendingBox.addView(card, BotUi.matchWrap(this, 8));
            }
        } catch (Exception e) {
            pendingBox.addView(BotUi.muted(this, "Could not read deposits."), BotUi.matchWrap(this, 0));
        }
    }

    private void renderTransactions(List<Object[]> data) {
        txBox.removeAllViews();
        try {
            List<Object[]> rows = data;
            if (rows.isEmpty()) {
                txBox.addView(BotUi.muted(this, "No transactions yet."), BotUi.matchWrap(this, 0));
                return;
            }
            int shown = 0;
            for (Object[] r : rows) {
                if (shown++ >= 80) {
                    break;
                }
                LinearLayout card = BotUi.card(this);
                card.addView(Ui.text(this, r[1] + "", 15.0f, R.color.text, true));
                card.addView(BotUi.muted(this, r[2] + "  -  " + when.format(new java.util.Date((Long) r[0]))));
                if (r.length > 4) {
                    final SmmStore.Order order = r[3] instanceof SmmStore.Order ? (SmmStore.Order) r[3] : null;
                    final String botOrderId = String.valueOf(r[4]);
                    final String label = String.valueOf(r[1]);
                    boolean removable = order == null || SmmStore.FAILED.equals(order.status)
                            || SmmStore.PENDING.equals(order.status);
                    if (order != null && SmmStore.isOwn(order)) {
                        card.setOnClickListener(new View.OnClickListener() {
                            @Override
                            public void onClick(View view) {
                                showOwnOrder(order);
                            }
                        });
                    } else if (removable) {
                        card.addView(BotUi.muted(this, "Tap to remove (failed or not submitted)"));
                        card.setOnClickListener(new View.OnClickListener() {
                            @Override
                            public void onClick(View view) {
                                confirmRemove(botOrderId, order, label);
                            }
                        });
                    }
                }
                txBox.addView(card, BotUi.matchWrap(this, 8));
            }
        } catch (Exception e) {
            txBox.addView(BotUi.muted(this, "Could not read transactions."), BotUi.matchWrap(this, 0));
        }
    }

    /**
     * Removes a failed or never-submitted order from the history and the customer ledger.
     * The customer balance is not changed: a refund, if due, is the admin's separate decision.
     */
    private void confirmRemove(final String botOrderId, final SmmStore.Order order, String label) {
        final android.content.Context app = getApplicationContext();
        Prompt.confirm(this, "Remove this order?",
                label + "\n\nThe customer's balance is not changed. If a refund is due, add it separately.",
                "Remove", () -> {
                    BgWork.run(() -> {
                        try {
                            BotStore.removeBotOrder(app, botOrderId);
                            if (order != null) {
                                SmmStore.removeOrder(app, order.id);
                            }
                        } catch (Exception e) {
                            CrashLog.record("remove order", e);
                        }
                    });
                    ui.postDelayed(this::render, 400L);
                }).show();
    }

    /** One own-server order: its details, the link to open, and Mark completed. */
    private void showOwnOrder(final SmmStore.Order o) {
        final android.content.Context app = getApplicationContext();
        String message = "Service: " + o.serviceName + "\nQuantity: " + o.qty + "\nCustomer: " + o.phone
                + "\nLink: " + o.link + "\nStatus: " + (SmmStore.isOwnDone(o) ? "Completed" : "Pending");
        java.util.List<String> labels = new java.util.ArrayList<>();
        java.util.List<Runnable> actions = new java.util.ArrayList<>();
        labels.add("Open link");
        actions.add(() -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(o.link)));
            } catch (Exception e) {
                Toast.makeText(this, "Could not open the link.", Toast.LENGTH_SHORT).show();
            }
        });
        if (!SmmStore.isOwnDone(o)) {
            labels.add("Mark completed");
            actions.add(() -> {
                BgWork.run(() -> BotEngine.ownOrderCompleted(app, o));
                ui.postDelayed(this::render, 400L);
            });
        }
        labels.add("Close");
        actions.add(null);
        Prompt.actions(this, "Own server order", message, labels.toArray(new String[0]),
                actions.toArray(new Runnable[0])).show();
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
                render();
            }
        }, 1500L);
    }
}
