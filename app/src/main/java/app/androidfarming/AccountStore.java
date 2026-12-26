package app.androidfarming;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/* loaded from: classes.dex */
public final class AccountStore {
    public static final int MAX = Popups.SLOTS;
    private static List<Account> cacheList;
    private static AccountStore instance;
    private final File dataFile;
    private final Context f0app;
    private final File lockFile;
    private final File tmpFile;
    private static final Object MONITOR = new Object();

    /* loaded from: classes.dex */
    public interface Edit {
        boolean apply(List<Account> list);
    }

    public static synchronized AccountStore get(Context context) {
        AccountStore accountStore;
        synchronized (AccountStore.class) {
            if (instance == null) {
                instance = new AccountStore(context.getApplicationContext());
            }
            accountStore = instance;
        }
        return accountStore;
    }

    private AccountStore(Context context) {
        this.f0app = context;
        File filesDir = context.getFilesDir();
        this.dataFile = new File(filesDir, "accounts_v2.dat");
        this.tmpFile = new File(filesDir, "accounts_v2.tmp");
        this.lockFile = new File(filesDir, "accounts_v2.lock");
        migrateOldData();
    }

    /** Saved accounts and pages. Unsaved drafts are left out. */
    public synchronized List<Account> all() {
        List<Account> saved = new ArrayList<>();
        for (Account account : allIncludingDrafts()) {
            if (!account.draft) {
                saved.add(account);
            }
        }
        return saved;
    }

    /** Saved accounts for a backup. Throws when the account data cannot be read, so a backup never replaces the accounts with an empty list. */
    public synchronized List<Account> allForBackup() {
        List<Account> read = read();
        if (read == null) {
            throw new IllegalStateException("Saved accounts could not be read");
        }
        List<Account> saved = new ArrayList<>();
        for (Account account : read) {
            if (!account.draft) {
                saved.add(account);
            }
        }
        return saved;
    }

    private List<Account> allIncludingDrafts() {
        List<Account> read;
        read = read();
        if (read == null) {
            read = new ArrayList<>();
        }
        return read;
    }

    /** Removes drafts left behind by an app that closed before the user saved them. */
    /** Marks or unmarks a page for fixing later. */
    public void setFlagged(final String str, final boolean z) {
        edit(new Edit() {
            @Override
            public boolean apply(List<Account> list) {
                Account byId = AccountStore.byId(list, str);
                if (byId == null || byId.flagged == z) {
                    return false;
                }
                byId.flagged = z;
                return true;
            }
        });
    }

    /** Puts the accounts in a group (null or empty removes them from their group). */
    public void setGroup(final java.util.Collection<String> ids, final String group) {
        final String name = group == null || group.trim().isEmpty() ? null : group.trim();
        edit(new Edit() {
            @Override
            public boolean apply(List<Account> list) {
                boolean changed = false;
                for (String id : ids) {
                    Account byId = AccountStore.byId(list, id);
                    if (byId == null || byId.isPage()) {
                        continue;
                    }
                    if (name == null ? byId.group != null : !name.equals(byId.group)) {
                        byId.group = name;
                        changed = true;
                    }
                    // Explicitly assigning an account to a server clears an older manual opt-out.
                    if (name != null && name.startsWith(Servers.SERVER_PREFIX) && byId.offServer) {
                        byId.offServer = false;
                        changed = true;
                    }
                }
                return changed;
            }
        });
    }

    /** Disabled accounts keep their pages closed: no window opens for them. */
    public void setDisabled(final String id, final boolean value) {
        edit(new Edit() {
            @Override
            public boolean apply(List<Account> list) {
                Account byId = AccountStore.byId(list, id);
                if (byId == null || byId.isPage() || byId.disabled == value) {
                    return false;
                }
                byId.disabled = value;
                return true;
            }
        });
    }

    /** The login that owns this account or page. */
    private static Account owner(List<Account> list, Account a) {
        Account parent = (a.isPage() && a.parentId != null) ? byId(list, a.parentId) : null;
        return parent != null ? parent : a;
    }

    /** True when the login behind this account or page is locked. */
    public static boolean lockedOut(List<Account> list, Account a) {
        return a != null && owner(list, a).locked;
    }

    /** Locks (or, after a repair, unlocks) the login behind an account or page. */
    public void setLocked(final String id, final boolean value) {
        edit(new Edit() {
            @Override
            public boolean apply(List<Account> list) {
                Account found = AccountStore.byId(list, id);
                if (found == null) {
                    return false;
                }
                Account root = owner(list, found);
                boolean changed = root.locked != value;
                root.locked = value;
                if (!value) {
                    // Repaired: the login's pages are healthy again.
                    for (Account a : list) {
                        if (a.flagged && owner(list, a) == root) {
                            a.flagged = false;
                            changed = true;
                        }
                    }
                }
                return changed;
            }
        });
    }

    /** Takes an account off the server list only; it stays in the app. */
    public void setOffServer(final String id, final boolean value) {
        edit(new Edit() {
            @Override
            public boolean apply(List<Account> list) {
                Account byId = AccountStore.byId(list, id);
                if (byId == null || byId.isPage() || byId.offServer == value) {
                    return false;
                }
                byId.offServer = value;
                return true;
            }
        });
    }

    /** The groups in use, in alphabetical order. */
    public List<String> groups() {
        java.util.TreeSet<String> names = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (Account account : all()) {
            if (!account.isPage() && account.group != null) {
                names.add(account.group);
            }
        }
        return new ArrayList<>(names);
    }

