package app.androidfarming;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

/**
 * Runs the Drive backup through WorkManager, so it still runs after the app has been closed,
 * the process has been killed, or the phone has restarted. It is scheduled once a short time
 * after any account or settings change (so several quick changes become one upload), and again
 * on its own every 15 minutes as a safety net. A failed attempt is retried with backoff, up to a
 * limit, so a short network outage is not reported as a lost backup.
 */
public final class DriveUploadWorker extends Worker {
    private static final int MAX_ATTEMPTS = 8;

    public DriveUploadWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        if (DriveSync.runBackgroundUpload(getApplicationContext())) {
            return Result.success();
        }
        return getRunAttemptCount() < MAX_ATTEMPTS ? Result.retry() : Result.failure();
    }
}
