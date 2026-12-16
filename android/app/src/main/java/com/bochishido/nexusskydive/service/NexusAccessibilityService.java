
package com.bochishido.nexusskydive.service;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityService.ScreenshotResult;
import android.accessibilityservice.AccessibilityService.TakeScreenshotCallback;
import android.graphics.Bitmap;
import android.hardware.HardwareBuffer;
import android.os.Build;
import android.view.Display;
import android.view.accessibility.AccessibilityEvent;

import java.util.function.BiConsumer;

public final class NexusAccessibilityService extends AccessibilityService {
    private static volatile NexusAccessibilityService activeService;

    public static boolean isConnected() {
        return activeService != null;
    }

    public static void captureScreenshot(BiConsumer<Bitmap, Throwable> callback) {
        NexusAccessibilityService service = activeService;
        if (service == null) {
            callback.accept(null, new IllegalStateException("Accessibility service is not connected."));
            return;
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            callback.accept(null, new IllegalStateException("Screenshot capture requires Android 11 or newer."));
            return;
        }
        service.captureCurrentDisplay(callback);
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        activeService = this;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Intentionally do not read event text, node trees, package names, or input values.
    }

    @Override
    public void onInterrupt() {
        // This checkpoint has no queued or in-flight device actions.
    }

    @Override
    public boolean onUnbind(android.content.Intent intent) {
        if (activeService == this) activeService = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        if (activeService == this) activeService = null;
        super.onDestroy();
    }

    @SuppressWarnings("NewApi")
    private void captureCurrentDisplay(BiConsumer<Bitmap, Throwable> callback) {
        try {
            takeScreenshot(
                    Display.DEFAULT_DISPLAY,
                    getMainExecutor(),
                    new TakeScreenshotCallback() {
                        @Override
                        public void onSuccess(ScreenshotResult screenshot) {
                            HardwareBuffer hardwareBuffer = screenshot.getHardwareBuffer();
                            Bitmap preview = null;
                            Throwable failure = null;
                            try {
                                Bitmap hardwareBitmap = Bitmap.wrapHardwareBuffer(
                                        hardwareBuffer,
                                        screenshot.getColorSpace()
                                );
                                if (hardwareBitmap == null) {
                                    throw new IllegalStateException("Android returned no screenshot bitmap.");
                                }

                                Bitmap softwareBitmap =
                                        hardwareBitmap.copy(Bitmap.Config.ARGB_8888, false);
                                hardwareBitmap.recycle();
                                if (softwareBitmap == null) {
                                    throw new IllegalStateException("Could not create a screenshot preview.");
                                }

                                int longestEdge = Math.max(
                                        softwareBitmap.getWidth(),
                                        softwareBitmap.getHeight()
                                );
                                float scale = Math.min(1.0f, 640.0f / longestEdge);
                                int width = Math.max(1, Math.round(softwareBitmap.getWidth() * scale));
                                int height = Math.max(1, Math.round(softwareBitmap.getHeight() * scale));

                                if (scale < 1.0f) {
                                    preview = Bitmap.createScaledBitmap(softwareBitmap, width, height, true);
                                    softwareBitmap.recycle();
                                } else {
                                    preview = softwareBitmap;
                                }
                            } catch (Throwable error) {
                                failure = error;
                            } finally {
                                hardwareBuffer.close();
                            }
                            callback.accept(preview, failure);
                        }

                        @Override
                        public void onFailure(int errorCode) {
                            callback.accept(
                                    null,
                                    new IllegalStateException(
                                            "Android screenshot capture was denied (code " + errorCode + ")."
                                    )
                            );
                        }
                    }
            );
        } catch (Throwable failure) {
            callback.accept(null, failure);
        }
    }
}
