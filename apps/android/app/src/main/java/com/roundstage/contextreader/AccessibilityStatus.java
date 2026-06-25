package com.roundstage.contextreader;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.ComponentName;
import android.content.Context;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.accessibility.AccessibilityManager;

import java.util.List;

final class AccessibilityStatus {
    private AccessibilityStatus() {
    }

    static boolean isServiceEnabled(Context context) {
        ComponentName expected = new ComponentName(context, RoundstageAccessibilityService.class);
        return isServiceEnabledByManager(context, expected) || isServiceEnabledBySettings(context, expected);
    }

    private static boolean isServiceEnabledByManager(Context context, ComponentName expected) {
        AccessibilityManager manager =
                (AccessibilityManager) context.getSystemService(Context.ACCESSIBILITY_SERVICE);
        if (manager == null) {
            return false;
        }

        List<AccessibilityServiceInfo> services =
                manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK);

        for (AccessibilityServiceInfo service : services) {
            if (service.getResolveInfo() == null || service.getResolveInfo().serviceInfo == null) {
                continue;
            }

            ComponentName actual = new ComponentName(
                    service.getResolveInfo().serviceInfo.packageName,
                    service.getResolveInfo().serviceInfo.name
            );

            if (expected.equals(actual)) {
                return true;
            }
        }

        return false;
    }

    private static boolean isServiceEnabledBySettings(Context context, ComponentName expected) {
        try {
            String enabledServices = Settings.Secure.getString(
                    context.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            );
            if (enabledServices == null || enabledServices.isEmpty()) {
                return false;
            }

            TextUtils.SimpleStringSplitter splitter = new TextUtils.SimpleStringSplitter(':');
            splitter.setString(enabledServices);
            while (splitter.hasNext()) {
                ComponentName actual = ComponentName.unflattenFromString(splitter.next());
                if (expected.equals(actual)) {
                    return true;
                }
            }
        } catch (SecurityException ignored) {
            return false;
        }

        return false;
    }
}
