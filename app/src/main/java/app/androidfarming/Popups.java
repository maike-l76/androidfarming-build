package app.androidfarming;

import app.androidfarming.notifications.Notifier;
import android.app.ActivityManager;
import android.util.DisplayMetrics;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/* loaded from: classes.dex */
final class Popups {
    private static final Handler HANDLER = new Handler(Looper.getMainLooper());
    /** Serializes slot choice in this process; the file lock below does the same across processes. */
    private static final Object SLOT_MONITOR = new Object();
    private static final long PENDING_MS = 4000;
    static final int SLOTS = 20;
    static volatile int forceFree;

    private interface Work<T> {
        T run();
    }

    private Popups() {
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    /**
     * Windows that run at once: the sum of each active link's own "Open at once" setting, so one
     * link running 3 at a time and another running 1 at a time get 4 windows between them, side by
     * side, each keeping exactly what it asked for. Never more than the screen can hold.
     */
    public static int maxFloats(Context context) {
        int wanted = 0;
        Set<String> countedLinks = new HashSet<>();
        for (RunStore.Run run : RunStore.all(context)) {
            if (Prefs.isLinkHeld(context, run.linkId) || run.waiting() <= 0) {
                continue;
            }
            if (countedLinks.add(run.linkId)) {
                wanted += Math.max(1, run.atOnce);
            }
        }
        if (wanted == 0) {
            // No link run is waiting on anything (a manual open outside a link run): fall back to the
            // app's remembered "at a time" default.
            wanted = Prefs.floatMax(context);
        }
        return Math.max(1, Math.min(capacity(context), wanted));
    }

    /**
     * The centre card of the group frame, in screen pixels: {x, y, width, height}. The windows of a run sit inside it.
     * The card leaves a strip at its top for the counter.
     */
    static int[] areaPx(Context context) {
        android.util.DisplayMetrics dm = context.getResources().getDisplayMetrics();
        int status = dimen(context, "status_bar_height");
        int nav = dimen(context, "navigation_bar_height");
        int h = Math.max(1, dm.heightPixels - status - nav);
        int w = dm.widthPixels;
        if (!groupFrame(context)) {
            // One window at a time: it takes the whole screen, with no centre card.
            return new int[]{0, status, w, h};
        }
        int x = Math.round(w * 0.04f);
        int y = status + Math.round(h * 0.10f);
        int cardW = Math.round(w * 0.92f);
        int cardH = Math.round(h * 0.86f);
        int titleH = Math.round(h * 0.09f);
        return new int[]{x + Math.round(w * 0.02f), y + titleH, cardW - Math.round(w * 0.04f), cardH - titleH - Math.round(h * 0.02f)};
    }

    /** True when the group frame (centre card) is used: more than one window open at once. */
    static boolean groupFrame(Context context) {
        return maxFloats(context) > 1;
    }

    private static int dimen(Context context, String name) {
        int id = context.getResources().getIdentifier(name, "dimen", "android");
        return id > 0 ? context.getResources().getDimensionPixelSize(id) : 0;
    }

    /** Rough memory one floating window needs (its own process and web engine). */
    private static final long WINDOW_MB = 170L;

    /**
     * A WebView window needs both memory and enough screen area to remain usable.
     * Phones may use up to six visible windows and larger displays up to eight.
     * Live available memory is checked before opening each window; low-RAM devices
     * stay capped at two, and pages beyond the current limit remain queued.
     */
    static int capacity(Context context) {
        int screenLimit = 6;
        try {
            android.content.res.Configuration config = context.getResources().getConfiguration();
            if (config.smallestScreenWidthDp >= 600) {
                screenLimit = 8;
            }

            ActivityManager am = (ActivityManager) context.getSystemService("activity");
            if (am == null) {
                return 2;
            }
            ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(info);
            long totalMb = info.totalMem / (1024L * 1024L);
            long availableMb = info.availMem / (1024L * 1024L);
            int byRam = (int) Math.max(1L, totalMb / WINDOW_MB);
            // Reserve about 512 MB of currently available RAM per additional WebView.
            int byAvailable = (int) Math.max(1L, availableMb / 512L);
            if (am.isLowRamDevice()) {
                screenLimit = Math.min(screenLimit, 2);
            }
            return Math.max(1, Math.min(screenLimit, Math.min(byRam, byAvailable)));
        } catch (Throwable th) {
            // If display or memory information is unavailable, keep the conservative phone limit.
            return 2;
        }
    }

    /** True when the phone is short of memory right now. No new window opens until it recovers. */
    static boolean memoryLow(Context context) {
        try {
            ActivityManager am = (ActivityManager) context.getSystemService("activity");
            ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(info);
            return info.lowMemory || info.availMem < 300L * 1024L * 1024L;
        } catch (Throwable th) {
            return false;
        }
    }

    /**
     * Chooses a grid from the actual usable screen area. Portrait phones stack two windows so each
     * keeps a readable width; landscape displays put them side by side. On larger displays the
     * same scoring keeps cells large enough for reliable manual touch input.
     */
    static int[] grid(Context context, int n) {
        int count = Math.max(1, n);
        if (count == 1) {
            return new int[]{1, 1};
        }

        int[] area = areaPx(context);
        int width = Math.max(1, area[2]);
        int height = Math.max(1, area[3]);
        int gap = Ui.dp(context, 6.0f);
        double targetAspect = width >= height ? 0.90d : (9.0d / 16.0d);
        double minCellWidth = Ui.dp(context, 160.0f);
        double minCellHeight = Ui.dp(context, 180.0f);
        int bestCols = 1;
        int bestRows = count;
        double bestScore = Double.MAX_VALUE;

        for (int cols = 1; cols <= count; cols++) {
            int rows = (count + cols - 1) / cols;
            double cellW = (width - gap * (cols + 1)) / (double) cols;
            double cellH = (height - gap * (rows + 1)) / (double) rows;
            if (cellW <= 0.0d || cellH <= 0.0d) {
                continue;
            }

            double score = Math.abs(Math.log((cellW / cellH) / targetAspect));
            if (cellW < minCellWidth) {
                score += ((minCellWidth - cellW) / minCellWidth) * 2.0d;
            }
            if (cellH < minCellHeight) {
                score += ((minCellHeight - cellH) / minCellHeight) * 2.0d;
            }
            if (score < bestScore) {
                bestScore = score;
                bestCols = cols;
                bestRows = rows;
            }
        }
        return new int[]{bestCols, bestRows};
    }

    /** Puts the windows back in their places on the screen. */
    public static void arrange(Context context) {
        BgWork.run(() -> relayout(context, 0));
    }

    /**
     * Runs work while holding the slot lock, so the popup process and the main process never pick the
     * same free slot. If the lock file cannot be opened, the work still runs under the in-process lock.
     */
    private static <T> T withSlotLock(Context context, Work<T> work) {
        return lockSlots(context, null, false, work);
    }

    /** As withSlotLock, but when another process holds the lock this round is skipped; the next tick tries again. */
    private static <T> T withSlotLockOrSkip(Context context, T skipped, Work<T> work) {
        return lockSlots(context, skipped, true, work);
    }

    private static <T> T lockSlots(Context context, T skipped, boolean skipWhenBusy, Work<T> work) {
        synchronized (SLOT_MONITOR) {
            RandomAccessFile raf = null;
            FileLock lock = null;
            boolean busy = false;
            try {
                raf = new RandomAccessFile(new File(context.getCacheDir(), "popup_slots.lock"), "rw");
                lock = FileLocks.tryAcquire(raf.getChannel());
                if (lock == null) {
                    busy = true;
                }
            } catch (Throwable th) {
                Log.e("Popups", "slot lock unavailable", th);
            }
            if (busy && skipWhenBusy) {
                Log.w("Popups", "slot lock busy; this round is skipped");
                if (raf != null) {
                    try {
                        raf.close();
                    } catch (IOException ignored) {
                    }
                }
                return skipped;
            }
            if (busy) {
                // Stop and close must still happen, so they run even when the lock is held elsewhere.
                Log.w("Popups", "slot lock busy; continuing without it");
            }
            try {
                return work.run();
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

    private static File pendingFile(Context context, int i) {
        return new File(context.getCacheDir(), "popup_pend" + i);
    }

    private static void setPending(Context context, int i, String str, long j) {
        try {
            File target = pendingFile(context, i);
            File tmp = new File(target.getPath() + ".tmp");
            Files.write(tmp.toPath(), (str + "\n" + j).getBytes("UTF-8"), new OpenOption[0]);
            // Replaced in one step, so a reader never sees a half-written pending file.
            Files.move(tmp.toPath(), target.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } catch (Throwable th) {
            Log.w("Popups", "pending state not saved", th);
        }
    }

    private static void clearPending(Context context, int i) {
        try {
            pendingFile(context, i).delete();
        } catch (Throwable th) {
        }
    }

    private static String pendingOwner(Context context, int i) {
        try {
            File pendingFile = pendingFile(context, i);
            if (!pendingFile.exists()) {
                return null;
            }
            String[] split = new String(Files.readAllBytes(pendingFile.toPath()), "UTF-8").split("\n");
            if (split.length < 2) {
                return null;
            }
            if (System.currentTimeMillis() - Long.parseLong(split[1].trim()) < PENDING_MS) {
                return split[0];
            }
            return null;
        } catch (Throwable th) {
            return null;
        }
    }

    private static File holdFile(Context context, int i) {
        return new File(context.getCacheDir(), "popup_hold" + i);
    }

    private static void setHold(Context context, int i, String str, String str2) {
        try {
            Path path = holdFile(context, i).toPath();
            StringBuilder append = new StringBuilder().append(str).append("\n");
            if (str2 == null) {
                str2 = "";
            }
            Files.write(path, append.append(str2).toString().getBytes("UTF-8"), new OpenOption[0]);
        } catch (Throwable th) {
        }
    }

    private static void clearHold(Context context, int i) {
        try {
            holdFile(context, i).delete();
        } catch (Throwable th) {
        }
    }

    private static String[] holdInfo(Context context, int i) {
        String[] strArr = null;
        try {
            File holdFile = holdFile(context, i);
            if (!holdFile.exists()) {
                return null;
            }
            String[] split = new String(Files.readAllBytes(holdFile.toPath()), "UTF-8").split("\n", -1);
            if (split.length < 1 || split[0].isEmpty()) {
                return null;
            }
            String[] strArr2 = new String[2];
            strArr2[0] = split[0];
            strArr2[1] = split.length > 1 ? split[1] : "";
            strArr = strArr2;
            return strArr;
        } catch (Throwable th) {
            return strArr;
        }
    }

    private static void reveal(Context context, int i) {
        String[] holdInfo = holdInfo(context, i);
        clearHold(context, i);
        if (holdInfo != null) {
            Intent intent = new Intent(context, cls(i));
            intent.putExtra("id", holdInfo[0]);
            if (!holdInfo[1].isEmpty()) {
                intent.putExtra("run", holdInfo[1]);
            }
            start(context.getApplicationContext(), intent);
        }
    }

    /**
     * Opens the next waiting items when a window closes (slot {@code i}) or when a run starts (i = 0).
     * Also announces runs that have just finished.
     */
    static void pump(Context context, final int i) {
        withSlotLockOrSkip(context, null, () -> {
            pumpLocked(context, i);
            return null;
        });
        ensurePanel(context);
    }

    /** The floating windows that are open now, as {account id, account name}. */
    static List<String[]> openWindows(Context context) {
        List<String[]> out = new ArrayList<>();
        boolean[] running = running(context);
        for (int s = 1; s <= SLOTS; s++) {
            String owner = running[s] ? ownerOf(context, s) : null;
            if (owner != null) {
                Account a = AccountStore.get(context).find(owner);
                out.add(new String[]{owner, a == null || a.name == null ? owner : a.name});
            }
        }
        return out;
    }

            /** Shows the control panel while any floating window is open. */
    /** The links that have windows open or pages waiting: what the floating button closes and later reopens. */
    static Set<String> activeLinks(Context context) {
        Set<String> out = new HashSet<>(busyLinks(context));
        for (RunStore.Run run : RunStore.all(context)) {
            if (run.waiting() > 0) {
                out.add(run.linkId);
            }
        }
        return out;
    }

    private static final long LAUNCH_GUARD_MS = 20000L;

    private static String launchKey(String account, String link) {
        return account + "|" + link;
    }

    /** True when this account and link were started within the last few seconds. */
    static boolean launchedRecently(Context context, String account, String link) {
        long at = context.getSharedPreferences("launch_guard", 0).getLong(launchKey(account, link), 0L);
        return at > 0 && System.currentTimeMillis() - at < LAUNCH_GUARD_MS;
    }

    static void markLaunch(Context context, String account, String link) {
        context.getSharedPreferences("launch_guard", 0).edit()
                .putLong(launchKey(account, link), System.currentTimeMillis()).apply();
    }

    static void ensurePanel(Context context) {
        try {
            if (!openWindows(context).isEmpty() || WindowToggle.paused(context)) {
                context.startService(new Intent(context, FloatPanelService.class));
            }
        } catch (Throwable ignored) {
        }
    }

    private static void pumpLocked(Context context, int i) {
        try {
            boolean[] running = running(context);
            if (i > 0) {
                running[i] = false;
                clearHold(context, i);
                // The closed window's account must not stay "busy" for 30 seconds: that blocked its whole link.
                clearPending(context, i);
            }
            int i2 = 0;
            int i3 = 0;
            for (int i4 = 1; i4 <= SLOTS; i4++) {
                if (running[i4]) {
                    if (holdInfo(context, i4) != null) {
                        i2++;
                    } else {
                        i3++;
                    }
                }
            }
            int maxFloats = maxFloats(context);
            Set<String> heldLinks = Prefs.heldLinks(context);
            for (int i5 = 1; i5 <= SLOTS && i3 < maxFloats && i2 > 0; i5++) {
                String[] hold = running[i5] ? holdInfo(context, i5) : null;
                String holdLink = hold == null ? null : linkOf(context, hold[0]);
                if (hold != null && holdLink != null && heldLinks.contains(holdLink)) {
                    continue; // preloaded window of a stopped link: stays hidden until Restart
                }
                if (running[i5] && hold != null) {
                    reveal(context, i5);
                    i3++;
                    i2--;
                }
            }
            int max = Math.max(0, maxFloats - i3);
            // Live windows only: no hidden preloaded windows run in the background.
            int min = Math.min(Math.max(0, 0 - i2) + max, SLOTS - (i3 + i2));
            CrashLog.trace(context, "pump: floating=" + i3 + " preloaded=" + i2 + " limit=" + maxFloats + " free=" + min);
            if (min > 0 && memoryLow(context)) {
                // Short of memory: open nothing now (the phone would freeze), and look again in a few seconds.
                min = 0;
                final Context app = context.getApplicationContext();
                HANDLER.postDelayed(() -> BgWork.run(() -> pump(app, 0)), 3000L);
            }
            if (min > 0) {
                HashMap<String, Account> hashMap = new HashMap<>();
                for (Account account : AccountStore.get(context).all()) {
                    if (account.plat() == Platform.FACEBOOK && account.isPage() && account.signedIn()) {
                        hashMap.put(account.id, account);
                    }
                }
                // An empty account list may mean the accounts could not be read: do not treat the queue as "not signed in".
                // A window that finished a page takes the next page of its own link only.
                String slotLink = i > 0 ? Prefs.slotLink(context, i) : null;
                List<String[]> claim = RunStore.claim(context, min, hashMap.keySet(), !hashMap.isEmpty(), slotLink);
                if (claim.isEmpty() && slotLink != null) {
                    // The link has no page left to open: the window may take another link's page.
                    claim = RunStore.claim(context, min, hashMap.keySet(), !hashMap.isEmpty(), null);
                }
                CrashLog.trace(context, "claim: signed-in pages=" + hashMap.size() + " items=" + claim.size());
                if (claim.isEmpty() && RunStore.activeRuns(context) > 0) {
                    // Pages are left but none could open: the reasons are written down so the queue can be followed.
                    CrashLog.trace(context, "queue: pages left, none opened: free=" + min + " held=" + Prefs.heldLinks(context).size()
                            + " focus=" + (Prefs.focusLink(context) != null) + " busyAccounts=" + busyAccounts(context).size()
                            + " busyLinks=" + busyLinks(context).size() + " gate=" + Prefs.gateActive(context));
                }
                if (!claim.isEmpty()) {
                    BatchGate.expect(context, claim.get(0)[0], claim.size());
                    forceFree = i;
                    try {
                        int i6 = 0;
                        int i7 = 0;
                        for (String[] strArr : claim) {
                            ArrayList<Account> arrayList = new ArrayList<>();
                            arrayList.add(hashMap.get(strArr[2]));
                            boolean z = i6 >= max;
                            int i8 = !z ? i6 + 1 : i6;
                            int got = openLocked(context, arrayList, strArr[1], i7, strArr[0], z)[0];
                            if (got == 0) {
                                CrashLog.trace(context, "not opened: item returned to queue");
                                // No window could be opened: put the item back so a later pump retries it.
                                RunStore.unclaim(context, strArr[0], strArr[2]);
                            }
                            i7 += got;
                            i6 = i8;
                        }
                    } finally {
                        forceFree = 0;
                    }
                }
            }
            relayout(context, i);
        } catch (Throwable th) {
            Log.e("Popups", "pump failed", th);
        } finally {
            forceFree = 0;
        }
        notifyFinished(context, i);
    }

    /**
     * Sends each live window its place in the grid, so the windows share the screen side by side.
     * The grid is sized to the windows actually open right now, not to the concurrency limit: two
     * links running fill the screen as two large windows, not as two of a grid built for five.
     */
    private static void relayout(Context context, int closingSlot) {
        relayout(context, closingSlot, false);
    }

    /** Compact mode lays the windows out as if there were at least two, so a lone window is a small card. */
    static int[] layoutFor(Context context, int n) {
        return grid(context, Prefs.compact(context) ? Math.max(2, n) : n);
    }

    /** Turns compact mode on or off from the floating panel and moves every open window to its place. */
    static void shrinkAll(Context context, boolean on) {
        Prefs.setCompact(context, on);
        relayout(context, 0, true);
    }

    private static void relayout(Context context, int closingSlot, boolean reset) {
        try {
            boolean[] busy = running(context);
            if (closingSlot > 0) {
                busy[closingSlot] = false;
            }
            Placement place = placeWindows(context, busy);
            int[] g = layoutFor(context, place.span);
            Set<Integer> live = liveSlots(context);
            for (int s = 1; s <= SLOTS; s++) {
                if (!busy[s] || !live.contains(s)) {
                    continue;
                }
                Intent it = new Intent(context, cls(s));
                it.putExtra("relayout", true);
                it.putExtra("cols", g[0]);
                it.putExtra("rows", g[1]);
                it.putExtra("cell", place.cell[s]);
                it.putExtra("num", place.num[s]);
                it.putExtra("reset", reset);
                int[] area = areaPx(context);
                it.putExtra("ax", area[0]);
                it.putExtra("ay", area[1]);
                it.putExtra("aw", area[2]);
                it.putExtra("ah", area[3]);
                start(context, it);
            }
        } catch (Throwable th) {
            Log.e("Popups", "relayout failed", th);
        }
    }

    /** Where each open window sits: its fixed grid cell, its order number, and how many cells the grid spans. */
    static final class Placement {
        final int[] cell = new int[SLOTS + 1];
        final int[] num = new int[SLOTS + 1];
        int span = 1;
    }

    /**
     * Each link keeps one fixed cell for as long as it has a window open or pages still to open, so a window
     * never moves, and its number never changes, because another window closed. A new link takes the lowest
     * free cell. The number shown is the link's order number (AF-12 shows 12). The grid spans up to the
     * highest cell in use, so the cells of the windows that stay never shift.
     */
    static Placement placeWindows(Context context, boolean[] busy) {
        Placement out = new Placement();
        String[] keys = new String[SLOTS + 1];
        Map<String, Integer> perLink = new HashMap<>();
        List<String> live = new ArrayList<>();
        for (int s = 1; s <= SLOTS; s++) {
            if (!busy[s]) {
                continue;
            }
            String link = Prefs.slotLink(context, s);
            if (link == null) {
                String owner = ownerOf(context, s);
                link = owner == null ? null : linkOf(context, owner);
            }
            String key;
            if (link == null) {
                key = "slot#" + s;
            } else {
                // A link with several windows at once: the first keeps the link's own cell, the others their slot's.
                int seen = perLink.containsKey(link) ? perLink.get(link) : 0;
                perLink.put(link, seen + 1);
                key = seen == 0 ? link : link + "#" + s;
            }
            keys[s] = key;
            live.add(key);
            out.num[s] = OrderHistory.numberFor(context, link);
        }
        Set<String> reserved = new HashSet<>();
        for (String key : FloatState.cellKeys(context)) {
            if (!key.contains("#") && RunStore.linkHasPages(context, key)) {
                reserved.add(key);
            }
        }
        Map<String, Integer> cells = FloatState.syncCells(context, live, reserved);
        int rank = 0;
        int highest = 0;
        for (int s = 1; s <= SLOTS; s++) {
            if (!busy[s]) {
                continue;
            }
            int cell = cells != null && cells.containsKey(keys[s]) ? cells.get(keys[s]) : rank;
            out.cell[s] = cell;
            if (out.num[s] <= 0) {
                out.num[s] = cell + 1;
            }
            highest = Math.max(highest, cell + 1);
            rank++;
        }
        // Cell ids are retained for link continuity, but old/reserved links can leave holes.
        // Those holes must not make two live windows use a grid sized for ten or more cells.
        if (highest > rank) {
            final int[] previous = out.cell.clone();
            List<Integer> activeSlots = new ArrayList<>();
            for (int s = 1; s <= SLOTS; s++) {
                if (busy[s]) {
                    activeSlots.add(s);
                }
            }
            java.util.Collections.sort(activeSlots,
                    (a, b) -> Integer.compare(previous[a], previous[b]));
            for (int i = 0; i < activeSlots.size(); i++) {
                out.cell[activeSlots.get(i)] = i;
            }
            highest = rank;
        }
        out.span = Math.max(1, highest);
        return out;
    }

    /** Slots whose service is actually running (not only queued to start). */
    private static Set<Integer> liveSlots(Context context) {
        Set<Integer> out = new HashSet<>();
        try {
            for (ActivityManager.RunningServiceInfo info : ((ActivityManager) context.getSystemService("activity")).getRunningServices(100)) {
                for (int s = 1; s <= SLOTS; s++) {
                    if (info.service.getClassName().equals(cls(s).getName())) {
                        out.add(s);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** Sends the "run complete" notice for each run that has nothing left and no open window. */
    private static void notifyFinished(Context context, int closingSlot) {
        try {
            boolean[] running = running(context);
            Set<String> floating = new HashSet<>();
            for (int s = 1; s <= SLOTS; s++) {
                if (s != closingSlot && running[s]) {
                    String owner = ownerOf(context, s);
                    if (owner != null) {
                        floating.add(owner);
                    }
                }
            }
            for (RunStore.Finished done : RunStore.markFinished(context, floating)) {
                Notifier.runDone(context, done.title, done.opened, done.failed);
                // The WhatsApp message is never sent on its own: the user sends it themselves from the
                // WhatsApp button in History, once the order's final count is in (OrderHistory.markFinished).
                OrderHistory.markFinished(context, done.linkId, done.opened, done.failed);
            }
        } catch (Throwable th) {
            Log.e("Popups", "run completion check failed", th);
        }
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static int[] startRun(Context context, String str, String str2, String str3, String str4, List<Account> list) {
        return startRun(context, str, str2, str3, str4, list, Prefs.floatMax(context));
    }

    /** As the other startRun(), with atOnce: how many windows of this one link run side by side. */
    public static int[] startRun(Context context, final String str, final String str2, String str3, final String str4, List<Account> list, final int atOnce) {
        return startRun(context, str, str2, str3, str4, list, atOnce, null);
    }

    /** As the other startRun(), in a batch: the links started together open page by page, all of them on the same page first. */
    public static int[] startRun(Context context, final String str, final String str2, String str3, final String str4, List<Account> list, final int atOnce, final String batch) {
        // A new run replaces the old one for this link: keep what the old run already opened.
        for (RunStore.Run old : RunStore.all(context)) {
            if (str.equals(old.linkId)) {
                OpenedStore.add(context, str, old.opened);
            }
        }
        // Every unfinished page of this link gets a fresh start: earlier skips and failed tries do not hold it back.
        Prefs.clearAside(context, str);
        Prefs.clearTries(context, str);
        final ArrayList<String> ids = new ArrayList<>();
        int skipped = 0;
        for (Account account : list) {
            if (account.plat() == Platform.FACEBOOK) {
                if (account.signedIn()) {
                    ids.add(account.id);
                } else {
                    skipped++;
                }
            }
        }
        final int notSignedIn = skipped;
        final Context app = context.getApplicationContext();
        final String safe = str3 == null ? null : Links.safe(str3);
        if (!ids.isEmpty()) {
            // The run file lock and fsync happen off the UI thread; the counts below are known now.
            BgWork.run(() -> {
                if (batch == null) {
                    // A new link starts on its own: the still-pending pages of other links (not open right
                    // now) are dropped so they are never claimed into this link's windows. The runs stay in
                    // History with whatever they already opened; Restart can still queue the rest by hand.
                    Set<String> busyNow = busyLinks(app);
                    for (RunStore.Run old : RunStore.all(app)) {
                        if (!str.equals(old.linkId) && old.waiting() > 0 && !busyNow.contains(old.linkId)) {
                            RunStore.dropPending(app, old.linkId);
                        }
                    }
                }
                RunStore.start(app, str, str2, safe, str4, ids, notSignedIn, atOnce, batch);
                pump(app, 0);
            });
            startTicker(app);
        }
        return new int[]{ids.size(), notSignedIn};
    }

    private static Context tickApp;
    private static final long TICK_MS = 4000L;
    /** Every couple of seconds, while pages are left, the queue is checked again: a window that closes never leaves it stuck. */
    private static final Runnable TICK = new Runnable() {
        @Override
        public void run() {
            Context c = tickApp;
            if (c == null) {
                return;
            }
            try {
                if (RunStore.activeRuns(c) > 0) {
                    BgWork.run(() -> pump(c, 0));
                    HANDLER.postDelayed(this, TICK_MS);
                }
            } catch (Throwable ignored) {
                // the next start of a run starts the check again
            }
        }
    };

    static void startTicker(Context context) {
        tickApp = context.getApplicationContext();
        HANDLER.removeCallbacks(TICK);
        HANDLER.postDelayed(TICK, TICK_MS);
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static Set<String> floatingOwners(Context context) {
        String ownerOf;
        HashSet<String> hashSet = new HashSet<>();
        boolean[] running = running(context);
        for (int i = 1; i <= SLOTS; i++) {
            if (running[i] && (ownerOf = ownerOf(context, i)) != null) {
                hashSet.add(ownerOf);
            }
        }
        return hashSet;
    }

    public static boolean supported() {
        return true;
    }

    public static boolean canDraw(Context context) {
        return Settings.canDrawOverlays(context);
    }

    public static void askPermission(Context context) {
        Perms.askOverlay(context);
    }

    private static Class<?> cls(int i) {
        switch (i) {
            case 1:
                return PopupService1.class;
            case 2:
                return PopupService2.class;
            case 3:
                return PopupService3.class;
            case 4:
                return PopupService4.class;
            case 5:
                return PopupService5.class;
            case 6:
                return PopupService6.class;
            case 7:
                return PopupService7.class;
            case 8:
                return PopupService8.class;
            case 9:
                return PopupService9.class;
            case 10:
                return PopupService10.class;
            case 11:
                return PopupService11.class;
            case 12:
                return PopupService12.class;
            case 13:
                return PopupService13.class;
            case 14:
                return PopupService14.class;
            case 15:
                return PopupService15.class;
            case 16:
                return PopupService16.class;
            case 17:
                return PopupService17.class;
            case 18:
                return PopupService18.class;
            case 19:
                return PopupService19.class;
            default:
                return PopupService20.class;
        }
    }

    public static File slotFile(Context context, int i) {
        return new File(context.getCacheDir(), "popup_slot" + i);
    }

    /** Accounts that are signed in a window that is open right now. One account is never opened twice at once. */
    static Set<String> busyAccounts(Context context) {
        Set<String> out = new HashSet<>();
        boolean[] running = running(context);
        for (int s = 1; s <= SLOTS; s++) {
            String owner = running[s] ? ownerOf(context, s) : null;
            if (owner != null) {
                out.add(owner);
            }
            // A window just queued to start is not running yet, but its account is already taken.
            String pending = recentPendingOwner(context, s);
            if (pending != null) {
                out.add(pending);
            }
        }
        return out;
    }

    /** Links that already have a window open or queued. A link gets one window at a time. */
    static Set<String> busyLinks(Context context) {
        Set<String> out = new HashSet<>();
        for (String owner : busyAccounts(context)) {
            String link = linkOf(context, owner);
            if (link != null) {
                out.add(link);
            }
        }
        return out;
    }

    private static String recentPendingOwner(Context context, int i) {
        try {
            File f = pendingFile(context, i);
            if (!f.exists()) {
                return null;
            }
            String[] parts = new String(Files.readAllBytes(f.toPath()), "UTF-8").split("\n");
            if (parts.length < 2) {
                return null;
            }
            long at = Long.parseLong(parts[1].trim());
            return System.currentTimeMillis() - at < 30000L ? parts[0] : null;
        } catch (Throwable th) {
            return null;
        }
    }

    private static boolean[] running(Context context) {
        boolean[] zArr = new boolean[SLOTS + 1];
        try {
            Iterator<ActivityManager.RunningServiceInfo> it = ((ActivityManager) context.getSystemService("activity")).getRunningServices(100).iterator();
            while (it.hasNext()) {
                String className = it.next().service.getClassName();
                for (int i = 1; i <= SLOTS; i++) {
                    if (className.equals(cls(i).getName())) {
                        zArr[i] = true;
                    }
                }
            }
        } catch (Throwable th) {
        }
        for (int i2 = 1; i2 <= SLOTS; i2++) {
            if (pendingOwner(context, i2) != null) {
                zArr[i2] = true;
            }
        }
        int i3 = forceFree;
        if (i3 > 0) {
            zArr[i3] = false;
        }
        return zArr;
    }

    private static String ownerOf(Context context, int i) {
        String pendingOwner = pendingOwner(context, i);
        if (pendingOwner != null) {
            return pendingOwner;
        }
        File slotFile = slotFile(context, i);
        if (!slotFile.exists()) {
            return null;
        }
        try {
            // The slot file is always replaced by rename, so a read sees the old or the new owner, never a partial one.
            String owner = new String(Files.readAllBytes(slotFile.toPath()), "UTF-8").trim();
            return owner.isEmpty() ? null : owner;
        } catch (Exception e) {
            return null;
        }
    }

    public static int slotOf(Context context, String str) {
        if (str == null) {
            return 0;
        }
        boolean[] running = running(context);
        for (int i = 1; i <= SLOTS; i++) {
            if (running[i] && str.equals(ownerOf(context, i))) {
                return i;
            }
        }
        return 0;
    }

    public static int[] openAll(Context context, List<Account> list) {
        return openAll(context, list, null);
    }

    public static int[] openAll(Context context, List<Account> list, String str) {
        return openInternal(context, list, str, 0);
    }

    /** Opens the next waiting account, once no window is holding the line. */
    static void advance(Context context, int leavingSlot) {
        if (Prefs.gateActive(context)) {
            return;
        }
        // The queue must respect "Open at once" too: a window that is closing gives up its place, nothing more.
        int live = 0;
        boolean[] running = running(context);
        for (int s = 1; s <= SLOTS; s++) {
            if (running[s] && s != leavingSlot) {
                live++;
            }
        }
        if (live >= maxFloats(context)) {
            CrashLog.trace(context, "queue: waits, window limit reached (" + live + " open)");
            return;
        }
        String ids = Prefs.queueIds(context);
        if (ids == null || ids.isEmpty()) {
            return;
        }
        String[] parts = ids.split(",");
        String first = parts[0];
        java.util.List<String> rest = new ArrayList<>();
        for (int i = 1; i < parts.length; i++) {
            if (!parts[i].isEmpty()) {
                rest.add(parts[i]);
            }
        }
        Prefs.setQueueIds(context, android.text.TextUtils.join(",", rest));
        Account account = null;
        for (Account a : AccountStore.get(context).all()) {
            if (first.equals(a.id)) {
                account = a;
                break;
            }
        }
        if (account != null) {
            openInternal(context, java.util.Collections.singletonList(account), Prefs.queueUrl(context), 0, Prefs.queueRun(context), Prefs.queueHold(context));
        } else {
            advance(context, leavingSlot);
        }
    }

    private static int[] openInternal(Context context, List<Account> list, String str, int i) {
        return openInternal(context, list, str, i, null);
    }

    private static int[] openInternal(Context context, List<Account> list, String str, int i, String str2) {
        return openInternal(context, list, str, i, str2, false);
    }

    private static int[] openInternal(final Context context, final List<Account> list, final String str, final int i, final String str2, final boolean z) {
        return withSlotLockOrSkip(context, new int[3], () -> openLocked(context, list, str, i, str2, z));
    }

    /**
     * Returns {opened, not signed in, no free slot or failed to start}. Must run under the slot lock.
     */
    private static int[] openLocked(Context context, List<Account> list, String str, int i, String str2, boolean z) {
        Prefs.setPanelClosed(context, false);
        final Context applicationContext = context.getApplicationContext();
        String safe = str == null ? null : Links.safe(str);
        int opened = 0;
        int notSignedIn = 0;
        int failed = 0;
        int stagger = i;
        boolean[] running = running(context);
        // A line left held by a window that is no longer running is released, so opening never stays stuck.
        String holder = Prefs.gateOwner(context);
        if (holder != null && Prefs.gateActive(context)) {
            boolean alive = false;
            for (int s = 1; s <= SLOTS; s++) {
                if (running[s] && holder.equals(ownerOf(context, s))) {
                    alive = true;
                }
            }
            if (!alive) {
                Prefs.clearGate(context, holder);
            }
        }
        // A page whose window has already been closed for this link is finished: it is not opened again.
        RunStore.Run runRecord = str2 == null ? null : RunStore.find(context, str2);
        Set<String> finished = runRecord == null || runRecord.linkId == null
                ? new HashSet<String>() : OpenedStore.finishedFor(context, runRecord.linkId);
        boolean[] zArr = new boolean[SLOTS + 1];
        java.util.List<String> waiting = new ArrayList<>();
        boolean launchedNow = false;
        boolean gapWait = false;
        AccountStore accountStore = AccountStore.get(context);
        List<Account> currentAccounts = accountStore.all();
        for (Account next : list) {
            Account refreshed = AccountStore.byId(currentAccounts, next.id);
            if (refreshed == null) {
                CrashLog.trace(context, "skip: account or page was removed");
                continue;
            }
            next = refreshed;
            if (next.plat() != Platform.FACEBOOK) {
                continue;
            }
            if (!next.signedIn()) {
                notSignedIn++;
                accountStore.markLoginRequired(next.id);
                currentAccounts = accountStore.all();
                CrashLog.trace(context, "skip: account not signed in; its account family moved to Repair");
                continue;
            }
            if (next.flagged || AccountStore.lockedOut(currentAccounts, next)
                    || MainActivity.pageUnderDisabled(currentAccounts, next)) {
                CrashLog.trace(context, "skip: page or owning account is in Repair");
                continue;
            }
            if (finished.contains(next.id)) {
                CrashLog.trace(context, "skip: page already finished for this link");
                continue;
            }
            if (launchedNow || Prefs.gateActive(context)) {
                CrashLog.trace(context, "wait: previous window still in progress");
                // Waits its turn: opened as soon as the start gap ends.
                waiting.add(next.id);
                gapWait = true;
                continue;
            }
            // The same account and link must not start twice: a start that went out a moment ago counts.
            if (str2 != null && launchedRecently(context, next.id, str2)) {
                CrashLog.trace(context, "skip: this account and link are already starting");
                continue;
            }
            int slot = 0;
            for (int s = 1; s <= SLOTS && slot == 0; s++) {
                // The same account may have one window per link: a window for another link is not reused.
                if (running[s] && !zArr[s] && next.id.equals(ownerOf(context, s))
                        && (str2 == null || str2.equals(Prefs.slotLink(context, s)))) {
                    slot = s;
                }
            }
            // A window already running for this account is reused rather than started again.
            boolean reused = slot != 0;
            if (reused) {
                // The account already has a window: it is not given another page inside that window.
                CrashLog.trace(context, "skip: account already in a window");
                continue;
            }
            for (int s = 1; s <= SLOTS && slot == 0; s++) {
                if (!running[s] && !zArr[s]) {
                    slot = s;
                }
            }
            if (slot == 0) {
                CrashLog.trace(context, "no free window slot");
                failed++;
                continue;
            }
            zArr[slot] = true;
            if (str2 != null) {
                markLaunch(context, next.id, str2);
            }
            final long delay = stagger * FollowSpeed.stagger(Prefs.followMode(context));
            setPending(context, slot, next.id, System.currentTimeMillis() + delay);
            if (str2 != null) {
                // A window that starts a different link is a new window: it is not minimised any more.
                if (!str2.equals(Prefs.slotLink(context, slot))) {
                    PopupService.setMinimizedFor(context, slot, false);
                }
                Prefs.setAccountLink(context, next.id, str2);
                Prefs.setSlotLink(context, slot, str2);
            }
            final Intent intent = new Intent(context, cls(slot));
            if (!reused) {
                // Place the new window in the grid: after the windows already running. A relayout()
                // follows right after this batch and fits the grid to the final count; this is only
                // the window's first frame, sized close enough that nothing visibly jumps.
                boolean[] occupied = new boolean[SLOTS + 1];
                for (int s = 1; s <= SLOTS; s++) {
                    occupied[s] = running[s] || zArr[s];
                }
                Placement place = placeWindows(context, occupied);
                int[] g = layoutFor(context, place.span);
                intent.putExtra("cols", g[0]);
                intent.putExtra("rows", g[1]);
                intent.putExtra("cell", Math.min(place.cell[slot], g[0] * g[1] - 1));
                intent.putExtra("num", place.num[slot]);
                int[] area = areaPx(context);
                intent.putExtra("ax", area[0]);
                intent.putExtra("ay", area[1]);
                intent.putExtra("aw", area[2]);
                intent.putExtra("ah", area[3]);
                intent.putExtra("compact", Prefs.compact(context));
            }
            intent.putExtra("id", next.id);
            intent.putExtra("name", next.name);
            intent.putExtra("cookies", next.cookies);
            intent.putExtra("desktop", next.desktop);
            if (str2 != null) {
                intent.putExtra("run", str2);
            }
            intent.putExtra("unfollow", RunStore.isUnfollow(runRecord));
            if (safe != null) {
                intent.putExtra("url", safe);
            }
            if (z) {
                intent.putExtra("hold", true);
                // A reused window is already visible or already held: only a new window takes a new hold mark.
                if (!reused) {
                    setHold(context, slot, next.id, str2);
                }
            } else {
                clearHold(context, slot);
            }
            final String runId = str2;
            final String accountId = next.id;
            final int slotNo = slot;
            boolean started;
            if (delay == 0) {
                started = start(applicationContext, intent);
            } else {
                // The start is delayed for the stagger; a failure then is handled on the background thread.
                started = true;
                final boolean recordHistory = str2 != null && safe != null;
                final String historyLink = str2;
                final String historyName = next.name;
                HANDLER.postDelayed(() -> {
                    // Stop or Close all clears this window's pending mark: a window stopped during the stagger must not open.
                    if (!accountId.equals(pendingOwner(applicationContext, slotNo))) {
                        return;
                    }
                    if (start(applicationContext, intent)) {
                        // History and the account's last-used time are recorded only once the window really opened.
                        BgWork.run(() -> {
                            AccountStore.get(applicationContext).touch(accountId);
                            if (recordHistory) {
                                LinkHistory.record(applicationContext, historyLink, accountId, historyName, System.currentTimeMillis());
                            }
                        });
                    } else {
                        BgWork.run(() -> startFailed(applicationContext, slotNo, runId, accountId));
                    }
                }, delay);
            }
            if (!started) {
                CrashLog.trace(context, "window start refused by system");
                startFailed(context, slot, str2, next.id);
                failed++;
                continue;
            }
            CrashLog.trace(context, "opened: slot " + slot + " (" + (delay == 0 ? "now" : "staggered") + ")");
            if (delay == 0) {
                AccountStore.get(context).touch(next.id);
                if (str2 != null && safe != null) {
                    LinkHistory.record(context, str2, next.id, next.name, System.currentTimeMillis());
                }
            }
            launchedNow = true;
            // The line is held only briefly, so the next window starts in turn. Windows run side by side;
            // a window that is stuck on a page never blocks the others.
            Prefs.setGate(context, next.id, System.currentTimeMillis() + FollowSpeed.stagger(Prefs.followMode(context)) * 2);
            CrashLog.trace(context, "opened: slot " + slot + " account " + next.id + " url " + safe);
            stagger++;
            opened++;
        }
        if (gapWait) {
            // Nothing else would wake the queue when the start gap ends, so it is checked again then.
            final Context wake = applicationContext;
            HANDLER.postDelayed(() -> BgWork.run(() -> pump(wake, 0)), FollowSpeed.stagger(Prefs.followMode(wake)) * 2 + 100);
        }
        if (!waiting.isEmpty()) {
            java.util.LinkedHashSet<String> all = new java.util.LinkedHashSet<>();
            String old = Prefs.queueIds(context);
            if (old != null && !old.isEmpty()) {
                all.addAll(java.util.Arrays.asList(old.split(",")));
            }
            all.addAll(waiting);
            Prefs.setQueue(context, android.text.TextUtils.join(",", all), str, str2, z);
        }
        return new int[]{opened, notSignedIn, failed};
    }

    /** Clears what was set up for a window that did not start, and puts its item back in the queue. */
    private static void startFailed(Context context, int slot, String runId, String accountId) {
        clearPending(context, slot);
        clearHold(context, slot);
        if (runId != null) {
            RunStore.unclaim(context, runId, accountId);
        }
    }

    /** Starts a popup service. Returns false when the system refused the start. */
    public static boolean start(Context context, Intent intent) {
        try {
            return context.startService(intent) != null;
        } catch (Exception e) {
            Log.e("Popups", "start refused", e);
            return false;
        }
    }

    /** Closes every floating account window and clears queued opens. Used when the app lock engages. */
    public static void closeAll(Context context) {
        for (int i = 1; i <= SLOTS; i++) {
            try {
                clearPending(context, i);
                context.stopService(new Intent(context, cls(i)));
            } catch (Throwable ignored) {
            }
        }
    }

    /** The Work Place link a floating window belongs to, or null when it is not part of a run. */
    public static String linkOf(Context context, String accountId) {
        if (accountId == null) {
            return null;
        }
        // The account's window was opened for this link: that link owns the window, even when another link has the same account.
        String recorded = Prefs.accountLink(context, accountId);
        if (recorded != null) {
            RunStore.Run run = RunStore.find(context, recorded);
            if (run != null && run.ids.contains(accountId)) {
                return recorded;
            }
        }
        for (RunStore.Run run : RunStore.all(context)) {
            if (run.ids.contains(accountId)) {
                return run.linkId;
            }
        }
        return null;
    }

    /**
     * Stops one link. Its link is held first, so nothing it owns can open again while the windows close.
     * Every window of the link (shown or preloaded) closes, and its pages go back to waiting.
     */
    public static void stopLink(final Context context, final String linkId) {
        // Under the same lock as pump(): a pump that is just claiming a page cannot open a window after the sweep.
        withSlotLock(context, () -> {
            stopLinkLocked(context, linkId);
            return null;
        });
    }

    /**
     * Stops everything floating: every link is held (nothing new opens) and every open or preloaded window closes.
     * Pages already opened are remembered, so Restart on a link continues with the rest.
     */
    public static void stopAll(final Context context) {
        withSlotLock(context, () -> {
            Set<String> links = new HashSet<>();
            for (RunStore.Run run : RunStore.all(context)) {
                links.add(run.linkId);
            }
            for (int i = 1; i <= SLOTS; i++) {
                String owner = ownerOf(context, i);
                String[] hold = holdInfo(context, i);
                String link = linkOf(context, owner != null ? owner : hold == null ? null : hold[0]);
                if (link != null) {
                    links.add(link);
                }
            }
            for (String link : links) {
                stopLinkLocked(context, link);
            }
            // Windows that belong to no run, and anything left over.
            for (int i = 1; i <= SLOTS; i++) {
                clearHold(context, i);
            }
            closeAll(context);
            return null;
        });
    }

    private static void stopLinkLocked(Context context, String linkId) {
        Prefs.setLinkHeld(context, linkId, true);
        Set<String> stopped = Prefs.stoppedIds(context, linkId);
        Set<String> linkIds = new HashSet<>();
        for (RunStore.Run run : RunStore.all(context)) {
            if (linkId.equals(run.linkId)) {
                linkIds.addAll(run.ids);
            }
        }
        // Sweep every slot, not only the running ones: hidden preloaded windows of this link are closed too.
        for (int i = 1; i <= SLOTS; i++) {
            String owner = ownerOf(context, i);
            String[] hold = holdInfo(context, i);
            String heldId = hold == null ? null : hold[0];
            String accountId = owner != null && linkIds.contains(owner) ? owner
                    : heldId != null && linkIds.contains(heldId) ? heldId : null;
            // A window still showing this link is closed even if the run list no longer names it.
            if (accountId == null && owner != null && linkId.equals(linkOf(context, owner))) {
                accountId = owner;
            }
            if (accountId == null && heldId != null && linkId.equals(linkOf(context, heldId))) {
                accountId = heldId;
            }
            if (accountId == null) {
                continue;
            }
            clearPending(context, i);
            clearHold(context, i);
            context.stopService(new Intent(context, cls(i)));
            stopped.add(accountId);
        }
        Prefs.setStoppedIds(context, linkId, stopped);
        // Remember what was opened, then drop the pages still waiting: a restart opens only the rest.
        for (RunStore.Run run : RunStore.all(context)) {
            if (linkId.equals(run.linkId)) {
                OpenedStore.add(context, linkId, run.opened);
            }
        }
        RunStore.stopWaiting(context, linkId);
    }

    /**
     * Restarts one link. onlyStopped = true opens just the windows that were stopped;
     * false also opens the remaining pages still waiting on the server.
     */
    public static void restartLink(Context context, String linkId, boolean onlyStopped) {
        Set<String> stopped = Prefs.stoppedIds(context, linkId);
        Prefs.setStoppedIds(context, linkId, new HashSet<String>());
        // A restart gives the unfinished pages of the link a fresh start, as a new Start does.
        Prefs.clearAside(context, linkId);
        Prefs.clearTries(context, linkId);
        if (onlyStopped) {
            Prefs.setFocus(context, linkId, stopped);
            Prefs.addResumeIds(context, stopped);
        } else {
            Prefs.clearFocus(context);
        }
        Prefs.setLinkHeld(context, linkId, false);
        pump(context, 0);
    }

    public static void close(Context context, String str) {
        int slotOf = slotOf(context, str);
        if (slotOf != 0) {
            CrashLog.trace(context, "close requested by app: slot " + slotOf);
            clearPending(context, slotOf);
            context.stopService(new Intent(context, cls(slotOf)));
        }
    }
}
