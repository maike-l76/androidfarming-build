package app.androidfarming;
import java.text.SimpleDateFormat;
import java.util.Date;

import android.content.Context;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Pending orders placed from the web order page (GitHub Pages). Each order waits in the computer
 * section until an admin taps Start, which chooses how many windows to open at once and then launches
 * the run through DesktopActivity.startRun.
 *
 * Stored in {@code pending_orders.json} (atomic tmp+rename, file-locked).
 */
public final class PendingOrderStore {
    private static final String FILE = "pending_orders.json";
    private static final String LOCK = "pending_orders.lock";
    private static final int MAX_ENTRIES = 1000;

    public static final String STATUS_PENDING = "pending";
    public static final String STATUS_STARTED = "started";
    public static final String STATUS_COMPLETED = "completed";
    public static final String STATUS_CANCELLED = "cancelled";

    public static final class PendingOrder {
        public String id;          // 8-char uuid
        public String service;     // e.g. "Bangladeshi Followers"
        public String link;        // target Facebook page URL
        public int quantity;       // pages requested (0 = all eligible)
        public String status;      // one of STATUS_* above
        public long createdAt;     // ms
        public long startedAt;     // ms, 0 until started
        public int atOnce;         // windows to open at once, set when started
        public List<String> accountIds; // ids chosen when started
        public int opened;         // pages followed so far
        public int total;          // pages in this order
        public int failed;         // pages skipped/failed

        public PendingOrder() {
            id = shortId();
            service = "";
            link = "";
            quantity = 0;
            status = STATUS_PENDING;
            createdAt = System.currentTimeMillis();
            startedAt = 0L;
            atOnce = 1;
            accountIds = new ArrayList<>();
            opened = 0;
            total = 0;
            failed = 0;
        }

        public String displayTitle() {
            if (service != null && !service.isEmpty()) {
                return service;
            }
            return link;
        }

        public String createdAtLabel() {
            return new SimpleDateFormat("dd MMM, hh:mm a", Locale.ROOT).format(new Date(createdAt));
        }
    }

