package app.androidfarming;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Telegram bot settings and the bot's own ledger: customer balances (in paisa, 1 BDT = 100),
 * deposits, and the payment SMS seen on this phone. Ledger changes all happen under this lock.
 */
final class BotStore {
    static final String PENDING = "pending";
    static final String CONFIRMED = "confirmed";
    static final String REJECTED = "rejected";
    static final String[] METHODS = {"bkash", "nagad", "rocket"};

    private static final String PREFS = "bot_store";
    private static final String LEDGER = "ledger";
    private static final int MAX_DEPOSITS = 300;
    private static final int MAX_SMS = 300;

    private BotStore() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static String methodLabel(String m) {
        if ("bkash".equals(m)) {
            return "bKash";
        }
        if ("nagad".equals(m)) {
            return "Nagad";
        }
        if ("rocket".equals(m)) {
            return "Rocket";
        }
        return m;
    }

    /** Formats paisa as a BDT amount, e.g. 1250 -> "12.50 BDT". */
    static String money(long paisa) {
        return String.format(Locale.US, "%.2f BDT", paisa / 100.0);
    }

    // ---- settings (token is stored encrypted) ----

    static String token(Context c) {
        String enc = prefs(c).getString("token", "");
        if (enc.isEmpty()) {
            return "";
        }
        String plain = SecureStore.unprotect(enc);
        return plain == null ? "" : plain;
    }

    static void setToken(Context c, String token) {
        String t = token == null ? "" : token.trim();
        prefs(c).edit().putString("token", t.isEmpty() ? "" : SecureStore.protect(t)).apply();
        DriveSync.onChanged(c);
    }

    /** Text the bot shows on the Support button. Empty means the standard text. */
    static String supportText(Context c) {
        return prefs(c).getString("support_text", "");
    }

    static void setSupportText(Context c, String text) {
        prefs(c).edit().putString("support_text", text == null ? "" : text.trim()).apply();
    }

    static long adminId(Context c) {
        return prefs(c).getLong("admin", 0L);
    }

    static void setAdminId(Context c, long id) {
        prefs(c).edit().putLong("admin", id).apply();
        DriveSync.onChanged(c);
    }

    static int minDeposit(Context c) {
        return prefs(c).getInt("min_dep", 50);
    }

    static void setMinDeposit(Context c, int bdt) {
        prefs(c).edit().putInt("min_dep", Math.max(1, bdt)).apply();
        DriveSync.onChanged(c);
    }

    static String number(Context c, String method) {
        return prefs(c).getString("num_" + method, "");
    }

    static void setNumber(Context c, String method, String value) {
        prefs(c).edit().putString("num_" + method, value == null ? "" : value.trim()).apply();
        DriveSync.onChanged(c);
    }

    /** True when the number is a merchant "Payment" number; false means a personal "Send Money" number. */
    static boolean isPaymentNumber(Context c, String method) {
        return "payment".equals(prefs(c).getString("type_" + method, "personal"));
    }

    static void setPaymentNumber(Context c, String method, boolean payment) {
        prefs(c).edit().putString("type_" + method, payment ? "payment" : "personal").apply();
        DriveSync.onChanged(c);
    }