    /** True when new pages must not be added under this account's login (the profile is marked Emergency safe). */
    public boolean pagesBlocked(Account account) {
        if (account == null) {
            return false;
        }
        Account root = (account.isPage() && account.parentId != null) ? find(account.parentId) : account;
        return root != null && root.limitedSince > 0;
    }

    /** Marks an account as Emergency safe from this time (0 clears the mark). */
    public void setLimited(final String str, final long since) {
        edit(new Edit() {
            @Override
            public boolean apply(List<Account> list) {
                Account byId = AccountStore.byId(list, str);
                if (byId == null || byId.limitedSince == since) {
                    return false;
                }
                byId.limitedSince = since;
                return true;
            }
        });
    }

    public void discardDrafts() {
        // Only drafts left over for an hour or more: a session that is still open may be saving its page.
        final long cutoff = System.currentTimeMillis() - 60L * 60L * 1000L;
        edit(new Edit() {
            @Override
            public boolean apply(List<Account> list) {
                boolean changed = false;
                Iterator<Account> it = list.iterator();
                while (it.hasNext()) {
                    Account a = it.next();
                    if (a.draft && a.created < cutoff) {
                        it.remove();
                        changed = true;
                    }
                }
                return changed;
            }
        });
    }

    public synchronized Account find(String str) {
        Account account;
        if (str != null) {
            Iterator<Account> it = allIncludingDrafts().iterator();
            while (true) {
                if (!it.hasNext()) {
                    account = null;
                    break;
                }
                account = it.next();
                if (account.id.equals(str)) {
                    break;
                }
            }
        } else {
            account = null;
        }
        return account;
    }


    private List<Account> applyMode(List<Account> list) {
        boolean desktopMode = Prefs.desktopMode(this.f0app);
        Iterator<Account> it = list.iterator();
        while (it.hasNext()) {
            it.next().desktop = desktopMode;
        }
        return list;
    }

    private List<Account> read() {
        // Always read the file: the browser and the app run in different processes, and a cached copy
        // from another process could be stale and overwrite a newer save.
        synchronized (AccountStore.class) {
            cacheList = null;
            List<Account> readFromDisk = readFromDisk();
            return readFromDisk != null ? applyMode(readFromDisk) : null;
        }
    }

    // Decrypted text of the account file, reused while the file is unchanged. The browser windows run in other
    // processes, so the file itself is checked on every read (inode + size + time change on every save).
    private static String plainCache;
    private static String plainKey;

    private static String stampOf(File file) {
        try {
            android.system.StructStat st = android.system.Os.stat(file.getPath());
            return st.st_ino + ":" + st.st_size + ":" + file.lastModified();
        } catch (Throwable th) {
            return null;
        }
    }

    private static void dropPlainCache() {
        synchronized (AccountStore.class) {
            plainCache = null;
            plainKey = null;
        }
    }

    private String mainPlain() {
        String key = stampOf(this.dataFile);
        synchronized (AccountStore.class) {
            if (key != null && key.equals(plainKey) && plainCache != null) {
                return plainCache;
            }
        }
        String plain = SecureStore.unprotect(readText(this.dataFile));
        synchronized (AccountStore.class) {
            if (plain != null && key != null && key.equals(stampOf(this.dataFile))) {
                plainKey = key;
                plainCache = plain;
            } else {
                plainKey = null;
                plainCache = null;
            }
        }
        return plain;
    }

    private List<Account> readFromDisk() {
        // Never interpret a missing main file as an empty account list when a backup may exist.
        // This can happen after interrupted file replacement, storage cleanup, or filesystem errors.
        File bak = backupFile();
        if (!this.dataFile.exists()) {
            return bak.exists() ? parseAccounts(SecureStore.unprotect(readText(bak))) : new ArrayList<Account>();
        }
        // Main file first; if it cannot be decrypted OR cannot be parsed, fall back to the last good copy.
        List<Account> parsed = parseAccounts(mainPlain());
        if (parsed == null) {
            dropPlainCache();
            if (bak.exists()) {
                parsed = parseAccounts(SecureStore.unprotect(readText(bak)));
            }
        }
        // Returning null is intentional when both copies are damaged: callers must not write
        // an empty replacement over account data they could not recover.
        return parsed;
    }

    /** Parses the decrypted accounts JSON; returns null when it is missing or damaged. */
    private static List<Account> parseAccounts(String str) {
        if (str == null) {
            return null;
        }
        ArrayList<Account> arrayList = new ArrayList<>();
        try {
            JSONArray jSONArray = new JSONObject(str).getJSONArray("accounts");
            if (jSONArray.length() > 50000) {
                return null;
            }
            HashSet<String> hashSet = new HashSet<>();
            for (int i2 = 0; i2 < jSONArray.length(); i2++) {
                Account fromJson = Account.fromJson(jSONArray.getJSONObject(i2));
                if (fromJson.id.length() > 0 && fromJson.id.length() <= 40 && Platform.known(fromJson.platform) && hashSet.add(fromJson.id)) {
                    arrayList.add(fromJson);
                }
            }
            return arrayList;
        } catch (JSONException e) {
            return null;
        }
    }

