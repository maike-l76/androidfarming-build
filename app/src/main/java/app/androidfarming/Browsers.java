package app.androidfarming;

import android.content.Context;
import android.content.Intent;
import java.util.List;

/* loaded from: classes.dex */
final class Browsers {
    private static final Class<?>[] WINDOWS = {BrowserActivity1.class, BrowserActivity2.class, BrowserActivity3.class, BrowserActivity4.class, BrowserActivity5.class, BrowserActivity6.class, BrowserActivity7.class, BrowserActivity8.class, BrowserActivity9.class, BrowserActivity10.class, BrowserActivity11.class, BrowserActivity12.class, BrowserActivity13.class, BrowserActivity14.class, BrowserActivity15.class, BrowserActivity16.class};
    private static final Class<?>[] WARMERS = {WarmService1.class, WarmService2.class, WarmService3.class, WarmService4.class, WarmService5.class, WarmService6.class, WarmService7.class, WarmService8.class, WarmService9.class, WarmService10.class, WarmService11.class, WarmService12.class, WarmService13.class, WarmService14.class, WarmService15.class, WarmService16.class};

    private Browsers() {
    }

    private static Class<?> cls(int i) {
        return WINDOWS[Math.max(1, Math.min(i, WINDOWS.length)) - 1];
    }

    public static void open(Context context, Account account) {
        open(context, account, null);
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static void open(Context context, Account account, String str) {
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

    private static Class<?> warmCls(int i) {
        return WARMERS[Math.max(1, Math.min(i, WARMERS.length)) - 1];
    }

    public static void warmLatest(Context context, List<Account> list) {
    }
}
