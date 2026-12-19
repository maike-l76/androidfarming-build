package app.androidfarming;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/* loaded from: classes.dex */
final class Prefs {
    private static final String DATA_SAVER = "data_saver";
    private static final String FLOAT_PAUSED = "float_paused";
    private static final String HELD_LINKS = "held_links";
    private static final String DESKTOP_MODE = "desktop_mode";
    private static final String FILE = "settings";
    private static final String FLOAT_MAX = "float_max";
    private static final String FOLLOW_MODE = "follow_mode";
    private static final String LANG = "lang";
    private static final String MARKED = "marked_pages";
    private static final String POP_H = "popup_h_dp";
    private static final String POP_W = "popup_w_dp";
    private static final String PRELOAD_MAX = "preload_max";
    private static final String SECURE = "secure_screen";
    private static final String LANDSCAPE = "landscape_mode";
    private static final String TAB = "home_tab";
    private static final String TOUR_SEEN = "tour_seen";

    private Prefs() {
    }

    private static SharedPreferences sp(Context context) {
        return context.getSharedPreferences(FILE, 4);
    }

    public static String lang(Context context) {
        return "en";
    }

    public static void setLang(Context context, String str) {
        sp(context).edit().putString(LANG, str).apply();
    }

    public static boolean vibration(Context context) {
        return sp(context).getBoolean("vibration", true);
    }

    public static void setVibration(Context context, boolean z) {
        sp(context).edit().putBoolean("vibration", z).apply();
    }

    public static boolean dataSaver(Context context) {
        return sp(context).getBoolean(DATA_SAVER, false);
    }

    public static void setDataSaver(Context context, boolean z) {
        sp(context).edit().putBoolean(DATA_SAVER, z).apply();
    }

    /**
     * Work Places' target links held back by the user: their waiting pages are not opened until resumed.
     * Backed by {@link FloatState}, not SharedPreferences: the floating windows each run in their own
     * process, and SharedPreferences does not keep every process's cached copy in sync.
     */
    public static Set<String> heldLinks(Context context) {
        return FloatState.heldLinks(context);
    }

    /** The window that is on top of the others (its slot number), 0 when none. */
    public static void setFrontSlot(Context context, int slot) {
        FloatState.setFrontSlot(context, slot);
    }

    public static int frontSlot(Context context) {
        return FloatState.frontSlot(context);
    }

    /** The link whose window is open for this account. Kept per account, so two links never mix up their windows. */
    public static void setAccountLink(Context context, String accountId, String linkId) {
        FloatState.setAccountLink(context, accountId, linkId);
    }

    public static String accountLink(Context context, String accountId) {
        return FloatState.accountLink(context, accountId);
    }

    /** The link a floating window (slot) was opened for. The window keeps taking pages of that link only. */
    public static void setSlotLink(Context context, int slot, String linkId) {
        FloatState.setSlotLink(context, slot, linkId);
    }

    public static String slotLink(Context context, int slot) {
        return FloatState.slotLink(context, slot);
    }

    /** True after the user closed the control panel; it comes back when the next window opens. */
    /** Compact: every window is a small card in the grid, even when it is the only one on screen. */
    public static void setCompact(Context context, boolean on) {
        sp(context).edit().putBoolean("windows_compact", on).apply();
    }

    public static boolean compact(Context context) {
        return sp(context).getBoolean("windows_compact", false);
    }

    public static void setPanelClosed(Context context, boolean closed) {
        FloatState.setPanelClosed(context, closed);
    }

    public static boolean panelClosed(Context context) {
        return FloatState.panelClosed(context);
    }

    public static boolean isLinkHeld(Context context, String id) {
        return FloatState.isLinkHeld(context, id);
    }

    /** Accounts whose page was set aside in this run of a link (redirect loop, Follow not found): not reopened until a new run starts. */
    public static Set<String> asideIds(Context context, String linkId) {
        return FloatState.asideIds(context, linkId);
    }

    public static void addAside(Context context, String linkId, String accountId) {
        FloatState.addAside(context, linkId, accountId);
    }

    public static void clearAside(Context context, String linkId) {
        FloatState.clearAside(context, linkId);
    }