    private void write(List<Account> list) throws IOException {
        synchronized (AccountStore.class) {
            cacheList = null;
        }
        try {
            JSONArray jSONArray = new JSONArray();
            Iterator<Account> it = list.iterator();
            while (it.hasNext()) {
                jSONArray.put(it.next().toJson());
            }
            JSONObject jSONObject = new JSONObject();
            jSONObject.put("accounts", jSONArray);
            // Write the new copy first; only then rotate the old one into the backup.
            FileOutputStream fileOutputStream = new FileOutputStream(this.tmpFile);
            try {
                fileOutputStream.write(SecureStore.protect(jSONObject.toString()).getBytes(StandardCharsets.UTF_8));
                fileOutputStream.getFD().sync();
            } finally {
                fileOutputStream.close();
            }
            // Verify the encrypted staging file before touching the current database or its backup.
            // A short write, unreadable key, or malformed payload must never replace good data.
            String stagedPlain = SecureStore.unprotect(readText(this.tmpFile));
            List<Account> stagedAccounts = parseAccounts(stagedPlain);
            if (stagedAccounts == null || stagedAccounts.size() != list.size()) {
                this.tmpFile.delete();
                throw new IOException("account data staging verification failed");
            }
            // Keep the previous copy as backup, but only when it is itself readable. Otherwise a
            // damaged main file would replace the last good backup and lose the pages for good.
            if (this.dataFile.exists() && parseAccounts(mainPlain()) != null) {
                copyFile(this.dataFile, backupFile());
            }
            if (!this.tmpFile.renameTo(this.dataFile)) {
                this.tmpFile.delete();
                throw new IOException("rename failed");
            }
        } catch (JSONException e) {
            throw new IOException(e);
        }
    }

    private File backupFile() {
        return new File(this.dataFile.getParentFile(), "accounts_v2.bak");
    }

