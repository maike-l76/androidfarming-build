package app.androidfarming;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Runs the scheduled account check, and re-arms the schedule after the phone restarts. */
public class AccountCheckReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(action)) {
            AccountCheck.schedule(context);
            final Context app = context.getApplicationContext();
            BgWork.run(new Runnable() {
                @Override
                public void run() {
                    FloatSchedule.reschedule(app);
                }
            });
            return;
        }
        if (AccountCheck.interval(context) <= 0L) {
            return;
        }
        try {
            context.startService(new Intent(context, AccountCheckService.class));
        } catch (Throwable ignored) {
        }
    }
}
