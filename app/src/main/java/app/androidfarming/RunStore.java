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
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/* JADX INFO: Access modifiers changed from: package-private */
/* loaded from: classes.dex */
public final class RunStore {
    private static final Object MONITOR = new Object();
    /** Link id prefix of a "Remove followers" run: same windows and queue as Follow, but it presses Unfollow. */
    static final String UNFOLLOW_PREFIX = "unfollow:";

    static boolean isUnfollow(Run run) {
        return run != null && run.linkId != null && run.linkId.startsWith(UNFOLLOW_PREFIX);
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    /* loaded from: classes.dex */
    public interface Edit {
        boolean apply(List<Run> list);
    }

    /** A run that has just finished: every item was handled and no window of it is still open. */
    static final class Finished {
        final String linkId;
        final String title;
        final int opened;
        final int failed;

        Finished(String linkId, String title, int opened, int failed) {
            this.linkId = linkId;
            this.title = title;
            this.opened = opened;
            this.failed = failed;
        }
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    /* loaded from: classes.dex */
    public static final class Run {
        String linkId;
        String mainId;
        boolean notified;
        int skipped;
        long started;
        String title;
        String url;
        /** How many windows of this link run side by side. Each link keeps its own count: one link
         * running 3 at a time never borrows from or gives way to another link running at the same time. */
        int atOnce = 1;
        /** The links started by one Start press share a batch: they open page by page together. Null for older runs. */
        String batch;
        final List<String> ids = new ArrayList();
        final Set<String> opened = new LinkedHashSet();

        Run() {
        }

        /* JADX INFO: Access modifiers changed from: package-private */
        public int total() {
            return this.ids.size();
        }

        /* JADX INFO: Access modifiers changed from: package-private */
        public int openedCount() {
            int i = 0;
            Iterator<String> it = this.ids.iterator();
            while (true) {
                int i2 = i;
                if (it.hasNext()) {
                    i = this.opened.contains(it.next()) ? i2 + 1 : i2;
                } else {
                    return i2;
                }
            }
        }

        /* JADX INFO: Access modifiers changed from: package-private */
        public int waiting() {
            return total() - openedCount();
        }
    }

    /** A page's Follow was done in the desktop: it counts as opened for this link's run. */
    static void recordFollow(final Context context, final String linkId, final String accountId) {
        edit(context, new Edit() {
            @Override
            public boolean apply(List<Run> list) {
                for (Run run : list) {
                    if (linkId.equals(run.linkId)) {
                        return run.opened.add(accountId);
                    }
                }
                return false;
            }
        });
    }

    /** The page was unfollowed: it no longer counts as opened in this link's runs. */
    static void forgetFollow(final Context context, final String linkId, final String accountId) {
        edit(context, new Edit() {
            @Override
            public boolean apply(List<Run> list) {
                boolean changed = false;
                for (Run run : list) {
                    if (linkId.equals(run.linkId)) {
                        changed |= run.opened.remove(accountId);
                    }
                }
                return changed;
            }
        });
    }

    /** The desktop run of this link has no window and nothing queued: it is finished. Returns it, or null. */
    static Run finishFromDesktop(final Context context, final String linkId) {
        final Run[] out = new Run[1];
        edit(context, new Edit() {
            @Override
            public boolean apply(List<Run> list) {
                for (Run run : list) {
                    if (linkId.equals(run.linkId) && !run.notified) {
                        run.notified = true;
                        out[0] = run;
                        return true;
                    }
                }
                return false;
            }
        });
        return out[0];
    }

    private RunStore() {
    }

    private static File dataFile(Context context) {
        return new File(context.getFilesDir(), "link_runs.json");
    }

    private static File tmpFile(Context context) {
        return new File(context.getFilesDir(), "link_runs.tmp");
    }

    private static File lockFile(Context context) {
        return new File(context.getFilesDir(), "link_runs.lock");
    }

    /**
     * Reads the saved runs. Returns null when the file exists but cannot be read, so callers never
     * treat a damaged file as "no runs" and never write over it. A file that cannot be parsed is
     * moved aside (kept for recovery) so the next save starts a fresh file.
     */
    private static List<Run> read(Context context) {
        File dataFile = dataFile(context);
        if (!dataFile.exists()) {
            return new ArrayList<>();
        }
        String text;
        try {
            FileInputStream fileInputStream = new FileInputStream(dataFile);
            try {
                ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
                byte[] bArr = new byte[4096];
                while (true) {
                    int read = fileInputStream.read(bArr);
                    if (read <= 0) {
                        break;
                    }
                    byteArrayOutputStream.write(bArr, 0, read);
                }
                text = new String(byteArrayOutputStream.toByteArray(), StandardCharsets.UTF_8);
            } finally {
                fileInputStream.close();
            }
        } catch (IOException e) {
            Log.e("RunStore", "read failed", e);
            return null;
        }
        try {
            ArrayList<Run> arrayList = new ArrayList<>();
            JSONArray jSONArray = new JSONObject(text).getJSONArray("runs");
            for (int i = 0; i < jSONArray.length(); i++) {
                JSONObject jSONObject = jSONArray.optJSONObject(i);
                if (jSONObject == null || !jSONObject.has("link")) {
                    // One damaged entry is skipped; the other runs are still read.
                    Log.w("RunStore", "skipped a damaged run entry");
                    continue;
                }
                Run run = new Run();
                run.linkId = jSONObject.getString("link");
                run.title = jSONObject.optString("title", "");
                run.url = jSONObject.isNull("url") ? null : jSONObject.optString("url", null);
                run.mainId = jSONObject.isNull("main") ? null : jSONObject.optString("main", null);
                run.started = jSONObject.optLong("started", 0L);
                run.skipped = jSONObject.optInt("skipped", 0);
                run.atOnce = Math.max(1, jSONObject.optInt("atOnce", 1));
                run.batch = jSONObject.isNull("batch") ? null : jSONObject.optString("batch", null);
                // Runs saved before this flag existed were never announced; they must not notify now.
                run.notified = jSONObject.optBoolean("notified", true);
                JSONArray optJSONArray = jSONObject.optJSONArray("ids");
                for (int i2 = 0; optJSONArray != null && i2 < optJSONArray.length(); i2++) {
                    run.ids.add(optJSONArray.getString(i2));
                }
                JSONArray optJSONArray2 = jSONObject.optJSONArray("opened");
                for (int i3 = 0; optJSONArray2 != null && i3 < optJSONArray2.length(); i3++) {
                    run.opened.add(optJSONArray2.getString(i3));
                }
                arrayList.add(run);
            }
            return arrayList;
        } catch (Exception e) {
            Log.e("RunStore", "parse failed", e);
            dataFile.renameTo(new File(dataFile.getPath() + ".damaged"));
            return null;
        }
    }

    private static void write(Context context, List<Run> list) throws Exception {
        JSONArray jSONArray = new JSONArray();
        for (Run run : list) {
            JSONObject jSONObject = new JSONObject();
            jSONObject.put("link", run.linkId);
            jSONObject.put("title", run.title == null ? "" : run.title);
            jSONObject.put("url", run.url == null ? JSONObject.NULL : run.url);
            jSONObject.put("main", run.mainId == null ? JSONObject.NULL : run.mainId);
            jSONObject.put("started", run.started);
            jSONObject.put("skipped", run.skipped);
            jSONObject.put("atOnce", run.atOnce);
            jSONObject.put("batch", run.batch == null ? JSONObject.NULL : run.batch);
            jSONObject.put("notified", run.notified);
            jSONObject.put("ids", new JSONArray((Collection) run.ids));
            jSONObject.put("opened", new JSONArray((Collection) run.opened));
            jSONArray.put(jSONObject);
        }
        JSONObject jSONObject2 = new JSONObject();
        jSONObject2.put("runs", jSONArray);
        FileOutputStream fileOutputStream = new FileOutputStream(tmpFile(context));
        try {
            fileOutputStream.write(jSONObject2.toString().getBytes(StandardCharsets.UTF_8));
            fileOutputStream.getFD().sync();
            fileOutputStream.close();
            if (!tmpFile(context).renameTo(dataFile(context))) {
                throw new IOException("rename failed");
            }
        } catch (Throwable th) {
            fileOutputStream.close();
            throw th;
        }
    }

    /** Applies one change under the file lock. Returns false when the change was not saved. */
    private static boolean edit(Context context, Edit edit) {
        synchronized (MONITOR) {
            RandomAccessFile raf = null;
            FileLock lock = null;
            try {
                raf = new RandomAccessFile(lockFile(context), "rw");
                lock = FileLocks.tryAcquire(raf.getChannel());
                if (lock == null) {
                    throw new java.io.IOException("file is busy");
                }
                List<Run> data = read(context);
                if (data == null) {
                    // The file could not be read: never write a list built from nothing over it.
                    return false;
                }
                if (edit.apply(data)) {
                    write(context, data);
                }
                return true;
            } catch (Throwable th) {
                Log.e("RunStore", "edit failed", th);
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

    /* JADX INFO: Access modifiers changed from: package-private */
    public static List<Run> all(Context context) {
        List<Run> runs = read(context);
        return runs == null ? new ArrayList<Run>() : runs;
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static Run find(Context context, String str) {
        for (Run run : all(context)) {
            if (run.linkId.equals(str)) {
                return run;
            }
        }
        return null;
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static void start(Context context, String str, String str2, String str3, String str4, List<String> list, int i) {
        start(context, str, str2, str3, str4, list, i, 1);
    }

    /** As the other start(), with atOnce: how many windows of this one link run side by side. */
    public static void start(Context context, final String str, final String str2, final String str3, final String str4, final List<String> list, final int i, final int atOnce) {
        start(context, str, str2, str3, str4, list, i, atOnce, null);
    }

    /** As the other start(), in a batch: links started together open page by page, all of them on the same page first. */
    public static void start(Context context, final String str, final String str2, final String str3, final String str4, final List<String> list, final int i, final int atOnce, final String batch) {
        edit(context, new Edit() { // from class: app.androidfarming.RunStore.1
            @Override // app.androidfarming.RunStore.Edit
            public boolean apply(List<Run> list2) {
                for (int size = list2.size() - 1; size >= 0; size--) {
                    if (list2.get(size).linkId.equals(str)) {
                        list2.remove(size);
                    }
                }
                Run run = new Run();
                run.linkId = str;
                run.title = str2;
                run.url = str3;
                run.mainId = str4;
                run.started = System.currentTimeMillis();
                run.skipped = i;
                run.atOnce = Math.max(1, atOnce);
                run.batch = batch;
                run.notified = false;
                run.ids.addAll(list);
                list2.add(run);
                return true;
            }
        });
    }

    /**
     * Takes up to {@code i} waiting items and marks them opened. Items whose account is not in
     * {@code set} are removed as "not signed in", but only when {@code accountsKnown} is true: an
     * account list that could not be read must not discard the queue.
     */
    static List<String[]> claim(Context context, final int i, final Set<String> set, final boolean accountsKnown) {
        return claim(context, i, set, accountsKnown, null);
    }

    /** As claim, but only pages of onlyLink (when it is not null): a window keeps to the link it was opened for. */
    static List<String[]> claim(Context context, final int i, final Set<String> set, final boolean accountsKnown, final String onlyLink) {
        final ArrayList<String[]> arrayList = new ArrayList<>();
        if (!accountsKnown) {
            return arrayList;
        }
        final Set<String> held = Prefs.heldLinks(context);
        final String focusLink = Prefs.focusLink(context);
        final Set<String> focusIds = focusLink == null ? null : Prefs.focusIds(context);
        // Accounts already open in a window (and those picked in this round) are not given to a second window.
        final Set<String> busy = Popups.busyAccounts(context);
        // Page by page. The links started together (one batch) open the same page first, one window per link,
        // and move on to the next page only when every window of the page has closed. One batch runs at a time,
        // so only one account's windows are open at once: all windows share one cookie store.
        boolean saved = edit(context, new Edit() {
            @Override
            public boolean apply(List<Run> list) {
                List<Run> eligible = new ArrayList<>();
                for (Run run : list) {
                    if (held.contains(run.linkId)) {
                        continue; // held back by the user: waits until resumed
                    }
                    if (focusLink != null && focusLink.equals(run.linkId)) {
                        boolean pending = false;
                        for (String id : run.ids) {
                            pending |= focusIds.contains(id) && !run.opened.contains(id);
                        }
                        if (!pending) {
                            Prefs.clearFocus(context); // the stopped pages are all done
                        }
                    }
                    eligible.add(run);
                }
                // Pages that cannot open for a link (not signed in, or finished for it) leave its queue.
                for (Run run : eligible) {
                    Set<String> done = new HashSet<String>(OpenedStore.finishedFor(context, run.linkId));
                    done.addAll(Prefs.asideIds(context, run.linkId));
                    Iterator<String> it = run.ids.iterator();
                    while (it.hasNext()) {
                        String id = it.next();
                        if (!run.opened.contains(id) && (done.contains(id) || !set.contains(id))) {
                            it.remove();
                            run.skipped++;
                        }
                    }
                }
                // Every batch that still has pages or open windows gets its turn, in start order, so as many
                // links as the user starts run side by side (each window runs in its own process with its own
                // cookie store). An account that is open in one batch's window is never given to another batch.
                List<String> keys = new ArrayList<>();
                // One link at a time: only the first link (in start order) that still has pages or open windows
                // runs. Its "Open at once" is the number of windows; the other links wait their turn.
                for (Run run : eligible) {
                    if (keys.isEmpty() && (hasPending(run, set, focusLink, focusIds) || anyBusy(run, busy))) {
                        keys.add(keyOf(run));
                    }
                }
                for (String key : keys) {
                    if (arrayList.size() >= i) {
                        break;
                    }
                    List<Run> batch = new ArrayList<>();
                    List<String> order = new ArrayList<>();
                    Set<String> foreign = new HashSet<>(busy);
                    for (Run run : eligible) {
                        if (!key.equals(keyOf(run))) {
                            continue;
                        }
                        batch.add(run);
                        foreign.removeAll(run.opened);
                        for (String id : run.ids) {
                            if (!order.contains(id)) {
                                order.add(id);
                            }
                        }
                    }
                    // How many pages run at once: each link in the batch keeps its own "Open at once", added together.
                    int width = 0;
                    for (Run run : batch) {
                        width += Math.max(1, run.atOnce);
                    }
                    // The pages to work on now: the first ones, in pool order, that are already open or waiting,
                    // up to that width. Every one of them opens its window for every link in the batch that still
                    // has it pending, so a page already mid-way through the batch's links is finished before a
                    // later page is started, while several pages run side by side the way "Open at once" asks.
                    List<String> currents = new ArrayList<>();
                    for (String id : order) {
                        if (currents.size() >= width) {
                            break;
                        }
                        if (foreign.contains(id)) {
                            continue; // open in another batch's window: one window per account
                        }
                        boolean waiting = false;
                        for (Run run : batch) {
                            waiting |= isPending(run, id, set, focusLink, focusIds);
                        }
                        if (busy.contains(id) || waiting) {
                            currents.add(id);
                        }
                    }
                    for (String current : currents) {
                        if (arrayList.size() >= i) {
                            break;
                        }
                        for (Run run : batch) {
                            if (arrayList.size() >= i) {
                                break;
                            }
                            if (!isPending(run, current, set, focusLink, focusIds)) {
                                continue;
                            }
                            run.opened.add(current);
                            busy.add(current);
                            arrayList.add(new String[]{run.linkId, run.url, current});
                        }
                    }
                }
                return true;
            }
        });
        if (!saved) {
            // The opened marks were not saved: no window may open for these pages (it could open them twice).
            arrayList.clear();
        }
        return arrayList;
    }

    /** The next page of a run that may be claimed now. Finished pages, and pages outside the account set, leave the queue. */
    private static boolean isPending(Run run, String id, Set<String> set, String focusLink, Set<String> focusIds) {
        if (!run.ids.contains(id) || run.opened.contains(id) || !set.contains(id)) {
            return false;
        }
        return focusLink == null || !focusLink.equals(run.linkId) || focusIds.contains(id);
    }

    private static boolean hasPending(Run run, Set<String> set, String focusLink, Set<String> focusIds) {
        for (String id : run.ids) {
            if (isPending(run, id, set, focusLink, focusIds)) {
                return true;
            }
        }
        return false;
    }

    private static boolean anyBusy(Run run, Set<String> busy) {
        for (String id : run.ids) {
            if (busy.contains(id)) {
                return true;
            }
        }
        return false;
    }

    /** Runs started by one Start press share a batch; a run without one is its own batch. */
    /**
     * One page queue for every run: a new start joins the page that is open now, so runs started
     * one after another run side by side on the same page, and the next page waits for all of them.
     */
    private static String keyOf(Run run) {
        return run.linkId; // one batch per link: a link's own windows run together
    }

    /** Links that still have pages to open and are not held. Decides how many windows run at once. */
    static int activeRuns(Context context) {
        int n = 0;
        Set<String> held = Prefs.heldLinks(context);
        for (Run run : all(context)) {
            if (held.contains(run.linkId)) {
                continue;
            }
            Set<String> done = OpenedStore.finishedFor(context, run.linkId);
            for (String id : run.ids) {
                if (!run.opened.contains(id) && !done.contains(id)) {
                    n++;
                    break;
                }
            }
        }
        return n;
    }

    /** Puts one claimed item back in the queue, used when no window could be opened for it. */
    static void unclaim(Context context, final String str, final String str2) {
        Edit change = new Edit() {
            @Override
            public boolean apply(List<Run> list) {
                boolean changed = false;
                for (Run run : list) {
                    if (run.linkId.equals(str)) {
                        changed |= run.opened.remove(str2);
                    }
                }
                return changed;
            }
        };
        // The file may be busy for a moment: retry, so a page never stays marked opened without a window.
        for (int attempt = 0; attempt < 4; attempt++) {
            if (edit(context, change)) {
                return;
            }
            try {
                Thread.sleep(120L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
        Log.e("RunStore", "a page could not be put back in the queue");
    }

    /**
     * Finds runs that have nothing left to open and no window still open, marks each one as
     * notified, and returns them. A run is returned at most once, because the mark is saved in the
     * same locked step. {@code floating} holds the account ids that still have an open window.
     */
    static List<Finished> markFinished(Context context, final Set<String> floating) {
        final ArrayList<Finished> done = new ArrayList<>();
        boolean saved = edit(context, new Edit() { // from class: app.androidfarming.RunStore.7
            @Override // app.androidfarming.RunStore.Edit
            public boolean apply(List<Run> list) {
                boolean changed = false;
                for (Run run : list) {
                    if (run.notified || run.waiting() > 0) {
                        continue;
                    }
                    int opened = run.openedCount();
                    if (opened == 0 && run.skipped == 0) {
                        continue;
                    }
                    boolean stillOpen = false;
                    for (String id : run.opened) {
                        stillOpen |= floating.contains(id);
                    }
                    if (stillOpen) {
                        continue;
                    }
                    run.notified = true;
                    done.add(new Finished(run.linkId, run.title, opened, run.skipped));
                    changed = true;
                }
                return changed;
            }
        });
        return saved ? done : new ArrayList<Finished>();
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static void stopWaiting(Context context, final String str) {
        edit(context, new Edit() { // from class: app.androidfarming.RunStore.4
            @Override // app.androidfarming.RunStore.Edit
            public boolean apply(List<Run> list) {
                for (Run run : list) {
                    if (run.linkId.equals(str)) {
                        for (int size = run.ids.size() - 1; size >= 0; size--) {
                            if (!run.opened.contains(run.ids.get(size))) {
                                run.ids.remove(size);
                            }
                        }
                        return true;
                    }
                }
                return false;
            }
        });
    }

    /**
     * Drops a run's pages that have not opened yet, so they are never claimed again, but keeps the run
     * itself (with what it already opened) so it still shows correctly in History.
     */
    public static void dropPending(Context context, final String linkId) {
        edit(context, new Edit() {
            @Override
            public boolean apply(List<Run> list) {
                for (Run run : list) {
                    if (run.linkId.equals(linkId)) {
                        run.ids.retainAll(run.opened);
                    }
                }
                return true;
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static void remove(Context context, final String str) {
        edit(context, new Edit() { // from class: app.androidfarming.RunStore.5
            @Override // app.androidfarming.RunStore.Edit
            public boolean apply(List<Run> list) {
                boolean z;
                boolean z2 = false;
                int size = list.size() - 1;
                while (size >= 0) {
                    if (list.get(size).linkId.equals(str)) {
                        list.remove(size);
                        z = true;
                    } else {
                        z = z2;
                    }
                    size--;
                    z2 = z;
                }
                return z2;
            }
        });
    }

    /** True while this link still has a page that is neither opened nor finished: its window place stays reserved. */
    static boolean linkHasPages(Context context, String linkId) {
        Run run = linkId == null ? null : find(context, linkId);
        if (run == null) {
            return false;
        }
        Set<String> done = OpenedStore.finishedFor(context, linkId);
        for (String id : run.ids) {
            if (!run.opened.contains(id) && !done.contains(id)) {
                return true;
            }
        }
        return false;
    }
}