    private static void copyFile(File from, File to) {
        try {
            FileInputStream src = new FileInputStream(from);
            try {
                FileOutputStream dst = new FileOutputStream(to);
                try {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = src.read(buf)) > 0) {
                        dst.write(buf, 0, n);
                    }
                    dst.getFD().sync();
                } finally {
                    dst.close();
                }
            } finally {
                src.close();
            }
        } catch (IOException ignored) {
            // the backup is best-effort; the main file is still written
        }
    }

    private static String readText(File file) {
        try {
            FileInputStream fileInputStream = new FileInputStream(file);
            try {
                ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
                byte[] bArr = new byte[8192];
                while (true) {
                    int read = fileInputStream.read(bArr);
                    if (read <= 0) {
                        return new String(byteArrayOutputStream.toByteArray(), StandardCharsets.UTF_8);
                    }
                    byteArrayOutputStream.write(bArr, 0, read);
                }
            } finally {
                fileInputStream.close();
            }
        } catch (IOException e) {
            return null;
        }
    }

    /** Applies a change and saves it. Returns true only when the file was written. */
    private boolean edit(Edit edit) {
        boolean saved = false;
        synchronized (MONITOR) {
            RandomAccessFile raf = null;
            FileLock lock = null;
            try {
                raf = new RandomAccessFile(this.lockFile, "rw");
                lock = FileLocks.tryAcquire(raf.getChannel());
                // A floating window can hold the file for a moment. Retry a few times briefly, so a
                // "last used" or login update is not silently dropped while the file is busy.
                for (int retry = 0; lock == null && retry < 2; retry++) {
                    Thread.sleep(200L);
                    lock = FileLocks.tryAcquire(raf.getChannel());
                }
                if (lock == null) {
                    throw new IOException("account file is busy");
                }
                List<Account> data = read();
                if (data != null && edit.apply(data)) {
                    write(data);
                    saved = true;
                }
            } catch (Throwable th) {
                Log.e("AccountStore", "Could not update account data", th);
            } finally {
                if (lock != null) {
                    try {
                        lock.close();
                    } catch (IOException ignored) {
                    }
                }
                if (raf != null) {
                    try {
                        raf.close();
                    } catch (IOException ignored) {
                    }
                }
            }
        }
        if (saved) {
            DriveSync.onChanged(this.f0app); // accounts are part of the Drive backup
        }
        return saved;
    }

    /**
     * A main account and all its pages are the same Facebook login. Whenever one of them
     * holds a fresh logged-in session, hand it to the others (each page keeps its own
     * i_user), so signing in once again revives every page and nothing has to be re-added.
     */
    public static void shareLogin(List<Account> list, Account source) {
        if (source.plat() != Platform.FACEBOOK || source.cookies == null || !Platform.FACEBOOK.loggedIn(source.cookies)) {
            return;
        }
        String user = SessionManager.value(source.cookies, "c_user");
        if (user == null) {
            return;
        }
        String root = (source.isPage() && source.parentId != null) ? source.parentId : source.id;
        String base = SessionManager.withoutPage(source.cookies);
        for (Account other : list) {
            if (other == source || other.plat() != Platform.FACEBOOK) {
                continue;
            }
            boolean sameFamily = other.id.equals(root) || (other.isPage() && root.equals(other.parentId));
            if (!sameFamily) {
                continue;
            }
            String otherUser = other.cookies == null ? null : SessionManager.value(other.cookies, "c_user");
            if (otherUser != null && !otherUser.equals(user)) {
                continue; // a different Facebook user: never mix logins
            }
            if (otherUser != null && Platform.FACEBOOK.loggedIn(other.cookies)) {
                // It has its own live login (Facebook rotates its tokens per window): an older copy from here would log it out.
                continue;
            }
            other.cookies = other.isPage() ? SessionManager.withPage(base, other.pageId) : base;
            other.userId = user;
        }
    }

    public static Account byId(List<Account> list, String str) {
        for (Account account : list) {
            if (account.id.equals(str)) {
                return account;
            }
        }
        return null;
    }

    public static int freeSlot(List<Account> list) {
        int i = 1;
        while (i <= MAX) {
            Iterator<Account> it = list.iterator();
            boolean z = false;
            while (it.hasNext()) {
                z = it.next().slot == i ? true : z;
            }
            if (!z) {
                return i;
            }
            i++;
        }
        return 0;
    }

    public Account create(Context context) {
        return create(context, Platform.FACEBOOK.id);
    }

    public Account create(Context context, String str) {
        final Account[] accountArr = new Account[1];
        final Platform platform = Platform.get(str);
        boolean saved = edit(new Edit() { // from class: app.androidfarming.AccountStore.1
            @Override // app.androidfarming.AccountStore.Edit
            public boolean apply(List<Account> list) {
                int freeSlot = AccountStore.freeSlot(list);
                Account account = new Account();
                account.id = UUID.randomUUID().toString().substring(0, 8);
                account.created = System.currentTimeMillis();
                account.lastUsed = account.created;
                account.named = false;
                account.slot = freeSlot;
                account.platform = platform.id;
                Iterator<Account> it = list.iterator();
                int i = 1;
                while (it.hasNext()) {
                    i = it.next().platform.equals(platform.id) ? i + 1 : i;
                }
                while (true) {
                    int i2 = i + 1;
                    String str2 = platform.name + " " + i;
                    if (!AccountStore.nameTaken(list, str2)) {
                        account.name = str2;
                        list.add(account);
                        applyNames(list, plannedNames(list));
                        accountArr[0] = account;
                        return true;
                    }
                    i = i2;
                }
            }
        });
        return saved ? accountArr[0] : null; // null when the account could not be saved
    }

    /**
     * The names the auto-named accounts should have: "Platform 1", "Platform 2", ... in the order they were
     * added, so the numbers stay in a row after an add or a remove. Renamed (named) accounts keep their
     * name and do not take a number. Pages are never renumbered. Returns account id to name, only for
     * accounts whose name would change.
     */
    public static Map<String, String> plannedNames(List<Account> list) {
        Map<String, List<Account>> byPlatform = new LinkedHashMap<>();
        for (Account a : list) {
            if (!isAuto(a)) {
                continue;
            }
            List<Account> group = byPlatform.get(a.platform);
            if (group == null) {
                group = new ArrayList<>();
                byPlatform.put(a.platform, group);
            }
            group.add(a);
        }
        Map<String, String> plan = new LinkedHashMap<>();
        for (Map.Entry<String, List<Account>> entry : byPlatform.entrySet()) {
            String platformName = Platform.get(entry.getKey()).name;
            List<Account> group = entry.getValue();
            Collections.sort(group, new Comparator<Account>() {
                @Override
                public int compare(Account x, Account y) {
                    int c = Long.compare(x.created, y.created);
                    return c != 0 ? c : x.id.compareTo(y.id);
                }
            });
            int n = 1;
            for (Account a : group) {
                String want = platformName + " " + n;
                while (takenByCustom(list, want)) {
                    n++;
                    want = platformName + " " + n;
                }
                if (!want.equals(a.name)) {
                    plan.put(a.id, want);
                }
                n++;
            }
        }
        return plan;
    }

    /** An account whose name is still the default "Platform N" takes its serial number. Custom names are left alone. */
    public static boolean isAuto(Account a) {
        return !a.isPage() && a.name != null && a.name.matches(java.util.regex.Pattern.quote(Platform.get(a.platform).name) + " \\d+");
    }

    /** The serial number of an auto-named account, or a large number so custom names sort last. */
    public static int serialOf(Account a) {
        if (!isAuto(a)) {
            return Integer.MAX_VALUE;
        }
        try {
            return Integer.parseInt(a.name.substring(a.name.lastIndexOf(' ') + 1));
        } catch (NumberFormatException e) {
            return Integer.MAX_VALUE;
        }
    }

    private static boolean takenByCustom(List<Account> list, String name) {
        for (Account a : list) {
            if (!a.isPage() && !isAuto(a) && name.equals(a.name)) {
                return true;
            }
        }
        return false;
    }

    public static void applyNames(List<Account> list, Map<String, String> plan) {
        for (Account a : list) {
            String name = plan.get(a.id);
            if (name != null) {
                a.name = name;
            }
        }
    }

    /** Fixes the numbering of auto-named accounts when it is out of order (for example after an update). */
    public boolean renumberIfNeeded() {
        if (plannedNames(all()).isEmpty()) {
            return false;
        }
        return edit(new Edit() { // from class: app.androidfarming.AccountStore.9
            @Override // app.androidfarming.AccountStore.Edit
            public boolean apply(List<Account> list) {
                Map<String, String> plan = plannedNames(list);
                applyNames(list, plan);
                return !plan.isEmpty();
            }
        });
    }

    public static boolean nameTaken(List<Account> list, String str) {
        Iterator<Account> it = list.iterator();
        while (it.hasNext()) {
            if (str.equals(it.next().name)) {
                return true;
            }
        }
        return false;
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public Account createPage(final Account account, final String str, final String str2) {
        // A plain-login session is a new page that is not saved yet: it stays a hidden draft until the
        // user saves it with the page's id.
        final Account[] accountArr = new Account[1];
        final String str3 = (!account.isPage() || account.parentId == null) ? account.id : account.parentId;
        final boolean[] added = new boolean[1];
        if (pagesBlocked(account)) {
            Account existingPage = null;
            for (Account a : all()) {
                if (a.isPage() && str.equals(a.pageId) && str3.equals(a.parentId)) {
                    existingPage = a;
                    break;
                }
            }
            if (existingPage == null) {
                return null; // Emergency safe profile: no new pages under it
            }
        }
        boolean saved = edit(new Edit() { // from class: app.androidfarming.AccountStore.2
            @Override // app.androidfarming.AccountStore.Edit
            public boolean apply(List<Account> list) {
                // A fresh session on the plain login (str is the account's own user id) must always
                // create a new tab, never hand back the last one opened.
                boolean plainSession = str.equals(account.userId);
                for (Account account2 : list) {
                    if (!plainSession && str.equals(account2.pageId) && str3.equals(account2.parentId)) {
                        accountArr[0] = account2;
                        return false;
                    }
                }
                Account account3 = new Account();
                account3.id = UUID.randomUUID().toString().substring(0, 8);
                account3.created = System.currentTimeMillis();
                account3.lastUsed = account3.created;
                // A plain-login session stays unnamed: the page id and name are filled in once the page is seen.
                account3.named = !plainSession;
                account3.draft = plainSession;
                account3.slot = AccountStore.freeSlot(list);
                account3.platform = Platform.FACEBOOK.id;
                account3.desktop = account.desktop;
                account3.pageId = str;
                account3.parentId = str3;
                account3.userId = account.userId;
                account3.cookies = SessionManager.withPage(account.cookies, str);
                String trim = (str2 == null || str2.trim().length() == 0) ? "Page " + str : str2.trim();
                int i = 2;
                String str4 = trim;
                while (AccountStore.nameTaken(list, str4)) {
                    str4 = trim + " " + i;
                    i++;
                }
                account3.name = str4;
                list.add(account3);
                accountArr[0] = account3;
                added[0] = true;
                return true;
            }
        });
        if (added[0]) {
            return saved ? accountArr[0] : null; // null when the new page could not be saved
        }
        return accountArr[0]; // the page already existed
    }

    /**
     * Removes a login without destroying its saved pages. Pages are detached and kept in the
     * Pages list; when the same Facebook user signs in again, updateSessionOnce reconnects them
     * by the stable Facebook user id. A page removed on its own is still deleted normally.
     */
    public void remove(final String str) {
        final List<String> discardedDrafts = new ArrayList<>();
        final boolean[] removed = new boolean[1];
        edit(new Edit() {
            @Override
            public boolean apply(List<Account> list) {
                Account account = AccountStore.byId(list, str);
                if (account == null) {
                    return false;
                }
                list.remove(account);
                removed[0] = true;
                if (!account.isPage()) {
                    String ownerUserId = account.userId;
                    if (ownerUserId == null || ownerUserId.trim().isEmpty()) {
                        ownerUserId = SessionManager.value(account.cookies, "c_user");
                    }
                    Iterator<Account> it = list.iterator();
                    while (it.hasNext()) {
                        Account page = it.next();
                        if (!page.isPage() || !str.equals(page.parentId)) {
                            continue;
                        }
                        if (page.draft) {
                            it.remove();
                            discardedDrafts.add(page.id);
                            continue;
                        }
                        if (page.userId == null || page.userId.trim().isEmpty()) {
                            String pageUserId = ownerUserId;
                            if (pageUserId == null || pageUserId.trim().isEmpty()) {
                                pageUserId = SessionManager.value(page.cookies, "c_user");
                            }
                            page.userId = pageUserId;
                        }
                        // Keep page id, name, cookies and avatar. Only remove the link to this login.
                        page.parentId = null;
                    }
                }
                applyNames(list, plannedNames(list));
                return true;
            }
        });
        if (removed[0]) {
            avatarFile(str).delete();
            rememberRemoved(this.f0app, str);
            for (String draftId : discardedDrafts) {
                avatarFile(draftId).delete();
                rememberRemoved(this.f0app, draftId);
            }
        }
    }

    private static final String REMOVED_PREFS = "removed_accounts";
    private static final String REMOVED_KEY = "ids";

    /** Ids of accounts the user removed on this phone. They stay removed on Drive as well. */
    public static java.util.Set<String> removedIds(Context context) {
        java.util.Set<String> stored = context.getSharedPreferences(REMOVED_PREFS, Context.MODE_PRIVATE)
                .getStringSet(REMOVED_KEY, null);
        return stored == null ? new java.util.HashSet<String>() : new java.util.HashSet<>(stored);
    }

    /** Adds removals made on another phone (read from the Drive backup) to this phone's list. */
    public static void rememberRemovedAll(Context context, java.util.Collection<String> ids) {
        android.content.SharedPreferences prefs = context.getSharedPreferences(REMOVED_PREFS, Context.MODE_PRIVATE);
        java.util.Set<String> all = removedIds(context);
        boolean changed = false;
        for (String id : ids) {
            if (id != null && !id.isEmpty()) {
                changed |= all.add(id);
            }
        }
        if (changed) {
            prefs.edit().putStringSet(REMOVED_KEY, all).apply();
        }
    }

    private static void rememberRemoved(Context context, String id) {
        if (id == null || id.isEmpty()) {
            return;
        }
        android.content.SharedPreferences prefs = context.getSharedPreferences(REMOVED_PREFS, Context.MODE_PRIVATE);
        java.util.Set<String> ids = removedIds(context);
        if (ids.add(id)) {
            prefs.edit().putStringSet(REMOVED_KEY, ids).apply();
        }
    }

    /** Number of pages that belong to a main account. */
    public int pageCountOf(String accountId) {
        int n = 0;
        if (accountId != null) {
            for (Account a : all()) {
                if (a.isPage() && accountId.equals(a.parentId)) {
                    n++;
                }
            }
        }
        return n;
    }

    /**
     * Restores the last working login of every account whose live login has been lost.
     * Runs at start-up and before account checks, so sessions heal without the user doing anything.
     * Returns how many accounts were restored.
     */
    public int recoverAll() {
        final int[] count = new int[1];
        edit(new Edit() { // from class: app.androidfarming.AccountStore.recoverAll
            @Override // app.androidfarming.AccountStore.Edit
            public boolean apply(List<Account> list) {
                for (Account a : list) {
                    if (a.draft || a.goodCookies == null) {
                        continue;
                    }
                    Platform platform = Platform.get(a.platform);
                    if (platform.loggedIn(a.goodCookies) && !platform.loggedIn(a.cookies) && SessionManager.sameUser(a.goodCookies, a.cookies)) {
                        a.cookies = a.goodCookies;
                        count[0]++;
                    }
                }
                return count[0] > 0;
            }
        });
        return count[0];
    }

    /**
     * Brings back the last working login when the live one is gone. Returns false when there is
     * nothing better to restore (no saved good login, or the live login is still fine).
     */
    public boolean restoreGoodSession(final String id) {
        final boolean[] restored = new boolean[1];
        edit(new Edit() { // from class: app.androidfarming.AccountStore.10
            @Override // app.androidfarming.AccountStore.Edit
            public boolean apply(List<Account> list) {
                Account byId = AccountStore.byId(list, id);
                if (byId == null || byId.goodCookies == null) {
                    return false;
                }
                Platform platform = Platform.get(byId.platform);
                if (!platform.loggedIn(byId.goodCookies) || platform.loggedIn(byId.cookies) || !SessionManager.sameUser(byId.goodCookies, byId.cookies)) {
                    return false;
                }
                byId.cookies = byId.goodCookies;
                restored[0] = true;
                return true;
            }
        });
        return restored[0];
    }

    /** Saves a new login for the account. Returns false when it could not be saved after a few tries. */
    public boolean updateSession(final String str, final String str2, final String str3) {
        for (int attempt = 0; attempt < 3; attempt++) {
            if (updateSessionOnce(str, str2, str3)) {
                return true;
            }
            try {
                Thread.sleep(150L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        Log.e("AccountStore", "a login could not be saved");
        return false;
    }

    /**
     * Reattaches saved pages left behind by a removed login, but only when the stable Facebook
     * user id matches and the page no longer has an existing owner. Never moves a page away from
     * another account that is still present.
     */
    private static void reconnectOrphanPages(List<Account> list, Account owner) {
        if (owner == null || owner.isPage() || owner.userId == null || owner.userId.trim().isEmpty()) {
            return;
        }
        String ownerUserId = owner.userId;
        for (Account page : list) {
            if (!page.isPage() || page.draft || owner.id.equals(page.parentId)) {
                continue;
            }
            if (page.parentId != null && AccountStore.byId(list, page.parentId) != null) {
                continue;
            }
            String pageUserId = page.userId;
            if (pageUserId == null || pageUserId.trim().isEmpty()) {
                pageUserId = SessionManager.value(page.cookies, "c_user");
            }
            if (ownerUserId.equals(pageUserId)) {
                page.userId = ownerUserId;
                page.parentId = owner.id;
            }
        }
    }

    private boolean updateSessionOnce(final String str, final String str2, final String str3) {
        return edit(new Edit() { // from class: app.androidfarming.AccountStore.4
            @Override // app.androidfarming.AccountStore.Edit
            public boolean apply(List<Account> list) {
                String str4;
                String value;
                Account byId = AccountStore.byId(list, str);
                if (byId == null) {
                    return false;
                }
                // A missing/empty or logged-out capture must never erase a working saved login.
                // This protects all callers from transient WebView cookie gaps.
                Platform plat = Platform.get(byId.platform);
                if ((str2 == null || str2.isEmpty() || !plat.loggedIn(str2))
                        && byId.cookies != null && plat.loggedIn(byId.cookies)) {
                    return false;
                }

                // Enforce account identity at the storage boundary, not only in individual WebView
                // callers. A stale window or future caller must never replace this account with
                // another Facebook user's live cookies.
                String cookieUserId = str2 == null ? null : SessionManager.value(str2, plat.userCookie);
                if (plat == Platform.FACEBOOK && str2 != null && plat.loggedIn(str2)) {
                    String knownUserId = byId.userId;
                    if (knownUserId == null || knownUserId.trim().isEmpty()) {
                        knownUserId = SessionManager.value(byId.cookies, plat.userCookie);
                    }
                    if (cookieUserId == null || cookieUserId.trim().isEmpty()
                            || (knownUserId != null && !knownUserId.trim().isEmpty()
                            && !knownUserId.equals(cookieUserId))
                            || SessionManager.wouldDowngrade(byId.cookies, str2)
                            || SessionManager.wouldDowngrade(byId.goodCookies, str2)) {
                        return false;
                    }
                }

                byId.cookies = str2;
                if (str2 != null && plat.loggedIn(str2)) {
                    byId.goodCookies = str2;
                }
                // The c_user cookie is the stable Facebook identity; prefer it over any stale
                // display/slot metadata passed by the browser window.
                if (cookieUserId != null && !cookieUserId.trim().isEmpty()) {
                    byId.userId = cookieUserId;
                } else if (str3 != null) {
                    byId.userId = str3;
                }
                reconnectOrphanPages(list, byId);
                AccountStore.shareLogin(list, byId);
                // A new session (draft) is saved only by the save step, never by a session update.
                if (byId.draft) {
                    return true;
                }
                // A page the user renamed keeps its identity: never swap its page id behind the user's back.
                if ((byId.named && !isPlaceholder(byId)) || !byId.isPage() || (str4 = byId.cookies) == null || (value = SessionManager.value(str4, "i_user")) == null || !value.matches("\\d{5,}") || value.equals(byId.pageId) || value.equals(byId.userId) || pageExists(list, byId, value)) {
                    return true;
                }
                byId.pageId = value;
                byId.name = "Page " + value;
                return true;
            }
        });
    }

    public int assignSlot(final String str) {
        final int[] iArr = new int[1];
        edit(new Edit() { // from class: app.androidfarming.AccountStore.5
            @Override // app.androidfarming.AccountStore.Edit
            public boolean apply(List<Account> list) {
                Account account;
                Account byId = AccountStore.byId(list, str);
                if (byId == null) {
                    return false;
                }
                if (byId.slot >= 1 && byId.slot <= AccountStore.MAX) {
                    iArr[0] = byId.slot;
                    return false;
                }
                int freeSlot = AccountStore.freeSlot(list);
                if (freeSlot == 0) {
                    Account account2 = null;
                    Iterator<Account> it = list.iterator();
                    while (true) {
                        account = account2;
                        if (!it.hasNext()) {
                            break;
                        }
                        account2 = it.next();
                        if (account2.slot < 1 || (account != null && account2.lastUsed >= account.lastUsed)) {
                            account2 = account;
                        }
                    }
                    if (account == null) {
                        return false;
                    }
                    freeSlot = account.slot;
                    account.slot = 0;
                }
                byId.slot = freeSlot;
                iArr[0] = freeSlot;
                return true;
            }
        });
        return iArr[0];
    }

    /** Saves the sign-in details the user keeps for this account or page. Empty values are cleared. */
    public void setCredentials(final String str, final String phone, final String email, final String password) {
        edit(new Edit() {
            @Override
            public boolean apply(List<Account> list) {
                Account byId = AccountStore.byId(list, str);
                if (byId == null) {
                    return false;
                }
                byId.phone = blankToNull(phone);
                byId.email = blankToNull(email);
                byId.password = (password == null || password.length() == 0) ? null : password; // never trimmed
                return true;
            }
        });
    }

    /** Saves the login-code key of this account (base32). Null or empty removes it. */
    public void setTotpSecret(final String str, final String secret) {
        edit(new Edit() {
            @Override
            public boolean apply(List<Account> list) {
                Account byId = AccountStore.byId(list, str);
                if (byId == null) {
                    return false;
                }
                byId.totpSecret = (secret == null || secret.length() == 0) ? null : secret;
                return true;
            }
        });
    }

    private static String blankToNull(String value) {
        return (value == null || value.trim().length() == 0) ? null : value.trim();
    }

    /** Accounts that are real logins: not a pages-only entry and not an empty placeholder still signing in. */
    public static boolean isCountedAccount(Account account) {
        return !account.isPage() && !account.isEmpty();
    }

    public void touch(final String str) {
        edit(new Edit() { // from class: app.androidfarming.AccountStore.6
            @Override // app.androidfarming.AccountStore.Edit
            public boolean apply(List<Account> list) {
                Account byId = AccountStore.byId(list, str);
                if (byId == null) {
                    return false;
                }
                byId.lastUsed = System.currentTimeMillis();
                return true;
            }
        });
    }

    public void rename(final String str, final String str2) {
        edit(new Edit() { // from class: app.androidfarming.AccountStore.7
            @Override // app.androidfarming.AccountStore.Edit
            public boolean apply(List<Account> list) {
                Account byId = AccountStore.byId(list, str);
                if (byId == null) {
                    return false;
                }
                if (str2 != null && str2.length() > 0) {
                    byId.name = str2;
                }
                byId.named = true;
                return true;
            }
        });
    }

    /**
     * A page session that was opened on the plain login still carries the login's own id.
     * Once the page itself is detected, it takes its real id and name. Returns false (no change)
     * when another page already has that id under the same parent, so duplicates are not made.
     */
    public boolean adoptPage(final String str, final String pageId, final String name) {
        final boolean[] changed = new boolean[1];
        edit(new Edit() { // from class: app.androidfarming.AccountStore.8
            @Override // app.androidfarming.AccountStore.Edit
            public boolean apply(List<Account> list) {
                Account byId = AccountStore.byId(list, str);
                if (byId == null || !byId.isPage() || pageId == null || pageId.equals(byId.userId)) {
                    return false;
                }
                for (Account other : list) {
                    // Only saved pages count: a hidden draft with the same id must not block the save.
                    if (other != byId && !other.draft && pageId.equals(other.pageId) && java.util.Objects.equals(byId.parentId, other.parentId)) {
                        return false;
                    }
                }
                String candidate = name;
                int n = 2;
                while (nameTakenByOther(list, candidate, byId)) {
                    candidate = name + " " + n;
                    n++;
                }
                byId.pageId = pageId;
                byId.name = candidate;
                byId.named = true;
                byId.draft = false;
                byId.cookies = SessionManager.withPage(byId.cookies, pageId);
                changed[0] = true;
                return true;
            }
        });
        return changed[0];
    }

    /** A page session still on the plain login's own id (not yet matched to a real page). */
    public static boolean isPlaceholder(Account account) {
        return account.isPage() && account.userId != null && account.userId.equals(account.pageId);
    }

    /** True when another page with this id already sits under the same parent. */
    private static boolean pageExists(List<Account> list, Account self, String pageId) {
        for (Account other : list) {
            if (other != self && pageId.equals(other.pageId) && java.util.Objects.equals(self.parentId, other.parentId)) {
                return true;
            }
        }
        return false;
    }

    private static boolean nameTakenByOther(List<Account> list, String str, Account self) {
        for (Account other : list) {
            if (other != self && str.equals(other.name)) {
                return true;
            }
        }
        return false;
    }

    public void markNamed(String str) {
        rename(str, null);
    }

    /** Same real login: same platform + user (+ same page of that user). */
    private static Account sameLogin(List<Account> list, Account x) {
        for (Account o : list) {
            if (o.id.equals(x.id)) {
                return o;
            }
        }
        if (x.userId == null) {
            return null;
        }
        for (Account o : list) {
            boolean samePage = x.isPage() ? (o.isPage() && x.pageId.equals(o.pageId)) : !o.isPage();
            if (samePage && x.platform.equals(o.platform) && x.userId.equals(o.userId)
                    && (x.parentId == null ? o.parentId == null : x.parentId.equals(o.parentId))) {
                return o;
            }
        }
        return null;
    }

    /**
     * Brings backed-up accounts and pages back. Every account/page keeps its own saved login.
     * Returns {restored, skipped}. An entry that already exists (same id, or the same login/page)
     * is replaced by the backup copy instead of being added twice.
     */
    public int[] importAccounts(final List<Account> list) {
        final int[] iArr = new int[2];
        if (list != null && !list.isEmpty()) {
            final boolean[] ready = new boolean[1];
            boolean saved = edit(new Edit() {
                @Override
                public boolean apply(List<Account> list2) {
                    ready[0] = true;
                    // main accounts first, so a page can follow its account if that kept another id here
                    java.util.ArrayList<Account> ordered = new java.util.ArrayList<>();
                    for (Account account : list) {
                        if (account != null && !account.isPage()) {
                            ordered.add(account);
                        }
                    }
                    for (Account account : list) {
                        if (account != null && account.isPage()) {
                            ordered.add(account);
                        }
                    }
                    java.util.HashMap<String, String> remap = new java.util.HashMap<>();
                    for (Account source : ordered) {
                        // Work on a copy: the caller's objects keep their ids, so its marked-page check still works.
                        Account account = source.copy();
                        if (account.id == null || account.id.length() == 0 || account.id.length() > 40 || !Platform.known(account.platform)) {
                            iArr[1]++;
                            continue;
                        }
                        if (account.parentId != null && remap.containsKey(account.parentId)) {
                            account.parentId = remap.get(account.parentId);
                        }
                        Account existing = sameLogin(list2, account);
                        if (existing == null) {
                            if (list2.size() >= 50000) {
                                iArr[1]++;
                                continue;
                            }
                            account.slot = freeSlot(list2); // 0 = takes a slot when first opened
                            list2.add(account);
                        } else {
                            // keep the id the rest of this phone already uses for it
                            if (!account.id.equals(existing.id)) {
                                remap.put(account.id, existing.id);
                            }
                            account.id = existing.id;
                            account.slot = existing.slot;
                            // A backup copy must never log out a login that is working here now.
                            if (existing.signedIn() && !account.signedIn()) {
                                account.cookies = existing.cookies;
                                account.userId = existing.userId != null ? existing.userId : account.userId;
                            }
                            // Saved credentials typed on this phone must survive a restore of an older backup.
                            if (account.password == null) {
                                account.password = existing.password;
                            }
                            if (account.phone == null) {
                                account.phone = existing.phone;
                            }
                            if (account.email == null) {
                                account.email = existing.email;
                            }
                            if (account.totpSecret == null) {
                                account.totpSecret = existing.totpSecret;
                            }
                            if (account.group == null) {
                                account.group = existing.group;
                            }
                            list2.set(list2.indexOf(existing), account);
                        }
                        iArr[0]++;
                    }
                    return iArr[0] > 0;
                }
            });
            if (!ready[0]) {
                throw new IllegalStateException("Saved accounts could not be read");
            }
            if (iArr[0] > 0 && !saved) {
                throw new IllegalStateException("Saved accounts could not be saved");
            }
        }
        return iArr;
    }

    /** Replaces the whole account list in one write. Used to put a safety copy back after a failed restore. */
    public boolean replaceAll(final List<Account> list) {
        return edit(new Edit() {
            @Override
            public boolean apply(List<Account> current) {
                current.clear();
                current.addAll(list);
                return true;
            }
        });
    }

    public File avatarFile(String str) {
        return new File(this.f0app.getFilesDir(), "avatar_" + str + ".png");
    }

    private void migrateOldData() {
        SharedPreferences sharedPreferences;
        String string;
        final String unprotect;
        if (!this.dataFile.exists() && (string = (sharedPreferences = this.f0app.getSharedPreferences("accounts_v1", 0)).getString("data", null)) != null && (unprotect = SecureStore.unprotect(string)) != null) {
            edit(new Edit() { // from class: app.androidfarming.AccountStore.10
                @Override // app.androidfarming.AccountStore.Edit
                public boolean apply(List<Account> list) {
                    if (!list.isEmpty()) {
                        return false;
                    }
                    try {
                        JSONArray jSONArray = new JSONObject(unprotect).getJSONArray("accounts");
                        for (int i = 0; i < jSONArray.length(); i++) {
                            Account fromJson = Account.fromJson(jSONArray.getJSONObject(i));
                            if (fromJson.id.length() != 0) {
                                fromJson.slot = AccountStore.freeSlot(list);
                                list.add(fromJson);
                            }
                        }
                        return true;
                    } catch (JSONException e) {
                        return false;
                    }
                }
            });
            if (this.dataFile.exists()) {
                sharedPreferences.edit().remove("data").apply();
            }
        }
    }
}
