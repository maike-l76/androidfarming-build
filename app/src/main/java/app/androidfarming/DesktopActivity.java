package app.androidfarming;

import app.androidfarming.notifications.Notifier;
import android.app.Activity;
import android.app.LocalActivityManager;
import android.content.res.ColorStateList;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * The Computer section of the app. It runs only in landscape; normal accounts, pages and settings
 * remain in the regular app. This workspace hosts New Order and its account/page run windows.
 */
public class DesktopActivity extends BaseActivity {
    /** Phone proportions for one window card: width : height. */
    private static final float CARD_W_RATIO = 9f;
    private static final float CARD_H_RATIO = 16f;
    /** Window buttons: the icon chip and the slot it sits in (dp). Small and even, so they stay tidy on any window size. */
    private static final int WIN_BUTTON_DP = 40;
    private static final int WIN_SLOT_DP = 30;

    @Override
    protected int readableMaxDp() {
        return 0;
    }

    @Override
    protected boolean phoneFrame() {
        return false;
    }

    /** One screen the desktop can open. */
    private static final class App {
        final Class<?> type;
        final int titleRes;
        final String tab;
        final int iconRes;

        App(Class<?> type, int titleRes, String tab, int iconRes) {
            this.type = type;
            this.titleRes = titleRes;
            this.tab = tab;
            this.iconRes = iconRes;
        }
    }

    // Only the Computer / New Order destination belongs in this landscape workspace.
    // Account management, pages, links, account check and settings stay in normal mode.
    private static final App[] APPS = {
        new App(MainActivity.class, R.string.desktop_mode_title, "order", R.drawable.ic_desktop),
    };

    /** One open window. The list is in focus order: the last item is the focused one. */
    private final class DeskWindow {
        final App app;
        final String id;
        final int slot;
        final FrameLayout root;
        final FrameLayout frame;
        final View titleBar;
        CharSequence title;
        String accountId;
        boolean run;
        boolean runDone;
        /** A fixed run frame can be waiting for its first or next account. */
        boolean slotWaiting;
        boolean slotOpening;
        boolean slotHasRun;
        int runGeneration;
        int agentNo;
        /** The status strip across the top of an account window (null for app windows). */
        TextView statusView;
        /** Why a run window ended without a Follow (null when it finished or is still running). */
        String runFailed;
        boolean minimized;
        int x;
        int y;
        int w;
        int h;
        String linkId;
        Intent intent;
        /** The bounds last drawn, and the running animation that moves the window to its next bounds. */
        int shownX;
        int shownY;
        int shownW;
        int shownH;
        android.animation.ValueAnimator boundsAnimator;
        boolean removed;

        DeskWindow(App app, String id, int slot, FrameLayout root, FrameLayout frame, View titleBar) {
            this.app = app;
            this.id = id;
            this.slot = slot;
            this.root = root;
            this.frame = frame;
            this.titleBar = titleBar;
        }
    }

    private LocalActivityManager manager;
    private FrameLayout desk;
    private View orderEntryPanel;
    private View orderHistoryPanel;
    private EditText linkField;
    private EditText qtyField;
    private LinearLayout orderList;
    private LinearLayout historyList;
    private TextView startBtn;
    private View runBox;
    private View restoreButton;
    private final List<DeskWindow> windows = new ArrayList<>();
    private int sequence;
    private int slotSeq;
    /** Last card size used for tiling run windows: kept so a closing window does not resize its peers. */
    private int lastTileCols = 1;
    private int lastTileCardW = 0;
    private int lastTileCardH = 0;
    private int lastTileN = 0;
    /** The desktop that is open now, so the New order screen can start runs on it. */
    private static DesktopActivity current;

    /** A run asked for by a phone screen before the desktop was open. It starts as soon as the desktop is up. */
    private static final class PendingRun {
        final String linkId;
        final List<Account> accounts;
        final String url;
        final int atOnce;

        PendingRun(String linkId, List<Account> accounts, String url, int atOnce) {
            this.linkId = linkId;
            this.accounts = accounts;
            this.url = url;
            this.atOnce = atOnce;
        }
    }

    private static PendingRun pending;
    private static long pendingAt;
    /** The canvas and its panels, so the side panels can be sized to the free width. */
    private LinearLayout canvasView;
    private int lastRunCount;
    /** Scale of the side panels' items: 1 at the normal width, up to 1.8 when the windows leave room. */
    private float sideScale = 1f;
    /** Accounts waiting for a window in the run that is going now, and how many windows may run at once. */
    private final List<Account> runQueue = new ArrayList<>();
    /** Every account of the current run, so a failed one can be queued again at the end. */
    private final List<Account> runAll = new ArrayList<>();
    /** Accounts that failed (not followed) or were flagged, retried once after everything else. */
    private final List<String> retryFailed = new ArrayList<>();
    private final List<String> retryFlagged = new ArrayList<>();
    /** Windows in a row that found no Follow button on the link. */
    private int noButtonInRow;
    private boolean retryPass;
    /** Run windows waiting to open (they open one after another, see fillRunWindows). */
    private int opening;
    /** A delayed queue pump keeps WebView teardown separate from the next renderer startup. */
    private Runnable runPumpTask;
    private static final long RUN_WINDOW_RELEASE_DELAY_MS = 1000L;
    private static final long RUN_MEMORY_RETRY_MS = 2500L;
    /** Pause between new WebView starts; the fastest option still leaves renderers time to initialise. */
    private static long openStaggerMs(android.content.Context context) {
        switch (Prefs.openSpeed(context)) {
            case 1: return 350L;
            case 3: return 90L;
            default: return 180L;
        }
    }
    /** A run window that has not finished by then is marked timed out, and its slot is given to the next account. */
    private static final long RUN_WINDOW_TIMEOUT_MS = 45000L;
    private String runUrl;
    private int runAtOnce = 1;
    /** The link whose run is going now (null when none). Its Follows are recorded and its order finished. */
    private String activeLinkId;
    /** Runs started while another was already going. Each starts in turn once the one before it finishes. */
    private final List<PendingRun> linkQueue = new ArrayList<>();

    /** The entire application opens in the desktop workspace. */
    public static Intent homeIntent(android.content.Context context) {
        return new Intent(context, DesktopActivity.class);
    }

    /** True while a run is going on in the desktop, so the mode cannot be changed now. */
    static boolean hasRunWindows() {
        return current != null && (current.activeLinkId != null || current.runWindowCount() > 0);
    }

    /** Opens the mode chosen in Settings with the switching animation, without leaving the app. */
    static void restartInMode(final android.app.Activity from) {
        ModeSwitch.apply(from);
    }

    /** True while the desktop is open, so screens can lay themselves out for a large window. */
    static boolean isOpen() {
        return current != null && !current.isFinishing();
    }

    /** Called when the app switches mode: the old desktop no longer counts as open, so the new screen lays itself out for its own mode. */
    static void detach() {
        current = null;
    }

    /**
     * Starts a run from any screen. When the desktop is not open yet it is opened first (upright in normal
     * mode, with the windows stacked; sideways in landscape) and the run starts with it.
     */
    static void launchRun(android.app.Activity from, String linkId, List<Account> accounts, String url, int atOnce) {
        if (current != null) {
            startRun(linkId, accounts, url, atOnce);
            return;
        }
        pending = new PendingRun(linkId, new ArrayList<>(accounts), url, atOnce);
        pendingAt = System.currentTimeMillis();
        try {
            from.startActivity(new Intent(from, DesktopActivity.class));
        } catch (RuntimeException e) {
            // The desktop did not open: the run is dropped, not left to start later with no user action.
            pending = null;
        }
    }

