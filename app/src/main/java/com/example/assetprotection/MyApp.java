package com.example.assetprotection;

import android.app.Application;
import android.content.pm.ApplicationInfo;
import android.os.StrictMode;

import com.example.assetprotection.util.Prefs;
import com.google.android.material.color.DynamicColors;

public class MyApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();

        // 1) Preload / migrate prefs off the main thread
        Prefs.warm(this);

        // 2) Ensure a sensible default on first run
        if (Prefs.isFirstRun(this)) {
            Prefs.setMode(this, Prefs.MODE_BALANCED);
        }

        // 3) Material dynamic colour
        DynamicColors.applyToActivitiesIfAvailable(this);

        // 4) Optional: StrictMode only when the app is debuggable
        boolean isDebug = (getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        if (isDebug) {
            StrictMode.setThreadPolicy(
                    new StrictMode.ThreadPolicy.Builder()
                            .detectAll()
                            .penaltyLog()
                            .build()
            );
            StrictMode.setVmPolicy(
                    new StrictMode.VmPolicy.Builder()
                            .detectLeakedClosableObjects()
                            .penaltyLog()
                            .build()
            );
        }
    }
}
