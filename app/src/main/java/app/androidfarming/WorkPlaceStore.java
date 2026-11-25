package app.androidfarming;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Work Places: named groups. Every Work Place has its own Target Link list.
 * Links saved before Work Places existed belong to the default Work Place.
 */
final class WorkPlaceStore {
    static final String DEFAULT_ID = "default";
    static final int MAX = 20;
    private static final String FILE = "workplaces_v1.json";
    private static final String PREFS = "workplaces";
    private static final String KEY_CURRENT = "current";
    private static final Object LOCK = new Object();

    static final class WorkPlace {
        String id;
        String name;
        long created;
    }

    private WorkPlaceStore() {
    }

    /** All Work Places, the default one first. Never returns an empty list. */
    static List<WorkPlace> all(Context c) {
        synchronized (LOCK) {
            List<WorkPlace> list = read(c);
            if (list == null) {
                list = new ArrayList<>(); // unreadable file: show the default only, never overwrite it
            }
            if (find(list, DEFAULT_ID) == null) {
                list.add(0, defaultPlace());
            }
            return list;
        }
    }

    static WorkPlace find(Context c, String id) {
        return find(all(c), id);
    }

    /** Adds a Work Place. Returns null when the name is empty or the limit is reached. */
    static WorkPlace add(Context c, String name) {
        String clean = clean(name);
        if (clean == null) {
            return null;
        }
        synchronized (LOCK) {
            List<WorkPlace> list = write0(c);
            if (list == null || list.size() >= MAX) {
                return null;
            }
            WorkPlace place = new WorkPlace();
            place.id = UUID.randomUUID().toString().substring(0, 8);
            place.name = clean;
            place.created = System.currentTimeMillis();
            list.add(place);
            return save(c, list) ? place : null;
        }
    }

    static boolean rename(Context c, String id, String name) {
        String clean = clean(name);
        if (clean == null) {
            return false;
        }
        synchronized (LOCK) {
            List<WorkPlace> list = write0(c);
            WorkPlace place = list == null ? null : find(list, id);
            if (place == null) {
                return false;
            }
            place.name = clean;
            return save(c, list);
        }
    }

    /** Removes a Work Place. The default one can never be removed. Links must be removed first. */
    static boolean remove(Context c, String id) {
        if (DEFAULT_ID.equals(id)) {
            return false;
        }
        synchronized (LOCK) {
            List<WorkPlace> list = write0(c);
            WorkPlace place = list == null ? null : find(list, id);
            if (place == null) {
                return false;
            }
            list.remove(place);
            return save(c, list);
        }
    }

    /** The Work Place used when a link is saved from the browser. */
    static String currentId(Context c) {
        try {
            String id = prefs(c).getString(KEY_CURRENT, DEFAULT_ID);
            return find(c, id) != null ? id : DEFAULT_ID;
        } catch (RuntimeException e) {
            return DEFAULT_ID;
        }
    }

    static void setCurrent(Context c, String id) {
        try {
            prefs(c).edit().putString(KEY_CURRENT, id).apply();
        } catch (RuntimeException ignored) {
            // a per-device convenience only
        }
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, 0);
    }

    private static String clean(String name) {
        if (name == null) {
            return null;
        }
        String t = name.trim();
        if (t.length() == 0) {
            return null;
        }
        return t.length() > 40 ? t.substring(0, 40) : t;
    }

    private static WorkPlace defaultPlace() {
        WorkPlace place = new WorkPlace();
        place.id = DEFAULT_ID;
        place.name = "Work Place 1";
        place.created = 0;
        return place;
    }

    private static WorkPlace find(List<WorkPlace> list, String id) {
        for (WorkPlace place : list) {
            if (place.id.equals(id)) {
                return place;
            }
        }
        return null;
    }

    /** Loads the list for a change. Null when the file is damaged, so a change never overwrites it. */
    private static List<WorkPlace> write0(Context c) {
        List<WorkPlace> list = read(c);
        if (list == null) {
            return null;
        }
        if (find(list, DEFAULT_ID) == null) {
            list.add(0, defaultPlace());
        }
        return list;
    }

    /** Null when the file exists but cannot be read. */
    private static List<WorkPlace> read(Context c) {
        List<WorkPlace> list = new ArrayList<>();
        File file = new File(c.getFilesDir(), FILE);
        if (!file.exists()) {
            return list;
        }
        String text = LinkStore.readFile(file);
        if (text == null) {
            return null;
        }
        try {
            JSONArray array = new JSONObject(text).getJSONArray("places");
            for (int i = 0; i < array.length() && i < 200; i++) {
                JSONObject o = array.getJSONObject(i);
                WorkPlace place = new WorkPlace();
                place.id = o.optString("id");
                place.name = o.optString("name");
                place.created = o.optLong("created");
                if (place.id.length() > 0 && place.id.length() <= 40 && clean(place.name) != null && find(list, place.id) == null) {
                    list.add(place);
                }
            }
            return list;
        } catch (JSONException e) {
            return null;
        }
    }

    /** Replaces every Work Place (used to put back a safety copy after a failed restore). */
    static boolean replaceAll(Context c, List<WorkPlace> incoming) {
        synchronized (LOCK) {
            List<WorkPlace> list = new ArrayList<>();
            for (WorkPlace place : incoming) {
                if (find(list, place.id) == null && place.id != null && place.id.length() > 0) {
                    list.add(place);
                }
            }
            if (find(list, DEFAULT_ID) == null) {
                list.add(0, defaultPlace());
            }
            return save(c, list);
        }
    }

    /** Adds Work Places from a backup that are not here yet. Returns how many were added. */
    static int importAll(Context c, List<WorkPlace> incoming) {
        synchronized (LOCK) {
            List<WorkPlace> list = write0(c);
            if (list == null) {
                return 0;
            }
            int added = 0;
            for (WorkPlace place : incoming) {
                if (place.id == null || place.id.length() == 0 || place.id.length() > 40 || clean(place.name) == null) {
                    continue;
                }
                if (find(list, place.id) != null || list.size() >= MAX) {
                    continue;
                }
                list.add(place);
                added++;
            }
            return added > 0 && save(c, list) ? added : 0;
        }
    }

    private static boolean save(Context c, List<WorkPlace> list) {
        boolean ok = saveFile(c, list);
        if (ok) {
            DriveSync.onChanged(c); // Work Places are part of the Drive backup
        }
        return ok;
    }

    private static boolean saveFile(Context c, List<WorkPlace> list) {
        try {
            JSONArray array = new JSONArray();
            for (WorkPlace place : list) {
                JSONObject o = new JSONObject();
                o.put("id", place.id);
                o.put("name", place.name);
                o.put("created", place.created);
                array.put(o);
            }
            JSONObject root = new JSONObject();
            root.put("places", array);
            File file = new File(c.getFilesDir(), FILE);
            File tmp = new File(c.getFilesDir(), FILE + ".tmp");
            FileOutputStream out = new FileOutputStream(tmp);
            try {
                out.write(root.toString().getBytes(StandardCharsets.UTF_8));
                out.getFD().sync();
            } finally {
                out.close();
            }
            if (!tmp.renameTo(file)) {
                tmp.delete();
                return false;
            }
            return true;
        } catch (JSONException | IOException e) {
            return false;
        }
    }
}
