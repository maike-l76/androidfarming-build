package app.androidfarming;

import java.util.ArrayList;
import java.util.List;

/**
 * The two sections of the accounts list. Membership follows the account's state: an account with
 * 15 or more pages is a server; a limited or problem account is in the safe area.
 */
public final class Servers {
    /** An account that reaches this many pages moves to the servers section. */
    public static final int PAGE_LIMIT = 15;
    public static final String SAFE_AREA = "Safe area";
    public static final String SERVER_PREFIX = "Server ";
    /** Filter keys for the two section buttons on the accounts list. */
    public static final String FILTER_SERVERS = "__servers__";
    public static final String FILTER_SAFE = "__safe__";
    public static final String FILTER_DISABLED = "__disabled__";

    /** The server account opened from the Servers area. Only its pages may open a window. */
    public static volatile String serverSession;

    private Servers() {
    }

    public static boolean isSection(String filter) {
        return FILTER_SERVERS.equals(filter) || FILTER_SAFE.equals(filter) || FILTER_DISABLED.equals(filter);
    }

    /** A disabled personal account: its own section, its pages stay closed until it is enabled again. */
    public static boolean isDisabled(Account a) {
        return a.disabled && !a.isPage();
    }

    /** How many pages belong to the account with this id. */
    public static int pagesIn(List<Account> all, String accountId) {
        int n = 0;
        for (Account a : all) {
            if (a.isPage() && accountId != null && accountId.equals(a.parentId)) {
                n++;
            }
        }
        return n;
    }

    /** A server: an account that has reached the page limit, or that was put on a server by hand. */
    public static boolean isServer(List<Account> all, Account a) {
        if (a.isPage() || a.disabled) {
            return false;
        }
        // The automatic 15-page rule takes priority over an old manual "remove from server" flag.
        if (pagesIn(all, a.id) >= PAGE_LIMIT) {
            return true;
        }
        return !a.offServer && a.group != null && a.group.startsWith(SERVER_PREFIX);
    }

    /** The safe area: a limited or problem account that is not a server. */
    public static boolean isSafe(List<Account> all, Account a) {
        if (a.isPage() || isServer(all, a)) {
            return false;
        }
        return !isDisabled(a) && (a.limitedSince > 0 || SAFE_AREA.equals(a.group));
    }

    /** The accounts that belong to one section. */
    public static List<Account> members(List<Account> all, String filter) {
        List<Account> out = new ArrayList<>();
        for (Account a : all) {
            if (FILTER_SERVERS.equals(filter) && isServer(all, a)) {
                out.add(a);
            } else if (FILTER_SAFE.equals(filter) && isSafe(all, a)) {
                out.add(a);
            } else if (FILTER_DISABLED.equals(filter) && isDisabled(a)) {
                out.add(a);
            }
        }
        return out;
    }

    /** The label of the server at this position in the servers list: Server AF-01, Server AF-02, ... */
    public static String serverName(int index) {
        return SERVER_PREFIX + "AF-" + String.format(java.util.Locale.ENGLISH, "%02d", index + 1);
    }

    /** A name for a new server, so every server has its own label. */
    public static String nextName(List<Account> all) {
        for (int n = 1; ; n++) {
            String name = SERVER_PREFIX + n;
            boolean used = false;
            for (Account a : all) {
                if (name.equals(a.group)) {
                    used = true;
                    break;
                }
            }
            if (!used) {
                return name;
            }
        }
    }
}
