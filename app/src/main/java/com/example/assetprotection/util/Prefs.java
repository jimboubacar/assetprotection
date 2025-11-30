
package com.example.assetprotection.util;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import com.example.assetprotection.core.GuardAccessibilityService;
import com.example.assetprotection.core.ProtectionService;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

public class Prefs {
    private static final String PREF = "ap_prefs";

    // Keys
    private static final String KEY_FIRST_RUN          = "first_run";
    private static final String KEY_PROTECT_PERSONAL   = "protect_personal";
    private static final String KEY_PROTECT_APPS       = "protect_apps";
    private static final String KEY_PROTECT_SYSTEM     = "protect_system";
    private static final String KEY_PROTECT_ALL        = "protect_all";
    private static final String KEY_SELECTED_APPS      = "selected_apps";
    private static final String KEY_MODE               = "security_mode";
    private static final String KEY_ENABLED            = "protection_enabled";
    private static final String KEY_ACCESSIBILITY_HINT = "accessibility_hint_shown";

    // Enforcement state keys
    private static final String KEY_LAST_FOREGROUND_APP = "last_foreground_app";
    private static final String KEY_RECENT_ALERTS = "recent_alerts";
    private static final String KEY_ENFORCEMENT_ACTIVE = "enforcement_active";

    // Legacy (old) key we migrate from
    private static final String LEGACY_KEY_PROTECT_ALL = "protectAll";


    public static final String MODE_STRICT   = "Strict";
    public static final String MODE_BALANCED = "Balanced";
    public static final String MODE_LIGHT    = "Light";

    private static final Executor IO = Executors.newSingleThreadExecutor();

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    /*  Call once from Application.onCreate() (MyApp) to warm SP and migrate old keys. */
    public static void warm(Context c) {
        IO.execute(() -> {
            SharedPreferences p = sp(c);
            p.getAll();

            // migrate legacy protectAll; protect all once
            if (p.contains(LEGACY_KEY_PROTECT_ALL) && !p.contains(KEY_PROTECT_ALL)) {
                boolean v = p.getBoolean(LEGACY_KEY_PROTECT_ALL, false);
                p.edit()
                        .putBoolean(KEY_PROTECT_ALL, v)
                        .remove(LEGACY_KEY_PROTECT_ALL)
                        .apply();
            }
        });
    }

    public static void emergencyDisable(Context context) {
        setEnabled(context, false);

        // Stop all services immediately
        stopProtectionServices(context);

        // Clear any pending enforcement
        clearEnforcementState(context);
    }

    public static void stopProtectionServices(Context context) {
        // Stop ProtectionService
        Intent protectionIntent = new Intent(context, ProtectionService.class);
        context.stopService(protectionIntent);

        // Stop Accessibility Service (if running)
        Intent accessibilityIntent = new Intent(context, GuardAccessibilityService.class);
        context.stopService(accessibilityIntent);
    }

    public static void clearEnforcementState(Context context) {
        SharedPreferences prefs = sp(context);
        prefs.edit()
                .remove(KEY_LAST_FOREGROUND_APP)
                .remove(KEY_RECENT_ALERTS)
                .remove(KEY_ENFORCEMENT_ACTIVE)
                .apply();
    }


    public static boolean isFirstRun(Context c) {
        return sp(c).getBoolean(KEY_FIRST_RUN, true);
    }
    public static void setFirstRun(Context c, boolean first) {
        sp(c).edit().putBoolean(KEY_FIRST_RUN, first).apply();
    }


    public static boolean isEnabled(Context c) {
        return sp(c).getBoolean(KEY_ENABLED, false);
    }
    public static void setEnabled(Context c, boolean v) {
        sp(c).edit().putBoolean(KEY_ENABLED, v).apply();
    }


    public static boolean protectPersonal(Context c) {
        return sp(c).getBoolean(KEY_PROTECT_PERSONAL, false);
    }
    public static void setProtectPersonal(Context c, boolean v) {
        sp(c).edit().putBoolean(KEY_PROTECT_PERSONAL, v).apply();
    }

    public static boolean protectApps(Context c) {
        return sp(c).getBoolean(KEY_PROTECT_APPS, false);
    }
    public static void setProtectApps(Context c, boolean v) {
        sp(c).edit().putBoolean(KEY_PROTECT_APPS, v).apply();
    }

    public static boolean protectSystem(Context c) {
        return sp(c).getBoolean(KEY_PROTECT_SYSTEM, false);
    }
    public static void setProtectSystem(Context c, boolean v) {
        sp(c).edit().putBoolean(KEY_PROTECT_SYSTEM, v).apply();
    }

    public static boolean protectAll(Context c) {
        return sp(c).getBoolean(KEY_PROTECT_ALL, false);
    }
    public static void setProtectAll(Context c, boolean v) {
        sp(c).edit().putBoolean(KEY_PROTECT_ALL, v).apply();
    }


    public static Set<String> getSelectedApps(Context c) {
        Set<String> raw = sp(c).getStringSet(KEY_SELECTED_APPS, Collections.emptySet());
        return raw.isEmpty() ? Collections.emptySet() : new HashSet<>(raw); // defensive copy
    }
    public static void setSelectedApps(Context c, Set<String> pkgs) {
        Set<String> copy = (pkgs == null || pkgs.isEmpty())
                ? Collections.emptySet()
                : new HashSet<>(pkgs);
        sp(c).edit().putStringSet(KEY_SELECTED_APPS, copy).apply();
    }


    public static String getMode(Context c) {
        return sp(c).getString(KEY_MODE, MODE_BALANCED);
    }
    public static void setMode(Context c, String mode) {
        sp(c).edit().putString(KEY_MODE, mode).apply();
    }


    public static boolean wasAccessibilityHintShown(Context c) {
        return sp(c).getBoolean(KEY_ACCESSIBILITY_HINT, false);
    }
    public static void setAccessibilityHintShown(Context c, boolean shown) {
        sp(c).edit().putBoolean(KEY_ACCESSIBILITY_HINT, shown).apply();
    }

    public static String summary(Context c) {
        return "Personal Data: " + (protectPersonal(c) ? "Yes" : "No") + "\n" +
                "Installed Apps: " + (protectApps(c) ? "Yes" : "No") + "\n" +
                "System Settings: " + (protectSystem(c) ? "Yes" : "No") + "\n" +
                "Protect All: " + (protectAll(c) ? "Yes" : "No") + "\n" +
                "Selected Apps: " + getSelectedApps(c).size() + "\n" +
                "Mode: " + getMode(c);
    }
}
