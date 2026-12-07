package app.androidfarming;

import android.app.Application;
import android.os.StrictMode;
import android.content.pm.ApplicationInfo;

public class App extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        CrashLog.install(this);
        // Debug builds only: report slow disk/network work on the main thread, a common cause of hangs.
        if ((getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            StrictMode.setThreadPolicy(new StrictMode.ThreadPolicy.Builder()
                    .detectDiskReads().detectDiskWrites().detectNetwork()
                    .penaltyLog().build());
        }
    }
}
