package app.androidfarming;

import android.content.Context;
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
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/* loaded from: classes.dex */
public final class LinkStore {
    static final int ADDED = 1;
    static final int EXISTS = 2;
    static final int FULL = 3;
    static final int MAX = 100;
    private static final Object MONITOR = new Object();
    private static LinkStore instance;
    private final File dataFile;
    private final File lockFile;
    private final File tmpFile;
    private final Context app;

    /* loaded from: classes.dex */
    public interface Edit {
        boolean apply(List<SavedLink> list);
    }

    /** The links read from disk. dropped is true when a stored entry failed validation (it is not in list). */
    private static final class Loaded {
        final List<SavedLink> list = new ArrayList<>();
        boolean dropped;
    }

    public static synchronized LinkStore get(Context context) {
        LinkStore linkStore;
        synchronized (LinkStore.class) {
            if (instance == null) {
                instance = new LinkStore(context.getApplicationContext());
            }
            linkStore = instance;
        }
        return linkStore;
    }

    private LinkStore(Context context) {
        this.app = context.getApplicationContext();
        File filesDir = context.getFilesDir();
        this.dataFile = new File(filesDir, "links_v1.json");
        this.tmpFile = new File(filesDir, "links_v1.tmp");
        this.lockFile = new File(filesDir, "links_v1.lock");
    }

    /** The saved links for display. Empty when the file cannot be read. */
    public List<SavedLink> all() {
        Loaded loaded = read();
        return loaded == null ? new ArrayList<SavedLink>() : loaded.list;
    }

    /** Every saved link for a backup. Throws when the file is damaged, so a backup never replaces the links with an empty list. */
    public List<SavedLink> allForBackup() {
        Loaded loaded = read();
        if (loaded == null) {
            throw new IllegalStateException("Saved links could not be read");
        }
        return loaded.list;
    }

    /** Null when the file exists but cannot be read (the main copy and the backup both fail). */
    private Loaded read() {
        if (!this.dataFile.exists()) {
            return new Loaded();
        }
        Loaded loaded = parse(readText(this.dataFile));
        if (loaded == null) {
            // main file damaged: fall back to the last good copy so saved pages are not lost
            File bak = backupFile();
            if (bak.exists()) {
                loaded = parse(readText(bak));
            }
        }
        return loaded;
    }

    private Loaded parse(String readText) {
        if (readText == null) {
            return null;
        }
        try {
            JSONArray jSONArray = new JSONObject(readText).getJSONArray("links");
            Loaded out = new Loaded();
            for (int i = 0; i < jSONArray.length(); i += ADDED) {
                SavedLink fromJson = SavedLink.fromJson(jSONArray.getJSONObject(i));
                if (fromJson.id.length() > 0 && Links.safe(fromJson.url) != null) {
                    out.list.add(fromJson);
                } else {
                    out.dropped = true;
                }
            }
            return out;
        } catch (JSONException e) {
            return null;
        }
    }