    /** Customer price of one page follow, in BDT. 0 keeps the Page Follow menu hidden. */
    static double pageFollowPrice(Context c) {
        try {
            return Math.max(0.0, Double.parseDouble(prefs(c).getString("pf_price", "0")));
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    static void setPageFollowPrice(Context c, double bdt) {
        prefs(c).edit().putString("pf_price", String.valueOf(Math.max(0.0, bdt))).apply();
    }

    /** The names customers see: the "own services" section and the Page Follow button. Editable in the app. */
    static String ownLabel(Context c) {
        String v = prefs(c).getString("own_label", "").trim();
        return v.isEmpty() ? "Own Services · নিজস্ব সার্ভিস" : v;
    }

    static String followLabel(Context c) {
        String v = prefs(c).getString("follow_label", "").trim();
        return v.isEmpty() ? "Page Follow · পেইজ ফলো" : v;
    }

    /** An empty name brings the default back. "|" would break the button format, so it is replaced. */
    static void setLabels(Context c, String own, String follow) {
        prefs(c).edit().putString("own_label", clean(own)).putString("follow_label", clean(follow)).apply();
    }

    private static String clean(String s) {
        String v = s == null ? "" : s.replace('|', '/').trim();
        return v.length() > 40 ? v.substring(0, 40) : v;
    }

    static boolean enabled(Context c) {
        return prefs(c).getBoolean("enabled", false);
    }

    static void setEnabled(Context c, boolean on) {
        prefs(c).edit().putBoolean("enabled", on).apply();
        DriveSync.onChanged(c);
    }

    static long offset(Context c) {
        return prefs(c).getLong("offset", 0L);
    }

    static void setOffset(Context c, long value) {
        prefs(c).edit().putLong("offset", value).apply();
    }

    static long smsSince(Context c) {
        return prefs(c).getLong("sms_since", 0L);
    }

    static void setSmsSince(Context c, long value) {
        prefs(c).edit().putLong("sms_since", value).apply();
    }

    // ---- packages (the bot's own price list, separate from the SMM service list) ----

    /** The default SMM panel id for packages that do not name their own panel. Empty means the first panel. */
    static String defaultPanel(Context c) {
        return prefs(c).getString("default_panel", "");
    }

    static void setDefaultPanel(Context c, String panelId) {
        prefs(c).edit().putString("default_panel", panelId == null ? "" : panelId).apply();
        DriveSync.onChanged(c);
    }

    /** The standard follower packages (service 18858). */
    static List<JSONObject> standardPackages() throws JSONException {
        List<JSONObject> out = new ArrayList<>();
        String[] names = {"১ হাজার ফলোয়ার", "৫ হাজার ফলোয়ার", "১০ হাজার ফলোয়ার", "২৫ হাজার ফলোয়ার", "৫০ হাজার ফলোয়ার", "১ লক্ষ ফলোয়ার"};
        long[] qty = {1000L, 5000L, 10000L, 25000L, 50000L, 100000L};
        double[] price = {79.0, 395.0, 790.0, 1975.0, 3950.0, 7900.0};
        for (int i = 0; i < names.length; i++) {
            JSONObject p = new JSONObject();
            p.put("id", "pkg" + (i + 1));
            p.put("name", names[i]);
            p.put("panel", "");
            p.put("sid", "18858");
            p.put("qty", qty[i]);
            p.put("price", price[i]);
            p.put("on", true);
            p.put("order", i + 1);
            out.add(p);
        }
        return out;
    }

    /** The first time the bot starts, the standard follower packages are added. */
    private static void seedIfNeeded(Context c) throws JSONException {
        // "seed_v2": an empty package list gets the standard packages once per version of this rule.
        if (prefs(c).getBoolean("seed_v2", false)) {
            return;
        }
        if (new JSONArray(prefs(c).getString("packages", "[]")).length() == 0) {
            JSONArray out = new JSONArray();
            for (JSONObject p : standardPackages()) {
                out.put(p);
            }
            prefs(c).edit().putString("packages", out.toString()).putBoolean("seed_v2", true).apply();
        } else {
            prefs(c).edit().putBoolean("seed_v2", true).apply();
        }
    }

    /** Puts the standard packages back: replaces any with the same id, adds the missing ones. */
    static synchronized void restoreStandardPackages(Context c) throws JSONException {
        for (JSONObject std : standardPackages()) {
            savePackage(c, std);
        }
    }

    static synchronized List<JSONObject> packages(Context c) throws JSONException {
        seedIfNeeded(c);
        JSONArray arr = new JSONArray(prefs(c).getString("packages", "[]"));
        List<JSONObject> out = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject p = arr.getJSONObject(i);
            if (!p.has("order")) {
                // Packages saved before positions existed keep the order they were shown in.
                p.put("order", i + 1);
            }
            out.add(p);
        }
        // "order" is the position the admin chose.
        out.sort(new Comparator<JSONObject>() {
            @Override
            public int compare(JSONObject a, JSONObject b) {
                return Integer.compare(a.optInt("order", 9999), b.optInt("order", 9999));
            }
        });
        return out;
    }

    /** The next free position at the end of the list. */
    static synchronized int nextOrder(Context c) {
        try {
            int max = 0;
            for (JSONObject p : packages(c)) {
                max = Math.max(max, p.optInt("order", 0));
            }
            return max + 1;
        } catch (JSONException e) {
            return 1;
        }
    }

    static synchronized JSONObject packageById(Context c, String id) throws JSONException {
        for (JSONObject p : packages(c)) {
            if (id.equals(p.optString("id"))) {
                return p;
            }
        }
        return null;
    }

    /** Adds a new package, or replaces the one with the same id. */
    static synchronized void savePackage(Context c, JSONObject pkg) throws JSONException {
        List<JSONObject> list = packages(c);
        JSONArray out = new JSONArray();
        boolean replaced = false;
        for (JSONObject p : list) {
            if (pkg.optString("id").equals(p.optString("id"))) {
                out.put(pkg);
                replaced = true;
            } else {
                out.put(p);
            }
        }
        if (!replaced) {
            out.put(pkg);
        }
        prefs(c).edit().putString("packages", out.toString()).apply();
        DriveSync.onChanged(c);
    }

    static synchronized void deletePackage(Context c, String id) throws JSONException {
        JSONArray out = new JSONArray();
        for (JSONObject p : packages(c)) {
            if (!id.equals(p.optString("id"))) {
                out.put(p);
            }
        }
        prefs(c).edit().putString("packages", out.toString()).apply();
        DriveSync.onChanged(c);
    }

    // ---- backup (inside the Drive backup, which is encrypted) ----

    /** Everything the bot needs after a reinstall: settings, packages, customer balances, deposits and orders. */
    static synchronized JSONObject toBackupJson(Context c) throws JSONException {
        JSONObject settings = new JSONObject()
                .put("token", token(c))
                .put("admin", adminId(c))
                .put("minDeposit", minDeposit(c))
                .put("defaultPanel", defaultPanel(c))
                .put("enabled", enabled(c))
                .put("group", group(c));
        for (String m : METHODS) {
            settings.put("num_" + m, number(c, m)).put("type_" + m, isPaymentNumber(c, m) ? "payment" : "personal");
        }
        JSONArray pk = new JSONArray();
        for (JSONObject p : packages(c)) {
            pk.put(p);
        }
        return new JSONObject().put("settings", settings).put("packages", pk).put("ledger", ledger(c));
    }

    /**
     * Adds what the backup has and this phone does not. Balances this phone already holds are never
     * overwritten; a fresh install takes the token, admin ID, prices and settings from the backup.
     */
    static synchronized void mergeFrom(Context c, JSONObject bot) throws JSONException {
        if (bot == null) {
            return;
        }
        // The backup carries its own packages; do not add the standard ones on top of them.
        prefs(c).edit().putBoolean("seed_v2", true).apply();
        JSONObject s = bot.optJSONObject("settings");
        if (s != null) {
            boolean fresh = token(c).isEmpty();
            if (fresh && !s.optString("token", "").isEmpty()) {
                setToken(c, s.optString("token"));
            }
            if (adminId(c) == 0L && s.optLong("admin", 0L) != 0L) {
                setAdminId(c, s.optLong("admin"));
            }
            if (group(c).isEmpty() && !s.optString("group", "").isEmpty()) {
                setGroup(c, s.optString("group"));
            }
            if (fresh) {
                setMinDeposit(c, s.optInt("minDeposit", 50));
                setEnabled(c, s.optBoolean("enabled", false));
            }
            for (String m : METHODS) {
                if (number(c, m).isEmpty() && !s.optString("num_" + m, "").isEmpty()) {
                    setNumber(c, m, s.optString("num_" + m));
                    setPaymentNumber(c, m, "payment".equals(s.optString("type_" + m)));
                }
            }
            if (defaultPanel(c).isEmpty()) {
                setDefaultPanel(c, s.optString("defaultPanel", ""));
            }
        }
        JSONArray pk = bot.optJSONArray("packages");
        for (int i = 0; pk != null && i < pk.length(); i++) {
            JSONObject p = pk.getJSONObject(i);
            if (packageById(c, p.optString("id")) == null) {
                savePackage(c, p);
            }
        }
        JSONObject in = bot.optJSONObject("ledger");
        if (in != null) {
            JSONObject l = ledger(c);
            JSONObject users = l.optJSONObject("users");
            if (users == null) {
                users = new JSONObject();
                l.put("users", users);
            }
            JSONObject theirs = in.optJSONObject("users");
            if (theirs != null) {
                java.util.Iterator<String> keys = theirs.keys();
                while (keys.hasNext()) {
                    String k = keys.next();
                    if (!users.has(k)) {
                        users.put(k, theirs.get(k));
                    }
                }
            }
            mergeList(l, in, "deposits", "id");
            mergeList(l, in, "botOrders", "id");
            mergeList(l, in, "broadcasts", "id");
            mergeList(l, in, "sms", "trx");
            saveLedgerQuiet(c, l);
            DriveSync.onChanged(c);
        }
    }

    private static void mergeList(JSONObject l, JSONObject in, String name, String key) throws JSONException {
        JSONArray theirs = in.optJSONArray(name);
        if (theirs == null) {
            return;
        }
        JSONArray mine = list(l, name);
        java.util.HashSet<String> have = new java.util.HashSet<>();
        JSONArray out = new JSONArray();
        for (int i = 0; i < mine.length(); i++) {
            JSONObject o = mine.getJSONObject(i);
            have.add(o.optString(key));
            out.put(o);
        }
        for (int i = 0; i < theirs.length(); i++) {
            JSONObject o = theirs.getJSONObject(i);
            if (have.add(o.optString(key))) {
                out.put(o);
            }
        }
        l.put(name, out);
    }

    // ---- customers, opt-out and broadcasts ----

    /** Records that a customer wrote to the bot. Clears a previous "blocked" mark, since they are reachable again. */
    static synchronized void touchUser(Context c, long tg, String name) throws JSONException {
        JSONObject l = ledger(c);
        JSONObject u = user(l, tg);
        u.put("name", name == null ? "" : name);
        u.put("seen", System.currentTimeMillis());
        u.put("blocked", false);
        saveLedgerQuiet(c, l);
    }

    static synchronized void setOptOut(Context c, long tg, boolean out) throws JSONException {
        JSONObject l = ledger(c);
        user(l, tg).put("out", out);
        saveLedger(c, l);
    }

    static synchronized void markBlocked(Context c, long tg) throws JSONException {
        JSONObject l = ledger(c);
        user(l, tg).put("blocked", true);
        saveLedger(c, l);
    }

    /** Customers a broadcast can reach: not opted out, not blocked, and optionally only those with a balance. */
    static synchronized List<Long> broadcastTargets(Context c, boolean onlyWithBalance) throws JSONException {
        List<Long> out = new ArrayList<>();
        JSONObject users = ledger(c).optJSONObject("users");
        if (users == null) {
            return out;
        }
        java.util.Iterator<String> keys = users.keys();
        while (keys.hasNext()) {
            String k = keys.next();
            JSONObject u = users.getJSONObject(k);
            if (u.optBoolean("out") || u.optBoolean("blocked")) {
                continue;
            }
            if (onlyWithBalance && u.optLong("bal", 0L) <= 0L) {
                continue;
            }
            out.add(Long.parseLong(k));
        }
        return out;
    }

    static synchronized JSONObject addBroadcast(Context c, String text, String button, boolean onlyBal, int total) throws JSONException {
        JSONObject l = ledger(c);
        JSONObject b = new JSONObject();
        b.put("id", SmmStore.newId());
        b.put("text", text);
        b.put("button", button);
        b.put("bal", onlyBal);
        b.put("total", total);
        b.put("sent", 0);
        b.put("failed", 0);
        b.put("at", System.currentTimeMillis());
        l.put("broadcasts", prepend(list(l, "broadcasts"), b, 100));
        saveLedger(c, l);
        return b;
    }

    static synchronized void finishBroadcast(Context c, String id, int sent, int failed) throws JSONException {
        JSONObject l = ledger(c);
        JSONArray arr = list(l, "broadcasts");
        for (int i = 0; i < arr.length(); i++) {
            JSONObject b = arr.getJSONObject(i);
            if (id.equals(b.optString("id"))) {
                b.put("sent", sent);
                b.put("failed", failed);
            }
        }
        saveLedger(c, l);
    }

    static synchronized List<JSONObject> broadcasts(Context c) throws JSONException {
        JSONArray arr = list(ledger(c), "broadcasts");
        List<JSONObject> out = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            out.add(arr.getJSONObject(i));
        }
        return out;
    }

