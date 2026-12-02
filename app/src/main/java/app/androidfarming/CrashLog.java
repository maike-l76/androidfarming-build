package app.androidfarming;

import android.content.Context;
import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Keeps the last errors in a small file in the app's own storage, so a problem can be read later
 * (Settings > About > Last error). Nothing is sent anywhere.
 */
final class CrashLog {
    private static final String FILE = "last_error.txt";
    private static Context appContext;

    private CrashLog() {
    }

    /** Installs the handler for errors on the main thread and any other thread. */
    static void install(final Context context) {
        appContext = context.getApplicationContext();
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            record("uncaught on " + thread.getName(), error);
            if (previous != null) {
                previous.uncaughtException(thread, error);
            }
        });
    }

    static synchronized void record(String where, Throwable error) {
        if (appContext == null) {
            return;
        }
        try {
            StringWriter text = new StringWriter();
            text.append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date())).append("  ").append(where).append('\n');
            error.printStackTrace(new PrintWriter(text));
            try (FileWriter out = new FileWriter(new File(appContext.getFilesDir(), FILE), false)) {
                out.write(redact(text.toString()));
            }
        } catch (Throwable ignored) {
            // logging must never cause a crash
        }
    }

    /**
     * Hides account ids, long numbers and login-like values before the log is written, so the
     * file never holds data that could identify an account or a session.
     */
    static String redact(String text) {
        return text
                .replaceAll("(?i)(c_user|i_user|xs|token|cookie|secret|pass(word)?|pin)=[^;\\s\"']+", "$1=[hidden]")
                .replaceAll("\\d{6,}", "[number]");
    }

    /** The last recorded error, or null when there is none. */
    static String last(Context context) {
        try {
            File file = new File(context.getFilesDir(), FILE);
            if (!file.exists()) {
                return null;
            }
            byte[] data = java.nio.file.Files.readAllBytes(file.toPath());
            return new String(data, "UTF-8");
        } catch (Throwable e) {
            return null;
        }
    }
}
