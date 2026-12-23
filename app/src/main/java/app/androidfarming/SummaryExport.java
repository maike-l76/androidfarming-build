package app.androidfarming;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;
import androidx.core.content.FileProvider;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Writes a plain summary of accounts and pages for the overview dashboard.
 * The file holds names, status, page counts and dates only: no passwords, numbers, cookies or IDs.
 */
public final class SummaryExport {

    private SummaryExport() {
    }

    static JSONArray build(List<Account> all) throws Exception {
        JSONArray out = new JSONArray();
        for (Account a : all) {
            JSONObject o = new JSONObject();
            o.put("name", a.name == null ? "" : a.name);
            o.put("group", a.group == null ? "" : a.group);
            if (a.isPage()) {
                o.put("type", "page");
                o.put("status", a.disabled ? "Disabled" : "Active");
                o.put("pages", 0);
                o.put("lastPageAdded", a.created);
            } else {
                int pages = 0;
                long latest = 0L;
                for (Account p : all) {
                    if (p.isPage() && a.id != null && a.id.equals(p.parentId)) {
                        pages++;
                        latest = Math.max(latest, p.created);
                    }
                }
                o.put("type", "account");
                o.put("status", a.disabled ? "Disabled" : (a.signedIn() ? "Active" : "Sign in needed"));
                o.put("pages", pages);
                o.put("lastPageAdded", latest);
            }
            out.put(o);
        }
        return out;
    }

    static void export(Activity activity, List<Account> all) {
        try {
            File dir = new File(activity.getCacheDir(), "reports");
            dir.mkdirs();
            File file = new File(dir, "AndroidFarming-summary.json");
            try (FileOutputStream os = new FileOutputStream(file)) {
                os.write(build(all).toString(2).getBytes(StandardCharsets.UTF_8));
            }
            Uri uri = FileProvider.getUriForFile(activity, activity.getPackageName() + ".reports", file);
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("application/json");
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.startActivity(Intent.createChooser(send, "Share summary"));
        } catch (Exception e) {
            Toast.makeText(activity, "Could not export the summary", Toast.LENGTH_LONG).show();
        }
    }
}
