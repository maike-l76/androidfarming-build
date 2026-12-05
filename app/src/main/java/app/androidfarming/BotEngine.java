package app.androidfarming;

import android.content.Context;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * The customer bot. It long-polls Telegram while the app's foreground service runs, so it works as long as
 * the phone is on. Customers pick a package, pay by mobile banking, and order from their balance.
 * Customer messages are in Bangla; admin messages are in English.
 */
final class BotEngine {
    private static final long SMS_EVERY_MS = 60000L;
    private static final int MAX_PACKAGES = 30;
    private static Thread thread;
    private static volatile boolean running;

    static final String BTN_PACKAGES = "📦 প্যাকেজ";
    static final String BTN_BALANCE = "💰 আমার ব্যালেন্স";
    static final String BTN_DEPOSIT = "➕ ডিপোজিট";
    static final String BTN_ORDERS = "🧾 আমার অর্ডার";
    static final String BTN_SUPPORT = "💬 সাপোর্ট";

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
        String name = from.optString("first_name", "বন্ধু");
        String text = m.optString("text", "").trim();
        if (text.isEmpty()) {
            return;
        }
        BotStore.touchUser(app, tg, name);
        if (text.equalsIgnoreCase("/stop")) {
            BotStore.setOptOut(app, tg, true);
            TelegramApi.send(token, chatId, "ঠিক আছে, এরপর থেকে প্রচারমূলক বার্তা পাঠানো হবে না। অর্ডার ও ডিপোজিটের বার্তা আগের মতোই আসবে। আবার পেতে /start লিখুন।", null);
            return;
        }
        if (menuButton(app, token, tg, chatId, name, text)) {
            return;
        }
        if (text.startsWith("/")) {
            command(app, token, tg, chatId, name, text);
            return;
        }
        String step = BotStore.step(app, tg);
        if ("support".equals(step)) {
            supportMessage(app, token, tg, chatId, name, text);
            return;
        }
        if ("amount".equals(step)) {
            depositAmount(app, token, tg, chatId, text);
        } else if ("trx".equals(step)) {
            depositTrx(app, token, tg, chatId, name, text);
        } else if ("link".equals(step)) {
            orderLink(app, token, tg, chatId, text);
        } else {
            home(app, token, chatId, name);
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
            if (cmd.equals("/start")) {
                BotStore.setOptOut(app, tg, false);
                TelegramApi.sendWithMenu(token, chatId, "স্বাগতম, " + name + "! নিচের মেনু ব্যবহার করে সহজেই সব কিছু করতে পারবেন।",
                        TelegramApi.replyMenu(menuRows()));
            }
            BotStore.setState(app, tg, "", "");
            home(app, token, chatId, name);
        } else if (cmd.equals("/balance")) {
            balance(app, token, tg, chatId);
        } else if (cmd.equals("/orders")) {
            orders(app, token, tg, chatId);
        } else if (admin && cmd.equals("/pending")) {
            listPending(app, token, chatId);
        } else if (admin && (cmd.equals("/approve") || cmd.equals("/reject")) && parts.length > 1) {
            decide(app, token, parts[1], cmd.equals("/approve"), chatId);
        } else if (admin && cmd.equals("/reply") && parts.length > 2) {
            adminReply(app, token, chatId, parts[1], text.substring(text.indexOf(parts[1]) + parts[1].length()).trim());
        } else if (admin && cmd.equals("/credit") && parts.length > 2) {
            adminCredit(app, token, chatId, parts[1], parts[2]);
        } else {
            home(app, token, chatId, name);
        }
    }

    private static void callback(Context app, String token, JSONObject cq) throws Exception {
        TelegramApi.answer(token, cq.getString("id"));
        JSONObject from = cq.getJSONObject("from");
        long tg = from.getLong("id");
        long chatId = cq.getJSONObject("message").getJSONObject("chat").getLong("id");
        String name = from.optString("first_name", "বন্ধু");
        String data = cq.optString("data", "");
        boolean admin = isAdmin(app, tg);
        if (data.equals("menu")) {
            BotStore.setState(app, tg, "", "");
            home(app, token, chatId, name);
        } else if (data.equals("bal")) {
            balance(app, token, tg, chatId);
        } else if (data.equals("ord")) {
            orders(app, token, tg, chatId);
        } else if (data.equals("dep")) {
            depositStart(app, token, tg, chatId);
        } else if (data.startsWith("p:")) {
            packageDetail(app, token, tg, chatId, data.substring(2));
        } else if (data.startsWith("m:")) {
            methodChosen(app, token, tg, chatId, data.substring(2));
        } else if (data.equals("buy")) {
            placeOrder(app, token, tg, chatId);
        } else if (admin && data.startsWith("da:")) {
            decide(app, token, data.substring(3), true, chatId);
        } else if (admin && data.startsWith("dr:")) {
            decide(app, token, data.substring(3), false, chatId);
        } else {
            home(app, token, chatId, name);
        }
    }

    private static String[][] menuRows() {
        return new String[][]{
            {BTN_PACKAGES},
            {BTN_BALANCE, BTN_DEPOSIT},
            {BTN_ORDERS, BTN_SUPPORT}};
    }

    /** Handles taps on the bottom menu. Returns true when the text was one of its buttons. */
    private static boolean menuButton(Context app, String token, long tg, long chatId, String name, String text) throws Exception {
        if (text.equals(BTN_PACKAGES)) {
            BotStore.setState(app, tg, "", "");
            home(app, token, chatId, name);
        } else if (text.equals(BTN_BALANCE)) {
            BotStore.setState(app, tg, "", "");
            balance(app, token, tg, chatId);
        } else if (text.equals(BTN_DEPOSIT)) {
            depositStart(app, token, tg, chatId);
        } else if (text.equals(BTN_ORDERS)) {
            BotStore.setState(app, tg, "", "");
            orders(app, token, tg, chatId);
        } else if (text.equals(BTN_SUPPORT)) {
            supportStart(app, token, tg, chatId);
        } else {
            return false;
        }
        return true;
    }

    private static void supportStart(Context app, String token, long tg, long chatId) throws Exception {
        if (BotStore.adminId(app) == 0L) {
            TelegramApi.send(token, chatId, "সাপোর্ট এখন চালু নেই। কিছুক্ষণ পর আবার চেষ্টা করুন।", null);
            return;
        }
        BotStore.setState(app, tg, "support", "");
        TelegramApi.send(token, chatId, "💬 আপনার প্রশ্ন বা সমস্যাটি এখানে লিখে পাঠান। আমাদের টিম শীঘ্রই উত্তর দেবে।", null);
    }

    private static void supportMessage(Context app, String token, long tg, long chatId, String name, String text) throws Exception {
        BotStore.setState(app, tg, "", "");
        long admin = BotStore.adminId(app);
        if (admin == 0L) {
            TelegramApi.send(token, chatId, "সাপোর্ট এখন চালু নেই।", null);
            return;
        }
        TelegramApi.send(token, admin, "💬 Support from " + name + " (" + tg + "):\n" + text
                + "\n\nTo reply: /reply " + tg + " your message", null);
        TelegramApi.send(token, chatId, "✅ আপনার বার্তা সাপোর্ট টিমের কাছে পাঠানো হয়েছে। উত্তর এই বটেই পাবেন।", null);
    }

    /** Admin reply to a support message: /reply <telegram id> <message>. */
    private static void adminReply(Context app, String token, long adminChat, String tgText, String message) {
        try {
            long tg = Long.parseLong(tgText);
            TelegramApi.send(token, tg, "💬 সাপোর্ট: " + message, null);
            TelegramApi.send(token, adminChat, "Reply sent to " + tg + ".", null);
        } catch (NumberFormatException e) {
            TelegramApi.send(token, adminChat, "Usage: /reply <telegram id> <message>", null);
        }
    }

    private static boolean isAdmin(Context app, long tg) {
        long admin = BotStore.adminId(app);
        return admin != 0L && admin == tg;
    }

    // ---- customer screens ----

    /** The start screen: the package list, then the account buttons. */
    private static void home(Context app, String token, long chatId, String name) throws Exception {
        List<String[]> rows = new ArrayList<>();
        StringBuilder t = new StringBuilder("স্বাগতম, ").append(name).append("! 🌟\n\nনিচের প্যাকেজ থেকে একটি বেছে নিন:");
        for (JSONObject p : BotStore.packages(app)) {
            if (!p.optBoolean("on", false) || rows.size() >= MAX_PACKAGES) {
                continue;
            }
            rows.add(new String[]{p.optString("name") + "  —  " + taka(paisaOf(p)) + "|p:" + p.optString("id")});
        }
        if (rows.isEmpty()) {
            t.append("\n\nএখন কোনো প্যাকেজ নেই। শীঘ্রই নতুন প্যাকেজ আসছে।");
        }
        rows.add(new String[]{"💰 ব্যালেন্স|bal", "➕ ডিপোজিট|dep"});
        rows.add(new String[]{"🧾 আমার অর্ডার|ord"});
        TelegramApi.send(token, chatId, t.toString(), TelegramApi.markup(rows.toArray(new String[0][])));
    }

    private static void balance(Context app, String token, long tg, long chatId) throws Exception {
        long bal = BotStore.balance(app, tg);
        TelegramApi.send(token, chatId, "💰 আপনার ব্যালেন্স: " + taka(bal), TelegramApi.markup(
                new String[]{"➕ ডিপোজিট|dep"},
                new String[]{"🏠 মেনু|menu"}));
    }

    private static void packageDetail(Context app, String token, long tg, long chatId, String pid) throws Exception {
        JSONObject p = activePackage(app, pid);
        if (p == null) {
            TelegramApi.send(token, chatId, "এই প্যাকেজটি এখন পাওয়া যাচ্ছে না।", TelegramApi.markup(new String[]{"🏠 মেনু|menu"}));
            return;
        }
        BotStore.setState(app, tg, "link", new JSONObject().put("pid", pid).toString());
        TelegramApi.send(token, chatId, "📦 " + p.optString("name") + "\n💰 মূল্য: " + taka(paisaOf(p))
                + "\n\nঅর্ডার করতে আপনার পেজ বা প্রোফাইলের লিংক পাঠান (https:// দিয়ে শুরু)।", TelegramApi.markup(
                new String[]{"❌ বাতিল|menu"}));
    }

    private static void orderLink(Context app, String token, long tg, long chatId, String text) throws Exception {
        if (!text.startsWith("https://") && !text.startsWith("http://")) {
            TelegramApi.send(token, chatId, "দয়া করে https:// দিয়ে শুরু হওয়া সম্পূর্ণ লিংক পাঠান।", null);
            return;
        }
        JSONObject draft = draftOf(app, tg);
        JSONObject p = activePackage(app, draft.optString("pid"));
        if (p == null) {
            BotStore.setState(app, tg, "", "");
            TelegramApi.send(token, chatId, "এই প্যাকেজটি এখন পাওয়া যাচ্ছে না।", TelegramApi.markup(new String[]{"🏠 মেনু|menu"}));
            return;
        }
        draft.put("link", text);
        BotStore.setState(app, tg, "", draft.toString());
        showSummary(app, token, tg, chatId, p, text);
    }

    private static void showSummary(Context app, String token, long tg, long chatId, JSONObject p, String link) throws Exception {
        long cost = paisaOf(p);
        long bal = BotStore.balance(app, tg);
        StringBuilder t = new StringBuilder("🧾 অর্ডার সারাংশ\n\nপ্যাকেজ: ").append(p.optString("name"))
                .append("\nলিংক: ").append(link)
                .append("\nমূল্য: ").append(taka(cost))
                .append("\nআপনার ব্যালেন্স: ").append(taka(bal));
        List<String[]> rows = new ArrayList<>();
        if (bal >= cost) {
            t.append("\n\nনিশ্চিত করতে নিচের বাটনে ক্লিক করুন।");
            rows.add(new String[]{"✅ অর্ডার নিশ্চিত করুন|buy"});
        } else {
            t.append("\n\n⚠️ ব্যালেন্স কম। আগে ডিপোজিট করুন।");
            rows.add(new String[]{"➕ ডিপোজিট করুন|dep"});
        }
        rows.add(new String[]{"❌ বাতিল|menu"});
        TelegramApi.send(token, chatId, t.toString(), TelegramApi.markup(rows.toArray(new String[0][])));
    }

    private static void placeOrder(Context app, String token, long tg, long chatId) throws Exception {
        JSONObject draft = draftOf(app, tg);
        JSONObject p = activePackage(app, draft.optString("pid"));
        String link = draft.optString("link");
        if (p == null || link.isEmpty()) {
            BotStore.setState(app, tg, "", "");
            TelegramApi.send(token, chatId, "কিছু নিশ্চিত করার নেই। আগে একটি প্যাকেজ বেছে নিন।", TelegramApi.markup(new String[]{"🏠 মেনু|menu"}));
            return;
        }
        SmmStore.Panel panel = SmmStore.findPanel(SmmStore.panels(app), panelId(app, p));
        if (panel == null || !panel.hasKey()) {
            TelegramApi.send(token, chatId, "এই প্যাকেজটি এখন চালু নেই। অ্যাডমিনের সাথে যোগাযোগ করুন।", null);
            return;
        }
        long cost = paisaOf(p);
        int qty = (int) p.optLong("qty");
        BotStore.setState(app, tg, "", "");
        if (!BotStore.takeBalance(app, tg, cost)) {
            TelegramApi.send(token, chatId, "আপনার ব্যালেন্স কম। আগে ডিপোজিট করুন।", TelegramApi.markup(new String[]{"➕ ডিপোজিট|dep"}));
            return;
        }
        SmmStore.Service s = toService(app, p);
        SmmStore.Order order = SmmStore.addOrder(app, panel, s, link, qty, "tg:" + tg);
        BotStore.addBotOrder(app, order.id, tg, s.name, qty, cost);
        try {
            String panelOrder = SmmApi.order(panel.url, SmmStore.key(panel), s.serviceId, link, qty);
            SmmStore.setResult(app, order.id, SmmStore.ORDERED, panelOrder);
            TelegramApi.send(token, chatId, "✅ অর্ডার সফল হয়েছে!\n\nপ্যাকেজ: " + s.name + "\nচার্জ: " + taka(cost)
                    + "\nবাকি ব্যালেন্স: " + taka(BotStore.balance(app, tg)) + "\n\nআমাদের সাথে থাকার জন্য ধন্যবাদ।",
                    TelegramApi.markup(new String[]{"🧾 আমার অর্ডার|ord"}));
        } catch (SmmApi.ApiException e) {
            if (e.uncertain) {
                SmmStore.setResult(app, order.id, SmmStore.UNKNOWN, null);
                TelegramApi.send(token, chatId, "⏳ অর্ডারের অবস্থা যাচাই হচ্ছে। কিছু সমস্যা হলে অ্যাডমিনের সাথে যোগাযোগ করুন।", null);
            } else {
                SmmStore.setResult(app, order.id, SmmStore.FAILED, null);
                BotStore.addBalance(app, tg, cost);
                TelegramApi.send(token, chatId, "❌ অর্ডার সম্পন্ন হয়নি। আপনার ব্যালেন্স ফেরত দেওয়া হয়েছে।", null);
            }
        }
    }

    private static void orders(Context app, String token, long tg, long chatId) throws Exception {
        StringBuilder t = new StringBuilder("🧾 আপনার সাম্প্রতিক অর্ডার:");
        int shown = 0;
        for (SmmStore.Order o : SmmStore.orders(app)) {
            if (!("tg:" + tg).equals(o.phone)) {
                continue;
            }
            t.append("\n• ").append(o.serviceName).append(" × ").append(o.qty).append("  —  ").append(statusBn(o));
            if (++shown >= 10) {
                break;
            }
        }
        if (shown == 0) {
            t.append("\n\nএখনো কোনো অর্ডার নেই।");
        }
        TelegramApi.send(token, chatId, t.toString(), TelegramApi.markup(new String[]{"🏠 মেনু|menu"}));
    }

    private static String statusBn(SmmStore.Order o) {
        if (SmmStore.FAILED.equals(o.status)) {
            return "ব্যর্থ, ব্যালেন্স ফেরত";
        }
        if (!SmmStore.ORDERED.equals(o.status)) {
            return "যাচাই চলছে";
        }
        String raw = o.lastStatus == null ? "" : o.lastStatus.toLowerCase(Locale.US);
        if (raw.contains("complet")) {
            return "সম্পন্ন";
        }
        if (raw.contains("pending")) {
            return "অপেক্ষায়";
        }
        return "চলছে";
    }

    // ---- deposits ----

    private static void depositStart(Context app, String token, long tg, long chatId) throws Exception {
        List<String[]> rows = new ArrayList<>();
        for (String m : BotStore.METHODS) {
            if (!BotStore.number(app, m).isEmpty()) {
                rows.add(new String[]{BotStore.methodLabel(m) + "|m:" + m});
            }
        }
        if (rows.isEmpty()) {
            TelegramApi.send(token, chatId, "ডিপোজিট এখন চালু নেই। কিছুক্ষণ পর আবার চেষ্টা করুন।", TelegramApi.markup(new String[]{"🏠 মেনু|menu"}));
            return;
        }
        rows.add(new String[]{"🏠 মেনু|menu"});
        BotStore.setState(app, tg, "method", "");
        TelegramApi.send(token, chatId, "➕ ডিপোজিট\n\nকোন মাধ্যমে টাকা পাঠাবেন?", TelegramApi.markup(rows.toArray(new String[0][])));
    }

    /** The customer picked a method: show its number with a copy button and the steps to follow. */
    private static void methodChosen(Context app, String token, long tg, long chatId, String method) throws Exception {
        if (!"method".equals(BotStore.step(app, tg))) {
            home(app, token, chatId, "বন্ধু");
            return;
        }
        String number = BotStore.number(app, method);
        if (number.isEmpty()) {
            TelegramApi.send(token, chatId, "এই মাধ্যমটি এখন চালু নেই। অন্য একটি বেছে নিন।", null);
            return;
        }
        JSONObject draft = new JSONObject().put("method", method);
        BotStore.setState(app, tg, "amount", draft.toString());
        String label = BotStore.methodLabel(method);
        boolean payment = BotStore.isPaymentNumber(app, method);
        String kind = payment ? "পেমেন্ট নম্বর (Payment)" : "ব্যক্তিগত নম্বর (Send Money)";
        String action = payment ? "পেমেন্ট" : "Send Money";
        TelegramApi.send(token, chatId, label + " ডিপোজিট\n\n" + kind + ":\n" + number
                + "\n\nধাপ ১: নিচের বাটনে চাপলে নম্বরটি কপি হবে।"
                + "\nধাপ ২: " + label + " অ্যাপ থেকে ওই নম্বরে " + action + " করে টাকা পাঠান।"
                + "\nধাপ ৩: কত টাকা পাঠিয়েছেন তার পরিমাণ লিখে পাঠান (সর্বনিম্ন " + BotStore.minDeposit(app) + "৳)।"
                + "\nধাপ ৪: পেমেন্টের SMS থেকে TrxID লিখে পাঠান।",
                TelegramApi.markup(
                        new String[]{"📋 " + label + " নম্বর কপি করুন|copy:" + number},
                        new String[]{"🏠 মেনু|menu"}));
    }

    private static void depositAmount(Context app, String token, long tg, long chatId, String text) throws Exception {
        double bdt;
        try {
            bdt = Double.parseDouble(text.replace(",", ""));
        } catch (NumberFormatException e) {
            bdt = -1;
        }
        if (bdt < BotStore.minDeposit(app)) {
            TelegramApi.send(token, chatId, "সর্বনিম্ন " + BotStore.minDeposit(app) + "৳ ডিপোজিট করতে হবে। সঠিক পরিমাণ লিখুন।", null);
            return;
        }
        JSONObject draft = draftOf(app, tg);
        draft.put("paisa", Math.round(bdt * 100.0));
        BotStore.setState(app, tg, "trx", draft.toString());
        TelegramApi.send(token, chatId, "ধন্যবাদ। এখন পেমেন্টের SMS থেকে TrxID লিখে পাঠান।", null);
    }

    private static void depositTrx(Context app, String token, long tg, long chatId, String name, String text) throws Exception {
        String trx = text.trim().toUpperCase(Locale.US);
        if (!trx.matches("[A-Z0-9]{6,20}")) {
            TelegramApi.send(token, chatId, "এটি TrxID মনে হচ্ছে না। SMS থেকে সঠিক TrxID লিখে পাঠান।", null);
            return;
        }
        JSONObject draft = draftOf(app, tg);
        BotStore.setState(app, tg, "", "");
        long paisa = draft.optLong("paisa", 0L);
        String method = draft.optString("method", "");
        JSONObject dep = BotStore.submitDeposit(app, tg, name, paisa, method, trx);
        if (dep == null) {
            TelegramApi.send(token, chatId, "এই TrxID টি আগেই ব্যবহার করা হয়েছে।", null);
            return;
        }
        if (BotStore.CONFIRMED.equals(dep.optString("status"))) {
            TelegramApi.send(token, chatId, "✅ পেমেন্ট নিশ্চিত হয়েছে! " + taka(paisa) + " যোগ হয়েছে।\nবর্তমান ব্যালেন্স: "
                    + taka(BotStore.balance(app, tg)), TelegramApi.markup(new String[]{"📦 প্যাকেজ দেখুন|menu"}));
            return;
        }
        TelegramApi.send(token, chatId, "⏳ আপনার ডিপোজিট (" + taka(paisa) + ") যাচাই হচ্ছে। সাধারণত কিছুক্ষণের মধ্যে নিশ্চিত হবে।", TelegramApi.markup(
                new String[]{"🏠 মেনু|menu"}));
        long admin = BotStore.adminId(app);
        if (admin != 0L) {
            TelegramApi.send(token, admin, "New deposit " + BotStore.money(paisa) + " via " + BotStore.methodLabel(method)
                    + "\nTrxID: " + trx + "\nCustomer: " + name + " (" + tg + ")", TelegramApi.markup(
                    new String[]{"Approve|da:" + dep.getString("id"), "Reject|dr:" + dep.getString("id")}));
        }
    }

    /** Tells a customer that their order finished. Called from the background order check. */
    static void orderCompleted(Context app, SmmStore.Order o) {
        if (o.phone == null || !o.phone.startsWith("tg:")) {
            return;
        }
        try {
            long tg = Long.parseLong(o.phone.substring(3));
            String token = BotStore.token(app);
            if (token.isEmpty()) {
                return;
            }
            TelegramApi.send(token, tg, "✅ আপনার অর্ডার সম্পন্ন হয়েছে!\n\nপ্যাকেজ: " + o.serviceName
                    + "\n\nআরও প্যাকেজ দেখতে /start লিখুন। ধন্যবাদ!", null);
        } catch (NumberFormatException ignored) {
            // not a customer order
        }
    }

    /** Tells the customer that a deposit was confirmed (automatically or by the admin). */
    static void depositConfirmed(Context app, String token, JSONObject dep) throws Exception {
        long tg = dep.getLong("tg");
        TelegramApi.send(token, tg, "✅ পেমেন্ট নিশ্চিত হয়েছে! " + taka(dep.getLong("paisa")) + " যোগ হয়েছে।\nবর্তমান ব্যালেন্স: "
                + taka(BotStore.balance(app, tg)), null);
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

    /** Approve or reject from the app's own screen. Runs on the background thread. */
    static void decideFromApp(Context app, String id, boolean approve) {
        try {
            decide(app, BotStore.token(app), id, approve, BotStore.adminId(app));
        } catch (Exception e) {
            CrashLog.record("bot", e);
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
            depositConfirmed(app, token, d);
            TelegramApi.send(token, adminChat, "Approved " + BotStore.money(d.getLong("paisa")) + " for " + tg + ".", null);
        } else {
            TelegramApi.send(token, tg, "❌ আপনার ডিপোজিট (" + taka(d.getLong("paisa")) + ") অনুমোদন হয়নি। ভুল মনে হলে অ্যাডমিনের সাথে যোগাযোগ করুন।", null);
            TelegramApi.send(token, adminChat, "Rejected deposit of " + tg + ".", null);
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
        TelegramApi.send(token, tg, "✅ আপনার ব্যালেন্সে " + taka(paisa) + " যোগ হয়েছে। বর্তমান ব্যালেন্স: "
                + taka(BotStore.balance(app, tg)), null);
        TelegramApi.send(token, adminChat, "Added " + BotStore.money(paisa) + " to " + tg + ".", null);
    }

    // ---- packages and money ----

    /** An enabled package by id, or null when it is missing or switched off. */
    private static JSONObject activePackage(Context app, String id) throws JSONException {
        if (id == null || id.isEmpty()) {
            return null;
        }
        JSONObject p = BotStore.packageById(app, id);
        return p == null || !p.optBoolean("on", false) ? null : p;
    }

    /** The package's own SMM panel, else the default panel, else the first panel. */
    static String panelId(Context app, JSONObject p) {
        List<SmmStore.Panel> all = SmmStore.panels(app);
        String own = p.optString("panel", "");
        if (!own.isEmpty() && SmmStore.findPanel(all, own) != null) {
            return own;
        }
        String def = BotStore.defaultPanel(app);
        if (!def.isEmpty() && SmmStore.findPanel(all, def) != null) {
            return def;
        }
        return all.isEmpty() ? "" : all.get(0).id;
    }

    private static SmmStore.Service toService(Context app, JSONObject p) {
        SmmStore.Service s = new SmmStore.Service();
        s.id = p.optString("id");
        s.panelId = panelId(app, p);
        s.serviceId = p.optString("sid");
        s.name = p.optString("name");
        s.price = String.valueOf(p.optDouble("price", 0));
        s.min = p.optLong("qty", 0L);
        s.max = s.min;
        return s;
    }

    /** Package price in paisa (1 BDT = 100 paisa). */
    static long paisaOf(JSONObject p) {
        return Math.round(p.optDouble("price", 0) * 100.0);
    }

    /** Customer-facing amount: ৳79 or ৳79.50. */
    static String taka(long paisa) {
        long whole = paisa / 100;
        long frac = paisa % 100;
        return frac == 0 ? "৳" + whole : String.format(Locale.US, "৳%d.%02d", whole, frac);
    }

    private static JSONObject draftOf(Context app, long tg) throws JSONException {
        String raw = BotStore.draft(app, tg);
        return raw == null || raw.isEmpty() ? new JSONObject() : new JSONObject(raw);
    }
}