    // ---- dashboard figures ----

    /** Every deposit, newest first. */
    static synchronized List<JSONObject> allDeposits(Context c) throws JSONException {
        JSONArray deps = list(ledger(c), "deposits");
        List<JSONObject> out = new ArrayList<>();
        for (int i = 0; i < deps.length(); i++) {
            out.add(deps.getJSONObject(i));
        }
        return out;
    }

    /** Every Telegram user who has written to the bot, once each. Kept in the ledger, the same list broadcasts use. */
    static synchronized void noteUser(Context c, long tg) throws JSONException {
        JSONObject l = ledger(c);
        JSONObject users = l.optJSONObject("users");
        if (users != null && users.has(String.valueOf(tg))) {
            return;
        }
        user(l, tg);
        saveLedgerQuiet(c, l);
    }

    /** Records a bot order and what the customer was charged for it. */
    static synchronized void addBotOrder(Context c, String orderId, long tg, String name, long qty, long paisa) throws JSONException {
        JSONObject l = ledger(c);
        JSONObject o = new JSONObject();
        o.put("id", orderId);
        o.put("tg", tg);
        o.put("name", name);
        o.put("qty", qty);
        o.put("paisa", paisa);
        o.put("at", System.currentTimeMillis());
        l.put("botOrders", prepend(list(l, "botOrders"), o, MAX_DEPOSITS));
        saveLedger(c, l);
    }

