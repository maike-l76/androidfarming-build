package app.androidfarming;

import app.androidfarming.notifications.Notifier;
import app.androidfarming.backup.Backup;
import app.androidfarming.authenticator.AuthStore;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import androidx.work.BackoffPolicy;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.WorkRequest;
import com.google.android.gms.auth.GoogleAuthUtil;
import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInClient;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.common.api.Scope;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Team backup to Google Drive. The encrypted .swbk backup (see Backup) is stored in one shared
 * folder of the team's Google account. Only the encrypted file is uploaded; session cookies stay
 * inside it, locked with the team passphrase, which is never sent to Drive.
 */
public final class DriveSync {
    public static final String SCOPE_DRIVE = "https://www.googleapis.com/auth/drive.file";
    private static final String TOKEN_SCOPE = "oauth2:" + SCOPE_DRIVE;
    private static final String FOLDER_NAME = "AndroidFarming Backup";
    private static final String FILE_NAME = "androidfarming-team.swbk";
    private static final String HISTORY_PREFIX = "androidfarming-team-history-";
    private static final int HISTORY_KEEP = 5;
    private static final String PREFS = "drive_sync";
    private static final String KEY_PASS = "pass";
    private static final String KEY_HASH = "last_hash";
    private static final String KEY_AUTO = "auto";
    /** MD5 of the Drive file as this phone last saw it (after its own upload or its download). */
    private static final String KEY_MD5 = "last_md5";
    private static final long DEBOUNCE_MS = 20000L;
    /** Names of the WorkManager jobs, so a new request replaces the one still waiting instead of piling up. */
    private static final String WORK_DEBOUNCED = "drive-backup-changed";
    private static final String WORK_PERIODIC = "drive-backup-periodic";

    private static volatile Context appCtx;

    private DriveSync() {
    }

    /**
     * The actual upload, run by {@link DriveUploadWorker} off the main thread, possibly after the
     * process was restarted. Never throws: a failure is reported through the usual health fields and
     * notification, and the caller (WorkManager) decides whether to retry.
     */
    public static boolean runBackgroundUpload(Context c) {
        if (!autoReady(c)) {
            return true; // nothing to back up right now; not a failure
        }
        if (needsNewPassphrase(c)) {
            if (!prefs(c).getBoolean("short_pass_told", false)) {
                prefs(c).edit().putBoolean("short_pass_told", true).apply();
                Notifier.driveFailed(c, "Open Settings and set a new passphrase (12 characters or more)");
            }
            markFailed(c, "A new passphrase of 12 characters or more is needed");
            return true;
        }
        try {
            if (uploadInternal(c, false)) {
                Notifier.driveDone(c, "Backup saved to Google Drive");
            }
            return true;
        } catch (Exception e) {
            Notifier.driveFailed(c, shortReason(e));
            return false;
        }
    }

    private static Constraints onlineConstraints() {
        return new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build();
    }

    public static GoogleSignInClient client(Context c) {
        GoogleSignInOptions options = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestEmail()
                .requestScopes(new Scope(SCOPE_DRIVE))
                .build();
        return GoogleSignIn.getClient(c, options);
    }

    /** The signed-in team account, or null when not connected to Drive yet. */
    public static GoogleSignInAccount signedIn(Context c) {
        GoogleSignInAccount account = GoogleSignIn.getLastSignedInAccount(c);
        if (account == null || !GoogleSignIn.hasPermissions(account, new Scope(SCOPE_DRIVE))) {
            return null;
        }
        return account;
    }

    public static boolean hasPassphrase(Context c) {
        return passphrase(c) != null;
    }

    /** True when the saved passphrase is older than the 12-character rule, so no new backup can be written. */
    public static boolean needsNewPassphrase(Context c) {
        String pass = passphrase(c);
        return pass != null && pass.length() < 12;
    }

