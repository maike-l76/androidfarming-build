package app.androidfarming;

import android.content.Context;
import android.util.Log;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Pages already opened for each link. Kept across runs, so a restart only opens the pages that are left.
 *
 * The list lives in one file that every process (main, popup, browser) reads and writes. Writes take a
 * file lock and replace the file in one step, so a change made by one process is never lost to another.
 * (SharedPreferences cannot do this: each process keeps its own copy in memory.)
 */
final class OpenedStore {
    /** The storage used before this file existed; its entries are carried over on first read. */
    private static final String OLD_PREFS = "opened_pages";
    private static final Object MONITOR = new Object();

    private OpenedStore() {
    }

    private interface Change {
        void apply(Map<String, Set<String>> map);
    }

    private static File dataFile(Context c) {
        return new File(c.getFilesDir(), "opened_pages.json");
    }

    private static File tmpFile(Context c) {
        return new File(c.getFilesDir(), "opened_pages.tmp");
    }

    private static File lockFile(Context c) {
        return new File(c.getFilesDir(), "opened_pages.lock");
    }

    /** Reads every link's list. Returns null when the file exists but cannot be parsed, so it is never overwritten. */
    private static Map<String, Set<String>> load(Context c) {
        Map<String, Set<String>> map = new HashMap<>();
        File file = dataFile(c);
        if (!file.exists()) {
            Map<String, ?> old = c.getSharedPreferences(OLD_PREFS, 0).getAll();
            for (Map.Entry<String, ?> e : old.entrySet()) {
                if (e.getValue() instanceof Set) {
                    Set<String> ids = new HashSet<>();
                    for (Object o : (Set<?>) e.getValue()) {
                        if (o instanceof String) {
                            ids.add((String) o);
                        }
                    }
                    map.put(e.getKey(), ids);
                }
            }
            return map;
        }
        try {
            JSONObject root = new JSONObject(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
            Iterator<String> keys = root.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                JSONArray arr = root.optJSONArray(key);
                Set<String> ids = new HashSet<>();
                for (int i = 0; arr != null && i < arr.length(); i++) {
                    ids.add(arr.optString(i));
                }
                map.put(key, ids);
            }
            return map;
        } catch (Throwable th) {
            Log.e("OpenedStore", "could not read the opened pages", th);
            return null;
        }
    }

    private static void save(Context c, Map<String, Set<String>> map) throws Exception {
        JSONObject root = new JSONObject();
        for (Map.Entry<String, Set<String>> e : map.entrySet()) {
            if (!e.getValue().isEmpty()) {
                root.put(e.getKey(), new JSONArray((Collection) e.getValue()));
            }
        }
        FileOutputStream out = new FileOutputStream(tmpFile(c));
        try {
            out.write(root.toString().getBytes(StandardCharsets.UTF_8));
            out.getFD().sync();
        } finally {
            out.close();
        }
        if (!tmpFile(c).renameTo(dataFile(c))) {
            throw new IOException("rename failed");
        }
    }

    /** One locked attempt. Returns false when the file was busy, unreadable or not written. */
    private static boolean changeOnce(Context c, Change change) {
        synchronized (MONITOR) {
            RandomAccessFile raf = null;
            FileLock lock = null;
            try {
                raf = new RandomAccessFile(lockFile(c), "rw");
                lock = FileLocks.tryAcquire(raf.getChannel());
                if (lock == null) {
                    return false;
                }
                Map<String, Set<String>> map = load(c);
                if (map == null) {
                    return false;
                }
                change.apply(map);
                save(c, map);
                return true;
            } catch (Throwable th) {
                Log.e("OpenedStore", "could not save the opened pages", th);
                return false;
            } finally {
                if (lock != null) {
                    try {
                        lock.close();
                    } catch (IOException ignored) {
                    }
                }
                if (raf != null) {
                    try {
                        raf.close();
                    } catch (IOException ignored) {
                    }
                }
            }
        }
    }

    /**
     * Applies one change. A busy file is retried a few times, so a page that was really opened is never
     * forgotten (which would open it again later).
     */
    private static void change(Context c, Change change) {
        for (int attempt = 0; attempt < 4; attempt++) {
            if (changeOnce(c, change)) {
                return;
            }
            try {
                Thread.sleep(120L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
        Log.e("OpenedStore", "the opened pages could not be saved");
    }

    /** Account ids saved for this link by earlier runs. */
    static Set<String> saved(Context c, String linkId) {
        Map<String, Set<String>> map = load(c);
        Set<String> s = map == null ? null : map.get(linkId);
        return s == null ? new HashSet<String>() : new HashSet<String>(s);
    }

    static void add(final Context c, final String linkId, final Collection<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        change(c, new Change() {
            @Override
            public void apply(Map<String, Set<String>> map) {
                Set<String> s = map.get(linkId);
                if (s == null) {
                    s = new HashSet<>();
                    map.put(linkId, s);
                }
                s.addAll(ids);
            }
        });
    }

    /** Pages whose window was closed for this link. Pages that are only claimed or open now are not included. */
    static Set<String> finishedFor(Context c, String linkId) {
        return saved(c, linkId);
    }

    static Set<String> opened(Context c, String linkId) {
        return opened(c, linkId, RunStore.all(c));
    }

    /** Same as opened(), using a run list the caller already read (History reads the file once per draw). */
    static Set<String> opened(Context c, String linkId, List<RunStore.Run> runs) {
        Set<String> all = saved(c, linkId);
        for (RunStore.Run run : runs) {
            if (linkId.equals(run.linkId)) {
                all.addAll(run.opened);
            }
        }
        return all;
    }

    /** Pages (the same list as New Order) that this link has not opened yet. */
    static List<Account> pending(Context c, String linkId) {
        return pending(linkId, opened(c, linkId), OwnPages.listAll(c));
    }

    /** Same as pending(), using data the caller already read. Reads no files and no accounts itself. */
    static List<Account> pending(String linkId, Set<String> done, List<Account> pages) {
        List<Account> out = new java.util.ArrayList<>();
        for (Account a : pages) {
            if (!done.contains(a.id)) {
                out.add(a);
            }
        }
        return out;
    }

    /** Forgets which pages this link opened, so a Reset opens them all again from the beginning. */
    static void reset(final Context c, final String linkId) {
        change(c, new Change() {
            @Override
            public void apply(Map<String, Set<String>> map) {
                map.remove(linkId);
            }
        });
    }

    /** Pages that were unfollowed: they count as not opened again, so the link can be given to them once more. */
    static void remove(final Context c, final String linkId, final String accountId) {
        change(c, new Change() {
            @Override
            public void apply(Map<String, Set<String>> map) {
                Set<String> s = map.get(linkId);
                if (s != null) {
                    s.remove(accountId);
                }
            }
        });
    }
}
