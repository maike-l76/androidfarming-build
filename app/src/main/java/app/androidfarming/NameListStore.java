package app.androidfarming;

import android.content.Context;
import android.net.Uri;
import android.database.Cursor;
import android.provider.OpenableColumns;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.JSONObject;

/** User TXT lists are kept only in app-private internal storage. */
public final class NameListStore {
    private static final String PREFS = "private_name_lists";
    private static final String USED = "used_";
    private static final Random RANDOM = new Random();
    private NameListStore() {}

    public static final class ListInfo {
        public final String fileName, displayName;
        public final int total, used;
        ListInfo(String f, String d, int t, int u) { fileName=f; displayName=d; total=t; used=u; }
    }

    private static File folder(Context c) {
        File f = new File(c.getFilesDir(), "private_name_lists");
        if (!f.exists()) f.mkdirs();
        return f;
    }

    private static String displayName(Context c, Uri uri, String fallback) {
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(uri, null, null, null, null);
            if (cur != null && cur.moveToFirst()) {
                int i = cur.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (i >= 0) return cur.getString(i);
            }
        } catch (Exception ignored) {
        } finally { if (cur != null) cur.close(); }
        return fallback == null ? "names.txt" : fallback;
    }

    public static String importFile(Context c, Uri uri, String fallback) throws Exception {
        String safe = displayName(c, uri, fallback).replaceAll("[^\\p{L}\\p{N}._ -]", "_").trim();
        if (safe.isEmpty()) safe = "names.txt";
        if (!safe.toLowerCase(Locale.ROOT).endsWith(".txt")) safe += ".txt";
        File out = new File(folder(c), System.currentTimeMillis() + "_" + safe);
        int count = 0;
        try (InputStream in = c.getContentResolver().openInputStream(uri);
             BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
             FileOutputStream stream = new FileOutputStream(out)) {
            String line;
            while ((line = reader.readLine()) != null) {
                String value = line.replace("\uFEFF", "").trim();
                if (value.isEmpty()) continue;
                stream.write((value + "\n").getBytes(StandardCharsets.UTF_8));
                count++;
            }
        }
        if (count == 0) { out.delete(); throw new IllegalArgumentException("No names found; use one name per line."); }
        return String.valueOf(count);
    }

    private static ArrayList<String> readNames(File file) {
        ArrayList<String> names = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) if (!line.trim().isEmpty()) names.add(line.trim());
        } catch (Exception ignored) {}
        return names;
    }

    public static List<ListInfo> list(Context c) {
        ArrayList<ListInfo> result = new ArrayList<>();
        File[] files = folder(c).listFiles((dir, name) -> name.endsWith(".txt"));
        if (files == null) return result;
        Arrays.sort(files, (a,b) -> a.getName().compareTo(b.getName()));
        for (File f : files) {
            int total = readNames(f).size();
            int used = c.getSharedPreferences(PREFS, 0).getInt(USED + f.getName(), 0);
            result.add(new ListInfo(f.getName(), f.getName().replaceFirst("^\\d+_", ""), total, used));
        }
        return result;
    }

    public static String nextNameJson(Context c) {
        ArrayList<String> names = new ArrayList<>(), owners = new ArrayList<>();
        File[] files = folder(c).listFiles((dir, name) -> name.endsWith(".txt"));
        if (files != null) for (File f : files) {
            for (String name : readNames(f)) { names.add(name); owners.add(f.getName()); }
        }
        if (names.isEmpty()) return "{}";
        int i = RANDOM.nextInt(names.size());
        try { return new JSONObject().put("name", names.get(i)).put("file", owners.get(i)).toString(); }
        catch (Exception e) { return "{}"; }
    }

    public static void markUsed(Context c, String fileName) {
        if (fileName == null || fileName.contains("/") || fileName.contains("\\")) return;
        File f = new File(folder(c), fileName);
        if (!f.isFile()) return;
        android.content.SharedPreferences p = c.getSharedPreferences(PREFS, 0);
        p.edit().putInt(USED + fileName, p.getInt(USED + fileName, 0) + 1).apply();
    }

    public static void remove(Context c, String fileName) {
        if (fileName == null || fileName.contains("/") || fileName.contains("\\")) return;
        new File(folder(c), fileName).delete();
        c.getSharedPreferences(PREFS, 0).edit().remove(USED + fileName).apply();
    }
}
