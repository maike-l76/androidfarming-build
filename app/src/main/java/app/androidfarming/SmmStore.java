package app.androidfarming;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Saved SMM panels (API keys stay encrypted), each panel's service list, and the order history. */
final class SmmStore {
    static final String PENDING = "pending";
    static final String ORDERED = "ordered";
    static final String FAILED = "failed";
    static final String UNKNOWN = "unknown";

    private static final String PREFS = "smm_store";
    private static final String K_PANELS = "panels";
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

    static final class Order {
        String id;
        String panelId;
        String panelName;
        String serviceId;
        String serviceName;
        String link;
        int qty;
        String status;
        String panelOrderId;
        String lastStatus;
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

    static synchronized void deletePanel(Context c, String id) {
        List<Panel> kept = new ArrayList<>();
        for (Panel p : panels(c)) {
            if (!p.id.equals(id)) {
                kept.add(p);
            }
        }
        writePanels(c, kept);
        prefs(c).edit().remove("svc_" + id).apply();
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

    static synchronized void saveServices(Context c, String panelId, JSONArray arr) {
        prefs(c).edit().putString("svc_" + panelId, arr.toString()).apply();
    }

    /** Returns the cached service list, or null when it has not been loaded yet. */
    static synchronized JSONArray services(Context c, String panelId) {
        String raw = prefs(c).getString("svc_" + panelId, null);
        if (raw == null) {
            return null;
        }
        try {
            return new JSONArray(raw);
        } catch (JSONException e) {
            return null;
        }
    }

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
                x.link = o.optString("link");
                x.qty = o.optInt("qty");
                x.status = o.optString("status", UNKNOWN);
                x.panelOrderId = nz(o.optString("panelOrderId"));
                x.lastStatus = nz(o.optString("lastStatus"));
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

    static synchronized Order addOrder(Context c, Panel p, String serviceId, String serviceName, String link, int qty) {
        Order x = new Order();
        x.id = newId();
        x.panelId = p.id;
        x.panelName = p.name;
        x.serviceId = serviceId;
        x.serviceName = serviceName;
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
                o.put("link", str(x.link));
                o.put("qty", x.qty);
                o.put("status", x.status);
                o.put("panelOrderId", str(x.panelOrderId));
                o.put("lastStatus", str(x.lastStatus));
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
}
