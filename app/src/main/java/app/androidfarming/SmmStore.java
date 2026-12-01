package app.androidfarming;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Saved SMM panels (API keys stay encrypted), the services the user added by ID, and the order history. */
final class SmmStore {
    static final String PENDING = "pending";
    static final String ORDERED = "ordered";
    static final String FAILED = "failed";
    static final String UNKNOWN = "unknown";

    private static final String PREFS = "smm_store";
    private static final String K_PANELS = "panels";
    private static final String K_SERVICES = "services";
    private static final String K_ORDERS = "orders";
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
        /** Panel id of the refill started for this order, or null. */
        String refillId;
        /** Last refill state from the panel, for example "Completed" or "Pending". */
        String refillStatus;
        long createdAt;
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
        return p.hasKey() ? SecureStore.unprotect(p.keyEnc) : "";
    }

    // ---- panels ----

    static synchronized List<Panel> panels(Context c) {
        List<Panel> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs(c).getString(K_PANELS, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Panel p = new Panel();
                p.id = o.optString("id");
                p.name = o.optString("name");
                p.url = o.optString("url");
                p.keyEnc = o.optString("key");
                out.add(p);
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
        List<Service> services = allServices(c);
        List<Service> keptServices = new ArrayList<>();
        for (Service s : services) {
            if (!s.panelId.equals(id)) {
                keptServices.add(s);
            }
        }
        writeServices(c, keptServices);
    }

    private static void writePanels(Context c, List<Panel> list) {
        JSONArray arr = new JSONArray();
        try {
            for (Panel p : list) {
                JSONObject o = new JSONObject();
                o.put("id", p.id);
                o.put("name", p.name);
                o.put("url", p.url);
                o.put("key", p.keyEnc == null ? "" : p.keyEnc);
                arr.put(o);
            }
        } catch (JSONException e) {
            CrashLog.record("smm panels", e);
            return;
        }
        prefs(c).edit().putString(K_PANELS, arr.toString()).apply();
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
                JSONObject o = arr.getJSONObject(i);
                Service s = new Service();
                s.id = o.optString("id");
                s.panelId = o.optString("panelId");
                s.serviceId = o.optString("serviceId");
                s.name = o.optString("name");
                s.price = o.optString("price");
                s.min = o.optLong("min");
                s.max = o.optLong("max");
                out.add(s);
            }
        } catch (JSONException e) {
            CrashLog.record("smm services", e);
        }
        return out;
    }

    private static void writeServices(Context c, List<Service> list) {
        JSONArray arr = new JSONArray();
        try {
            for (Service s : list) {
                JSONObject o = new JSONObject();
                o.put("id", s.id);
                o.put("panelId", s.panelId);
                o.put("serviceId", s.serviceId);
                o.put("name", s.name);
                o.put("price", s.price);
                o.put("min", s.min);
                o.put("max", s.max);
                arr.put(o);
            }
        } catch (JSONException e) {
            CrashLog.record("smm services", e);
            return;
        }
        prefs(c).edit().putString(K_SERVICES, arr.toString()).apply();
    }

    // ---- dollar rate used to show the balance in BDT ----

    static double usdRate(Context c) {
        try {
            return Double.parseDouble(prefs(c).getString("usd_rate", "122"));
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
        prefs(c).edit().putString("usd_rate", String.valueOf(rate)).apply();
    }

    // ---- orders ----

    /** Newest first. */
    static synchronized List<Order> orders(Context c) {
        List<Order> out = new ArrayList<>();
        long now = System.currentTimeMillis();
        try {
            JSONArray arr = new JSONArray(prefs(c).getString(K_ORDERS, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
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
                x.refillId = nz(o.optString("refillId"));
                x.refillStatus = nz(o.optString("refillStatus"));
                x.createdAt = o.optLong("createdAt");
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
        for (int i = list.size() - 1; i >= 0 && list.size() > MAX_ORDERS; i--) {
            if (list.get(i).panelOrderId == null) {
                list.remove(i);
            }
        }
        writeOrders(c, list);
        return x;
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

    static synchronized void setLastStatus(Context c, String localId, String text) {
        List<Order> list = orders(c);
        for (Order x : list) {
            if (x.id.equals(localId)) {
                x.lastStatus = text;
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

    private static void writeOrders(Context c, List<Order> list) {
        JSONArray arr = new JSONArray();
        try {
            for (Order x : list) {
                JSONObject o = new JSONObject();
                o.put("id", x.id);
                o.put("panelId", str(x.panelId));
                o.put("panelName", str(x.panelName));
                o.put("serviceId", str(x.serviceId));
                o.put("serviceName", str(x.serviceName));
                o.put("price", str(x.price));
                o.put("link", str(x.link));
                o.put("qty", x.qty);
                o.put("status", x.status);
                o.put("panelOrderId", str(x.panelOrderId));
                o.put("lastStatus", str(x.lastStatus));
                o.put("phone", str(x.phone));
                o.put("charge", str(x.charge));
                o.put("refillId", str(x.refillId));
                o.put("refillStatus", str(x.refillStatus));
                o.put("createdAt", x.createdAt);
                arr.put(o);
            }
        } catch (JSONException e) {
            CrashLog.record("smm orders", e);
            return;
        }
        prefs(c).edit().putString(K_ORDERS, arr.toString()).apply();
    }

    private static String str(String s) {
        return s == null ? "" : s;
    }

    private static String nz(String s) {
        return s == null || s.isEmpty() ? null : s;
    }

    /** Removes one order from this phone's history. The panel is not changed. */
    static synchronized void deleteOrder(Context c, String localId) {
        List<Order> list = orders(c);
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i).id.equals(localId)) {
                list.remove(i);
            }
        }
        writeOrders(c, list);
    }

    /** Clears the history of one panel, or of every panel when panelId is null. The panel is not changed. */
    static synchronized void clearOrders(Context c, String panelId) {
        List<Order> list = orders(c);
        for (int i = list.size() - 1; i >= 0; i--) {
            if (panelId == null || panelId.equals(list.get(i).panelId)) {
                list.remove(i);
            }
        }
        writeOrders(c, list);
    }

    /** Records the refill id the panel returned, and clears any old refill state. */
    static synchronized void setRefill(Context c, String localId, String refillId) {
        List<Order> list = orders(c);
        for (Order x : list) {
            if (x.id.equals(localId)) {
                x.refillId = refillId;
                x.refillStatus = null;
            }
        }
        writeOrders(c, list);
    }

    static synchronized void setRefillStatus(Context c, String localId, String status) {
        List<Order> list = orders(c);
        for (Order x : list) {
            if (x.id.equals(localId)) {
                x.refillStatus = status;
            }
        }
        writeOrders(c, list);
    }
}
