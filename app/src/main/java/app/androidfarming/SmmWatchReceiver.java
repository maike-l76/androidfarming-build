package app.androidfarming;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Runs the background SMM order check, and re-arms it after the phone restarts. */
public class SmmWatchReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        final Context app = context.getApplicationContext();
        final boolean boot = intent != null && Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction());
        BgWork.run(new Runnable() {
            @Override
            public void run() {
                if (boot) {
                    SmmWatch.schedule(app);
                } else {
                    SmmWatch.check(app);
                }
            }
        });
    }
}
