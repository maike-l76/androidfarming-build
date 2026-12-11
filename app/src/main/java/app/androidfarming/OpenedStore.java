package app.androidfarming;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Pages already opened for each link. Kept across runs, so a restart only opens the pages that are left. */
final class OpenedStore {
    private static final String PREFS = "opened_pages";

    private OpenedStore() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, 0);
    }

    /** Account ids saved for this link by earlier runs. */
    static synchronized Set<String> saved(Context c, String linkId) {
        Set<String> s = prefs(c).getStringSet(linkId, null);
        return s == null ? new HashSet<String>() : new HashSet<String>(s);
    }

    static synchronized void add(Context c, String linkId, Collection<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        Set<String> s = saved(c, linkId);
        s.addAll(ids);
        prefs(c).edit().putStringSet(linkId, s).commit();
    }

    /** Every account already opened for this link: the saved ones plus those of its current run. */
    /** Pages whose window was closed for this link. Pages that are only claimed or open now are not included. */
    static Set<String> finishedFor(Context c, String linkId) {
        return new HashSet<>(saved(c, linkId));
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
        return pending(linkId, opened(c, linkId), OwnPages.list(c));
    }

    /** Same as pending(), using data the caller already read. Reads no files and no accounts itself. */
    static List<Account> pending(String linkId, Set<String> done, List<Account> pages) {
        List<Account> out = new ArrayList<>();
        for (Account a : pages) {
            if (!done.contains(a.id)) {
                out.add(a);
            }
        }
        return out;
    }

    /** Forgets which pages this link opened, so a Reset opens them all again from the beginning. */
    static synchronized void reset(Context c, String linkId) {
        prefs(c).edit().remove(linkId).commit();
    }
}
