package app.androidfarming;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Restarts the customer bot after the phone restarts or the app is updated, if it was switched on. */
public class BotBootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        // After a restart, or after the app is updated, the bot starts again without opening the app.
        if (intent != null && (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction()))) {
            BotService.ensure(context.getApplicationContext());
        }
    }
}
