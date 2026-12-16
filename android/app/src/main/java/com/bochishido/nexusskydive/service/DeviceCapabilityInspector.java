
package com.bochishido.nexusskydive.service;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.Context;
import android.os.Build;
import android.view.accessibility.AccessibilityManager;

import com.bochishido.nexusskydive.model.DeviceCapabilitySnapshot;

public final class DeviceCapabilityInspector {
    private DeviceCapabilityInspector() {}

    public static DeviceCapabilitySnapshot inspect(Context context) {
        AccessibilityManager manager =
                context.getSystemService(AccessibilityManager.class);
        String expectedPackage = context.getPackageName();
        String expectedService = NexusAccessibilityService.class.getName();
        boolean enabled = false;

        if (manager != null) {
            for (AccessibilityServiceInfo service :
                    manager.getEnabledAccessibilityServiceList(
                            AccessibilityServiceInfo.FEEDBACK_ALL_MASK)) {
                if (service.getResolveInfo() == null ||
                        service.getResolveInfo().serviceInfo == null) {
                    continue;
                }
                if (expectedPackage.equals(service.getResolveInfo().serviceInfo.packageName) &&
                        expectedService.equals(service.getResolveInfo().serviceInfo.name)) {
                    enabled = true;
                    break;
                }
            }
        }

        return new DeviceCapabilitySnapshot(
                Build.VERSION.SDK_INT,
                enabled,
                NexusAccessibilityService.isConnected()
        );
    }
}
