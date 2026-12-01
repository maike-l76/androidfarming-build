package app.androidfarming;

import android.content.Context;
import android.content.SharedPreferences;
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
final class Backup {
    /** Password of backups made by older versions (they used a fixed built-in password). */
    static final String LEGACY_KEY = "switchly.backup.v3";
    /** Key used when the user has no app PIN: such a backup is not password protected. */
    static final String NO_PASSWORD = "switchly.nopass.v1";
    private static final int IV = 12;
    private static final int SALT = 16;
    private static final int MAX_ENTRIES = 50000;
    private static final int ROUNDS = 600000;
    private static final int ROUNDS_V1 = 150000;
    private static final int FORMAT = 4;
    /** Current container: "SWBK4". The JSON is gzip-compressed before it is encrypted (much smaller). */
    private static final byte[] MAGIC = {83, 87, 66, 75, 52}; // "SWBK4"

    /** What a backup holds. */
    static final class Data {
        final List<Account> accounts = new ArrayList<>();
        final Set<String> marked = new HashSet<>();
        /** App settings saved with the backup, or null for backups made before settings were included. */
        JSONObject settings;
        /** Work Places and target links, or null for backups made before they were included. */
        JSONArray workPlaces;
        JSONArray links;
        /** Authenticator entries (label, account, secret), or null for backups made before they existed. */
        JSONArray authenticator;
        /** Which page opened which target link (so restored links do not open the same pages again). */
        JSONArray history;
        /** SMM panels, services, order history and the SMM display settings, or null for older backups. */
        JSONObject smm;
        /** How far each target link's run had got, or null for older backups. */
        JSONArray linkProgress;
        /** Id of the Work Place that was open, or "" when none was saved. */
        String workPlaceCurrent = "";
    }

    private Backup() {
    }

    /** The app settings that travel with a backup (no secrets: modes, sizes, limits, schedule and list choices only). */
    static JSONObject settingsOf(Context c) throws JSONException {
        JSONArray held = new JSONArray();
        for (String id : new java.util.TreeSet<>(Prefs.heldLinks(c))) {
            held.put(id);
        }
        return new JSONObject()
                .put("desktop", Prefs.desktopMode(c))
                .put("dataSaver", Prefs.dataSaver(c))
                .put("popupW", Prefs.popupW(c))
                .put("popupH", Prefs.popupH(c))
                .put("floatMax", Prefs.floatMax(c))
                .put("preloadMax", Prefs.preloadMax(c))
                .put("secureScreen", Prefs.secureScreen(c))
                .put("windowOn", Prefs.windowOn(c))
                .put("windowStart", Prefs.windowStart(c))
                .put("windowEnd", Prefs.windowEnd(c))
                .put("homeTab", Prefs.tab(c))
                .put("tourSeen", Prefs.tourSeen(c))
                .put("heldLinks", held)
                .put("accountCheckInterval", AccountCheck.interval(c));
    }

    /** Puts the settings from a backup back. A backup from an older version lacks some of them: those keep their value. */
    static void applySettings(Context c, JSONObject s) {
        if (s == null) {
            return;
        }
        Prefs.setDesktopMode(c, s.optBoolean("desktop", Prefs.desktopMode(c)));
        Prefs.setDataSaver(c, s.optBoolean("dataSaver", Prefs.dataSaver(c)));
        int w = s.optInt("popupW", 0);
        int h = s.optInt("popupH", 0);
        if (w > 0 && h > 0) {
            Prefs.setPopupSize(c, w, h);
        }
        Prefs.setFloatMax(c, s.optInt("floatMax", Prefs.floatMax(c)));
        Prefs.setPreloadMax(c, s.optInt("preloadMax", Prefs.preloadMax(c)));
        Prefs.setSecureScreen(c, s.optBoolean("secureScreen", Prefs.secureScreen(c)));
        Prefs.setWindow(c, s.optBoolean("windowOn", Prefs.windowOn(c)),
                s.optInt("windowStart", Prefs.windowStart(c)), s.optInt("windowEnd", Prefs.windowEnd(c)));
        String tab = s.optString("homeTab", "");
        if (!tab.isEmpty()) {
            Prefs.setTab(c, tab);
        }
        if (s.optBoolean("tourSeen", false)) {
            Prefs.setTourSeen(c, true);
        }
        JSONArray held = s.optJSONArray("heldLinks");
        for (int i = 0; held != null && i < held.length(); i++) {
            String id = held.optString(i);
            if (!id.isEmpty()) {
                Prefs.setLinkHeld(c, id, true);
            }
        }
        if (s.has("accountCheckInterval")) {
            AccountCheck.setInterval(c, Math.max(0L, s.optLong("accountCheckInterval", 0L)));
            AccountCheck.schedule(c);
        }
    }

