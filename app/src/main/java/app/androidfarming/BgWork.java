package app.androidfarming;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * One background thread for disk and process-list work that must never run on the UI thread.
 * Results are sent back to the UI with a Handler on the main looper.
 */
public final class BgWork {
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "af-bg");
        t.setDaemon(true);
        return t;
    });

    /** Stop actions get their own thread, so they are never queued behind slow disk work on the main one. */
    private static final ExecutorService URGENT = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "af-urgent");
        t.setDaemon(true);
        return t;
    });

    private BgWork() {
    }

    public static void runNow(final Runnable r) {
        URGENT.execute(() -> {
            try {
                r.run();
            } catch (Throwable t) {
                CrashLog.record("urgent", t);
            }
        });
    }

    public static void run(final Runnable r) {
        POOL.execute(() -> {
            try {
                r.run();
            } catch (Throwable t) {
                CrashLog.record("background", t);
            }
        });
    }
}
