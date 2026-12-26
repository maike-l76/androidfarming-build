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
        // Flagged pages have a problem: they are kept in the Flagged group and are not opened by runs.
        for (Account a : all) {
            // A disabled account keeps its pages closed: they never enter a run.
            if (a.plat() == Platform.FACEBOOK && !a.isPage() && !a.disabled && !a.locked) {
                for (Account p : all) {
                    if (p.plat() == Platform.FACEBOOK && p.isPage() && !p.flagged && a.id.equals(p.parentId) && !out.contains(p)) {
                        out.add(p);
                    }
                }
            }
        }
        for (Account a : all) {
            if (a.plat() == Platform.FACEBOOK && a.isPage() && !a.flagged && !out.contains(a) && !closed(all, a)) {
                out.add(a);
            }
        }
        return out;
    }

    /** The page's account is disabled or locked, so the page must not open. */
    private static boolean closed(List<Account> all, Account page) {
        Account parent = page.parentId == null ? null : AccountStore.byId(all, page.parentId);
        return parent != null && (parent.disabled || parent.locked);
    }

    /** Every Facebook page, flagged ones too: what a Restart can take, so no skipped page is ever lost. */
    static List<Account> listAll(Context c) {
        List<Account> out = list(c);
        List<Account> all = AccountStore.get(c).all();
        for (Account a : all) {
            if (a.plat() == Platform.FACEBOOK && a.isPage() && a.flagged && !out.contains(a) && !closed(all, a)) {
                out.add(a);
            }
        }
        return out;
    }

    /**
     * Kept for callers that count skipped pages. Emergency safe only stops new pages being added under a
     * profile: its existing pages keep working and are opened by runs as normal, so nothing is skipped.
     */
    static boolean ownerLimited(List<Account> all, Account page) {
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
