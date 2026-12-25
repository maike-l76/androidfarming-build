package app.androidfarming;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Private, app-local library for user-supplied page profile and cover images. */
public final class PagePhotoLibrary {
    public static final String PROFILE = "profile";
    public static final String COVER = "cover";
    private PagePhotoLibrary() {}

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
        File out = new File(dir, System.currentTimeMillis() + "-" + java.util.UUID.randomUUID().toString().substring(0,8) + ext);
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

    public static Uri uri(Context c, String type, String name) {
        if (name == null || name.contains("/") || name.contains("\\\\")) return null;
        File f = new File(folder(c, type), name);
        return f.isFile() ? Uri.fromFile(f) : null;
    }

    public static void delete(Context c, String type, String name) {
        Uri ignored = uri(c, type, name);
        if (ignored != null) new File(folder(c, type), name).delete();
    }
}
