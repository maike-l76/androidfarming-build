package app.androidfarming;

import android.content.Context;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * The customer bot. It long-polls Telegram while the app's foreground service runs, so it works
 * as long as the phone is on. Customers browse packages, deposit, and order from their balance.
 */
final class BotEngine {
    private static final long SMS_EVERY_MS = 60000L;
    private static final int MAX_PACKAGES = 20;
    private static Thread thread;
    private static volatile boolean running;

    private BotEngine() {
    }

    static synchronized void start(Context c) {
        if (running) {
            return;
        }
        final Context app = c.getApplicationContext();
        running = true;
        thread = new Thread(new Runnable() {
            @Override
            public void run() {
                loop(app);
            }
        }, "af-bot");
        thread.start();
    }

    static synchronized void stop() {
        running = false;
        if (thread != null) {
            thread.interrupt();
            thread = null;
        }
    }

    static boolean isRunning() {
        return running;
    }

    private static void loop(Context app) {
        long lastSms = 0L;
        while (running) {
            String token = BotStore.token(app);
            if (token.isEmpty()) {
                running = false;
                break;
            }
            try {
                JSONArray updates = TelegramApi.updates(token, BotStore.offset(app), 25);
                for (int i = 0; i < updates.length() && running; i++) {
                    JSONObject u = updates.getJSONObject(i);
                    try {
                        handle(app, token, u);
                    } catch (Exception e) {
                        CrashLog.record("bot", e);
                    }
                    BotStore.setOffset(app, u.getLong("update_id") + 1);
                }
            } catch (Exception e) {
                sleepQuietly(5000L);
            }
            if (running && System.currentTimeMillis() - lastSms > SMS_EVERY_MS) {
                lastSms = System.currentTimeMillis();
                BotSms.scan(app, token);
            }
        }
    }

