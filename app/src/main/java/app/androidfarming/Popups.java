package app.androidfarming;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import java.io.File;
import java.io.FileInputStream;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/* loaded from: classes.dex */
final class Popups {
    private static final Handler HANDLER = new Handler(Looper.getMainLooper());
    private static final long PENDING_MS = 4000;
    static final int SLOTS = 16;
    private static final long STAGGER_MS = 700;
    static int forceFree;

    /* JADX INFO: Access modifiers changed from: package-private */
    public static int maxFloats(Context context) {
        return Prefs.floatMax(context);
    }

    private static File pendingFile(Context context, int i) {
        return new File(context.getCacheDir(), "popup_pend" + i);
    }

    private static void setPending(Context context, int i, String str, long j) {
        try {
            Files.write(pendingFile(context, i).toPath(), (str + "\n" + j).getBytes("UTF-8"), new OpenOption[0]);
        } catch (Throwable th) {
        }
    }

    private static void clearPending(Context context, int i) {
        try {
            pendingFile(context, i).delete();
        } catch (Throwable th) {
        }
    }

    private static String pendingOwner(Context context, int i) {
        try {
            File pendingFile = pendingFile(context, i);
            if (!pendingFile.exists()) {
                return null;
            }
            String[] split = new String(Files.readAllBytes(pendingFile.toPath()), "UTF-8").split("\n");
            if (split.length < 2) {
                return null;
            }
            if (System.currentTimeMillis() - Long.parseLong(split[1].trim()) < PENDING_MS) {
                return split[0];
            }
            return null;
        } catch (Throwable th) {
            return null;
        }
    }

    private static File holdFile(Context context, int i) {
        return new File(context.getCacheDir(), "popup_hold" + i);
    }

    private static void setHold(Context context, int i, String str, String str2) {
        try {
            Path path = holdFile(context, i).toPath();
            StringBuilder append = new StringBuilder().append(str).append("\n");
            if (str2 == null) {
                str2 = "";
            }
            Files.write(path, append.append(str2).toString().getBytes("UTF-8"), new OpenOption[0]);
        } catch (Throwable th) {
        }
    }

    private static void clearHold(Context context, int i) {
        try {
            holdFile(context, i).delete();
        } catch (Throwable th) {
        }
    }

    private static String[] holdInfo(Context context, int i) {
        String[] strArr = null;
        try {
            File holdFile = holdFile(context, i);
            if (!holdFile.exists()) {
                return null;
            }
            String[] split = new String(Files.readAllBytes(holdFile.toPath()), "UTF-8").split("\n", -1);
            if (split.length < 1 || split[0].isEmpty()) {
                return null;
            }
            String[] strArr2 = new String[2];
            strArr2[0] = split[0];
            strArr2[1] = split.length > 1 ? split[1] : "";
            strArr = strArr2;
            return strArr;
        } catch (Throwable th) {
            return strArr;
        }
    }

