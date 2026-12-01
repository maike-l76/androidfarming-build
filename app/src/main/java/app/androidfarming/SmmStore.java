package app.androidfarming;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.HashSet;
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
        DriveSync.onChanged(c); // saved panels are part of the Drive backup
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
        DriveSync.onChanged(c); // added services are part of the Drive backup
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
        DriveSync.onChanged(c);
    }

    static void setUsdRate(Context c, double rate) {
        prefs(c).edit().putString("usd_rate", String.valueOf(rate)).apply();
        DriveSync.onChanged(c);
    }

    // ---- orders ----

    /** Newest first. */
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
                arr.put(orderToJson(x));
            }
        } catch (JSONException e) {
            CrashLog.record("smm orders", e);
            return;
        }
        prefs(c).edit().putString(K_ORDERS, arr.toString()).apply();
        DriveSync.onChanged(c); // order history is part of the Drive backup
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

    // ---- JSON for the order history ----

    static JSONObject orderToJson(Order x) throws JSONException {
        return new JSONObject()
                .put("id", x.id)
                .put("panelId", str(x.panelId))
                .put("panelName", str(x.panelName))
                .put("serviceId", str(x.serviceId))
                .put("serviceName", str(x.serviceName))
                .put("price", str(x.price))
                .put("link", str(x.link))
                .put("qty", x.qty)
                .put("status", str(x.status))
                .put("panelOrderId", str(x.panelOrderId))
                .put("lastStatus", str(x.lastStatus))
                .put("phone", str(x.phone))
                .put("charge", str(x.charge))
                .put("refillId", str(x.refillId))
                .put("refillStatus", str(x.refillStatus))
                .put("createdAt", x.createdAt);
    }

    static Order orderFromJson(JSONObject o) {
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
        return x;
    }

    // ---- Google Drive backup ----

    /**
     * Panels, services, order history and the display settings, for the Drive backup. API keys are
     * decrypted here so another phone can use them; they leave the device only inside the
     * passphrase-encrypted backup file.
     */
    static synchronized JSONObject toBackupJson(Context c) throws JSONException {
        JSONArray panelArr = new JSONArray();
        for (Panel p : panels(c)) {
            String key = key(p);
            panelArr.put(new JSONObject()
                    .put("id", p.id)
                    .put("name", str(p.name))
                    .put("url", str(p.url))
                    .put("key", key == null ? "" : key));
        }
        JSONArray serviceArr = new JSONArray();
        for (Service s : allServices(c)) {
            serviceArr.put(new JSONObject()
                    .put("id", s.id)
                    .put("panelId", str(s.panelId))
                    .put("serviceId", str(s.serviceId))
                    .put("name", str(s.name))
                    .put("price", str(s.price))
                    .put("min", s.min)
                    .put("max", s.max));
        }
        JSONArray orderArr = new JSONArray();
        for (Order x : orders(c)) {
            orderArr.put(orderToJson(x));
        }
        return new JSONObject()
                .put("panels", panelArr)
                .put("services", serviceArr)
                .put("orders", orderArr)
                .put("usdRate", usdRate(c))
                .put("balanceHidden", balanceHidden(c));
    }

    /**
     * Adds what a Drive backup holds and this phone does not. Anything this phone already has keeps
     * its local copy (same id), and the local rate and balance setting win when already set.
     * Returns how many panels, services and orders were added.
     */
    static synchronized int mergeFromBackup(Context c, JSONObject data) throws JSONException {
        return apply(c, data, false);
    }

    /** Puts back exactly what a safety snapshot holds. Used only to undo a failed restore. */
    static synchronized void restoreSnapshot(Context c, JSONObject data) throws JSONException {
        apply(c, data, true);
    }

    private static int apply(Context c, JSONObject data, boolean replace) throws JSONException {
        int added = 0;

        List<Panel> panelList = replace ? new ArrayList<Panel>() : panels(c);
        HashSet<String> havePanels = new HashSet<>();
        for (Panel p : panelList) {
            havePanels.add(p.id);
        }
        JSONArray panelArr = data.optJSONArray("panels");
        for (int i = 0; panelArr != null && i < panelArr.length(); i++) {
            JSONObject o = panelArr.optJSONObject(i);
            String id = o == null ? "" : o.optString("id");
            if (id.isEmpty() || havePanels.contains(id)) {
                continue;
            }
            Panel p = new Panel();
            p.id = id;
            p.name = o.optString("name");
            p.url = o.optString("url");
            String key = o.optString("key");
            p.keyEnc = key.isEmpty() ? "" : SecureStore.protect(key); // re-encrypted with this phone's key
            panelList.add(p);
            havePanels.add(id);
            added++;
        }
        writePanels(c, panelList);

        List<Service> serviceList = replace ? new ArrayList<Service>() : allServices(c);
        HashSet<String> haveServices = new HashSet<>();
        for (Service s : serviceList) {
            haveServices.add(s.id);
        }
        JSONArray serviceArr = data.optJSONArray("services");
        for (int i = 0; serviceArr != null && i < serviceArr.length(); i++) {
            JSONObject o = serviceArr.optJSONObject(i);
            String id = o == null ? "" : o.optString("id");
            if (id.isEmpty() || haveServices.contains(id)) {
                continue;
            }
            Service s = new Service();
            s.id = id;
            s.panelId = o.optString("panelId");
            s.serviceId = o.optString("serviceId");
            s.name = o.optString("name");
            s.price = o.optString("price");
            s.min = o.optLong("min");
            s.max = o.optLong("max");
            serviceList.add(s);
            haveServices.add(id);
            added++;
        }
        writeServices(c, serviceList);

        List<Order> orderList = replace ? new ArrayList<Order>() : orders(c);
        HashSet<String> haveOrders = new HashSet<>();
        for (Order x : orderList) {
            haveOrders.add(x.id);
        }
        JSONArray orderArr = data.optJSONArray("orders");
        for (int i = 0; orderArr != null && i < orderArr.length(); i++) {
            JSONObject o = orderArr.optJSONObject(i);
            String id = o == null ? "" : o.optString("id");
            if (id.isEmpty() || haveOrders.contains(id)) {
                continue;
            }
            orderList.add(orderFromJson(o));
            haveOrders.add(id);
            added++;
        }
        orderList.sort((a, b) -> Long.compare(b.createdAt, a.createdAt)); // newest first, as the screen shows them
        writeOrders(c, orderList);

        if (data.has("usdRate") && (replace || !prefs(c).contains("usd_rate"))) {
            setUsdRate(c, data.optDouble("usdRate", 122.0));
        }
        if (data.has("balanceHidden") && (replace || !prefs(c).contains("balance_hidden"))) {
            setBalanceHidden(c, data.optBoolean("balanceHidden", false));
        }
        return added;
    }
}
