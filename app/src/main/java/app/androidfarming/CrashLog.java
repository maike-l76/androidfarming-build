package app.androidfarming;

import android.content.Context;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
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
public final class CrashLog {
    private static final String FILE = "last_error.txt";
    private static final String TRACE = "run_trace.txt";
    private static final int TRACE_LINES = 300;
    private static final long TRACE_MAX_BYTES = 48 * 1024;
    private static Context appContext;

    private CrashLog() {
    }

    /** Installs the handler for errors on the main thread and any other thread. */
    public static void install(final Context context) {
        appContext = context.getApplicationContext();
        dropStale(appContext);
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            record("uncaught on " + thread.getName(), error);
            if (previous != null) {
                previous.uncaughtException(thread, error);
            }
        });
    }

    /** An error written before the current version was installed is old news: it is removed, so Settings shows only current problems. */
    public static void dropStale(Context context) {
        try {
            File file = new File(context.getFilesDir(), FILE);
            if (!file.exists()) {
                return;
            }
            long updated = context.getPackageManager().getPackageInfo(context.getPackageName(), 0).lastUpdateTime;
            if (file.lastModified() < updated) {
                file.delete();
            }
        } catch (Throwable ignored) {
            // a missing package info must never stop the app from starting
        }
    }

    public static synchronized void record(String where, Throwable error) {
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
    public static String redact(String text) {
        return text
                .replaceAll("(?i)(c_user|i_user|xs|token|cookie|secret|pass(word)?|pin)=[^;\\s\"']+", "$1=[hidden]")
                .replaceAll("\\d{6,}", "[number]");
    }

    /** The last recorded error, or null when there is none. */
    public static String last(Context context) {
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

    /** Records why a floating window was or was not opened. The newest lines are kept, nothing identifying. */
    public static synchronized void trace(Context context, String text) {
        try {
            File file = new File(context.getApplicationContext().getFilesDir(), TRACE);
            String line = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date()) + "  " + redact(text) + "\n";
            // Every floating window is its own process and writes here too. A single append is not lost when two
            // processes write at once (the old read-modify-write could drop lines or tear the file).
            try (java.io.FileOutputStream out = new java.io.FileOutputStream(file, true)) {
                out.write(line.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            if (file.length() > TRACE_MAX_BYTES && !isSubprocess()) {
                List<String> lines = new ArrayList<>(Files.readAllLines(file.toPath(), java.nio.charset.StandardCharsets.UTF_8));
                while (lines.size() > TRACE_LINES) {
                    lines.remove(0);
                }
                Files.write(file.toPath(), lines, java.nio.charset.StandardCharsets.UTF_8);
            }
        } catch (Throwable ignored) {
            // tracing must never cause a crash
        }
    }

    /** Only the main process trims the trace; floating-window processes just append. */
    private static boolean isSubprocess() {
        try {
            return android.os.Process.myProcessName().contains(":");
        } catch (Throwable t) {
            return true;
        }
    }

    /** The recent trace lines, or an empty string. */
    public static String traceText(Context context) {
        try {
            File file = new File(context.getFilesDir(), TRACE);
            if (!file.exists()) {
                return "";
            }
            return new String(Files.readAllBytes(file.toPath()), "UTF-8");
        } catch (Throwable e) {
            return "";
        }
    }
}