    private static void reveal(Context context, int i) {
        String[] holdInfo = holdInfo(context, i);
        clearHold(context, i);
        if (holdInfo != null) {
            Intent intent = new Intent(context, cls(i));
            intent.putExtra("id", holdInfo[0]);
            if (!holdInfo[1].isEmpty()) {
                intent.putExtra("run", holdInfo[1]);
            }
            start(context.getApplicationContext(), intent);
        }
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static void pump(Context context, int i) {
        try {
            boolean[] running = running(context);
            if (i > 0) {
                running[i] = false;
                clearHold(context, i);
            }
            int i2 = 0;
            int i3 = 0;
            for (int i4 = 1; i4 <= SLOTS; i4++) {
                if (running[i4]) {
                    if (holdInfo(context, i4) != null) {
                        i2++;
                    } else {
                        i3++;
                    }
                }
            }
            int maxFloats = maxFloats(context);
            for (int i5 = 1; i5 <= SLOTS && i3 < maxFloats && i2 > 0; i5++) {
                if (running[i5] && holdInfo(context, i5) != null) {
                    reveal(context, i5);
                    i3++;
                    i2--;
                }
            }
            int max = Math.max(0, maxFloats - i3);
            int min = Math.min(Math.max(0, Math.min(Prefs.preloadMax(context), Math.max(0, 16 - maxFloats)) - i2) + max, 16 - (i3 + i2));
            if (min > 0) {
                HashMap hashMap = new HashMap();
                for (Account account : AccountStore.get(context).all()) {
                    if (account.plat() == Platform.FACEBOOK && account.isPage() && account.signedIn()) {
                        hashMap.put(account.id, account);
                    }
                }
                List<String[]> claim = RunStore.claim(context, min, hashMap.keySet());
                if (!claim.isEmpty()) {
                    forceFree = i;
                    int i6 = 0;
                    int i7 = 0;
                    for (String[] strArr : claim) {
                        ArrayList arrayList = new ArrayList();
                        arrayList.add((Account) hashMap.get(strArr[2]));
                        boolean z = i6 >= max;
                        int i8 = !z ? i6 + 1 : i6;
                        i7 += openInternal(context, arrayList, strArr[1], i7, strArr[0], z)[0];
                        i6 = i8;
                    }
                    forceFree = 0;
                }
            }
        } catch (Throwable th) {
            forceFree = 0;
        }
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static int[] startRun(Context context, String str, String str2, String str3, String str4, List<Account> list) {
        ArrayList arrayList = new ArrayList();
        int i = 0;
        for (Account account : list) {
            if (account.plat() == Platform.FACEBOOK) {
                if (account.signedIn()) {
                    arrayList.add(account.id);
                } else {
                    i++;
                }
            }
        }
        String safe = str3 == null ? null : Links.safe(str3);
        if (!arrayList.isEmpty()) {
            RunStore.start(context, str, str2, safe, str4, arrayList, i);
            pump(context, 0);
        }
        return new int[]{arrayList.size(), i};
    }

    /** How many floating windows are open right now. */
    static int floatingCount(Context context) {
        boolean[] running = running(context);
        int count = 0;
        for (int i = 1; i <= SLOTS; i++) {
            if (running[i]) {
                count++;
            }
        }
        return count;
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static Set<String> floatingOwners(Context context) {
        String ownerOf;
        HashSet hashSet = new HashSet();
        boolean[] running = running(context);
        for (int i = 1; i <= SLOTS; i++) {
            if (running[i] && (ownerOf = ownerOf(context, i)) != null) {
                hashSet.add(ownerOf);
            }
        }
        return hashSet;
    }

    private Popups() {
    }

    public static boolean supported() {
        return true;
    }

    public static boolean canDraw(Context context) {
        return Settings.canDrawOverlays(context);
    }

    public static void askPermission(Context context) {
        Perms.askOverlay(context);
    }

    private static Class<?> cls(int i) {
        switch (i) {
            case 1:
                return PopupService1.class;
            case 2:
                return PopupService2.class;
            case 3:
                return PopupService3.class;
            case 4:
                return PopupService4.class;
            case 5:
                return PopupService5.class;
            case 6:
                return PopupService6.class;
            case 7:
                return PopupService7.class;
            case 8:
                return PopupService8.class;
            case 9:
                return PopupService9.class;
            case 10:
                return PopupService10.class;
            case 11:
                return PopupService11.class;
            case 12:
                return PopupService12.class;
            case 13:
                return PopupService13.class;
            case 14:
                return PopupService14.class;
            case 15:
                return PopupService15.class;
            default:
                return PopupService16.class;
        }
    }

    public static File slotFile(Context context, int i) {
        return new File(context.getCacheDir(), "popup_slot" + i);
    }

    private static boolean[] running(Context context) {
        boolean[] zArr = new boolean[17];
        try {
            Iterator<ActivityManager.RunningServiceInfo> it = ((ActivityManager) context.getSystemService("activity")).getRunningServices(100).iterator();
            while (it.hasNext()) {
                String className = it.next().service.getClassName();
                for (int i = 1; i <= SLOTS; i++) {
                    if (className.equals(cls(i).getName())) {
                        zArr[i] = true;
                    }
                }
            }
        } catch (Throwable th) {
        }
        for (int i2 = 1; i2 <= SLOTS; i2++) {
            if (pendingOwner(context, i2) != null) {
                zArr[i2] = true;
            }
        }
        int i3 = forceFree;
        if (i3 > 0) {
            zArr[i3] = false;
        }
        return zArr;
    }

    private static String ownerOf(Context context, int i) {
        String pendingOwner = pendingOwner(context, i);
        if (pendingOwner != null) {
            return pendingOwner;
        }
        File slotFile = slotFile(context, i);
        if (!slotFile.exists()) {
            return null;
        }
        try {
            FileInputStream fileInputStream = new FileInputStream(slotFile);
            try {
                byte[] bArr = new byte[64];
                int read = fileInputStream.read(bArr);
                return read <= 0 ? null : new String(bArr, 0, read, "UTF-8");
            } finally {
                fileInputStream.close();
            }
        } catch (Exception e) {
            return null;
        }
    }

    public static int slotOf(Context context, String str) {
        if (str == null) {
            return 0;
        }
        boolean[] running = running(context);
        for (int i = 1; i <= SLOTS; i++) {
            if (running[i] && str.equals(ownerOf(context, i))) {
                return i;
            }
        }
        return 0;
    }

    public static int[] openAll(Context context, List<Account> list) {
        return openAll(context, list, null);
    }

    public static int[] openAll(Context context, List<Account> list, String str) {
        return openInternal(context, list, str, 0);
    }

    private static int[] openInternal(Context context, List<Account> list, String str, int i) {
        return openInternal(context, list, str, i, null);
    }

    private static int[] openInternal(Context context, List<Account> list, String str, int i, String str2) {
        return openInternal(context, list, str, i, str2, false);
    }

    private static int[] openInternal(Context context, List<Account> list, String str, int i, String str2, boolean z) {
        final Context applicationContext = context.getApplicationContext();
        String safe = str == null ? null : Links.safe(str);
        int i2 = 0;
        int i3 = 0;
        boolean[] running = running(context);
        boolean[] zArr = new boolean[17];
        int i4 = 0;
        Iterator<Account> it = list.iterator();
        while (true) {
            int i5 = i4;
            if (it.hasNext()) {
                Account next = it.next();
                if (next.plat() == Platform.FACEBOOK) {
                    if (!next.signedIn()) {
                        i3++;
                    } else {
                        int i6 = 0;
                        for (int i7 = 1; i7 <= SLOTS && i6 == 0; i7++) {
                            if (running[i7] && !zArr[i7] && next.id.equals(ownerOf(context, i7))) {
                                i6 = i7;
                            }
                        }
                        for (int i8 = 1; i8 <= SLOTS && i6 == 0; i8++) {
                            if (!running[i8] && !zArr[i8]) {
                                i6 = i8;
                            }
                        }
                        if (i6 == 0) {
                            i5++;
                        } else {
                            zArr[i6] = true;
                            long j = i * STAGGER_MS;
                            setPending(context, i6, next.id, System.currentTimeMillis() + j);
                            final Intent intent = new Intent(context, cls(i6));
                            intent.putExtra("id", next.id);
                            intent.putExtra("name", next.name);
                            intent.putExtra("cookies", next.cookies);
                            intent.putExtra("desktop", next.desktop);
                            if (str2 != null) {
                                intent.putExtra("run", str2);
                            }
                            if (safe != null) {
                                intent.putExtra("url", safe);
                            }
                            if (z) {
                                intent.putExtra("hold", true);
                                setHold(context, i6, next.id, str2);
                            } else {
                                clearHold(context, i6);
                            }
                            if (j == 0) {
                                start(applicationContext, intent);
                            } else {
                                HANDLER.postDelayed(new Runnable() { // from class: app.androidfarming.Popups.1
                                    @Override // java.lang.Runnable
                                    public void run() {
                                        Popups.start(applicationContext, intent);
                                    }
                                }, j);
                            }
                            AccountStore.get(context).touch(next.id);
                            if (str2 != null && safe != null) {
                                LinkHistory.record(context, str2, next.id, next.name, System.currentTimeMillis());
                            }
                            i++;
                            i2++;
                        }
                    }
                }
                i4 = i5;
            } else {
                return new int[]{i2, i3, i5};
            }
        }
    }

    public static void start(Context context, Intent intent) {
        try {
            context.startService(intent);
        } catch (Exception e) {
        }
    }

    /**
     * Stops every floating window at once and pauses all queued pages. Pages already opened stay
     * recorded, so Start resumes exactly where it stopped. Returns how many windows were closed.
     */
    public static int stopAll(Context context) {
        for (RunStore.Run run : RunStore.all(context)) {
            RunStore.stopWaiting(context, run.linkId);
        }
        boolean[] running = running(context);
        int closed = 0;
        for (int i = 1; i <= SLOTS; i++) {
            clearHold(context, i);
            if (running[i]) {
                clearPending(context, i);
                context.stopService(new Intent(context, cls(i)));
                closed++;
            }
        }
        return closed;
    }

    public static void close(Context context, String str) {
        int slotOf = slotOf(context, str);
        if (slotOf != 0) {
            clearPending(context, slotOf);
            context.stopService(new Intent(context, cls(slotOf)));
        }
    }
}
