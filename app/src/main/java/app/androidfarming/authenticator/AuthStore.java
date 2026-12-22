package app.androidfarming.authenticator;

import app.androidfarming.DriveSync;
import app.androidfarming.SecureStore;
import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Authenticator entries: a label, the account it belongs to, and its TOTP secret.
 * Secrets are stored encrypted with the Android Keystore (SecureStore), one value per entry.
 * The backup carries them inside the PIN-encrypted .swbk file, in plain form, like the cookies.
 */
public final class AuthStore {
    private static final String FILE = "authenticator";
    private static final String KEY = "entries";
    public static final int MAX = 200;

    /** One authenticator entry. */
    public static final class Entry {
        String id;
        String label;
        String accountId;
        /** The secret as typed by the user (plain in memory only). */
        String secret;
        int digits = Totp.DIGITS;
        String algorithm = Totp.DEFAULT_ALGORITHM;
        int period = (int) Totp.STEP_SECONDS;

        String code(long timeMillis) {
            return Totp.code(Totp.decodeSecret(secret), timeMillis, digits, algorithm, period);
        }

        int secondsLeft(long timeMillis) {
            return Totp.secondsLeft(timeMillis, period);
        }
    }

    private AuthStore() {
    }

    private static SharedPreferences sp(Context context) {
        return context.getSharedPreferences(FILE, 0);
    }

    /** All entries, in the order they were added. Empty when the list cannot be read. */
    public static synchronized List<Entry> all(Context context) {
        List<Entry> list = new ArrayList<>();
        JSONArray array = readArray(context);
        if (array == null) {
            return list;
        }
        for (int i = 0; i < array.length(); i++) {
            Entry entry = fromStored(array.optJSONObject(i));
            if (entry != null) {
                list.add(entry);
            }
        }
        return list;
    }

    /** Entries that belong to one account. */
    public static List<Entry> forAccount(Context context, String accountId) {
        List<Entry> out = new ArrayList<>();
        for (Entry entry : all(context)) {
            if (accountId != null && accountId.equals(entry.accountId)) {
                out.add(entry);
            }
        }
        return out;
    }

    /**
     * Adds an entry. The secret must already be checked with Totp.validSecret.
     * Returns false when the list is full, the secret is already saved, the list cannot be read, or nothing was saved.
     */
    public static synchronized boolean add(Context context, String accountId, String label, String secret) {
        Totp.Spec spec = new Totp.Spec();
        spec.secret = secret;
        return add(context, accountId, label, spec);
    }

    /** Adds an entry with its own digits, algorithm and period (from an otpauth link). */
    public static synchronized boolean add(Context context, String accountId, String label, Totp.Spec spec) {
        String secret = spec.secret;
        if (!Totp.validSecret(secret)) {
            return false;
        }
        String normalized = normalize(secret);
        JSONArray array = readArray(context);
        if (array == null || array.length() >= MAX || hasSecret(array, normalized)) {
            return false;
        }
        Entry entry = new Entry();
        entry.id = UUID.randomUUID().toString();
        entry.label = label;
        entry.accountId = accountId;
        entry.secret = normalized;
        entry.digits = spec.digits == 8 ? 8 : Totp.DIGITS;
        entry.algorithm = validAlgorithm(spec.algorithm);
        entry.period = validPeriod(spec.period);
        try {
            array.put(stored(entry));
        } catch (Exception e) {
            return false;
        }
        if (!write(context, array)) {
            return false;
        }
        DriveSync.onChanged(context); // authenticator entries are part of the Drive backup
        return true;
    }

