package app.androidfarming;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Restarts the customer bot after the phone restarts, if it was switched on. */
public class BotBootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent != null && Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            BotService.ensure(context.getApplicationContext());
        }
    }
}
