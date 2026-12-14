package app.androidfarming;

import android.content.Context;
import java.util.ArrayList;
import java.util.List;

/**
 * The Facebook pages an own-service run can open, counted as the Work Place always counted them:
 * the pages of each personal profile, plus pages that have no profile. Personal profiles themselves
 * are not pages. Every screen (New Order, Restart, History) uses this one list, so the numbers agree.
 */
final class OwnPages {
    private OwnPages() {
    }

    static List<Account> list(Context c) {
        List<Account> all = AccountStore.get(c).all();
        List<Account> out = new ArrayList<>();
        for (Account a : all) {
            if (a.plat() == Platform.FACEBOOK && !a.isPage()) {
                for (Account p : all) {
                    if (a.limitedSince <= 0 && p.plat() == Platform.FACEBOOK && p.isPage() && a.id.equals(p.parentId) && !out.contains(p)) {
                        out.add(p);
                    }
                }
            }
        }
        for (Account a : all) {
            if (a.plat() == Platform.FACEBOOK && a.isPage() && !out.contains(a) && !ownerLimited(all, a)) {
                out.add(a);
            }
        }
        return out;
    }

    /** True when the profile that owns this page was marked as limited by Facebook: its pages are not opened. */
    static boolean ownerLimited(List<Account> all, Account page) {
        if (page.parentId == null) {
            return false;
        }
        for (Account a : all) {
            if (page.parentId.equals(a.id)) {
                return a.limitedSince > 0;
            }
        }
        return false;
    }

    /** Pages left out of runs because the profile that owns them is marked limited. */
    static int limitedPageCount(Context c) {
        List<Account> all = AccountStore.get(c).all();
        int n = 0;
        for (Account a : all) {
            if (a.plat() == Platform.FACEBOOK && a.isPage() && ownerLimited(all, a)) {
                n++;
            }
        }
        return n;
    }

    /** How many of the given pages are signed in. Pages that are not signed in are skipped when a run opens them. */
    static int signedInCount(List<Account> pages) {
        int n = 0;
        for (Account a : pages) {
            if (a.signedIn()) {
                n++;
            }
        }
        return n;
    }
}
