package com.bochishido.nexus.skydive.accessibility

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AccessibilityActionPolicyTest {
    private val target = AccessibilityClickTarget(
        observationId = "com.example.app:4:10000",
        packageName = "com.example.app",
        targetKey = "0.1.2",
        expectedLabel = "Settings",
        expectedClassName = "android.widget.Button",
    )

    private fun observation(
        capturedAt: Long = 10_000L,
        generation: Long = 4L,
        label: String = "Settings",
        className: String = "android.widget.Button",
        clickable: Boolean = true,
        sensitive: Boolean = false,
        bounds: ScreenBounds? = ScreenBounds(10, 20, 210, 80),
        checkable: Boolean = false,
        checked: Boolean = false,
        longClickable: Boolean = false,
    ) = ScreenObservation(
        observationId = "com.example.app:4:10000",
        packageName = "com.example.app",
        capturedAtElapsedRealtimeMs = capturedAt,
        windowGeneration = generation,
        nodes = listOf(
            ScreenNodeObservation(
                targetKey = "0.1.2",
                label = label,
                className = className,
                depth = 2,
                bounds = bounds,
                isClickable = clickable,
                isFocusable = true,
                isScrollable = false,
                isSensitive = sensitive,
                isCheckable = checkable,
                isChecked = checked,
                isLongClickable = longClickable,
            ),
        ),
        truncated = false,
    )

    private fun live(
        label: String = "Settings",
        className: String = "android.widget.Button",
        bounds: ScreenBounds? = ScreenBounds(10, 20, 210, 80),
        visible: Boolean = true,
        enabled: Boolean = true,
        clickable: Boolean = true,
        editable: Boolean = false,
        password: Boolean = false,
        checkable: Boolean = false,
        checked: Boolean = false,
        longClickable: Boolean = false,
    ) = AccessibilityLiveTarget(
        packageName = "com.example.app",
        targetKey = "0.1.2",
        label = label,
        className = className,
        bounds = bounds,
        isVisible = visible,
        isEnabled = enabled,
        isClickable = clickable,
        isEditable = editable,
        isPassword = password,
        isCheckable = checkable,
        isChecked = checked,
        isLongClickable = longClickable,
    )

    @Test
    fun acceptsExactFreshVisibleEnabledSemanticTarget() {
        assertNull(
            AccessibilityActionPolicy.validateLiveTarget(
                observation(), target, "com.example.app", 4L, 10_500L, live(),
            ),
        )
    }

    @Test
    fun rejectsExpiredObservationAndChangedWindowGeneration() {
        assertEquals(
            "TARGET_OBSERVATION_STALE",
            AccessibilityActionPolicy.validateLiveTarget(
                observation(capturedAt = 1_000L), target, "com.example.app", 4L, 40_000L, live(),
            ),
        )
        assertEquals(
            "TARGET_WINDOW_CHANGED",
            AccessibilityActionPolicy.validateLiveTarget(
                observation(), target, "com.example.app", 5L, 10_500L, live(),
            ),
        )
    }

    @Test
    fun rejectsPackageSelectorLabelClassAndBoundsChanges() {
        assertEquals("TARGET_FOREGROUND_APP_CHANGED", AccessibilityActionPolicy.validateLiveTarget(
            observation(), target, "com.other.app", 4L, 10_500L,
            live(),
        ))
        assertEquals("TARGET_OBSERVATION_IDENTITY_MISMATCH", AccessibilityActionPolicy.validateLiveTarget(
            observation(), target.copy(expectedLabel = "Profile"), "com.example.app", 4L, 10_500L,
            live(),
        ))
        assertEquals("TARGET_LIVE_IDENTITY_CHANGED", AccessibilityActionPolicy.validateLiveTarget(
            observation(), target, "com.example.app", 4L, 10_500L,
            live(bounds = ScreenBounds(11, 20, 211, 80)),
        ))
        assertEquals("TARGET_LIVE_IDENTITY_CHANGED", AccessibilityActionPolicy.validateLiveTarget(
            observation(), target, "com.example.app", 4L, 10_500L,
            live(className = "android.widget.TextView"),
        ))
    }

    @Test
    fun rejectsCheckableCheckedAndLongClickableControls() {
        assertEquals("TARGET_CONTROL_NOT_NAVIGATION", AccessibilityActionPolicy.validateLiveTarget(
            observation(checkable = true), target, "com.example.app", 4L, 10_500L,
            live(checkable = true),
        ))
        assertEquals("TARGET_CONTROL_NOT_NAVIGATION", AccessibilityActionPolicy.validateLiveTarget(
            observation(), target, "com.example.app", 4L, 10_500L,
            live(checkable = true),
        ))
        assertEquals("TARGET_CONTROL_NOT_NAVIGATION", AccessibilityActionPolicy.validateLiveTarget(
            observation(), target, "com.example.app", 4L, 10_500L,
            live(checked = true),
        ))
        assertEquals("TARGET_CONTROL_NOT_NAVIGATION", AccessibilityActionPolicy.validateLiveTarget(
            observation(), target, "com.example.app", 4L, 10_500L,
            live(longClickable = true),
        ))
    }

    @Test
    fun rejectsTruncatedObservationBeforeQueueOrDispatch() {
        val complete = observation()
        val incomplete = complete.copy(truncated = true)
        assertEquals(
            "TARGET_OBSERVATION_INCOMPLETE",
            AccessibilityActionPolicy.validateSnapshotTarget(incomplete, target, 10_500L),
        )
    }

    @Test
    fun rejectsMissingOrEmptyObservedBounds() {
        assertEquals("TARGET_OBSERVATION_NOT_ACTIONABLE", AccessibilityActionPolicy.validateLiveTarget(
            observation(bounds = null), target, "com.example.app", 4L, 10_500L, live(),
        ))
        assertEquals("TARGET_OBSERVATION_NOT_ACTIONABLE", AccessibilityActionPolicy.validateLiveTarget(
            observation(bounds = ScreenBounds(10, 20, 10, 80)), target, "com.example.app", 4L, 10_500L, live(),
        ))
    }

    @Test
    fun rejectsHiddenDisabledNonClickableEditableAndPasswordTargets() {
        assertEquals("TARGET_NOT_VISIBLE", AccessibilityActionPolicy.validateLiveTarget(
            observation(), target, "com.example.app", 4L, 10_500L, live(visible = false),
        ))
        assertEquals("TARGET_DISABLED", AccessibilityActionPolicy.validateLiveTarget(
            observation(), target, "com.example.app", 4L, 10_500L, live(enabled = false),
        ))
        assertEquals("TARGET_NOT_CLICKABLE", AccessibilityActionPolicy.validateLiveTarget(
            observation(), target, "com.example.app", 4L, 10_500L, live(clickable = false),
        ))
        assertEquals("TARGET_SENSITIVE", AccessibilityActionPolicy.validateLiveTarget(
            observation(), target, "com.example.app", 4L, 10_500L, live(editable = true),
        ))
        assertEquals("TARGET_SENSITIVE", AccessibilityActionPolicy.validateLiveTarget(
            observation(), target, "com.example.app", 4L, 10_500L, live(password = true),
        ))
    }

    @Test
    fun acceptsOnlyExplicitNavigationLabels() {
        listOf("Settings", "Profile", "More options", "Network & internet", "Privacy settings")
            .forEach { label ->
                assertNull(AccessibilityActionPolicy.validateRequest(target.copy(expectedLabel = label)))
            }
        listOf("Create account", "Edit profile", "New message", "Launch app", "View report")
            .forEach { label ->
                assertNotNull(
                    "Unsafe or non-navigation label must be rejected: $label",
                    AccessibilityActionPolicy.validateRequest(target.copy(expectedLabel = label)),
                )
            }
    }

    @Test
    fun rejectsHardwareToggleLabelsEvenWhenNotMarkedCheckable() {
        listOf("Bluetooth", "Wi-Fi", "Camera", "Microphone", "Airplane mode")
            .forEach { label ->
                assertEquals(
                    "TARGET_LABEL_NOT_NAVIGATION",
                    AccessibilityActionPolicy.validateRequest(target.copy(expectedLabel = label)),
                )
            }
    }

    @Test
    fun rejectsGenericConfirmationAndProcessLabels() {
        listOf("OK", "Yes", "Open", "Start", "Run", "Download", "Retry", "Reply").forEach { label ->
            assertEquals(
                "TARGET_LABEL_REQUIRES_SEPARATE_POLICY",
                AccessibilityActionPolicy.validateRequest(target.copy(expectedLabel = label)),
            )
        }
        assertEquals(
            "TARGET_LABEL_INVALID",
            AccessibilityActionPolicy.validateRequest(target.copy(expectedLabel = "1")),
        )
    }

    @Test
    fun refusesHighImpactLabelsAndMalformedPathsBeforeDispatch() {
        assertEquals(
            "TARGET_LABEL_REQUIRES_SEPARATE_POLICY",
            AccessibilityActionPolicy.validateRequest(target.copy(expectedLabel = "Delete account")),
        )
        assertEquals(
            "TARGET_PATH_INVALID",
            AccessibilityActionPolicy.validateRequest(target.copy(targetKey = "0.-1")),
        )
        assertEquals(
            "TARGET_OBSERVATION_ID_INVALID",
            AccessibilityActionPolicy.validateRequest(target.copy(observationId = "other:4:10000")),
        )
    }
}