    private static void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
            running = false;
        }
    }

    // ---- routing ----

    private static void handle(Context app, String token, JSONObject u) throws Exception {
        if (u.has("callback_query")) {
            callback(app, token, u.getJSONObject("callback_query"));
            return;
        }
        JSONObject m = u.optJSONObject("message");
        if (m == null) {
            return;
        }
        JSONObject chat = m.getJSONObject("chat");
        if (!"private".equals(chat.optString("type"))) {
            return;
        }
        JSONObject from = m.getJSONObject("from");
        long tg = from.getLong("id");
        long chatId = chat.getLong("id");
        String name = from.optString("first_name", "there");
        String text = m.optString("text", "").trim();
        if (text.isEmpty()) {
            return;
        }
        if (text.startsWith("/")) {
            command(app, token, tg, chatId, name, text);
            return;
        }
        String step = BotStore.step(app, tg);
        if ("amount".equals(step)) {
            depositAmount(app, token, tg, chatId, text);
        } else if ("trx".equals(step)) {
            depositTrx(app, token, tg, chatId, name, text);
        } else if ("link".equals(step)) {
            orderLink(app, token, tg, chatId, text);
        } else if ("qty".equals(step)) {
            orderQty(app, token, tg, chatId, text);
        } else {
            menu(app, token, chatId, name);
        }
    }

    private static void command(Context app, String token, long tg, long chatId, String name, String text) throws Exception {
        String[] parts = text.split("\\s+");
        String cmd = parts[0].toLowerCase(Locale.US);
        int at = cmd.indexOf('@');
        if (at > 0) {
            cmd = cmd.substring(0, at);
        }
        boolean admin = isAdmin(app, tg);
        if (cmd.equals("/start") || cmd.equals("/menu")) {
            BotStore.setState(app, tg, "", "");
            menu(app, token, chatId, name);
        } else if (cmd.equals("/balance")) {
            balance(app, token, tg, chatId);
        } else if (admin && cmd.equals("/pending")) {
            listPending(app, token, chatId);
        } else if (admin && (cmd.equals("/approve") || cmd.equals("/reject")) && parts.length > 1) {
            decide(app, token, parts[1], cmd.equals("/approve"), chatId);
        } else if (admin && cmd.equals("/credit") && parts.length > 2) {
            adminCredit(app, token, chatId, parts[1], parts[2]);
        } else {
            menu(app, token, chatId, name);
        }
    }

    private static void callback(Context app, String token, JSONObject cq) throws Exception {
        TelegramApi.answer(token, cq.getString("id"));
        JSONObject from = cq.getJSONObject("from");
        long tg = from.getLong("id");
        long chatId = cq.getJSONObject("message").getJSONObject("chat").getLong("id");
        String name = from.optString("first_name", "there");
        String data = cq.optString("data", "");
        boolean admin = isAdmin(app, tg);
        if (data.equals("menu")) {
            BotStore.setState(app, tg, "", "");
            menu(app, token, chatId, name);
        } else if (data.equals("pk")) {
            packages(app, token, chatId);
        } else if (data.equals("bal")) {
            balance(app, token, tg, chatId);
        } else if (data.equals("ord")) {
            orders(app, token, tg, chatId);
        } else if (data.equals("dep")) {
            depositStart(app, token, tg, chatId);
        } else if (data.startsWith("sv:")) {
            serviceDetail(app, token, tg, chatId, data.substring(3));
        } else if (data.startsWith("m:")) {
            methodChosen(app, token, tg, chatId, data.substring(2));
        } else if (data.equals("buy")) {
            placeOrder(app, token, tg, chatId);
        } else if (admin && data.startsWith("da:")) {
            decide(app, token, data.substring(3), true, chatId);
        } else if (admin && data.startsWith("dr:")) {
            decide(app, token, data.substring(3), false, chatId);
        } else {
            menu(app, token, chatId, name);
        }
    }

    private static boolean isAdmin(Context app, long tg) {
        long admin = BotStore.adminId(app);
        return admin != 0L && admin == tg;
    }

    // ---- customer screens ----

    /** The start screen: the package list, then the account buttons. */
    private static void menu(Context app, String token, long chatId, String name) throws Exception {
        List<String[]> rows = new ArrayList<>();
        StringBuilder text = new StringBuilder("Hi " + name + ". Choose a package:");
        for (JSONObject p : BotStore.packages(app)) {
            if (!p.optBoolean("on", false)) {
                continue;
            }
            if (rows.size() >= MAX_PACKAGES) {
                break;
            }
            String label = p.optString("name");
            label = label.length() > 40 ? label.substring(0, 40) : label;
            text.append("\n").append(p.optString("name")).append(" - ").append(BotStore.money(costPaisa(app, packageService(p), 1000)))
                    .append(" per 1000");
            rows.add(new String[]{label + "|sv:" + p.optString("id")});
        }
        if (rows.isEmpty()) {
            text.append("\nNo packages are available yet.");
        }
        rows.add(new String[]{"Balance|bal", "Deposit|dep"});
        rows.add(new String[]{"My orders|ord"});
        TelegramApi.send(token, chatId, text.toString(), TelegramApi.markup(rows.toArray(new String[0][])));
    }

    private static void balance(Context app, String token, long tg, long chatId) throws Exception {
        long bal = BotStore.balance(app, tg);
        TelegramApi.send(token, chatId, "Your balance: " + BotStore.money(bal), TelegramApi.markup(
                new String[]{"Deposit|dep"},
                new String[]{"Back to menu|menu"}));
    }

    private static void packages(Context app, String token, long chatId) throws Exception {
        menu(app, token, chatId, "there");
    }

    private static void serviceDetail(Context app, String token, long tg, long chatId, String localId) throws Exception {
        SmmStore.Service s = findPackageService(app, localId);
        if (s == null) {
            TelegramApi.send(token, chatId, "This package is no longer available.", null);
            return;
        }
        JSONObject draft = new JSONObject().put("sid", s.id);
        BotStore.setState(app, tg, "link", draft.toString());
        TelegramApi.send(token, chatId, s.name + "\nPrice: " + BotStore.money(costPaisa(app, s, 1000)) + " per 1000\n"
                + "Quantity: " + s.min + " to " + s.max + "\n\nSend the link you want to boost.", TelegramApi.markup(
                new String[]{"Cancel|menu"}));
    }

    private static void orderLink(Context app, String token, long tg, long chatId, String text) throws Exception {
        if (!text.startsWith("http://") && !text.startsWith("https://")) {
            TelegramApi.send(token, chatId, "Please send a full link that starts with https://", null);
            return;
        }
        JSONObject draft = new JSONObject(BotStore.draft(app, tg));
        draft.put("link", text);
        BotStore.setState(app, tg, "qty", draft.toString());
        SmmStore.Service s = findPackageService(app, draft.optString("sid"));
        if (s == null) {
            BotStore.setState(app, tg, "", "");
            TelegramApi.send(token, chatId, "This package is no longer available.", null);
            return;
        }
        TelegramApi.send(token, chatId, "How many? Send a number from " + s.min + " to " + s.max + ".", null);
    }

    private static void orderQty(Context app, String token, long tg, long chatId, String text) throws Exception {
        JSONObject draft = new JSONObject(BotStore.draft(app, tg));
        SmmStore.Service s = findPackageService(app, draft.optString("sid"));
        if (s == null) {
            BotStore.setState(app, tg, "", "");
            TelegramApi.send(token, chatId, "This package is no longer available.", null);
            return;
        }
        long qty;
        try {
            qty = Long.parseLong(text.replace(",", ""));
        } catch (NumberFormatException e) {
            qty = -1;
        }
        if (qty < s.min || (s.max > 0 && qty > s.max)) {
            TelegramApi.send(token, chatId, "Please send a number from " + s.min + " to " + s.max + ".", null);
            return;
        }
        draft.put("qty", qty);
        BotStore.setState(app, tg, "", draft.toString());
        long cost = costPaisa(app, s, qty);
        long bal = BotStore.balance(app, tg);
        String note = bal >= cost ? "" : "\nYour balance is not enough. Deposit first.";
        TelegramApi.send(token, chatId, "Order summary\n" + s.name + "\nQuantity: " + qty + "\nLink: " + draft.optString("link")
                + "\nCost: " + BotStore.money(cost) + "\nYour balance: " + BotStore.money(bal) + note, TelegramApi.markup(
                new String[]{"Confirm order|buy"},
                new String[]{"Cancel|menu"}));
    }

    private static void placeOrder(Context app, String token, long tg, long chatId) throws Exception {
        JSONObject draft = new JSONObject(BotStore.draft(app, tg));
        SmmStore.Service s = findPackageService(app, draft.optString("sid"));
        if (s == null || !draft.has("qty") || !draft.has("link")) {
            BotStore.setState(app, tg, "", "");
            TelegramApi.send(token, chatId, "Nothing to confirm. Choose a package first.", TelegramApi.markup(new String[]{"Packages|pk"}));
            return;
        }
        SmmStore.Panel p = SmmStore.findPanel(SmmStore.panels(app), s.panelId);
        if (p == null || !p.hasKey()) {
            TelegramApi.send(token, chatId, "This package is not available right now.", null);
            return;
        }
        long qty = draft.getLong("qty");
        String link = draft.getString("link");
        long cost = costPaisa(app, s, qty);
        BotStore.setState(app, tg, "", "");
        if (!BotStore.takeBalance(app, tg, cost)) {
            TelegramApi.send(token, chatId, "Your balance is not enough for this order. Deposit first.", TelegramApi.markup(
                    new String[]{"Deposit|dep"}));
            return;
        }
        SmmStore.Order order = SmmStore.addOrder(app, p, s, link, (int) qty, "tg:" + tg);
        BotStore.addBotOrder(app, order.id, tg, s.name, qty, cost);
        try {
            String panelId = SmmApi.order(p.url, SmmStore.key(p), s.serviceId, link, (int) qty);
            SmmStore.setResult(app, order.id, SmmStore.ORDERED, panelId);
            TelegramApi.send(token, chatId, "Order placed: " + s.name + " x " + qty + ".\nCharged: " + BotStore.money(cost)
                    + "\nYour balance: " + BotStore.money(BotStore.balance(app, tg)), TelegramApi.markup(
                    new String[]{"My orders|ord"}));
        } catch (SmmApi.ApiException e) {
            if (e.uncertain) {
                SmmStore.setResult(app, order.id, SmmStore.UNKNOWN, null);
                TelegramApi.send(token, chatId, "The order status is being checked. Contact the admin if it does not appear.", null);
            } else {
                SmmStore.setResult(app, order.id, SmmStore.FAILED, null);
                BotStore.addBalance(app, tg, cost);
                TelegramApi.send(token, chatId, "The order could not be placed and your balance was refunded.", null);
            }
        }
    }

    private static void orders(Context app, String token, long tg, long chatId) throws Exception {
        StringBuilder text = new StringBuilder("Your recent orders:");
        int shown = 0;
        for (SmmStore.Order o : SmmStore.orders(app)) {
            if (!("tg:" + tg).equals(o.phone)) {
                continue;
            }
            text.append("\n").append(o.serviceName).append(" x ").append(o.qty).append(" - ").append(statusText(o));
            if (++shown >= 10) {
                break;
            }
        }
        if (shown == 0) {
            text.append("\nNo orders yet.");
        }
        TelegramApi.send(token, chatId, text.toString(), TelegramApi.markup(new String[]{"Back to menu|menu"}));
    }

    private static String statusText(SmmStore.Order o) {
        if (SmmStore.ORDERED.equals(o.status)) {
            return o.lastStatus == null || o.lastStatus.isEmpty() ? "ordered" : o.lastStatus.toLowerCase(Locale.US);
        }
        if (SmmStore.FAILED.equals(o.status)) {
            return "failed";
        }
        return "checking";
    }

    // ---- deposits ----

    private static void depositStart(Context app, String token, long tg, long chatId) throws Exception {
        StringBuilder text = new StringBuilder("Pay to one of these numbers, then send the amount you paid (minimum ")
                .append(BotStore.minDeposit(app)).append(" BDT):");
        boolean any = false;
        for (String m : BotStore.METHODS) {
            String number = BotStore.number(app, m);
            if (!number.isEmpty()) {
                any = true;
                text.append("\n").append(BotStore.methodLabel(m)).append(": ").append(number);
            }
        }
        if (!any) {
            TelegramApi.send(token, chatId, "Deposits are not set up yet.", TelegramApi.markup(new String[]{"Back to menu|menu"}));
            return;
        }
        BotStore.setState(app, tg, "amount", "");
        TelegramApi.send(token, chatId, text.toString(), null);
    }

    private static void depositAmount(Context app, String token, long tg, long chatId, String text) throws Exception {
        double bdt;
        try {
            bdt = Double.parseDouble(text.replace(",", ""));
        } catch (NumberFormatException e) {
            bdt = -1;
        }
        if (bdt < BotStore.minDeposit(app)) {
            TelegramApi.send(token, chatId, "Please send an amount of at least " + BotStore.minDeposit(app) + " BDT.", null);
            return;
        }
        JSONObject draft = new JSONObject().put("paisa", Math.round(bdt * 100.0));
        BotStore.setState(app, tg, "method", draft.toString());
        TelegramApi.send(token, chatId, "Which service did you pay with?", TelegramApi.markup(
                new String[]{"bKash|m:bkash", "Nagad|m:nagad", "Rocket|m:rocket"}));
    }

    private static void methodChosen(Context app, String token, long tg, long chatId, String method) throws Exception {
        if (!"method".equals(BotStore.step(app, tg))) {
            menu(app, token, chatId, "there");
            return;
        }
        JSONObject draft = new JSONObject(BotStore.draft(app, tg));
        draft.put("method", method);
        BotStore.setState(app, tg, "trx", draft.toString());
        TelegramApi.send(token, chatId, "Send the TrxID from your payment SMS.", null);
    }

    private static void depositTrx(Context app, String token, long tg, long chatId, String name, String text) throws Exception {
        String trx = text.trim().toUpperCase(Locale.US);
        if (!trx.matches("[A-Z0-9]{6,20}")) {
            TelegramApi.send(token, chatId, "That does not look like a TrxID. Send the TrxID from your SMS.", null);
            return;
        }
        JSONObject draft = new JSONObject(BotStore.draft(app, tg));
        BotStore.setState(app, tg, "", "");
        long paisa = draft.optLong("paisa", 0L);
        String method = draft.optString("method", "");
        JSONObject dep = BotStore.submitDeposit(app, tg, name, paisa, method, trx);
        if (dep == null) {
            TelegramApi.send(token, chatId, "This TrxID was already used.", null);
            return;
        }
        if (BotStore.CONFIRMED.equals(dep.optString("status"))) {
            TelegramApi.send(token, chatId, "Payment confirmed: " + BotStore.money(paisa) + " added.\nYour balance: "
                    + BotStore.money(BotStore.balance(app, tg)), TelegramApi.markup(new String[]{"Packages|pk"}));
            return;
        }
        TelegramApi.send(token, chatId, "Thanks. Your deposit of " + BotStore.money(paisa) + " is waiting for confirmation.", null);
        long admin = BotStore.adminId(app);
        if (admin != 0L) {
            TelegramApi.send(token, admin, "New deposit " + BotStore.money(paisa) + " via " + BotStore.methodLabel(method)
                    + "\nTrxID: " + trx + "\nCustomer: " + name + " (" + tg + ")", TelegramApi.markup(
                    new String[]{"Approve|da:" + dep.getString("id"), "Reject|dr:" + dep.getString("id")}));
        }
    }

    static void depositConfirmed(Context app, String token, JSONObject dep) throws Exception {
        long tg = dep.getLong("tg");
        TelegramApi.send(token, tg, "Payment confirmed: " + BotStore.money(dep.getLong("paisa")) + " added.\nYour balance: "
                + BotStore.money(BotStore.balance(app, tg)), null);
        long admin = BotStore.adminId(app);
        if (admin != 0L) {
            TelegramApi.send(token, admin, "Deposit confirmed automatically: " + BotStore.money(dep.getLong("paisa"))
                    + ", TrxID " + dep.optString("trx"), null);
        }
    }

    // ---- admin ----

    private static void listPending(Context app, String token, long chatId) throws Exception {
        List<JSONObject> pending = BotStore.pendingDeposits(app);
        if (pending.isEmpty()) {
            TelegramApi.send(token, chatId, "No pending deposits.", null);
            return;
        }
        for (JSONObject d : pending) {
            TelegramApi.send(token, chatId, BotStore.money(d.getLong("paisa")) + " via " + BotStore.methodLabel(d.optString("method"))
                    + "\nTrxID: " + d.optString("trx") + "\nCustomer: " + d.optString("name") + " (" + d.getLong("tg") + ")",
                    TelegramApi.markup(new String[]{"Approve|da:" + d.getString("id"), "Reject|dr:" + d.getString("id")}));
        }
    }

    private static void decide(Context app, String token, String id, boolean approve, long adminChat) throws Exception {
        JSONObject d = approve ? BotStore.confirmDeposit(app, id) : BotStore.rejectDeposit(app, id);
        if (d == null) {
            TelegramApi.send(token, adminChat, "Not found, or already handled.", null);
            return;
        }
        long tg = d.getLong("tg");
        if (approve) {
            TelegramApi.send(token, tg, "Payment confirmed: " + BotStore.money(d.getLong("paisa")) + " added.\nYour balance: "
                    + BotStore.money(BotStore.balance(app, tg)), null);
            TelegramApi.send(token, adminChat, "Approved " + BotStore.money(d.getLong("paisa")) + " for " + tg + ".", null);
        } else {
            TelegramApi.send(token, tg, "Your deposit of " + BotStore.money(d.getLong("paisa")) + " was not approved. Contact the admin if this is wrong.", null);
            TelegramApi.send(token, adminChat, "Rejected deposit of " + tg + ".", null);
        }
    }

    /** Approve or reject from the app's own screen. Runs on the background thread. */
    static void decideFromApp(Context app, String id, boolean approve) {
        try {
            decide(app, BotStore.token(app), id, approve, BotStore.adminId(app));
        } catch (Exception e) {
            CrashLog.record("bot", e);
        }
    }

    private static void adminCredit(Context app, String token, long adminChat, String tgText, String amountText) throws Exception {
        long tg;
        double bdt;
        try {
            tg = Long.parseLong(tgText);
            bdt = Double.parseDouble(amountText);
        } catch (NumberFormatException e) {
            TelegramApi.send(token, adminChat, "Usage: /credit <telegram id> <amount in BDT>", null);
            return;
        }
        long paisa = Math.round(bdt * 100.0);
        BotStore.addBalance(app, tg, paisa);
        TelegramApi.send(token, tg, BotStore.money(paisa) + " added to your balance. Your balance: "
                + BotStore.money(BotStore.balance(app, tg)), null);
        TelegramApi.send(token, adminChat, "Added " + BotStore.money(paisa) + " to " + tg + ".", null);
    }

    // ---- prices and lookups ----

    /** Price in paisa for qty units of a package: the package's own BDT price per 1000. */
    static long costPaisa(Context c, SmmStore.Service s, long qty) {
        double per1000;
        try {
            per1000 = Double.parseDouble(s.price);
        } catch (NumberFormatException e) {
            per1000 = 0;
        }
        return (long) Math.ceil(per1000 * qty / 1000.0 * 100.0);
    }

    /** The bot's view of a package, in the shape the order code expects. */
    static SmmStore.Service packageService(JSONObject p) {
        SmmStore.Service s = new SmmStore.Service();
        s.id = p.optString("id");
        s.panelId = p.optString("panel");
        s.serviceId = p.optString("sid");
        s.name = p.optString("name");
        s.price = String.valueOf(p.optDouble("price", 0));
        s.min = p.optLong("min", 1L);
        s.max = p.optLong("max", 0L);
        return s;
    }

    /** Finds an enabled package by id. Returns null when it is missing or switched off. */
    static SmmStore.Service findPackageService(Context c, String id) throws JSONException {
        if (id == null || id.isEmpty()) {
            return null;
        }
        JSONObject p = BotStore.packageById(c, id);
        if (p == null || !p.optBoolean("on", false)) {
            return null;
        }
        return packageService(p);
    }
}
