
package com.bochishido.nexusskydive.model;

import org.junit.Assert;
import org.junit.Test;

public final class DeviceCapabilitySnapshotTest {
    @Test
    public void screenshotRequiresAndroidApi30() {
        DeviceCapabilitySnapshot state = new DeviceCapabilitySnapshot(29, true, true);
        Assert.assertFalse(state.isScreenshotApiAvailable());
        Assert.assertFalse(state.canCaptureScreenshot());
    }

    @Test
    public void screenshotRequiresExplicitlyEnabledService() {
        DeviceCapabilitySnapshot state = new DeviceCapabilitySnapshot(35, false, true);
        Assert.assertFalse(state.canCaptureScreenshot());
        Assert.assertTrue(state.captureBlockReason().contains("Enable"));
    }

    @Test
    public void screenshotRequiresLiveServiceConnection() {
        DeviceCapabilitySnapshot state = new DeviceCapabilitySnapshot(35, true, false);
        Assert.assertFalse(state.canCaptureScreenshot());
        Assert.assertTrue(state.captureBlockReason().contains("not connected"));
    }

    @Test
    public void screenshotIsAllowedOnlyWhenAllGatesAreSatisfied() {
        DeviceCapabilitySnapshot state = new DeviceCapabilitySnapshot(35, true, true);
        Assert.assertTrue(state.isScreenshotApiAvailable());
        Assert.assertTrue(state.canCaptureScreenshot());
        Assert.assertTrue(state.captureBlockReason().contains("ready"));
    }
}