    /** Forgets the failed tries of every page of a link, so each unfinished page gets a fresh start. */
    public static void clearTries(Context context, String linkId) {
        String prefix = "try|" + linkId + "|";
        SharedPreferences prefs = sp(context);
        SharedPreferences.Editor editor = prefs.edit();
        for (String key : prefs.getAll().keySet()) {
            if (key.startsWith(prefix)) {
                editor.remove(key);
            }
        }
        editor.commit();
    }

    /** How many pages in a row of this link hit the redirect loop. */
    /** Counts one more failed try of a page (link + account) and returns the number of tries so far. */
    public static int bumpTry(Context context, String linkId, String accountId) {
        String key = "try|" + linkId + "|" + accountId;
        int n = sp(context).getInt(key, 0) + 1;
        sp(context).edit().putInt(key, n).commit();
        return n;
    }

    public static int asideStreak(Context context, String linkId) {
        return FloatState.asideStreak(context, linkId);
    }

    public static void setAsideStreak(Context context, String linkId, int n) {
        FloatState.setAsideStreak(context, linkId, n);
    }

    public static void setLinkHeld(Context context, String id, boolean held) {
        FloatState.setLinkHeld(context, id, held);
    }

    public static void setFloatPaused(Context context, boolean z) {
        sp(context).edit().putBoolean(FLOAT_PAUSED, z).commit();
    }

    /** Takes the next order number (1, 2, 3 …) and saves the counter. Never gives the same number twice. */
    public static synchronized int takeOrderNumber(Context context) {
        int next = sp(context).getInt("order_seq", 0) + 1;
        sp(context).edit().putInt("order_seq", next).commit();
        return next;
    }

    /** Windows of one link that were stopped (their pages go back to waiting until Restart). */
    public static Set<String> stoppedIds(Context context, String linkId) {
        return new HashSet(sp(context).getStringSet("stopped_" + linkId, new HashSet()));
    }

    public static void setStoppedIds(Context context, String linkId, Set<String> ids) {
        sp(context).edit().putStringSet("stopped_" + linkId, new HashSet(ids)).commit();
    }

    /** Restart with "only the stopped ones": this link opens only these pages, other links are not affected. */
    public static String focusLink(Context context) {
        return FloatState.focusLink(context);
    }

    public static Set<String> focusIds(Context context) {
        return FloatState.focusIds(context);
    }

    public static void setFocus(Context context, String linkId, Set<String> ids) {
        FloatState.setFocus(context, linkId, ids);
    }

    public static void clearFocus(Context context) {
        FloatState.clearFocus(context);
    }

    /** Accounts whose stopped window continues from its last page when it starts again (set by Restart). */
    public static void addResumeIds(Context context, Set<String> ids) {
        FloatState.addResumeIds(context, ids);
    }

    /** True once per account: the window is starting after a Restart and should resume. */
    public static boolean consumeResume(Context context, String id) {
        return FloatState.consumeResume(context, id);
    }

    /** One floating window at a time: the next window waits until the current one has finished. */
    public static void setGate(Context context, String owner, long until) {
        FloatState.setGate(context, owner, until);
    }

    public static String gateOwner(Context context) {
        return FloatState.gateOwner(context);
    }

    public static boolean gateActive(Context context) {
        return FloatState.gateActive(context);
    }

    /** Releases the start gap at once, so a window that closes lets the next one open right away. */
    public static void clearGateAll(Context context) {
        FloatState.clearGateAll(context);
    }

    /** Where the control panel was last dragged to (-1 = not placed yet). */
    public static void setPanelPos(Context context, int x, int y) {
        sp(context).edit().putInt("panel_x", x).putInt("panel_y", y).commit();
    }

    public static int panelX(Context context) {
        return sp(context).getInt("panel_x", -1);
    }

    public static int panelY(Context context) {
        return sp(context).getInt("panel_y", -1);
    }

    public static void clearGate(Context context, String owner) {
        FloatState.clearGate(context, owner);
    }

    public static void setQueue(Context context, String ids, String url, String run, boolean hold) {
        FloatState.setQueue(context, ids, url, run, hold);
    }

    public static String queueIds(Context context) {
        return FloatState.queueIds(context);
    }

    public static void setQueueIds(Context context, String ids) {
        FloatState.setQueueIds(context, ids);
    }