    /**
     * Re-locks the Drive backup with a new passphrase. The old file is first opened with the old one and
     * merged into this phone, so nothing in it is lost. Blocking: call off the UI thread.
     */
    public static synchronized void changePassphrase(Context c, String next) throws Exception {
        GoogleSignInAccount account = signedIn(c);
        String old = passphrase(c);
        if (account == null || old == null || next == null || next.length() < 12) {
            throw new IllegalStateException(c.getString(R.string.drv_pass_short));
        }
        String token = token(c, account);
        String folder = folderId(token, false);
        String fileId = folder == null ? null : fileId(token, folder);
        if (fileId != null) {
            mergeRemote(c, token, fileId, old);
            byte[] reply = send("GET", "https://www.googleapis.com/drive/v3/files/" + fileId + "?fields=md5Checksum",
                    token, null, null, null);
            prefs(c).edit().putString(KEY_MD5,
                    new JSONObject(new String(reply, StandardCharsets.UTF_8)).optString("md5Checksum", "")).commit();
        }
        savePassphrase(c, next);
        uploadInternal(c, true);
    }

    public static void savePassphrase(Context c, String passphrase) {
        prefs(c).edit().putString(KEY_PASS, SecureStore.protect(passphrase)).apply();
    }

    public static String passphrase(Context c) {
        String stored = prefs(c).getString(KEY_PASS, null);
        return stored == null ? null : SecureStore.unprotect(stored);
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, 0);
    }

    /** Automatic backup is on unless the user switches it off. Manual backup always works. */
    public static boolean autoBackup(Context c) {
        return prefs(c).getBoolean(KEY_AUTO, true);
    }

    public static void setAutoBackup(Context c, boolean on) {
        prefs(c).edit().putBoolean(KEY_AUTO, on).apply();
    }

    /**
     * Starts the safety-net backup check: every 15 minutes (WorkManager's shortest interval), kept
     * running by the system even while the app is closed or the phone has restarted. Safe to call
     * more than once; it does not reset or duplicate the job that is already scheduled.
     */
    public static void startPeriodic(Context c) {
        appCtx = c.getApplicationContext();
        if (!inMainProcess(c)) {
            return; // WorkManager runs only in the main process; it owns the periodic job
        }
        try {
            PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(DriveUploadWorker.class, 15, TimeUnit.MINUTES)
                    .setConstraints(onlineConstraints())
                    .build();
            WorkManager.getInstance(c).enqueueUniquePeriodicWork(WORK_PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request);
        } catch (Throwable t) {
            // A backup that cannot be scheduled must never stop the app from working.
            CrashLog.trace(c, "Drive backup could not be scheduled: " + t);
        }
    }

    /**
     * Every account and page window runs in its own process (:acc1, :pop1, ...), but WorkManager is only
     * set up in the main process. Calling it from a window process throws, which used to stop the window
     * from opening at all. Only the main process may schedule; the others hand the request to it.
     */
    private static boolean inMainProcess(Context c) {
        try {
            return c.getPackageName().equals(android.app.Application.getProcessName());
        } catch (Throwable t) {
            return true;
        }
    }

    /**
     * Called after every change to the account data. Schedules an upload a short while from now, so
     * several quick changes become one upload; a later call replaces the one still waiting. Because
     * this is a WorkManager job rather than a timer kept only in memory, it still runs even if the
     * app is closed, the process is killed, or the phone restarts before the delay is up.
     */
    public static void onChanged(Context c) {
        try {
            if (signedIn(c) == null || !hasPassphrase(c) || !autoBackup(c)) {
                return;
            }
            appCtx = c.getApplicationContext();
            if (!inMainProcess(c)) {
                // An account/page window changed the data: ask the main process to schedule the backup.
                c.getApplicationContext().sendBroadcast(new Intent(c.getApplicationContext(), DriveChangedReceiver.class));
                return;
            }
            OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(DriveUploadWorker.class)
                    .setInitialDelay(DEBOUNCE_MS, TimeUnit.MILLISECONDS)
                    .setConstraints(onlineConstraints())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, WorkRequest.MIN_BACKOFF_MILLIS, TimeUnit.MILLISECONDS)
                    .build();
            WorkManager.getInstance(c).enqueueUniqueWork(WORK_DEBOUNCED, ExistingWorkPolicy.REPLACE, request);
        } catch (Throwable t) {
            // Saving accounts must never fail because the backup could not be scheduled.
            CrashLog.trace(c, "Drive backup could not be scheduled: " + t);
        }
    }

    /** Manual upload: always uploads. Blocking: call off the UI thread. */
    public static void upload(Context c) throws Exception {
        uploadInternal(c, true);
    }

    /** Returns true when a file was uploaded, false when nothing had changed. */
    private static synchronized boolean uploadInternal(Context c, boolean force) throws Exception {
        GoogleSignInAccount account = signedIn(c);
        String pass = passphrase(c);
        if (account == null || pass == null) {
            throw new IllegalStateException(c.getString(R.string.drv_not_setup));
        }
        String hash = fingerprint(c);
        if (!force && hash.equals(prefs(c).getString(KEY_HASH, null))) {
            return false;
        }
        String token = token(c, account);
        String folder = folderId(token, true);
        String fileId = fileId(token, folder);
        if (fileId != null && remoteChanged(c, token, fileId)) {
            // Another phone wrote the file: merge its accounts, pages and links into this phone first, then upload the union.
            mergeRemote(c, token, fileId, pass);
        }
        byte[] data = Backup.create(AccountStore.get(c).allForBackup(), Prefs.marked(c), Backup.settingsOf(c), extrasOf(c), pass);
        if (fileId != null) {
            // The previous version is copied first, so a bad upload can always be rolled back from Drive.
            keepHistory(token, folder, fileId);
            send("POST", "https://www.googleapis.com/upload/drive/v3/files/" + fileId + "?uploadType=media",
                    token, "application/octet-stream", "PATCH", data);
            verifyRemote(c, token, fileId, data);
        } else {
            String boundary = "afbackup" + System.currentTimeMillis();
            JSONObject meta = new JSONObject()
                    .put("name", FILE_NAME)
                    .put("parents", new JSONArray().put(folder));
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            body.write(("--" + boundary + "\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n"
                    + meta + "\r\n--" + boundary + "\r\nContent-Type: application/octet-stream\r\n\r\n")
                    .getBytes(StandardCharsets.UTF_8));
            body.write(data);
            body.write(("\r\n--" + boundary + "--").getBytes(StandardCharsets.UTF_8));
            byte[] created = send("POST", "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart",
                    token, "multipart/related; boundary=" + boundary, null, body.toByteArray());
            verifyRemote(c, token, new JSONObject(new String(created, StandardCharsets.UTF_8)).getString("id"), data);
        }
        prefs(c).edit().putString(KEY_HASH, hash).putString(KEY_MD5, md5Hex(data)).apply();
        markOk(c);
        return true;
    }

    /** Records a successful Drive backup, shown in Settings as the backup health. */
    public static void markOk(Context c) {
        prefs(c).edit().putLong("last_ok", System.currentTimeMillis()).putLong("last_fail", 0L).remove("last_fail_msg").apply();
    }

    /** Records a failed Drive backup and its reason, shown in Settings until the next success. */
    public static void markFailed(Context c, String reason) {
        prefs(c).edit().putLong("last_fail", System.currentTimeMillis()).putString("last_fail_msg", reason == null ? "" : reason).apply();
    }

    public static long lastOk(Context c) {
        return prefs(c).getLong("last_ok", 0L);
    }

    public static long lastFail(Context c) {
        return prefs(c).getLong("last_fail", 0L);
    }

    public static String lastFailMessage(Context c) {
        return prefs(c).getString("last_fail_msg", "");
    }

    /** True when the Drive file is not the one this phone last uploaded or downloaded (another phone wrote it). */
    private static boolean remoteChanged(Context c, String token, String fileId) throws Exception {
        String saved = prefs(c).getString(KEY_MD5, null);
        byte[] reply = send("GET", "https://www.googleapis.com/drive/v3/files/" + fileId + "?fields=md5Checksum",
                token, null, null, null);
        String remote = new JSONObject(new String(reply, StandardCharsets.UTF_8)).optString("md5Checksum", "");
        return saved == null || !saved.equals(remote);
    }

    /**
     * Adds what the Drive file has and this phone does not: accounts (by id) and page marks.
     * Accounts this phone already has keep their local copy, so nothing here is overwritten.
     */
    private static void mergeRemote(Context c, String token, String fileId, String pass) throws Exception {
        byte[] file = send("GET", "https://www.googleapis.com/drive/v3/files/" + fileId + "?alt=media",
                token, null, null, null);
        Backup.Data remote = Backup.open(file, pass);
        applyRemovals(c, remote);
        java.util.HashSet<String> local = new java.util.HashSet<>();
        for (Account account : AccountStore.get(c).allForBackup()) {
            local.add(account.id);
        }
        // Accounts removed on this phone are not brought back from the old Drive copy.
        java.util.Set<String> removed = AccountStore.removedIds(c);
        List<Account> missing = new ArrayList<>();
        for (Account account : remote.accounts) {
            if (!local.contains(account.id) && !removed.contains(account.id)) {
                missing.add(account);
            }
        }
        if (!missing.isEmpty()) {
            AccountStore.get(c).importAccounts(missing);
        }
        for (String id : remote.marked) {
            Prefs.setMarked(c, id, true);
        }
        if (remote.ownServices != null) {
            OwnServices.mergeFrom(c, remote.ownServices); // own services the other phone has
        }
        if (remote.orders != null) {
            OrderHistory.mergeFrom(c, remote.orders); // orders the other phone has started
        }
        // The merged result is what Drive will hold after this upload, so it becomes the baseline.
        prefs(c).edit().putString(KEY_MD5, md5Hex(file)).apply();
    }

    private static String md5Hex(byte[] data) throws Exception {
        byte[] digest = java.security.MessageDigest.getInstance("MD5").digest(data);
        StringBuilder hex = new StringBuilder(digest.length * 2);
        for (byte b : digest) {
            hex.append(String.format("%02x", b & 0xff));
        }
        return hex.toString();
    }

    /** A short text for the notification: the message only, never a stack trace. */
    private static String shortReason(Exception e) {
        String text = e.getMessage();
        if (text == null || text.isEmpty()) {
            text = e.getClass().getSimpleName();
        }
        return text.length() > 120 ? text.substring(0, 120) : text;
    }

    /**
     * Points each authenticator entry at this phone's copy of its account. The backup names accounts by the
     * backup phone's ids, which this phone may not use (AccountStore keeps its own id for a login it already has).
     */
    private static JSONArray remapAuthenticator(JSONArray items, java.util.Map<String, String> idMap) throws JSONException {
        if (items == null) {
            return null;
        }
        JSONArray out = new JSONArray();
        for (int i = 0; i < items.length(); i++) {
            JSONObject o = items.optJSONObject(i);
            if (o == null) {
                continue;
            }
            String mine = idMap.get(o.optString("accountId"));
            if (mine != null) {
                o.put("accountId", mine);
            }
            out.put(o);
        }
        return out;
    }

    /** Automatic backup can run: connected to Drive, passphrase saved, automatic backup switched on. */
    private static boolean autoReady(Context c) {
        return signedIn(c) != null && hasPassphrase(c) && autoBackup(c);
    }

    /** SHA-256 of the account data (plain JSON, never stored or sent). Changes only when data changes. */
    private static String fingerprint(Context c) throws Exception {
        JSONArray accounts = new JSONArray();
        for (Account account : AccountStore.get(c).all()) {
            if (!account.isEmpty()) {
                accounts.put(account.toJson());
            }
        }
        StringBuilder text = new StringBuilder(accounts.toString());
        for (String id : new java.util.TreeSet<>(Prefs.marked(c))) {
            text.append('|').append(id);
        }
        // Settings, Work Places and links are part of the backup, so a change to any of them also triggers an upload.
        text.append('|').append(Backup.settingsOf(c).toString());
        text.append('|').append(extrasOf(c).toString());
        byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
                .digest(text.toString().getBytes(StandardCharsets.UTF_8));
        return android.util.Base64.encodeToString(digest, android.util.Base64.NO_WRAP);
    }

    /** Thrown when the team passphrase does not open the Drive backup. */
    public static final class WrongPassphrase extends Exception {
        WrongPassphrase() {
            super("wrong passphrase");
        }
    }

    public interface Progress {
        void step(String text);
    }

    /**
     * Connects this device: checks the team passphrase against the Drive backup, then loads all
     * accounts. The first device creates the backup. Blocking: call off the UI thread.
     * Returns {accounts loaded, 1 if the backup was created here, else 0}.
     */
    public static int[] connectAndLoad(Context c, String pass, Progress progress) throws Exception {
        int[] result;
        try {
            result = connectInternal(c, pass, progress);
        } catch (Exception e) {
            Notifier.restoreFailed(c, shortReason(e));
            throw e;
        }
        if (result[1] == 1) {
            Notifier.driveDone(c, c.getString(R.string.drv_created));
        } else {
            Notifier.restoreDone(c, result[0] + " accounts restored from Google Drive");
        }
        return result;
    }

    /** The steps of connectAndLoad. */
    private static int[] connectInternal(Context c, String pass, Progress progress) throws Exception {
        GoogleSignInAccount account = signedIn(c);
        if (account == null) {
            throw new IllegalStateException(c.getString(R.string.drv_not_signed_in));
        }
        progress.step(c.getString(R.string.drv_connecting));
        String token = token(c, account);
        String folder = folderId(token, false);
        String fileId = folder == null ? null : fileId(token, folder);
        if (fileId == null) {
            if (pass == null || pass.length() < 12) {
                throw new IllegalArgumentException(c.getString(R.string.drv_pass_short));
            }
            progress.step(c.getString(R.string.drv_creating));
            savePassphrase(c, pass);
            uploadInternal(c, true);
            return new int[]{0, 1, 0, 0, 0};
        }
        progress.step(c.getString(R.string.drv_download));
        byte[] file = send("GET", "https://www.googleapis.com/drive/v3/files/" + fileId + "?alt=media",
                token, null, null, null);
        if (pass == null) {
            throw new WrongPassphrase();
        }
        progress.step(c.getString(R.string.drv_checking));
        Backup.Data data;
        try {
            data = Backup.open(file, pass);
        } catch (javax.crypto.AEADBadTagException e) {
            throw new WrongPassphrase(); // the key does not open the file
        } catch (java.security.GeneralSecurityException | JSONException e) {
            // Opened with the passphrase but the content is damaged or incomplete: say so, do not blame the passphrase.
            throw new IllegalStateException(c.getString(R.string.drv_damaged) + e.getMessage(), e);
        }
        savePassphrase(c, pass);
        // The file that was just opened is the baseline: a later upload is refused if Drive has changed since.
        prefs(c).edit().putString(KEY_MD5, md5Hex(file)).apply();
        progress.step(c.getString(R.string.drv_safety_copy));
        // Nothing is changed until the safety copy is written and checked. If the restore fails
        // after this point, the copy is put back, so the device never keeps a half-restored state.
        RestoreSnapshot.save(c);
        int[] imported;
        int signedIn = 0;
        int placesAdded = 0;
        int linksAdded = 0;
        try {
            // Accounts removed on this phone stay removed, even when the backup file still lists them.
            applyRemovals(c, data);
            java.util.Set<String> removedHere = AccountStore.removedIds(c);
            List<Account> fresh = new ArrayList<>();
            for (Account item : data.accounts) {
                if (!removedHere.contains(item.id)) {
                    fresh.add(item);
                }
            }
            progress.step(c.getString(R.string.drv_restoring, fresh.size()));
            imported = fresh.isEmpty()
                    ? new int[]{0, 0}
                    : AccountStore.get(c).importAccounts(fresh);
            // Every account in the file must be either restored or refused as invalid.
            if (imported[0] + imported[1] != fresh.size()) {
                throw new IllegalStateException("restore count mismatch");
            }
            // Read the list back from disk: every valid account of the file must really be stored.
            List<Account> now = AccountStore.get(c).all();
            int missing = 0;
            // backup id -> the id this phone uses for the same account (it may differ, see importAccounts)
            java.util.Map<String, String> idMap = new java.util.HashMap<>();
            for (Account item : data.accounts) {
                if (item.id == null || item.id.isEmpty() || item.id.length() > 40 || !Platform.known(item.platform)) {
                    continue; // refused as invalid, already counted above
                }
                Account found = match(now, item);
                if (found == null) {
                    missing++;
                    continue;
                }
                idMap.put(item.id, found.id);
                if (data.marked.contains(item.id)) {
                    Prefs.setMarked(c, found.id, true); // the id this phone uses may differ from the backup's
                }
                if (item.signedIn()) {
                    signedIn++;
                }
            }
            if (missing > 0) {
                throw new IllegalStateException(missing + " accounts were not stored");
            }
            applySettings(c, data.settings);
            // Work Places first, so that the restored links find their place.
            if (data.workPlaces != null) {
                List<WorkPlaceStore.WorkPlace> places = new java.util.ArrayList<>();
                for (int i = 0; i < data.workPlaces.length(); i++) {
                    org.json.JSONObject o = data.workPlaces.getJSONObject(i);
                    WorkPlaceStore.WorkPlace place = new WorkPlaceStore.WorkPlace();
                    place.id = o.optString("id");
                    place.name = o.optString("name");
                    place.created = o.optLong("created");
                    places.add(place);
                }
                placesAdded = WorkPlaceStore.importAll(c, places);
            }
            if (data.links != null) {
                List<SavedLink> links = new java.util.ArrayList<>();
                for (int i = 0; i < data.links.length(); i++) {
                    links.add(SavedLink.fromJson(data.links.getJSONObject(i)));
                }
                linksAdded = LinkStore.get(c).importAll(links);
            }
            if (!AuthStore.restoreFromBackup(c, remapAuthenticator(data.authenticator, idMap))) {
                throw new IllegalStateException(c.getString(R.string.drv_auth_failed));
            }
            if (data.history != null) {
                LinkHistory.mergeFrom(c, remapHistory(c, data.history));
            }
            if (data.ownServices != null) {
                OwnServices.forgetDeleted(c); // a restore is explicit: the backup's services come back
                OwnServices.restoreFrom(c, data.ownServices); // own services come back with the backup, edits included
            }
            if (data.orders != null) {
                OrderHistory.mergeFrom(c, data.orders); // order history (order ids) comes back with the backup
            }
        } catch (Exception e) {
            RestoreSnapshot.restoreLatest(c);
            throw e;
        }
        return new int[]{imported[0], 0, signedIn, placesAdded, linksAdded};
    }

    /**
     * A backup names each page by the id it had on the backup phone. Point every record at this phone's copy
     * of the same page (same id, or same login/page), so the restored pages are still known as used.
     */
    private static JSONArray remapHistory(Context c, JSONArray history) throws Exception {
        List<Account> now = AccountStore.get(c).all();
        JSONArray out = new JSONArray();
        for (int i = 0; i < history.length(); i++) {
            JSONObject o = history.optJSONObject(i);
            if (o == null) {
                continue;
            }
            Account probe = new Account();
            probe.id = o.optString("account");
            String user = o.optString("user");
            String page = o.optString("page");
            String platform = o.optString("platform");
            probe.userId = user.isEmpty() ? null : user;
            probe.pageId = page.isEmpty() ? null : page;
            probe.platform = platform.isEmpty() ? Platform.FACEBOOK.id : platform;
            Account found = match(now, probe);
            if (found != null) {
                o.put("account", found.id);
            }
            out.put(o);
        }
        return out;
    }

    /** Work Places, target links, authenticator entries, history and own services, saved next to the accounts. */
    /** Removals made on any phone are applied here too, and then never come back from Drive. */
    private static void applyRemovals(Context c, Backup.Data data) {
        if (data.removed == null) {
            return;
        }
        List<String> gone = new ArrayList<>();
        for (int i = 0; i < data.removed.length(); i++) {
            String id = data.removed.optString(i, "");
            if (!id.isEmpty()) {
                gone.add(id);
            }
        }
        AccountStore.rememberRemovedAll(c, gone);
        java.util.HashSet<String> here = new java.util.HashSet<>();
        for (Account account : AccountStore.get(c).allForBackup()) {
            here.add(account.id);
        }
        for (String id : gone) {
            if (here.contains(id)) {
                AccountStore.get(c).remove(id);
            }
        }
    }

    private static JSONObject extrasOf(Context c) throws Exception {
        return new JSONObject()
                .put("workPlaces", Backup.workPlacesJson(c))
                .put("links", Backup.linksJson(c))
                .put("authenticator", AuthStore.toBackupJson(c))
                .put("history", LinkHistory.toJsonArray(c))
                .put("ownServices", OwnServices.toBackupJson(c))
                .put("orders", OrderHistory.toJsonArray(c))
                .put("removed", new org.json.JSONArray(new java.util.ArrayList<>(AccountStore.removedIds(c))));
    }

    /** The stored account that is this backup entry: same id, or the same login/page on this phone. */
    private static Account match(List<Account> stored, Account item) {
        for (Account a : stored) {
            if (a.id.equals(item.id)) {
                return a;
            }
        }
        if (item.userId == null && item.pageId == null) {
            return null;
        }
        for (Account a : stored) {
            if (java.util.Objects.equals(a.userId, item.userId)
                    && java.util.Objects.equals(a.pageId, item.pageId)
                    && a.platform.equals(item.platform)) {
                return a;
            }
        }
        return null;
    }

    /** Applies the settings saved in the backup. A backup from an older version has none, so nothing changes. */
    private static void applySettings(Context c, org.json.JSONObject s) {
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
    }

    public static String email(Context c) {
        GoogleSignInAccount account = GoogleSignIn.getLastSignedInAccount(c);
        return account == null || account.getEmail() == null ? "" : account.getEmail();
    }

    public static void forgetPassphrase(Context c) {
        prefs(c).edit().remove(KEY_PASS).apply();
    }

    private static String token(Context c, GoogleSignInAccount account) throws Exception {
        android.accounts.Account androidAccount = account.getAccount();
        String token = GoogleAuthUtil.getToken(c, androidAccount, TOKEN_SCOPE);
        // A cached token can be expired. Check it once and, if Google rejects it, drop it and ask
        // for a new one, so backup and restore do not fail until the app is restarted.
        HttpURLConnection con = (HttpURLConnection) new URL("https://www.googleapis.com/drive/v3/about?fields=kind").openConnection();
        try {
            con.setConnectTimeout(20000);
            con.setReadTimeout(30000);
            con.setRequestProperty("Authorization", "Bearer " + token);
            if (con.getResponseCode() == 401) {
                GoogleAuthUtil.clearToken(c, token);
                token = GoogleAuthUtil.getToken(c, androidAccount, TOKEN_SCOPE);
            }
        } finally {
            con.disconnect();
        }
        return token;
    }

    private static String folderId(String token, boolean create) throws Exception {
        String query = "name='" + FOLDER_NAME + "' and mimeType='application/vnd.google-apps.folder' and trashed=false";
        String id = firstId(token, query);
        if (id != null || !create) {
            return id;
        }
        JSONObject meta = new JSONObject()
                .put("name", FOLDER_NAME)
                .put("mimeType", "application/vnd.google-apps.folder");
        byte[] reply = send("POST", "https://www.googleapis.com/drive/v3/files?fields=id", token,
                "application/json; charset=UTF-8", null, meta.toString().getBytes(StandardCharsets.UTF_8));
        return new JSONObject(new String(reply, StandardCharsets.UTF_8)).getString("id");
    }

    private static String fileId(String token, String folder) throws Exception {
        String query = "name='" + FILE_NAME + "' and '" + folder + "' in parents and trashed=false";
        return firstId(token, query);
    }

    /** Copies the current backup to a timestamped history file, then keeps only the newest few. */
    private static void keepHistory(String token, String folder, String fileId) throws Exception {
        JSONObject body = new JSONObject()
                .put("name", HISTORY_PREFIX + System.currentTimeMillis() + ".swbk")
                .put("parents", new JSONArray().put(folder));
        send("POST", "https://www.googleapis.com/drive/v3/files/" + fileId + "/copy?fields=id",
                token, "application/json; charset=UTF-8", null, body.toString().getBytes(StandardCharsets.UTF_8));
        String query = "name contains '" + HISTORY_PREFIX + "' and '" + folder + "' in parents and trashed=false";
        String url = "https://www.googleapis.com/drive/v3/files?fields=files(id)&orderBy=name%20desc&pageSize=100&q="
                + URLEncoder.encode(query, "UTF-8");
        JSONArray files = new JSONObject(new String(send("GET", url, token, null, null, null), StandardCharsets.UTF_8))
                .getJSONArray("files");
        // Names end in a millisecond timestamp, so "name desc" lists the newest copies first.
        for (int i = HISTORY_KEEP; i < files.length(); i++) {
            send("DELETE", "https://www.googleapis.com/drive/v3/files/" + files.getJSONObject(i).getString("id"),
                    token, null, null, null);
        }
    }

    /** Confirms Drive stored exactly the bytes that were sent. A mismatch fails the upload so it is retried. */
    private static void verifyRemote(Context c, String token, String fileId, byte[] data) throws Exception {
        byte[] reply = send("GET", "https://www.googleapis.com/drive/v3/files/" + fileId + "?fields=md5Checksum",
                token, null, null, null);
        String stored = new JSONObject(new String(reply, StandardCharsets.UTF_8)).optString("md5Checksum", "");
        if (!stored.isEmpty() && !stored.equalsIgnoreCase(md5Hex(data))) {
            throw new IOException(c.getString(R.string.drv_mismatch));
        }
    }

    private static String firstId(String token, String query) throws Exception {
        String url = "https://www.googleapis.com/drive/v3/files?fields=files(id)&q="
                + URLEncoder.encode(query, "UTF-8");
        byte[] reply = send("GET", url, token, null, null, null);
        JSONArray files = new JSONObject(new String(reply, StandardCharsets.UTF_8)).getJSONArray("files");
        return files.length() == 0 ? null : files.getJSONObject(0).getString("id");
    }

    /**
     * One HTTP call. HttpURLConnection cannot send PATCH, so a PATCH is sent as POST with the
     * standard override header, which Google APIs accept.
     */
    private static byte[] send(String method, String url, String token, String contentType,
                               String override, byte[] body) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setConnectTimeout(20000);
        con.setReadTimeout(60000);
        con.setRequestMethod(override != null ? "POST" : method);
        if (override != null) {
            con.setRequestProperty("X-HTTP-Method-Override", override);
        }
        con.setRequestProperty("Authorization", "Bearer " + token);
        if (contentType != null) {
            con.setRequestProperty("Content-Type", contentType);
        }
        if (body != null) {
            con.setDoOutput(true);
            OutputStream out = con.getOutputStream();
            try {
                out.write(body);
            } finally {
                out.close();
            }
        }
        int code = con.getResponseCode();
        InputStream in = code < 400 ? con.getInputStream() : con.getErrorStream();
        byte[] reply = readAll(in);
        if (code >= 400) {
            throw new IOException("Drive " + code + ": " + new String(reply, StandardCharsets.UTF_8));
        }
        return reply;
    }

    private static byte[] readAll(InputStream in) throws IOException {
        if (in == null) {
            return new byte[0];
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
        } finally {
            in.close();
        }
        return out.toByteArray();
    }

    public static Intent signInIntent(Context c) {
        return client(c).getSignInIntent();
    }
}
