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
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * The floating windows run each in its own process (PopupService1..20), and the main screen is a third.
 * SharedPreferences does not keep its cached copy in sync across processes on modern Android (the
 * MODE_MULTI_PROCESS flag it used to rely on has not worked reliably for years), so a value one process
 * writes can stay invisible to another: a link could look held, gated or queued forever to a window that
 * never sees the update, while the window list or History shows the truth. This file is the single,
 * always-reread source for the few values every process must agree on right now: which links are held,
 * a page set aside, the start gate, which link owns a slot, the paused queue and the control panel's
 * closed flag. It is read fresh from disk on every call (like RunStore) instead of trusting an in-memory
 * cache, and every change is written with a file lock and an atomic rename so a half-written file is
 * never read by another process.
 */
final class FloatState {
    private static final Object MONITOR = new Object();

    private FloatState() {
    }

    private interface Edit {
        void apply(JSONObject state) throws Exception;
    }

    private static File dataFile(Context context) {
        return new File(context.getFilesDir(), "float_state.json");
    }

    private static File tmpFile(Context context) {
        return new File(context.getFilesDir(), "float_state.tmp");
    }

    private static File lockFile(Context context) {
        return new File(context.getFilesDir(), "float_state.lock");
    }

    /** Always reads the file fresh from disk: never a process's own stale in-memory copy. */
    private static JSONObject read(Context context) {
        File file = dataFile(context);
        if (!file.exists()) {
            return new JSONObject();
        }
        try {
            FileInputStream in = new FileInputStream(file);
            try {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                }
                String text = new String(out.toByteArray(), StandardCharsets.UTF_8);
                return text.trim().isEmpty() ? new JSONObject() : new JSONObject(text);
            } finally {
                in.close();
            }
        } catch (Throwable e) {
            Log.e("FloatState", "read failed; starting clean", e);
            return new JSONObject();
        }
    }

    private static void write(Context context, JSONObject state) throws Exception {
        FileOutputStream out = new FileOutputStream(tmpFile(context));
        try {
            out.write(state.toString().getBytes(StandardCharsets.UTF_8));
            out.getFD().sync();
        } finally {
            out.close();
        }
        if (!tmpFile(context).renameTo(dataFile(context))) {
            throw new IOException("rename failed");
        }
    }

    /** Applies one change under the cross-process file lock. Lost silently (logged) if the lock cannot be taken. */
    private static void edit(Context context, Edit edit) {
        synchronized (MONITOR) {
            RandomAccessFile raf = null;
            FileLock lock = null;
            try {
                raf = new RandomAccessFile(lockFile(context), "rw");
                lock = FileLocks.tryAcquire(raf.getChannel());
                if (lock == null) {
                    Log.w("FloatState", "state file busy; change dropped");
                    return;
                }
                JSONObject state = read(context);
                edit.apply(state);
                write(context, state);
            } catch (Throwable th) {
                Log.e("FloatState", "edit failed", th);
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

    private static Set<String> toSet(JSONObject state, String key) {
        Set<String> out = new HashSet<>();
        JSONArray arr = state.optJSONArray(key);
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                out.add(arr.optString(i));
            }
        }
        return out;
    }

    private static void putSet(JSONObject state, String key, Set<String> values) throws Exception {
        state.put(key, new JSONArray(values));
    }

    // ---- Held links ----

    static Set<String> heldLinks(Context context) {
        return toSet(read(context), "held");
    }

    static boolean isLinkHeld(Context context, String linkId) {
        return linkId != null && heldLinks(context).contains(linkId);
    }

    static void setLinkHeld(Context context, final String linkId, final boolean held) {
        edit(context, state -> {
            Set<String> set = toSet(state, "held");
            if (held) {
                set.add(linkId);
            } else {
                set.remove(linkId);
            }
            putSet(state, "held", set);
        });
    }

    // ---- Pages set aside within a run ----

    static Set<String> asideIds(Context context, String linkId) {
        return toSet(read(context), "aside_" + linkId);
    }

    static void addAside(Context context, final String linkId, final String accountId) {
        edit(context, state -> {
            Set<String> set = toSet(state, "aside_" + linkId);
            set.add(accountId);
            putSet(state, "aside_" + linkId, set);
        });
    }

    static int asideStreak(Context context, String linkId) {
        return read(context).optInt("streak_" + linkId, 0);
    }

    static void setAsideStreak(Context context, final String linkId, final int n) {
        edit(context, state -> state.put("streak_" + linkId, n));
    }

    static void clearAside(Context context, final String linkId) {
        edit(context, state -> {
            state.remove("aside_" + linkId);
            state.remove("streak_" + linkId);
        });
    }

    // ---- Which link owns a window / an account ----

    static void setAccountLink(Context context, final String accountId, final String linkId) {
        edit(context, state -> state.put("acc_link_" + accountId, linkId));
    }

    static String accountLink(Context context, String accountId) {
        String v = read(context).optString("acc_link_" + accountId, null);
        return v == null || v.isEmpty() ? null : v;
    }

    static void setSlotLink(Context context, final int slot, final String linkId) {
        edit(context, state -> state.put("slot_link_" + slot, linkId));
    }

    static String slotLink(Context context, int slot) {
        String v = read(context).optString("slot_link_" + slot, null);
        return v == null || v.isEmpty() ? null : v;
    }

    // ---- Start gate: briefly holds the line so windows start one after another ----

    static void setGate(Context context, final String owner, final long until) {
        edit(context, state -> {
            state.put("gate_owner", owner);
            state.put("gate_until", until);
        });
    }

    static String gateOwner(Context context) {
        String v = read(context).optString("gate_owner", null);
        return v == null || v.isEmpty() ? null : v;
    }

    static boolean gateActive(Context context) {
        return read(context).optLong("gate_until", 0L) > System.currentTimeMillis();
    }

    static void clearGateAll(Context context) {
        edit(context, state -> state.put("gate_until", 0L));
    }

    static void clearGate(Context context, final String owner) {
        edit(context, state -> {
            String current = state.optString("gate_owner", null);
            if (owner != null && owner.equals(current)) {
                state.put("gate_until", 0L);
            }
        });
    }

    // ---- Restart "only the stopped pages" focus ----

    static String focusLink(Context context) {
        String v = read(context).optString("focus_link", null);
        return v == null || v.isEmpty() ? null : v;
    }

    static Set<String> focusIds(Context context) {
        return toSet(read(context), "focus_ids");
    }

    static void setFocus(Context context, final String linkId, final Set<String> ids) {
        edit(context, state -> {
            state.put("focus_link", linkId);
            putSet(state, "focus_ids", ids);
        });
    }

    static void clearFocus(Context context) {
        edit(context, state -> {
            state.remove("focus_link");
            state.remove("focus_ids");
        });
    }

    // ---- The short queue used while the start gate is up ----

    static void setQueue(Context context, final String ids, final String url, final String run, final boolean hold) {
        edit(context, state -> {
            state.put("queue_ids", ids);
            state.put("queue_url", url == null ? JSONObject.NULL : url);
            state.put("queue_run", run == null ? JSONObject.NULL : run);
            state.put("queue_hold", hold);
        });
    }

    static String queueIds(Context context) {
        return read(context).optString("queue_ids", "");
    }

    static void setQueueIds(Context context, final String ids) {
        edit(context, state -> state.put("queue_ids", ids));
    }

    static String queueUrl(Context context) {
        String v = read(context).optString("queue_url", null);
        return v == null || v.isEmpty() ? null : v;
    }

    static String queueRun(Context context) {
        String v = read(context).optString("queue_run", null);
        return v == null || v.isEmpty() ? null : v;
    }

    static boolean queueHold(Context context) {
        return read(context).optBoolean("queue_hold", false);
    }

    // ---- Control panel closed flag (read by every process to decide whether to show it) ----

    static boolean panelClosed(Context context) {
        return read(context).optBoolean("panel_closed", false);
    }

    static void setPanelClosed(Context context, final boolean closed) {
        edit(context, state -> state.put("panel_closed", closed));
    }

    // ---- Resume after Restart ----

    static void addResumeIds(Context context, final Set<String> ids) {
        edit(context, state -> {
            Set<String> set = toSet(state, "resume_ids");
            set.addAll(ids);
            putSet(state, "resume_ids", set);
        });
    }

    static boolean consumeResume(Context context, final String id) {
        final boolean[] had = {false};
        edit(context, state -> {
            Set<String> set = toSet(state, "resume_ids");
            had[0] = set.remove(id);
            if (had[0]) {
                putSet(state, "resume_ids", set);
            }
        });
        return had[0];
    }

    static void setResumeUrl(Context context, final String id, final String url) {
        if (url == null || !url.startsWith("http")) {
            return;
        }
        edit(context, state -> state.put("resume_url_" + id, url));
    }

    static String resumeUrl(Context context, String id) {
        return read(context).optString("resume_url_" + id, null);
    }

    // ---- The one floating toggle button: paused (closed by the user) and which links to bring back ----

    static boolean togglePaused(Context context) {
        return read(context).optBoolean("toggle_paused", false);
    }

    static Set<String> togglePausedLinks(Context context) {
        return toSet(read(context), "toggle_links");
    }

    static void setTogglePaused(Context context, final boolean paused, final Set<String> links) {
        edit(context, state -> {
            state.put("toggle_paused", paused);
            putSet(state, "toggle_links", links == null ? new HashSet<>() : links);
        });
    }

    // ---- Which window is on top ----

    static void setFrontSlot(Context context, final int slot) {
        edit(context, state -> state.put("front_slot", slot));
    }

    static int frontSlot(Context context) {
        return read(context).optInt("front_slot", 0);
    }
    // ---- Fixed grid place of each window (kept until its link is complete) ----

    /**
     * Gives every key in {@code live} a grid cell and returns the key to cell map. A key keeps the cell it
     * has until it is neither live nor in {@code reserved} (a link between two pages, or held with pages
     * left), so a window never moves because another one closed. A new key takes the lowest free cell.
     * Returns null when the state file could not be updated (the caller then falls back to a plain order).
     */
    static Map<String, Integer> syncCells(Context context, final Collection<String> live, final Set<String> reserved) {
        final Map<String, Integer> result = new HashMap<>();
        final boolean[] done = {false};
        edit(context, state -> {
            JSONObject old = state.optJSONObject("link_cell");
            Map<String, Integer> before = new HashMap<>();
            if (old != null) {
                java.util.Iterator<String> it = old.keys();
                while (it.hasNext()) {
                    String key = it.next();
                    before.put(key, old.optInt(key, -1));
                }
            }
            Map<String, Integer> cells = assignCells(before, live, reserved);
            JSONObject out = new JSONObject();
            for (Map.Entry<String, Integer> e : cells.entrySet()) {
                out.put(e.getKey(), e.getValue());
            }
            state.put("link_cell", out);
            result.putAll(cells);
            done[0] = true;
        });
        return done[0] ? result : null;
    }

    /** The cell rules, free of Android types: keep what is live or reserved, give new keys the lowest free cell. */
    static Map<String, Integer> assignCells(Map<String, Integer> before, Collection<String> live, Set<String> reserved) {
        Map<String, Integer> cells = new HashMap<>();
        Set<Integer> used = new HashSet<>();
        for (Map.Entry<String, Integer> e : before.entrySet()) {
            String key = e.getKey();
            int cell = e.getValue();
            if ((live.contains(key) || reserved.contains(key)) && cell >= 0 && used.add(cell)) {
                cells.put(key, cell);
            }
        }
        for (String key : live) {
            if (cells.containsKey(key)) {
                continue;
            }
            int cell = 0;
            while (used.contains(cell)) {
                cell++;
            }
            used.add(cell);
            cells.put(key, cell);
        }
        return cells;
    }

    /** Keys that currently hold a grid cell. */
    static Set<String> cellKeys(Context context) {
        Set<String> out = new HashSet<>();
        JSONObject cells = read(context).optJSONObject("link_cell");
        if (cells != null) {
            java.util.Iterator<String> it = cells.keys();
            while (it.hasNext()) {
                out.add(it.next());
            }
        }
        return out;
    }
}
