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
                    if (p.plat() == Platform.FACEBOOK && p.isPage() && a.id.equals(p.parentId) && !out.contains(p)) {
                        out.add(p);
                    }
                }
            }
        }
        for (Account a : all) {
            if (a.plat() == Platform.FACEBOOK && a.isPage() && !out.contains(a)) {
                out.add(a);
            }
        }
        return out;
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
