package app.androidfarming;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Own services added in Settings → Own services. Each one has a name, a minimum and maximum quantity,
 * and your price per 1000. They are shown in New Order next to the built-in entries.
 */
final class OwnServices {
    private static final String PREFS = "own_services";
    private static final String K_LIST = "list";
    /** Ids deleted on this phone. A backup or another phone that still has them must not bring them back. */
    private static final String K_DELETED = "deleted";
    static final String CATEGORY_FOLLOWERS = "Followers";
    /** Categories a service can be sold under. Followers starts the auto-follow on each link. More are added here. */
    static final String[] CATEGORIES = {CATEGORY_FOLLOWERS};
    /** The built-in Bangladeshi service: added once, then it is an ordinary own service (editable). */
    static final String DEFAULT_ID = "bangla-default";
    static final String DEFAULT_NAME = "Bangladeshi own service (non-drop)";

    private OwnServices() {
    }

    static final class Service {
        String id;
        String name;
        int min;
        int max;
        double price;
        String category = CATEGORY_FOLLOWERS;
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, 0);
    }

    static String newId() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    /** All own services, in the order they were added. */
    static synchronized List<Service> all(Context c) {
        List<Service> out = new ArrayList<>();
        if (!prefs(c).contains(K_LIST)) {
            // First run: the Bangladeshi service is already in the list, under Followers.
            Service d = new Service();
            d.id = DEFAULT_ID;
            d.name = DEFAULT_NAME;
            d.min = 1;
            d.max = 0;
            d.price = 0;
            out.add(d);
            write(c, out);
            return out;
        }
        try {
            JSONArray arr = new JSONArray(prefs(c).getString(K_LIST, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                Service s = fromJson(arr.getJSONObject(i));
                if (s != null) {
                    out.add(s);
                }
            }
        } catch (JSONException ignored) {
            // a damaged list reads as empty; the next save writes a clean one
        }
        return out;
    }

    static synchronized Service find(Context c, String id) {
        for (Service s : all(c)) {
            if (s.id.equals(id)) {
                return s;
            }
        }
        return null;
    }

    /** Adds a new service, or replaces the one with the same id. */
    static synchronized void save(Context c, Service s) {
        List<Service> list = all(c);
        boolean replaced = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id.equals(s.id)) {
                list.set(i, s);
                replaced = true;
            }
        }
        if (!replaced) {
            list.add(s);
        }
        write(c, list);
    }

    static synchronized void delete(Context c, String id) {
        List<Service> list = all(c);
        List<Service> kept = new ArrayList<>();
        for (Service s : list) {
            if (!s.id.equals(id)) {
                kept.add(s);
            }
        }
        Set<String> deleted = deletedIds(c);
        deleted.add(id);
        prefs(c).edit().putStringSet(K_DELETED, deleted).commit();
        write(c, kept);
    }

    private static Set<String> deletedIds(Context c) {
        return new HashSet<>(prefs(c).getStringSet(K_DELETED, new HashSet<String>()));
    }

    /** A restore from backup is an explicit request: deleted services may come back then. */
    static synchronized void forgetDeleted(Context c) {
        prefs(c).edit().remove(K_DELETED).commit();
    }

    /** Adds the services of a backup that this phone does not have yet. */
    static synchronized void mergeFrom(Context c, JSONArray arr) {
        List<Service> list = all(c);
        Set<String> deleted = deletedIds(c);
        for (int i = 0; i < arr.length(); i++) {
            Service s = fromJson(arr.optJSONObject(i));
            if (s == null || deleted.contains(s.id)) {
                continue;
            }
            boolean has = false;
            for (Service x : list) {
                if (x.id.equals(s.id)) {
                    has = true;
                }
            }
            if (!has) {
                list.add(s);
            }
        }
        write(c, list);
    }

    /**
     * Explicit restore from a backup: services the phone does not have are added, and a service with the
     * same id takes the backup's version (name, limits, price), because the phone's copy may only be the
     * fresh default created after clearing the app data.
     */
    static synchronized void restoreFrom(Context c, JSONArray arr) {
        List<Service> list = all(c);
        for (int i = 0; i < arr.length(); i++) {
            Service s = fromJson(arr.optJSONObject(i));
            if (s == null) {
                continue;
            }
            boolean replaced = false;
            for (int j = 0; j < list.size(); j++) {
                if (list.get(j).id.equals(s.id)) {
                    list.set(j, s);
                    replaced = true;
                    break;
                }
            }
            if (!replaced) {
                list.add(s);
            }
        }
        write(c, list);
    }

    /** Replaces every own service with the ones in a backup. */
    static synchronized void replaceAll(Context c, JSONArray arr) {
        List<Service> list = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            Service s = fromJson(arr.optJSONObject(i));
            if (s != null) {
                list.add(s);
            }
        }
        write(c, list);
    }

    static synchronized JSONArray toBackupJson(Context c) throws JSONException {
        JSONArray arr = new JSONArray();
        for (Service s : all(c)) {
            arr.put(toJson(s));
        }
        return arr;
    }

    /** Price text as shown in the list: whole numbers without decimals, otherwise two places. */
    static String priceText(double price) {
        if (price == Math.rint(price)) {
            return String.format(Locale.US, "%.0f", price);
        }
        return String.format(Locale.US, "%.2f", price);
    }

    private static void write(Context c, List<Service> list) {
        DriveSync.onChanged(c); // own services are part of the Drive backup
        JSONArray arr = new JSONArray();
        try {
            for (Service s : list) {
                arr.put(toJson(s));
            }
        } catch (JSONException ignored) {
            return;
        }
        prefs(c).edit().putString(K_LIST, arr.toString()).apply();
    }

    private static JSONObject toJson(Service s) throws JSONException {
        return new JSONObject()
                .put("id", s.id)
                .put("name", s.name)
                .put("min", s.min)
                .put("max", s.max)
                .put("price", s.price)
                .put("category", s.category == null || s.category.isEmpty() ? CATEGORY_FOLLOWERS : s.category);
    }

    private static Service fromJson(JSONObject o) {
        if (o == null) {
            return null;
        }
        String id = o.optString("id", "");
        String name = o.optString("name", "");
        if (id.isEmpty() || name.isEmpty()) {
            return null;
        }
        Service s = new Service();
        s.id = id;
        s.name = name;
        s.min = o.optInt("min", 0);
        s.max = o.optInt("max", 0);
        s.price = o.optDouble("price", 0.0);
        s.category = o.optString("category", CATEGORY_FOLLOWERS);
        return s;
    }
}
