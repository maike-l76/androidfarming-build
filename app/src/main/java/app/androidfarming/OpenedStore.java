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
    static Set<String> opened(Context c, String linkId) {
        Set<String> all = saved(c, linkId);
        for (RunStore.Run run : RunStore.all(c)) {
            if (linkId.equals(run.linkId)) {
                all.addAll(run.opened);
            }
        }
        return all;
    }

    /** Pages (the same list as New Order) that this link has not opened yet. */
    static List<Account> pending(Context c, String linkId) {
        Set<String> done = opened(c, linkId);
        List<Account> out = new ArrayList<>();
        for (Account a : OwnPages.list(c)) {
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