    private static String shortId() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8).toLowerCase(Locale.ROOT);
    }

    /** Loads all pending orders from disk. Never throws. */
    public static List<PendingOrder> all(Context c) {
        return loadUnlocked(c);
    }

    /** Finds a pending order by id. */
    public static PendingOrder find(Context c, String id) {
        if (id == null) {
            return null;
        }
        for (PendingOrder o : all(c)) {
            if (id.equals(o.id)) {
                return o;
            }
        }
        return null;
    }

    /** Adds a new pending order. Returns its id. */
    public static String add(Context c, String service, String link, int quantity) {
        final PendingOrder o = new PendingOrder();
        o.service = service == null ? "" : service.trim();
        o.link = link == null ? "" : link.trim();
        o.quantity = quantity > 0 ? quantity : 0;
        o.total = quantity > 0 ? quantity : 0;
        Edit edit = new Edit() {
            @Override
            public boolean apply(List<PendingOrder> list) {
                while (list.size() >= MAX_ENTRIES) {
                    list.remove(0); // drop oldest pending order
                }
                list.add(o);
                return true;
            }
        };
        apply(c, edit);
        return o.id;
    }

    /** Marks the order as started: sets status, atOnce, chosen account ids, startedAt. */
    public static void markStarted(Context c, String id, int atOnce, List<String> accountIds) {
        Edit edit = new Edit() {
            @Override
            public boolean apply(List<PendingOrder> list) {
                for (PendingOrder o : list) {
                    if (id.equals(o.id)) {
                        o.status = STATUS_STARTED;
                        o.startedAt = System.currentTimeMillis();
                        o.atOnce = Math.max(1, atOnce);
                        o.accountIds = accountIds == null ? new ArrayList<>() : new ArrayList<>(accountIds);
                        o.total = o.accountIds.size();
                        return true;
                    }
                }
                return false;
            }
        };
        apply(c, edit);
    }

    /** Marks the order as finished with opened/failed counts. */
    public static void markFinished(Context c, String id, int opened, int failed) {
        Edit edit = new Edit() {
            @Override
            public boolean apply(List<PendingOrder> list) {
                for (PendingOrder o : list) {
                    if (id.equals(o.id)) {
                        o.status = STATUS_COMPLETED;
                        o.opened = opened;
                        o.failed = failed;
                        return true;
                    }
                }
                return false;
            }
        };
        apply(c, edit);
    }

    /** Removes a pending order by id. */
    public static void remove(Context c, String id) {
        Edit edit = new Edit() {
            @Override
            public boolean apply(List<PendingOrder> list) {
                boolean removed = false;
                for (int i = list.size() - 1; i >= 0; i--) {
                    if (id.equals(list.get(i).id)) {
                        list.remove(i);
                        removed = true;
                    }
                }
                return removed;
            }
        };
        apply(c, edit);
    }

    /** Replaces the entire list (used for restore/import). */
    public static void replaceAll(Context c, List<PendingOrder> incoming) {
        final List<PendingOrder> copy = incoming == null ? new ArrayList<>() : new ArrayList<>(incoming);
        Edit edit = new Edit() {
            @Override
            public boolean apply(List<PendingOrder> list) {
                list.clear();
                list.addAll(copy);
                return true;
            }
        };
        apply(c, edit);
    }

    /** Fetch pending orders JSON from a URL and replace the local list (runs off the UI thread). */
    public static void syncFromUrl(final Context c, final String url) {
        BgWork.run(new Runnable() {
            @Override
            public void run() {
                try {
                    java.net.URL u = new java.net.URL(url);
                    java.net.HttpURLConnection conn = (java.net.HttpURLConnection) u.openConnection();
                    conn.setRequestMethod("GET");
                    conn.setConnectTimeout(10000);
                    conn.setReadTimeout(10000);
                    conn.connect();
                    if (conn.getResponseCode() != 200) {
                        conn.disconnect();
                        return;
                    }
                    java.io.InputStream in = conn.getInputStream();
                    java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
                    byte[] tmp = new byte[1024];
                    int r;
                    while ((r = in.read(tmp)) > 0) {
                        buf.write(tmp, 0, r);
                    }
                    in.close();
                    conn.disconnect();
                    String json = buf.toString(java.nio.charset.StandardCharsets.UTF_8);
                    org.json.JSONObject root = new org.json.JSONObject(json);
                    org.json.JSONArray arr = root.optJSONArray("orders");
                    List<PendingOrder> incoming = new ArrayList<>();
                    if (arr != null) {
                        for (int i = 0; i < arr.length(); i++) {
                            incoming.add(fromJson(arr.getJSONObject(i)));
                        }
                    }
                    replaceAll(c, incoming);
                } catch (Throwable ignored) {
                    // Best effort; silent failure keeps existing orders.
                }
            }
        });
    }

    // ---------- persistence ----------

    private interface Edit {
        boolean apply(List<PendingOrder> list);
    }

    private static void apply(Context c, Edit edit) {
        FileIo.apply(c, FILE, LOCK, new FileIo.Transformer<List<PendingOrder>>() {
            @Override
            public List<PendingOrder> read() {
                return loadUnlocked(c);
            }
            @Override
            public List<PendingOrder> write(List<PendingOrder> list) {
                if (edit.apply(list)) {
                    return list;
                }
                return null;
            }
        });
    }

    private static List<PendingOrder> loadUnlocked(Context c) {
        List<PendingOrder> out = new ArrayList<>();
        String json = FileIo.readText(c, FILE);
        if (json == null || json.isEmpty()) {
            return out;
        }
        try {
            org.json.JSONObject root = new org.json.JSONObject(json);
            org.json.JSONArray arr = root.optJSONArray("orders");
            if (arr == null) {
                return out;
            }
            for (int i = 0; i < arr.length(); i++) {
                out.add(fromJson(arr.getJSONObject(i)));
            }
        } catch (Throwable ignored) {
            return out;
        }
        return out;
    }

    private static PendingOrder fromJson(org.json.JSONObject o) {
        PendingOrder p = new PendingOrder();
        p.id = o.optString("id", p.id);
        p.service = o.optString("service", "");
        p.link = o.optString("link", "");
        p.quantity = o.optInt("quantity", 0);
        p.status = o.optString("status", STATUS_PENDING);
        p.createdAt = o.optLong("createdAt", System.currentTimeMillis());
        p.startedAt = o.optLong("startedAt", 0L);
        p.atOnce = o.optInt("atOnce", 1);
        p.accountIds = new ArrayList<>();
        org.json.JSONArray ids = o.optJSONArray("accountIds");
        if (ids != null) {
            for (int i = 0; i < ids.length(); i++) {
                p.accountIds.add(ids.optString(i));
            }
        }
        p.opened = o.optInt("opened", 0);
        p.total = o.optInt("total", 0);
        p.failed = o.optInt("failed", 0);
        return p;
    }

    private static org.json.JSONArray toJsonArray(List<PendingOrder> list) {
        try {
            org.json.JSONArray arr = new org.json.JSONArray();
            for (PendingOrder p : list) {
                org.json.JSONObject o = new org.json.JSONObject();
                o.put("id", p.id);
                o.put("service", p.service);
                o.put("link", p.link);
                o.put("quantity", p.quantity);
                o.put("status", p.status);
                o.put("createdAt", p.createdAt);
                o.put("startedAt", p.startedAt);
                o.put("atOnce", p.atOnce);
                org.json.JSONArray ids = new org.json.JSONArray();
                for (String s : p.accountIds) {
                    ids.put(s);
                }
                o.put("accountIds", ids);
                o.put("opened", p.opened);
                o.put("total", p.total);
                o.put("failed", p.failed);
                arr.put(o);
            }
            return arr;
        } catch (Throwable ignored) {
            return new org.json.JSONArray();
        }
    }

    // FileIo helpers -----------------------------------------------------------

    private static final class FileIo {
        interface Transformer<T> {
            T read();
            T write(T current);
        }

        static <T> void apply(Context c, String file, String lockName, Transformer<T> t) {
            java.io.File dataFile = new java.io.File(c.getFilesDir(), file);
            java.io.File tmpFile = new java.io.File(c.getFilesDir(), file + ".tmp");
            try {
                T current = t.read();
                T next = t.write(current);
                String json;
                if (next == null) {
                    // Edit made no change: leave existing file as-is.
                    return;
                }
                json = toJsonString(next);
                if (json == null) {
                    return;
                }
                java.io.FileWriter fw = new java.io.FileWriter(tmpFile);
                fw.write(json);
                fw.flush();
                fw.close();
                tmpFile.renameTo(dataFile);
            } catch (Throwable ignored) {
                // Best effort; keep existing data.
            }
        }

        static String readText(Context c, String file) {
            java.io.File f = new File(c.getFilesDir(), file);
            if (!f.exists()) {
                return null;
            }
            java.io.FileInputStream fis = null;
            try {
                fis = new java.io.FileInputStream(f);
                byte[] buf = new byte[(int) f.length()];
                int total = 0;
                while (total < buf.length) {
                    int r = fis.read(buf, total, buf.length - total);
                    if (r < 0) {
                        break;
                    }
                    total += r;
                }
                return new String(buf, 0, total, java.nio.charset.StandardCharsets.UTF_8);
            } catch (Throwable ignored) {
                return null;
            } finally {
                if (fis != null) {
                    try { fis.close(); } catch (Throwable ignored) {}
                }
            }
        }

        private static <T> String toJsonString(T current) {
            if (current == null) {
                return null;
            }
            try {
                if (current instanceof List) {
                    org.json.JSONObject root = new org.json.JSONObject();
                    root.put("orders", toJsonArray((List<PendingOrder>) current));
                    return root.toString();
                }
                return String.valueOf(current);
            } catch (Throwable ignored) {
                return null;
            }
        }
    }
}
