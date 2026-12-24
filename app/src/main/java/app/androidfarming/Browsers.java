package app.androidfarming;

import android.content.Context;
import android.content.Intent;

/* loaded from: classes.dex */
final class Browsers {
    private static final Class<?>[] WINDOWS = {BrowserActivity1.class, BrowserActivity2.class, BrowserActivity3.class, BrowserActivity4.class, BrowserActivity5.class, BrowserActivity6.class, BrowserActivity7.class, BrowserActivity8.class, BrowserActivity9.class, BrowserActivity10.class, BrowserActivity11.class, BrowserActivity12.class, BrowserActivity13.class, BrowserActivity14.class, BrowserActivity15.class, BrowserActivity16.class};

    private Browsers() {
    }

    private static Class<?> cls(int i) {
        return WINDOWS[Math.max(1, Math.min(i, WINDOWS.length)) - 1];
    }

    static boolean openPageCreation(Context context, Account account, String pageName) {
        AccountStore store = AccountStore.get(context);
        if (account == null || account.plat() != Platform.FACEBOOK || account.isPage()
                || !account.signedIn() || account.disabled || store.pagesBlocked(account)
                || pageName == null || pageName.trim().isEmpty()) return false;
        int slot = store.assignSlot(account.id);
        if (slot < 1) slot = account.slot >= 1 ? account.slot : 1;
        Intent intent = new Intent(context, cls(slot));
        intent.putExtra("id", account.id);
        intent.putExtra("url", "https://www.facebook.com/pages/create/");
        intent.putExtra("page_creation_name", pageName.trim());
        intent.addFlags(268435456);
        context.startActivity(intent);
        return true;
    }

    public static void open(Context context, Account account) {
        open(context, account, null);
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static void open(Context context, Account account, String str) {
        // A disabled or suspended account (or the account a page belongs to) opens no window.
        Account root = account;
        if (account.isPage() && account.parentId != null) {
            Account parent = AccountStore.get(context).find(account.parentId);
            if (parent != null) {
                root = parent;
            }
        }
        java.util.List<Account> all = AccountStore.get(context).all();
        if (Servers.isServer(all, root) && !root.id.equals(Servers.serverSession)) {
            android.widget.Toast.makeText(context, "Server pages open only from the Servers area.", android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        String status = AccountCheck.status(context, root.id);
        // A disabled or suspended account's own ID always opens, so it can be logged in again.
        // Only its pages stay closed.
        boolean pageOfDisabled = account.isPage() && root.disabled;
        boolean pageBlocked = pageOfDisabled || AccountCheck.SUSPENDED.equals(status) || AccountCheck.CHECKPOINT.equals(status);
        if (account.isPage() && pageBlocked) {
            android.widget.Toast.makeText(context, "This account is disabled or suspended. Its pages cannot open.", android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        int i = 1;
        int assignSlot = AccountStore.get(context).assignSlot(account.id);
        if (assignSlot >= 1) {
            i = assignSlot;
        } else if (account.slot >= 1) {
            i = account.slot;
        }
        Intent intent = new Intent(context, cls(i));
        intent.putExtra("id", account.id);
        if (str != null) {
            intent.putExtra("url", str);
        }
        intent.addFlags(268435456);
        context.startActivity(intent);
    }
}
