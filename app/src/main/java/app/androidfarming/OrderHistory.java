package app.androidfarming;

import android.content.Context;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Permanent record of every order: one entry per Start press, with its own order id (AF-1, AF-2, ...).
 *
 * Unlike RunStore (whose records are working queue state and can be replaced or trimmed while a link
 * runs), this history is never removed except by the user clearing it. An order's entry is created the
 * moment it starts and is updated once, when it finishes, with its final counts. It is shared between
 * processes (the popup services run in :popN processes, and a run can finish in any of them), so every
 * change goes through a file lock, the same way LinkHistory does.
 */
final class OrderHistory {
    private static final int MAX_ENTRIES = 20000; // orders are permanent; only very old ones beyond this are dropped
    private static final Object MONITOR = new Object();

    static final class Entry {
        String orderId;
        String linkId;
        String title;
        String url;
        String whatsapp;
        int total;
        int opened;
        int failed;
        long startedAt;
        long finishedAt;

        boolean finished() {
            return finishedAt > 0;
        }
    }

    private static final class Loaded {
        final List<Entry> list = new ArrayList<>();
        int seq;
        boolean dropped;
        /** Entries that could not be read: kept as they are, so writing the file never removes them. */
        final List<Object> kept = new ArrayList<>();
    }

    private interface Edit {
        boolean apply(Loaded loaded);
    }

    private OrderHistory() {
    }

    private static File dataFile(Context c) {
        return new File(c.getFilesDir(), "order_history.json");
    }

    private static File tmpFile(Context c) {
        return new File(c.getFilesDir(), "order_history.tmp");
    }

    private static File lockFile(Context c) {
        return new File(c.getFilesDir(), "order_history.lock");
    }

    private static Loaded read(Context c) {
        Loaded out = new Loaded();
        File file = dataFile(c);
        if (!file.exists()) {
            return out;
        }
        try {
            FileInputStream in = new FileInputStream(file);
            try {
                ByteArrayOutputStream buf = new ByteArrayOutputStream();
                byte[] chunk = new byte[4096];
                int n;
                while ((n = in.read(chunk)) > 0) {
                    buf.write(chunk, 0, n);
                }
                JSONObject root = new JSONObject(new String(buf.toByteArray(), StandardCharsets.UTF_8));
                out.seq = root.optInt("seq", 0);
                JSONArray arr = root.optJSONArray("orders");
                for (int i = 0; arr != null && i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    Entry e = o == null ? null : fromJson(o);
                    if (e != null) {
                        out.list.add(e);
                    } else if (arr.opt(i) != null) {
                        out.kept.add(arr.opt(i));
                    }
                }
                return out;
            } finally {
                in.close();
            }
        } catch (Throwable th) {
            Log.e("OrderHistory", "read failed", th);
            out.dropped = true;
            return out;
        }
    }

    private static List<Entry> readable(Context c) {
        return read(c.getApplicationContext()).list;
    }

    private static JSONObject toJson(Entry e) throws org.json.JSONException {
        JSONObject o = new JSONObject();
        o.put("id", e.orderId);
        o.put("link", e.linkId);
        o.put("title", e.title == null ? "" : e.title);
        o.put("url", e.url == null ? "" : e.url);
        o.put("wa", e.whatsapp == null ? "" : e.whatsapp);
        o.put("total", e.total);
        o.put("opened", e.opened);
        o.put("failed", e.failed);
        o.put("started", e.startedAt);
        o.put("finished", e.finishedAt);
        return o;
    }

    private static Entry fromJson(JSONObject o) {
        String id = o.optString("id");
        if (id == null || id.length() == 0) {
            return null;
        }
        Entry e = new Entry();
        e.orderId = id;
        e.linkId = o.optString("link");
        e.title = o.optString("title");
        e.url = o.optString("url");
        e.whatsapp = o.optString("wa");
        e.total = o.optInt("total", 0);
        e.opened = o.optInt("opened", 0);
        e.failed = o.optInt("failed", 0);
        e.startedAt = o.optLong("started", 0L);
        e.finishedAt = o.optLong("finished", 0L);
        return e;
    }

