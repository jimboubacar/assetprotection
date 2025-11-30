
package com.example.assetprotection.core;

import android.accessibilityservice.AccessibilityService;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.view.accessibility.AccessibilityEvent;

import com.example.assetprotection.ui.LockOverlayActivity;
import com.example.assetprotection.util.Prefs;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/*
  Accessibility-based enforcement layer.
     Watches for window changes.
     If the foreground app is protected tries to get the user out of it
     (back / home) and shows our lock overlay.
  NOTE: this only works if the user has enabled the service in
  Settings > Accessibility.
 */
@SuppressLint("AccessibilityPolicy")
public class GuardAccessibilityService extends AccessibilityService {

    // Packages we MUST NOT block, otherwise we’ll lock ourselves out
    private static final Set<String> ALLOWED_PACKAGES = new HashSet<>(
            Arrays.asList(
                    "com.example.assetprotection", // the app
                    "com.android.settings",   // let user reach settings
                    "com.android.systemui"  // status bar / recents
            )
    );


    @Override
    public void onAccessibilityEvent(AccessibilityEvent accessibilityEvent) {
        if (accessibilityEvent == null) return;
        if (accessibilityEvent.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;

        // If protection is off, do nothing
        if (!Prefs.isEnabled(this)) return;

        CharSequence packageNameRaw = accessibilityEvent.getPackageName();
        if (packageNameRaw == null) return;
        String packageName = packageNameRaw.toString();

        // Don’t block ourselves or system UIs
        if (ALLOWED_PACKAGES.contains(packageName)) {
            return;
        }

        boolean isProtectAllEnabled = Prefs.protectAll(this);
        Set<String> protectedPackages = Prefs.getSelectedApps(this);

        // If user chose “Protect all” or this specific app is in the protected set; act
        if (isProtectAllEnabled || protectedPackages.contains(packageName)) {
            // 1) Try to take the user off that screen quickly
            // back first (most natural), then home as a fallback
            performGlobalAction(GLOBAL_ACTION_BACK);
            performGlobalAction(GLOBAL_ACTION_HOME);

            // 2) Show our overlay / lock screen on top
            Intent lockOverlayIntent = new Intent(this, LockOverlayActivity.class);
            lockOverlayIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
            lockOverlayIntent.putExtra("target_pkg", packageName);
            startActivity(lockOverlayIntent);
        }
    }

    @Override
    public void onInterrupt() {

    }

}

