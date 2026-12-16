
package com.bochishido.nexusskydive;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.bochishido.nexusskydive.model.DeviceCapabilitySnapshot;
import com.bochishido.nexusskydive.service.DeviceCapabilityInspector;
import com.bochishido.nexusskydive.service.NexusAccessibilityService;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

public final class MainActivity extends Activity {
    private static final int BG = Color.rgb(8, 12, 20);
    private static final int PANEL = Color.rgb(18, 27, 42);
    private static final int TEXT = Color.rgb(239, 244, 252);
    private static final int MUTED = Color.rgb(161, 177, 198);
    private static final int BLUE = Color.rgb(154, 190, 255);
    private static final int GREEN = Color.rgb(120, 220, 198);
    private static final int AMBER = Color.rgb(255, 201, 128);

    private DeviceCapabilitySnapshot capability;
    private Bitmap screenshotPreview;
    private String screenshotMessage = "No screen capture has been requested in this session.";
    private boolean isCapturing;
    private String selectedTab = "Overview";
    private final ArrayList<String> events = new ArrayList<>();
    private LinearLayout content;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        capability = DeviceCapabilityInspector.inspect(this);
        record("Android application opened");
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    @Override
    protected void onDestroy() {
        if (screenshotPreview != null && !screenshotPreview.isRecycled()) {
            screenshotPreview.recycle();
        }
        screenshotPreview = null;
        super.onDestroy();
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void refreshStatus() {
        capability = DeviceCapabilityInspector.inspect(this);
        if (content != null) render();
    }

    private void record(String message) {
        String time = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());
        events.add(0, time + "  ·  " + message);
        while (events.size() > 40) events.remove(events.size() - 1);
    }

    private TextView label(String value, float size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        view.setIncludeFontPadding(false);
        return view;
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout row() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    private void space(LinearLayout parent, int heightDp) {
        View gap = new View(this);
        parent.addView(gap, new LinearLayout.LayoutParams(1, dp(heightDp)));
    }

    private void addText(LinearLayout parent, String value, float size, int color, boolean bold) {
        TextView view = label(value, size, color, bold);
        parent.addView(view, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private LinearLayout card() {
        LinearLayout card = column();
        card.setPadding(dp(17), dp(17), dp(17), dp(17));
        card.setBackgroundColor(PANEL);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(14);
        content.addView(card, params);
        return card;
    }

    private void eyebrow(LinearLayout parent, String value) {
        addText(parent, value.toUpperCase(Locale.ROOT), 10, BLUE, true);
        space(parent, 10);
    }

    private Button actionButton(String title, Runnable action, boolean primary) {
        Button button = new Button(this);
        button.setText(title);
        button.setTextSize(13);
        button.setAllCaps(false);
        button.setTextColor(primary ? Color.rgb(7, 19, 38) : TEXT);
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                primary ? BLUE : Color.rgb(42, 58, 79)));
        button.setOnClickListener(view -> action.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        params.topMargin = dp(8);
        content.addView(button, params);
        return button;
    }

    private void render() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);
        LinearLayout frame = column();
        frame.setPadding(dp(18), dp(20), dp(18), dp(20));
        scroll.addView(frame);
        setContentView(scroll);

        LinearLayout brand = row();
        LinearLayout mark = new LinearLayout(this);
        mark.setGravity(Gravity.CENTER);
        mark.setBackgroundColor(Color.rgb(28, 49, 80));
        TextView letter = label("N", 24, BLUE, true);
        mark.addView(letter);
        brand.addView(mark, new LinearLayout.LayoutParams(dp(46), dp(46)));
        LinearLayout identity = column();
        identity.setPadding(dp(12), 0, 0, 0);
        addText(identity, "N E X U S", 10, BLUE, true);
        space(identity, 3);
        addText(identity, "SKYDIVE", 22, TEXT, true);
        brand.addView(identity, new LinearLayout.LayoutParams(0, -2, 1));
        TextView release = label("ALPHA 13", 10, BLUE, true);
        release.setBackgroundColor(Color.rgb(27, 43, 67));
        release.setPadding(dp(11), dp(8), dp(11), dp(8));
        brand.addView(release);
        frame.addView(brand);
        space(frame, 22);

        LinearLayout nav = row();
        for (String tab : new String[]{"Overview", "Device", "Activity"}) {
            Button button = new Button(this);
            button.setText(tab);
            button.setAllCaps(false);
            button.setTextSize(12);
            button.setTextColor(selectedTab.equals(tab) ? BG : MUTED);
            button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    selectedTab.equals(tab) ? BLUE : PANEL));
            button.setOnClickListener(v -> {
                selectedTab = tab;
                render();
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(44), 1);
            params.setMargins(0, 0, dp(5), 0);
            nav.addView(button, params);
        }
        frame.addView(nav);
        space(frame, 20);

