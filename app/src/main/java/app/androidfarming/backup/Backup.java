package app.androidfarming.backup;

import app.androidfarming.Account;
import app.androidfarming.App;
import app.androidfarming.LinkStore;
import app.androidfarming.Platform;
import app.androidfarming.Prefs;
import app.androidfarming.SavedLink;
import app.androidfarming.WorkPlaceStore;
import android.content.Context;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Backup file (.swbk): every account and page with its saved login and the app settings, locked
 * with the app PIN (AES-256-GCM, key from PBKDF2-SHA256).
 *
 * Layout of the decrypted, decompressed content (format 4 and later):
 *   envelope = {"format":"swbk","v":4,"sha256":<hash of payload>,"payload":"<inner JSON>"}
 *   inner    = {"v":4,"created":..,"accountCount":N,"accounts":[..],"marked":[..],"settings":{..}}
 * The SHA-256 is checked before the inner JSON is read, and the account count must match, so a
 * file that is only partly there is refused instead of being restored half-way.
 * Files made by older versions (no envelope, no settings) are still accepted.
 * The file is test-opened before it is handed back, so a backup that cannot be restored is never written.
 */
public final class Backup {
    /** Password of backups made by older versions (they used a fixed built-in password). */
    private static final int IV = 12;
    private static final int SALT = 16;
    private static final int MAX_ENTRIES = 50000;
    private static final int ROUNDS = 600000;
    private static final int ROUNDS_V1 = 150000;
    private static final int FORMAT = 4;
    /** Current container: "SWBK4". The JSON is gzip-compressed before it is encrypted (much smaller). */
    private static final byte[] MAGIC = {83, 87, 66, 75, 52}; // "SWBK4"

    /** What a backup holds. */
    public static final class Data {
        public final List<Account> accounts = new ArrayList<>();
        public final Set<String> marked = new HashSet<>();
        /** App settings saved with the backup, or null for backups made before settings were included. */
        public JSONObject settings;
        /** Work Places and target links, or null for backups made before they were included. */
        public JSONArray workPlaces;
        public JSONArray links;
        /** Authenticator entries (label, account, secret), or null for backups made before they existed. */
        public JSONArray authenticator;
        /** Which page opened which target link (so restored links do not open the same pages again). */
        public JSONArray history;
        /** Own services (name, min, max, price), or null for backups made before they existed. */
        public JSONArray ownServices;
        /** Permanent order records (order id, counts, WhatsApp number), or null for older backups. */
        public JSONArray orders;
        /** Ids of accounts and pages the user removed, so every phone drops them too; null for older backups. */
        public JSONArray removed;
    }

    private Backup() {
    }

    /** The app settings that travel with a backup (not secrets: sizes, modes and limits only). */
    public static JSONObject settingsOf(Context c) throws JSONException {
        return new JSONObject()
                .put("desktop", Prefs.desktopMode(c))
                .put("dataSaver", Prefs.dataSaver(c))
                .put("popupW", Prefs.popupW(c))
                .put("popupH", Prefs.popupH(c))
                .put("floatMax", Prefs.floatMax(c))
                .put("preloadMax", Prefs.preloadMax(c));
    }

    /** Work Places and their target links, as JSON, for a backup. Throws when they cannot be read. */
    public static JSONArray workPlacesJson(Context c) throws JSONException {
        JSONArray array = new JSONArray();
        for (WorkPlaceStore.WorkPlace place : WorkPlaceStore.allForBackup(c)) {
            array.put(new JSONObject().put("id", place.id).put("name", place.name).put("created", place.created));
        }
        return array;
    }

    public static JSONArray linksJson(Context c) throws JSONException {
        JSONArray array = new JSONArray();
        for (SavedLink link : LinkStore.get(c).allForBackup()) {
            array.put(link.toJson());
        }
        return array;
    }

    /** True when a backup with no accounts still holds something worth keeping: authenticator entries, target links or a Work Place of its own. */
    private static boolean hasOtherData(JSONObject extras) {
        if (extras == null) {
            return false;
        }
        JSONArray authenticator = extras.optJSONArray("authenticator");
        JSONArray links = extras.optJSONArray("links");
        JSONArray places = extras.optJSONArray("workPlaces");
        if ((authenticator != null && authenticator.length() > 0) || (links != null && links.length() > 0)) {
            return true;
        }
        JSONArray own = extras.optJSONArray("ownServices");
        if (own != null && own.length() > 0) {
            return true; // an own service is worth keeping, even with no accounts
        }
        JSONArray orders = extras.optJSONArray("orders");
        if (orders != null && orders.length() > 0) {
            return true; // order history is worth keeping, even with no accounts
        }
        for (int i = 0; places != null && i < places.length(); i++) {
            JSONObject place = places.optJSONObject(i);
            if (place != null && !WorkPlaceStore.DEFAULT_ID.equals(place.optString("id"))) {
                return true;
            }
        }
        return false;
    }

