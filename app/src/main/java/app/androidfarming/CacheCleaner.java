package app.androidfarming;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.webkit.WebView;
import java.io.File;

/**
 * Clears the browser's HTTP cache and the app's cache folder when the app is closed.
 * Login cookies and saved sessions are kept, so accounts stay signed in.
 */
final class CacheCleaner {
    private CacheCleaner() {
    }

    static void clearOnExit(final Context context) {
        final Context app = context.getApplicationContext();
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                try {
                    WebView web = new WebView(app);
                    web.clearCache(true);
                    web.destroy();
                } catch (Throwable ignored) {
                    // The cache is a convenience: never let its cleanup break closing the app.
                }
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        deleteChildren(app.getCacheDir());
                    }
                }).start();
            }
        });
    }

    private static void deleteChildren(File dir) {
        File[] children = dir == null ? null : dir.listFiles();
        if (children == null) {
            return;
        }
        for (File child : children) {
            deleteRecursive(child);
        }
    }

    private static void deleteRecursive(File file) {
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursive(child);
                }
            }
        }
        file.delete();
    }
}