    /**
     * Starts a run inside the desktop: one window per account, all opening the same link, up to atOnce
     * at a time. A new window opens when one of them is closed. Returns false when no desktop is open.
     */
    public static boolean startRun(final String linkId, final List<Account> allAccounts, final String url, final int atOnce) {
        final DesktopActivity desk = current;
        if (desk == null) {
            return false;
        }
        // Disabled accounts, and pages under a disabled account, never open a window.
        final List<Account> accounts = new ArrayList<>();
        List<Account> store = AccountStore.get(desk).all();
        for (Account a : allAccounts) {
            Account root = a;
            if (a.isPage() && a.parentId != null) {
                Account parent = AccountStore.byId(store, a.parentId);
                if (parent != null) {
                    root = parent;
                }
            }
            if (!a.disabled && !root.disabled) {
                accounts.add(a);
            }
        }
        if (accounts.isEmpty()) {
            return false;
        }
        desk.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                desk.beginRun(linkId, accounts, url, atOnce);
            }
        });
        return true;
    }

    private void beginRun(String linkId, List<Account> accounts, String url, int atOnce) {
        runRows.clear();
        runStartedAt = System.currentTimeMillis();
        this.reportPending = false;
        hideReport();
        if (this.activeLinkId != null) {
            // A run is already going: this one waits its turn instead of cutting the first one off.
            this.linkQueue.add(new PendingRun(linkId, new ArrayList<>(accounts), url, atOnce));
            Toast.makeText(this, "Queued. It will start once the current run finishes.", Toast.LENGTH_SHORT).show();
            return;
        }
        this.runQueue.clear();
        // "Following" counts this link's run only.
        followingCount = 0L;
        this.noButtonInRow = 0;
        Prefs.setFollowingDone(this, 0L);
        this.runAll.clear();
        this.retryFailed.clear();
        this.retryFlagged.clear();
        this.retryPass = false;
        this.activeLinkId = linkId;
        // A previous report or completed run must not leave old frame slots behind.
        clearRunSlots();
        refreshTaskbar();
        // A run shows only its frames: the other screens close by themselves.
        closeNonRunWindows();
        AccountStore accountStore = AccountStore.get(this);
        List<Account> latestAccounts = accountStore.all();
        for (Account selected : accounts) {
            Account a = AccountStore.byId(latestAccounts, selected.id);
            if (a == null) {
                runRows.add(new RunRow(selected.name == null ? selected.id : selected.name,
                        "Not opened", "This page no longer exists in Accounts.", System.currentTimeMillis()));
                continue;
            }
            if (a.flagged || AccountStore.lockedOut(latestAccounts, a)
                    || MainActivity.pageUnderDisabled(latestAccounts, a)) {
                runRows.add(new RunRow(a.name == null ? a.id : a.name,
                        "Moved to Repair", "This page or its account is marked for Repair.", System.currentTimeMillis()));
                continue;
            }
            if (!a.signedIn()) {
                accountStore.markLoginRequired(a.id);
                latestAccounts = accountStore.all();
                runRows.add(new RunRow(a.name == null ? a.id : a.name,
                        "Moved to Repair", "Sign-in is needed. This account and its pages were moved to Repair.",
                        System.currentTimeMillis()));
                continue;
            }
            Account eligible = a.copy();
            this.runAll.add(eligible);
            this.runQueue.add(eligible.copy());
        }
        this.runUrl = url;
        // Preserve the user's original concurrency setting: open exactly the requested number
        // of live windows at once. Stagger startup slightly to avoid launching every WebView
        // renderer in the same frame; remaining accounts wait only until a live slot is free.
        this.runAtOnce = Math.max(1, atOnce);
        int recommended = Popups.capacity(this);
        if (this.runAtOnce > recommended) {
            Toast.makeText(this,
                    "Opening " + this.runAtOnce + " fixed frames as requested. This device's estimated "
                            + "comfortable limit is " + recommended
                            + "; heavy pages may slow the phone.",
                    Toast.LENGTH_LONG).show();
        }
        // Build every frame before starting a WebView. The frame count and grid stay fixed
        // for the whole run; completed pages are replaced inside their original frame.
        createRunSlots(this.runAtOnce);
        tile();
        fillRunWindows();
        completeIfIdle();
    }

    private void closeNonRunWindows() {
        for (DeskWindow win : new ArrayList<>(this.windows)) {
            if (!win.run) {
                removeWindowNow(win);
            }
        }
    }

    /** Schedule one queue advance after the previous WebView has been destroyed and memory can settle. */
    private void scheduleRunPump(long delayMs) {
        if (this.desk == null || this.activeLinkId == null) {
            return;
        }
        if (this.runPumpTask != null) {
            this.desk.removeCallbacks(this.runPumpTask);
        }
        final String expectedLink = this.activeLinkId;
        this.runPumpTask = new Runnable() {
            @Override
            public void run() {
                DesktopActivity.this.runPumpTask = null;
                if (!expectedLink.equals(DesktopActivity.this.activeLinkId)) {
                    return;
                }
                fillRunWindows();
                completeIfIdle();
                refreshTaskbar();
            }
        };
        this.desk.postDelayed(this.runPumpTask, Math.max(0L, delayMs));
    }

    /** Opens queued accounts in already-created frame slots; it never changes the frame grid. */
    private void fillRunWindows() {
        if (this.stopping || this.activeLinkId == null || this.runQueue.isEmpty()) {
            return;
        }
        int free = this.runAtOnce - runWindowCount() - this.opening;
        int n = 0;
        while (free > 0 && !this.runQueue.isEmpty()) {
            final DeskWindow slot = nextFreeRunSlot();
            if (slot == null) {
                break;
            }
            final Account queued = this.runQueue.remove(0);
            AccountStore store = AccountStore.get(this);
            List<Account> latest = store.all();
            Account found = AccountStore.byId(latest, queued.id);
            if (found == null) {
                runRows.add(new RunRow(queued.name == null ? queued.id : queued.name,
                        "Not opened", "This page was removed from Accounts.", System.currentTimeMillis()));
                refreshTaskbar();
                continue;
            }
            if (found.flagged || AccountStore.lockedOut(latest, found)
                    || MainActivity.pageUnderDisabled(latest, found)) {
                runRows.add(new RunRow(found.name == null ? found.id : found.name, "Moved to Repair",
                        "This page or its account is marked for Repair.", System.currentTimeMillis()));
                refreshTaskbar();
                continue;
            }
            if (!found.signedIn()) {
                store.markLoginRequired(found.id);
                runRows.add(new RunRow(found.name == null ? found.id : found.name, "Moved to Repair",
                        "Sign-in is needed. This account and its pages were moved to Repair.", System.currentTimeMillis()));
                refreshTaskbar();
                continue;
            }
            final Account next = found.copy();
            slot.slotOpening = true;
            this.opening++;
            this.desk.postDelayed(new Runnable() {
                @Override
                public void run() {
                    DesktopActivity.this.opening = Math.max(0, DesktopActivity.this.opening - 1);
                    if (DesktopActivity.this.stopping || DesktopActivity.this.activeLinkId == null) {
                        slot.slotOpening = false;
                        DesktopActivity.this.completeIfIdle();
                        DesktopActivity.this.refreshTaskbar();
                        return;
                    }
                    AccountStore liveStore = AccountStore.get(DesktopActivity.this);
                    List<Account> liveAccounts = liveStore.all();
                    Account live = AccountStore.byId(liveAccounts, next.id);
                    if (live == null || live.flagged || AccountStore.lockedOut(liveAccounts, live)
                            || MainActivity.pageUnderDisabled(liveAccounts, live) || !live.signedIn()) {
                        slot.slotOpening = false;
                        if (live != null && !live.signedIn()) {
                            liveStore.markLoginRequired(live.id);
                        }
                        runRows.add(new RunRow(next.name == null ? next.id : next.name,
                                live != null && !live.signedIn() ? "Moved to Repair" : "Not opened",
                                "The page is no longer eligible to open; check Accounts, Repair.", System.currentTimeMillis()));
                        fillRunWindows();
                        completeIfIdle();
                        refreshTaskbar();
                        return;
                    }
                    openRunWindow(live.copy(), slot);
                }
            }, n * openStaggerMs(DesktopActivity.this));
            n++;
            free--;
        }
        refreshTaskbar();
    }

    /**
     * A completed page releases only its WebView. The surrounding frame stays in the grid,
     * ready for the next account; other pages are never resized to fill the gap.
     */
    private void checkBatch() {
        this.closingBatch = true;
        for (DeskWindow win : new ArrayList<>(this.windows)) {
            if (win.run && win.runDone && win.accountId != null) {
                releaseRunSlot(win);
            }
        }
        this.closingBatch = false;
        scheduleRunPump(RUN_WINDOW_RELEASE_DELAY_MS);
    }

    private void queueAgain(String accountId) {
        for (Account a : this.runAll) {
            if (a.id.equals(accountId)) {
                AccountStore store = AccountStore.get(this);
                List<Account> latest = store.all();
                Account live = AccountStore.byId(latest, accountId);
                if (live == null || live.flagged || AccountStore.lockedOut(latest, live)
                        || MainActivity.pageUnderDisabled(latest, live)) {
                    return;
                }
                if (!live.signedIn()) {
                    store.markLoginRequired(live.id);
                    return;
                }
                this.runQueue.add(live.copy());
                return;
            }
        }
    }

    /**
     * When the run has no window left and nothing queued, it is finished: its order gets the final count
     * (what was opened, and what was left), the run leaves the Running state, and the run notice is sent.
     */
    private void completeIfIdle() {
        if (this.activeLinkId == null || runWindowCount() > 0 || !this.runQueue.isEmpty()
                || this.opening > 0 || this.runPumpTask != null) {
            return;
        }
        // One final pass: failed accounts first, flagged ones last, each checked once more.
        if (!this.retryPass && !this.stopping && (!this.retryFailed.isEmpty() || !this.retryFlagged.isEmpty())) {
            this.retryPass = true;
            for (String id : this.retryFailed) {
                queueAgain(id);
            }
            for (String id : this.retryFlagged) {
                queueAgain(id);
            }
            this.retryFailed.clear();
            this.retryFlagged.clear();
            fillRunWindows();
            return;
        }
        String linkId = this.activeLinkId;
        this.activeLinkId = null;
        this.stopping = false;
        // Suppress the Dashboard's return animation while the fixed run frames are removed.
        this.reportPending = true;
        clearRunSlots();
        finishLink(linkId);
        if (!this.linkQueue.isEmpty()) {
            this.reportPending = false;
            PendingRun next = this.linkQueue.remove(0);
            beginRun(next.linkId, next.accounts, next.url, next.atOnce);
            return;
        }
        if (runRows.isEmpty()) {
            this.reportPending = false;
            openApp(APPS[0]);
            return;
        }
        this.reportPending = true;
        refreshTaskbar();
        renderReport();
    }

    /** Gives a link's order its final count and sends the run notice. Safe to call more than once. */
    private void finishLink(final String linkId) {
        final android.content.Context app = getApplicationContext();
        BgWork.run(() -> {
            RunStore.Run run = RunStore.finishFromDesktop(app, linkId);
            if (run == null) {
                return;
            }
            int opened = run.openedCount();
            int left = run.waiting();
            OrderHistory.markFinished(app, linkId, opened, left);
            Notifier.runDone(app, run.title, opened, left);
        });
    }

    private boolean closingBatch;
    /** Stop all was pressed: the windows still open finish their page, and nothing new opens after them. */
    private boolean stopping;

    /** One account's result in the run report. */
    private static final class RunRow {
        final String name;
        String status;
        final String detail;
        final long at;

        RunRow(String name, String status, String detail, long at) {
            this.name = name;
            if ("Followed".equals(status) || "Unfollowed".equals(status)) {
                this.status = "Done";
            } else if ("Not followed".equals(status) || "Needs login".equals(status)
                    || "Not opened".equals(status) || "Failed".equals(status)
                    || "Flagged".equals(status)) {
                this.status = "Failed";
            } else {
                this.status = "Pending";
            }
            String original = status == null || status.isEmpty() ? "unknown" : status;
            String explanation = detail == null || detail.isEmpty() ? "" : " · " + detail;
            this.detail = "System result (unverified): " + original + explanation;
            this.at = at;
        }
    }

    private static final List<RunRow> runRows = new ArrayList<>();
    private static long followingCount = -1L;
    private static long runStartedAt;
    private View reportView;
    /** True from the end of the last run until its report is closed: only the report is shown then. */
    private boolean reportPending;

    private static void addRunRow(DeskWindow win, String status, String detail) {
        // A page is listed with the profile it sits under, so a problem page can be found and fixed.
        String owner = "";
        DesktopActivity desk = current;
        if (desk != null && win.accountId != null) {
            Account page = AccountStore.get(desk).find(win.accountId);
            Account parent = page == null || page.parentId == null ? null : AccountStore.get(desk).find(page.parentId);
            if (parent != null && parent.name != null && !parent.name.isEmpty()) {
                owner = "  \u00b7  under " + parent.name;
            }
        }
        runRows.add(new RunRow(String.valueOf(win.title) + owner, status, detail, System.currentTimeMillis()));
    }

    private void hideReport() {
        if (this.reportView != null) {
            this.desk.removeView(this.reportView);
            this.reportView = null;
        }
    }

    /** Closing the report brings the Dashboard back. */
    private void closeReport() {
        hideReport();
        this.reportPending = false;
        openApp(APPS[0]);
    }

    /** The finished run's report, shown on the empty desktop. */
    private void renderReport() {
        hideReport();
        if (runRows.isEmpty()) {
            return;
        }
        int done = 0;
        int pendingCount = 0;
        int failed = 0;
        for (RunRow r : runRows) {
            if ("Done".equals(r.status)) {
                done++;
            } else if ("Failed".equals(r.status)) {
                failed++;
            } else {
                pendingCount++;
            }
        }
        long took = Math.max(0L, System.currentTimeMillis() - runStartedAt) / 1000L;
        String time = (took / 60L) + ":" + String.format(java.util.Locale.US, "%02d", took % 60L);
        java.text.SimpleDateFormat clock = new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US);

        // A phone-sized sheet: header, four stat tiles, then the per-window list.
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.card(this, Ui.RADIUS_L));
        int pad = Ui.dp(this, 18.0f);
        card.setPadding(pad, pad, pad, pad);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView title = Ui.text(this, "Run report", 20.0f, R.color.text, true);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView x = Ui.text(this, "\u2715", 18.0f, R.color.muted, true);
        x.setPadding(Ui.dp(this, 10.0f), 0, 0, 0);
        x.setOnClickListener(v -> closeReport());
        header.addView(x, new LinearLayout.LayoutParams(-2, -2));
        card.addView(header, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout tiles = new LinearLayout(this);
        tiles.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tilesLp = new LinearLayout.LayoutParams(-1, -2);
        tilesLp.topMargin = Ui.dp(this, 14.0f);
        tiles.addView(statTile(String.valueOf(done), "Done", 0xFF16A34A), tileParams(0));
        tiles.addView(statTile(String.valueOf(pendingCount), "Pending", 0xFFD97706), tileParams(6));
        tiles.addView(statTile(String.valueOf(failed), "Failed", 0xFFDC2626), tileParams(6));
        tiles.addView(statTile(time, "Time", 0xFF4F46E5), tileParams(6));
        card.addView(tiles, tilesLp);

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        int n = 0;
        for (RunRow r : runRows) {
            n++;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(this, 12.0f), Ui.dp(this, 10.0f), Ui.dp(this, 12.0f), Ui.dp(this, 10.0f));
            row.setBackground(Ui.shape(Ui.color(this, R.color.chip), Ui.dp(this, 12.0f)));
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.addView(Ui.text(this, "Agent " + n, 14.0f, R.color.text, true), new LinearLayout.LayoutParams(-1, -2));
            String detail = r.name + (r.detail.isEmpty() ? "" : "  ·  " + r.detail);
            texts.addView(Ui.text(this, detail, 12.0f, R.color.muted, false), new LinearLayout.LayoutParams(-1, -2));
            row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1.0f));
            int color = "Done".equals(r.status) ? 0xFF16A34A : "Failed".equals(r.status) ? 0xFFDC2626 : 0xFFD97706;
            TextView badge = Ui.text(this, r.status + "  ▾", 12.0f, R.color.text, true);
            badge.setTextColor(color);
            badge.setPadding(Ui.dp(this, 8.0f), Ui.dp(this, 7.0f), Ui.dp(this, 8.0f), Ui.dp(this, 7.0f));
            badge.setBackground(Ui.shape(0x1F000000 | (color & 0x00FFFFFF), Ui.dp(this, 8.0f)));
            badge.setOnClickListener(v -> {
                LinearLayout box = new LinearLayout(this);
                box.setOrientation(LinearLayout.VERTICAL);
                box.addView(Ui.text(this, "Manually verify: " + r.name, 19.0f, R.color.text, true));
                TextView msg = Ui.text(this, "Check the page yourself, then choose its correct status. The system result is shown as unverified.", 14.0f, R.color.muted, false);
                msg.setLineSpacing(0.0f, 1.2f);
                LinearLayout.LayoutParams msgLp = new LinearLayout.LayoutParams(-1, -2);
                msgLp.topMargin = Ui.dp(this, 8.0f);
                box.addView(msg, msgLp);
                String[] choices = {"Done", "Pending", "Failed"};
                final android.app.Dialog[] holder = new android.app.Dialog[1];
                for (String c : choices) {
                    TextView b = Ui.tonalButton(this, c);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                    lp.topMargin = Ui.dp(this, 8.0f);
                    box.addView(b, lp);
                    b.setOnClickListener(v2 -> {
                        r.status = c;
                        renderReport();
                        refreshTaskbar();
                        if (holder[0] != null) {
                            holder[0].dismiss();
                        }
                    });
                }
                TextView cancel = Ui.textButton(this, getString(R.string.cancel), R.color.muted);
                LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(-1, -2);
                cancelLp.topMargin = Ui.dp(this, 8.0f);
                box.addView(cancel, cancelLp);
                cancel.setOnClickListener(v2 -> {
                    if (holder[0] != null) {
                        holder[0].dismiss();
                    }
                });
                holder[0] = Ui.modal(this, box);
            });
            row.addView(badge, new LinearLayout.LayoutParams(-2, -2));
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
            rowLp.topMargin = Ui.dp(this, 8.0f);
            list.addView(row, rowLp);
        }
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.addView(list);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 300.0f));
        scrollLp.topMargin = Ui.dp(this, 14.0f);
        card.addView(scroll, scrollLp);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        TextView pdf = Ui.tonalButton(this, "Export PDF");
        pdf.setOnClickListener(v -> exportReportPdf());
        actions.addView(pdf, new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView close = Ui.primaryButton(this, "Back to Dashboard", R.color.primary);
        close.setOnClickListener(v -> closeReport());
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(0, -2, 1.0f);
        closeLp.leftMargin = Ui.dp(this, 10.0f);
        actions.addView(close, closeLp);
        LinearLayout.LayoutParams actionsLp = new LinearLayout.LayoutParams(-1, -2);
        actionsLp.topMargin = Ui.dp(this, 14.0f);
        card.addView(actions, actionsLp);

        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(Ui.dp(this, 400.0f), -2);
        cardLp.gravity = android.view.Gravity.CENTER;
        this.desk.addView(card, cardLp);
        this.reportView = card;
    }

    /** Writes the run report as a PDF: the order link, the totals, and one row per window. */
    private void exportReportPdf() {
        try {
            java.io.File file = buildReportPdf();
            android.net.Uri uri = androidx.core.content.FileProvider.getUriForFile(this, getPackageName() + ".reports", file);
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("application/pdf");
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(send, "Share order report"));
        } catch (Exception e) {
            Toast.makeText(this, "Could not create the PDF report.", Toast.LENGTH_LONG).show();
        }
    }

    /** One branded page: Android Farming, "Order completed", the order link and the totals. No list of pages. */
    private java.io.File buildReportPdf() throws java.io.IOException {
        final int width = 595;
        final int height = 842;
        android.graphics.pdf.PdfDocument doc = new android.graphics.pdf.PdfDocument();
        int done = 0;
        int pendingCount = 0;
        int failed = 0;
        for (RunRow r : runRows) {
            if ("Done".equals(r.status)) {
                done++;
            } else if ("Failed".equals(r.status)) {
                failed++;
            } else {
                pendingCount++;
            }
        }
        long took = Math.max(0L, System.currentTimeMillis() - runStartedAt) / 1000L;
        java.text.SimpleDateFormat clock = new java.text.SimpleDateFormat("dd MMM yyyy, HH:mm", java.util.Locale.US);
        String link = runUrl == null ? "" : runUrl;
        if (link.length() > 70) {
            link = link.substring(0, 67) + "...";
        }

        android.graphics.pdf.PdfDocument.Page page = doc.startPage(
                new android.graphics.pdf.PdfDocument.PageInfo.Builder(width, height, 1).create());
        android.graphics.Canvas canvas = page.getCanvas();
        android.graphics.Paint fill = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        android.graphics.Paint text = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        text.setTextAlign(android.graphics.Paint.Align.CENTER);

        // Header band with the company name
        fill.setColor(0xFF2563EB);
        canvas.drawRect(0, 0, width, 150, fill);
        text.setColor(0xFFFFFFFF);
        text.setFakeBoldText(true);
        text.setTextSize(22.0f);
        canvas.drawText("ANDROID FARMING", width / 2f, 82, text);
        text.setFakeBoldText(false);
        text.setTextSize(12.0f);
        text.setColor(0xCCFFFFFF);
        canvas.drawText("Order report", width / 2f, 108, text);

        // Green seal with a check mark
        float cx = width / 2f;
        float cy = 250;
        fill.setColor(0x1F16A34A);
        canvas.drawCircle(cx, cy, 62, fill);
        fill.setColor(0xFF16A34A);
        canvas.drawCircle(cx, cy, 46, fill);
        android.graphics.Paint tick = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        tick.setColor(0xFFFFFFFF);
        tick.setStyle(android.graphics.Paint.Style.STROKE);
        tick.setStrokeWidth(8.0f);
        tick.setStrokeCap(android.graphics.Paint.Cap.ROUND);
        tick.setStrokeJoin(android.graphics.Paint.Join.ROUND);
        android.graphics.Path path = new android.graphics.Path();
        path.moveTo(cx - 20, cy + 2);
        path.lineTo(cx - 6, cy + 17);
        path.lineTo(cx + 22, cy - 15);
        canvas.drawPath(path, tick);

        text.setColor(0xFF0F172A);
        text.setFakeBoldText(true);
        text.setTextSize(24.0f);
        canvas.drawText("Order completed", cx, 370, text);

        // Details card
        fill.setColor(0xFFF1F5F9);
        canvas.drawRoundRect(new android.graphics.RectF(70, 410, width - 70, 600), 16, 16, fill);
        text.setFakeBoldText(false);
        text.setTextSize(11.0f);
        text.setColor(0xFF64748B);
        canvas.drawText("ORDER LINK", cx, 442, text);
        text.setColor(0xFF4F46E5);
        text.setTextSize(12.0f);
        canvas.drawText(link, cx, 462, text);
        text.setColor(0xFF64748B);
        text.setTextSize(11.0f);
        canvas.drawText("DONE / PENDING / FAILED", cx - 110, 508, text);
        canvas.drawText("TIME TAKEN", cx + 110, 508, text);
        text.setColor(0xFF0F172A);
        text.setFakeBoldText(true);
        text.setTextSize(20.0f);
        canvas.drawText(done + " / " + pendingCount + " / " + failed, cx - 110, 542, text);
        text.setTextSize(20.0f);
        canvas.drawText((took / 60L) + ":" + String.format(java.util.Locale.US, "%02d", took % 60L), cx + 110, 542, text);
        text.setFakeBoldText(false);
        text.setTextSize(11.0f);
        text.setColor(0xFF64748B);
        canvas.drawText(clock.format(new java.util.Date()), cx, 580, text);

        text.setTextSize(10.0f);
        canvas.drawText("Android Farming", cx, height - 40, text);
        doc.finishPage(page);

        java.io.File dir = new java.io.File(getCacheDir(), "reports");
        dir.mkdirs();
        java.io.File out = new java.io.File(dir, "order-completed-" + System.currentTimeMillis() + ".pdf");
        try (java.io.FileOutputStream stream = new java.io.FileOutputStream(out)) {
            doc.writeTo(stream);
        } finally {
            doc.close();
        }
        return out;
    }

    private LinearLayout.LayoutParams tileParams(int leftDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1.0f);
        lp.leftMargin = Ui.dp(this, leftDp);
        return lp;
    }

    private LinearLayout statTile(String value, String label, int color) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(android.view.Gravity.CENTER);
        tile.setPadding(Ui.dp(this, 4.0f), Ui.dp(this, 10.0f), Ui.dp(this, 4.0f), Ui.dp(this, 10.0f));
        tile.setBackground(Ui.shape(0x1F000000 | (color & 0x00FFFFFF), Ui.dp(this, 12.0f)));
        TextView valueView = Ui.text(this, value, 18.0f, R.color.text, true);
        valueView.setTextColor(color);
        tile.addView(valueView, new LinearLayout.LayoutParams(-2, -2));
        tile.addView(Ui.text(this, label, 10.0f, R.color.muted, false), new LinearLayout.LayoutParams(-2, -2));
        return tile;
    }

    /** Counts live account activities, not the fixed frame shells waiting for their next page. */
    private int runWindowCount() {
        int n = 0;
        for (DeskWindow win : this.windows) {
            if (win.run && !win.runDone && win.accountId != null) {
                n++;
            }
        }
        return n;
    }

    /** Creates exactly the number of fixed phone frames selected for this run. */
    private void createRunSlots(int count) {
        for (int i = 1; i <= count; i++) {
            createRunSlot(i);
        }
    }

    /** One persistent frame shell. Only its embedded AccountWebActivity is replaced between pages. */
    private DeskWindow createRunSlot(final int agentNo) {
        String id = "win" + (++this.sequence);
        final FrameLayout root = new FrameLayout(this);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable border = Ui.shape(Ui.color(this, R.color.surface), Ui.dp(this, 14.0f));
        border.setStroke(Ui.dp(this, 1.0f), Ui.color(this, R.color.outline_strong));
        column.setBackground(border);
        column.setClipToOutline(true);

        final FrameLayout frame = new FrameLayout(this) {
            @Override
            public boolean onInterceptTouchEvent(MotionEvent ev) {
                if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    focusFrom(this);
                }
                return false;
            }
        };
        column.addView(frame, new LinearLayout.LayoutParams(-1, -1));
        root.addView(column, new FrameLayout.LayoutParams(-1, -1));

        final LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(Ui.shape(android.graphics.Color.argb(200, 10, 14, 22), Ui.dp(this, 14.0f)));
        bar.setPadding(Ui.dp(this, 4.0f), 0, Ui.dp(this, 4.0f), 0);

        bar.addView(windowButton(R.drawable.ic_flag, false, new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                DeskWindow win = findById(root);
                if (win != null && win.accountId != null) {
                    flagAccount(win.accountId);
                    if (win.run && !win.runDone) {
                        win.runDone = true;
                        win.runFailed = "flagged";
                        addRunRow(win, "Flagged", "manually flagged from its frame");
                        removeWindow(win);
                    }
                }
            }
        }), new LinearLayout.LayoutParams(Ui.dp(this, WIN_SLOT_DP), -1));

        bar.addView(windowButton(R.drawable.ic_refresh, false, new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                DeskWindow win = findById(root);
                if (win != null && win.accountId != null) {
                    reloadWindow(win);
                }
            }
        }), new LinearLayout.LayoutParams(Ui.dp(this, WIN_SLOT_DP), -1));

        bar.addView(windowButton(R.drawable.ic_minimize, false, new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                DeskWindow win = findById(root);
                if (win != null) {
                    minimize(win);
                }
            }
        }), new LinearLayout.LayoutParams(Ui.dp(this, WIN_SLOT_DP), -1));

        bar.addView(windowButton(R.drawable.ic_close, true, new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                DeskWindow win = findById(root);
                if (win != null) {
                    removeWindow(win);
                }
            }
        }), new LinearLayout.LayoutParams(Ui.dp(this, WIN_SLOT_DP), -1));

        bar.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View view) {
                DeskWindow win = findById(root);
                if (win != null) {
                    showWindowMenu(win, view);
                }
                return true;
            }
        });
        FrameLayout.LayoutParams pill = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, Ui.dp(this, 32.0f), Gravity.BOTTOM | Gravity.END);
        pill.setMargins(0, 0, Ui.dp(this, 8.0f), Ui.dp(this, 8.0f));
        root.addView(bar, pill);

        final TextView strip = new TextView(this);
        strip.setSingleLine(true);
        strip.setEllipsize(TextUtils.TruncateAt.END);
        strip.setTextSize(9.0f);
        strip.setTypeface(null, android.graphics.Typeface.BOLD);
        strip.setGravity(Gravity.CENTER_VERTICAL);
        strip.setBackground(Ui.shape(android.graphics.Color.argb(240, 8, 12, 20), Ui.dp(this, 6.0f)));
        FrameLayout.LayoutParams stripParams = new FrameLayout.LayoutParams(-2, Ui.dp(this, 16.0f),
                Gravity.TOP | Gravity.START);
        stripParams.setMargins(Ui.dp(this, 3.0f), Ui.dp(this, 3.0f), 0, 0);
        root.addView(strip, stripParams);

        DeskWindow slot = new DeskWindow(ACCOUNT_APP, id, ++this.slotSeq, root, frame, bar);
        slot.statusView = strip;
        slot.title = "Agent " + agentNo;
        slot.run = true;
        slot.runDone = true;
        slot.slotWaiting = true;
        slot.agentNo = agentNo;
        slot.runFailed = null;
        this.windows.add(slot);
        this.desk.addView(root, new FrameLayout.LayoutParams(0, 0));

        root.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                if (r - l != or - ol || b - t != ob - ot) {
                    fitWindowButtons(bar, r - l, b - t);
                    fitAgentLabel(strip, r - l, b - t);
                }
            }
        });
        addWaitingPlaceholder(slot);
        paintStatusStrip(slot, agentNo);
        return slot;
    }

    /** A light placeholder makes the reserved frame visible without leaving a dead/blank gap. */
    private void addWaitingPlaceholder(DeskWindow slot) {
        if (slot == null || slot.frame == null) {
            return;
        }
        slot.frame.removeAllViews();
        TextView waiting = Ui.text(this,
                slot.slotHasRun ? "Waiting for next page" : "Waiting for page",
                11.0f, R.color.muted, false);
        waiting.setGravity(Gravity.CENTER);
        waiting.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        waiting.setPadding(Ui.dp(this, 8.0f), Ui.dp(this, 8.0f), Ui.dp(this, 8.0f), Ui.dp(this, 8.0f));
        slot.frame.addView(waiting, new FrameLayout.LayoutParams(-1, -1));
    }

    /** Returns the next reserved frame that is not occupied or already waiting to launch. */
    private DeskWindow nextFreeRunSlot() {
        DeskWindow best = null;
        for (DeskWindow win : this.windows) {
            if (win.run && win.slotWaiting && win.accountId == null
                    && !win.slotOpening && !win.removed
                    && (best == null || win.agentNo < best.agentNo)) {
                best = win;
            }
        }
        return best;
    }

    /** Starts a new page Activity inside the exact same frame/root/id, preserving the card's bounds. */
    private boolean mountRunAccount(DeskWindow slot, Account account) {
        int generation = slot.runGeneration + 1;
        Intent intent = new Intent(this, AccountWebActivity.class);
        intent.putExtra("winId", slot.id);
        intent.putExtra("runGeneration", generation);
        intent.putExtra("accountId", account.id);
        intent.putExtra("cookies", account.cookies);
        intent.putExtra("url", this.runUrl);
        intent.putExtra("unfollow", this.activeLinkId != null
                && this.activeLinkId.startsWith(RunStore.UNFOLLOW_PREFIX));

        Window window = this.manager.startActivity(slot.id, intent);
        if (window == null) {
            return false;
        }
        View content = window.getDecorView();
        ViewGroup oldParent = (ViewGroup) content.getParent();
        if (oldParent != null) {
            oldParent.removeView(content);
        }
        slot.frame.removeAllViews();
        slot.frame.addView(content, new FrameLayout.LayoutParams(-1, -1));

        slot.intent = intent;
        slot.title = account.name == null ? account.id : account.name;
        slot.accountId = account.id;
        slot.linkId = this.activeLinkId;
        slot.run = true;
        slot.runDone = false;
        slot.runFailed = null;
        slot.slotWaiting = false;
        slot.slotOpening = false;
        slot.slotHasRun = true;
        slot.runGeneration = generation;
        slot.removed = false;
        slot.root.setAlpha(1.0f);
        if (!slot.minimized) {
            slot.root.setVisibility(View.VISIBLE);
            slot.root.bringToFront();
        }
        paintStatusStrip(slot, slot.agentNo);
        return true;
    }

    /** Destroys only the Activity inside a run frame; the frame/root itself remains in place. */
    private void releaseRunSlot(DeskWindow slot) {
        if (slot == null || !slot.run) {
            return;
        }
        if (slot.accountId != null) {
            try {
                this.manager.destroyActivity(slot.id, true);
            } catch (RuntimeException ignored) {
                // The slot remains usable even if Android already destroyed its Activity.
            }
            slot.frame.removeAllViews();
            slot.accountId = null;
            slot.intent = null;
            slot.linkId = null;
            slot.title = "Agent " + slot.agentNo;
        }
        slot.slotOpening = false;
        slot.slotWaiting = true;
        addWaitingPlaceholder(slot);
        paintStatusStrip(slot, slot.agentNo);
        updateKeepAwake();
    }

    /** Opens an account in its reserved frame, or leaves the same frame ready if startup fails. */
    private void openRunWindow(Account account, DeskWindow slot) {
        if (slot == null || !mountRunAccount(slot, account)) {
            if (slot != null) {
                slot.slotOpening = false;
                slot.runDone = true;
                slot.runFailed = "open";
                slot.slotWaiting = true;
                addWaitingPlaceholder(slot);
                paintStatusStrip(slot, slot.agentNo);
            }
            if (!this.retryPass && account.signedIn()) {
                this.retryFailed.add(account.id);
            } else {
                runRows.add(new RunRow(account.name == null ? account.id : account.name,
                        "Not opened", "The fixed frame could not start this page after retry.",
                        System.currentTimeMillis()));
            }
            checkBatch();
            return;
        }

        final int generation = slot.runGeneration;
        final String accountId = account.id;
        this.desk.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (slot.run && slot.runGeneration == generation && !slot.runDone
                        && accountId.equals(slot.accountId)) {
                    // Too slow: release this Activity but preserve its frame for the next account.
                    failRunWindow(slot.id, "timeout", accountId, generation);
                }
            }
        }, RUN_WINDOW_TIMEOUT_MS);
        tile();
        updateKeepAwake();
        refreshTaskbar();
    }

    @Override
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        current = this;
        // Only Computer is landscape; do not change the orientation preference of normal screens.
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        this.manager = new LocalActivityManager(this, false);
        this.manager.dispatchCreate(null);
        setContentView(buildUi());
        Perms.autoAskNotifications(this);
        this.desk.post(new Runnable() {
            @Override
            public void run() {
                PendingRun waiting = pending;
                pending = null;
                if (waiting != null && System.currentTimeMillis() - pendingAt > 30000L) {
                    // A run requested long ago is not started on its own.
                    waiting = null;
                }
                if (waiting != null) {
                    beginRun(waiting.linkId, waiting.accounts, waiting.url, waiting.atOnce);
                } else {
                    openApp(APPS[0]);
                }
            }
        });
        this.desk.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                if ((r - l) != (or - ol) || (b - t) != (ob - ot)) {
                    tile();
                }
            }
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        this.manager.dispatchResume();
        // A window whose screen finished itself (for example after a sign-out) closes on the desktop too.
        for (DeskWindow win : new ArrayList<>(this.windows)) {
            Activity activity = this.manager.getActivity(win.id);
            if (activity == null || activity.isFinishing()) {
                removeWindow(win);
            }
        }
    }

    @Override
    public void onPause() {
        this.manager.dispatchPause(isFinishing());
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (this.desk != null && this.runPumpTask != null) {
            this.desk.removeCallbacks(this.runPumpTask);
            this.runPumpTask = null;
        }
        if (current == this) {
            current = null;
        }
        this.manager.dispatchDestroy(isFinishing());
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        // Back from the Computer home screen returns directly to the normal app.
        // Live account/run windows keep their existing minimize behaviour.
        DeskWindow top = topVisible();
        if (top != null && !top.run && top.accountId == null) {
            finish();
            return;
        }
        if (top != null) {
            minimize(top);
            return;
        }
        super.onBackPressed();
    }

    // ---- Layout -----------------------------------------------------------

    /** Keep the desktop canvas in the device's actual dp size so controls retain normal touch targets. */
    private static final int NAV_DP = 150;
    /** Height of the compact top navigation bar. */
    private static final int NAV_BAR_DP = 56;

    /** Builds the computer section. Any unexpected failure is caught so the app never force-closes on entry. */
    private View buildUi() {
        try {
            return buildUiContent();
        } catch (Throwable t) {
            android.util.Log.e("DesktopActivity", "buildUi failed", t);
            return buildFallbackUi();
        }
    }

    private View buildFallbackUi() {
        LinearLayout fallback = new LinearLayout(this);
        fallback.setOrientation(LinearLayout.VERTICAL);
        fallback.setBackgroundColor(Ui.color(this, R.color.bg));
        fallback.setGravity(android.view.Gravity.CENTER);
        int pad = Ui.dp(this, 24);
        fallback.setPadding(pad, pad, pad, pad);
        TextView msg = Ui.text(this,
                "Computer section could not be loaded.\nPlease reopen the app.", 15.0f, R.color.text, false);
        msg.setGravity(android.view.Gravity.CENTER);
        fallback.addView(msg, new LinearLayout.LayoutParams(-1, -2));
        return fallback;
    }

    private View buildUiContent() {
        final LinearLayout canvas = new LinearLayout(this);
        canvas.setOrientation(LinearLayout.VERTICAL);
        canvas.setBackgroundColor(Ui.color(this, R.color.bg));

        this.canvasView = canvas;
        android.util.DisplayMetrics metrics = getResources().getDisplayMetrics();
        float density = metrics.density > 0f ? metrics.density : 1f;
        int canvasW = Math.round(Math.max(metrics.widthPixels, metrics.heightPixels) / density);
        int canvasH = Math.round(Math.min(metrics.widthPixels, metrics.heightPixels) / density);

        // ---- Top navigation bar (minimal) ----
        LinearLayout navBar = buildNavBar();
        canvas.addView(navBar, new LinearLayout.LayoutParams(-1, Ui.dp(this, NAV_BAR_DP)));

        // ---- Main area: New Order (prominent). Pending list scrolls inside, Start pinned at bottom. ----
        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        this.orderEntryPanel = buildOrderEntryPanel();
        main.addView(this.orderEntryPanel, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        canvas.addView(main, new LinearLayout.LayoutParams(-1, 0, 1.0f));

        // ---- Bottom action bar: Order History (the "order" option) + Refresh ----
        LinearLayout bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(android.view.Gravity.CENTER_VERTICAL);
        bottomBar.setBackgroundColor(Ui.color(this, R.color.surface));
        int bpad = Ui.dp(this, 8);
        bottomBar.setPadding(bpad, 0, bpad, 0);
        TextView historyBtn = Ui.primaryButton(this, "Order History", R.color.primary);
        historyBtn.setTextColor(Ui.color(this, R.color.on_primary));
        historyBtn.setBackground(Ui.ripple(this, Ui.shape(Ui.color(this, R.color.primary), Ui.dp(this, 12)), 12));
        historyBtn.setMinHeight(Ui.dp(this, 40));
        historyBtn.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), 0);
        historyBtn.setOnClickListener(v -> showHistoryDialog());
        bottomBar.addView(historyBtn, new LinearLayout.LayoutParams(0, -2, 1.0f));

        android.widget.ImageButton refreshBtn = new android.widget.ImageButton(this);
        refreshBtn.setImageResource(R.drawable.ic_refresh);
        refreshBtn.setContentDescription(getString(R.string.refresh));
        refreshBtn.setImageTintList(android.content.res.ColorStateList.valueOf(Ui.color(this, R.color.primary)));
        refreshBtn.setScaleType(android.widget.ImageView.ScaleType.CENTER);
        int rdp = Ui.dp(this, 10.0f);
        refreshBtn.setPadding(rdp, rdp, rdp, rdp);
        refreshBtn.setBackground(Ui.ripple(this, null, 22.0f));
        refreshBtn.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 44.0f), Ui.dp(this, 44.0f)));
        refreshBtn.setOnClickListener(v -> {
            refreshOrders();
            refreshHistory();
        });
        LinearLayout.LayoutParams refreshLp = new LinearLayout.LayoutParams(Ui.dp(this, 44.0f), Ui.dp(this, 44.0f));
        refreshLp.leftMargin = Ui.dp(this, 8);
        bottomBar.addView(refreshBtn, refreshLp);
        canvas.addView(bottomBar, new LinearLayout.LayoutParams(-1, Ui.dp(this, 52)));

        // Desktop work area where run windows open. Hidden until a run starts.
        this.desk = new FrameLayout(this);
        this.desk.setBackgroundColor(Ui.color(this, R.color.bg));
        this.desk.setVisibility(View.GONE);
        canvas.addView(this.desk, new LinearLayout.LayoutParams(-1, Ui.dp(this, 200)));
        this.runBox = buildRunDock();
        this.desk.addView(this.runBox, new FrameLayout.LayoutParams(-1, Ui.dp(this, 44), Gravity.BOTTOM));
        this.runBox.setVisibility(View.GONE);

        FrameLayout stage = new FrameLayout(this) {
            @Override
            protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
                super.onLayout(changed, left, top, right, bottom);
                fitCanvas(this, canvas);
            }
        };
        stage.setBackgroundColor(Ui.color(this, R.color.bg));
        stage.addView(canvas, new FrameLayout.LayoutParams(Ui.dp(this, canvasW), Ui.dp(this, canvasH)));
        return stage;
    }

    /** Compact top navigation bar: hamburger, computer icon, title, section indicator, refresh, settings. */
    private LinearLayout buildNavBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(android.view.Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(Ui.color(this, R.color.surface));
        int pad = Ui.dp(this, 12.0f);
        bar.setPadding(pad, 0, pad, 0);

        // Minimal header: just a computer icon and a short title. The hamburger, app
        // name, section chip and settings were removed so the bar does not eat screen space.
        ImageView compIcon = Ui.icon(this, R.drawable.ic_desktop, 28, R.color.primary_text);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(Ui.dp(this, 32.0f), Ui.dp(this, 32.0f));
        iconLp.leftMargin = Ui.dp(this, 8.0f);
        bar.addView(compIcon, iconLp);

        // Short title.
        TextView title = Ui.text(this, "Computer", Ui.TEXT_TITLE, R.color.text, true);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, -2, 1.0f);
        titleLp.leftMargin = Ui.dp(this, 8.0f);
        bar.addView(title, titleLp);

        return bar;
    }




    /**
     * Keep the desktop canvas at the stage's real size. Scaling the complete canvas to fit
     * shrinks every label, button and touch target on phones with system-bar insets or a
     * slightly different aspect ratio. Let the existing weighted layouts use the real
     * available width and height instead.
     */
    private static void fitCanvas(FrameLayout stage, View canvas) {
        int width = stage.getWidth();
        int height = stage.getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        ViewGroup.LayoutParams params = canvas.getLayoutParams();
        if (params != null && (params.width != width || params.height != height)) {
            params.width = width;
            params.height = height;
            canvas.setLayoutParams(params);
        }
        canvas.setPivotX(0f);
        canvas.setPivotY(0f);
        canvas.setScaleX(1.0f);
        canvas.setScaleY(1.0f);
        canvas.setTranslationX(0.0f);
        canvas.setTranslationY(0.0f);
    }

    private GradientDrawable panelBackground() {
        GradientDrawable background = Ui.shape(Ui.color(this, R.color.surface), Ui.dp(this, 16.0f));
        background.setStroke(Ui.dp(this, 1.0f), Ui.color(this, R.color.outline));
        return background;
    }

    /** Bottom run dock: a clear live status bar with consistent touch targets and a quiet, rounded surface. */
    private View buildRunDock() {
        LinearLayout dock = new LinearLayout(this);
        dock.setOrientation(LinearLayout.HORIZONTAL);
        dock.setGravity(Gravity.CENTER_VERTICAL);
        int pad = Ui.dp(this, 6);
        dock.setPadding(pad, Ui.dp(this, 2), pad, Ui.dp(this, 2));
        dock.setMinimumHeight(Ui.dp(this, 44));
        GradientDrawable dockBackground = Ui.shape(Ui.color(this, R.color.surface), Ui.dp(this, 12));
        dockBackground.setStroke(Ui.dp(this, 1), Ui.color(this, R.color.outline));
        dock.setBackground(dockBackground);
        dock.setElevation(Ui.dp(this, 3));

        LinearLayout live = new LinearLayout(this);
        live.setOrientation(LinearLayout.HORIZONTAL);
        live.setGravity(Gravity.CENTER_VERTICAL);
        View dot = new View(this);
        dot.setBackground(Ui.shape(Ui.color(this, R.color.success), Ui.dp(this, 4)));
        live.addView(dot, new LinearLayout.LayoutParams(Ui.dp(this, 6), Ui.dp(this, 6)));
        TextView liveText = Ui.text(this, "LIVE", 10.0f, R.color.text, true);
        liveText.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 5), 0);
        live.addView(liveText, new LinearLayout.LayoutParams(-2, -2));
        dock.addView(live, new LinearLayout.LayoutParams(-2, -1));

        LinearLayout stats = new LinearLayout(this);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        stats.setGravity(Gravity.CENTER_VERTICAL);
        this.statRunning = statRow(stats, "Running", Ui.color(this, R.color.success));
        this.statQueued = statRow(stats, "Queued", Ui.color(this, R.color.warn));
        this.statFollowing = statRow(stats, "Done", Ui.color(this, R.color.primary));
        dock.addView(stats, new LinearLayout.LayoutParams(0, -1, 1.0f));

        TextView stop = (TextView) dockTextButton("■  Stop", v -> stopAll());
        stop.setTextColor(android.graphics.Color.WHITE);
        stop.setBackground(Ui.ripple(this, Ui.shape(Ui.color(this, R.color.danger), Ui.dp(this, 12)), 12));
        dock.addView(stop, new LinearLayout.LayoutParams(Ui.dp(this, 72), Ui.dp(this, 34)));

        this.restoreButton = dockTextButton("Restore", v -> restoreAll());
        LinearLayout.LayoutParams restoreLp = new LinearLayout.LayoutParams(Ui.dp(this, 70), Ui.dp(this, 34));
        restoreLp.leftMargin = Ui.dp(this, 4);
        dock.addView(this.restoreButton, restoreLp);
        this.restoreButton.setVisibility(View.GONE);

        dock.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                       int oldLeft, int oldTop, int oldRight, int oldBottom) {
                if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) {
                    fitRunDock(dock, right - left, bottom - top);
                }
            }
        });
        return dock;
    }
    private TextView statRunning;
    private TextView statQueued;
    private TextView statFollowing;

    /** Left-side order entry panel: compact sections, link + Paste on same line, Start button always visible. */
    private View buildOrderEntryPanel() {
        // Panel: fixed form on top, a scroll area for the pending-orders list in the middle,
        // and the golden Start Order button pinned to the bottom so it is always visible and
        // always clickable (nothing is pushed below the fold).
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 12);
        panel.setPadding(pad, pad, pad, pad);
        panel.setBackgroundColor(Ui.color(this, R.color.surface));

        // Header: plus icon + title.
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(android.view.Gravity.CENTER_VERTICAL);
        ImageView plusIcon = Ui.icon(this, R.drawable.ic_plus, 24, R.color.primary);
        LinearLayout.LayoutParams plusLp = new LinearLayout.LayoutParams(Ui.dp(this, 32.0f), Ui.dp(this, 32.0f));
        head.addView(plusIcon, plusLp);
        TextView title = CardUi.label(this, "New Order", 18.0f, R.color.text, true);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, -2, 1.0f);
        titleLp.leftMargin = Ui.dp(this, 8.0f);
        head.addView(title, titleLp);
        panel.addView(head, lp(-1, -2, 0, 0, 0, 10));

        // Service section.
        panel.addView(CardUi.label(this, "Service", 12.0f, R.color.muted, true),
                lp(-1, -2, 0, 8, 0, 6));
        TextView serviceChip = Ui.pill(this, "Bangladeshi Followers", R.color.primary, R.color.primary_text);
        LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(-2, -2);
        panel.addView(serviceChip, chipLp);

        // Facebook page link + Paste on same line.
        panel.addView(CardUi.label(this, "Facebook Page Link", 12.0f, R.color.muted, true),
                lp(-1, -2, 0, 8, 0, 8));
        LinearLayout linkRow = new LinearLayout(this);
        linkRow.setOrientation(LinearLayout.HORIZONTAL);
        linkRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        linkField = new EditText(this);
        linkField.setHint("https://www.facebook.com/yourpage");
        linkField.setSingleLine(true);
        linkField.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        linkField.setTextColor(Ui.color(this, R.color.text));
        linkField.setHintTextColor(Ui.color(this, R.color.muted));
        linkField.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        linkField.setBackground(Ui.shape(Ui.color(this, R.color.chip), Ui.dp(this, 12.0f)));
        LinearLayout.LayoutParams linkLp = new LinearLayout.LayoutParams(0, -2, 1.0f);
        linkLp.rightMargin = Ui.dp(this, 8);
        linkRow.addView(linkField, linkLp);
        TextView pasteBtn = Ui.tonalButton(this, "Paste");
        pasteBtn.setMinHeight(Ui.dp(this, 36));
        pasteBtn.setMinWidth(Ui.dp(this, 64));
        pasteBtn.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);
        pasteBtn.setOnClickListener(v -> pasteFromClipboard());
        linkRow.addView(pasteBtn, new LinearLayout.LayoutParams(-2, -2));
        panel.addView(linkRow, lp(-1, -2, 0, 0, 0, 8));

        // Link validation hint (shown when invalid).
        linkHint = CardUi.label(this, "", 11.0f, R.color.danger, false);
        linkHint.setVisibility(View.GONE);
        panel.addView(linkHint, lp(-1, -2, 0, 0, 0, 4));

        // Quantity section.
        panel.addView(CardUi.label(this, "Quantity (Windows to Open)", 12.0f, R.color.muted, true),
                lp(-1, -2, 0, 8, 0, 8));
        qtyField = new EditText(this);
        qtyField.setHint("All eligible pages");
        qtyField.setSingleLine(true);
        qtyField.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        qtyField.setTextColor(Ui.color(this, R.color.text));
        qtyField.setHintTextColor(Ui.color(this, R.color.muted));
        qtyField.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        qtyField.setBackground(Ui.shape(Ui.color(this, R.color.chip), Ui.dp(this, 12.0f)));
        panel.addView(qtyField, lp(-1, -2, 0, 0, 0, 8));

        // Eligible pages count hint.
        eligibleHint = CardUi.label(this, "", 11.0f, R.color.muted, false);
        panel.addView(eligibleHint, lp(-1, -2, 0, 0, 0, 10));

        // ---- Scrollable middle: Pending Orders ----
        panel.addView(CardUi.label(this, "Pending Orders", 12.0f, R.color.muted, true),
                lp(-1, -2, 0, 8, 0, 8));

        pendingCountLabel = CardUi.label(this, "0 pending", 12.0f, R.color.text, true);
        panel.addView(pendingCountLabel, lp(-1, -2, 0, 0, 0, 6));

        orderList = new LinearLayout(this);
        orderList.setOrientation(LinearLayout.VERTICAL);

        emptyPending = CardUi.label(this, "No pending orders.", 13.0f, R.color.muted, false);
        emptyPending.setGravity(android.view.Gravity.CENTER);

        ScrollView orderScroll = new ScrollView(this);
        orderScroll.setVerticalScrollBarEnabled(false);
        orderScroll.setFillViewport(true);
        orderScroll.addView(orderList);
        orderScroll.addView(emptyPending);
        panel.addView(orderScroll, new LinearLayout.LayoutParams(-1, 0, 1.0f));

        // ---- Start Order button: pinned to the bottom, always visible & clickable ----
        LinearLayout startWrap = new LinearLayout(this);
        startWrap.setOrientation(LinearLayout.HORIZONTAL);
        startWrap.setGravity(android.view.Gravity.END);
        this.startBtn = Ui.primaryButton(this, "\u25B6  Start Order", R.color.primary);
        this.startBtn.setTextColor(Ui.color(this, R.color.on_primary));
        this.startBtn.setBackground(Ui.ripple(this, Ui.shape(Ui.color(this, R.color.primary), Ui.dp(this, 12)), 12));
        this.startBtn.setMinWidth(Ui.dp(this, 150));
        this.startBtn.setMinHeight(Ui.dp(this, 44));
        this.startBtn.setPadding(Ui.dp(this, 20), 0, Ui.dp(this, 20), 0);
        this.startBtn.setOnClickListener(v -> startCurrentOrder());
        startWrap.addView(this.startBtn, new LinearLayout.LayoutParams(-2, -2));
        panel.addView(startWrap, lp(-1, -2, 0, 8, 0, 0));

        // Link validation as user types.
        linkField.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                String t = s == null ? "" : s.toString().trim();
                if (t.isEmpty()) {
                    hideLinkHint();
                } else if (!t.startsWith("http://") && !t.startsWith("https://")) {
                    showLinkHint("Link must start with http:// or https://");
                } else {
                    hideLinkHint();
                }
            }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });

        // Eligible pages count hint as quantity changes.
        qtyField.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                updateEligibleHint();
            }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });

        refreshOrders();
        updateEligibleHint();
        return panel;
    }

    private void updateEligibleHint() {
        if (eligibleHint == null) return;
        int signed = 0;
        for (Account a : OwnPages.list(this)) {
            if (a.signedIn()) signed++;
        }
        eligibleHint.setText(signed + " signed-in page" + (signed != 1 ? "s" : "") + " available");
    }

    private TextView linkHint;
    private TextView eligibleHint;
    private TextView pendingCountLabel;
    private TextView emptyPending;

    private void pasteFromClipboard() {
        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm == null || cm.getPrimaryClip() == null || cm.getPrimaryClip().getItemCount() == 0) {
            Toast.makeText(this, "Clipboard is empty.", Toast.LENGTH_SHORT).show();
            return;
        }
        CharSequence text = cm.getPrimaryClip().getItemAt(0).getText();
        if (text == null) {
            Toast.makeText(this, "Nothing to paste.", Toast.LENGTH_SHORT).show();
            return;
        }
        String s = text.toString().trim();
        if (s.isEmpty()) {
            Toast.makeText(this, "Clipboard is empty.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!s.startsWith("http://") && !s.startsWith("https://")) {
            Toast.makeText(this, "Paste a valid http/https link.", Toast.LENGTH_SHORT).show();
            return;
        }
        linkField.setText(s);
    }

    /** Right-side order history panel: compact header, scrollable order cards. */
    private View buildOrderHistoryPanel() {
        ScrollView panel = new ScrollView(this);
        panel.setVerticalScrollBarEnabled(false);
        panel.setFillViewport(true);
        panel.setBackgroundColor(Ui.color(this, R.color.surface));
        int pad = Ui.dp(this, 12);
        panel.setPadding(pad, pad, pad, pad);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);

        // Header: history icon, title, View All.
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(android.view.Gravity.CENTER_VERTICAL);
        ImageView histIcon = Ui.icon(this, R.drawable.ic_stat_af, 24, R.color.primary);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(Ui.dp(this, 32.0f), Ui.dp(this, 32.0f));
        head.addView(histIcon, iconLp);
        TextView title = CardUi.label(this, "Order History", 18.0f, R.color.text, true);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, -2, 1.0f);
        titleLp.leftMargin = Ui.dp(this, 8.0f);
        head.addView(title, titleLp);
        TextView viewAll = Ui.textButton(this, "View All", R.color.primary);
        viewAll.setOnClickListener(v -> {
            // View all opens the same history in focus; kept as a no-op refresh here.
            refreshHistory();
        });
        LinearLayout.LayoutParams viewAllLp = new LinearLayout.LayoutParams(-2, -2);
        head.addView(viewAll, viewAllLp);
        content.addView(head, lp(-1, -2, 0, 0, 0, 10));

        historyList = new LinearLayout(this);
        historyList.setOrientation(LinearLayout.VERTICAL);
        content.addView(historyList, lp(-1, -2, 0, 0, 0, 8));

        emptyHistory = CardUi.label(this, "No order history yet.", 13.0f, R.color.muted, false);
        emptyHistory.setGravity(android.view.Gravity.CENTER);
        content.addView(emptyHistory, lp(-1, -2, 0, 10, 0, 0));

        panel.addView(content);
        panel.requestLayout();

        refreshHistory();
        return panel;
    }

    private TextView emptyHistory;

    /** Shows the full Order History in a scrollable dialog, opened from the bottom "Order History" button. */
    private void showHistoryDialog() {
        android.app.Dialog dialog = new android.app.Dialog(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 12);
        content.setPadding(pad, pad, pad, pad);
        content.setBackgroundColor(Ui.color(this, R.color.surface));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView title = CardUi.label(this, "Order History", 18.0f, R.color.text, true);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, -2, 1.0f);
        head.addView(title, titleLp);
        TextView close = Ui.textButton(this, "Close", R.color.primary);
        close.setOnClickListener(v -> dialog.dismiss());
        head.addView(close, new LinearLayout.LayoutParams(-2, -2));
        content.addView(head, lp(-1, -2, 0, 0, 0, 8));

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(true);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        List<OrderHistory.Entry> entries;
        try {
            entries = OrderHistory.all(this);
        } catch (RuntimeException ex) {
            entries = new ArrayList<>();
        }
        if (entries.isEmpty()) {
            TextView empty = CardUi.label(this, "No order history yet.", 13.0f, R.color.muted, false);
            empty.setGravity(android.view.Gravity.CENTER);
            content.addView(empty, lp(-1, -2, 0, 8, 0, 0));
        } else {
            for (OrderHistory.Entry e : entries) {
                try {
                    list.addView(buildHistoryEntry(e), lp(-1, -2, 0, 0, 0, 8));
                } catch (RuntimeException ex) {
                    // One bad entry must not take down the whole history screen.
                    TextView err = CardUi.label(this, "Could not load an order entry.", 11.0f, R.color.danger, false);
                    list.addView(err, lp(-1, -2, 0, 0, 0, 8));
                }
            }
            content.addView(list, lp(-1, -2, 0, 0, 0, 0));
        }
        content.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        dialog.setContentView(content);
        android.view.Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT);
        }
        dialog.show();
    }

    /** Refresh pending orders from disk (newest first). */
    private void refreshOrders() {
        if (orderList == null) {
            return;
        }
        orderList.removeAllViews();
        List<PendingOrderStore.PendingOrder> orders;
        try {
            orders = PendingOrderStore.all(this);
        } catch (RuntimeException ex) {
            orders = new ArrayList<>();
        }
        Collections.reverse(orders);
        int pendingCount = 0;
        boolean any = false;
        for (final PendingOrderStore.PendingOrder o : orders) {
            any = true;
            if (PendingOrderStore.STATUS_PENDING.equals(o.status) || PendingOrderStore.STATUS_STARTED.equals(o.status)) {
                pendingCount++;
            }
            try {
                orderList.addView(buildOrderCard(o), lp(-1, -2, 0, 0, 0, 10));
            } catch (RuntimeException ex) {
                TextView bad = CardUi.label(this, "Could not load this order.", 11.0f, R.color.danger, false);
                orderList.addView(bad, lp(-1, -2, 0, 0, 0, 10));
            }
        }
        if (pendingCountLabel != null) {
            pendingCountLabel.setText(pendingCount + " pending");
        }
        if (emptyPending != null) {
            emptyPending.setVisibility(any ? View.GONE : View.VISIBLE);
        }
    }

    /** Refresh order history from disk (newest first). */
    private void refreshHistory() {
        if (historyList == null) {
            return;
        }
        historyList.removeAllViews();
        List<OrderHistory.Entry> entries;
        try {
            entries = OrderHistory.all(this);
        } catch (RuntimeException ex) {
            entries = new ArrayList<>();
        }
        boolean any = false;
        for (final OrderHistory.Entry e : entries) {
            any = true;
            try {
                historyList.addView(buildHistoryEntry(e), lp(-1, -2, 0, 0, 0, 10));
            } catch (RuntimeException ex) {
                TextView bad = CardUi.label(this, "Could not load this order.", 11.0f, R.color.danger, false);
                historyList.addView(bad, lp(-1, -2, 0, 0, 0, 10));
            }
        }
        if (emptyHistory != null) {
            emptyHistory.setVisibility(any ? View.GONE : View.VISIBLE);
        }
    }

    /** Compact pending order card: service, link, quantity, status, Start/Remove. */
    private View buildOrderCard(final PendingOrderStore.PendingOrder o) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.shape(Ui.color(this, R.color.chip), Ui.dp(this, 12)));
        int p = Ui.dp(this, 10);
        card.setPadding(p, p, p, p);

        // Top row: service title (left) + status chip (right).
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView service = CardUi.label(this, o.displayTitle(), 13.0f, R.color.text, true);
        service.setSingleLine(true);
        service.setEllipsize(android.text.TextUtils.TruncateAt.END);
        topRow.addView(service, new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView statusChip = CardUi.label(this, statusText(o.status), 10.0f,
                PendingOrderStore.STATUS_PENDING.equals(o.status) ? R.color.warn : R.color.primary, true);
        statusChip.setBackground(Ui.shape(
                PendingOrderStore.STATUS_PENDING.equals(o.status) ? R.color.warn_soft : R.color.primary_soft,
                Ui.dp(this, 8)));
        statusChip.setPadding(Ui.dp(this, 8), Ui.dp(this, 2), Ui.dp(this, 8), Ui.dp(this, 2));
        topRow.addView(statusChip, new LinearLayout.LayoutParams(-2, -2));
        card.addView(topRow, new LinearLayout.LayoutParams(-1, -2));

        // Link.
        TextView link = CardUi.label(this, o.link, 11.0f, R.color.muted, false);
        link.setSingleLine(true);
        link.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(link, lp(-1, -2, 0, 4, 0, 6));

        // Meta line: quantity + created.
        TextView meta = CardUi.label(this,
                "Qty: " + o.quantity + "  ·  " + o.createdAtLabel(),
                10.0f, R.color.muted, false);
        card.addView(meta, lp(-1, -2, 0, 0, 0, 8));

        // Actions: Start (if pending) + Remove.
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(android.view.Gravity.END);
        if (PendingOrderStore.STATUS_PENDING.equals(o.status)) {
            TextView start = Ui.tonalButton(this, "Start");
            start.setMinHeight(Ui.dp(this, 32));
            start.setMinWidth(Ui.dp(this, 64));
            start.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);
            start.setOnClickListener(v -> startPendingOrder(o));
            actions.addView(start, new LinearLayout.LayoutParams(-2, -2));
        } else {
            TextView chip = CardUi.label(this, statusText(o.status), 10.0f, R.color.primary_text, true);
            chip.setBackground(Ui.shape(Ui.color(this, R.color.primary_soft), Ui.dp(this, 8)));
            chip.setPadding(Ui.dp(this, 8), Ui.dp(this, 2), Ui.dp(this, 8), Ui.dp(this, 2));
            actions.addView(chip, new LinearLayout.LayoutParams(-2, -2));
        }
        TextView remove = Ui.tonalButton(this, "Remove");
        remove.setMinHeight(Ui.dp(this, 32));
        remove.setMinWidth(Ui.dp(this, 64));
        remove.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);
        remove.setOnClickListener(v -> {
            PendingOrderStore.remove(this, o.id);
            refreshOrders();
        });
        actions.addView(remove, new LinearLayout.LayoutParams(-2, -2));
        card.addView(actions, lp(-1, -2, 0, 0, 0, 0));
        return card;
    }

    /** Compact history order card: order number, ID, time, counts, progress bar, status, stop button. */
    private View buildHistoryEntry(final OrderHistory.Entry e) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.shape(Ui.color(this, R.color.chip), Ui.dp(this, 12)));
        int p = Ui.dp(this, 10);
        card.setPadding(p, p, p, p);

        // Top row: order number (left) + status chip (right).
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        String orderNum = e.orderId != null ? e.orderId.replace("AF-", "#") : "#—";
        TextView orderNumView = CardUi.label(this, orderNum, 13.0f, R.color.text, true);
        topRow.addView(orderNumView, new LinearLayout.LayoutParams(0, -2, 1.0f));
        boolean finished = e.finished();
        boolean running = !finished && e.startedAt > 0;
        int statusColor = finished ? R.color.success : running ? R.color.primary : R.color.muted;
        int statusSoft = finished ? R.color.success_soft : running ? R.color.primary_soft : R.color.chip;
        String statusText = finished ? "Completed" : running ? "Running" : "Stopped";
        TextView statusChip = CardUi.label(this, statusText, 10.0f, statusColor, true);
        statusChip.setBackground(Ui.shape(statusSoft, Ui.dp(this, 8)));
        statusChip.setPadding(Ui.dp(this, 8), Ui.dp(this, 2), Ui.dp(this, 8), Ui.dp(this, 2));
        topRow.addView(statusChip, new LinearLayout.LayoutParams(-2, -2));
        card.addView(topRow, new LinearLayout.LayoutParams(-1, -2));

        // Order ID + time.
        LinearLayout metaRow = new LinearLayout(this);
        metaRow.setOrientation(LinearLayout.HORIZONTAL);
        metaRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView orderIdView = CardUi.label(this, e.orderId == null ? "—" : e.orderId, 10.0f, R.color.muted, false);
        orderIdView.setSingleLine(true);
        metaRow.addView(orderIdView, new LinearLayout.LayoutParams(0, -2, 1.0f));
        java.text.SimpleDateFormat timeFmt = new java.text.SimpleDateFormat("dd MMM, HH:mm", java.util.Locale.US);
        String timeStr = e.startedAt > 0 ? timeFmt.format(new java.util.Date(e.startedAt)) : "—";
        TextView timeView = CardUi.label(this, timeStr, 10.0f, R.color.muted, false);
        LinearLayout.LayoutParams timeLp = new LinearLayout.LayoutParams(-2, -2);
        timeLp.leftMargin = Ui.dp(this, 8);
        metaRow.addView(timeView, timeLp);
        card.addView(metaRow, lp(-1, -2, 0, 6, 0, 6));

        // Counts row: Total / Opened / Failed / Remaining.
        int total = e.total;
        int opened = e.opened;
        int failed = e.failed;
        int remaining = Math.max(0, total - opened - failed);
        LinearLayout countsRow = new LinearLayout(this);
        countsRow.setOrientation(LinearLayout.HORIZONTAL);
        countsRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        countsRow.addView(countPill("Total", String.valueOf(total), R.color.text), new LinearLayout.LayoutParams(0, -2, 1.0f));
        countsRow.addView(countPill("Opened", String.valueOf(opened), R.color.success), new LinearLayout.LayoutParams(0, -2, 1.0f));
        countsRow.addView(countPill("Failed", String.valueOf(failed), R.color.danger), new LinearLayout.LayoutParams(0, -2, 1.0f));
        countsRow.addView(countPill("Remaining", String.valueOf(remaining), R.color.warn), new LinearLayout.LayoutParams(0, -2, 1.0f));
        card.addView(countsRow, lp(-1, -2, 0, 6, 0, 8));

        // Progress bar.
        int progress = total <= 0 ? 0 : Math.round(100f * opened / Math.max(1, total));
        LinearLayout progressRow = new LinearLayout(this);
        progressRow.setOrientation(LinearLayout.HORIZONTAL);
        progressRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView progressLabel = CardUi.label(this, "Progress", 10.0f, R.color.muted, false);
        progressRow.addView(progressLabel, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout progressTrack = new LinearLayout(this);
        progressTrack.setOrientation(LinearLayout.HORIZONTAL);
        progressTrack.setBackground(Ui.shape(Ui.color(this, R.color.chip), Ui.dp(this, 4.0f)));
        LinearLayout.LayoutParams trackLp = new LinearLayout.LayoutParams(0, Ui.dp(this, 6.0f), 1.0f);
        trackLp.leftMargin = Ui.dp(this, 8);
        progressRow.addView(progressTrack, trackLp);
        View progressFill = new View(this);
        progressFill.setBackground(Ui.shape(Ui.color(this, running ? R.color.success : R.color.primary), Ui.dp(this, 4.0f)));
        float fraction = total <= 0 ? 0f : Math.min(1f, opened / (float) total);
        progressTrack.addView(progressFill, new LinearLayout.LayoutParams(0, -1, Math.max(0.0001f, fraction)));
        progressTrack.addView(new View(this), new LinearLayout.LayoutParams(0, -1, Math.max(0.0001f, 1f - fraction)));
        card.addView(progressRow, lp(-1, -2, 0, 0, 0, 8));

        // Bottom actions: Stop button (running only) + details.
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(android.view.Gravity.END);
        if (running) {
            TextView stopBtn = Ui.textButton(this, "Stop", R.color.danger);
            stopBtn.setOnClickListener(v -> stopOrder(e.orderId));
            actions.addView(stopBtn, new LinearLayout.LayoutParams(-2, -2));
        }
        TextView details = Ui.textButton(this, "Details", R.color.primary);
        details.setOnClickListener(v -> Toast.makeText(this, "Order details: " + e.orderId, Toast.LENGTH_SHORT).show());
        actions.addView(details, new LinearLayout.LayoutParams(-2, -2));
        card.addView(actions, lp(-1, -2, 0, 0, 0, 0));
        return card;
    }

    /** Compact count pill: label + value in a soft rounded chip. */
    private LinearLayout countPill(String label, String value, int colorRes) {
        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.VERTICAL);
        pill.setGravity(android.view.Gravity.CENTER);
        TextView valueView = CardUi.label(this, value, 12.0f, colorRes, true);
        pill.addView(valueView, new LinearLayout.LayoutParams(-2, -2));
        TextView labelView = CardUi.label(this, label, 9.0f, R.color.muted, true);
        pill.addView(labelView, new LinearLayout.LayoutParams(-2, -2));
        return pill;
    }

    /** Stop a single running order: closes its windows, updates status, does not affect other orders. */
    private void stopOrder(final String orderId) {
        if (orderId == null) {
            return;
        }
        // Confirmation dialog.
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(Ui.text(this, "Stop Order?", 16.0f, R.color.text, true));
        TextView msg = Ui.text(this, "This will stop the windows for order " + orderId + ". Other orders keep running.", 13.0f, R.color.muted, false);
        msg.setLineSpacing(0.0f, 1.2f);
        LinearLayout.LayoutParams msgLp = new LinearLayout.LayoutParams(-1, -2);
        msgLp.topMargin = Ui.dp(this, 8.0f);
        box.addView(msg, msgLp);
        final android.app.Dialog[] holder = new android.app.Dialog[1];
        TextView cancel = Ui.textButton(this, "Cancel", R.color.muted);
        cancel.setOnClickListener(v -> { if (holder[0] != null) holder[0].dismiss(); });
        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(-1, -2);
        cancelLp.topMargin = Ui.dp(this, 10.0f);
        box.addView(cancel, cancelLp);
        TextView confirm = Ui.textButton(this, "Stop", R.color.danger);
        confirm.setOnClickListener(v -> {
            doStopOrder(orderId);
            if (holder[0] != null) holder[0].dismiss();
        });
        LinearLayout.LayoutParams confirmLp = new LinearLayout.LayoutParams(-1, -2);
        confirmLp.topMargin = Ui.dp(this, 8.0f);
        box.addView(confirm, confirmLp);
        holder[0] = Ui.modal(this, box);
    }

    private void doStopOrder(final String orderId) {
        // Mark all windows belonging to this order as done/stopped.
        boolean anyStopped = false;
        for (DeskWindow win : new ArrayList<>(this.windows)) {
            if (win.run && win.linkId != null && win.linkId.equals(orderId) && !win.runDone) {
                win.runDone = true;
                win.runFailed = "stopped";
                addRunRow(win, "Stopped", "Manually stopped.");
                releaseRunSlot(win);
                anyStopped = true;
            }
        }
        if (anyStopped) {
            checkBatch();
            refreshTaskbar();
        }
        // Update pending order status.
        PendingOrderStore.PendingOrder o = PendingOrderStore.find(this, orderId);
        if (o != null && !PendingOrderStore.STATUS_COMPLETED.equals(o.status)) {
            PendingOrderStore.markFinished(this, orderId, o.opened, o.failed);
            refreshOrders();
        }
        // Mark matching unfinished history entry as finished.
        OrderHistory.markFinished(this, orderId, o == null ? 0 : o.opened, o == null ? 0 : o.failed);
        refreshHistory();
        Toast.makeText(this, "Order " + orderId + " stopped.", Toast.LENGTH_SHORT).show();
    }

    private String statusText(String status) {
        if (PendingOrderStore.STATUS_PENDING.equals(status)) return "Pending";
        if (PendingOrderStore.STATUS_STARTED.equals(status)) return "Started";
        if (PendingOrderStore.STATUS_COMPLETED.equals(status)) return "Completed";
        if (PendingOrderStore.STATUS_CANCELLED.equals(status)) return "Cancelled";
        return status;
    }

    /** Start the order from the form: read link + quantity, create pending order, launch the run. */
    private void startCurrentOrder() {
        String link = linkField == null ? null : linkField.getText().toString().trim();
        if (link == null || link.isEmpty()) {
            showLinkHint("Paste a Facebook page link first.");
            Toast.makeText(this, "Paste a Facebook page link first.", Toast.LENGTH_LONG).show();
            return;
        }
        if (!link.startsWith("http://") && !link.startsWith("https://")) {
            showLinkHint("Link must start with http:// or https://");
            Toast.makeText(this, "Link must start with http:// or https://", Toast.LENGTH_LONG).show();
            return;
        }
        hideLinkHint();
        int quantity = 0;
        if (qtyField != null) {
            String s = qtyField.getText().toString().trim();
            if (!s.isEmpty()) {
                try {
                    quantity = Integer.parseInt(s);
                } catch (NumberFormatException ignored) {
                    quantity = 0;
                }
            }
        }
        List<Account> pool = new ArrayList<>();
        for (Account a : OwnPages.list(this)) {
            if (a.signedIn()) {
                pool.add(a);
            }
        }
        if (pool.isEmpty()) {
            Toast.makeText(this, "No signed-in page to run. Check the accounts first.", Toast.LENGTH_SHORT).show();
            return;
        }
        int want = quantity > 0 ? quantity : pool.size();
        List<Account> chosen = new ArrayList<>();
        for (int i = 0; i < pool.size() && chosen.size() < want; i++) {
            chosen.add(pool.get(i));
        }
        if (chosen.isEmpty()) {
            Toast.makeText(this, "No eligible pages for this order.", Toast.LENGTH_SHORT).show();
            return;
        }
        String orderId = PendingOrderStore.add(this, "Bangladeshi Followers", link, quantity);
        PendingOrderStore.PendingOrder o = PendingOrderStore.find(this, orderId);
        // Only commit the order as started once the run is actually queued. If startRun returns
        // false (no desktop, or no eligible accounts), the pending order is removed so it is not
        // left stuck in "started" state.
        boolean started = startRun(o.id, chosen, link, quantity);
        if (!started) {
            PendingOrderStore.remove(this, orderId);
            Toast.makeText(this, "Could not start the run. Try again.", Toast.LENGTH_SHORT).show();
            refreshOrders();
            return;
        }
        PendingOrderStore.markStarted(this, o.id, quantity, idsOf(chosen));
        OrderHistory.create(this, o.id, o.service, link, "", quantity);
        linkField.setText("");
        qtyField.setText("");
        refreshOrders();
        refreshHistory();
        int windows = chosen.size();
        Toast.makeText(this, "Opening " + windows + " window" + (windows == 1 ? "" : "s") + " for this order...", Toast.LENGTH_LONG).show();
    }

    private void showLinkHint(String msg) {
        if (linkHint != null) {
            linkHint.setText(msg);
            linkHint.setVisibility(View.VISIBLE);
        }
    }

    private void hideLinkHint() {
        if (linkHint != null) {
            linkHint.setVisibility(View.GONE);
        }
    }

    /** Start a pending order card: pick eligible signed-in pages and launch the run. */
    private void startPendingOrder(final PendingOrderStore.PendingOrder o) {
        List<Account> pool = new ArrayList<>();
        for (Account a : OwnPages.list(this)) {
            if (a.signedIn()) {
                pool.add(a);
            }
        }
        if (pool.isEmpty()) {
            Toast.makeText(this, "No signed-in page to run. Check the accounts first.", Toast.LENGTH_SHORT).show();
            return;
        }
        int want = o.quantity > 0 ? o.quantity : pool.size();
        List<Account> chosen = new ArrayList<>();
        for (int i = 0; i < pool.size() && chosen.size() < want; i++) {
            chosen.add(pool.get(i));
        }
        if (chosen.isEmpty()) {
            Toast.makeText(this, "No eligible pages for this order.", Toast.LENGTH_SHORT).show();
            return;
        }
        // Only commit the order as started once the run is actually queued. If startRun returns
        // false (no desktop, or no eligible accounts), the pending order is removed so it is not
        // left stuck in "started" state.
        boolean started = startRun(o.id, chosen, o.link, o.atOnce);
        if (!started) {
            PendingOrderStore.remove(this, o.id);
            Toast.makeText(this, "Could not start the run. Try again.", Toast.LENGTH_SHORT).show();
            refreshOrders();
            return;
        }
        PendingOrderStore.markStarted(this, o.id, o.atOnce, idsOf(chosen));
        OrderHistory.create(this, o.id, o.service, o.link, "", o.quantity);
        refreshOrders();
        refreshHistory();
        int windows = chosen.size();
        Toast.makeText(this, "Opening " + windows + " window" + (windows == 1 ? "" : "s") + " for this order...", Toast.LENGTH_LONG).show();
    }

    private List<String> idsOf(List<Account> accounts) {
        List<String> ids = new ArrayList<>();
        for (Account a : accounts) {
            ids.add(a.id);
        }
        return ids;
    }


    /** Scales the run dock with the real landscape area, keeping it slim on every screen size. */
    private void fitRunDock(LinearLayout dock, int widthPx, int heightPx) {
        if (widthPx <= 0 || heightPx <= 0 || dock.getChildCount() < 4) {
            return;
        }
        float density = getResources().getDisplayMetrics().density;
        float widthDp = widthPx / density;
        float heightDp = heightPx / density;
        float scale = Math.max(0.85f, Math.min(1.0f, Math.min(widthDp / 760.0f, heightDp / 44.0f)));
        int horizontal = Ui.dp(this, 8.0f * scale);
        int vertical = Ui.dp(this, 3.0f * scale);
        dock.setPadding(horizontal, vertical, horizontal, vertical);

        View live = dock.getChildAt(0);
        if (live instanceof LinearLayout) {
            LinearLayout liveRow = (LinearLayout) live;
            for (int i = 0; i < liveRow.getChildCount(); i++) {
                View child = liveRow.getChildAt(i);
                if (child instanceof TextView) {
                    ((TextView) child).setTextSize(10.0f * scale);
                } else if (i == 0) {
                    LinearLayout.LayoutParams dot = (LinearLayout.LayoutParams) child.getLayoutParams();
                    int size = Ui.dp(this, 6.0f * scale);
                    dot.width = size;
                    dot.height = size;
                    child.setLayoutParams(dot);
                }
            }
        }

        View statsView = dock.getChildAt(1);
        if (statsView instanceof LinearLayout) {
            LinearLayout stats = (LinearLayout) statsView;
            for (int i = 0; i < stats.getChildCount(); i++) {
                View rowView = stats.getChildAt(i);
                if (!(rowView instanceof LinearLayout)) {
                    continue;
                }
                LinearLayout row = (LinearLayout) rowView;
                for (int j = 0; j < row.getChildCount(); j++) {
                    View child = row.getChildAt(j);
                    if (child instanceof TextView) {
                        ((TextView) child).setTextSize((j == 2 ? 12.0f : 10.5f) * scale);
                    } else if (j == 0) {
                        LinearLayout.LayoutParams dot = (LinearLayout.LayoutParams) child.getLayoutParams();
                        int size = Ui.dp(this, 4.0f * scale);
                        dot.width = size;
                        dot.height = size;
                        child.setLayoutParams(dot);
                    }
                }
            }
        }

        for (int i = 2; i < dock.getChildCount(); i++) {
            View child = dock.getChildAt(i);
            if (!(child instanceof TextView)) {
                continue;
            }
            TextView button = (TextView) child;
            float baseWidth = i == 2 ? 72.0f : (i == 3 ? 70.0f : 72.0f);
            int width = Ui.dp(this, baseWidth * scale);
            int height = Ui.dp(this, 34.0f * scale);
            ViewGroup.LayoutParams old = button.getLayoutParams();
            if (old instanceof LinearLayout.LayoutParams) {
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) old;
                lp.width = width;
                lp.height = height;
                lp.leftMargin = i == 2 ? 0 : Ui.dp(this, 4.0f * scale);
                button.setLayoutParams(lp);
            }
            button.setTextSize(11.0f * scale);
            int pad = Ui.dp(this, 4.0f * scale);
            button.setPadding(pad, 0, pad, 0);
        }
    }

    /** Small text-only control used by the low-profile bottom dock. */
    private View dockTextButton(String label, View.OnClickListener listener) {
        TextView button = new TextView(this);
        button.setText(label);
        button.setSingleLine(true);
        button.setGravity(Gravity.CENTER);
        button.setTextSize(11.0f);
        button.setTypeface(null, android.graphics.Typeface.BOLD);
        button.setTextColor(Ui.color(this, R.color.text));
        button.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 6), 0);
        button.setBackground(Ui.ripple(this, Ui.shape(Ui.color(this, R.color.chip), Ui.dp(this, 8)), 8));
        button.setOnClickListener(v -> {
            Haptics.click(v);
            listener.onClick(v);
        });
        return button;
    }

    /** One line of the control panel: a coloured dot, the label and the number on the right. */
    private TextView statRow(LinearLayout parent, String label, int color) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        View dot = new View(this);
        dot.setBackground(Ui.shape(color, Ui.dp(this, 3.0f)));
        row.addView(dot, new LinearLayout.LayoutParams(Ui.dp(this, 4.0f), Ui.dp(this, 4.0f)));
        TextView name = new TextView(this);
        name.setText(label);
        name.setTextSize(10.5f);
        name.setTextColor(Ui.color(this, R.color.text));
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(-2, -2);
        nameLp.leftMargin = Ui.dp(this, 3.0f);
        nameLp.rightMargin = Ui.dp(this, 2.0f);
        row.addView(name, nameLp);
        TextView value = new TextView(this);
        value.setText("0");
        value.setTextSize(12.0f);
        value.setTypeface(null, android.graphics.Typeface.BOLD);
        value.setTextColor(color);
        row.addView(value, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1.0f);
        lp.rightMargin = Ui.dp(this, 2.0f);
        parent.addView(row, lp);
        return value;
    }

    private View actionButton(int iconRes, CharSequence text, View.OnClickListener listener) {
        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(Ui.dp(this, 12.0f), 0, Ui.dp(this, 12.0f), 0);
        pill.setBackground(Ui.shape(Ui.color(this, R.color.chip), Ui.dp(this, 12.0f)));
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setImageTintList(ColorStateList.valueOf(Ui.color(this, R.color.text)));
        pill.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 18.0f), Ui.dp(this, 18.0f)));
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextColor(Ui.color(this, R.color.text));
        label.setTextSize(13.0f);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(-2, -2);
        labelParams.leftMargin = Ui.dp(this, 10.0f);
        pill.addView(label, labelParams);
        pill.setClickable(true);
        pill.setOnClickListener(v -> {
            Haptics.click(v);
            listener.onClick(v);
        });
        return pill;
    }

    private LinearLayout.LayoutParams pillParams() {
        return pillParams(this.sideScale);
    }

    private LinearLayout.LayoutParams pillParams(float scale) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, Ui.dp(this, 42.0f * scale));
        params.bottomMargin = Ui.dp(this, 6.0f * scale);
        return params;
    }

    /** Last time the low-memory warning was shown, so it does not repeat every refresh while memory stays low. */
    private long lastMemoryWarningAt;
    private static final long MEMORY_WARNING_COOLDOWN_MS = 30000L;

    /** Warns once in a while, instead of silently slowing down or crashing, when the device is genuinely short on memory. */
    private void checkMemoryPressure() {
        if (runWindowCount() == 0) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - this.lastMemoryWarningAt < MEMORY_WARNING_COOLDOWN_MS) {
            return;
        }
        if (Popups.memoryLow(this)) {
            this.lastMemoryWarningAt = now;
            Toast.makeText(this,
                    "This phone is low on memory with " + runWindowCount()
                            + " windows open. Consider lowering \"Open at once\" for this run.",
                    Toast.LENGTH_LONG).show();
        }
    }

    /** Refreshes the run counts, each window's strip, and the run controls in the left rail. */
    private void refreshTaskbar() {
        checkMemoryPressure();
        // Running counts the open run windows; done and failed come from this run's report rows, so they
        // stay visible after the windows have closed.
        int running = 0;
        boolean anyMinimized = false;
        int index = 0;
        for (final DeskWindow win : this.windows) {
            index++;
            if (win.run && !win.runDone) {
                running++;
            }
            if (win.minimized && win.run) {
                anyMinimized = true;
            }
            paintStatusStrip(win, index);
        }
        if (followingCount < 0L) {
            followingCount = Prefs.followingDone(this);
        }
        if (this.statRunning != null) {
            this.statRunning.setText(String.valueOf(running));
            this.statQueued.setText(String.valueOf(this.runQueue.size() + this.opening));
            this.statFollowing.setText(String.valueOf(followingCount));
        }
        if (this.restoreButton != null) {
            this.restoreButton.setVisibility(anyMinimized ? View.VISIBLE : View.GONE);
        }
        if (this.runBox != null) {
            boolean show = this.activeLinkId != null || !this.windows.isEmpty() || !runRows.isEmpty();
            if (show && this.runBox.getVisibility() != View.VISIBLE) {
                this.runBox.setAlpha(0f);
                this.runBox.setTranslationY(-Ui.dp(this, 14.0f));
                this.runBox.setVisibility(View.VISIBLE);
                this.runBox.animate().alpha(1f).translationY(0f).setDuration(220L)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
                this.desk.post(this::tile);
            } else if (!show) {
                this.runBox.setVisibility(View.GONE);
                this.desk.post(this::tile);
            }
            if (show) this.runBox.bringToFront();
        }
    }

    /** Brings every minimised window back. */
    private void restoreAll() {
        for (DeskWindow win : new ArrayList<>(this.windows)) {
            if (win.minimized) {
                focus(win);
            }
        }
    }

    /** The strip across the top of an account window: its number and its run state, like a task card. */
    private void paintStatusStrip(DeskWindow win, int index) {
        if (win.statusView == null) {
            return;
        }
        String status = win.run ? runStatus(win) : "";
        String reason = win.runFailed != null ? "  ·  " + reasonText(win.runFailed) : "";
        int statusColor;
        if ("Failed".equals(status)) {
            statusColor = 0xFFFCA5A5;
        } else if ("Done".equals(status)) {
            statusColor = 0xFF86EFAC;
        } else if ("Stopping".equals(status)) {
            statusColor = 0xFFFDBA74;
        } else {
            statusColor = 0xFF93C5FD;
        }
        String head = "Agent " + (win.agentNo > 0 ? win.agentNo : index);
        String tail = "  " + status + reason;
        android.text.SpannableString text = new android.text.SpannableString(head + tail);
        text.setSpan(new android.text.style.ForegroundColorSpan(0xFFFFFFFF), 0, head.length(), 0);
        text.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0, head.length(), 0);
        text.setSpan(new android.text.style.ForegroundColorSpan(statusColor), head.length(), head.length() + tail.length(), 0);
        text.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), head.length(), head.length() + tail.length(), 0);
        win.statusView.setText(text);
    }

        /** The run state of a page window: Running, Stopping, Done, or Failed with its reason. */
    private String runStatus(DeskWindow win) {
        if (win.runFailed != null) {
            return "Failed";
        }
        if (win.slotWaiting) {
            return win.slotHasRun ? "Done" : "Queued";
        }
        if (win.runDone) {
            return "Done";
        }
        return this.stopping ? "Stopping" : "Running";
    }

    /**
     * Stop all: the run's windows that are open finish their page (a Follow or a stated problem), then close.
     * Nothing new opens after them, and runs waiting their turn are dropped. Nothing is closed in the middle.
     */
    private void stopAll() {
        if (this.activeLinkId == null) {
            Toast.makeText(this, "No run is going on.", Toast.LENGTH_SHORT).show();
            return;
        }
        this.stopping = true;
        if (this.runPumpTask != null) {
            this.desk.removeCallbacks(this.runPumpTask);
            this.runPumpTask = null;
        }
        this.runQueue.clear();
        List<PendingRun> queued = new ArrayList<>(this.linkQueue);
        this.linkQueue.clear();
        for (PendingRun run : queued) {
            finishLink(run.linkId);
        }
        refreshTaskbar();
        // With nothing open the run ends now; otherwise it ends when its open windows have finished.
        completeIfIdle();
        if (this.activeLinkId != null) {
            Toast.makeText(this, "Stopping. Open windows will finish, then nothing new will open.", Toast.LENGTH_LONG).show();
        }
    }

    // ---- Windows ----------------------------------------------------------

    private void openApp(App app) {
        DeskWindow existing = find(app.type);
        if (existing != null) {
            if (app.tab != null && !app.tab.equals(existing.app.tab)) {
                // The Accounts and Pages views share one activity, but remain separate desktop destinations.
                removeWindow(existing);
            } else {
                focus(existing);
                return;
            }
        }
        openWindow(app);
    }

    private DeskWindow find(Class<?> type) {
        for (DeskWindow win : this.windows) {
            if (win.app.type == type) {
                return win;
            }
        }
        return null;
    }

    private void openWindow(App app) {
        // Only one main screen is open at a time: the previous one is removed when another is opened.
        for (DeskWindow w : new ArrayList<>(this.windows)) {
            if (!w.run && w.accountId == null && w.app.type != app.type) {
                removeWindow(w);
            }
        }
        Intent intent = new Intent(this, app.type);
        if (app.tab != null) {
            intent.putExtra("tab", app.tab);
        }
        openWindowWith(app, intent, getString(app.titleRes));
    }

    private DeskWindow openWindowWith(App app, Intent intent, CharSequence windowTitle) {
        String id = "win" + (++this.sequence);
        intent.putExtra("winId", id);
        Window window = this.manager.startActivity(id, intent);
        if (window == null) {
            // The window's activity did not start (it may have finished at once): nothing to show, nothing to track.
            return null;
        }
        View content = window.getDecorView();
        ViewGroup oldParent = (ViewGroup) content.getParent();
        if (oldParent != null) {
            oldParent.removeView(content);
        }

        final FrameLayout root = new FrameLayout(this);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable border = Ui.shape(Ui.color(this, R.color.surface), Ui.dp(this, 14.0f));
        border.setStroke(Ui.dp(this, 1.0f), Ui.color(this, R.color.outline_strong));
        column.setBackground(border);
        column.setClipToOutline(true);

        final TextView title = new TextView(this);
        title.setText(windowTitle);
        boolean accountWindow = intent.hasExtra("accountId");
        title.setTextColor(Ui.color(this, accountWindow ? R.color.primary_text : R.color.text));
        title.setTextSize(14.0f);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setSingleLine(true);
        title.setGravity(Gravity.CENTER_VERTICAL);
        // Account windows use the same restrained warm accent as the rest of the workspace.
        title.setBackground(Ui.shape(Ui.color(this, accountWindow ? R.color.primary_light : R.color.chip), 0.0f));
        title.setPadding(Ui.dp(this, 10.0f), 0, Ui.dp(this, 6.0f), 0);
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(title, new LinearLayout.LayoutParams(0, -1, 1.0f));

        final FrameLayout frame = new FrameLayout(this) {
            @Override
            public boolean onInterceptTouchEvent(MotionEvent ev) {
                // Any touch on the window brings it to the front, whatever the screen does with it.
                if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    focusFrom(this);
                }
                return false;
            }
        };
        frame.addView(content, new FrameLayout.LayoutParams(-1, -1));

        if (intent.hasExtra("accountId")) {
            // Account windows get the flag button: marks the page as having a problem.
            bar.addView(windowButton(R.drawable.ic_flag, false, new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    DeskWindow win = findById(root);
                    if (win != null && win.accountId != null) {
                        flagAccount(win.accountId);
                        if (win.run) {
                            // A problem page is flagged and closed; the batch goes on without it.
                            removeWindow(win);
                        }
                    }
                }
            }), new LinearLayout.LayoutParams(Ui.dp(this, WIN_SLOT_DP), -1));
        }
        if (accountWindow) {
            bar.addView(windowButton(R.drawable.ic_refresh, false, new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    DeskWindow win = findById(root);
                    if (win != null) {
                        reloadWindow(win);
                    }
                }
            }), new LinearLayout.LayoutParams(Ui.dp(this, WIN_SLOT_DP), -1));
        }
        // Main screens have no minimise or close buttons: opening another screen replaces them.
        // Account windows keep both.
        if (accountWindow) {
            bar.addView(windowButton(R.drawable.ic_minimize, false, new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    DeskWindow win = findById(root);
                    if (win != null) {
                        minimize(win);
                    }
                }
            }), new LinearLayout.LayoutParams(Ui.dp(this, WIN_SLOT_DP), -1));
            bar.addView(windowButton(R.drawable.ic_close, true, new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    DeskWindow win = findById(root);
                    if (win != null) {
                        removeWindow(win);
                    }
                }
            }), new LinearLayout.LayoutParams(Ui.dp(this, WIN_SLOT_DP), -1));
        }
        bar.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View view) {
                DeskWindow win = findById(root);
                if (win != null) {
                    showWindowMenu(win, view);
                }
                return true;
            }
        });
        bar.setLayoutParams(new LinearLayout.LayoutParams(-1, Ui.dp(this, 40.0f)));
        if (accountWindow) {
            // Account windows have no title bar: the page's own header is shown in full. The three
            // buttons float as a small pill at the bottom-right corner of the card.
            title.setVisibility(View.GONE);
            bar.setBackground(Ui.shape(android.graphics.Color.argb(200, 10, 14, 22), Ui.dp(this, 14.0f)));
            bar.setPadding(Ui.dp(this, 4.0f), 0, Ui.dp(this, 4.0f), 0);
            FrameLayout.LayoutParams pill = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, Ui.dp(this, 32.0f), Gravity.BOTTOM | Gravity.END);
            pill.setMargins(0, 0, Ui.dp(this, 8.0f), Ui.dp(this, 8.0f));
            bar.setLayoutParams(pill);
        }

        if (!accountWindow && !"order".equals(app.tab)) {
            // The Dashboard has no title bar of its own: its heading is inside the page.
            column.addView(bar, new LinearLayout.LayoutParams(-1, Ui.dp(this, 40.0f)));
        }
        column.addView(frame, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        root.addView(column, new FrameLayout.LayoutParams(-1, -1));
        TextView strip = null;
        if (accountWindow) {
            root.addView(bar);
            // The buttons always match the window: they grow with it and shrink with it.
            root.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override
                public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                    if (r - l != or - ol || b - t != ob - ot) {
                        fitWindowButtons(bar, r - l, b - t);
                    }
                }
            });
            strip = new TextView(this);
            strip.setSingleLine(true);
            strip.setEllipsize(TextUtils.TruncateAt.END);
            strip.setTextSize(9.0f);
            strip.setTypeface(null, android.graphics.Typeface.BOLD);
            strip.setGravity(Gravity.CENTER_VERTICAL);
            strip.setBackground(Ui.shape(android.graphics.Color.argb(240, 8, 12, 20), Ui.dp(this, 6.0f)));
            FrameLayout.LayoutParams stripParams = new FrameLayout.LayoutParams(-2, Ui.dp(this, 16.0f), Gravity.TOP | Gravity.START);
            stripParams.setMargins(Ui.dp(this, 3.0f), Ui.dp(this, 3.0f), 0, 0);
            root.addView(strip, stripParams);
            final TextView label = strip;
            root.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override
                public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                    if (r - l != or - ol || b - t != ob - ot) {
                        fitAgentLabel(label, r - l, b - t);
                    }
                }
            });
        }

        DeskWindow win = new DeskWindow(app, id, ++this.slotSeq, root, frame, bar);
        win.statusView = strip;
        win.title = windowTitle;
        win.intent = intent;
        // Identify browser windows before the first layout pass, so their WebViews are never
        // repeatedly resized during an entry animation.
        win.accountId = accountWindow ? intent.getStringExtra("accountId") : null;
        this.windows.add(win);
        this.desk.addView(root, new FrameLayout.LayoutParams(0, 0));
        // Embedded browser windows appear at their final bounds: scaling them while their
        // WebView is starting makes first touch coordinates and rendering feel unstable.
        root.setAlpha(1f);
        root.setScaleX(1f);
        root.setScaleY(1f);
        focus(win);
        tile();
        return win;
    }


    /** Destroys and relaunches the embedded activity in place: a true reload, not a soft refresh. */
    private void reloadWindow(DeskWindow win) {
        if (win.intent == null) {
            return;
        }
        this.manager.destroyActivity(win.id, true);
        Window window = this.manager.startActivity(win.id, win.intent);
        if (window == null) {
            return;
        }
        View content = window.getDecorView();
        ViewGroup oldParent = (ViewGroup) content.getParent();
        if (oldParent != null) {
            oldParent.removeView(content);
        }
        win.frame.removeAllViews();
        win.frame.addView(content, new FrameLayout.LayoutParams(-1, -1));
    }

    /** Long-press on a window's title bar: the settings that apply to this one window. */
    private void showWindowMenu(final DeskWindow win, View anchor) {
        final Account account = win.accountId != null ? AccountStore.get(this).find(win.accountId) : null;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(Ui.text(this, "Window options", 19.0f, R.color.text, true));
        final android.app.Dialog[] holder = new android.app.Dialog[1];
        Runnable dismiss = () -> { if (holder[0] != null) holder[0].dismiss(); };
        TextView reloadBtn = Ui.tonalButton(this, "Reload");
        reloadBtn.setOnClickListener(v -> { reloadWindow(win); dismiss.run(); });
        LinearLayout.LayoutParams reloadLp = new LinearLayout.LayoutParams(-1, -2);
        reloadLp.topMargin = Ui.dp(this, 10.0f);
        box.addView(reloadBtn, reloadLp);
        if (account != null) {
            TextView renameBtn = Ui.tonalButton(this, "Rename");
            renameBtn.setOnClickListener(v -> { Dialogs.rename(this, account, false, null); dismiss.run(); });
            LinearLayout.LayoutParams renameLp = new LinearLayout.LayoutParams(-1, -2);
            renameLp.topMargin = Ui.dp(this, 8.0f);
            box.addView(renameBtn, renameLp);
            TextView credBtn = Ui.tonalButton(this, "Credentials");
            credBtn.setOnClickListener(v -> { askCredentials(account); dismiss.run(); });
            LinearLayout.LayoutParams credLp = new LinearLayout.LayoutParams(-1, -2);
            credLp.topMargin = Ui.dp(this, 8.0f);
            box.addView(credBtn, credLp);
        }
        TextView closeBtn = Ui.primaryButton(this, "Close", R.color.danger);
        closeBtn.setOnClickListener(v -> { removeWindow(win); dismiss.run(); });
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(-1, -2);
        closeLp.topMargin = Ui.dp(this, 10.0f);
        box.addView(closeBtn, closeLp);
        holder[0] = Ui.modal(this, box);
    }

    private Account pendingCredentials;
    private static final int REQ_CREDENTIALS = 92;

    /**
     * ID, phone, email and password are sensitive: the details open only after the phone itself
     * confirms it is the owner (fingerprint, face, PIN or pattern), same as on the accounts list.
     */
    private void askCredentials(Account account) {
        android.app.KeyguardManager keyguard = (android.app.KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        if (keyguard == null || !keyguard.isDeviceSecure()) {
            Ui.toast(this, R.string.credentials_need_lock);
            return;
        }
        Intent intent = keyguard.createConfirmDeviceCredentialIntent(
                getString(R.string.credentials_auth_title), getString(R.string.credentials_auth_desc));
        if (intent == null) {
            Ui.toast(this, R.string.credentials_need_lock);
            return;
        }
        this.pendingCredentials = account;
        try {
            startActivityForResult(intent, REQ_CREDENTIALS);
        } catch (Exception e) {
            this.pendingCredentials = null;
        }
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_CREDENTIALS) {
            Account account = this.pendingCredentials;
            this.pendingCredentials = null;
            if (resultCode == RESULT_OK && account != null) {
                Dialogs.credentials(this, account, null);
            }
        }
    }

    /** A visible, easy-to-hit title-bar button: an icon on its own round chip, not a bare dim glyph. */
    /** A small press response: the control sinks slightly while touched and springs back. Clicks still work. */
    private void pressFeedback(final View view) {
        view.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, android.view.MotionEvent event) {
                int action = event.getActionMasked();
                if (action == android.view.MotionEvent.ACTION_DOWN) {
                    v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(90).start();
                } else if (action == android.view.MotionEvent.ACTION_UP || action == android.view.MotionEvent.ACTION_CANCEL) {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(180).start();
                }
                return false;
            }
        });
    }

    /**
     * Sizes the bottom buttons of an account window to the window: a wider window gets bigger
     * buttons, a narrower one smaller buttons. Each button keeps a small gap from its neighbours.
     */
    /** The Agent title and its control pill scale from both dimensions of the window card. */
    private void fitAgentLabel(TextView label, int windowWidth, int windowHeight) {
        if (windowWidth <= 0 || windowHeight <= 0) {
            return;
        }
        float density = getResources().getDisplayMetrics().density;
        float widthDp = windowWidth / density;
        float heightDp = windowHeight / density;
        float scale = Math.max(0.42f, Math.min(1.18f,
                Math.min(widthDp / 155.0f, heightDp / 190.0f)));
        float textSize = Math.max(6.2f, Math.min(12.0f, 10.0f * scale));
        int height = Ui.dp(this, Math.max(12.0f, Math.min(22.0f, 18.0f * scale)));
        int horizontal = Ui.dp(this, Math.max(2.0f, 4.0f * scale));
        int inset = Ui.dp(this, Math.max(2.0f, 4.0f * scale));
        int maxWidth = Math.max(Ui.dp(this, 32.0f), windowWidth - inset * 2);
        label.setTextSize(textSize);
        label.setPadding(horizontal, 0, horizontal, 0);
        label.setMaxWidth(maxWidth);
        ViewGroup.LayoutParams current = label.getLayoutParams();
        if (current instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) current;
            lp.height = height;
            lp.setMargins(inset, inset, 0, 0);
            label.setLayoutParams(lp);
        }
    }

    /** Fits the four window controls to the smaller of the card width and its height. */
    private void fitWindowButtons(LinearLayout bar, int windowWidth, int windowHeight) {
        int slots = Math.max(1, bar.getChildCount());
        float density = getResources().getDisplayMetrics().density;
        float widthDp = windowWidth / density;
        float heightDp = windowHeight / density;
        float scale = Math.max(0.42f, Math.min(1.18f,
                Math.min(widthDp / 155.0f, heightDp / 190.0f)));
        int available = Math.max(Ui.dp(this, 12.0f), windowWidth - Ui.dp(this, 6.0f));
        int preferred = Ui.dp(this, 34.0f * scale);
        int fitWidth = Math.max(Ui.dp(this, 12.0f), available / (slots + 1));
        int unit = Math.max(Ui.dp(this, 12.0f), Math.min(preferred, fitWidth));
        int gap = Math.max(Ui.dp(this, 1.0f), Math.min(Ui.dp(this, 2.5f), unit / 12));
        int pad = Math.max(Ui.dp(this, 2.0f), unit / 4);
        int radius = Math.max(Ui.dp(this, 4.0f), unit / 3);
        for (int i = 0; i < bar.getChildCount(); i++) {
            View slot = bar.getChildAt(i);
            if (!(slot instanceof FrameLayout)) {
                continue;
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(unit, unit);
            lp.setMargins(gap, 0, gap, 0);
            lp.gravity = Gravity.CENTER_VERTICAL;
            slot.setLayoutParams(lp);
            slot.setPadding(0, 0, 0, 0);
            View icon = ((FrameLayout) slot).getChildAt(0);
            if (icon instanceof ImageView) {
                ImageView button = (ImageView) icon;
                button.setLayoutParams(new FrameLayout.LayoutParams(unit, unit));
                button.setPadding(pad, pad, pad, pad);
                button.setBackground(Ui.shape(
                        Ui.color(this, Boolean.TRUE.equals(button.getTag())
                                ? R.color.danger : R.color.chip), radius));
            }
        }
        ViewGroup.LayoutParams current = bar.getLayoutParams();
        if (current instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams pill = (FrameLayout.LayoutParams) current;
            pill.height = unit + Ui.dp(this, 3.0f);
            pill.setMargins(0, 0, gap * 2, gap * 2);
            bar.setLayoutParams(pill);
        }
        bar.setBackground(Ui.shape(android.graphics.Color.argb(205, 10, 14, 22),
                Math.max(Ui.dp(this, 5.0f), unit / 2)));
        bar.setPadding(0, 0, 0, 0);
    }

    private View windowButton(int iconRes, boolean danger, View.OnClickListener listener) {
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(Ui.dp(this, 2.0f), Ui.dp(this, 2.0f), Ui.dp(this, 2.0f), Ui.dp(this, 2.0f));
        ImageView button = new ImageView(this);
        button.setImageResource(iconRes);
        button.setTag(Boolean.valueOf(danger));
        button.setImageTintList(ColorStateList.valueOf(Ui.color(this, danger ? R.color.on_primary : R.color.text)));
        button.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        int pad = Ui.dp(this, 9.0f);
        button.setPadding(pad, pad, pad, pad);
        button.setBackground(Ui.shape(Ui.color(this, danger ? R.color.danger : R.color.chip), Ui.dp(this, 10.0f)));
        button.setClickable(true);
        button.setOnClickListener(listener);
        pressFeedback(button);
        wrap.addView(button, new FrameLayout.LayoutParams(Ui.dp(this, WIN_BUTTON_DP), Ui.dp(this, WIN_BUTTON_DP)));
        return wrap;
    }

    /** Finds the window a root view belongs to (the buttons are created before the window object exists). */
    private DeskWindow findById(FrameLayout root) {
        for (DeskWindow win : this.windows) {
            if (win.root == root) {
                return win;
            }
        }
        return null;
    }

    /** Looks up the window that owns a frame by walking up to its root. */
    private void focusFrom(View frame) {
        View node = frame;
        while (node != null && node.getParent() != this.desk) {
            node = node.getParent() instanceof View ? (View) node.getParent() : null;
        }
        if (node instanceof FrameLayout) {
            DeskWindow win = findById((FrameLayout) node);
            if (win != null) {
                focus(win);
            }
        }
    }

    private static final App ACCOUNT_APP = new App(AccountWebActivity.class, 0, null, R.drawable.ic_s_user);

    /** A run window whose page has no Follow button: the page is flagged and the window closes. */
    static void flagRunWindow(final String winId, final String accountId, final String reason, final int runGeneration) {
        final DesktopActivity desk = current;
        if (desk == null) {
            return;
        }
        desk.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                for (DeskWindow win : new ArrayList<>(desk.windows)) {
                    if (win.id.equals(winId) && accountId != null && accountId.equals(win.accountId)
                            && win.runGeneration == runGeneration) {
                        if (win.runDone) {
                            return;
                        }
                        win.runDone = true;
                        win.runFailed = reason;
                        addRunRow(win, "Flagged", reasonText(reason));
                        if (accountId != null && "login".equals(reason)) {
                            AccountStore.get(desk).markLoginRequired(accountId);
                            desk.closeSiblingRunWindowsForOwner(accountId, win.id);
                        } else if ("checkpoint".equals(reason) && accountId != null) {
                            AccountStore.get(desk).setLocked(accountId, true);
                            desk.closeSiblingRunWindowsForOwner(accountId, win.id);
                            desk.flagAccount(accountId);
                        } else {
                            desk.flagAccount(accountId);
                        }
                        Toast.makeText(desk, "Page flagged: " + reasonText(reason), Toast.LENGTH_SHORT).show();
                        if (!desk.retryPass && win.run && accountId != null
                                && !"login".equals(reason) && !"checkpoint".equals(reason)) {
                            desk.retryFlagged.add(accountId);
                        }
                        desk.removeWindow(win);
                        return;
                    }
                }
            }
        });
    }

    /** Called by the current Activity in a frame when its page is done. */
    static void finishRunWindow(final String winId, final String result, final String accountId,
                                final int runGeneration) {
        final DesktopActivity desk = current;
        if (desk == null) {
            return;
        }
        desk.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                for (DeskWindow win : new ArrayList<>(desk.windows)) {
                    if (win.id.equals(winId) && accountId != null && accountId.equals(win.accountId)
                            && win.runGeneration == runGeneration) {
                        if (win.runDone) {
                            return;
                        }
                        // The window stays until every window of its batch is done, then the batch closes together.
                        win.runDone = true;
                        desk.noButtonInRow = 0;
                        boolean unfollowed = win.linkId != null && win.linkId.startsWith(RunStore.UNFOLLOW_PREFIX);
                        addRunRow(win, unfollowed ? "Unfollowed" : "Followed", "");
                        if (!unfollowed) {
                            if (followingCount < 0L) {
                                followingCount = Prefs.followingDone(desk);
                            }
                            followingCount++;
                            Prefs.setFollowingDone(desk, followingCount);
                        }
                        if (win.linkId != null && win.accountId != null) {
                            final android.content.Context app = desk.getApplicationContext();
                            final String link = win.linkId;
                            final String account = win.accountId;
                            BgWork.run(() -> {
                                if (link.startsWith(RunStore.UNFOLLOW_PREFIX)) {
                                    // Unfollowed: the page can follow this link again.
                                    String base = link.substring(RunStore.UNFOLLOW_PREFIX.length());
                                    OpenedStore.remove(app, base, account);
                                    RunStore.forgetFollow(app, base, account);
                                    return;
                                }
                                OpenedStore.add(app, link, Collections.singletonList(account));
                                RunStore.recordFollow(app, link, account);
                                // A page that followed is healthy: a flag from an earlier skip is lifted.
                                Account followed = AccountStore.get(app).find(account);
                                if (followed != null && followed.flagged) {
                                    AccountStore.get(app).setFlagged(account, false);
                                }
                            });
                        }
                        desk.checkBatch();
                        desk.refreshTaskbar();
                        return;
                    }
                }
            }
        });
    }

    /** A run window that ended without a Follow (login, error, no confirmation). Not counted; the batch goes on. */
    static void failRunWindow(final String winId, final String reason, final String accountId,
                              final int runGeneration) {
        final DesktopActivity desk = current;
        if (desk == null) {
            return;
        }
        desk.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                for (DeskWindow win : new ArrayList<>(desk.windows)) {
                    if (win.id.equals(winId) && accountId != null && accountId.equals(win.accountId)
                            && win.runGeneration == runGeneration) {
                        if (win.runDone) {
                            return;
                        }
                        win.runDone = true;
                        win.runFailed = reason;
                        addRunRow(win, "Not followed", reasonText(reason));
                        if (!desk.retryPass && win.accountId != null) {
                            desk.retryFailed.add(win.accountId);
                        }
                        Toast.makeText(desk, "Not followed: " + reasonText(reason), Toast.LENGTH_SHORT).show();
                        boolean noButton = "wrong-page".equals(reason) || "notfound".equals(reason);
                        desk.noButtonInRow = noButton ? desk.noButtonInRow + 1 : 0;
                        if (desk.noButtonInRow >= 3 && !desk.stopping) {
                            // Three pages in a row saw no button: stop, instead of opening every page on this link.
                            desk.stopping = true;
                            desk.runQueue.clear();
                            desk.retryFailed.clear();
                            Toast.makeText(desk, "No Follow button on this link. The run is stopping.", Toast.LENGTH_LONG).show();
                        }
                        desk.checkBatch();
                        desk.refreshTaskbar();
                        return;
                    }
                }
            }
        });
    }

    /** Plain words for a reason, shown in the window list and in notices. */
    static String reasonText(String reason) {
        if (reason == null) {
            return "unknown";
        }
        if ("blocked".equals(reason)) {
            return "Facebook blocked the action or asks to confirm identity";
        }
        if ("timeout".equals(reason)) {
            return "the page took too long";
        }
        switch (reason) {
            case "wrong-page":
            case "notfound":
                return "a page without the Follow button opened";
            case "login":
                return "sign-in is needed";
            case "checkpoint":
                return "Facebook asked for a security check";
            case "error":
                return "Facebook showed an error";
            case "covered":
                return "the Follow button is covered";
            case "timeout":
                return "the page took too long";
            case "not-confirmed":
                return "Follow was not confirmed";
            case "still-following":
                return "Unfollow was not confirmed: the page still shows Following";
            case "unverified":
                return "Unfollow was not confirmed";
            case "update-disabled":
                return "Update stayed disabled after choosing Unfollow";
            case "no-unfollow-option":
                return "the Unfollow option did not appear";
            case "suspended":
                return "Facebook suspended this page (flagged)";
            default:
                return reason;
        }
    }

    /**
     * Moves a window to its layout bounds. When the window is already on screen it glides there, so the
     * other windows slide to make room instead of jumping.
     */
    private void applyBounds(final DeskWindow win) {
        // Animation re-lays out each window's page every frame, so it is used only for a few windows.
        // Resizing a live WebView on every animation frame is expensive and can shift page
        // hit targets. Browser windows always jump directly to their final, stable bounds.
        boolean animate = Ui.motionOn() && win.accountId == null && win.shownW > 0 && !win.removed
                && this.windows.size() <= ANIMATE_MAX_WINDOWS
                && win.root.getParent() != null && win.root.getVisibility() == View.VISIBLE;
        if (win.boundsAnimator != null) {
            win.boundsAnimator.cancel();
            win.boundsAnimator = null;
        }
        if (!animate) {
            showBounds(win, win.x, win.y, win.w, win.h);
            return;
        }
        final int fx = win.shownX;
        final int fy = win.shownY;
        final int fw = win.shownW;
        final int fh = win.shownH;
        final int tx = win.x;
        final int ty = win.y;
        final int tw = win.w;
        final int th = win.h;
        if (fx == tx && fy == ty && fw == tw && fh == th) {
            return;
        }
        android.animation.ValueAnimator animator = android.animation.ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(220L);
        animator.setInterpolator(new android.view.animation.DecelerateInterpolator());
        animator.addUpdateListener(anim -> {
            float t = (Float) anim.getAnimatedValue();
            showBounds(win, mix(fx, tx, t), mix(fy, ty, t), mix(fw, tw, t), mix(fh, th, t));
        });
        win.boundsAnimator = animator;
        animator.start();
    }

    private static int mix(int from, int to, float t) {
        return Math.round(from + (to - from) * t);
    }

    private void showBounds(DeskWindow win, int x, int y, int w, int h) {
        int width = Math.max(1, w);
        int height = Math.max(1, h);
        ViewGroup.LayoutParams current = win.root.getLayoutParams();
        if (win.shownX == x && win.shownY == y && win.shownW == width && win.shownH == height
                && current instanceof FrameLayout.LayoutParams
                && current.width == width && current.height == height) {
            return;
        }
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(width, height);
        params.leftMargin = x;
        params.topMargin = y;
        win.root.setLayoutParams(params);
        win.shownX = x;
        win.shownY = y;
        win.shownW = width;
        win.shownH = height;
    }

    /**
     * Lays the open windows out side by side, in the order they were opened. Each one is a phone-shaped
     * card. The row is centred; when the cards would not all fit, every card shrinks by the same amount.
     */
    /** Landscape proportion of a main screen window (New order, Accounts, Settings, ...). */
    private static final float BIG_RATIO = 1.6f;
    /** Windows glide between places only when there are this many windows or fewer. */
    private static final int ANIMATE_MAX_WINDOWS = 6;

    /**
     * Lays the open windows out. Main screens (New order, Accounts, Settings, ...) are large landscape
     * windows on the left. Account windows are phone-shaped cards in a row on the right, in the order
     * they were opened. When there are many, the cards shrink so that all of them stay visible.
     */
    private void tile() {
        boolean sideways = false;
        int navMin = Ui.dp(this, NAV_DP);
        int ctlMin = 0;
        int dockH = this.runBox != null && this.runBox.getVisibility() == View.VISIBLE ? this.runBox.getMeasuredHeight() : 0;
        int deskH = Math.max(1, this.desk.getHeight() - dockH);
        // Sideways, the window area can use everything the side panels do not need at their smallest.
        int deskW = sideways ? this.canvasView.getWidth() - navMin - ctlMin : this.desk.getWidth();
        if (deskW <= 0 || deskH <= 0) {
            return;
        }
        int runNow = runWindowCount();
        if (runNow > 0 && this.lastRunCount == 0) {
            // Pages started: they take the whole display and the menu closes to its slim rail.
            for (DeskWindow win : this.windows) {
                if (!win.run && !win.minimized) {
                    win.minimized = true;
                    win.root.setVisibility(View.GONE);
                }
            }
        } else if (runNow == 0 && this.lastRunCount > 0 && this.activeLinkId == null && !this.reportPending) {
            // The run is over and its report is closed: the Dashboard comes back.
            boolean back = false;
            for (DeskWindow win : this.windows) {
                if (!win.run && win.minimized) {
                    win.minimized = false;
                    win.root.setVisibility(View.VISIBLE);
                    back = true;
                }
            }
            if (!back && find(MainActivity.class) == null) {
                this.desk.post(() -> openApp(APPS[0]));
            }
        }
        // Between two batches of one run there is no window for a moment: the run is still going.
        if (runNow > 0 || this.activeLinkId == null) {
            this.lastRunCount = runNow;
        }
        List<DeskWindow> apps = new ArrayList<>();
        List<DeskWindow> runs = new ArrayList<>();
        for (DeskWindow win : this.windows) {
            if (!win.minimized) {
                (win.run ? runs : apps).add(win);
            }
        }
        // Controls are docked below the running windows; they do not occupy a side rail.
        Collections.sort(apps, (a, b) -> a.slot - b.slot);
        Collections.sort(runs, (a, b) -> a.slot - b.slot);

        int margin = Ui.dp(this, 12.0f);
        int gap = Ui.dp(this, 8.0f);
        int availW = Math.max(1, deskW - 2 * margin);
        int availH = Math.max(1, deskH - 2 * margin);
        boolean both = !apps.isEmpty() && !runs.isEmpty();
        int runsW = runs.isEmpty() ? 0 : (both ? (int) (availW * 0.38f) : availW);
        int appsW = availW - (both ? runsW + gap : runsW);
        int runsX = margin + (both ? appsW + gap : 0);

        tileMain(apps, margin, margin, Math.max(1, appsW), availH, gap);
        tileCards(runs, runsX, margin, Math.max(1, runsW), availH, gap);
        // No side rail is used in the desktop layout.
    }

    /**
     * Sets the window area to the width it uses. The side panels keep their compact width.
     */
    /** Main screens: one fills the area; several share it in a grid, each kept landscape. */
    private void tileMain(List<DeskWindow> list, int x0, int y0, int w, int h, int gap) {
        int n = list.size();
        if (n == 0) {
            return;
        }
        if (n == 1) {
            place(list.get(0), x0, y0, w, h);
            return;
        }
        int cols = n <= 4 ? 2 : 3;
        int rows = (n + cols - 1) / cols;
        int cellW = Math.max(1, (w - (cols - 1) * gap) / cols);
        int cellH = Math.max(1, (h - (rows - 1) * gap) / rows);
        for (int i = 0; i < n; i++) {
            int r = i / cols;
            int c = i % cols;
            int fw = cellW;
            int fh = Math.round(fw / BIG_RATIO);
            if (fh > cellH) {
                fh = cellH;
                fw = Math.round(fh * BIG_RATIO);
            }
            int x = x0 + c * (cellW + gap) + (cellW - fw) / 2;
            int y = y0 + r * (cellH + gap) + (cellH - fh) / 2;
            place(list.get(i), x, y, fw, fh);
        }
    }

    /**
     * Account windows: phone-shaped cards in a grid that fills the area. The number of columns is chosen
     * so that the cards are as large as possible; rows fill from the top, each row centred.
     */
    private void tileCards(List<DeskWindow> list, int x0, int y0, int w, int h, int gap) {
        int n = list.size();
        if (n == 0) {
            lastTileN = 0;
            lastTileCardW = 0;
            lastTileCardH = 0;
            lastTileCols = 1;
            return;
        }
        // Recalculate card size only when the count grew (new windows opened). When a window
        // closes, the remaining windows keep their size so nothing suddenly expands.
        boolean grew = n > lastTileN || lastTileCardW == 0 || lastTileCardH == 0;
        int cols;
        int cardW;
        int cardH;
        if (grew) {
            double target = CARD_W_RATIO / CARD_H_RATIO;
            int bestCols = 1;
            double bestScore = Double.MAX_VALUE;
            for (int c = 1; c <= n; c++) {
                int rows = (n + c - 1) / c;
                double cellW = (w - (c - 1) * gap) / (double) c;
                double cellH = (h - (rows - 1) * gap) / (double) rows;
                if (cellW <= 0 || cellH <= 0) {
                    continue;
                }
                double score = Math.abs(Math.log((cellW / cellH) / target));
                if (score < bestScore) {
                    bestScore = score;
                    bestCols = c;
                }
            }
            cols = bestCols;
            int rows = (n + cols - 1) / cols;
            cardW = Math.max(1, (w - (cols - 1) * gap) / cols);
            cardH = Math.max(1, (h - (rows - 1) * gap) / rows);
            lastTileCols = cols;
            lastTileCardW = cardW;
            lastTileCardH = cardH;
            lastTileN = n;
        } else {
            cols = lastTileCols;
            cardW = lastTileCardW;
            cardH = lastTileCardH;
        }
        int rows = (n + cols - 1) / cols;
        for (int r = 0; r < rows; r++) {
            int inRow = Math.min(cols, n - r * cols);
            int rowW = inRow * cardW + (inRow - 1) * gap;
            int startX = x0 + Math.max(0, (w - rowW) / 2);
            int y = y0 + r * (cardH + gap);
            for (int c = 0; c < inRow; c++) {
                place(list.get(r * cols + c), startX + c * (cardW + gap), y, cardW, cardH);
            }
        }
    }

    private void place(DeskWindow win, int x, int y, int w, int h) {
        win.x = x;
        win.y = y;
        win.w = w;
        win.h = h;
        applyBounds(win);
    }

    /** Brings a window to the front of the focus order and to the top of the stack. */
    private void focus(DeskWindow win) {
        if (win.minimized) {
            win.minimized = false;
            win.root.setVisibility(View.VISIBLE);
            resumeIfAccountWindow(win);
            tile();
        }
        this.windows.remove(win);
        this.windows.add(win);
        win.root.bringToFront();
        this.desk.invalidate();
        refreshTaskbar();
    }

    private void minimize(DeskWindow win) {
        win.minimized = true;
        win.root.setVisibility(View.GONE);
        suspendIfAccountWindow(win);
        tile();
        refreshTaskbar();
    }

    /** Pauses an off-screen account window's WebView (rendering and JS timers), keeping its session and page state. */
    private void suspendIfAccountWindow(DeskWindow win) {
        if (win.accountId == null) {
            return;
        }
        Activity activity = this.manager.getActivity(win.id);
        if (activity instanceof AccountWebActivity) {
            ((AccountWebActivity) activity).suspend();
        }
    }

    /** Resumes an account window's WebView after it comes back on screen. */
    private void resumeIfAccountWindow(DeskWindow win) {
        if (win.accountId == null) {
            return;
        }
        Activity activity = this.manager.getActivity(win.id);
        if (activity instanceof AccountWebActivity) {
            ((AccountWebActivity) activity).resume();
        }
    }

    private void removeWindow(DeskWindow win) {
        if (win.run) {
            if (!win.runDone) {
                win.runDone = true;
                win.runFailed = "closed";
                addRunRow(win, "Not followed", "The frame was closed manually.");
            }
            releaseRunSlot(win);
            if (!this.closingBatch) {
                checkBatch();
            }
            refreshTaskbar();
            updateKeepAwake();
            return;
        }
        removeWindowNow(win);
    }

    /** Removes the fixed frame grid only after the entire run/report transition is complete. */
    private void clearRunSlots() {
        // Reset tiling memory so a new run sizes its windows fresh instead of reusing old dimensions.
        lastTileCols = 1;
        lastTileCardW = 0;
        lastTileCardH = 0;
        lastTileN = 0;
        for (DeskWindow win : new ArrayList<>(this.windows)) {
            if (win.run) {
                removeWindowNow(win);
            }
        }
    }

    private void removeWindowNow(final DeskWindow win) {
        if (win.removed) {
            // Already closed: closing twice must not destroy the page twice.
            return;
        }
        win.removed = true;
        // The window leaves the layout at once (the others slide over), while its picture fades out.
        this.windows.remove(win);
        tile();
        refreshTaskbar();
        updateKeepAwake();
        // Destroy browser windows immediately so their WebView renderers can release memory before
        // the next queued page starts. Decorative fade animations are kept for non-browser app panels.
        if (win.run || win.accountId != null || win.root.getParent() == null || win.minimized || !Ui.motionOn()) {
            finishRemoval(win);
            return;
        }
        win.root.animate().alpha(0f).scaleX(0.94f).scaleY(0.94f).setDuration(150L)
                .setInterpolator(new android.view.animation.AccelerateInterpolator())
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        finishRemoval(win);
                    }
                }).start();
    }

    private void finishRemoval(DeskWindow win) {
        // When the desktop itself is closing, its manager already destroyed every window.
        if (isFinishing() || isDestroyed()) {
            return;
        }
        this.manager.destroyActivity(win.id, true);
        this.desk.removeView(win.root);
    }

    /** Closes every other live run window owned by the same login after that login needs repair. */
    private void closeSiblingRunWindowsForOwner(String sourceId, String exceptWinId) {
        List<Account> all = AccountStore.get(this).all();
        Account source = AccountStore.byId(all, sourceId);
        if (source == null) {
            return;
        }
        String ownerId = source.isPage() && source.parentId != null ? source.parentId : source.id;
        boolean wasClosingBatch = this.closingBatch;
        this.closingBatch = true;
        for (DeskWindow other : new ArrayList<>(this.windows)) {
            if (!other.run || other.accountId == null || other.id.equals(exceptWinId)) {
                continue;
            }
            Account candidate = AccountStore.byId(all, other.accountId);
            if (candidate == null) {
                continue;
            }
            String candidateOwner = candidate.isPage() && candidate.parentId != null
                    ? candidate.parentId : candidate.id;
            if (ownerId.equals(candidateOwner)) {
                other.runDone = true;
                other.runFailed = "login";
                addRunRow(other, "Moved to Repair", "Sign-in is needed for this account.");
                releaseRunSlot(other);
            }
        }
        this.closingBatch = wasClosingBatch;
    }

    /** Marks the account's page as having a problem, the same as the flag button of the floating windows did. */
    private void flagAccount(String accountId) {
        Account account = AccountStore.get(this).find(accountId);
        if (account == null || !account.isPage() || account.pageId == null || account.pageId.equals(account.userId)) {
            Toast.makeText(this, R.string.flag_need_saved, Toast.LENGTH_SHORT).show();
            return;
        }
        AccountStore.get(this).setFlagged(account.id, true);
        android.content.ClipboardManager clipboard = (android.content.ClipboardManager) getSystemService("clipboard");
        if (clipboard != null) {
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Page ID", account.pageId));
        }
        Toast.makeText(this, getString(R.string.page_id_copied, account.pageId), Toast.LENGTH_SHORT).show();
    }

    /** While any run window is open the phone stays awake, so the run is not interrupted. */
    private void updateKeepAwake() {
        if (this.activeLinkId != null || runWindowCount() > 0) {
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    /** The focused window that is not minimised, or null. */
    private DeskWindow topVisible() {
        for (int i = this.windows.size() - 1; i >= 0; i--) {
            DeskWindow win = this.windows.get(i);
            if (!win.minimized) {
                return win;
            }
        }
        return null;
    }

    private LinearLayout.LayoutParams lp(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(Ui.dp(this, l), Ui.dp(this, t), Ui.dp(this, r), Ui.dp(this, b));
        return p;
    }
}