    public static byte[] create(List<Account> list, Set<String> marked, String pin) throws GeneralSecurityException, JSONException {
        return create(list, marked, null, null, pin);
    }

    /** @param extras optional {"workPlaces": [...], "links": [...]} saved next to the accounts. */
    public static byte[] create(List<Account> list, Set<String> marked, JSONObject settings, JSONObject extras, String pin) throws GeneralSecurityException, JSONException {
        if (pin == null || pin.length() < 12) {
            throw new GeneralSecurityException("backup passphrase must be at least 12 characters");
        }
        JSONArray accounts = new JSONArray();
        HashSet<String> ids = new HashSet<>();
        for (Account account : list) {
            // Only accounts that open() would keep, so the self-check compares like with like.
            if (!account.isEmpty() && account.id.length() > 0 && account.id.length() <= 40
                    && Platform.known(account.platform) && ids.add(account.id)) {
                accounts.put(account.toJson());
            }
        }
        if (accounts.length() == 0 && !hasOtherData(extras)) {
            throw new GeneralSecurityException("nothing to back up");
        }
        JSONArray marks = new JSONArray();
        if (marked != null) {
            for (String id : marked) {
                marks.put(id);
            }
        }
        JSONObject inner = new JSONObject();
        inner.put("v", FORMAT);
        inner.put("created", System.currentTimeMillis());
        inner.put("accountCount", accounts.length());
        inner.put("accounts", accounts);
        inner.put("marked", marks);
        inner.put("settings", settings != null ? settings : new JSONObject());
        if (extras != null) {
            inner.put("workPlaces", extras.optJSONArray("workPlaces") != null ? extras.getJSONArray("workPlaces") : new JSONArray());
            inner.put("links", extras.optJSONArray("links") != null ? extras.getJSONArray("links") : new JSONArray());
            inner.put("authenticator", extras.optJSONArray("authenticator") != null ? extras.getJSONArray("authenticator") : new JSONArray());
            inner.put("history", extras.optJSONArray("history") != null ? extras.getJSONArray("history") : new JSONArray());
            inner.put("ownServices", extras.optJSONArray("ownServices") != null ? extras.getJSONArray("ownServices") : new JSONArray());
            inner.put("orders", extras.optJSONArray("orders") != null ? extras.getJSONArray("orders") : new JSONArray());
            inner.put("removed", extras.optJSONArray("removed") != null ? extras.getJSONArray("removed") : new JSONArray());
        }
        String payload = inner.toString();
        JSONObject envelope = new JSONObject();
        envelope.put("format", "swbk");
        envelope.put("v", FORMAT);
        envelope.put("sha256", sha256Hex(payload));
        envelope.put("payload", payload);

        SecureRandom random = new SecureRandom();
        byte[] salt = new byte[SALT];
        byte[] iv = new byte[IV];
        random.nextBytes(salt);
        random.nextBytes(iv);
        byte[] header = new byte[MAGIC.length + SALT + IV];
        System.arraycopy(MAGIC, 0, header, 0, MAGIC.length);
        System.arraycopy(salt, 0, header, MAGIC.length, SALT);
        System.arraycopy(iv, 0, header, MAGIC.length + SALT, IV);
        // PBKDF2 with 600k rounds is slow: derive the key once and reuse it for the self-check.
        SecretKey aesKey = key(pin, salt, ROUNDS);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, aesKey, new GCMParameterSpec(128, iv));
        cipher.updateAAD(header); // the header is authenticated too
        byte[] body = cipher.doFinal(gzip(envelope.toString().getBytes(StandardCharsets.UTF_8)));
        byte[] out = new byte[header.length + body.length];
        System.arraycopy(header, 0, out, 0, header.length);
        System.arraycopy(body, 0, out, header.length, body.length);
        // Prove the file restores: open it again and compare what comes back.
        Data check = openWith(out, pin, aesKey);
        if (check.accounts.size() != accounts.length()) {
            throw new GeneralSecurityException("backup self-check failed");
        }
        return out;
    }

    public static Data open(byte[] file, String pin) throws GeneralSecurityException, JSONException {
        return openWith(file, pin, null);
    }

    /** @param preKey key already derived from pin and this file's salt, or null to derive it. */
    private static Data openWith(byte[] file, String pin, SecretKey preKey) throws GeneralSecurityException, JSONException {
        if (file == null || file.length < MAGIC.length + SALT + IV + SALT) {
            throw new GeneralSecurityException("not a backup");
        }
        for (int i = 0; i < MAGIC.length - 1; i++) {
            if (file[i] != MAGIC[i]) {
                throw new GeneralSecurityException("not a backup");
            }
        }
        byte version = file[MAGIC.length - 1];
        int rounds;
        boolean aad = false;
        boolean compressed = false;
        if (version == '4') {
            rounds = ROUNDS;
            aad = true;
            compressed = true;
        } else if (version == '3') {
            rounds = ROUNDS;
            aad = true;
        } else if (version == '2') {
            rounds = ROUNDS;
        } else if (version == '1') {
            rounds = ROUNDS_V1;
        } else {
            throw new GeneralSecurityException("not a backup");
        }
        byte[] salt = new byte[SALT];
        byte[] iv = new byte[IV];
        System.arraycopy(file, MAGIC.length, salt, 0, SALT);
        System.arraycopy(file, MAGIC.length + SALT, iv, 0, IV);
        int start = MAGIC.length + SALT + IV;
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        SecretKey aesKey = preKey != null ? preKey : key(pin, salt, rounds);
        cipher.init(Cipher.DECRYPT_MODE, aesKey, new GCMParameterSpec(128, iv));
        if (aad) {
            cipher.updateAAD(file, 0, start);
        }
        byte[] plain = cipher.doFinal(file, start, file.length - start);
        if (compressed) {
            plain = gunzip(plain);
        }
        JSONObject root = new JSONObject(new String(plain, StandardCharsets.UTF_8));
        if (root.has("payload")) {
            // Format 4+: the inner JSON must match the hash stored next to it.
            String payload = root.getString("payload");
            if (!root.optString("sha256", "").equals(sha256Hex(payload))) {
                throw new GeneralSecurityException("integrity check failed");
            }
            root = new JSONObject(payload);
        }
        JSONArray accounts = root.getJSONArray("accounts");
        if (accounts.length() > MAX_ENTRIES) {
            throw new GeneralSecurityException("too many accounts");
        }
        int declared = root.optInt("accountCount", -1);
        if (declared >= 0 && declared != accounts.length()) {
            throw new GeneralSecurityException("incomplete backup");
        }
        Data data = new Data();
        HashSet<String> seen = new HashSet<>();
        for (int i = 0; i < accounts.length(); i++) {
            Account account = Account.fromJson(accounts.getJSONObject(i));
            if (account.id.length() > 0 && account.id.length() <= 40 && Platform.known(account.platform) && seen.add(account.id)) {
                data.accounts.add(account);
            }
        }
        JSONArray marks = root.optJSONArray("marked");
        if (marks != null) {
            for (int i = 0; i < marks.length(); i++) {
                String id = marks.optString(i);
                if (id.length() > 0 && seen.contains(id)) {
                    data.marked.add(id);
                }
            }
        }
        data.settings = root.optJSONObject("settings");
        data.workPlaces = root.optJSONArray("workPlaces");
        data.links = root.optJSONArray("links");
        data.authenticator = root.optJSONArray("authenticator");
        data.history = root.optJSONArray("history");
        data.ownServices = root.optJSONArray("ownServices");
        data.orders = root.optJSONArray("orders");
        data.removed = root.optJSONArray("removed");
        return data;
    }

    private static String sha256Hex(String text) throws GeneralSecurityException {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder(digest.length * 2);
        for (byte b : digest) {
            hex.append(String.format("%02x", b & 0xff));
        }
        return hex.toString();
    }

    private static byte[] gzip(byte[] data) throws GeneralSecurityException {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            GZIPOutputStream gz = new GZIPOutputStream(out);
            try {
                gz.write(data);
            } finally {
                gz.close();
            }
            return out.toByteArray();
        } catch (IOException e) {
            throw new GeneralSecurityException("compress failed", e);
        }
    }

    private static byte[] gunzip(byte[] data) throws GeneralSecurityException {
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(data))) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            long total = 0;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > 20L * 1024 * 1024) { // a real backup is far smaller than this
                    throw new GeneralSecurityException("backup too large");
                }
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } catch (IOException e) {
            throw new GeneralSecurityException("not a backup", e);
        }
    }

    private static SecretKey key(String pin, byte[] salt, int rounds) throws GeneralSecurityException {
        return new SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(new PBEKeySpec(pin.toCharArray(), salt, rounds, 256)).getEncoded(), "AES");
    }
}
