package app.androidfarming.update;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.Gravity;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.core.content.FileProvider;
import app.androidfarming.BgWork;
import app.androidfarming.R;
import app.androidfarming.Ui;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.HashSet;
import java.util.Set;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * In-app update. The public build repo keeps every APK on its dist branch as AndroidFarming-x.y.z.apk.
 * The app looks there for the newest one, offers it, downloads it and opens the system installer.
 */
public final class AppUpdate {
    static final String REPO = "maike-l76/androidfarming-build";
    static final String BRANCH = "dist";
    private static final String PREFS = "app_update";
    private static final long EVERY_MS = 6L * 60 * 60 * 1000;
    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static String lastOffered = "";
    /** Why the last check found nothing, or null when the check itself worked. */
    public static volatile String lastError = null;

    public static final class Found {
        public final String version;
        public final String url;
        public final String sha256;

        public Found(String version, String url, String sha256) {
            this.version = version;
            this.url = url;
            this.sha256 = sha256;
        }
    }

    public interface Callback {
        void done(Found found);
    }

    public static String installed(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "0.0.0";
        }
    }

    private static int part(String s) {
        try {
            return Integer.parseInt(s.replaceAll("\\D", ""));
        } catch (Exception e) {
            return 0;
        }
    }

    static int compare(String a, String b) {
        String[] x = a.split("\\.");
        String[] y = b.split("\\.");
        for (int i = 0; i < 3; i++) {
            int p = i < x.length ? part(x[i]) : 0;
            int q = i < y.length ? part(y[i]) : 0;
            if (p != q) {
                return p - q;
            }
        }
        return 0;
    }

    private static String read(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
        }
        in.close();
        return out.toString("UTF-8");
    }

    /** The version saved by the last check, only while it is still newer than the installed one. */
    private static Found saved(Context app) {
        String s = app.getSharedPreferences(PREFS, 0).getString("found", "");
        if (s.isEmpty()) {
            return null;
        }
        String[] parts = s.split("\n");
        if (parts.length < 2 || compare(parts[0], installed(app)) <= 0) {
            return null;
        }
        if (parts.length < 3 || !parts[2].matches("(?i)[0-9a-f]{64}")) return null;
        return new Found(parts[0], parts[1], parts[2]);
    }

    /** Reads version.txt: line 1 is version, line 2 is the APK SHA-256 digest. */
    private static String[] latestFromVersionFile() {
        HttpURLConnection con = null;
        try {
            String base = "https://raw.githubusercontent.com/" + REPO + "/" + BRANCH + "/";
            // GitHub's raw-content CDN may briefly cache a force-pushed dist manifest.
            // A unique query plus explicit no-cache headers makes every manual check see
            // the currently published version instead of an older cached version.txt.
            con = (HttpURLConnection) new URL(base + "version.txt?check=" + System.currentTimeMillis()).openConnection();
            con.setUseCaches(false);
            con.setConnectTimeout(10000);
            con.setReadTimeout(10000);
            con.setInstanceFollowRedirects(false);
            con.setRequestProperty("Cache-Control", "no-cache, no-store, max-age=0");
            con.setRequestProperty("Pragma", "no-cache");
            con.setRequestProperty("Accept", "text/plain");
            if (con.getResponseCode() != 200) return null;
            String[] lines = read(con.getInputStream()).trim().split("\\r?\\n");
            if (lines.length < 2) return null;
            String version = lines[0].trim();
            String digest = lines[1].trim().toLowerCase(java.util.Locale.US);
            if (!version.matches("\\d+\\.\\d+\\.\\d+") || !digest.matches("[0-9a-f]{64}")) return null;
            return new String[] {version, base + "AndroidFarming-" + version + ".apk", digest};
        } catch (Throwable error) {
            return null;
        } finally {
            if (con != null) con.disconnect();
        }
    }

    /** Offers only a version with a valid SHA-256 manifest entry. */
    private static Found offerIfNewer(Context app, SharedPreferences p, String best, String bestUrl, String sha256) {
        if (compare(best, installed(app)) > 0 && sha256 != null && sha256.matches("(?i)[0-9a-f]{64}")) {
            p.edit().putString("found", best + "\n" + bestUrl + "\n" + sha256).apply();
            return new Found(best, bestUrl, sha256);
        }
        p.edit().remove("found").apply();
        return null;
    }

    /** Looks for a newer APK. Without force it asks GitHub at most every six hours. Calls back on the UI thread. */
    public static void check(Context c, final boolean force, final Callback cb) {
        final Context app = c.getApplicationContext();
        BgWork.run(() -> {
            SharedPreferences p = app.getSharedPreferences(PREFS, 0);
            if (!force && System.currentTimeMillis() - p.getLong("checked", 0) < EVERY_MS) {
                post(cb, saved(app));
                return;
            }
            Found found = null;
            String error = null;
            try {
                // Never fall back to an unhashed directory listing. A release must publish
                // version.txt with its SHA-256 manifest before the app offers it.
                String[] latest = latestFromVersionFile();
                if (latest == null) throw new Exception("Update metadata unavailable or invalid");
                lastError = null;
                found = offerIfNewer(app, p, latest[0], latest[1], latest[2]);
                p.edit().putLong("checked", System.currentTimeMillis()).apply();
                post(cb, found);
                return;
            } catch (Throwable th) {
                // Offline or GitHub unreachable: nothing to offer now, the next check tries again.
                found = null;
                error = th.getMessage() == null ? th.toString() : th.getMessage();
            }
            lastError = error;
            post(cb, found);
        });
    }

    private static void post(final Callback cb, final Found f) {
        if (cb == null) {
            return;
        }
        UI.post(() -> cb.done(f));
    }

    /** Shows the offer once per version in this process. */
    public static void offerOnce(final Activity a, Found f) {
        if (f == null || a.isFinishing() || f.version.equals(lastOffered)) {
            return;
        }
        lastOffered = f.version;
        offer(a, f);
    }

    /** The "Update available" card: version, and an Update button that downloads and installs it. */
    public static void offer(final Activity a, final Found f) {
        int pad = Ui.dp(a, 24.0f);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad, pad, Ui.dp(a, 12.0f));
        TextView title = Ui.text(a, "Update available", 20.0f, R.color.text, true);
        box.addView(title);
        TextView body = Ui.text(a, "Version " + f.version + " is ready. You have " + installed(a) + ".\nTap Update to download and install it.", 14.0f, R.color.muted, false);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
        bp.topMargin = Ui.dp(a, 8.0f);
        box.addView(body, bp);
        TextView now = Ui.primaryButton(a, "Update", R.color.primary);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, -2);
        np.topMargin = Ui.dp(a, 20.0f);
        box.addView(now, np);
        TextView later = Ui.textButton(a, "Later", R.color.muted);
        box.addView(later, new LinearLayout.LayoutParams(-1, -2));
        final Dialog d = Ui.modal(a, box);
        later.setOnClickListener(v -> d.dismiss());
        now.setOnClickListener(v -> {
            d.dismiss();
            download(a, f);
        });
        d.show();
    }

    /** Downloads the APK into the app's cache with a progress dialog, then hands it to the system installer. */
    static void download(final Activity a, final Found f) {
        final Context app = a.getApplicationContext();
        final Dialog progress = new Dialog(a, R.style.CenterDialog);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(a, 24.0f);
        box.setPadding(pad, pad, pad, pad);
        box.setBackground(Ui.shape(Ui.color(a, R.color.surface), Ui.dp(a, 16.0f)));
        TextView title = Ui.text(a, "Downloading...", 18.0f, R.color.text, true);
        box.addView(title, new LinearLayout.LayoutParams(-1, -2));
        TextView detail = Ui.text(a, "Downloading new version " + f.version + "...", 13.0f, R.color.muted, false);
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(-1, -2);
        dp.topMargin = Ui.dp(a, 8.0f);
        box.addView(detail, dp);
        progress.setContentView(box);
        progress.setCancelable(false);
        Window window = progress.getWindow();
        if (window != null) {
            window.setLayout(Math.min(a.getResources().getDisplayMetrics().widthPixels - Ui.dp(a, 32.0f), Ui.dp(a, 560.0f)), -2);
            window.setGravity(Gravity.CENTER);
        }
        progress.show();

        BgWork.run(() -> {
            try {
                File dir = new File(app.getCacheDir(), "updates");
                dir.mkdirs();
                File apk = new File(dir, "update.apk");
                HttpURLConnection con = (HttpURLConnection) new URL(f.url).openConnection();
                con.setInstanceFollowRedirects(false);
                con.setConnectTimeout(15000);
                con.setReadTimeout(30000);
                if (!"raw.githubusercontent.com".equalsIgnoreCase(con.getURL().getHost())
                        || con.getResponseCode() != 200) {
                    throw new SecurityException("Update download host or response was not trusted");
                }
                long contentLength = con.getContentLengthLong();
                try (InputStream in = con.getInputStream(); FileOutputStream out = new FileOutputStream(apk)) {
                    byte[] buf = new byte[65536];
                    int n;
                    long total = 0L;
                    while ((n = in.read(buf)) != -1) {
                        total += n;
                        if (total > 100L * 1024L * 1024L) {
                            throw new SecurityException("Update package is too large");
                        }
                        out.write(buf, 0, n);
                        final long done = total;
                        final long len = contentLength;
                        UI.post(() -> detail.setText("Downloading... " + (len > 0 ? (done * 100 / len) + "%" : done / 1024 + " KB")));
                    }
                    out.getFD().sync();
                }
                if (!validDownloadedApk(app, apk, f)) {
                    apk.delete();
                    throw new SecurityException("Downloaded update failed integrity or signing checks");
                }
                UI.post(() -> {
                    progress.dismiss();
                    install(a, apk, f);
                });
            } catch (Throwable th) {
                UI.post(() -> {
                    progress.dismiss();
                    Toast.makeText(a,
                            th instanceof SecurityException
                                    ? "Update verification failed. APK was not installed."
                                    : "Download failed. Check the internet and try again.",
                            Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private static String sha256(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new java.io.FileInputStream(file)) {
            byte[] buffer = new byte[65536];
            int n;
            while ((n = in.read(buffer)) != -1) digest.update(buffer, 0, n);
        }
        StringBuilder out = new StringBuilder(64);
        for (byte b : digest.digest()) out.append(String.format(java.util.Locale.US, "%02x", b & 0xff));
        return out.toString();
    }

    private static boolean sameSigningLineage(PackageInfo installed, PackageInfo candidate) {
        if (Build.VERSION.SDK_INT < 28 || installed.signingInfo == null || candidate.signingInfo == null) return false;
        SigningInfo a = installed.signingInfo;
        SigningInfo b = candidate.signingInfo;
        Signature[] installedSigners = a.getApkContentsSigners();
        Signature[] candidateSigners = b.getApkContentsSigners();
        if (installedSigners == null || candidateSigners == null
                || installedSigners.length == 0 || candidateSigners.length == 0) return false;
        Set<String> installedSet = new HashSet<>();
        Set<String> candidateSet = new HashSet<>();
        for (Signature signature : installedSigners) installedSet.add(signature.toCharsString());
        for (Signature signature : candidateSigners) candidateSet.add(signature.toCharsString());
        if (a.hasMultipleSigners() || b.hasMultipleSigners()) {
            return a.hasMultipleSigners() && b.hasMultipleSigners() && installedSet.equals(candidateSet);
        }
        // For a single-signer key rotation, the candidate's Android-verified signing history
        // must explicitly include the currently installed signer.
        Signature[] candidateHistory = b.getSigningCertificateHistory();
        if (candidateHistory == null) return false;
        for (String signer : installedSet) {
            boolean found = false;
            for (Signature history : candidateHistory) {
                if (signer.equals(history.toCharsString())) { found = true; break; }
            }
            if (!found) return false;
        }
        return true;
    }

    /** Validate digest, package identity, version monotonicity and the installed signing lineage. */
    private static boolean validDownloadedApk(Context app, File apk, Found expected) {
        try {
            if (!apk.isFile() || apk.length() < 100000L || apk.length() > 100L * 1024L * 1024L) return false;
            if (!expected.sha256.equalsIgnoreCase(sha256(apk))) return false;
            PackageManager pm = app.getPackageManager();
            PackageInfo installed = pm.getPackageInfo(app.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
            PackageInfo candidate = pm.getPackageArchiveInfo(apk.getAbsolutePath(), PackageManager.GET_SIGNING_CERTIFICATES);
            if (candidate == null || !app.getPackageName().equals(candidate.packageName)) return false;
            if (!expected.version.equals(candidate.versionName)) return false;
            if (candidate.getLongVersionCode() <= installed.getLongVersionCode()) return false;
            return sameSigningLineage(installed, candidate);
        } catch (Throwable error) {
            return false;
        }
    }

    static void install(Activity a, File apk, Found expected) {
        if (Build.VERSION.SDK_INT >= 26 && !a.getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(a, "Allow installs from this app, then tap Update again.", Toast.LENGTH_LONG).show();
            a.startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName())));
            return;
        }
        Uri uri = FileProvider.getUriForFile(a, a.getPackageName() + ".reports", apk);
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri, "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        a.startActivity(i);
    }
}
