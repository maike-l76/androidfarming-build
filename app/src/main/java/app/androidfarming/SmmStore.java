package app.androidfarming;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Saved SMM panels (API keys stay encrypted on the device), the services the user added by ID, and the order history.
 * All of it travels with the Google Drive backup, so it is still there after the app is removed and installed again.
 */
final class SmmStore {
    static final String PENDING = "pending";
    static final String ORDERED = "ordered";
    static final String FAILED = "failed";
    static final String UNKNOWN = "unknown";
    /** Accepted from a customer but not sent: the panel account has no balance. It is sent again later. */
    static final String WAIT_FUNDS = "waitfunds";

    private static final String PREFS = "smm_store";
    private static final String K_PANELS = "panels";
    private static final String K_SERVICES = "services";
    private static final String K_ORDERS = "orders";
    private static final String K_RATE = "usd_rate";
    private static final int MAX_ORDERS = 200;
    /** A pending order this old was interrupted (the app closed mid-request), so it needs a check on the panel. */
    private static final long STALE_MS = 5 * 60 * 1000L;

    private SmmStore() {
    }

    static final class Panel {
        String id;
        String name;
        String url;
        String keyEnc;

        boolean hasKey() {
            return keyEnc != null && !keyEnc.isEmpty();
        }
    }

    /** A service the user added by its ID from the panel site, with the user's own price per 1000. */
    static final class Service {
        String id;
        String panelId;
        String serviceId;
        String name;
        String price;
        long min;
        long max;
    }

    static final class Order {
        String id;
        String panelId;
        String panelName;
        String serviceId;
        String serviceName;
        String price;
        String link;
        int qty;
        String status;
        String panelOrderId;
        String lastStatus;
        String phone;
        /** What the panel charged for this order, in the panel's own currency; null until it has been read. */
        String charge;
        long createdAt;
    }

    /** What a backup (or a safety copy) holds for SMM, read back from its JSON. */
    private static final class Bundle {
        final List<Panel> panels = new ArrayList<>();
        final List<Service> services = new ArrayList<>();
        final List<Order> orders = new ArrayList<>();
        String rate;
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static String newId() {
        return UUID.randomUUID().toString();
    }

    static Panel findPanel(List<Panel> list, String id) {
        for (Panel p : list) {
            if (p.id.equals(id)) {
                return p;
            }
        }
        return null;
    }

    static String key(Panel p) {
        String plain = p.hasKey() ? SecureStore.unprotect(p.keyEnc) : "";
        return plain == null ? "" : plain;
    }

    // ---- panels ----

    static synchronized List<Panel> panels(Context c) {
        List<Panel> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs(c).getString(K_PANELS, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                out.add(panelFromJson(arr.getJSONObject(i)));
            }
        } catch (JSONException e) {
            CrashLog.record("smm panels", e);
        }
        return out;
    }

