package app.androidfarming;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * One background thread for disk and process-list work that must never run on the UI thread.
 * Results are sent back to the UI with a Handler on the main looper.
 */
final class BgWork {
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "af-bg");
        t.setDaemon(true);
        return t;
    });

    private BgWork() {
    }

    static void run(final Runnable r) {
        POOL.execute(() -> {
            try {
                r.run();
            } catch (Throwable t) {
                CrashLog.record("background", t);
            }
        });
    }
}