    /** How far each target link's run had got: the page it starts from, the pages in the run and when it last ran. */
    static JSONArray linkProgressJson(Context c) throws JSONException {
        SharedPreferences sp = c.getSharedPreferences("target_run", 0);
        JSONArray array = new JSONArray();
        for (SavedLink link : LinkStore.get(c).allForBackup()) {
            if (link.id == null || !sp.contains("start_" + link.id)) {
                continue;
            }
            JSONObject o = new JSONObject().put("id", link.id).put("start", sp.getInt("start_" + link.id, 1));
            if (sp.contains("count_" + link.id)) {
                o.put("count", sp.getInt("count_" + link.id, 0));
            }
            if (sp.contains("last_" + link.id)) {
                o.put("last", sp.getLong("last_" + link.id, 0L));
            }
            array.put(o);
        }
        return array;
    }

    /** Puts back the run positions saved by linkProgressJson. */
    static void applyLinkProgress(Context c, JSONArray array) {
        if (array == null) {
            return;
        }
        SharedPreferences.Editor edit = c.getSharedPreferences("target_run", 0).edit();
        for (int i = 0; i < array.length(); i++) {
            JSONObject o = array.optJSONObject(i);
            String id = o == null ? "" : o.optString("id");
            if (id.isEmpty()) {
                continue;
            }
            edit.putInt("start_" + id, Math.max(0, o.optInt("start", 1)));
            if (o.has("count")) {
                edit.putInt("count_" + id, o.optInt("count", 0));
            }
            if (o.has("last")) {
                edit.putLong("last_" + id, o.optLong("last", 0L));
            }
        }
        edit.commit();
    }

    /** Work Places read from a backup. */
    static List<WorkPlaceStore.WorkPlace> workPlacesFrom(JSONArray array) throws JSONException {
        List<WorkPlaceStore.WorkPlace> places = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            JSONObject o = array.getJSONObject(i);
            WorkPlaceStore.WorkPlace place = new WorkPlaceStore.WorkPlace();
            place.id = o.optString("id");
            place.name = o.optString("name");
            place.created = o.optLong("created");
            places.add(place);
        }
        return places;
    }

    /** Target links read from a backup. */
    static List<SavedLink> linksFrom(JSONArray array) throws JSONException {
        List<SavedLink> links = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            links.add(SavedLink.fromJson(array.getJSONObject(i)));
        }
        return links;
    }

    /** How many SMM panels, services and orders a backup block holds. */
    static int smmCount(JSONObject smm) {
        int n = 0;
        for (String key : new String[]{"panels", "services", "orders"}) {
            JSONArray array = smm == null ? null : smm.optJSONArray(key);
            n += array == null ? 0 : array.length();
        }
        return n;
    }

    /** Work Places and their target links, as JSON, for a backup. Throws when they cannot be read. */
    static JSONArray workPlacesJson(Context c) throws JSONException {
        JSONArray array = new JSONArray();
        for (WorkPlaceStore.WorkPlace place : WorkPlaceStore.allForBackup(c)) {
            array.put(new JSONObject().put("id", place.id).put("name", place.name).put("created", place.created));
        }
        return array;
    }

    static JSONArray linksJson(Context c) throws JSONException {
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
        if (smmCount(extras.optJSONObject("smm")) > 0) {
            return true;
        }
        JSONArray authenticator = extras.optJSONArray("authenticator");
        JSONArray links = extras.optJSONArray("links");
        JSONArray places = extras.optJSONArray("workPlaces");
        if ((authenticator != null && authenticator.length() > 0) || (links != null && links.length() > 0)) {
            return true;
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
            inner.put("smm", extras.optJSONObject("smm") != null ? extras.getJSONObject("smm") : new JSONObject());
            inner.put("linkProgress", extras.optJSONArray("linkProgress") != null ? extras.getJSONArray("linkProgress") : new JSONArray());
            inner.put("workPlaceCurrent", extras.optString("workPlaceCurrent", ""));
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
        if (smmCount(check.smm) != smmCount(extras == null ? null : extras.optJSONObject("smm"))) {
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
        data.smm = root.optJSONObject("smm");
        data.linkProgress = root.optJSONArray("linkProgress");
        data.workPlaceCurrent = root.optString("workPlaceCurrent", "");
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