    private void write(List<SavedLink> list) throws IOException {
        try {
            JSONArray jSONArray = new JSONArray();
            Iterator<SavedLink> it = list.iterator();
            while (it.hasNext()) {
                jSONArray.put(it.next().toJson());
            }
            JSONObject jSONObject = new JSONObject();
            jSONObject.put("links", jSONArray);
            FileOutputStream fileOutputStream = new FileOutputStream(this.tmpFile);
            try {
                fileOutputStream.write(jSONObject.toString().getBytes(StandardCharsets.UTF_8));
                fileOutputStream.getFD().sync();
            } finally {
                fileOutputStream.close();
            }
            // Keep the previous copy as backup only when it is readable, so a damaged file never
            // overwrites the last good backup.
            if (this.dataFile.exists() && parse(readText(this.dataFile)) != null) {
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

    /** The links that belong to one Work Place, in their saved order. */
    static List<SavedLink> inPlace(List<SavedLink> all, String place) {
        ArrayList<SavedLink> out = new ArrayList<>();
        for (SavedLink link : all) {
            if (place.equals(link.workPlace)) {
                out.add(link);
            }
        }
        return out;
    }

    static int countIn(List<SavedLink> all, String place) {
        int n = 0;
        for (SavedLink link : all) {
            if (place.equals(link.workPlace)) {
                n++;
            }
        }
        return n;
    }

    /** Text of a file, or null when it cannot be read. Used by the other small stores. */
    static String readFile(File file) {
        return readText(file);
    }

    private File backupFile() {
        return new File(this.dataFile.getParentFile(), "links_v1.bak");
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
            // best-effort; the main file is still written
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

    /**
     * Applies a change and saves it. Returns true only when the file was written.
     * Nothing is written when the file cannot be read, or when it holds entries that a write would drop.
     */
    private boolean edit(Edit edit) {
        boolean saved = false;
        synchronized (MONITOR) {
            RandomAccessFile raf = null;
            FileLock lock = null;
            try {
                raf = new RandomAccessFile(this.lockFile, "rw");
                lock = FileLocks.tryAcquire(raf.getChannel());
                if (lock == null) {
                    throw new java.io.IOException("file is busy");
                }
                Loaded loaded = read();
                if (loaded == null || loaded.dropped) {
                    Log.w("LinkStore", "Saved links not changed: the stored file could not be read in full");
                } else if (edit.apply(loaded.list)) {
                    write(loaded.list);
                    saved = true;
                }
            } catch (Throwable th) {
                Log.e("LinkStore", "Could not update saved links", th);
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
            DriveSync.onChanged(this.app); // saved links are part of the Drive backup
        }
        return saved;
    }

    /** Returns ADDED, EXISTS or FULL, or 0 when the link could not be saved. */
    /** Adds a link. A customer number (digits only, may be null) gives it an order id such as AF-0001. */
    public int add(final Context context, final String str, final String str2, final String place, final String phone) {
        final int[] iArr = new int[ADDED];
        boolean saved = edit(new Edit() { // from class: app.androidfarming.LinkStore.9
            @Override // app.androidfarming.LinkStore.Edit
            public boolean apply(List<SavedLink> list) {
                for (SavedLink existing : list) {
                    if (existing.url.equals(str2) && place.equals(existing.workPlace)) {
                        iArr[0] = LinkStore.EXISTS;
                        return false;
                    }
                }
                if (countIn(list, place) >= LinkStore.MAX) {
                    iArr[0] = LinkStore.FULL;
                    return false;
                }
                SavedLink savedLink = new SavedLink();
                savedLink.id = UUID.randomUUID().toString().substring(0, 8);
                savedLink.title = (str == null || str.length() <= 0) ? null : str;
                savedLink.url = str2;
                savedLink.workPlace = place;
                savedLink.created = System.currentTimeMillis();
                if (phone != null && phone.length() > 0) {
                    savedLink.phone = phone;
                    savedLink.orderId = orderIdFor(Prefs.takeOrderNumber(context));
                }
                list.add(0, savedLink);
                iArr[0] = LinkStore.ADDED;
                return true;
            }
        });
        if (iArr[0] == ADDED && !saved) {
            return 0;
        }
        return iArr[0];
    }

    /** Order ids look like AF-0001, AF-0002 … AF-9999, AF-10000. */
    public static String orderIdFor(int number) {
        return String.format(java.util.Locale.US, "AF-%04d", number);
    }

    /** Sets the customer number of a link. The first number given also creates its order id. */
    public void setContact(final String id, final String phone, final Context context) {
        edit(new Edit() { // from class: app.androidfarming.LinkStore.10
            @Override // app.androidfarming.LinkStore.Edit
            public boolean apply(List<SavedLink> list) {
                for (SavedLink savedLink : list) {
                    if (savedLink.id.equals(id)) {
                        savedLink.phone = (phone == null || phone.length() == 0) ? null : phone;
                        if (savedLink.phone != null && savedLink.orderId == null) {
                            savedLink.orderId = orderIdFor(Prefs.takeOrderNumber(context));
                        }
                        return true;
                    }
                }
                return false;
            }
        });
    }

    public int add(final String str, final String str2, final String place) {
        final int[] iArr = new int[ADDED];
        boolean saved = edit(new Edit() { // from class: app.androidfarming.LinkStore.1
            @Override // app.androidfarming.LinkStore.Edit
            public boolean apply(List<SavedLink> list) {
                for (SavedLink existing : list) {
                    if (existing.url.equals(str2) && place.equals(existing.workPlace)) {
                        iArr[0] = LinkStore.EXISTS;
                        return false;
                    }
                }
                if (countIn(list, place) >= LinkStore.MAX) {
                    iArr[0] = LinkStore.FULL;
                    return false;
                }
                SavedLink savedLink = new SavedLink();
                savedLink.id = UUID.randomUUID().toString().substring(0, 8);
                savedLink.title = (str == null || str.length() <= 0) ? null : str;
                savedLink.url = str2;
                savedLink.workPlace = place;
                savedLink.created = System.currentTimeMillis();
                list.add(0, savedLink);
                iArr[0] = LinkStore.ADDED;
                return true;
            }
        });
        if (iArr[0] == ADDED && !saved) {
            return 0;
        }
        return iArr[0];
    }

    public void update(final String str, final String str2, final String str3) {
        edit(new Edit() { // from class: app.androidfarming.LinkStore.2
            @Override // app.androidfarming.LinkStore.Edit
            public boolean apply(List<SavedLink> list) {
                for (SavedLink savedLink : list) {
                    if (savedLink.id.equals(str)) {
                        savedLink.title = (str2 == null || str2.length() <= 0) ? null : str2;
                        savedLink.url = str3;
                        return true;
                    }
                }
                return false;
            }
        });
    }

    /** Replaces every saved link (used to put back a safety copy after a failed restore). Returns true when saved. */
    public boolean replaceAll(final List<SavedLink> incoming) {
        return edit(new Edit() {
            @Override
            public boolean apply(List<SavedLink> list) {
                list.clear();
                list.addAll(incoming);
                return true;
            }
        });
    }

    /**
     * Adds links from a backup. Links already saved here (same id, or same address in the same
     * Work Place) are kept as they are. Returns how many were added.
     * Throws when there are links to add but the file cannot be read or saved, so the restore fails instead of skipping them.
     */
    public int importAll(final List<SavedLink> incoming) {
        if (incoming.isEmpty()) {
            return 0;
        }
        final int[] added = new int[1];
        final boolean[] ready = new boolean[1];
        boolean saved = edit(new Edit() {
            @Override
            public boolean apply(List<SavedLink> list) {
                ready[0] = true;
                for (SavedLink link : incoming) {
                    if (link.id == null || link.id.isEmpty() || link.url == null || link.url.isEmpty()) {
                        continue;
                    }
                    boolean exists = false;
                    for (SavedLink existing : list) {
                        if (existing.id.equals(link.id) || (existing.url.equals(link.url) && existing.workPlace.equals(link.workPlace))) {
                            exists = true;
                            break;
                        }
                    }
                    if (exists || countIn(list, link.workPlace) >= LinkStore.MAX) {
                        continue;
                    }
                    list.add(link);
                    added[0]++;
                }
                return added[0] > 0;
            }
        });
        if (!ready[0]) {
            throw new IllegalStateException("Saved links could not be read");
        }
        if (added[0] > 0 && !saved) {
            throw new IllegalStateException("Saved links could not be saved");
        }
        return added[0];
    }

    /** Removes every link of one Work Place. Returns nothing; the list is saved once. */
    public void removeIn(final String place) {
        edit(new Edit() {
            @Override
            public boolean apply(List<SavedLink> list) {
                return list.removeIf(link -> place.equals(link.workPlace));
            }
        });
    }

    public void remove(final String str) {
        edit(new Edit() { // from class: app.androidfarming.LinkStore.3
            @Override // app.androidfarming.LinkStore.Edit
            public boolean apply(List<SavedLink> list) {
                for (int i = 0; i < list.size(); i += LinkStore.ADDED) {
                    if (list.get(i).id.equals(str)) {
                        list.remove(i);
                        return true;
                    }
                }
                return false;
            }
        });
    }
}
