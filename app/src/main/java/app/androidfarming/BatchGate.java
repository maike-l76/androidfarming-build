package app.androidfarming;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.RandomAccessFile;
import java.nio.channels.FileLock;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;

/**
 * Keeps a group of windows together: the windows of one batch load their pages, and the Follow clicks start
 * only when every window of the batch has loaded (or after a short wait, so one slow page never holds the rest).
 * Shared by every window process through one small file, guarded by a file lock.
 */
final class BatchGate {
    /** Longest time a batch waits for its pages to load before it goes ahead with the ones that are ready. */
    static final long WAIT_MS = 30000L;

    private BatchGate() {
    }

    /** A batch of {@code size} windows is starting for this link now. */
    static void expect(Context context, String linkId, int size) {
        edit(context, linkId, (obj) -> {
            obj.put("expect", size);
            obj.put("since", System.currentTimeMillis());
        });
    }

    /** A window of this link is open. */
    static void join(Context context, String linkId, int slot) {
        edit(context, linkId, (obj) -> setSlot(obj, "joined", slot, true));
    }

    /** The window's real page has loaded. */
    static void loaded(Context context, String linkId, int slot) {
        edit(context, linkId, (obj) -> setSlot(obj, "loaded", slot, true));
    }

    /** The window has closed. */
    static void leave(Context context, String linkId, int slot) {
        edit(context, linkId, (obj) -> {
            setSlot(obj, "joined", slot, false);
            setSlot(obj, "loaded", slot, false);
        });
    }

    /** True when this window may press Follow now. */
    static boolean isOpen(Context context, String linkId, int slot) {
        final boolean[] open = {true};
        edit(context, linkId, (obj) -> {
            int expect = obj.optInt("expect", 0);
            long since = obj.optLong("since", 0L);
            Set<Integer> joined = slots(obj, "joined");
            Set<Integer> loaded = slots(obj, "loaded");
            boolean allLoaded = loaded.containsAll(joined);
            boolean complete = joined.size() >= expect;
            boolean timedOut = System.currentTimeMillis() - since > WAIT_MS;
            open[0] = expect <= 0 || timedOut || (complete && allLoaded);
        });
        return open[0];
    }

    private interface Change {
        void apply(JSONObject obj) throws Exception;
    }

    private static void edit(Context context, String linkId, Change change) {
        if (linkId == null) {
            return;
        }
        synchronized (BatchGate.class) {
            RandomAccessFile raf = null;
            FileLock lock = null;
            try {
                File file = new File(context.getCacheDir(), "batch_gate.json");
                raf = new RandomAccessFile(new File(context.getCacheDir(), "batch_gate.lock"), "rw");
                lock = FileLocks.tryAcquire(raf.getChannel());
                JSONObject all = read(file);
                JSONObject obj = all.optJSONObject(linkId);
                if (obj == null) {
                    obj = new JSONObject();
                }
                change.apply(obj);
                all.put(linkId, obj);
                write(file, all);
            } catch (Throwable ignored) {
                // a missed update only means a window waits for the timeout
            } finally {
                try {
                    if (lock != null) {
                        lock.release();
                    }
                } catch (Throwable ignored) {
                }
                try {
                    if (raf != null) {
                        raf.close();
                    }
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static void setSlot(JSONObject obj, String key, int slot, boolean on) throws Exception {
        Set<Integer> set = slots(obj, key);
        if (on) {
            set.add(slot);
        } else {
            set.remove(slot);
        }
        JSONArray arr = new JSONArray();
        for (Integer s : set) {
            arr.put(s);
        }
        obj.put(key, arr);
    }

    private static Set<Integer> slots(JSONObject obj, String key) {
        Set<Integer> set = new HashSet<>();
        JSONArray arr = obj.optJSONArray(key);
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                set.add(arr.optInt(i));
            }
        }
        return set;
    }

    private static JSONObject read(File file) {
        try {
            if (!file.exists()) {
                return new JSONObject();
            }
            java.io.FileInputStream in = new java.io.FileInputStream(file);
            try {
                byte[] buf = new byte[(int) file.length()];
                int n = 0;
                while (n < buf.length) {
                    int r = in.read(buf, n, buf.length - n);
                    if (r < 0) {
                        break;
                    }
                    n += r;
                }
                return new JSONObject(new String(buf, 0, n, "UTF-8"));
            } finally {
                in.close();
            }
        } catch (Throwable th) {
            return new JSONObject();
        }
    }

    private static void write(File file, JSONObject all) throws Exception {
        java.io.FileOutputStream out = new java.io.FileOutputStream(file);
        try {
            out.write(all.toString().getBytes("UTF-8"));
        } finally {
            out.close();
        }
    }
}