        content = frame;
        switch (selectedTab) {
            case "Device": renderDevice(); break;
            case "Activity": renderActivity(); break;
            default: renderOverview(); break;
        }

        space(frame, 10);
        addText(frame, "NEXUS SKYDIVE  ·  0.1.0-ALPHA.13  ·  ANDROID-FIRST",
                9, Color.rgb(97, 113, 138), true);
    }

    private void renderOverview() {
        addText(content, "ANDROID DEVICE RUNTIME", 10, BLUE, true);
        space(content, 8);
        addText(content, "Your phone is the runtime.", 26, TEXT, true);
        space(content, 7);
        addText(content,
                "A local-first Android foundation. This build has no remote Core pairing or task dispatch.",
                14, MUTED, false);
        space(content, 18);

        LinearLayout device = card();
        eyebrow(device, "Device access");
        addText(device, "Accessibility service", 17, TEXT, true);
        space(device, 6);
        addText(device, capability.serviceStatusLabel(), 13,
                capability.canCaptureScreenshot() ? GREEN : AMBER, true);
        actionButton("Open Accessibility Settings", this::openAccessibilitySettings, true);
        actionButton("Refresh device status", this::refreshStatus, false);

        LinearLayout core = card();
        eyebrow(core, "Remote Core");
        addText(core, "NOT PAIRED  ·  LOCAL ONLY", 15, AMBER, true);
        space(core, 8);
        addText(core,
                "Authentication, pairing, task approval and remote execution are not enabled in alpha.13. No tasks are represented as running.",
                13, MUTED, false);

        LinearLayout observation = card();
        eyebrow(observation, "Screen observation");
        addText(observation, "Read-only screenshot", 17, TEXT, true);
        space(observation, 8);
        addText(observation,
                "Uses Android AccessibilityService screenshot capture on API 30+. Secure or restricted windows may return no image.",
                13, MUTED, false);
        actionButton(isCapturing ? "Capturing…" : "Capture screen locally",
                this::captureScreenshot, true).setEnabled(
                capability.canCaptureScreenshot() && !isCapturing);
        space(observation, 9);
        addText(observation, screenshotMessage, 12, MUTED, false);
        if (screenshotPreview != null && !screenshotPreview.isRecycled()) {
            ImageView image = new ImageView(this);
            image.setImageBitmap(screenshotPreview);
            image.setAdjustViewBounds(true);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.topMargin = dp(12);
            observation.addView(image, params);
        }

        LinearLayout safety = card();
        eyebrow(safety, "Current safety boundary");
        safetyLine(safety, "Screen capture", "User initiated; Android opt-in");
        safetyLine(safety, "Window text access", "Disabled");
        safetyLine(safety, "Taps, typing and gestures", "Disabled");
        safetyLine(safety, "Network access", "Not requested");
        safetyLine(safety, "Screenshot storage", "Memory-only preview");
    }

    private void renderDevice() {
        addText(content, "DEVICE CONFIGURATION", 10, BLUE, true);
        space(content, 8);
        addText(content, "Android capabilities", 25, TEXT, true);
        space(content, 8);
        addText(content,
                Build.MANUFACTURER + " " + Build.MODEL,
                16, TEXT, true);
        addText(content,
                "Android " + Build.VERSION.RELEASE + " · API " + Build.VERSION.SDK_INT,
                13, MUTED, false);
        space(content, 14);

        LinearLayout status = card();
        eyebrow(status, "Live service state");
        safetyLine(status, "Service setting", String.valueOf(capability.isServiceEnabled()));
        safetyLine(status, "Service process", capability.isServiceConnected() ? "Connected" : "Not connected");
        safetyLine(status, "Screenshot API", capability.isScreenshotApiAvailable() ? "Available" : "Unavailable");
        safetyLine(status, "Capture gate", capability.canCaptureScreenshot() ? "Open" : "Closed");

        LinearLayout controls = card();
        eyebrow(controls, "Explicit opt-in");
        addText(controls,
                "Android requires you to enable this service manually. NEXUS Skydive cannot silently grant itself accessibility access.",
                13, MUTED, false);
        actionButton("Manage Accessibility Service", this::openAccessibilitySettings, true);
        actionButton("Refresh status", this::refreshStatus, false);
        actionButton("Test read-only capture", this::captureScreenshot, true)
                .setEnabled(capability.canCaptureScreenshot() && !isCapturing);

        LinearLayout unavailable = card();
        eyebrow(unavailable, "Not enabled in this build");
        safetyLine(unavailable, "Core pairing and authenticated RPC", "Not implemented");
        safetyLine(unavailable, "Task queue and approvals", "Not implemented");
        safetyLine(unavailable, "Touch, typing and app launching", "Disabled");
        safetyLine(unavailable, "Multimodal model inference", "Not implemented");
    }

    private void renderActivity() {
        addText(content, "LOCAL DIAGNOSTICS", 10, BLUE, true);
        space(content, 8);
        addText(content, "Activity log", 25, TEXT, true);
        space(content, 8);
        addText(content,
                "Sanitized session events only. Entries are held in memory and cleared when the app process ends.",
                13, MUTED, false);
        space(content, 14);
        LinearLayout log = card();
        if (events.isEmpty()) {
            addText(log, "No events recorded yet.", 13, MUTED, false);
        } else {
            for (String event : events) {
                addText(log, event, 12, TEXT, false);
                space(log, 10);
            }
        }
    }

    private void safetyLine(LinearLayout parent, String title, String value) {
        LinearLayout row = row();
        TextView left = label(title, 12, MUTED, false);
        row.addView(left, new LinearLayout.LayoutParams(0, -2, 1));
        TextView right = label(value, 12, TEXT, true);
        right.setGravity(Gravity.RIGHT);
        row.addView(right);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(7);
        parent.addView(row, params);
    }

    private void openAccessibilitySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            record("Opened Android Accessibility Settings");
        } catch (Exception error) {
            record("Could not open Accessibility Settings");
        }
    }

    private void captureScreenshot() {
        capability = DeviceCapabilityInspector.inspect(this);
        if (!capability.canCaptureScreenshot() || isCapturing) {
            screenshotMessage = capability.captureBlockReason();
            record("Screenshot request blocked by the local capability gate");
            render();
            return;
        }

        isCapturing = true;
        screenshotMessage = "Requesting a user-initiated screenshot from Android…";
        render();

        NexusAccessibilityService.captureScreenshot((bitmap, failure) -> {
            isCapturing = false;
            if (failure != null || bitmap == null) {
                screenshotMessage =
                        "Capture failed. Secure or restricted windows may block screenshots.";
                record("Android did not provide a screenshot");
            } else {
                if (screenshotPreview != null && !screenshotPreview.isRecycled()) {
                    screenshotPreview.recycle();
                }
                screenshotPreview = bitmap;
                screenshotMessage = "Captured " + bitmap.getWidth() + " × " + bitmap.getHeight()
                        + ". Preview remains in memory only.";
                record("Captured a bounded, read-only screen preview");
            }
            refreshStatus();
        });
    }
}
