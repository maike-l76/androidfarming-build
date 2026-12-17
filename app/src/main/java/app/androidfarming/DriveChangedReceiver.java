package app.androidfarming;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Runs in the main process. Account and page windows (other processes) send it a broadcast after they
 * change data, because only the main process has WorkManager. It schedules the Drive backup.
 */
public final class DriveChangedReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        DriveSync.onChanged(context);
    }
}
