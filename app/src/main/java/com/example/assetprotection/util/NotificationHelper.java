package com.example.assetprotection.util;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.app.NotificationCompat;

import com.example.assetprotection.R;
import com.example.assetprotection.core.StopReceiver;
import com.example.assetprotection.ui.ThreatLogActivity;

public final class NotificationHelper {
    private NotificationHelper() {}

    public static final String CH_AGENT = "agent_status";
    public static final String CH_ALERT = "threat_alerts";
    public static final String CH_PROTECTION = "protection";

    private static final int ID_ALERT = 2;      // single alert slot
    private static final long ALERT_MIN_INTERVAL_MS = 4000;// 4s global throttle
    private static volatile long lastAlertAt = 0L;

    public static void ensureChannels(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel agent = new NotificationChannel(
                    CH_AGENT, "Agent Status", NotificationManager.IMPORTANCE_MIN);
            agent.setDescription("Background agent status");
            nm.createNotificationChannel(agent);

            NotificationChannel alerts = new NotificationChannel(
                    CH_ALERT, "Threat Alerts", NotificationManager.IMPORTANCE_HIGH);
            alerts.setDescription("Suspicious activity alerts");
            nm.createNotificationChannel(alerts);

            NotificationChannel protection = new NotificationChannel(
                    CH_PROTECTION, "Protection Control", NotificationManager.IMPORTANCE_LOW);
            protection.setDescription("Protection status and controls");
            nm.createNotificationChannel(protection);
        }
    }

    /* Protection notification with STOP action */
    public static Notification createProtectionNotification(Context context, String content) {
        ensureChannels(context);

        Intent stopIntent = new Intent(context, StopReceiver.class);
        PendingIntent stopPending = PendingIntent.getBroadcast(context, 0, stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        return new NotificationCompat.Builder(context, CH_PROTECTION)
                .setSmallIcon(R.drawable.ic_stat_lock)
                .setContentTitle("Asset Protection")
                .setContentText(content)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(new NotificationCompat.Builder(context, CH_PROTECTION)
                        .setSmallIcon(R.drawable.ic_stat_lock)
                        .setContentTitle(context.getString(R.string.app_name))
                        .setContentText(context.getString(R.string.notification_redacted))
                        .build())
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setOngoing(true)
                .addAction(R.drawable.ic_stop, "STOP", stopPending)
                .build();
    }

    /* Show/replace a single alert notification, rate-limited.
     Callers do NOT pass an ID anymore. */
    public static void showAlert(Context c, String title, String content) {
        ensureChannels(c);

        long now = System.currentTimeMillis();
        if (now - lastAlertAt < ALERT_MIN_INTERVAL_MS) return; // global rate-limit
        lastAlertAt = now;

        PendingIntent pi = PendingIntent.getActivity(
                c, 0,
                new Intent(c, ThreatLogActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Notification n = new NotificationCompat.Builder(c, CH_ALERT)
                .setSmallIcon(R.drawable.ic_stat_lock)
                .setContentTitle(title)
                .setContentText(content)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(content))
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(new NotificationCompat.Builder(c, CH_ALERT)
                        .setSmallIcon(R.drawable.ic_stat_lock)
                        .setContentTitle(c.getString(R.string.app_name))
                        .setContentText(c.getString(R.string.notification_redacted))
                        .build())
                .setOnlyAlertOnce(true)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build();

        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.notify(ID_ALERT, n);
    }

}