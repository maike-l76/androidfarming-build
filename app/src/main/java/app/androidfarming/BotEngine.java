package app.androidfarming;

import android.content.Context;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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

    static final String BTN_PACKAGES = "📦 Packages · প্যাকেজ";
    static final String BTN_BALANCE = "💰 Balance · ব্যালেন্স";
    static final String BTN_DEPOSIT = "➕ Deposit · ডিপোজিট";
    static final String BTN_ORDERS = "🧾 My Orders · অর্ডার";
    static final String BTN_SUPPORT = "💬 Support · সাপোর্ট";

    /** English headings shown beside the Bangla ones. */
    private static final Map<String, String> EN_TITLE = new HashMap<>();
    /** English labels shown beside the Bangla row labels. */
    private static final Map<String, String> EN_LABEL = new HashMap<>();
    static {
        EN_TITLE.put("আমাদের প্যাকেজ তালিকা", "Our Packages");
        EN_TITLE.put("সাপোর্ট", "Support");
        EN_TITLE.put("আগে গ্রুপে যোগ দিন", "Join the group first");
        EN_TITLE.put("আমার অর্ডার", "My Orders");
        EN_TITLE.put("অর্ডার সারাংশ", "Order Summary");
        EN_TITLE.put("আমার ব্যালেন্স", "My Balance");
        EN_TITLE.put("ডিপোজিট", "Deposit");
        EN_TITLE.put("অর্ডার প্রক্রিয়াকরণ", "Processing Order");
        EN_TITLE.put("অর্ডার গৃহীত হয়েছে", "Order Placed");
        EN_TITLE.put("অর্ডার সম্পন্ন হয়েছে", "Order Completed");
        EN_TITLE.put("অর্ডার যাচাই চলছে", "Verifying Order");
        EN_TITLE.put("অর্ডার সম্পন্ন হয়নি", "Order Failed");
        EN_TITLE.put("পেমেন্ট নিশ্চিত হয়েছে", "Payment Confirmed");
        EN_TITLE.put("ডিপোজিট যাচাই চলছে", "Deposit Verifying");
        EN_TITLE.put("ডিপোজিট অনুমোদন হয়নি", "Deposit Not Approved");
        EN_TITLE.put("ব্যালেন্স যোগ হয়েছে", "Balance Added");
        EN_TITLE.put("প্যাকেজ বেছে নিন", "Choose a Package");
        EN_TITLE.put("সারাংশ", "Summary");
        EN_TITLE.put("এডমিন প্যানেল", "Admin Panel");
        EN_TITLE.put("অর্ডারের বিবরণ", "Order Details");
        EN_LABEL.put("মূল্য", "Price");
        EN_LABEL.put("পরিমাণ", "Amount");
        EN_LABEL.put("প্যাকেজ", "Package");
        EN_LABEL.put("লিংক", "Link");
        EN_LABEL.put("চার্জ", "Charge");
        EN_LABEL.put("বাকি ব্যালেন্স", "Remaining");
        EN_LABEL.put("আপনার ব্যালেন্স", "Your Balance");
        EN_LABEL.put("বর্তমান ব্যালেন্স", "Current Balance");
        EN_LABEL.put("জমা হয়েছে", "Credited");
        EN_LABEL.put("নম্বর", "Number");
        EN_LABEL.put("ধরন", "Type");
        EN_LABEL.put("যোগ হয়েছে", "Added");
        EN_LABEL.put("🎁 অফার", "Offer");
        EN_LABEL.put("অবস্থা", "Status");
        EN_LABEL.put("সময়", "Date");
    }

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
        long lastFunds = 0L;
        boolean commandsSet = false;
        while (running) {
            String token = BotStore.token(app);
            if (token.isEmpty()) {
                running = false;
                break;
            }
            if (!commandsSet) {
                // Keeps the Menu button hidden; the keyboard toggle next to the message box stays.
                commandsSet = TelegramApi.clearMenuCommands(token);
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
            if (running && System.currentTimeMillis() - lastFunds > FUNDS_RETRY_MS) {
                lastFunds = System.currentTimeMillis();
                try {
                    BotFunds.retry(app, token);
                } catch (Throwable th) {
                    CrashLog.record("bot-funds", th);
                }
            }
        }
    }

    private static final long FUNDS_RETRY_MS = 60000L;

    private static void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
            running = false;
        }
    }

    // ---- routing ----

    private static void handle(Context app, String token, JSONObject u) throws Exception {
        if (u.has("chat_member")) {
            groupJoined(app, token, u.getJSONObject("chat_member"));
            return;
        }
        JSONObject who = u.has("callback_query") ? u.getJSONObject("callback_query").optJSONObject("from")
                : u.optJSONObject("message") == null ? null : u.getJSONObject("message").optJSONObject("from");
        if (who != null) {
            BotStore.noteUser(app, who.optLong("id"));
        }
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
            TelegramApi.sendHtml(token, chatId, "🔕  প্রচারমূলক বার্তা বন্ধ করা হয়েছে।\n\n"
                    + "অর্ডার ও ডিপোজিটের বার্তা আগের মতোই আসবে। আবার পেতে /start লিখুন।", null);
            return;
        }
        if (!text.startsWith("/start") && needsJoin(app, tg)) {
            joinPrompt(app, token, chatId);
            return;
        }
        if (menuButton(app, token, tg, chatId, text)) {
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
        } else if ("pfq".equals(step)) {
            pageFollowQty(app, token, tg, chatId, pageNumber(text));
        } else if ("link".equals(step)) {
            orderLink(app, token, tg, chatId, text);
        } else {
            home(app, token, chatId);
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
        if (cmd.equals("/start")) {
            BotStore.setOptOut(app, tg, false);
            BotStore.setState(app, tg, "", "");
            if (needsJoin(app, tg)) {
                // One step: the customer is asked to join the group straight away, no second Start press.
                TelegramApi.sendHtml(token, chatId, head("👋", "স্বাগতম, " + name)
                        + "\n\nপ্যাকেজ কিনতে, ব্যালেন্স দেখতে ও অর্ডার ট্র্যাক করতে নিচের মেনু ব্যবহার করুন।",
                        TelegramApi.replyMenu(menuRows()));
                joinPrompt(app, token, chatId);
                return;
            }
            TelegramApi.sendWithMenu(token, chatId, head("👋", "স্বাগতম, " + name)
                    + "\n\nআমাদের প্যাকেজ কিনতে ও অর্ডার ট্র্যাক করতে নিচের মেনু ব্যবহার করুন।",
                    TelegramApi.replyMenu(menuRows()));
            home(app, token, chatId);
            if (admin) {
                adminMenu(token, chatId);
            }
        } else if (cmd.equals("/menu")) {
            BotStore.setState(app, tg, "", "");
            home(app, token, chatId);
            if (admin) {
                adminMenu(token, chatId);
            }
        } else if (cmd.equals("/balance")) {
            balance(app, token, tg, chatId);
        } else if (cmd.equals("/orders")) {
            orders(app, token, tg, chatId);
        } else if (admin && cmd.equals("/help")) {
            adminHelp(token, chatId);
        } else if (admin && cmd.equals("/pending")) {
            listPending(app, token, chatId);
        } else if (admin && (cmd.equals("/approve") || cmd.equals("/reject")) && parts.length > 1) {
            decide(app, token, parts[1], cmd.equals("/approve"), chatId);
        } else if (admin && cmd.equals("/pageprice")) {
            if (parts.length > 1) {
                try {
                    BotStore.setPageFollowPrice(app, Double.parseDouble(parts[1]));
                } catch (NumberFormatException e) {
                    TelegramApi.sendHtml(token, chatId, "🟡 সঠিক সংখ্যা দিন। যেমন: /pageprice 2.5", null);
                    return;
                }
            }
            double per = BotStore.pageFollowPrice(app);
            TelegramApi.sendHtml(token, chatId, "📄 পেইজ ফলো: প্রতি ফলো " + (per <= 0 ? "বন্ধ (দাম নেই)" : taka(Math.round(per * 100.0)))
                    + "\nসার্ভারে পেইজ: " + pageCount(app)
                    + "\nদাম বদলাতে: /pageprice 2.5 (০ দিলে মেনু বন্ধ)", null);
        } else if (admin && cmd.equals("/credit") && parts.length > 2) {
            adminCredit(app, token, chatId, parts[1], parts[2]);
        } else {
            home(app, token, chatId);
        }
    }

    private static void callback(Context app, String token, JSONObject cq) throws Exception {
        TelegramApi.answer(token, cq.getString("id"));
        JSONObject from = cq.getJSONObject("from");
        long tg = from.getLong("id");
        long chatId = cq.getJSONObject("message").getJSONObject("chat").getLong("id");
        String data = cq.optString("data", "");
        boolean admin = isAdmin(app, tg);
        if (data.equals("gstart")) {
            joinPrompt(app, token, chatId);
            return;
        }
        if (data.equals("gverify")) {
            verifyJoin(app, token, tg, chatId, cq.getJSONObject("message").optLong("message_id", 0L));
            return;
        }
        if (needsJoin(app, tg)) {
            joinPrompt(app, token, chatId);
            return;
        }
        // A step the customer has moved past is removed: the package list vanishes once a package is chosen.
        long stepMessage = cq.getJSONObject("message").optLong("message_id", 0L);
        if (stepMessage != 0L && (data.startsWith("p:") || data.startsWith("m:") || data.equals("buy")
                || data.equals("pf") || data.equals("own") || data.startsWith("pfq:"))) {
            TelegramApi.delete(token, chatId, stepMessage);
        }
        if (data.equals("menu")) {
            BotStore.setState(app, tg, "", "");
            home(app, token, chatId);
        } else if (data.equals("bal")) {
            balance(app, token, tg, chatId);
        } else if (data.equals("ord")) {
            orders(app, token, tg, chatId);
        } else if (data.startsWith("ord:")) {
            orderPage(app, token, tg, chatId, pageNumber(data.substring(4)),
                    cq.getJSONObject("message").optLong("message_id", 0L));
        } else if (data.equals("dep")) {
            depositStart(app, token, tg, chatId);
        } else if (data.equals("own")) {
            ownSection(app, token, tg, chatId);
        } else if (data.equals("pf")) {
            pageFollowStart(app, token, tg, chatId);
        } else if (data.startsWith("pfq:")) {
            pageFollowQty(app, token, tg, chatId, pageNumber(data.substring(4)));
        } else if (data.startsWith("p:")) {
            packageDetail(app, token, tg, chatId, data.substring(2));
        } else if (data.startsWith("m:")) {
            methodChosen(app, token, tg, chatId, data.substring(2));
        } else if (data.equals("buy")) {
            placeOrder(app, token, tg, chatId);
        } else if (admin && data.equals("fretry")) {
            int sent = BotFunds.retry(app, token);
            int left = BotFunds.waiting(app).size();
            if (sent == 0) {
                TelegramApi.sendHtml(token, chatId, left == 0 ? "ℹ️ জমা থাকা কোনো অর্ডার নেই।"
                        : "🚨 এখনও API-তে ব্যালেন্স নেই। জমা আছে: " + left + " টি। ব্যালেন্স যোগ করে আবার চাপুন।", null);
            }
        } else if (admin && data.equals("adm")) {
            adminMenu(token, chatId);
        } else if (admin && data.equals("asum")) {
            adminSummary(app, token, chatId);
        } else if (admin && data.equals("apend")) {
            listPending(app, token, chatId);
        } else if (admin && data.equals("ahelp")) {
            adminHelp(token, chatId);
        } else if (admin && data.startsWith("da:")) {
            decide(app, token, data.substring(3), true, chatId);
        } else if (admin && data.startsWith("dr:")) {
            decide(app, token, data.substring(3), false, chatId);
        } else {
            home(app, token, chatId);
        }
    }

    private static String[][] menuRows() {
        return new String[][]{
            {BTN_PACKAGES},
            {BTN_BALANCE, BTN_DEPOSIT},
            {BTN_ORDERS, BTN_SUPPORT}};
    }

    /** Handles taps on the bottom menu. Returns true when the text was one of its buttons. */
    private static boolean menuButton(Context app, String token, long tg, long chatId, String text) throws Exception {
        // Both the current labels and the older Bangla-only labels still work, so old keyboards keep responding.
        if (is(text, BTN_PACKAGES, "📦 প্যাকেজ · Packages", "📦 প্যাকেজ")) {
            BotStore.setState(app, tg, "", "");
            home(app, token, chatId);
        } else if (is(text, BTN_BALANCE, "💰 ব্যালেন্স · Balance", "💰 আমার ব্যালেন্স", "💰 ব্যালেন্স")) {
            BotStore.setState(app, tg, "", "");
            balance(app, token, tg, chatId);
        } else if (is(text, BTN_DEPOSIT, "➕ ডিপোজিট · Deposit", "➕ ডিপোজিট")) {
            depositStart(app, token, tg, chatId);
        } else if (is(text, BTN_ORDERS, "🧾 অর্ডার · Orders", "🧾 আমার অর্ডার", "🧾 অর্ডার")) {
            BotStore.setState(app, tg, "", "");
            orders(app, token, tg, chatId);
        } else if (is(text, BTN_SUPPORT, "💬 সাপোর্ট · Support", "💬 সাপোর্ট")) {
            BotStore.setState(app, tg, "", "");
            support(app, token, chatId);
        } else {
            return false;
        }
        return true;
    }

    /** Support opens a direct chat with the admin. The customer writes there, not in this bot. */
    private static void support(Context app, String token, long chatId) throws Exception {
        long admin = BotStore.adminId(app);
        if (admin == 0L) {
            TelegramApi.sendHtml(token, chatId, "🔵 সাপোর্ট এখন বন্ধ আছে। কিছুক্ষণ পর আবার চেষ্টা করুন।", null);
            return;
        }
        String custom = BotStore.supportText(app);
        String body = custom.isEmpty()
                ? "নিচের বাটনে চাপলে সরাসরি আমাদের অ্যাডমিনের সাথে চ্যাট শুরু হবে।\nসেখানে আপনার প্রশ্ন বা সমস্যাটি লিখে পাঠান।"
                : esc(custom);
        TelegramApi.sendHtml(token, chatId, head("💬", "সাপোর্ট") + "\n\n" + body,
                TelegramApi.markup(new String[]{"💬 অ্যাডমিনের সাথে চ্যাট করুন|url:tg://user?id=" + admin}));
    }

    /** True when the admin set a group and this customer has not joined it and verified yet. */
    private static boolean needsJoin(Context app, long tg) throws JSONException {
        return !BotStore.group(app).isEmpty() && !isAdmin(app, tg) && !BotStore.joined(app, tg);
    }

    /** Asks the customer to join the group, then press Verify. */
    private static void joinPrompt(Context app, String token, long chatId) throws Exception {
        String group = BotStore.group(app);
        if (group.isEmpty()) {
            home(app, token, chatId);
            return;
        }
        long id = TelegramApi.sendGetId(token, chatId, joinText(""), joinMarkup(group));
        if (id != 0L) {
            BotStore.setJoinPrompt(app, chatId, id);
        }
    }

    private static String joinText(String note) {
        return head("🔒", "আগে গ্রুপে যোগ দিন")
                + "\n\nবট ব্যবহার করতে আমাদের গ্রুপে যোগ দিন।\n\n"
                + "যোগ দিলেই বট নিজে থেকে চালু হবে, আর কিছু করতে হবে না।" + note;
    }

    private static JSONObject joinMarkup(String group) throws Exception {
        return TelegramApi.markup(new String[]{"👥 গ্রুপে যোগ দিন|url:https://t.me/" + group.substring(1)},
                new String[]{"✅ Joined, start · যোগ দিয়েছি, চালু করুন|gverify"});
    }

    /** Removes the join message (and the one the button was on) once the customer is in. */
    private static void clearJoinPrompt(Context app, String token, long tg, long buttonMessage) throws Exception {
        long id = BotStore.joinPromptId(app, tg);
        if (id != 0L) {
            TelegramApi.delete(token, tg, id);
        }
        if (buttonMessage != 0L && buttonMessage != id) {
            TelegramApi.delete(token, tg, buttonMessage);
        }
        BotStore.setJoinPrompt(app, tg, 0L);
    }

    /**
     * Telegram tells the bot when someone joins the group (the bot must be an admin there). The joiner is
     * verified at once and sent the bot menu, so the customer does not need to press Verify.
     */
    private static void groupJoined(Context app, String token, JSONObject update) throws Exception {
        String group = BotStore.group(app);
        JSONObject chat = update.optJSONObject("chat");
        if (group.isEmpty() || chat == null || !group.equalsIgnoreCase("@" + chat.optString("username"))) {
            return;
        }
        JSONObject now = update.optJSONObject("new_chat_member");
        String status = now == null ? "" : now.optString("status");
        if ("left".equals(status) || "kicked".equals(status)) {
            // Leaving the group locks the bot again: the next message asks the customer to rejoin.
            BotStore.setJoined(app, now.getJSONObject("user").getLong("id"), false);
            return;
        }
        if (!"member".equals(status) && !"administrator".equals(status) && !"creator".equals(status)) {
            return;
        }
        long tg = now.getJSONObject("user").getLong("id");
        if (BotStore.joined(app, tg)) {
            return;
        }
        BotStore.setJoined(app, tg, true);
        clearJoinPrompt(app, token, tg, 0L);
        home(app, token, tg);
    }

    /** Checks the group membership; a member is let in, anyone else is asked to join first. */
    private static void verifyJoin(Context app, String token, long tg, long chatId, long buttonMessage) throws Exception {
        String group = BotStore.group(app);
        boolean member;
        try {
            member = TelegramApi.isMember(token, group, tg);
        } catch (Exception e) {
            // Telegram cannot check membership (for example, the bot is not an admin of the group yet).
            String note = "\n\n⚠️ এখন যাচাই করা যাচ্ছে না। কিছুক্ষণ পরে আবার চেষ্টা করুন।";
            if (buttonMessage == 0L || !TelegramApi.edit(token, chatId, buttonMessage, joinText(note), joinMarkup(group))) {
                joinPrompt(app, token, chatId);
            }
            return;
        }
        if (!member) {
            String note = "\n\n⚠️ এখনো গ্রুপে পাওয়া যায়নি। যোগ দিয়ে আবার চাপুন।";
            if (buttonMessage == 0L || !TelegramApi.edit(token, chatId, buttonMessage, joinText(note), joinMarkup(group))) {
                joinPrompt(app, token, chatId);
            }
            return;
        }
        BotStore.setJoined(app, tg, true);
        clearJoinPrompt(app, token, tg, buttonMessage);
        home(app, token, chatId);
    }

    private static boolean isAdmin(Context app, long tg) {
        long admin = BotStore.adminId(app);
        return admin != 0L && admin == tg;
    }

    // ---- formatting ----

    /** A screen title: an icon, the English heading in bold, then the Bangla heading in brackets. */
    private static String head(String icon, String title) {
        String en = EN_TITLE.get(title);
        if (en == null) {
            return icon(icon) + "  <b>" + esc(title) + "</b>";
        }
        return icon(icon) + "  <b>" + esc(en) + "</b>  <i>(" + esc(title) + ")</i>";
    }

    /** A labelled line, such as "▸ Price (মূল্য): ৳79", with the English label in bold. */
    private static String row(String label, String value) {
        String en = EN_LABEL.get(label);
        if (en == null) {
            return "▸ <b>" + esc(label) + "</b>: " + esc(value);
        }
        return "▸ <b>" + en + "</b> <i>(" + esc(label) + ")</i>: " + esc(value);
    }

    private static boolean is(String text, String... labels) {
        for (String l : labels) {
            if (text.equals(l)) {
                return true;
            }
        }
        return false;
    }

    /** Icons are the normal emoji. */
    private static String icon(String ch) {
        return ch;
    }

    /** Escapes text for Telegram HTML, so names and admin-entered text cannot break a message. */
    private static String esc(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    // ---- customer screens ----

    /** The start screen: the balance, then the package list and the account buttons. */
    private static void home(Context app, String token, long chatId) throws Exception {
        List<String[]> rows = new ArrayList<>();
        if (hasOwnServices(app)) {
            rows.add(new String[]{"🖥 " + BotStore.ownLabel(app) + "|own"});
        }
        StringBuilder t = new StringBuilder(head("🟣", "প্যাকেজ বেছে নিন"));
        StringBuilder offers = new StringBuilder();
        for (JSONObject p : BotStore.packages(app)) {
            if (!p.optBoolean("on", false) || isOwn(p) || rows.size() >= MAX_PACKAGES + 1) {
                continue;
            }
            rows.add(new String[]{p.optString("name") + "  ·  " + taka(paisaOf(p)) + "|p:" + p.optString("id")});
            String offer = p.optString("offer", "").trim();
            if (!offer.isEmpty()) {
                offers.append("\n▸ <b>").append(esc(p.optString("name"))).append(":</b> ").append(esc(offer));
            }
        }
        if (offers.length() > 0) {
            t.append("\n\n🎁 বিশেষ অফার").append(offers);
        }
        if (rows.isEmpty()) {
            t.append("\n\nএখন কোনো প্যাকেজ নেই।");
        }
        rows.add(new String[]{"🧾 My Orders · আমার অর্ডার|ord"});
        TelegramApi.sendHtml(token, chatId, t.toString(), TelegramApi.markup(rows.toArray(new String[0][])));
    }

    private static void balance(Context app, String token, long tg, long chatId) throws Exception {
        long bal = BotStore.balance(app, tg);
        TelegramApi.sendHtml(token, chatId, head("💰", "আমার ব্যালেন্স")
                + "\n\n" + row("বর্তমান ব্যালেন্স", taka(bal))
                + "\n\nঅর্ডার করতে ব্যালেন্স যোগ করুন বা প্যাকেজ দেখুন।", TelegramApi.markup(
                new String[]{"➕ Deposit · ডিপোজিট|dep"},
                new String[]{"🏠 Packages · প্যাকেজ|menu"}));
    }

    private static void packageDetail(Context app, String token, long tg, long chatId, String pid) throws Exception {
        JSONObject p = activePackage(app, pid);
        if (p == null) {
            TelegramApi.sendHtml(token, chatId, "🔵 এই প্যাকেজটি এখন পাওয়া যাচ্ছে না।", TelegramApi.markup(new String[]{"🏠 Packages · প্যাকেজ|menu"}));
            return;
        }
        BotStore.setState(app, tg, "link", new JSONObject().put("pid", pid).toString());
        TelegramApi.sendHtml(token, chatId, head("🟣", p.optString("name"))
                + "\n\n" + row("মূল্য", taka(paisaOf(p)))
                + "\n" + row("পরিমাণ", count(p.optLong("qty")))
                + (p.optString("offer", "").trim().isEmpty() ? "" : "\n" + row("🎁 অফার", p.optString("offer").trim()))
                + "\n\nআপনার পেজ বা প্রোফাইলের লিংক পাঠান।", TelegramApi.markup(
                new String[]{"Close · বন্ধ করুন|menu"}));
    }

    private static void orderLink(Context app, String token, long tg, long chatId, String text) throws Exception {
        if (!text.startsWith("https://") && !text.startsWith("http://")) {
            TelegramApi.sendHtml(token, chatId, "🟡 সঠিক লিংক দিন। লিংকটি https:// দিয়ে শুরু হতে হবে।", null);
            return;
        }
        JSONObject draft = draftOf(app, tg);
        JSONObject p = draftPackage(app, draft);
        if (p == null) {
            BotStore.setState(app, tg, "", "");
            TelegramApi.sendHtml(token, chatId, "🔵 এই প্যাকেজটি এখন পাওয়া যাচ্ছে না।", TelegramApi.markup(new String[]{"🏠 Packages · প্যাকেজ|menu"}));
            return;
        }
        draft.put("link", text);
        BotStore.setState(app, tg, "", draft.toString());
        showSummary(app, token, tg, chatId, p, text);
    }

    private static void showSummary(Context app, String token, long tg, long chatId, JSONObject p, String link) throws Exception {
        long cost = paisaOf(p);
        long bal = BotStore.balance(app, tg);
        StringBuilder t = new StringBuilder(head("🧾", "অর্ডার সারাংশ"))
                .append("\n\n").append(row("প্যাকেজ", p.optString("name")))
                .append("\n").append(row("লিংক", link))
                .append("\n").append(row("মূল্য", taka(cost)))
                .append("\n\n");
        List<String[]> rows = new ArrayList<>();
        if (bal >= cost) {
            rows.add(new String[]{"🟢 Confirm order · অর্ডার নিশ্চিত করুন|buy"});
        } else {
            t.append("🟡 ব্যালেন্স কম।");
            rows.add(new String[]{"➕ Deposit · ডিপোজিট করুন|dep"});
        }
        rows.add(new String[]{"Close · বন্ধ করুন|menu"});
        TelegramApi.sendHtml(token, chatId, t.toString(), TelegramApi.markup(rows.toArray(new String[0][])));
    }

    private static void placeOrder(Context app, String token, long tg, long chatId) throws Exception {
        JSONObject draft = draftOf(app, tg);
        JSONObject p = draftPackage(app, draft);
        String link = draft.optString("link");
        if (p == null || link.isEmpty()) {
            BotStore.setState(app, tg, "", "");
            TelegramApi.sendHtml(token, chatId, "🔵 নিশ্চিত করার মতো কোনো অর্ডার নেই। প্রথমে একটি প্যাকেজ বেছে নিন।",
                    TelegramApi.markup(new String[]{"🏠 Packages · প্যাকেজ|menu"}));
            return;
        }
        boolean own = SmmStore.OWN.equals(panelId(app, p));
        SmmStore.Panel panel = own ? null : SmmStore.findPanel(SmmStore.panels(app), panelId(app, p));
        if (!own && (panel == null || !panel.hasKey())) {
            TelegramApi.sendHtml(token, chatId, "🟡 এই প্যাকেজটি এখন সাময়িকভাবে বন্ধ আছে। সাপোর্টে যোগাযোগ করুন।", null);
            return;
        }
        long cost = paisaOf(p);
        int qty = (int) p.optLong("qty");
        BotStore.setState(app, tg, "", "");
        if (!BotStore.takeBalance(app, tg, cost)) {
            TelegramApi.sendHtml(token, chatId, "🟡 ব্যালেন্স কম। প্রথমে ডিপোজিট করুন।", TelegramApi.markup(new String[]{"➕ Deposit · ডিপোজিট|dep"}));
            return;
        }
        SmmStore.Service s = toService(app, p);
        if (own) {
            // Own server: nothing is sent to an SMM panel. The order waits in the app until it is worked on.
            SmmStore.Panel ownPanel = new SmmStore.Panel();
            ownPanel.id = SmmStore.OWN;
            ownPanel.name = "নিজের সার্ভার";
            SmmStore.Order ownOrder = SmmStore.addOrder(app, ownPanel, s, link, qty, "tg:" + tg);
            BotStore.addBotOrder(app, ownOrder.id, tg, s.name, qty, cost);
            SmmStore.setResult(app, ownOrder.id, SmmStore.ORDERED, null);
            SmmStore.setStatusInfo(app, ownOrder.id, SmmStore.OWN_WAIT, "");
            Notifier.ownOrder(app, s.name, link, qty, SmmStore.ownPending(app).size());
            long ownMsg = TelegramApi.sendGetId(token, chatId, progress(s.name, 0), null);
            for (int step = 1; step < PROGRESS_FRAMES; step++) {
                pause(700L);
                if (ownMsg > 0) {
                    TelegramApi.edit(token, chatId, ownMsg, progress(s.name, step), null);
                }
            }
            finish(token, chatId, ownMsg, head("🟢", "অর্ডার গৃহীত হয়েছে")
                    + "\n\n" + row("প্যাকেজ", s.name)
                    + "\n" + row("চার্জ", taka(cost))
                    + "\n" + row("বাকি ব্যালেন্স", taka(BotStore.balance(app, tg)))
                    + "\n\n⏱ Your order completes within 1 to 12 hours · অর্ডার ১ থেকে ১২ ঘণ্টার মধ্যে সম্পন্ন হবে।\nTrack progress in 🧾 My Orders · অগ্রগতি জানতে 🧾 আমার অর্ডার বাটনে চাপুন।",
                    TelegramApi.markup(new String[]{"🧾 My Orders · আমার অর্ডার|ord"}));
            return;
        }
        SmmStore.Order order = SmmStore.addOrder(app, panel, s, link, qty, "tg:" + tg);
        BotStore.addBotOrder(app, order.id, tg, s.name, qty, cost);
        // One message animates while the order is placed, then shows the result in place.
        long msg = TelegramApi.sendGetId(token, chatId, progress(s.name, 0), null);
        for (int step = 1; step < PROGRESS_FRAMES; step++) {
            pause(700L);
            if (msg > 0) {
                TelegramApi.edit(token, chatId, msg, progress(s.name, step), null);
            }
        }
        try {
            String panelOrder = SmmApi.order(panel.url, SmmStore.key(panel), s.serviceId, link, qty);
            SmmStore.setResult(app, order.id, SmmStore.ORDERED, panelOrder);
            finish(token, chatId, msg, head("🟢", "অর্ডার গৃহীত হয়েছে")
                    + "\n\n" + row("প্যাকেজ", s.name)
                    + "\n" + row("চার্জ", taka(cost))
                    + "\n" + row("বাকি ব্যালেন্স", taka(BotStore.balance(app, tg)))
                    + "\n\n⏱ Your order completes within 1 to 12 hours · অর্ডার ১ থেকে ১২ ঘণ্টার মধ্যে সম্পন্ন হবে।\nTrack progress in 🧾 My Orders · অগ্রগতি জানতে 🧾 আমার অর্ডার বাটনে চাপুন।",
                    TelegramApi.markup(new String[]{"🧾 My Orders · আমার অর্ডার|ord"}));
        } catch (SmmApi.ApiException e) {
            if (e.uncertain) {
                SmmStore.setResult(app, order.id, SmmStore.UNKNOWN, null);
                finish(token, chatId, msg, head("🟡", "অর্ডার যাচাই চলছে")
                        + "\n\nকিছুক্ষণ পর 🧾 আমার অর্ডার থেকে অবস্থা দেখুন।", null);
            } else if (SmmApi.isNoFunds(e)) {
                // The panel account is out of balance: the order is accepted and kept; the admin is alarmed.
                BotFunds.queue(app, token, order, panel.name, s.name, link, qty);
                finish(token, chatId, msg, head("🟢", "অর্ডার গৃহীত হয়েছে")
                        + "\n\n" + row("প্যাকেজ", s.name)
                        + "\n" + row("চার্জ", taka(cost))
                        + "\n" + row("বাকি ব্যালেন্স", taka(BotStore.balance(app, tg)))
                        + "\n\n⏱ অর্ডারটি সারিতে আছে এবং শীঘ্রই শুরু হবে। Your order is queued and will start soon."
                        + "\nঅগ্রগতি জানতে 🧾 আমার অর্ডার বাটনে চাপুন।",
                        TelegramApi.markup(new String[]{"🧾 My Orders · আমার অর্ডার|ord"}));
            } else {
                SmmStore.setResult(app, order.id, SmmStore.FAILED, null);
                BotStore.addBalance(app, tg, cost);
                finish(token, chatId, msg, head("🔴", "অর্ডার সম্পন্ন হয়নি")
                        + "\n\n" + taka(cost) + " আপনার ব্যালেন্সে ফেরত দেওয়া হয়েছে।", null);
            }
        }
    }

    private static final int PROGRESS_FRAMES = 4;

    /** One frame of the order progress bar. */
    private static String progress(String title, int step) {
        String[] bars = {"▱▱▱▱▱", "▰▰▱▱▱", "▰▰▰▰▱", "▰▰▰▰▰"};
        return head("🔵", "অর্ডার প্রক্রিয়াকরণ")
                + "\n\n" + row("প্যাকেজ", title)
                + "\n" + bars[Math.min(step, bars.length - 1)]
                + "\n\nঅনুগ্রহ করে অপেক্ষা করুন।";
    }

    /** Shows the final text in the progress message, or sends it as a new message if editing fails. */
    private static void finish(String token, long chatId, long msg, String text, JSONObject markup) {
        if (msg <= 0 || !TelegramApi.edit(token, chatId, msg, text, markup)) {
            TelegramApi.sendHtml(token, chatId, text, markup);
        }
    }

    private static void pause(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** How many orders one page of My Orders shows. */
    private static final int ORDERS_PER_PAGE = 3;

    /** Opens My Orders on its first page as a new message. */
    private static void orders(Context app, String token, long tg, long chatId) throws Exception {
        orderPage(app, token, tg, chatId, 0, 0L);
    }

    /**
     * One page of the customer's orders, newest first, in the detail format.
     * When msgId is set (Next or Previous was tapped) that message is edited in place; otherwise a new one is sent.
     */
    private static void orderPage(Context app, String token, long tg, long chatId, int page, long msgId) throws Exception {
        List<SmmStore.Order> mine = new ArrayList<>();
        for (SmmStore.Order o : SmmStore.orders(app)) {
            if (("tg:" + tg).equals(o.phone)) {
                mine.add(o);
            }
        }
        java.util.Collections.sort(mine, (a, b) -> Long.compare(b.createdAt, a.createdAt));
        Map<String, Long> paisaById = new HashMap<>();
        for (JSONObject b : BotStore.botOrders(app)) {
            paisaById.put(b.optString("id"), b.optLong("paisa"));
        }
        int pages = Math.max(1, (mine.size() + ORDERS_PER_PAGE - 1) / ORDERS_PER_PAGE);
        int current = Math.max(0, Math.min(page, pages - 1));
        StringBuilder t = new StringBuilder(head("🧾", "আমার অর্ডার"));
        if (mine.isEmpty()) {
            t.append("\n\nNo orders yet. Start with 🏠 Packages · এখনো কোনো অর্ডার নেই। প্যাকেজ থেকে শুরু করুন।");
        } else {
            int from = current * ORDERS_PER_PAGE;
            int to = Math.min(from + ORDERS_PER_PAGE, mine.size());
            for (int i = from; i < to; i++) {
                SmmStore.Order o = mine.get(i);
                Long paisa = paisaById.get(o.id);
                t.append("\n\n").append(orderBlock(o, paisa == null ? 0L : paisa));
            }
            if (pages > 1) {
                t.append("\n\n📄 ").append(current + 1).append(" / ").append(pages);
            }
        }
        List<String[]> rows = new ArrayList<>();
        List<String> nav = new ArrayList<>();
        if (current > 0) {
            nav.add("⬅️ Previous · আগের|ord:" + (current - 1));
        }
        if (current < pages - 1) {
            nav.add("Next · পরবর্তী ➡️|ord:" + (current + 1));
        }
        if (!nav.isEmpty()) {
            rows.add(nav.toArray(new String[0]));
        }
        rows.add(new String[]{"🏠 Packages · প্যাকেজ|menu"});
        JSONObject markup = TelegramApi.markup(rows.toArray(new String[0][]));
        String text = t.toString();
        if (msgId <= 0L || !TelegramApi.edit(token, chatId, msgId, text, markup)) {
            TelegramApi.sendHtml(token, chatId, text, markup);
        }
    }

    private static int pageNumber(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** One order in the detail format: package, amount, charge, status, date and link. */
    private static String orderBlock(SmmStore.Order o, long paisa) {
        StringBuilder t = new StringBuilder();
        t.append(row("প্যাকেজ", o.serviceName)).append('\n')
                .append(row("পরিমাণ", count(o.qty))).append('\n');
        if (paisa > 0) {
            t.append(row("চার্জ", taka(paisa))).append('\n');
        }
        t.append(row("অবস্থা", statusBn(o))).append('\n');
        if (o.createdAt > 0) {
            String when = new java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US)
                    .format(new java.util.Date(o.createdAt));
            t.append(row("সময়", when)).append('\n');
        }
        t.append(row("লিংক", o.link));
        return t.toString();
    }

    private static String statusBn(SmmStore.Order o) {
        if (SmmStore.FAILED.equals(o.status)) {
            return "🔴 Failed, balance refunded · ব্যর্থ, ব্যালেন্স ফেরত দেওয়া হয়েছে";
        }
        if (SmmStore.WAIT_FUNDS.equals(o.status)) {
            return "🟡 Queued, starts soon · সারিতে আছে, শীঘ্রই শুরু হবে";
        }
        if (!SmmStore.ORDERED.equals(o.status)) {
            return "🟡 Verifying · যাচাই চলছে";
        }
        String raw = o.lastStatus == null ? "" : o.lastStatus.toLowerCase(Locale.US);
        if (raw.contains("complet")) {
            return "🟢 Completed · সম্পন্ন";
        }
        if (raw.contains("pending")) {
            return "🟡 Pending · অপেক্ষায়";
        }
        return "🔵 In progress · চলছে";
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
            TelegramApi.sendHtml(token, chatId, "🔵 ডিপোজিট এখন বন্ধ আছে। কিছুক্ষণ পর আবার চেষ্টা করুন।", TelegramApi.markup(new String[]{"🏠 Packages · প্যাকেজ|menu"}));
            return;
        }
        rows.add(new String[]{"🏠 Packages · প্যাকেজ|menu"});
        BotStore.setState(app, tg, "method", "");
        TelegramApi.sendHtml(token, chatId, head("➕", "ডিপোজিট")
                + "\n\nকোন মাধ্যমে টাকা পাঠিয়েছেন, তা বেছে নিন।", TelegramApi.markup(rows.toArray(new String[0][])));
    }

    /** The customer picked a method: show its number with a copy button and the steps to follow. */
    private static void methodChosen(Context app, String token, long tg, long chatId, String method) throws Exception {
        if (!"method".equals(BotStore.step(app, tg))) {
            home(app, token, chatId);
            return;
        }
        String number = BotStore.number(app, method);
        if (number.isEmpty()) {
            TelegramApi.sendHtml(token, chatId, "🔵 এই মাধ্যমটি এখন বন্ধ আছে। অন্য একটি বেছে নিন।", null);
            return;
        }
        BotStore.setState(app, tg, "amount", new JSONObject().put("method", method).toString());
        String label = BotStore.methodLabel(method);
        boolean payment = BotStore.isPaymentNumber(app, method);
        String type = payment ? "Payment" : "Send Money";
        String action = payment ? "পেমেন্ট" : "Send Money";
        TelegramApi.sendHtml(token, chatId, head("➕", label + " ডিপোজিট")
                + "\n\n▸ <b>নম্বর:</b> <code>" + esc(number) + "</code>"
                + "\n" + row("ধরন", type)
                + "\n\n📋 ধাপসমূহ"
                + "\n১. নিচের বাটনে চেপে নম্বরটি কপি করুন"
                + "\n২. " + label + " অ্যাপ থেকে ওই নম্বরে " + action + " করুন"
                + "\n৩. যত টাকা পাঠিয়েছেন তা লিখে পাঠান (সর্বনিম্ন " + BotStore.minDeposit(app) + "৳)"
                + "\n৪. পেমেন্টের SMS থেকে TrxID লিখে পাঠান",
                TelegramApi.markup(
                        new String[]{"📋 Copy " + label + " number · " + label + " নম্বর কপি করুন|copy:" + number},
                        new String[]{"🏠 Packages · প্যাকেজ|menu"}));
    }

    private static void depositAmount(Context app, String token, long tg, long chatId, String text) throws Exception {
        double bdt;
        try {
            bdt = Double.parseDouble(text.replace(",", "").replace("৳", "").trim());
        } catch (NumberFormatException e) {
            bdt = -1;
        }
        if (bdt < BotStore.minDeposit(app)) {
            TelegramApi.sendHtml(token, chatId, "🟡 সর্বনিম্ন ডিপোজিট " + BotStore.minDeposit(app) + "৳। সঠিক পরিমাণ লিখুন।", null);
            return;
        }
        JSONObject draft = draftOf(app, tg);
        draft.put("paisa", Math.round(bdt * 100.0));
        BotStore.setState(app, tg, "trx", draft.toString());
        TelegramApi.sendHtml(token, chatId, "🟢 পরিমাণ নেওয়া হয়েছে: " + taka(Math.round(bdt * 100.0))
                + "\n\nএখন পেমেন্টের SMS থেকে TrxID লিখে পাঠান।", null);
    }

    private static void depositTrx(Context app, String token, long tg, long chatId, String name, String text) throws Exception {
        String trx = text.trim().toUpperCase(Locale.US);
        if (!trx.matches("[A-Z0-9]{6,20}")) {
            TelegramApi.sendHtml(token, chatId, "🟡 TrxID সঠিক নয়। পেমেন্টের SMS থেকে সঠিক TrxID লিখুন।", null);
            return;
        }
        JSONObject draft = draftOf(app, tg);
        BotStore.setState(app, tg, "", "");
        long paisa = draft.optLong("paisa", 0L);
        String method = draft.optString("method", "");
        JSONObject dep = BotStore.submitDeposit(app, tg, name, paisa, method, trx);
        if (dep == null) {
            TelegramApi.sendHtml(token, chatId, "🟡 এই TrxID আগেই ব্যবহার করা হয়েছে।", null);
            return;
        }
        if (BotStore.CONFIRMED.equals(dep.optString("status"))) {
            TelegramApi.sendHtml(token, chatId, head("🟢", "পেমেন্ট নিশ্চিত হয়েছে")
                    + "\n\n" + row("জমা হয়েছে", taka(paisa))
                    + "\n" + row("বর্তমান ব্যালেন্স", taka(BotStore.balance(app, tg))),
                    TelegramApi.markup(new String[]{"📦 View packages · প্যাকেজ দেখুন|menu"}));
            return;
        }
        TelegramApi.sendHtml(token, chatId, head("🟡", "ডিপোজিট যাচাই চলছে")
                + "\n\n" + row("পরিমাণ", taka(paisa))
                + "\n\nসাধারণত কিছুক্ষণের মধ্যে নিশ্চিত হবে।",
                TelegramApi.markup(new String[]{"🏠 Packages · প্যাকেজ|menu"}));
        long admin = BotStore.adminId(app);
        if (admin != 0L) {
            TelegramApi.sendHtml(token, admin, "New deposit " + BotStore.money(paisa) + " via " + BotStore.methodLabel(method)
                    + "\nTrxID: <code>" + esc(trx) + "</code>\nCustomer: " + esc(name) + " (" + tg + ")", TelegramApi.markup(
                    new String[]{"Approve|da:" + dep.getString("id"), "Reject|dr:" + dep.getString("id")}));
        }
    }

    /** Tells a customer that their order finished. Called from the background order check. */
    /** Marks an own-server order completed and tells the customer on Telegram. Called from the app and the admin panel. */
    static void ownOrderCompleted(Context app, SmmStore.Order o) {
        SmmStore.setStatusInfo(app, o.id, SmmStore.OWN_DONE, "");
        orderCompleted(app, o);
    }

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
            TelegramApi.sendHtml(token, tg, head("🟢", "অর্ডার সম্পন্ন হয়েছে")
                    + "\n\n" + row("প্যাকেজ", o.serviceName)
                    + "\n\nআমাদের সাথে থাকার জন্য ধন্যবাদ। 🙏", null);
        } catch (NumberFormatException ignored) {
            // not a customer order
        }
    }

    /** Tells the customer that a deposit was confirmed (automatically or by the admin). */
    static void depositConfirmed(Context app, String token, JSONObject dep) throws Exception {
        long tg = dep.getLong("tg");
        TelegramApi.sendHtml(token, tg, head("🟢", "পেমেন্ট নিশ্চিত হয়েছে")
                + "\n\n" + row("জমা হয়েছে", taka(dep.getLong("paisa")))
                + "\n" + row("বর্তমান ব্যালেন্স", taka(BotStore.balance(app, tg))), null);
        long admin = BotStore.adminId(app);
        if (admin != 0L) {
            TelegramApi.sendHtml(token, admin, "Deposit confirmed automatically: " + BotStore.money(dep.getLong("paisa"))
                    + ", TrxID " + esc(dep.optString("trx")), null);
        }
    }

    // ---- admin ----

    /** The admin's menu: shown to the admin account only, under the customer menu. */
    private static void adminMenu(String token, long chatId) throws Exception {
        TelegramApi.sendHtml(token, chatId, head("🛠", "এডমিন প্যানেল") + "\n\nনিচের বাটন থেকে কাজ করুন।",
                TelegramApi.markup(new String[]{"📊 Summary · সারাংশ|asum", "⏳ Pending deposits · পেন্ডিং ডিপোজিট|apend"},
                        new String[]{"❓ Commands · কমান্ড|ahelp"}));
    }

    private static void adminSummary(Context app, String token, long chatId) throws Exception {
        long[] s = BotStore.summary(app);
        TelegramApi.sendHtml(token, chatId, head("📊", "সারাংশ") + "\n\n"
                + row("কনফার্মড ডিপোজিট", BotStore.money(s[0])) + "\n"
                + row("পেন্ডিং ডিপোজিট", String.valueOf(s[1])) + "\n"
                + row("Telegram ইউজার", String.valueOf(s[2])) + "\n"
                + row("ব্রডকাস্ট পাবে", String.valueOf(s[4])) + "\n"
                + row("ব্যালেন্স জমা", BotStore.money(s[3])),
                TelegramApi.markup(new String[]{"⏳ Pending deposits · পেন্ডিং ডিপোজিট|apend"}));
    }

    private static void adminHelp(String token, long chatId) {
        TelegramApi.sendHtml(token, chatId, head("🔵", "Admin commands") + "\n\n"
                + "<code>/pending</code>  list pending deposits\n"
                + "<code>/approve &lt;id&gt;</code>  approve a deposit\n"
                + "<code>/reject &lt;id&gt;</code>  reject a deposit\n"
                + "<code>/credit &lt;telegram id&gt; &lt;BDT&gt;</code>  add balance", null);
    }

    private static void listPending(Context app, String token, long chatId) throws Exception {
        List<JSONObject> pending = BotStore.pendingDeposits(app);
        if (pending.isEmpty()) {
            TelegramApi.sendHtml(token, chatId, "No pending deposits.", null);
            return;
        }
        for (JSONObject d : pending) {
            TelegramApi.sendHtml(token, chatId, BotStore.money(d.getLong("paisa")) + " via " + BotStore.methodLabel(d.optString("method"))
                    + "\nTrxID: <code>" + esc(d.optString("trx")) + "</code>\nCustomer: " + esc(d.optString("name")) + " (" + d.getLong("tg") + ")",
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
            TelegramApi.sendHtml(token, adminChat, "Not found, or already handled.", null);
            return;
        }
        long tg = d.getLong("tg");
        if (approve) {
            depositConfirmed(app, token, d);
            TelegramApi.sendHtml(token, adminChat, "Approved " + BotStore.money(d.getLong("paisa")) + " for " + tg + ".", null);
        } else {
            TelegramApi.sendHtml(token, tg, head("🔴", "ডিপোজিট অনুমোদন হয়নি")
                    + "\n\n" + row("পরিমাণ", taka(d.getLong("paisa")))
                    + "\n\nভুল মনে হলে 💬 সাপোর্টে যোগাযোগ করুন।", null);
            TelegramApi.sendHtml(token, adminChat, "Rejected deposit of " + tg + ".", null);
        }
    }

    private static void adminCredit(Context app, String token, long adminChat, String tgText, String amountText) throws Exception {
        long tg;
        double bdt;
        try {
            tg = Long.parseLong(tgText);
            bdt = Double.parseDouble(amountText);
        } catch (NumberFormatException e) {
            TelegramApi.sendHtml(token, adminChat, "Usage: /credit &lt;telegram id&gt; &lt;amount in BDT&gt;", null);
            return;
        }
        long paisa = Math.round(bdt * 100.0);
        BotStore.addBalance(app, tg, paisa);
        TelegramApi.sendHtml(token, tg, head("💰", "ব্যালেন্স যোগ হয়েছে")
                + "\n\n" + row("যোগ হয়েছে", taka(paisa))
                + "\n" + row("বর্তমান ব্যালেন্স", taka(BotStore.balance(app, tg))), null);
        TelegramApi.sendHtml(token, adminChat, "Added " + BotStore.money(paisa) + " to " + tg + ".", null);
    }

    // ---- packages and money ----

    /** An enabled package by id, or null when it is missing or switched off. */
    private static boolean isOwn(JSONObject p) {
        return SmmStore.OWN.equals(p.optString("panel", ""));
    }

    /**
     * The own-services section. The Page Follow amounts are shown straight away (no extra button), followed by the
     * packages that the own server fulfils.
     */
    private static void ownSection(Context app, String token, long tg, long chatId) throws Exception {
        List<String[]> rows = new ArrayList<>();
        StringBuilder t = new StringBuilder(head("🖥", BotStore.ownLabel(app)));
        double per = BotStore.pageFollowPrice(app);
        int pages = pageCount(app);
        boolean followOn = per > 0 && pages > 0;
        if (followOn) {
            BotStore.setState(app, tg, "pfq", "");
            t.append("\n\n").append(row("আমাদের পেইজ", count(pages)))
                    .append("\n").append(row("প্রতি ফলো", taka(Math.round(per * 100.0))))
                    .append("\n\nকতগুলো ফলো চান? নিচ থেকে বাছুন, অথবা ১ থেকে ").append(count(pages)).append(" এর মধ্যে সংখ্যা লিখুন।");
            addFollowButtons(rows, per, pages);
        }
        StringBuilder offers = new StringBuilder();
        List<String[]> own = new ArrayList<>();
        for (JSONObject p : BotStore.packages(app)) {
            if (!p.optBoolean("on", false) || !isOwn(p) || own.size() >= MAX_PACKAGES) {
                continue;
            }
            own.add(new String[]{p.optString("name") + "  ·  " + taka(paisaOf(p)) + "|p:" + p.optString("id")});
            String offer = p.optString("offer", "").trim();
            if (!offer.isEmpty()) {
                offers.append("\n▸ <b>").append(esc(p.optString("name"))).append(":</b> ").append(esc(offer));
            }
        }
        rows.addAll(own);
        if (offers.length() > 0) {
            t.append("\n\n🎁 বিশেষ অফার").append(offers);
        }
        if (rows.isEmpty()) {
            t.append("\n\nএখন কোনো সার্ভিস নেই।");
        }
        rows.add(new String[]{"🏠 Packages · প্যাকেজ|menu"});
        TelegramApi.sendHtml(token, chatId, t.toString(), TelegramApi.markup(rows.toArray(new String[0][])));
    }

    /** The quantity buttons of Page Follow, two to a row: 1, 5, 10, 25, 50, 100 (below the page count) and the maximum. */
    private static void addFollowButtons(List<String[]> rows, double per, int pages) {
        int[] presets = {1, 5, 10, 25, 50, 100};
        List<String> buttons = new ArrayList<>();
        for (int n : presets) {
            if (n < pages) {
                buttons.add(count(n) + " · " + taka(Math.round(per * n * 100.0)) + "|pfq:" + n);
            }
        }
        buttons.add("সর্বোচ্চ " + count(pages) + " · " + taka(Math.round(per * pages * 100.0)) + "|pfq:" + pages);
        for (int i = 0; i < buttons.size(); i += 2) {
            rows.add(i + 1 < buttons.size()
                    ? new String[]{buttons.get(i), buttons.get(i + 1)}
                    : new String[]{buttons.get(i)});
        }
    }

    /** True when the own-services section has something to show. */
    private static boolean hasOwnServices(Context app) throws Exception {
        if (BotStore.pageFollowPrice(app) > 0 && pageCount(app) > 0) {
            return true;
        }
        for (JSONObject p : BotStore.packages(app)) {
            if (p.optBoolean("on", false) && isOwn(p)) {
                return true;
            }
        }
        return false;
    }

    /** Pages on this server: every Page account in the app. The count follows the app, so new pages appear by themselves. */
    static int pageCount(Context app) {
        int n = 0;
        for (Account a : AccountStore.get(app).all()) {
            if (a.isPage()) {
                n++;
            }
        }
        return n;
    }

    /** The package of an order in progress: a normal package, or a Page Follow made for the chosen number. */
    private static JSONObject draftPackage(Context app, JSONObject draft) throws JSONException {
        String pid = draft.optString("pid");
        if (!"pf".equals(pid)) {
            return activePackage(app, pid);
        }
        double per = BotStore.pageFollowPrice(app);
        int n = draft.optInt("n");
        if (per <= 0 || n < 1 || n > pageCount(app)) {
            return null;
        }
        JSONObject p = new JSONObject();
        p.put("id", "pf");
        p.put("name", BotStore.followLabel(app) + " × " + n);
        p.put("panel", SmmStore.OWN);
        p.put("sid", "");
        p.put("qty", n);
        p.put("price", Math.round(per * n * 100.0) / 100.0);
        p.put("on", true);
        return p;
    }

    private static void pageFollowStart(Context app, String token, long tg, long chatId) throws Exception {
        double per = BotStore.pageFollowPrice(app);
        int pages = pageCount(app);
        if (per <= 0 || pages < 1) {
            BotStore.setState(app, tg, "", "");
            TelegramApi.sendHtml(token, chatId, "🔵 পেইজ ফলো এখন পাওয়া যাচ্ছে না।", TelegramApi.markup(new String[]{"🏠 Packages · প্যাকেজ|menu"}));
            return;
        }
        BotStore.setState(app, tg, "pfq", "");
        List<String[]> rows = new ArrayList<>();
        addFollowButtons(rows, per, pages);
        rows.add(new String[]{"Close · বন্ধ করুন|menu"});
        TelegramApi.sendHtml(token, chatId, head("📄", BotStore.followLabel(app))
                + "\n\n" + row("আমাদের পেইজ", count(pages))
                + "\n" + row("প্রতি ফলো", taka(Math.round(per * 100.0)))
                + "\n\nকতগুলো ফলো চান? নিচ থেকে বাছুন, অথবা ১ থেকে " + count(pages) + " এর মধ্যে সংখ্যা লিখুন।",
                TelegramApi.markup(rows.toArray(new String[0][])));
    }

    private static void pageFollowQty(Context app, String token, long tg, long chatId, int n) throws Exception {
        double per = BotStore.pageFollowPrice(app);
        int pages = pageCount(app);
        if (per <= 0 || pages < 1) {
            pageFollowStart(app, token, tg, chatId);
            return;
        }
        if (n < 1 || n > pages) {
            TelegramApi.sendHtml(token, chatId, "🟡 ১ থেকে " + count(pages) + " এর মধ্যে একটি সংখ্যা দিন।", null);
            return;
        }
        BotStore.setState(app, tg, "link", new JSONObject().put("pid", "pf").put("n", n).toString());
        TelegramApi.sendHtml(token, chatId, head("📄", BotStore.followLabel(app) + " × " + n)
                + "\n\n" + row("মূল্য", taka(Math.round(per * n * 100.0)))
                + "\n" + row("পরিমাণ", count(n))
                + "\n\nআপনার পেজ বা প্রোফাইলের লিংক পাঠান।", TelegramApi.markup(
                new String[]{"Close · বন্ধ করুন|menu"}));
    }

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
        if (SmmStore.OWN.equals(own)) {
            return SmmStore.OWN;
        }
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

    /** A count with thousands separators, such as 1,000. */
    static String count(long n) {
        return String.format(Locale.US, "%,d", n);
    }

    private static JSONObject draftOf(Context app, long tg) throws JSONException {
        String raw = BotStore.draft(app, tg);
        return raw == null || raw.isEmpty() ? new JSONObject() : new JSONObject(raw);
    }
}
