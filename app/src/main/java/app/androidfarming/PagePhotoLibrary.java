package app.androidfarming;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import androidx.core.content.FileProvider;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Private, app-local library for user-supplied page profile and cover images. */
public final class PagePhotoLibrary {
    public static final String PROFILE = "profile";
    public static final String COVER = "cover";
    private static final long RESERVATION_MAX_AGE_MS = 30000L;
    private static final Object USAGE_LOCK = new Object();

    private PagePhotoLibrary() {}

    public static final class ProfileReservation {
        public final String token;
        public final String filename;
        ProfileReservation(String token, String filename) {
            this.token = token;
            this.filename = filename;
        }
    }

    private static final class Usage {
        final Set<String> used = new HashSet<>();
        final List<String[]> reserved = new ArrayList<>();
    }

    private static File folder(Context c, String type) {
        if (!PROFILE.equals(type) && !COVER.equals(type)) throw new IllegalArgumentException("Invalid photo type");
        File dir = new File(new File(c.getFilesDir(), "page_photo_library"), type);
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public static String save(Context c, String type, Uri source) throws Exception {
        if (source == null) throw new IllegalArgumentException("No image selected");
        String mime = c.getContentResolver().getType(source);
        if (mime == null || !mime.toLowerCase(java.util.Locale.ROOT).startsWith("image/"))
            throw new IllegalArgumentException("Please select an image");
        File dir = folder(c, type);
        String original = displayName(c, source);
        String ext = original != null && original.lastIndexOf('.') >= 0
                ? original.substring(original.lastIndexOf('.')).replaceAll("[^A-Za-z0-9.]", "")
                : ".img";
        File out = new File(dir, System.currentTimeMillis() + "-" + UUID.randomUUID().toString().substring(0, 8) + ext);
        long total = 0;
        try (InputStream in = c.getContentResolver().openInputStream(source);
             FileOutputStream stream = new FileOutputStream(out)) {
            if (in == null) throw new IllegalStateException("Cannot read selected image");
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) != -1) {
                total += n;
                if (total > 15L * 1024L * 1024L) throw new IllegalArgumentException("Image must be 15 MB or smaller");
                stream.write(buffer, 0, n);
            }
            stream.flush();
        } catch (Exception e) {
            out.delete();
            throw e;
        }
        return out.getName();
    }

    private static String displayName(Context c, Uri uri) {
        try (Cursor cur = c.getContentResolver().query(uri, null, null, null, null)) {
            if (cur != null && cur.moveToFirst()) {
                int col = cur.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (col >= 0) return cur.getString(col);
            }
        } catch (Exception ignored) {}
        return "image";
    }

    public static List<String> list(Context c, String type) {
        File[] files = folder(c, type).listFiles();
        List<String> names = new ArrayList<>();
        if (files != null) for (File f : files) if (f.isFile() && f.length() > 0) names.add(f.getName());
        Collections.sort(names, Collections.reverseOrder());
        return names;
    }

    /**
     * Reserves a never-before-used profile image across all isolated browser processes.
     * The small file lock prevents two account windows from choosing the same photo.
     */
    public static ProfileReservation reserveNextProfile(Context c) {
        List<String> profiles = list(c, PROFILE);
        if (profiles.isEmpty()) return null;
        synchronized (USAGE_LOCK) {
            File stateFile = new File(c.getFilesDir(), "profile-photo-usage.txt");
            try (RandomAccessFile raf = new RandomAccessFile(stateFile, "rw");
                 FileChannel channel = raf.getChannel();
                 FileLock ignored = channel.lock()) {
                Usage usage = readUsage(raf);
                long now = System.currentTimeMillis();
                usage.reserved.removeIf(row -> now - Long.parseLong(row[1]) > RESERVATION_MAX_AGE_MS);
                Set<String> blocked = new HashSet<>(usage.used);
                for (String[] row : usage.reserved) blocked.add(row[2]);
                List<String> available = new ArrayList<>();
                for (String name : profiles) if (!blocked.contains(name)) available.add(name);
                if (available.isEmpty()) {
                    writeUsage(raf, usage);
                    return null;
                }
                Collections.shuffle(available);
                String filename = available.get(0);
                String token = UUID.randomUUID().toString();
                usage.reserved.add(new String[]{token, String.valueOf(now), filename});
                writeUsage(raf, usage);
                return new ProfileReservation(token, filename);
            } catch (Exception e) {
                return null;
            }
        }
    }

    public static void completeProfileReservation(Context c, String token) {
        updateReservation(c, token, true);
    }

    public static void releaseProfileReservation(Context c, String token) {
        updateReservation(c, token, false);
    }

    private static void updateReservation(Context c, String token, boolean markUsed) {
        if (token == null || token.isEmpty()) return;
        synchronized (USAGE_LOCK) {
            File stateFile = new File(c.getFilesDir(), "profile-photo-usage.txt");
            try (RandomAccessFile raf = new RandomAccessFile(stateFile, "rw");
                 FileChannel channel = raf.getChannel();
                 FileLock ignored = channel.lock()) {
                Usage usage = readUsage(raf);
                String filename = null;
                for (int i = usage.reserved.size() - 1; i >= 0; i--) {
                    String[] row = usage.reserved.get(i);
                    if (token.equals(row[0])) {
                        filename = row[2];
                        usage.reserved.remove(i);
                        break;
                    }
                }
                if (markUsed && filename != null) usage.used.add(filename);
                writeUsage(raf, usage);
            } catch (Exception ignored) {}
        }
    }

    private static Usage readUsage(RandomAccessFile raf) throws IOException {
        Usage usage = new Usage();
        long length = raf.length();
        if (length <= 0 || length > 1024 * 1024) return usage;
        byte[] bytes = new byte[(int) length];
        raf.seek(0);
        raf.readFully(bytes);
        String content = new String(bytes, StandardCharsets.UTF_8);
        for (String line : content.split("\\R")) {
            String[] parts = line.split("\\t", -1);
            if (parts.length == 2 && "U".equals(parts[0])) usage.used.add(parts[1]);
            else if (parts.length == 4 && "R".equals(parts[0])) {
                try { usage.reserved.add(new String[]{parts[1], parts[2], parts[3]}); }
                catch (Exception ignored) {}
            }
        }
        return usage;
    }

    private static void writeUsage(RandomAccessFile raf, Usage usage) throws IOException {
        StringBuilder out = new StringBuilder();
        for (String name : usage.used) out.append("U").append((char) 9).append(name).append((char) 10);
        for (String[] row : usage.reserved) {
            out.append("R").append((char) 9).append(row[0]).append((char) 9)
                    .append(row[1]).append((char) 9).append(row[2]).append((char) 10);
        }
        raf.setLength(0);
        raf.seek(0);
        raf.write(out.toString().getBytes(StandardCharsets.UTF_8));
        raf.getFD().sync();
    }

    public static int usedProfileCount(Context c) {
        synchronized (USAGE_LOCK) {
            File stateFile = new File(c.getFilesDir(), "profile-photo-usage.txt");
            try (RandomAccessFile raf = new RandomAccessFile(stateFile, "rw");
                 FileChannel channel = raf.getChannel();
                 FileLock ignored = channel.lock()) {
                Usage usage = readUsage(raf);
                long now = System.currentTimeMillis();
                usage.reserved.removeIf(row -> now - Long.parseLong(row[1]) > RESERVATION_MAX_AGE_MS);
                writeUsage(raf, usage);
                return usage.used.size();
            } catch (Exception e) { return 0; }
        }
    }

    public static int remainingProfileCount(Context c) {
        synchronized (USAGE_LOCK) {
            File stateFile = new File(c.getFilesDir(), "profile-photo-usage.txt");
            try (RandomAccessFile raf = new RandomAccessFile(stateFile, "rw");
                 FileChannel channel = raf.getChannel();
                 FileLock ignored = channel.lock()) {
                Usage usage = readUsage(raf);
                long now = System.currentTimeMillis();
                usage.reserved.removeIf(row -> now - Long.parseLong(row[1]) > RESERVATION_MAX_AGE_MS);
                Set<String> blocked = new HashSet<>(usage.used);
                for (String[] row : usage.reserved) blocked.add(row[2]);
                writeUsage(raf, usage);
                int count = 0;
                for (String name : list(c, PROFILE)) if (!blocked.contains(name)) count++;
                return count;
            } catch (Exception e) { return 0; }
        }
    }


    private static File selectionFolder(Context c) {
        File dir = new File(c.getFilesDir(), "page-photo-selection");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    private static void validateType(String type) {
        if (!PROFILE.equals(type) && !COVER.equals(type)) throw new IllegalArgumentException("Invalid photo type");
    }

    /** Cross-process selection storage: browser windows run in isolated Android processes. */
    public static void setSelected(Context c, String type, String filename) {
        validateType(type);
        if (filename == null || filename.isEmpty()) {
            clearSelected(c, type);
            return;
        }
        synchronized (USAGE_LOCK) {
            File dir = selectionFolder(c);
            File lockFile = new File(dir, "selection.lock");
            try (RandomAccessFile lockRaf = new RandomAccessFile(lockFile, "rw");
                 FileChannel channel = lockRaf.getChannel();
                 FileLock ignored = channel.lock()) {
                File target = new File(dir, type + ".txt");
                File temp = new File(dir, type + "-" + UUID.randomUUID() + ".tmp");
                try (FileOutputStream out = new FileOutputStream(temp)) {
                    out.write(filename.getBytes(StandardCharsets.UTF_8));
                    out.flush();
                    out.getFD().sync();
                }
                if (target.exists() && !target.delete()) {
                    temp.delete();
                    return;
                }
                if (!temp.renameTo(target)) {
                    try (InputStream in = new java.io.FileInputStream(temp);
                         FileOutputStream out = new FileOutputStream(target)) {
                        byte[] buffer = new byte[1024];
                        int n;
                        while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                        out.flush();
                        out.getFD().sync();
                    }
                    temp.delete();
                }
            } catch (Exception ignored) {}
        }
        // Keep the original preference in sync for older screens and older app code.
        c.getSharedPreferences("page_photo_selection", Context.MODE_PRIVATE).edit().putString(type, filename).apply();
    }

    public static String getSelected(Context c, String type) {
        validateType(type);
        synchronized (USAGE_LOCK) {
            File dir = selectionFolder(c);
            File lockFile = new File(dir, "selection.lock");
            try (RandomAccessFile lockRaf = new RandomAccessFile(lockFile, "rw");
                 FileChannel channel = lockRaf.getChannel();
                 FileLock ignored = channel.lock()) {
                File selected = new File(dir, type + ".txt");
                if (selected.isFile()) {
                    try (InputStream in = new java.io.FileInputStream(selected)) {
                        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                        byte[] buffer = new byte[512];
                        int n;
                        while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                        String value = out.toString("UTF-8").trim();
                        return value.isEmpty() ? null : value;
                    }
                }
                String legacy = c.getSharedPreferences("page_photo_selection", Context.MODE_PRIVATE).getString(type, null);
                if (legacy != null && !legacy.isEmpty()) {
                    File temp = new File(dir, type + "-" + UUID.randomUUID() + ".tmp");
                    try (FileOutputStream out = new FileOutputStream(temp)) {
                        out.write(legacy.getBytes(StandardCharsets.UTF_8));
                        out.flush();
                        out.getFD().sync();
                    }
                    if (!temp.renameTo(selected)) temp.delete();
                    return legacy;
                }
            } catch (Exception ignored) {}
        }
        return null;
    }

    public static void clearSelected(Context c, String type) {
        validateType(type);
        synchronized (USAGE_LOCK) {
            File dir = selectionFolder(c);
            File lockFile = new File(dir, "selection.lock");
            try (RandomAccessFile lockRaf = new RandomAccessFile(lockFile, "rw");
                 FileChannel channel = lockRaf.getChannel();
                 FileLock ignored = channel.lock()) {
                File selected = new File(dir, type + ".txt");
                if (selected.exists()) selected.delete();
            } catch (Exception ignored) {}
        }
        c.getSharedPreferences("page_photo_selection", Context.MODE_PRIVATE).edit().remove(type).apply();
    }

    /** Return a content:// URI that WebView can consume through the declared FileProvider. */
    public static Uri uri(Context c, String type, String name) {
        if (name == null || name.contains("/") || name.contains("\\\\")) return null;
        File f = new File(folder(c, type), name);
        if (!f.isFile()) return null;
        try {
            return FileProvider.getUriForFile(c, c.getPackageName() + ".reports", f);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Read a private library image for the WebView's HTML5 drag-and-drop bridge. */
    public static String base64(Context c, String type, String name) {
        if (name == null || name.contains("/") || name.contains("\\\\")) return null;
        File f = new File(folder(c, type), name);
        if (!f.isFile() || f.length() <= 0 || f.length() > 15L * 1024L * 1024L) return null;
        try (InputStream in = new java.io.FileInputStream(f);
             java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            return android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP);
        } catch (IOException e) {
            return null;
        }
    }

    public static void delete(Context c, String type, String name) {
        if (name == null || name.contains("/") || name.contains("\\\\")) return;
        File f = new File(folder(c, type), name);
        if (f.isFile()) f.delete();
    }
}
