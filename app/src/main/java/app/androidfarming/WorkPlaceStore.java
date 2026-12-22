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
public final class WorkPlaceStore {
    public static final String DEFAULT_ID = "default";
    public static final int MAX = 20;
    private static final String FILE = "workplaces_v1.json";
    private static final String PREFS = "workplaces";
    private static final String KEY_CURRENT = "current";
    private static final Object LOCK = new Object();

    public static final class WorkPlace {
        public String id;
        public String name;
        public long created;
    }

    /** The Work Places as read from disk. dropped is true when a stored entry failed validation (it is not in list). */
    private static final class Loaded {
        public final List<WorkPlace> list = new ArrayList<>();
        public boolean dropped;
    }

    private WorkPlaceStore() {
    }

    /** All Work Places, the default one first. Never returns an empty list. */
    public static List<WorkPlace> all(Context c) {
        synchronized (LOCK) {
            Loaded loaded = load(c);
            // unreadable file: show the default only, never overwrite it
            return withDefault(loaded == null ? new ArrayList<WorkPlace>() : loaded.list);
        }
    }

    /** Every Work Place for a backup. Throws when the file is damaged, so a backup never drops them. */
    public static List<WorkPlace> allForBackup(Context c) {
        synchronized (LOCK) {
            Loaded loaded = load(c);
            if (loaded == null) {
                throw new IllegalStateException("Work Places could not be read");
            }
            return withDefault(loaded.list);
        }
    }

    public static WorkPlace find(Context c, String id) {
        return find(all(c), id);
    }

    /** Adds a Work Place. Returns null when the name is empty or the limit is reached. */
    public static WorkPlace add(Context c, String name) {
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

    public static boolean rename(Context c, String id, String name) {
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
    public static boolean remove(Context c, String id) {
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
    public static String currentId(Context c) {
        try {
            String id = prefs(c).getString(KEY_CURRENT, DEFAULT_ID);
            return find(c, id) != null ? id : DEFAULT_ID;
        } catch (RuntimeException e) {
            return DEFAULT_ID;
        }
    }

    public static void setCurrent(Context c, String id) {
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

    private static List<WorkPlace> withDefault(List<WorkPlace> list) {
        if (find(list, DEFAULT_ID) == null) {
            list.add(0, defaultPlace());
        }
        return list;
    }

    private static WorkPlace find(List<WorkPlace> list, String id) {
        for (WorkPlace place : list) {
            if (place.id.equals(id)) {
                return place;
            }
        }
        return null;
    }

    /** Loads the list for a change. Null when the file is damaged or holds entries a save would drop. */
    private static List<WorkPlace> write0(Context c) {
        Loaded loaded = load(c);
        if (loaded == null || loaded.dropped) {
            return null;
        }
        return withDefault(loaded.list);
    }

    /** Null when the file exists but cannot be read. */
    private static Loaded load(Context c) {
        Loaded out = new Loaded();
        File file = new File(c.getFilesDir(), FILE);
        if (!file.exists()) {
            return out;
        }
        String text = LinkStore.readFile(file);
        if (text == null) {
            return null;
        }
        try {
            JSONArray array = new JSONObject(text).getJSONArray("places");
            if (array.length() > 200) {
                out.dropped = true;
            }
            for (int i = 0; i < array.length() && i < 200; i++) {
                JSONObject o = array.getJSONObject(i);
                WorkPlace place = new WorkPlace();
                place.id = o.optString("id");
                place.name = o.optString("name");
                place.created = o.optLong("created");
                if (place.id.length() > 0 && place.id.length() <= 40 && clean(place.name) != null && find(out.list, place.id) == null) {
                    out.list.add(place);
                } else {
                    out.dropped = true;
                }
            }
            return out;
        } catch (JSONException e) {
            return null;
        }
    }

    /** Replaces every Work Place (used to put back a safety copy after a failed restore). */
    public static boolean replaceAll(Context c, List<WorkPlace> incoming) {
        synchronized (LOCK) {
            List<WorkPlace> list = new ArrayList<>();
            for (WorkPlace place : incoming) {
                if (place.id != null && place.id.length() > 0 && find(list, place.id) == null) {
                    list.add(place);
                }
            }
            return save(c, withDefault(list));
        }
    }

    /**
     * Adds Work Places from a backup that are not here yet. Returns how many were added.
     * Throws when there are places to add but the file cannot be read or saved, so the restore fails instead of skipping them.
     */
    public static int importAll(Context c, List<WorkPlace> incoming) {
        if (incoming.isEmpty()) {
            return 0;
        }
        synchronized (LOCK) {
            List<WorkPlace> list = write0(c);
            if (list == null) {
                throw new IllegalStateException("Work Places could not be read");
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
            if (added > 0 && !save(c, list)) {
                throw new IllegalStateException("Work Places could not be saved");
            }
            return added;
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
