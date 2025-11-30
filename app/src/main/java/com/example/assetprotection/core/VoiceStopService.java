package com.example.assetprotection.core;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;
import android.util.Log;

import com.example.assetprotection.util.Prefs;

public class VoiceStopService extends Service {
    private static final String TAG = "VoiceStopService";

    public static final String ACTION_STOP_PROTECTION = "stop_protection";

    @Override
    public IBinder onBind(Intent bindingIntent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent startCommandIntent, int flags, int startId) {
        Log.d(TAG, "VoiceStopService received command");

        if (startCommandIntent != null
                && ACTION_STOP_PROTECTION.equals(startCommandIntent.getAction())) {

            Log.w(TAG, "Stopping protection via voice command");
            Prefs.emergencyDisable(this);
            stopSelf();
        }

        return START_NOT_STICKY;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        Log.d(TAG, "VoiceStopService created");
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        Log.d(TAG, "VoiceStopService destroyed");
    }
}
