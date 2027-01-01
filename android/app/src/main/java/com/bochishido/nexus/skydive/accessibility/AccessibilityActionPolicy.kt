package com.bochishido.nexus.skydive.accessibility

import com.bochishido.nexus.skydive.security.UntrustedTextPolicy

/**
 * Snapshot-bound request for one semantic accessibility click.
 *
 * The LLM may propose these fields, but this object grants no authority. The
 * owning Activity must obtain a separate user approval and the service must
 * resolve the selector against the current foreground window immediately
 * before dispatch.
 */
data class AccessibilityClickTarget(
    val observationId: String,
    val packageName: String,
    val targetKey: String,
    val expectedLabel: String,
    val expectedClassName: String,
)

data class AccessibilityLiveTarget(
    val packageName: String,
    val targetKey: String,
    val label: String,
    val className: String,
    val bounds: ScreenBounds?,
    val isVisible: Boolean,
    val isEnabled: Boolean,
    val isClickable: Boolean,
    val isEditable: Boolean,
    val isPassword: Boolean,
    val isCheckable: Boolean = false,
    val isChecked: Boolean = false,
    val isLongClickable: Boolean = false,
)

/**
 * Pure validation for the first private-sideload action.
 *
 * This is deliberately navigation-only: ambiguous or high-impact labels are
 * rejected, and the live target must still match the captured semantic node
 * exactly. There is no coordinate or ancestor fallback.
 */
object AccessibilityActionPolicy {
    const val MAX_ACTION_OBSERVATION_AGE_MS = 30_000L

    private val packagePattern = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")
    private val targetPathPattern = Regex("0(?:\\.[0-9]{1,3}){0,10}")
    private val safeNavigationLabels = setOf(
        "settings", "home", "back", "profile", "account", "my account",
        "menu", "more", "more options", "search", "dashboard",
        "inbox", "messages", "chats", "contacts", "photos", "gallery",
        "files", "downloads", "library", "bookmarks", "history",
        "notifications", "privacy", "security", "display", "sound",
        "accessibility", "storage", "apps", "network", "internet",
        "network & internet", "connections", "bluetooth", "battery",
        "language", "appearance", "theme", "general", "system",
        "advanced", "date and time", "permissions", "camera",
        "microphone", "keyboard", "wi-fi", "wifi", "help", "about",
        "information", "details", "device settings", "app settings",
        "quick settings",
    )
    private val safeSettingsPrefixes = setOf(
        "privacy", "security", "display", "sound", "network",
        "accessibility", "system", "advanced", "apps",
        "notifications", "language", "bluetooth", "battery",
        "storage", "permissions",
    )

    private val dangerousLabelPattern = Regex(
        "\\b(pay|payment|purchase|buy|transfer|send|submit|delete|remove|uninstall|install|share|publish|post|upload|checkout|subscribe|accept|grant|allow|confirm|continue|next|finish|done|complete|proceed|agree|save|enable|disable|login|log in|sign in|sign up|logout|place order|book|order|apply|verify|unlock|reset|sign out|log out|call|dial|ok|okay|yes|no|start|launch|run|open|view|edit|update|change|manage|connect|disconnect|download|refresh|reload|retry|sync|scan|record|capture|import|export|backup|restore|reply|forward|approve)\\b",
        RegexOption.IGNORE_CASE,
    )

    fun validateRequest(target: AccessibilityClickTarget): String? {
        if (!packagePattern.matches(target.packageName)) return "TARGET_PACKAGE_INVALID"
        if (target.observationId.length !in 8..240 ||
            target.observationId.any(Char::isISOControl) ||
            !target.observationId.startsWith("${target.packageName}:")
        ) return "TARGET_OBSERVATION_ID_INVALID"
        if (!targetPathPattern.matches(target.targetKey)) return "TARGET_PATH_INVALID"

        val label = normalizeLabel(target.expectedLabel)
        if (label.length < 2 || label.length > ScreenObservationPolicy.MAX_LABEL_CHARACTERS ||
            label != target.expectedLabel
        ) return "TARGET_LABEL_INVALID"
        if (isDangerousLabel(label)) return "TARGET_LABEL_REQUIRES_SEPARATE_POLICY"
        if (!isAllowedNavigationLabel(label)) return "TARGET_LABEL_NOT_NAVIGATION"

        if (target.expectedClassName.isBlank() || target.expectedClassName.length > 80 ||
            target.expectedClassName.any(Char::isISOControl)
        ) return "TARGET_CLASS_INVALID"
        return null
    }

