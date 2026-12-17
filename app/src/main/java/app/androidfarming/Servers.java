package app.androidfarming;

import java.util.List;

/**
 * Server groups and the safe area. They reuse the account group field, so the group chips,
 * filters and group menu already work for them.
 */
public final class Servers {
    /** An account that reaches this many pages is moved to a server automatically. */
    public static final int PAGE_LIMIT = 15;
    public static final String SAFE_AREA = "Safe area";
    public static final String[] SERVERS = {"Server 1", "Server 2", "Server 3"};

    /** Filter keys for the two section buttons on the accounts list. */
    public static final String FILTER_SERVERS = "__servers__";
    public static final String FILTER_SAFE = "__safe__";

    private Servers() {
    }

    public static boolean isServer(String group) {
        for (String server : SERVERS) {
            if (server.equals(group)) {
                return true;
            }
        }
        return false;
    }

    /** The server with the fewest accounts, so new accounts spread across the servers. */
    public static String leastBusy(List<Account> all) {
        String best = SERVERS[0];
        int bestCount = Integer.MAX_VALUE;
        for (String server : SERVERS) {
            int count = 0;
            for (Account a : all) {
                if (!a.isPage() && server.equals(a.group)) {
                    count++;
                }
            }
            if (count < bestCount) {
                bestCount = count;
                best = server;
            }
        }
        return best;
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
}
