package com.bochishido.nexus.skydive.accessibility

/** Process-memory-only handoff for one user-authorized external-window observation. */
object ScreenObservationStore {
    private data class PendingRequest(val expiresAtElapsedRealtimeMs: Long)
    private const val REQUEST_TTL_MS = 60_000L
    @Volatile private var pending: PendingRequest? = null
    @Volatile private var latestObservation: ScreenObservation? = null
    @Volatile private var currentStatus = "No screen observation requested."

    @Synchronized
    fun requestOneShot(nowElapsedRealtimeMs: Long): Boolean {
        expirePending(nowElapsedRealtimeMs)
        if (pending != null) return false
        pending = PendingRequest(nowElapsedRealtimeMs + REQUEST_TTL_MS)
        latestObservation = null
        currentStatus = "Ready for one external app. Switch apps within 60 seconds."
        return true
    }

    /** Atomically claims one eligible external window; system UI and launchers are ignored. */
    @Synchronized
    fun claimForExternalWindow(
        observedPackageName: String?,
        ownPackageName: String,
        nowElapsedRealtimeMs: Long,
    ): Boolean {
        expirePending(nowElapsedRealtimeMs)
        if (pending == null) return false
        val candidate = observedPackageName?.trim().orEmpty()
        if (candidate.isBlank() || candidate == ownPackageName || isSystemSurface(candidate)) return false
        pending = null
        currentStatus = "One external window selected. Reading a bounded text snapshot..."
        return true
    }

    @Synchronized
    fun publish(observation: ScreenObservation) {
        pending = null
        latestObservation = observation
        currentStatus = if (observation.nodes.isEmpty()) {
            "The selected app exposed no readable visible text."
        } else {
            "Captured ${observation.nodes.size} visible elements from ${observation.packageName}. Kept in memory only."
        }
    }

    @Synchronized
    fun markFailure(reason: String) {
        pending = null
        latestObservation = null
        currentStatus = reason.take(240)
    }

    @Synchronized
    fun latest(nowElapsedRealtimeMs: Long): ScreenObservation? {
        val value = latestObservation ?: return null
        val age = nowElapsedRealtimeMs - value.capturedAtElapsedRealtimeMs
        if (age !in 0..ScreenObservationPolicy.MAX_DISPLAY_AGE_MS) {
            latestObservation = null
            currentStatus = "The in-memory screen observation expired. Capture again when needed."
            return null
        }
        return value
    }

    @Synchronized
    fun status(nowElapsedRealtimeMs: Long): String {
        expirePending(nowElapsedRealtimeMs)
        val value = latestObservation
        if (value != null) {
            val age = nowElapsedRealtimeMs - value.capturedAtElapsedRealtimeMs
            if (age !in 0..ScreenObservationPolicy.MAX_DISPLAY_AGE_MS) {
                latestObservation = null
                currentStatus = "The in-memory screen observation expired. Capture again when needed."
            }
        }
        return currentStatus
    }

    @Synchronized fun clear() {
        pending = null
        latestObservation = null
        currentStatus = "Screen observation cleared from memory."
    }

    @Synchronized internal fun resetForTests() {
        pending = null
        latestObservation = null
        currentStatus = "No screen observation requested."
    }

    private fun expirePending(nowElapsedRealtimeMs: Long) {
        val request = pending ?: return
        if (nowElapsedRealtimeMs >= request.expiresAtElapsedRealtimeMs) {
            pending = null
            currentStatus = "Screen observation request expired without capturing another app."
        }
    }

    private fun isSystemSurface(packageName: String): Boolean {
        val normalized = packageName.lowercase()
        return normalized == "com.android.systemui" ||
            normalized.contains("launcher") || normalized.endsWith(".home")
    }
}
