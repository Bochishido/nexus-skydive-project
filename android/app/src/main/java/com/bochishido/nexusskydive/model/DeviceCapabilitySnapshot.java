
package com.bochishido.nexusskydive.model;

public final class DeviceCapabilitySnapshot {
    private final int androidApi;
    private final boolean serviceEnabled;
    private final boolean serviceConnected;

    public DeviceCapabilitySnapshot(int androidApi, boolean serviceEnabled, boolean serviceConnected) {
        this.androidApi = androidApi;
        this.serviceEnabled = serviceEnabled;
        this.serviceConnected = serviceConnected;
    }

    public int getAndroidApi() {
        return androidApi;
    }

    public boolean isServiceEnabled() {
        return serviceEnabled;
    }

    public boolean isServiceConnected() {
        return serviceConnected;
    }

    public boolean isScreenshotApiAvailable() {
        return androidApi >= 30;
    }

    public boolean canCaptureScreenshot() {
        return isScreenshotApiAvailable() && serviceEnabled && serviceConnected;
    }

    public String captureBlockReason() {
        if (!isScreenshotApiAvailable()) {
            return "Read-only screenshot capture requires Android 11 (API 30) or newer.";
        }
        if (!serviceEnabled) {
            return "Enable the NEXUS Skydive accessibility service in Android Settings first.";
        }
        if (!serviceConnected) {
            return "The service is enabled but not connected yet. Return here and refresh its status.";
        }
        return "Screenshot capture is ready.";
    }

    public String serviceStatusLabel() {
        if (!serviceEnabled) return "Disabled";
        if (!serviceConnected) return "Enabled · waiting for service";
        return "Connected";
    }
}
