package com.example.assetprotection.core;

import android.app.AppOpsManager;
import android.app.Service;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.Process;
import android.os.StatFs;
import android.provider.ContactsContract;
import android.provider.MediaStore;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.assetprotection.R;
import com.example.assetprotection.data.ThreatLogDbHelper;
import com.example.assetprotection.util.NotificationHelper;
import com.example.assetprotection.util.Prefs;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

public class ProtectionService extends Service {
    private static final String TAG = "ProtectionService";

    // Rate limiting
    private static final long APP_ALERT_WINDOW_MS = 30_000L; // 30s per app
    private static final long SYS_ALERT_WINDOW_MS = 15_000L; // 15s per system event type
    private final ConcurrentHashMap<String, Long> appAlertAt = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Long> systemAlertAt = new ConcurrentHashMap<>();


    private HandlerThread workerThread;
    private Handler worker;
    private ThreatLogDbHelper db;


    private BroadcastReceiver sysReceiver;
    private BroadcastReceiver batteryReceiver;


    private ContentObserver contactsObserver;
    private ContentObserver imagesObserver;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ArrayDeque<Long> recentPersonalChanges = new ArrayDeque<>();


    private final AtomicReference<String> lastFg = new AtomicReference<>("");
    private boolean appWatcherScheduled = false;

    public static void start(Context c) {
        ContextCompat.startForegroundService(c, new Intent(c, ProtectionService.class));
    }

    public static void stop(Context c) {
        c.stopService(new Intent(c, ProtectionService.class));
    }

    @Override
    public void onCreate() {
        super.onCreate();

        db = new ThreatLogDbHelper(this);
        NotificationHelper.ensureChannels(this);
        // Use the notification with STOP button
        startForeground(1, NotificationHelper.createProtectionNotification(
                this, getString(R.string.notif_agent_running)));

        workerThread = new HandlerThread("agent_worker");
        workerThread.start();
        worker = new Handler(workerThread.getLooper());

        registerReceivers();
        registerBatteryMonitor();
        scheduleAppWatcher();
        refreshPersonalObservers();

        logEvent("Agent", "Monitoring started", false);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        refreshPersonalObservers();
        scheduleAppWatcher();


        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        if (sysReceiver != null) {
            unregisterReceiver(sysReceiver);
            sysReceiver = null;
        }
        if (batteryReceiver != null) {
            unregisterReceiver(batteryReceiver);
            batteryReceiver = null;
        }
        unregisterPersonalDataObservers();

        logEvent("Agent", "Monitoring stopped", false);

        if (workerThread != null) {
            workerThread.quitSafely();
            workerThread = null;
        }
        worker = null;

        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }



    private void checkAutoStopConditions() {

        new Thread(() -> {
            String detectedReason = checkAutoStopConditionsInBackground();

            // Stop protection if needed (back on main thread)
            if (detectedReason != null) {
                new Handler(Looper.getMainLooper()).post(() -> autoStopProtection(detectedReason));
            }
        }).start();
    }