    private static void write(Context c, Loaded loaded) throws Exception {
        DriveSync.onChanged(c); // order history is part of the Drive backup
        JSONArray arr = new JSONArray();
        for (Entry e : loaded.list) {
            arr.put(toJson(e));
        }
        for (Object raw : loaded.kept) {
            arr.put(raw);
        }
        JSONObject root = new JSONObject();
        root.put("seq", loaded.seq);
        root.put("orders", arr);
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

    /** Retries briefly when the file is busy, so a change (such as an order's final count) is not lost. */
    private static boolean edit(Context c, Edit edit) {
        for (int attempt = 0; attempt < 4; attempt++) {
            if (editOnce(c, edit)) {
                return true;
            }
            try {
                Thread.sleep(120L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return false;
    }

    private static boolean editOnce(Context c, Edit edit) {
        boolean saved = false;
        synchronized (MONITOR) {
            RandomAccessFile raf = null;
            FileLock lock = null;
            try {
                raf = new RandomAccessFile(lockFile(c), "rw");
                lock = FileLocks.tryAcquire(raf.getChannel());
                if (lock == null) {
                    throw new IOException("file is busy");
                }
                Loaded loaded = read(c);
                if (loaded.dropped && dataFile(c).exists() && dataFile(c).length() > 0) {
                    Log.w("OrderHistory", "orders not changed: the stored file could not be read in full");
                } else if (edit.apply(loaded)) {
                    write(c, loaded);
                    saved = true;
                }
            } catch (Throwable th) {
                Log.e("OrderHistory", "edit failed", th);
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
        return saved;
    }

    /** Creates a new order record with its own order id (AF-1, AF-2, ...) and returns it. */
    static Entry create(Context context, final String linkId, final String title, final String url,
                        final String whatsapp, final int total) {
        final Context app = context.getApplicationContext();
        final Entry[] created = new Entry[1];
        edit(app, new Edit() {
            @Override
            public boolean apply(Loaded loaded) {
                loaded.seq = loaded.seq + 1;
                Entry e = new Entry();
                e.orderId = "AF-" + loaded.seq;
                e.linkId = linkId;
                e.title = title;
                e.url = url;
                e.whatsapp = whatsapp;
                e.total = total;
                e.startedAt = System.currentTimeMillis();
                loaded.list.add(e);
                while (loaded.list.size() > MAX_ENTRIES) {
                    loaded.list.remove(0);
                }
                created[0] = e;
                return true;
            }
        });
        return created[0];
    }

    /**
     * Reopens the latest order record for a stopped run without allocating a second order id.
     * The original progress and total are retained; only the run timestamp/status is refreshed.
     */
    static Entry resume(Context context, final String linkId) {
        final Entry[] found = new Entry[1];
        edit(context.getApplicationContext(), new Edit() {
            @Override
            public boolean apply(Loaded loaded) {
                Entry best = null;
                for (Entry e : loaded.list) {
                    if (linkId.equals(e.linkId) && (best == null || e.startedAt > best.startedAt)) {
                        best = e;
                    }
                }
                if (best == null) return false;
                best.startedAt = System.currentTimeMillis();
                best.finishedAt = 0L;
                best.failed = 0;
                found[0] = best;
                return true;
            }
        });
        return found[0];
    }

    /**
     * Marks the most recent unfinished order of this link as finished, with its final counts.
     * Returns the updated entry (so the caller can read its order id and WhatsApp number), or
     * null when there was no matching unfinished order (an order started before this history
     * existed, say).
     */
    static Entry markFinished(Context context, final String linkId, final int opened, final int failed) {
        final Entry[] found = new Entry[1];
        edit(context.getApplicationContext(), new Edit() {
            @Override
            public boolean apply(Loaded loaded) {
                Entry best = null;
                for (Entry e : loaded.list) {
                    if (linkId.equals(e.linkId) && !e.finished()) {
                        if (best == null || e.startedAt > best.startedAt) {
                            best = e;
                        }
                    }
                }
                if (best == null) {
                    return false;
                }
                // OpenedStore is the durable cross-run record; keep completed pages from earlier resumes.
                best.opened = Math.max(opened, OpenedStore.saved(context, linkId).size());
                best.failed = failed;
                best.finishedAt = System.currentTimeMillis();
                found[0] = best;
                return true;
            }
        });
        return found[0];
    }

    /** Every order, newest first. */
    static List<Entry> all(Context context) {
        List<Entry> out = new ArrayList<>(readable(context));
        java.util.Collections.sort(out, (a, b) -> Long.compare(b.startedAt, a.startedAt));
        return out;
    }

    static JSONArray toJsonArray(Context context) throws org.json.JSONException {
        JSONArray arr = new JSONArray();
        for (Entry e : readable(context)) {
            arr.put(toJson(e));
        }
        return arr;
    }

    private static List<Entry> parseJson(JSONArray arr) {
        ArrayList<Entry> out = new ArrayList<>();
        for (int i = 0; arr != null && i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            Entry e = o == null ? null : fromJson(o);
            if (e != null) {
                out.add(e);
            }
        }
        return out;
    }

    /** Adds the orders of a backup that are not here yet (matched by order id). Existing orders are kept. */
    static void mergeFrom(Context context, final JSONArray arr) {
        final List<Entry> incoming = parseJson(arr);
        edit(context.getApplicationContext(), new Edit() {
            @Override
            public boolean apply(Loaded loaded) {
                boolean changed = false;
                for (Entry in : incoming) {
                    boolean known = false;
                    for (Entry have : loaded.list) {
                        if (have.orderId.equals(in.orderId)) {
                            known = true;
                            // A finished copy from elsewhere replaces an unfinished local one.
                            if (!have.finished() && in.finished()) {
                                have.opened = in.opened;
                                have.failed = in.failed;
                                have.finishedAt = in.finishedAt;
                                changed = true;
                            }
                            break;
                        }
                    }
                    if (!known) {
                        loaded.list.add(in);
                        changed = true;
                    }
                }
                // The counter never goes backwards, so restoring an older backup cannot reuse an order id.
                for (Entry in : incoming) {
                    try {
                        int n = Integer.parseInt(in.orderId.substring(in.orderId.lastIndexOf('-') + 1));
                        if (n > loaded.seq) {
                            loaded.seq = n;
                            changed = true;
                        }
                    } catch (Throwable ignored) {
                    }
                }
                return changed;
            }
        });
    }

    /** The order number (the digits of AF-12) of this link's latest order, or 0 when it has none. */
    static int numberFor(Context context, String linkId) {
        if (linkId == null) {
            return 0;
        }
        try {
            for (Entry e : all(context)) {
                if (linkId.equals(e.linkId) && e.orderId != null) {
                    String digits = e.orderId.replaceAll("[^0-9]", "");
                    return digits.isEmpty() ? 0 : Integer.parseInt(digits);
                }
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

        private static String csv(String v) {
        String t = v == null ? "" : v;
        // A value starting with = + - @ would run as a formula in a spreadsheet: it is prefixed with an apostrophe.
        if (!t.isEmpty() && "=+-@".indexOf(t.charAt(0)) >= 0) {
            t = "'" + t;
        }
        return "\"" + t.replace("\"", "\"\"") + "\"";
    }
}
