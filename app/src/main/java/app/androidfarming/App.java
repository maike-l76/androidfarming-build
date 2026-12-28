package app.androidfarming;

import android.app.Application;
import android.os.StrictMode;
import android.content.pm.ApplicationInfo;

public class App extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        CrashLog.install(this);
        AccountStore st = AccountStore.get(this);
        if (st.all().isEmpty()) {
            Account o = st.create(this);
            st.updateSession(o.id, "c_user=100001; xs=abc", null);
            for (int i = 1; i <= 5; i++) {
                st.createPage(st.find(o.id), "20000" + i, "Test page " + i);
            }
        }
        // The API panel storage is removed; clear what an earlier version left on this phone (API keys included).
        getSharedPreferences("smm_store", MODE_PRIVATE).edit().clear().apply();
        // Debug builds only: report slow disk/network work on the main thread, a common cause of hangs.
        if ((getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            StrictMode.setThreadPolicy(new StrictMode.ThreadPolicy.Builder()
                    .detectDiskReads().detectDiskWrites().detectNetwork()
                    .penaltyLog().build());
        }
    }
}