    private String checkAutoStopConditionsInBackground() {
        String stopReason = null;

        // Check storage first (this does disk I/O)
        try {
            StatFs statFs = new StatFs(Environment.getDataDirectory().getPath());
            long availableBytes = statFs.getAvailableBytes();
            long totalBytes = statFs.getTotalBytes();

            if (totalBytes > 0) {
                double freePercentage = (availableBytes / (double) totalBytes) * 100;
                if (freePercentage < 5.0) {
                    stopReason = "Storage space critically low";
                    Log.w(TAG, "Storage critically low: " + String.format("%.1f", freePercentage) + "% free");
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error checking storage", e);
        }

        // Check other conditions (these are fast and don't do disk I/O)
        if (stopReason == null && isBatteryCritical()) {
            stopReason = "Battery critical";
        }
        if (stopReason == null && isDeviceOverheating()) {
            stopReason = "Device overheating";
        }
        if (stopReason == null && isPowerSaveMode()) {
            stopReason = "Power save mode active";
        }

        return stopReason;
    }


     //Check if battery level is critically low
    private boolean isBatteryCritical() {
        try {
            Intent batteryIntent = registerReceiver(null,
                    new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (batteryIntent != null) {
                int level = batteryIntent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = batteryIntent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                if (level >= 0 && scale > 0) {
                    float batteryPct = (level / (float) scale) * 100;

                    // Consider battery critical below 5%
                    boolean isCritical = batteryPct <= 5.0f;
                    if (isCritical) {
                        Log.w(TAG, "Battery critically low: " + batteryPct + "%");
                    }
                    return isCritical;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error checking battery level", e);
        }
        return false;
    }


     // Check if device is overheating

    private boolean isDeviceOverheating() {
        try {
            // Method 1: Check battery temperature
            Intent batteryIntent = registerReceiver(null,
                    new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (batteryIntent != null) {
                int temperature = batteryIntent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);
                if (temperature > 0) {
                    // Temperature is in tenths of degrees Celsius
                    float tempCelsius = temperature / 10.0f;

                    // Consider overheating above 45°C
                    boolean isOverheating = tempCelsius > 45.0f;
                    if (isOverheating) {
                        Log.w(TAG, "Device overheating: " + tempCelsius + "°C");
                    }
                    return isOverheating;
                }
            }

            // Method 2: Check if device is in power save mode (indirect overheating indicator)
            if (isPowerSaveMode()) {
                Log.w(TAG, "Device in power save mode, possibly due to heat");
                return true;
            }
        } catch (Exception e) {
            Log.e(TAG, "Error checking device temperature", e);
        }
        return false;
    }


     //Check if device is in power save mode

    private boolean isPowerSaveMode() {
        try {
            PowerManager powerManager = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (powerManager != null) {
                boolean isPowerSave = powerManager.isPowerSaveMode();
                if (isPowerSave) {
                    Log.w(TAG, "Device in power save mode");
                }
                return isPowerSave;
            }
        } catch (Exception e) {
            Log.e(TAG, "Error checking power save mode", e);
        }
        return false;
    }



    private void autoStopProtection(String reason) {
        Log.w(TAG, "Auto-stopping protection: " + reason);

        // Stop protection
        Prefs.emergencyDisable(this);

        // Stop this service
        stopSelf();

        // Notify user
        NotificationHelper.showAlert(this, "Protection Auto-Stopped", reason);

        // Log the event
        logEvent("Auto-Stop", "Protection stopped automatically: " + reason, false);
    }



    private void registerBatteryMonitor() {
        batteryReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (Intent.ACTION_BATTERY_CHANGED.equals(intent.getAction())) {
                    // Background thread to avoid StrictMode violations
                    new Thread(() -> checkAutoStopConditions()).start();
                }
            }
        };

        registerReceiver(batteryReceiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
    }


    private void registerReceivers() {
        sysReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent broadcastIntent) {
                String actionName = broadcastIntent.getAction();

                if (Intent.ACTION_PACKAGE_ADDED.equals(actionName)) {
                    String installedPackageName = broadcastIntent.getData() != null
                            ? broadcastIntent.getData().getSchemeSpecificPart()
                            : "(unknown)";

                    handleSystemEvent(
                            getString(R.string.evt_app_installed),
                            getString(R.string.msg_package, installedPackageName)
                    );

                } else if ("android.net.wifi.WIFI_STATE_CHANGED".equals(actionName)) {
                    handleSystemEvent(
                            getString(R.string.evt_wifi),
                            getString(R.string.evt_wifi) + " state changed"
                    );

                } else if ("android.bluetooth.adapter.action.STATE_CHANGED".equals(actionName)) {
                    handleSystemEvent(
                            getString(R.string.evt_bluetooth),
                            getString(R.string.evt_bluetooth) + " state changed"
                    );

                } else if ("android.location.PROVIDERS_CHANGED".equals(actionName)) {
                    handleSystemEvent(
                            getString(R.string.evt_location),
                            getString(R.string.evt_location) + " providers changed"
                    );
                }
            }
        };

        IntentFilter packageChangeFilter = new IntentFilter();
        packageChangeFilter.addAction(Intent.ACTION_PACKAGE_ADDED);
        packageChangeFilter.addDataScheme("package");
        registerReceiver(sysReceiver, packageChangeFilter);

        IntentFilter systemStateChangeFilter = new IntentFilter();
        systemStateChangeFilter.addAction("android.net.wifi.WIFI_STATE_CHANGED");
        systemStateChangeFilter.addAction("android.bluetooth.adapter.action.STATE_CHANGED");
        systemStateChangeFilter.addAction("android.location.PROVIDERS_CHANGED");
        registerReceiver(sysReceiver, systemStateChangeFilter);
    }


    private void handleSystemEvent(String type, String message) {
        boolean alert;
        String mode = Prefs.getMode(this);
        if (Prefs.MODE_STRICT.equals(mode)) {
            alert = true;
        } else if (Prefs.MODE_BALANCED.equals(mode)) {
            alert = true;
        } else {
            alert = getString(R.string.evt_app_installed).equals(type);
        }

        long now = System.currentTimeMillis();
        Long last = systemAlertAt.get(type);
        if (last != null && (now - last) < SYS_ALERT_WINDOW_MS) {
            alert = false;
        } else {
            systemAlertAt.put(type, now);
        }

        logEvent(type, message, alert);
        if (alert) {
            NotificationHelper.showAlert(this, getString(R.string.app_name),
                    "Suspicious: " + type + " – " + message);
        }
    }


    private void scheduleAppWatcher() {
        if (appWatcherScheduled) return;
        if (!Prefs.protectApps(this) && !Prefs.protectAll(this)) return;

        appWatcherScheduled = true;
        worker.post(new Runnable() {
            @Override
            public void run() {
                try {
                    // Check auto-stop conditions before monitoring (runs in background thread)
                    checkAutoStopConditions();
                    watchForeground();
                } catch (Exception ignored) {}

                if (worker != null && isWorkerAlive()) {
                    worker.postDelayed(this, 5000);
                }
            }
        });
    }

    private void watchForeground() {
        if (!hasUsageAccess()) return;
        try {
            UsageStatsManager usm = (UsageStatsManager) getSystemService(Context.USAGE_STATS_SERVICE);
            long end = System.currentTimeMillis(), start = end - 10_000;
            UsageEvents ev = usm.queryEvents(start, end);
            if (ev == null) return;

            UsageEvents.Event e = new UsageEvents.Event();
            String top = null;
            while (ev.hasNextEvent()) {
                ev.getNextEvent(e);
                if (e.getEventType() == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                    top = e.getPackageName();
                }
            }
            if (top == null) return;

            String last = lastFg.get();
            if (!top.equals(last)) {
                lastFg.set(top);
                Set<String> selected = Prefs.getSelectedApps(this);
                boolean protectAll = Prefs.protectAll(this);
                if (protectAll || selected.contains(top)) {
                    handleAppEvent(top);
                }
            }
        } catch (SecurityException se) {
            logEvent("Agent", getString(R.string.msg_usage_unavailable), false);
        } catch (Exception ex) {
            logEvent("Agent",
                    getString(R.string.msg_watch_error, ex.getClass().getSimpleName()), false);
        }
    }

    private void handleAppEvent(String pkg) {
        String mode = Prefs.getMode(this);
        boolean alert = Prefs.MODE_STRICT.equals(mode);

        long now = System.currentTimeMillis();
        Long last = appAlertAt.get(pkg);
        if (last != null && (now - last) < APP_ALERT_WINDOW_MS) {
            alert = false;
        } else {
            appAlertAt.put(pkg, now);
        }

        logEvent("Protected App", "Opened: " + pkg, alert);
        if (alert) {
            NotificationHelper.showAlert(
                    this,
                    getString(R.string.app_name),
                    "Protected app activity: " + pkg
            );
        }
    }

    private boolean hasUsageAccess() {
        AppOpsManager appOps = (AppOpsManager) getSystemService(Context.APP_OPS_SERVICE);
        if (appOps == null) return false;
        int mode = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                ? appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), getPackageName())
                : appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), getPackageName());
        return mode == AppOpsManager.MODE_ALLOWED;
    }


    private void logEvent(String eventType, String eventMessage, boolean shouldTriggerAlert) {
        String formattedTimestamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.UK)
                .format(new Date());
        logEventAsync(formattedTimestamp, eventType, eventMessage, shouldTriggerAlert);
    }


    private void logEventAsync(final String timestamp,
                               final String eventType,
                               final String eventMessage,
                               final boolean shouldTriggerAlert) {
        postOrRun(() -> db.insert(timestamp, eventType, eventMessage, shouldTriggerAlert));
    }


    private boolean isWorkerAlive() {
        Handler workerHandler = worker;
        if (workerHandler == null) return false;

        Looper workerLooper = workerHandler.getLooper();
        Thread workerThread = workerLooper.getThread();

        return workerThread.isAlive();
    }


    private void postOrRun(Runnable runnableTask) {
        if (isWorkerAlive()) {
            worker.post(runnableTask);
        } else {
            runnableTask.run();
        }
    }


    private void refreshPersonalObservers() {
        boolean shouldObservePersonalData = Prefs.protectPersonal(this)
                && (hasContactsPermission() || hasPhotosPermission());

        if (shouldObservePersonalData) {
            registerPersonalDataObservers();
        } else {
            unregisterPersonalDataObservers();
        }
    }


    private boolean hasContactsPermission() {
        return ContextCompat.checkSelfPermission(
                this, android.Manifest.permission.READ_CONTACTS)
                == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasPhotosPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            return ContextCompat.checkSelfPermission(
                    this, android.Manifest.permission.READ_MEDIA_IMAGES)
                    == PackageManager.PERMISSION_GRANTED;
        } else {
            return ContextCompat.checkSelfPermission(
                    this, android.Manifest.permission.READ_EXTERNAL_STORAGE)
                    == PackageManager.PERMISSION_GRANTED;
        }
    }

    private void registerPersonalDataObservers() {
        if (contactsObserver == null && hasContactsPermission()) {
            contactsObserver = new ContentObserver(mainHandler) {
                @Override
                public void onChange(boolean selfChange, Uri uri) {
                    onPersonalDataChanged(getString(R.string.msg_contacts_changed));
                }
            };
            getContentResolver().registerContentObserver(
                    ContactsContract.Contacts.CONTENT_URI, true, contactsObserver);
        }
        if (imagesObserver == null && hasPhotosPermission()) {
            imagesObserver = new ContentObserver(mainHandler) {
                @Override
                public void onChange(boolean selfChange, Uri uri) {
                    onPersonalDataChanged(getString(R.string.msg_photos_changed));
                }
            };
            getContentResolver().registerContentObserver(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, imagesObserver);
        }
    }

    private void unregisterPersonalDataObservers() {
        if (contactsObserver != null) {
            getContentResolver().unregisterContentObserver(contactsObserver);
            contactsObserver = null;
        }
        if (imagesObserver != null) {
            getContentResolver().unregisterContentObserver(imagesObserver);
            imagesObserver = null;
        }
    }

    private void onPersonalDataChanged(String personalDataMessage) {
        final long eventTimestampMillis = System.currentTimeMillis();
        recentPersonalChanges.addLast(eventTimestampMillis);

        final long ACTIVITY_WINDOW_MILLIS = 60_000L; // 1 minute
        for (;;) {
            final Long oldestEventTimestamp = recentPersonalChanges.peekFirst();
            if (oldestEventTimestamp == null) break;
            if (eventTimestampMillis - oldestEventTimestamp <= ACTIVITY_WINDOW_MILLIS) break;
            recentPersonalChanges.pollFirst();
        }

        boolean isBurstOfChanges = recentPersonalChanges.size() >= 10;
        boolean shouldTriggerAlert =
                isBurstOfChanges || Prefs.MODE_STRICT.equals(Prefs.getMode(this));

        String formattedTimestamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.UK)
                .format(new Date(eventTimestampMillis));

        logEventAsync(
                formattedTimestamp,
                getString(R.string.title_personal_activity),
                personalDataMessage + (isBurstOfChanges ? " (burst)" : ""),
                shouldTriggerAlert
        );

        if (shouldTriggerAlert) {
            NotificationHelper.showAlert(
                    this,
                    getString(R.string.title_personal_activity),
                    isBurstOfChanges
                            ? getString(R.string.text_burst_personal)
                            : personalDataMessage
            );
        }
    }

}