    public static String queueUrl(Context context) {
        return FloatState.queueUrl(context);
    }

    public static String queueRun(Context context) {
        return FloatState.queueRun(context);
    }

    public static boolean queueHold(Context context) {
        return FloatState.queueHold(context);
    }

    public static String resumeUrl(Context context, String id) {
        return FloatState.resumeUrl(context, id);
    }

    public static void setResumeUrl(Context context, String id, String url) {
        FloatState.setResumeUrl(context, id, url);
    }

    /** The whole app always uses the desktop website; there is no mobile version to choose. */
    public static boolean desktopMode(Context context) {
        return true;
    }

    public static void setDesktopMode(Context context, boolean z) {
        // Always desktop: nothing to store.
    }

    public static void setTourSeen(Context context, boolean z) {
        sp(context).edit().putBoolean(TOUR_SEEN, z).apply();
    }

    /** Landscape (like a game, the default) or normal (upright) mode. */
    public static boolean landscape(Context context) {
        return sp(context).getBoolean(LANDSCAPE, true);
    }

    public static void setLandscape(Context context, boolean z) {
        // commit(), not apply(): the app restarts straight after this, and the new mode must be on disk first.
        sp(context).edit().putBoolean(LANDSCAPE, z).commit();
    }

    public static boolean secureScreen(Context context) {
        return sp(context).getBoolean(SECURE, true);
    }

    public static void setSecureScreen(Context context, boolean z) {
        sp(context).edit().putBoolean(SECURE, z).apply();
    }

    public static int popupW(Context context) {
        return sp(context).getInt(POP_W, 0);
    }

    public static int popupH(Context context) {
        return sp(context).getInt(POP_H, 0);
    }

    public static void setPopupSize(Context context, int i, int i2) {
        sp(context).edit().putInt(POP_W, i).putInt(POP_H, i2).apply();
    }

    public static String tab(Context context) {
        return sp(context).getString(TAB, "all");
    }

    public static void setTab(Context context, String str) {
        sp(context).edit().putString(TAB, str).apply();
    }

    public static int floatMax(Context context) {
        if (!sp(context).contains(FLOAT_MAX)) {
            return defaultFloatMax(context);
        }
        return Math.max(1, Math.min(16, sp(context).getInt(FLOAT_MAX, 3)));
    }

    /** Bigger screens get more floating windows by default. The user can always change it. */
    static int defaultFloatMax(Context context) {
        int smallestWidthDp = context.getResources().getConfiguration().smallestScreenWidthDp;
        if (smallestWidthDp >= 840) {
            return 10; // tablet
        }
        if (smallestWidthDp >= 600) {
            return 6; // large tablet or landscape phone
        }
        return 5; // phone
    }

    public static int preloadMax(Context context) {
        return Math.max(0, Math.min(15, sp(context).getInt(PRELOAD_MAX, 2)));
    }

    public static void setPreloadMax(Context context, int i) {
        sp(context).edit().putInt(PRELOAD_MAX, Math.max(0, Math.min(15, i))).commit();
    }

    /** The Follow / close speed: 0 Fast (default), 1 Normal, 2 Slow. */
    public static int followMode(Context context) {
        return Math.max(0, Math.min(2, sp(context).getInt(FOLLOW_MODE, 0)));
    }

    public static void setFollowMode(Context context, int mode) {
        sp(context).edit().putInt(FOLLOW_MODE, Math.max(0, Math.min(2, mode))).commit();
    }

    public static void setFloatMax(Context context, int i) {
        sp(context).edit().putInt(FLOAT_MAX, Math.max(1, Math.min(16, i))).commit();
    }

    public static Set<String> marked(Context context) {
        return new HashSet(sp(context).getStringSet(MARKED, new HashSet()));
    }

    public static void setMarked(Context context, String str, boolean z) {
        Set<String> marked = marked(context);
        if (z) {
            marked.add(str);
        } else {
            marked.remove(str);
        }
        sp(context).edit().putStringSet(MARKED, marked).commit();
    }

    public static void retainMarked(Context context, Collection<String> collection) {
        Set<String> marked = marked(context);
        if (marked.retainAll(collection)) {
            sp(context).edit().putStringSet(MARKED, marked).commit();
        }
    }
}
