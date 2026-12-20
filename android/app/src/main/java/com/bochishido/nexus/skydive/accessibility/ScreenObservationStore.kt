package com.bochishido.nexus.skydive.accessibility

/** Opaque authorization token for one delayed, user-requested screen capture. */
internal data class ScreenObservationClaim(
    val requestId: Long,
    val packageName: String,
    val windowGeneration: Long,
    val claimedAtElapsedRealtimeMs: Long,
)

/** Process-memory-only handoff for one user-authorized external-window observation. */
object ScreenObservationStore {
    private data class PendingRequest(val requestId: Long, val expiresAtElapsedRealtimeMs: Long)
    private const val REQUEST_TTL_MS = 60_000L
    @Volatile private var pending: PendingRequest? = null
    @Volatile private var activeClaim: ScreenObservationClaim? = null
    @Volatile private var latestObservation: ScreenObservation? = null
    @Volatile private var currentStatus = "No screen observation requested."
    private var nextRequestId = 0L

    @Synchronized
    fun requestOneShot(nowElapsedRealtimeMs: Long): Boolean {
        expirePending(nowElapsedRealtimeMs)
        if (pending != null) return false
        nextRequestId = if (nextRequestId == Long.MAX_VALUE) 1L else nextRequestId + 1L
        pending = PendingRequest(nextRequestId, nowElapsedRealtimeMs + REQUEST_TTL_MS)
        // A new request revokes any older capture that has not published yet.
        activeClaim = null
        latestObservation = null
        currentStatus = "Ready for one external app. Switch apps within 60 seconds."
        return true
    }

    /** Atomically claims one eligible external window and returns its unique authorization token. */
    @Synchronized
    internal fun claimForExternalWindow(
        observedPackageName: String?,
        ownPackageName: String,
        nowElapsedRealtimeMs: Long,
        windowGeneration: Long = 0L,
    ): ScreenObservationClaim? {
        expirePending(nowElapsedRealtimeMs)
        val request = pending ?: return null
        val candidate = observedPackageName?.trim().orEmpty()
        if (candidate.isBlank() || candidate == ownPackageName || isSystemSurface(candidate)) return null
        val claim = ScreenObservationClaim(
            requestId = request.requestId,
            packageName = candidate,
            windowGeneration = windowGeneration,
            claimedAtElapsedRealtimeMs = nowElapsedRealtimeMs,
        )
        pending = null
        activeClaim = claim
        currentStatus = "One external window selected. Reading a bounded text snapshot..."
        return claim
    }

    @Synchronized
    internal fun isClaimActive(claim: ScreenObservationClaim, nowElapsedRealtimeMs: Long): Boolean {
        if (activeClaim != claim) return false
        if (claimAgeIsExpired(claim, nowElapsedRealtimeMs)) {
            activeClaim = null
            currentStatus = "The screen observation capture expired before it could be completed."
            return false
        }
        return true
    }

    /** Only the still-active claim for the same package/window may publish a snapshot. */
    @Synchronized
    internal fun publish(
        claim: ScreenObservationClaim,
        observation: ScreenObservation,
        nowElapsedRealtimeMs: Long,
    ): Boolean {
        if (activeClaim != claim) return false
        val observationAge = nowElapsedRealtimeMs - observation.capturedAtElapsedRealtimeMs
        if (claimAgeIsExpired(claim, nowElapsedRealtimeMs) ||
            observationAge !in 0..ScreenObservationPolicy.MAX_OBSERVATION_AGE_MS ||
            observation.packageName != claim.packageName ||
            observation.windowGeneration != claim.windowGeneration
        ) {
            activeClaim = null
            latestObservation = null
            currentStatus = "The selected app changed or the capture expired. No screen content was retained."
            return false
        }
        activeClaim = null
        latestObservation = observation
        currentStatus = if (observation.nodes.isEmpty()) {
            "The selected app exposed no readable visible text."
        } else {
            "Captured ${observation.nodes.size} visible elements from ${observation.packageName}. Kept in memory only."
        }
        return true
    }

    /** A claim-scoped failure cannot cancel or overwrite a newer request. */
    @Synchronized
    internal fun markFailure(reason: String, claim: ScreenObservationClaim? = null): Boolean {
        if (claim != null && activeClaim != claim) return false
        pending = null
        activeClaim = null
        latestObservation = null
        currentStatus = reason.take(240)
        return true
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
        activeClaim?.let { claim ->
            if (claimAgeIsExpired(claim, nowElapsedRealtimeMs)) {
                activeClaim = null
                currentStatus = "The screen observation capture expired before it could be completed."
            }
        }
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

    /** Clear also revokes a claimed capture whose delayed callback has not run yet. */
    @Synchronized
    fun clear() {
        pending = null
        activeClaim = null
        latestObservation = null
        currentStatus = "Screen observation cleared from memory."
    }

    @Synchronized
    internal fun resetForTests() {
        pending = null
        activeClaim = null
        latestObservation = null
        currentStatus = "No screen observation requested."
        nextRequestId = 0L
    }

    private fun expirePending(nowElapsedRealtimeMs: Long) {
        val request = pending ?: return
        if (nowElapsedRealtimeMs >= request.expiresAtElapsedRealtimeMs) {
            pending = null
            currentStatus = "Screen observation request expired without capturing another app."
        }
    }

    private fun claimAgeIsExpired(claim: ScreenObservationClaim, nowElapsedRealtimeMs: Long): Boolean {
        val age = nowElapsedRealtimeMs - claim.claimedAtElapsedRealtimeMs
        return age !in 0..ScreenObservationPolicy.MAX_OBSERVATION_AGE_MS
    }

    private fun isSystemSurface(packageName: String): Boolean {
        val normalized = packageName.lowercase()
        return normalized == "com.android.systemui" ||
            normalized.contains("launcher") || normalized.endsWith(".home")
    }
}
