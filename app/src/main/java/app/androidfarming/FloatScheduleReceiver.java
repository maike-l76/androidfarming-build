package app.androidfarming;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Fires at each work window boundary: applies the window, then sets the next boundary. */
public class FloatScheduleReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        final Context app = context.getApplicationContext();
        BgWork.run(new Runnable() {
            @Override
            public void run() {
                FloatSchedule.apply(app);
                FloatSchedule.reschedule(app);
            }
        });
    }
}
