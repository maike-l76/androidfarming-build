package app.androidfarming;

import android.app.Application;

/** Application entry: installs the crash recorder before any screen starts. */
public class FarmingApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        CrashReport.install(this);
    }
}