    /** Removes one entry. Returns false when the list cannot be read or nothing was saved. */
    public static synchronized boolean remove(Context context, String id) {
        JSONArray array = readArray(context);
        if (array == null) {
            return false;
        }
        JSONArray kept = new JSONArray();
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item != null && !id.equals(item.optString("id"))) {
                kept.put(item);
            }
        }
        if (!write(context, kept)) {
            return false;
        }
        DriveSync.onChanged(context);
        return true;
    }

    /**
     * Entries as they go into a backup: plain secrets, inside the encrypted backup file only.
     * Throws when the stored list is damaged, so a backup never replaces the entries with an empty list.
     */
    public static JSONArray toBackupJson(Context context) throws JSONException {
        if (readArray(context) == null) {
            throw new JSONException("authenticator entries could not be read");
        }
        JSONArray out = new JSONArray();
        for (Entry entry : all(context)) {
            out.put(new JSONObject()
                    .put("id", entry.id)
                    .put("label", entry.label == null ? "" : entry.label)
                    .put("accountId", entry.accountId == null ? "" : entry.accountId)
                    .put("secret", entry.secret)
                    .put("digits", entry.digits)
                    .put("algorithm", entry.algorithm)
                    .put("period", entry.period));
        }
        return out;
    }

    /**
     * Adds the entries of a backup that this phone does not have yet (same id, or same secret, is the same entry).
     * Entries already here are kept as they are. Entries with a bad secret are skipped.
     * Returns false when the list cannot be read or saved; the caller must then stop the restore.
     */
    public static synchronized boolean restoreFromBackup(Context context, JSONArray items) throws JSONException {
        JSONArray array = readArray(context);
        if (array == null) {
            return false;
        }
        if (items == null) {
            return true;
        }
        HashSet<String> have = new HashSet<>();
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item != null) {
                have.add(item.optString("id"));
            }
        }
        boolean added = false;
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
            entry.digits = item.optInt("digits", Totp.DIGITS) == 8 ? 8 : Totp.DIGITS;
            entry.algorithm = validAlgorithm(item.optString("algorithm", Totp.DEFAULT_ALGORITHM));
            entry.period = validPeriod(item.optInt("period", (int) Totp.STEP_SECONDS));
            if (entry.id.isEmpty() || have.contains(entry.id) || !Totp.validSecret(entry.secret)) {
                continue;
            }
            entry.secret = normalize(entry.secret);
            if (hasSecret(array, entry.secret)) {
                continue;
            }
            have.add(entry.id);
            array.put(stored(entry));
            added = true;
        }
        return !added || write(context, array);
    }

    /** Cleans a typed secret: no spaces, dashes or padding, upper case. */
    private static String normalize(String secret) {
        return secret.replace(" ", "").replace("-", "").replace("=", "").toUpperCase(Locale.ROOT);
    }

    /** True when a stored entry already has this secret (normalized). */
    private static boolean hasSecret(JSONArray array, String normalized) {
        for (int i = 0; i < array.length(); i++) {
            Entry have = fromStored(array.optJSONObject(i));
            if (have != null && normalize(have.secret).equals(normalized)) {
                return true;
            }
        }
        return false;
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
        entry.digits = item.optInt("digits", Totp.DIGITS) == 8 ? 8 : Totp.DIGITS;
        entry.algorithm = validAlgorithm(item.optString("algorithm", Totp.DEFAULT_ALGORITHM));
        entry.period = validPeriod(item.optInt("period", (int) Totp.STEP_SECONDS));
        return entry;
    }

    private static String validAlgorithm(String value) {
        String alg = value == null ? "" : value.toUpperCase(Locale.ROOT);
        return alg.equals("SHA256") || alg.equals("SHA512") ? alg : Totp.DEFAULT_ALGORITHM;
    }

    private static int validPeriod(int value) {
        return value >= 15 && value <= 120 ? value : (int) Totp.STEP_SECONDS;
    }

    private static JSONObject stored(Entry entry) throws JSONException {
        return new JSONObject()
                .put("id", entry.id)
                .put("label", entry.label == null ? "" : entry.label)
                .put("accountId", entry.accountId == null ? "" : entry.accountId)
                .put("secret", SecureStore.protect(entry.secret))
                .put("digits", entry.digits)
                .put("algorithm", entry.algorithm)
                .put("period", entry.period);
    }

    /** The stored list, or null when it is damaged. A damaged list is never written over. */
    private static JSONArray readArray(Context context) {
        try {
            return new JSONArray(sp(context).getString(KEY, "[]"));
        } catch (JSONException e) {
            return null;
        }
    }

    private static boolean write(Context context, JSONArray array) {
        return sp(context).edit().putString(KEY, array.toString()).commit();
    }
}
