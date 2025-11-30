package com.example.assetprotection.core;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.example.assetprotection.util.Prefs;


import android.app.KeyguardManager;


public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !Prefs.isEnabled(context)) return;

        String action = intent.getAction();
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                || Intent.ACTION_USER_UNLOCKED.equals(action)) {
            startAgent(context);
            return;
        }

        if (Intent.ACTION_BOOT_COMPLETED.equals(action)) {
            // Start only after first unlock to avoid direct-boot quirks
            KeyguardManager km = (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
            boolean locked = km != null && km.isDeviceLocked();
            if (!locked) startAgent(context);
        }
    }

    private void startAgent(Context c) {
        // Uses startForegroundService inside the service’s helper
        ProtectionService.start(c);
    }
}
