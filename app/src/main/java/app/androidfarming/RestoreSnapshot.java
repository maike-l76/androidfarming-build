package app.androidfarming;

import android.content.Context;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * A safety copy of this device's data (accounts, Work Places, links, history, SMM and settings), taken right before a restore. It is encrypted with the
 * device key (SecureStore), like the normal account data, and the last few copies are kept. If a
 * restore fails half-way, the newest copy is put back, so a failed restore never leaves the
 * device with a mix of old and new accounts.
 */
final class RestoreSnapshot {
    private static final int KEEP = 3;
    private static final String DIR = "restore_snapshots";
    private static final String PREFIX = "snap_";
    private static final String SUFFIX = ".dat";

    private RestoreSnapshot() {
    }

    /** Writes a copy of the current accounts and marked pages. Throws if it cannot be verified. */
    static File save(Context c) throws Exception {
        List<Account> all = AccountStore.get(c).allForBackup(); // throws when the accounts are damaged: no copy of nothing
        JSONArray accounts = new JSONArray();
        for (Account account : all) {
            accounts.put(account.toJson());
        }
        JSONArray marks = new JSONArray();
        for (String id : Prefs.marked(c)) {
            marks.put(id);
        }
        JSONObject root = new JSONObject()
                .put("v", 3)
                .put("created", System.currentTimeMillis())
                .put("accounts", accounts)
                .put("marked", marks)
                .put("workPlaces", Backup.workPlacesJson(c))
                .put("links", Backup.linksJson(c))
                .put("history", LinkHistory.toJsonArray(c))
                .put("smm", SmmStore.toBackupJson(c))
                .put("linkProgress", Backup.linkProgressJson(c))
                .put("workPlaceCurrent", WorkPlaceStore.currentId(c))
                .put("settings", Backup.settingsOf(c));
        String sealed = SecureStore.protect(root.toString());

        File dir = new File(c.getFilesDir(), DIR);
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("cannot create snapshot folder");
        }
        File target = new File(dir, PREFIX + System.currentTimeMillis() + SUFFIX);
        File tmp = new File(dir, target.getName() + ".tmp");
        write(tmp, sealed);
        // Check the copy can be read back before anything is changed.
        String readBack = read(tmp);
        if (!sealed.equals(readBack) || SecureStore.unprotect(readBack) == null) {
            tmp.delete();
            throw new IOException("snapshot could not be verified");
        }
        if (!tmp.renameTo(target)) {
            tmp.delete();
            throw new IOException("snapshot rename failed");
        }
        prune(dir);
        return target;
    }

    /** Puts the newest safety copy back. Returns false when there is none or it cannot be read. */
    static boolean restoreLatest(Context c) {
        try {
            File newest = newest(new File(c.getFilesDir(), DIR));
            if (newest == null) {
                return false;
            }
            String json = SecureStore.unprotect(read(newest));
            if (json == null) {
                return false;
            }
            JSONObject root = new JSONObject(json);
            JSONArray accounts = root.getJSONArray("accounts");
            List<Account> list = new ArrayList<>();
            for (int i = 0; i < accounts.length(); i++) {
                list.add(Account.fromJson(accounts.getJSONObject(i)));
            }
            if (!AccountStore.get(c).replaceAll(list)) {
                return false;
            }
            JSONArray places = root.optJSONArray("workPlaces");
            if (places != null) {
                List<WorkPlaceStore.WorkPlace> restored = new ArrayList<>();
                for (int i = 0; i < places.length(); i++) {
                    JSONObject o = places.getJSONObject(i);
                    WorkPlaceStore.WorkPlace place = new WorkPlaceStore.WorkPlace();
                    place.id = o.optString("id");
                    place.name = o.optString("name");
                    place.created = o.optLong("created");
                    restored.add(place);
                }
                if (!WorkPlaceStore.replaceAll(c, restored)) {
                    return false;
                }
            }
            JSONArray savedLinks = root.optJSONArray("links");
            if (savedLinks != null) {
                List<SavedLink> links = new ArrayList<>();
                for (int i = 0; i < savedLinks.length(); i++) {
                    links.add(SavedLink.fromJson(savedLinks.getJSONObject(i)));
                }
                if (!LinkStore.get(c).replaceAll(links)) {
                    return false;
                }
            }
            JSONArray history = root.optJSONArray("history");
            if (history != null && !LinkHistory.replaceAll(c, history)) {
                return false;
            }
            JSONObject smm = root.optJSONObject("smm");
            if (smm != null) {
                SmmStore.restoreSnapshot(c, smm);
            }
            Backup.applyLinkProgress(c, root.optJSONArray("linkProgress"));
            String current = root.optString("workPlaceCurrent", "");
            if (!current.isEmpty()) {
                WorkPlaceStore.setCurrent(c, current);
            }
            Backup.applySettings(c, root.optJSONObject("settings"));
            JSONArray marks = root.optJSONArray("marked");
            List<String> ids = new ArrayList<>();
            if (marks != null) {
                for (int i = 0; i < marks.length(); i++) {
                    ids.add(marks.optString(i));
                }
            }
            Prefs.retainMarked(c, ids);
            for (String id : ids) {
                Prefs.setMarked(c, id, true);
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static File newest(File dir) {
        File[] files = dir.listFiles((d, name) -> name.startsWith(PREFIX) && name.endsWith(SUFFIX));
        if (files == null || files.length == 0) {
            return null;
        }
        Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        return files[0];
    }

    private static void prune(File dir) {
        File[] files = dir.listFiles((d, name) -> name.startsWith(PREFIX) && name.endsWith(SUFFIX));
        if (files == null || files.length <= KEEP) {
            return;
        }
        Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        for (int i = KEEP; i < files.length; i++) {
            files[i].delete();
        }
    }

    private static void write(File file, String text) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
            out.getFD().sync();
        }
    }

    private static String read(File file) throws IOException {
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] buf = new byte[(int) file.length()];
            int off = 0;
            while (off < buf.length) {
                int n = in.read(buf, off, buf.length - off);
                if (n <= 0) {
                    break;
                }
                off += n;
            }
            return new String(buf, 0, off, StandardCharsets.UTF_8);
        }
    }
}