    fun validateSnapshotTarget(
        observation: ScreenObservation,
        target: AccessibilityClickTarget,
        nowElapsedRealtimeMs: Long,
    ): String? {
        validateRequest(target)?.let { return it }

        val age = nowElapsedRealtimeMs - observation.capturedAtElapsedRealtimeMs
        if (age !in 0..MAX_ACTION_OBSERVATION_AGE_MS) return "TARGET_OBSERVATION_STALE"
        if (observation.observationId != target.observationId ||
            observation.packageName != target.packageName
        ) return "TARGET_OBSERVATION_MISMATCH"

        val observed = observation.nodes.singleOrNull { it.targetKey == target.targetKey }
            ?: return "TARGET_NOT_IN_OBSERVATION"
        if (observed.label != target.expectedLabel ||
            observed.className != target.expectedClassName
        ) return "TARGET_OBSERVATION_IDENTITY_MISMATCH"

        val observedBounds = observed.bounds
        if (observed.isCheckable || observed.isChecked || observed.isLongClickable) {
            return "TARGET_CONTROL_NOT_NAVIGATION"
        }
        if (!observed.isClickable || observed.isSensitive || observedBounds == null ||
            observedBounds.right <= observedBounds.left ||
            observedBounds.bottom <= observedBounds.top
        ) return "TARGET_OBSERVATION_NOT_ACTIONABLE"
        if (isDangerousLabel(observed.label)) return "TARGET_LABEL_REQUIRES_SEPARATE_POLICY"
        return null
    }

    fun validateLiveTarget(
        observation: ScreenObservation,
        target: AccessibilityClickTarget,
        currentPackageName: String,
        currentWindowGeneration: Long,
        nowElapsedRealtimeMs: Long,
        live: AccessibilityLiveTarget,
        requireSameWindowGeneration: Boolean = true,
    ): String? {
        validateSnapshotTarget(observation, target, nowElapsedRealtimeMs)?.let { return it }

        if (currentPackageName != target.packageName ||
            live.packageName != target.packageName
        ) return "TARGET_FOREGROUND_APP_CHANGED"
        if (requireSameWindowGeneration &&
            currentWindowGeneration != observation.windowGeneration
        ) return "TARGET_WINDOW_CHANGED"

        val observed = observation.nodes.single { it.targetKey == target.targetKey }
        if (live.targetKey != target.targetKey ||
            live.label != target.expectedLabel ||
            live.className != target.expectedClassName ||
            live.bounds != observed.bounds
        ) return "TARGET_LIVE_IDENTITY_CHANGED"
        if (!live.isVisible) return "TARGET_NOT_VISIBLE"
        if (!live.isEnabled) return "TARGET_DISABLED"
        if (!live.isClickable) return "TARGET_NOT_CLICKABLE"
        if (live.isEditable || live.isPassword) return "TARGET_SENSITIVE"
        if (live.isCheckable || live.isChecked || live.isLongClickable) {
            return "TARGET_CONTROL_NOT_NAVIGATION"
        }
        if (isDangerousLabel(live.label)) return "TARGET_LABEL_REQUIRES_SEPARATE_POLICY"
        return null
    }

    fun isAllowedNavigationLabel(label: String): Boolean {
        val normalized = normalizeLabel(label).lowercase()
        if (normalized in safeNavigationLabels) return true
        val suffix = " settings"
        if (normalized.endsWith(suffix)) {
            return normalized.removeSuffix(suffix) in safeSettingsPrefixes
        }
        return false
    }

    fun isDangerousLabel(label: String): Boolean =
        dangerousLabelPattern.containsMatchIn(normalizeLabel(label))

    private fun normalizeLabel(value: String): String =
        UntrustedTextPolicy.stripBidiFormattingControls(value)
            .filter { !it.isISOControl() }
            .replace(Regex("\\s+"), " ")
            .trim()
}