    /**
     * Removes a bot order from the customer ledger. The customer balance is not changed here:
     * the admin decides separately whether a refund is due.
     */
    static synchronized void removeBotOrder(Context c, String orderId) throws JSONException {
        JSONObject l = ledger(c);
        JSONArray arr = list(l, "botOrders");
        JSONArray kept = new JSONArray();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            if (!orderId.equals(o.optString("id"))) {
                kept.put(o);
            }
        }
        l.put("botOrders", kept);
        saveLedger(c, l);
    }

    static synchronized List<JSONObject> botOrders(Context c) throws JSONException {
        JSONArray arr = list(ledger(c), "botOrders");
        List<JSONObject> out = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            out.add(arr.getJSONObject(i));
        }
        return out;
    }

    /** Totals for the dashboard: confirmed deposits (paisa), pending count, customer count, balances held (paisa). */
    static synchronized long[] summary(Context c) throws JSONException {
        JSONObject l = ledger(c);
        long confirmed = 0L;
        long pending = 0L;
        JSONArray deps = list(l, "deposits");
        for (int i = 0; i < deps.length(); i++) {
            JSONObject d = deps.getJSONObject(i);
            if (CONFIRMED.equals(d.optString("status"))) {
                confirmed += d.optLong("paisa", 0L);
            } else if (PENDING.equals(d.optString("status"))) {
                pending++;
            }
        }
        long customers = 0L;
        long reachable = 0L;
        long held = 0L;
        JSONObject users = l.optJSONObject("users");
        if (users != null) {
            java.util.Iterator<String> keys = users.keys();
            while (keys.hasNext()) {
                JSONObject u = users.getJSONObject(keys.next());
                customers++;
                if (!u.optBoolean("out") && !u.optBoolean("blocked")) {
                    reachable++;
                }
                held += u.optLong("bal", 0L);
            }
        }
        return new long[]{confirmed, pending, customers, held, reachable};
    }

    /** The public group customers must join before using the bot, as "@name", or "" for no gate. */
    static String group(Context c) {
        return prefs(c).getString("group", "");
    }

    static void setGroup(Context c, String ref) {
        prefs(c).edit().putString("group", ref == null ? "" : ref).apply();
    }

    /**
     * Turns a public group link or username into "@name". Returns "" for anything Telegram cannot check,
     * such as a private invite link (t.me/+code).
     */
    static String groupRef(String input) {
        String s = input == null ? "" : input.trim();
        s = s.replaceFirst("(?i)^https?://", "").replaceFirst("(?i)^(www\\.)?(t\\.me|telegram\\.me|telegram\\.dog)/", "");
        s = s.replaceAll("[/?#].*$", "");
        if (s.startsWith("@")) {
            s = s.substring(1);
        }
        if (s.equalsIgnoreCase("joinchat") || !s.matches("[A-Za-z][A-Za-z0-9_]{4,31}")) {
            return "";
        }
        return "@" + s;
    }

    static synchronized boolean joined(Context c, long tg) throws JSONException {
        JSONObject users = ledger(c).optJSONObject("users");
        JSONObject u = users == null ? null : users.optJSONObject(String.valueOf(tg));
        return u != null && u.optBoolean("ok", false);
    }

    /** The id of the group-join message the bot sent this customer, so it can be removed after verification. */
    static synchronized void setJoinPrompt(Context c, long tg, long messageId) throws JSONException {
        JSONObject l = ledger(c);
        user(l, tg).put("jmsg", messageId);
        saveLedgerQuiet(c, l);
    }

    static synchronized long joinPromptId(Context c, long tg) throws JSONException {
        JSONObject users = ledger(c).optJSONObject("users");
        JSONObject u = users == null ? null : users.optJSONObject(String.valueOf(tg));
        return u == null ? 0L : u.optLong("jmsg", 0L);
    }

    static synchronized void setJoined(Context c, long tg, boolean joined) throws JSONException {
        JSONObject l = ledger(c);
        user(l, tg).put("ok", joined);
        saveLedgerQuiet(c, l);
    }

    // ---- ledger ----

    private static JSONObject ledger(Context c) throws JSONException {
        return new JSONObject(prefs(c).getString(LEDGER, "{}"));
    }

    /** Saves the ledger and schedules a Drive upload (balances, deposits and orders are part of the backup). */
    private static void saveLedger(Context c, JSONObject l) {
        prefs(c).edit().putString(LEDGER, l.toString()).commit();
        DriveSync.onChanged(c);
    }

    /** Saves the ledger without scheduling an upload (per-message bookkeeping, so a busy bot does not postpone backups). */
    private static void saveLedgerQuiet(Context c, JSONObject l) {
        prefs(c).edit().putString(LEDGER, l.toString()).commit();
    }

    private static JSONObject user(JSONObject l, long tg) throws JSONException {
        JSONObject users = l.optJSONObject("users");
        if (users == null) {
            users = new JSONObject();
            l.put("users", users);
        }
        String key = String.valueOf(tg);
        JSONObject u = users.optJSONObject(key);
        if (u == null) {
            u = new JSONObject();
            u.put("bal", 0L);
            u.put("step", "");
            u.put("draft", "");
            users.put(key, u);
        }
        return u;
    }

    private static JSONArray list(JSONObject l, String name) throws JSONException {
        JSONArray a = l.optJSONArray(name);
        if (a == null) {
            a = new JSONArray();
            l.put(name, a);
        }
        return a;
    }

    /** Returns a new array with one item in front and the list capped at max items. */
    private static JSONArray prepend(JSONArray old, JSONObject item, int max) throws JSONException {
        JSONArray out = new JSONArray();
        out.put(item);
        for (int i = 0; i < old.length() && out.length() < max; i++) {
            out.put(old.get(i));
        }
        return out;
    }

    static synchronized long balance(Context c, long tg) throws JSONException {
        return user(ledger(c), tg).optLong("bal", 0L);
    }

    static synchronized long addBalance(Context c, long tg, long paisa) throws JSONException {
        JSONObject l = ledger(c);
        JSONObject u = user(l, tg);
        long now = u.optLong("bal", 0L) + paisa;
        u.put("bal", now);
        saveLedger(c, l);
        return now;
    }

    /** Takes the amount from the balance. Returns false, and changes nothing, when the balance is too low. */
    static synchronized boolean takeBalance(Context c, long tg, long paisa) throws JSONException {
        JSONObject l = ledger(c);
        JSONObject u = user(l, tg);
        long have = u.optLong("bal", 0L);
        if (have < paisa) {
            return false;
        }
        u.put("bal", have - paisa);
        saveLedger(c, l);
        return true;
    }

    static synchronized void setState(Context c, long tg, String step, String draft) throws JSONException {
        JSONObject l = ledger(c);
        JSONObject u = user(l, tg);
        u.put("step", step == null ? "" : step);
        u.put("draft", draft == null ? "" : draft);
        saveLedgerQuiet(c, l);
    }

    static synchronized String step(Context c, long tg) throws JSONException {
        return user(ledger(c), tg).optString("step", "");
    }

    static synchronized String draft(Context c, long tg) throws JSONException {
        return user(ledger(c), tg).optString("draft", "");
    }

    // ---- SMS payments seen on this phone ----

    private static Long smsPaisa(JSONObject l, String trx) throws JSONException {
        JSONArray sms = list(l, "sms");
        for (int i = 0; i < sms.length(); i++) {
            JSONObject s = sms.getJSONObject(i);
            if (trx.equals(s.optString("trx"))) {
                return s.optLong("paisa", 0L);
            }
        }
        return null;
    }

    static synchronized void addSms(Context c, String trx, long paisa, String sender, long at) throws JSONException {
        JSONObject l = ledger(c);
        JSONArray sms = list(l, "sms");
        for (int i = 0; i < sms.length(); i++) {
            if (trx.equals(sms.getJSONObject(i).optString("trx"))) {
                return;
            }
        }
        JSONObject s = new JSONObject();
        s.put("trx", trx);
        s.put("paisa", paisa);
        s.put("sender", sender);
        s.put("at", at);
        l.put("sms", prepend(sms, s, MAX_SMS));
        saveLedger(c, l);
    }

    // ---- deposits ----

    /**
     * Records a customer's deposit claim. Returns null when this TrxID was already credited.
     * If the matching SMS was already seen with the same amount, the deposit is confirmed and credited at once.
     */
    static synchronized JSONObject submitDeposit(Context c, long tg, String name, long paisa, String method, String trx) throws JSONException {
        JSONObject l = ledger(c);
        JSONArray deps = list(l, "deposits");
        for (int i = 0; i < deps.length(); i++) {
            JSONObject d = deps.getJSONObject(i);
            if (!trx.equals(d.optString("trx"))) {
                continue;
            }
            if (CONFIRMED.equals(d.optString("status"))) {
                return null;
            }
            if (PENDING.equals(d.optString("status"))) {
                return d;
            }
        }
        JSONObject d = new JSONObject();
        d.put("id", SmmStore.newId());
        d.put("tg", tg);
        d.put("name", name == null ? "" : name);
        d.put("paisa", paisa);
        d.put("method", method);
        d.put("trx", trx);
        d.put("at", System.currentTimeMillis());
        Long seen = smsPaisa(l, trx);
        boolean auto = seen != null && seen.longValue() == paisa;
        d.put("status", auto ? CONFIRMED : PENDING);
        if (auto) {
            JSONObject u = user(l, tg);
            u.put("bal", u.optLong("bal", 0L) + paisa);
        }
        l.put("deposits", prepend(deps, d, MAX_DEPOSITS));
        saveLedger(c, l);
        return d;
    }

    /** Confirms a pending deposit when an SMS with the same TrxID and amount arrives. Returns it, or null. */
    static synchronized JSONObject confirmByTrx(Context c, String trx, long paisa) throws JSONException {
        JSONObject l = ledger(c);
        JSONArray deps = list(l, "deposits");
        for (int i = 0; i < deps.length(); i++) {
            JSONObject d = deps.getJSONObject(i);
            if (PENDING.equals(d.optString("status")) && trx.equals(d.optString("trx")) && d.optLong("paisa", -1L) == paisa) {
                return confirmAt(c, l, d);
            }
        }
        return null;
    }

    /** Admin approval of a pending deposit by its id. Returns it, or null when it is not pending. */
    static synchronized JSONObject confirmDeposit(Context c, String id) throws JSONException {
        JSONObject l = ledger(c);
        JSONObject d = findPending(list(l, "deposits"), id);
        return d == null ? null : confirmAt(c, l, d);
    }

    static synchronized JSONObject rejectDeposit(Context c, String id) throws JSONException {
        JSONObject l = ledger(c);
        JSONObject d = findPending(list(l, "deposits"), id);
        if (d == null) {
            return null;
        }
        d.put("status", REJECTED);
        saveLedger(c, l);
        return d;
    }

    static synchronized List<JSONObject> pendingDeposits(Context c) throws JSONException {
        JSONArray deps = list(ledger(c), "deposits");
        List<JSONObject> out = new ArrayList<>();
        for (int i = 0; i < deps.length(); i++) {
            JSONObject d = deps.getJSONObject(i);
            if (PENDING.equals(d.optString("status"))) {
                out.add(d);
            }
        }
        return out;
    }

    private static JSONObject findPending(JSONArray deps, String id) throws JSONException {
        for (int i = 0; i < deps.length(); i++) {
            JSONObject d = deps.getJSONObject(i);
            if (PENDING.equals(d.optString("status")) && id.equals(d.optString("id"))) {
                return d;
            }
        }
        return null;
    }

    private static JSONObject confirmAt(Context c, JSONObject l, JSONObject d) throws JSONException {
        d.put("status", CONFIRMED);
        long tg = d.getLong("tg");
        JSONObject u = user(l, tg);
        u.put("bal", u.optLong("bal", 0L) + d.getLong("paisa"));
        saveLedger(c, l);
        return d;
    }
}
