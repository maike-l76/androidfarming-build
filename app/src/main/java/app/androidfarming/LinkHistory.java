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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Permanent record of "which page opened which link, and when".
 *
 * Unlike RunStore (which is reset every time a link is run again), this
 * history is kept until the user resets it or the link is deleted/changed.
 * It is shared between processes (the popup services run in :popN
 * processes), so every change goes through a file lock.
 */
final class LinkHistory {
    private static final int MAX_PER_LINK = 500;
    private static final Object MONITOR = new Object();

    /** One "page X opened link Y at time T" record. */
    static final class Entry {
        String linkId;
        String accountId;
        String accountName;
        long time;
    }

    private interface Edit {
        boolean apply(List<Entry> list);
    }

    private LinkHistory() {
    }

    private static File dataFile(Context context) {
        return new File(context.getFilesDir(), "link_history.json");
    }

    private static File tmpFile(Context context) {
        return new File(context.getFilesDir(), "link_history.tmp");
    }

    private static File lockFile(Context context) {
        return new File(context.getFilesDir(), "link_history.lock");
    }

    private static List<Entry> read(Context context) {
        ArrayList<Entry> out = new ArrayList<>();
        File file = dataFile(context);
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
                JSONArray arr = new JSONObject(new String(buf.toByteArray(), StandardCharsets.UTF_8)).getJSONArray("history");
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    Entry e = new Entry();
                    e.linkId = o.optString("link");
                    e.accountId = o.optString("account");
                    e.accountName = o.optString("name");
                    e.time = o.optLong("time", 0L);
                    if (e.linkId.length() > 0 && e.accountId.length() > 0) {
                        out.add(e);
                    }
                }
            } finally {
                in.close();
            }
        } catch (Throwable th) {
            Log.e("LinkHistory", "read failed", th);
        }
        return out;
    }

    private static void write(Context context, List<Entry> list) throws Exception {
        JSONArray arr = new JSONArray();
        for (Entry e : list) {
            JSONObject o = new JSONObject();
            o.put("link", e.linkId);
            o.put("account", e.accountId);
            o.put("name", e.accountName == null ? "" : e.accountName);
            o.put("time", e.time);
            arr.put(o);
        }
        JSONObject root = new JSONObject();
        root.put("history", arr);
        FileOutputStream out = new FileOutputStream(tmpFile(context));
        try {
            out.write(root.toString().getBytes(StandardCharsets.UTF_8));
            out.getFD().sync();
        } finally {
            out.close();
        }
        if (!tmpFile(context).renameTo(dataFile(context))) {
            throw new IOException("rename failed");
        }
    }

    private static void edit(Context context, Edit edit) {
        synchronized (MONITOR) {
            RandomAccessFile raf = null;
            FileLock lock = null;
            try {
                raf = new RandomAccessFile(lockFile(context), "rw");
                lock = raf.getChannel().lock();
                List<Entry> list = read(context);
                if (edit.apply(list)) {
                    write(context, list);
                }
            } catch (Throwable th) {
                Log.e("LinkHistory", "edit failed", th);
            } finally {
                if (lock != null) {
                    try {
                        lock.close();
                    } catch (IOException e) {
                    }
                }
                if (raf != null) {
                    try {
                        raf.close();
                    } catch (IOException e2) {
                    }
                }
            }
        }
    }

    /** Save "this page opened this link now". Safe to call from any process. */
    static void record(Context context, final String linkId, final String accountId, final String accountName, final long time) {
        if (linkId == null || linkId.length() == 0 || accountId == null || accountId.length() == 0) {
            return;
        }
        edit(context.getApplicationContext(), new Edit() {
            @Override
            public boolean apply(List<Entry> list) {
                Entry e = new Entry();
                e.linkId = linkId;
                e.accountId = accountId;
                e.accountName = accountName == null ? "" : accountName;
                e.time = time;
                list.add(e);
                // keep the file small: drop the oldest records of this link
                int count = 0;
                for (Entry x : list) {
                    if (x.linkId.equals(linkId)) {
                        count++;
                    }
                }
                for (int i = 0; i < list.size() && count > MAX_PER_LINK; i++) {
                    if (list.get(i).linkId.equals(linkId)) {
                        list.remove(i);
                        i--;
                        count--;
                    }
                }
                return true;
            }
        });
    }

    /** All records of one link, newest first. */
    static List<Entry> forLink(Context context, String linkId) {
        ArrayList<Entry> out = new ArrayList<>();
        for (Entry e : read(context.getApplicationContext())) {
            if (e.linkId.equals(linkId)) {
                out.add(0, e);
            }
        }
        return out;
    }

    /** Ids of the pages that already opened this link. */
    static Set<String> usedAccountIds(Context context, String linkId) {
        HashSet<String> out = new HashSet<>();
        for (Entry e : read(context.getApplicationContext())) {
            if (e.linkId.equals(linkId)) {
                out.add(e.accountId);
            }
        }
        return out;
    }

    /** Forget everything about one link (reset, link deleted, or link URL changed). */
    static void clear(Context context, final String linkId) {
        edit(context.getApplicationContext(), new Edit() {
            @Override
            public boolean apply(List<Entry> list) {
                boolean changed = false;
                for (int i = list.size() - 1; i >= 0; i--) {
                    if (list.get(i).linkId.equals(linkId)) {
                        list.remove(i);
                        changed = true;
                    }
                }
                return changed;
            }
        });
    }
}
