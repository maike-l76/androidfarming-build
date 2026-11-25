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

    public List<SavedLink> all() {
        List<SavedLink> read = read();
        return read == null ? new ArrayList() : read;
    }

    private List<SavedLink> read() {
        if (!this.dataFile.exists()) {
            return new ArrayList();
        }
        List<SavedLink> list = parse(readText(this.dataFile));
        if (list == null) {
            // main file damaged: fall back to the last good copy so saved pages are not lost
            File bak = backupFile();
            if (bak.exists()) {
                list = parse(readText(bak));
            }
        }
        return list;
    }

    private List<SavedLink> parse(String readText) {
        if (readText == null) {
            return null;
        }
        ArrayList arrayList = new ArrayList();
        try {
            JSONArray jSONArray = new JSONObject(readText).getJSONArray("links");
            for (int i = 0; i < jSONArray.length(); i += ADDED) {
                SavedLink fromJson = SavedLink.fromJson(jSONArray.getJSONObject(i));
                if (fromJson.id.length() > 0 && Links.safe(fromJson.url) != null) {
                    arrayList.add(fromJson);
                }
            }
            return arrayList;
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

    private void edit(Edit edit) {
        synchronized (MONITOR) {
            RandomAccessFile raf = null;
            FileLock lock = null;
            try {
                raf = new RandomAccessFile(this.lockFile, "rw");
                lock = raf.getChannel().lock();
                List<SavedLink> data = read();
                if (data != null && edit.apply(data)) {
                    write(data);
                    DriveSync.onChanged(this.app); // saved links are part of the Drive backup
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
    }

    public int add(final String str, final String str2, final String place) {
        final int[] iArr = new int[ADDED];
        edit(new Edit() { // from class: app.androidfarming.LinkStore.1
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

    /** Replaces every saved link (used to put back a safety copy after a failed restore). */
    public void replaceAll(final List<SavedLink> incoming) {
        edit(new Edit() {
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
     */
    public int importAll(final List<SavedLink> incoming) {
        final int[] added = new int[1];
        edit(new Edit() {
            @Override
            public boolean apply(List<SavedLink> list) {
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