    static synchronized void savePanel(Context c, Panel p) {
        List<Panel> list = panels(c);
        boolean replaced = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id.equals(p.id)) {
                list.set(i, p);
                replaced = true;
            }
        }
        if (!replaced) {
            list.add(p);
        }
        writePanels(c, list);
    }

    /** Removes the panel and the services added under it. Order history is kept. */
    static synchronized void deletePanel(Context c, String id) {
        List<Panel> kept = new ArrayList<>();
        for (Panel p : panels(c)) {
            if (!p.id.equals(id)) {
                kept.add(p);
            }
        }
        writePanels(c, kept);
        List<Service> keptServices = new ArrayList<>();
        for (Service s : allServices(c)) {
            if (!s.panelId.equals(id)) {
                keptServices.add(s);
            }
        }
        writeServices(c, keptServices);
    }

    private static Panel panelFromJson(JSONObject o) {
        Panel p = new Panel();
        p.id = o.optString("id");
        p.name = o.optString("name");
        p.url = o.optString("url");
        p.keyEnc = o.optString("key");
        return p;
    }

    private static JSONObject panelToJson(Panel p) throws JSONException {
        return new JSONObject()
                .put("id", p.id)
                .put("name", p.name)
                .put("url", p.url)
                .put("key", p.keyEnc == null ? "" : p.keyEnc);
    }

    private static void writePanels(Context c, List<Panel> list) {
        JSONArray arr = new JSONArray();
        try {
            for (Panel p : list) {
                arr.put(panelToJson(p));
            }
        } catch (JSONException e) {
            CrashLog.record("smm panels", e);
            return;
        }
        prefs(c).edit().putString(K_PANELS, arr.toString()).apply();
        DriveSync.onChanged(c); // panels are part of the Drive backup
    }

    // ---- services (added by ID) ----

    /** Services of one panel, in the order they were added. */
    static synchronized List<Service> services(Context c, String panelId) {
        List<Service> out = new ArrayList<>();
        for (Service s : allServices(c)) {
            if (s.panelId.equals(panelId)) {
                out.add(s);
            }
        }
        return out;
    }

    static synchronized void addService(Context c, Service s) {
        List<Service> list = allServices(c);
        list.add(s);
        writeServices(c, list);
    }

    static synchronized void deleteService(Context c, String localId) {
        List<Service> kept = new ArrayList<>();
        for (Service s : allServices(c)) {
            if (!s.id.equals(localId)) {
                kept.add(s);
            }
        }
        writeServices(c, kept);
    }

    private static List<Service> allServices(Context c) {
        List<Service> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs(c).getString(K_SERVICES, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                out.add(serviceFromJson(arr.getJSONObject(i)));
            }
        } catch (JSONException e) {
            CrashLog.record("smm services", e);
        }
        return out;
    }

    private static Service serviceFromJson(JSONObject o) {
        Service s = new Service();
        s.id = o.optString("id");
        s.panelId = o.optString("panelId");
        s.serviceId = o.optString("serviceId");
        s.name = o.optString("name");
        s.price = o.optString("price");
        s.min = o.optLong("min");
        s.max = o.optLong("max");
        return s;
    }

    private static JSONObject serviceToJson(Service s) throws JSONException {
        return new JSONObject()
                .put("id", s.id)
                .put("panelId", s.panelId)
                .put("serviceId", s.serviceId)
                .put("name", s.name)
                .put("price", s.price)
                .put("min", s.min)
                .put("max", s.max);
    }

    private static void writeServices(Context c, List<Service> list) {
        JSONArray arr = new JSONArray();
        try {
            for (Service s : list) {
                arr.put(serviceToJson(s));
            }
        } catch (JSONException e) {
            CrashLog.record("smm services", e);
            return;
        }
        prefs(c).edit().putString(K_SERVICES, arr.toString()).apply();
        DriveSync.onChanged(c); // services are part of the Drive backup
    }

    // ---- dollar rate used to show the balance in BDT ----

    static double usdRate(Context c) {
        try {
            return Double.parseDouble(prefs(c).getString(K_RATE, "122"));
        } catch (Exception e) {
            return 122.0;
        }
    }

    static boolean balanceHidden(Context c) {
        return prefs(c).getBoolean("balance_hidden", false);
    }

    static void setBalanceHidden(Context c, boolean hidden) {
        prefs(c).edit().putBoolean("balance_hidden", hidden).apply();
    }

    static void setUsdRate(Context c, double rate) {
        prefs(c).edit().putString(K_RATE, String.valueOf(rate)).apply();
        DriveSync.onChanged(c);
    }

    // ---- orders ----

    /** Newest first. */
    /** Records when the order statuses were last checked (by the screen or the background check). */
    static void markChecked(Context c) {
        prefs(c).edit().putLong("last_check", System.currentTimeMillis()).apply();
    }

    static long lastChecked(Context c) {
        return prefs(c).getLong("last_check", 0L);
    }

    static synchronized List<Order> orders(Context c) {
        List<Order> out = new ArrayList<>();
        long now = System.currentTimeMillis();
        try {
            JSONArray arr = new JSONArray(prefs(c).getString(K_ORDERS, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                Order x = orderFromJson(arr.getJSONObject(i));
                if (PENDING.equals(x.status) && now - x.createdAt > STALE_MS) {
                    x.status = UNKNOWN;
                }
                out.add(x);
            }
        } catch (JSONException e) {
            CrashLog.record("smm orders", e);
        }
        return out;
    }

    static synchronized Order addOrder(Context c, Panel p, Service s, String link, int qty, String phone) {
        Order x = new Order();
        x.id = newId();
        x.phone = phone == null ? "" : phone;
        x.panelId = p.id;
        x.panelName = p.name;
        x.serviceId = s.serviceId;
        x.serviceName = s.name;
        x.price = s.price;
        x.link = link;
        x.qty = qty;
        x.status = PENDING;
        x.createdAt = System.currentTimeMillis();
        List<Order> list = orders(c);
        list.add(0, x);
        while (list.size() > MAX_ORDERS) {
            list.remove(list.size() - 1);
        }
        writeOrders(c, list);
        return x;
    }

    /** The panel id of orders that the own server takes (no SMM panel, no service ID). */
    static final String OWN = "own";
    /** Own-server order states, stored in lastStatus. */
    static final String OWN_WAIT = "Pending";
    static final String OWN_DONE = "Completed";

    static boolean isOwn(Order o) {
        return o != null && OWN.equals(o.panelId);
    }

    static boolean isOwnDone(Order o) {
        return o.lastStatus != null && OWN_DONE.equals(o.lastStatus);
    }

    /** Own-server orders that are not completed yet, newest first. */
    static List<Order> ownPending(Context c) {
        List<Order> out = new ArrayList<>();
        for (Order o : orders(c)) {
            if (isOwn(o) && !isOwnDone(o)) {
                out.add(o);
            }
        }
        return out;
    }

    static synchronized void setResult(Context c, String localId, String status, String panelOrderId) {
        List<Order> list = orders(c);
        for (Order x : list) {
            if (x.id.equals(localId)) {
                x.status = status;
                if (panelOrderId != null) {
                    x.panelOrderId = panelOrderId;
                }
            }
        }
        writeOrders(c, list);
    }

    /** Stores what the panel reported for an order; an empty value leaves the old one in place. */
    static synchronized void setStatusInfo(Context c, String localId, String lastStatus, String charge) {
        List<Order> list = orders(c);
        for (Order x : list) {
            if (x.id.equals(localId)) {
                if (lastStatus != null && !lastStatus.isEmpty()) {
                    x.lastStatus = lastStatus;
                }
                if (charge != null && !charge.isEmpty()) {
                    x.charge = charge;
                }
            }
        }
        writeOrders(c, list);
    }

    /** Removes one order from the history. Used by the admin for failed or never-submitted orders. */
    static synchronized void removeOrder(Context c, String localId) {
        List<Order> kept = new ArrayList<>();
        for (Order x : orders(c)) {
            if (!x.id.equals(localId)) {
                kept.add(x);
            }
        }
        writeOrders(c, kept);
    }

    private static Order orderFromJson(JSONObject o) {
        Order x = new Order();
        x.id = o.optString("id");
        x.panelId = nz(o.optString("panelId"));
        x.panelName = o.optString("panelName");
        x.serviceId = o.optString("serviceId");
        x.serviceName = o.optString("serviceName");
        x.price = o.optString("price");
        x.link = o.optString("link");
        x.qty = o.optInt("qty");
        x.status = o.optString("status", UNKNOWN);
        x.panelOrderId = nz(o.optString("panelOrderId"));
        x.lastStatus = nz(o.optString("lastStatus"));
        x.phone = o.optString("phone");
        x.charge = nz(o.optString("charge"));
        x.createdAt = o.optLong("createdAt");
        return x;
    }

    private static JSONObject orderToJson(Order x) throws JSONException {
        return new JSONObject()
                .put("id", x.id)
                .put("panelId", str(x.panelId))
                .put("panelName", str(x.panelName))
                .put("serviceId", str(x.serviceId))
                .put("serviceName", str(x.serviceName))
                .put("price", str(x.price))
                .put("link", str(x.link))
                .put("qty", x.qty)
                .put("status", x.status)
                .put("panelOrderId", str(x.panelOrderId))
                .put("lastStatus", str(x.lastStatus))
                .put("phone", str(x.phone))
                .put("charge", str(x.charge))
                .put("createdAt", x.createdAt);
    }

    private static void writeOrders(Context c, List<Order> list) {
        JSONArray arr = new JSONArray();
        try {
            for (Order x : list) {
                arr.put(orderToJson(x));
            }
        } catch (JSONException e) {
            CrashLog.record("smm orders", e);
            return;
        }
        prefs(c).edit().putString(K_ORDERS, arr.toString()).apply();
        DriveSync.onChanged(c); // order history is part of the Drive backup
    }

    // ---- Drive backup ----

    /**
     * The whole SMM state for a backup: panels with their API keys in plain text, services, order history and the rate.
     * The backup is encrypted with the team passphrase, so the keys are never stored in this form on the device.
     */
    static synchronized JSONObject toBackupJson(Context c) throws JSONException {
        JSONArray panelArr = new JSONArray();
        for (Panel p : panels(c)) {
            JSONObject o = panelToJson(p);
            o.put("key", key(p));
            panelArr.put(o);
        }
        JSONArray serviceArr = new JSONArray();
        for (Service s : allServices(c)) {
            serviceArr.put(serviceToJson(s));
        }
        JSONArray orderArr = new JSONArray();
        for (Order x : orders(c)) {
            orderArr.put(orderToJson(x));
        }
        return new JSONObject()
                .put("panels", panelArr)
                .put("services", serviceArr)
                .put("orders", orderArr)
                .put("usdRate", String.valueOf(usdRate(c)));
    }

    /**
     * Adds what the backup has and this phone does not. Anything this phone already holds keeps its own copy,
     * so nothing that is already here is overwritten.
     */
    static synchronized void mergeFrom(Context c, JSONObject smm) throws JSONException {
        Bundle in = parse(smm);

        List<Panel> panels = panels(c);
        for (Panel p : in.panels) {
            Panel mine = findPanel(panels, p.id);
            if (mine == null) {
                panels.add(p);
            } else if (!mine.hasKey() && p.hasKey()) {
                mine.keyEnc = p.keyEnc; // a key added on the other phone only
            }
        }
        writePanels(c, panels);

        List<Service> services = allServices(c);
        for (Service s : in.services) {
            if (!containsService(services, s.id)) {
                services.add(s);
            }
        }
        writeServices(c, services);

        List<Order> orders = orders(c);
        for (Order x : in.orders) {
            if (!containsOrder(orders, x.id)) {
                orders.add(x);
            }
        }
        Collections.sort(orders, new Comparator<Order>() {
            @Override
            public int compare(Order a, Order b) {
                return Long.compare(b.createdAt, a.createdAt);
            }
        });
        while (orders.size() > MAX_ORDERS) {
            orders.remove(orders.size() - 1);
        }
        writeOrders(c, orders);

        if (in.rate != null && !prefs(c).contains(K_RATE)) {
            prefs(c).edit().putString(K_RATE, in.rate).apply();
        }
    }

    /** Replaces all SMM data with the given state. Used only to put a safety copy back after a failed restore. */
    static synchronized void replaceAll(Context c, JSONObject smm) throws JSONException {
        Bundle in = parse(smm);
        writePanels(c, in.panels);
        writeServices(c, in.services);
        writeOrders(c, in.orders);
        if (in.rate != null) {
            prefs(c).edit().putString(K_RATE, in.rate).apply();
        }
    }

    private static Bundle parse(JSONObject o) throws JSONException {
        Bundle b = new Bundle();
        JSONArray panels = o.optJSONArray("panels");
        for (int i = 0; panels != null && i < panels.length(); i++) {
            JSONObject x = panels.getJSONObject(i);
            Panel p = panelFromJson(x);
            String plain = x.optString("key");
            p.keyEnc = plain.isEmpty() ? "" : SecureStore.protect(plain);
            if (!p.id.isEmpty()) {
                b.panels.add(p);
            }
        }
        JSONArray services = o.optJSONArray("services");
        for (int i = 0; services != null && i < services.length(); i++) {
            Service s = serviceFromJson(services.getJSONObject(i));
            if (!s.id.isEmpty()) {
                b.services.add(s);
            }
        }
        JSONArray orders = o.optJSONArray("orders");
        for (int i = 0; orders != null && i < orders.length(); i++) {
            Order x = orderFromJson(orders.getJSONObject(i));
            if (!x.id.isEmpty()) {
                b.orders.add(x);
            }
        }
        String rate = o.optString("usdRate", "");
        b.rate = rate.isEmpty() ? null : rate;
        return b;
    }

    private static boolean containsService(List<Service> list, String id) {
        for (Service s : list) {
            if (s.id.equals(id)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsOrder(List<Order> list, String id) {
        for (Order x : list) {
            if (x.id.equals(id)) {
                return true;
            }
        }
        return false;
    }

    private static String str(String s) {
        return s == null ? "" : s;
    }

    private static String nz(String s) {
        return s == null || s.isEmpty() ? null : s;
    }
}
