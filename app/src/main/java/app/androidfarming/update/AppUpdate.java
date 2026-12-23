package app.androidfarming.update;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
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
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * In-app update. The public build repo keeps every APK on its dist branch as AndroidFarming-x.y.z.apk.
 * The app looks there for the newest one, offers it, downloads it and opens the system installer.
 */
public final class AppUpdate {
    static final String REPO = "maike-l76/androidfarming-build";
    static final String BRANCH = "dist";
    private static final Pattern NAME = Pattern.compile("AndroidFarming-(\\d+)\\.(\\d+)\\.(\\d+)\\.apk");
    private static final String PREFS = "app_update";
    private static final long EVERY_MS = 6L * 60 * 60 * 1000;
    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static String lastOffered = "";
    /** Why the last check found nothing, or null when the check itself worked. */
    public static volatile String lastError = null;

    public static final class Found {
        final String version;
        final String url;

        Found(String version, String url) {
            this.version = version;
            this.url = url;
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
        return new Found(parts[0], parts[1]);
    }

    /** Reads version.txt from the dist branch: {version, apk url}, or null when it is not there. */
    private static String[] latestFromVersionFile() {
        try {
            String base = "https://raw.githubusercontent.com/" + REPO + "/" + BRANCH + "/";
            HttpURLConnection con = (HttpURLConnection) new URL(base + "version.txt").openConnection();
            con.setConnectTimeout(10000);
            con.setReadTimeout(10000);
            if (con.getResponseCode() != 200) {
                return null;
            }
            String v = read(con.getInputStream()).trim();
            if (!v.matches("\\d+\\.\\d+\\.\\d+")) {
                return null;
            }
            return new String[] {v, base + "AndroidFarming-" + v + ".apk"};
        } catch (Throwable th) {
            return null;
        }
    }

    /** Offers the version when it is newer than the installed one, and remembers it. */
    private static Found offerIfNewer(Context app, SharedPreferences p, String best, String bestUrl) {
        if (compare(best, installed(app)) > 0) {
            p.edit().putString("found", best + "\n" + bestUrl).apply();
            return new Found(best, bestUrl);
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
                // The plain file version.txt is not limited like the GitHub API (60 requests an hour per network).
                String[] latest = latestFromVersionFile();
                if (latest != null) {
                    lastError = null;
                    found = offerIfNewer(app, p, latest[0], latest[1]);
                    p.edit().putLong("checked", System.currentTimeMillis()).apply();
                    post(cb, found);
                    return;
                }
                HttpURLConnection con = (HttpURLConnection) new URL("https://api.github.com/repos/" + REPO + "/contents?ref=" + BRANCH).openConnection();
                con.setConnectTimeout(10000);
                con.setReadTimeout(10000);
                con.setRequestProperty("Accept", "application/vnd.github+json");
                if (con.getResponseCode() != 200) {
                    throw new Exception("http " + con.getResponseCode());
                }
                JSONArray arr = new JSONArray(read(con.getInputStream()));
                String best = null;
                String bestUrl = null;
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    Matcher m = NAME.matcher(o.optString("name"));
                    if (!m.matches()) {
                        continue;
                    }
                    String v = m.group(1) + "." + m.group(2) + "." + m.group(3);
                    if (best == null || compare(v, best) > 0) {
                        best = v;
                        bestUrl = o.optString("download_url");
                    }
                }
                if (best != null && compare(best, installed(app)) > 0 && bestUrl != null && !bestUrl.isEmpty()) {
                    found = new Found(best, bestUrl);
                    p.edit().putString("found", best + "\n" + bestUrl).apply();
                } else {
                    p.edit().remove("found").apply();
                }
                p.edit().putLong("checked", System.currentTimeMillis()).apply();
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

    /** Downloads the APK into the app's cache, then hands it to the system installer. */
    static void download(final Activity a, final Found f) {
        Toast.makeText(a, "Downloading " + f.version + "...", Toast.LENGTH_LONG).show();
        final Context app = a.getApplicationContext();
        BgWork.run(() -> {
            try {
                File dir = new File(app.getCacheDir(), "updates");
                dir.mkdirs();
                File apk = new File(dir, "update.apk");
                HttpURLConnection con = (HttpURLConnection) new URL(f.url).openConnection();
                con.setInstanceFollowRedirects(true);
                con.setConnectTimeout(15000);
                con.setReadTimeout(30000);
                if (con.getResponseCode() != 200) {
                    throw new Exception("http " + con.getResponseCode());
                }
                try (InputStream in = con.getInputStream(); FileOutputStream out = new FileOutputStream(apk)) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                    }
                }
                UI.post(() -> install(a, apk));
            } catch (Throwable th) {
                UI.post(() -> Toast.makeText(a, "Download failed. Check the internet and try again.", Toast.LENGTH_LONG).show());
            }
        });
    }

    static void install(Activity a, File apk) {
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
