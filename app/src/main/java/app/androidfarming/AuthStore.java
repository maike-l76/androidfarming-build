package app.androidfarming;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Authenticator entries: a label, the account it belongs to, and its TOTP secret.
 * Secrets are stored encrypted with the Android Keystore (SecureStore), one value per entry.
 * The backup carries them inside the PIN-encrypted .swbk file, in plain form, like the cookies.
 */
final class AuthStore {
    private static final String FILE = "authenticator";
    private static final String KEY = "entries";
    static final int MAX = 200;

    /** One authenticator entry. */
    static final class Entry {
        String id;
        String label;
        String accountId;
        /** The secret as typed by the user (plain in memory only). */
        String secret;

        String code(long timeMillis) {
            return Totp.code(Totp.decodeSecret(secret), timeMillis);
        }
    }

    private AuthStore() {
    }

    private static SharedPreferences sp(Context context) {
        return context.getSharedPreferences(FILE, 0);
    }

    /** All entries, in the order they were added. */
    static synchronized List<Entry> all(Context context) {
        List<Entry> list = new ArrayList<>();
        JSONArray array = readArray(context);
        for (int i = 0; i < array.length(); i++) {
            Entry entry = fromStored(array.optJSONObject(i));
            if (entry != null) {
                list.add(entry);
            }
        }
        return list;
    }

    /** Entries that belong to one account. */
    static List<Entry> forAccount(Context context, String accountId) {
        List<Entry> out = new ArrayList<>();
        for (Entry entry : all(context)) {
            if (accountId != null && accountId.equals(entry.accountId)) {
                out.add(entry);
            }
        }
        return out;
    }

    /** Adds an entry. The secret must already be checked with Totp.validSecret. Returns false when full or unsaved. */
    static synchronized boolean add(Context context, String accountId, String label, String secret) {
        JSONArray array = readArray(context);
        if (array.length() >= MAX) {
            return false;
        }
        Entry entry = new Entry();
        entry.id = UUID.randomUUID().toString();
        entry.label = label;
        entry.accountId = accountId;
        if (!Totp.validSecret(secret)) {
            return false;
        }
        entry.secret = secret.replace(" ", "").replace("-", "").replace("=", "").toUpperCase(java.util.Locale.ROOT);
        try {
            array.put(stored(entry));
            return write(context, array);
        } catch (Exception e) {
            return false;
        }
    }

    static synchronized void remove(Context context, String id) {
        JSONArray array = readArray(context);
        JSONArray kept = new JSONArray();
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item != null && !id.equals(item.optString("id"))) {
                kept.put(item);
            }
        }
        write(context, kept);
    }

    /** Removes every entry of an account, used when the account itself is removed. */
    static synchronized void removeForAccount(Context context, String accountId) {
        JSONArray array = readArray(context);
        JSONArray kept = new JSONArray();
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item != null && !accountId.equals(item.optString("accountId"))) {
                kept.put(item);
            }
        }
        write(context, kept);
    }

    /** Entries as they go into a backup: plain secrets, inside the encrypted backup file only. */
    static JSONArray toBackupJson(Context context) throws JSONException {
        JSONArray out = new JSONArray();
        for (Entry entry : all(context)) {
            out.put(new JSONObject()
                    .put("id", entry.id)
                    .put("label", entry.label == null ? "" : entry.label)
                    .put("accountId", entry.accountId == null ? "" : entry.accountId)
                    .put("secret", entry.secret));
        }
        return out;
    }

    /**
     * Adds the entries of a backup that this phone does not have yet (same id = same entry).
     * Entries already here are kept as they are. Entries with a bad secret are skipped.
     */
    static synchronized void restoreFromBackup(Context context, JSONArray items) throws JSONException {
        if (items == null) {
            return;
        }
        JSONArray array = readArray(context);
        java.util.HashSet<String> have = new java.util.HashSet<>();
        for (int i = 0; i < array.length(); i++) {
            have.add(array.optJSONObject(i) == null ? "" : array.optJSONObject(i).optString("id"));
        }
        for (int i = 0; i < items.length() && array.length() < MAX; i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null) {
                continue;
            }
            Entry entry = new Entry();
            entry.id = item.optString("id", "");
            entry.label = item.optString("label", "");
            entry.accountId = item.optString("accountId", "");
            entry.secret = item.optString("secret", "");
            if (entry.id.isEmpty() || have.contains(entry.id) || !Totp.validSecret(entry.secret)) {
                continue;
            }
            have.add(entry.id);
            array.put(stored(entry));
        }
        write(context, array);
    }

    private static Entry fromStored(JSONObject item) {
        if (item == null) {
            return null;
        }
        String secret = SecureStore.unprotect(item.optString("secret", ""));
        if (secret == null) {
            return null;
        }
        Entry entry = new Entry();
        entry.id = item.optString("id");
        entry.label = item.optString("label");
        entry.accountId = item.optString("accountId");
        entry.secret = secret;
        return entry;
    }

    private static JSONObject stored(Entry entry) throws JSONException {
        return new JSONObject()
                .put("id", entry.id)
                .put("label", entry.label == null ? "" : entry.label)
                .put("accountId", entry.accountId == null ? "" : entry.accountId)
                .put("secret", SecureStore.protect(entry.secret));
    }

    private static JSONArray readArray(Context context) {
        try {
            return new JSONArray(sp(context).getString(KEY, "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    private static boolean write(Context context, JSONArray array) {
        return sp(context).edit().putString(KEY, array.toString()).commit();
    }
}
