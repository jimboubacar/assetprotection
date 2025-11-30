package com.example.assetprotection.core;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.example.assetprotection.util.Prefs;

public class StopReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context appContext, Intent receivedIntent) {
        // Emergency stop when notification action is clicked
        Prefs.emergencyDisable(appContext);

        // Cancel the protection notification
        android.app.NotificationManager notificationManager =
                (android.app.NotificationManager) appContext.getSystemService(Context.NOTIFICATION_SERVICE);

        notificationManager.cancel(1); // Cancel the protection notification
    }
}

