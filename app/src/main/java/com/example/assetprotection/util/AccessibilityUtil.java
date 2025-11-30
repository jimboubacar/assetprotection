package com.example.assetprotection.util;

import android.content.ComponentName;
import android.content.Context;
import android.provider.Settings;
import android.view.accessibility.AccessibilityManager;
import android.accessibilityservice.AccessibilityServiceInfo;

import java.util.List;

/*
 Helper to check whether our accessibility enforcement service is enabled.
 Works across build variants by deriving the component at runtime.
 */
public final class AccessibilityUtil {

    private AccessibilityUtil() {  }

    public static boolean isGuardEnabled(Context context) {
        // Build our component ids for comparison
        ComponentName cn = new ComponentName(
                context, com.example.assetprotection.core.GuardAccessibilityService.class);
        final String myId = cn.flattenToString();       // e.g. com.pkg.debug/com.pkg.core.GuardAccessibilityService
        final String myIdShort  = cn.flattenToShortString();  // e.g. com.pkg.debug/.core.GuardAccessibilityService

        // 1) Primary: query enabled services from AccessibilityManager
        AccessibilityManager am =
                (AccessibilityManager) context.getSystemService(Context.ACCESSIBILITY_SERVICE);
        if (am != null) {
            List<AccessibilityServiceInfo> enabled =
                    am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK);
            if (enabled != null) {
                for (AccessibilityServiceInfo info : enabled) {
                    String id = info.getId(); // flattened ComponentName
                    if (myId.equalsIgnoreCase(id) || myIdShort.equalsIgnoreCase(id)) {
                        return true;
                    }
                }
            }
        }

        // 2) Fallback: read the colon separated setting (covers some OEM issues)
        String setting = Settings.Secure.getString(
                context.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        );
        if (setting != null && !setting.isEmpty()) {
            for (String s : setting.split(":")) {
                if (myId.equalsIgnoreCase(s) || myIdShort.equalsIgnoreCase(s)) {
                    return true;
                }
            }
        }

        return false;
    }
}
