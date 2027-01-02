package com.bochishido.nexus.skydive.accessibility

/** Opaque authorization token for one delayed, user-requested screen capture. */
internal data class ScreenObservationClaim(
    val requestId: Long,
    val packageName: String,
    val windowGeneration: Long,
    val claimedAtElapsedRealtimeMs: Long,
    val requestExpiresAtElapsedRealtimeMs: Long,
    val contentRevision: Long = 0L,
)

/** Process-memory-only handoff for one user-authorized external-window observation. */
object ScreenObservationStore {
    private data class PendingRequest(val requestId: Long, val expiresAtElapsedRealtimeMs: Long)
    private const val REQUEST_TTL_MS = 60_000L
    @Volatile private var pending: PendingRequest? = null
    @Volatile private var activeClaim: ScreenObservationClaim? = null
    @Volatile private var latestObservation: ScreenObservation? = null
    @Volatile private var modelEligibleObservation: ScreenObservation? = null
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
        modelEligibleObservation = null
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
        contentRevision: Long = 0L,
        excludedPackageNames: Set<String> = emptySet(),
    ): ScreenObservationClaim? {
        expirePending(nowElapsedRealtimeMs)
        val request = pending ?: return null
        val candidate = observedPackageName?.trim().orEmpty()
        if (candidate.isBlank() || candidate == ownPackageName ||
            candidate in excludedPackageNames || isSystemSurface(candidate)
        ) return null
        val claim = ScreenObservationClaim(
            requestId = request.requestId,
            packageName = candidate,
            windowGeneration = windowGeneration,
            claimedAtElapsedRealtimeMs = nowElapsedRealtimeMs,
            requestExpiresAtElapsedRealtimeMs = request.expiresAtElapsedRealtimeMs,
            contentRevision = contentRevision,
        )
        pending = null
        activeClaim = claim
        currentStatus = "One external window selected. Reading a bounded text snapshot..."
        return claim
    }

    /**
     * Returns an in-flight one-shot request to pending state when an excluded window
     * (such as the selected IME) interrupts its debounce. The original expiry is kept.
     * A revoked or replaced claim cannot resurrect an older request.
     */
    @Synchronized
    internal fun releaseClaimForExcludedWindow(
        claim: ScreenObservationClaim,
        nowElapsedRealtimeMs: Long,
    ): Boolean {
        if (activeClaim != claim || pending != null) return false
        if (nowElapsedRealtimeMs < claim.claimedAtElapsedRealtimeMs) {
            activeClaim = null
            currentStatus = "The screen observation clock regressed. Capture again."
            return false
        }
        activeClaim = null
        if (nowElapsedRealtimeMs >= claim.requestExpiresAtElapsedRealtimeMs) {
            currentStatus = "Screen observation request expired without capturing an eligible app."
            return false
        }
        pending = PendingRequest(claim.requestId, claim.requestExpiresAtElapsedRealtimeMs)
        currentStatus =
            "The selected input method was ignored. Return to an external app within the original request window."
        return true
    }

    /** Refreshes a still-pending debounce claim after same-window content changes. */
    @Synchronized
    internal fun refreshPendingClaim(
        claim: ScreenObservationClaim,
        contentRevision: Long,
        nowElapsedRealtimeMs: Long,
    ): ScreenObservationClaim? {
        if (activeClaim != claim) return null
        if (claimAgeIsExpired(claim, nowElapsedRealtimeMs)) {
            activeClaim = null
            currentStatus = "The screen observation capture expired before it could be completed."
            return null
        }
        val refreshed = claim.copy(contentRevision = contentRevision)
        activeClaim = refreshed
        currentStatus = "The selected screen is updating. Waiting for it to settle before capture..."
        return refreshed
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
            observation.windowGeneration != claim.windowGeneration ||
            observation.contentRevision != claim.contentRevision
        ) {
            activeClaim = null
            latestObservation = null
            modelEligibleObservation = null
            currentStatus = "The selected app changed or the capture expired. No screen content was retained."
            return false
        }
        activeClaim = null
        latestObservation = observation
        modelEligibleObservation = observation.takeIf {
            ScreenObservationPolicy.isFresh(
                it,
                nowElapsedRealtimeMs,
                expectedPackageName = claim.packageName,
                expectedWindowGeneration = claim.windowGeneration,
            ) && it.contentRevision == claim.contentRevision
        }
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
        modelEligibleObservation = null
        currentStatus = reason.take(240)
        return true
    }

    /**
     * Returns an observation only while its five-second model-context freshness
     * window is valid. Display history is deliberately handled by [latest].
     */
    @Synchronized
    fun latestForModel(nowElapsedRealtimeMs: Long): ScreenObservation? {
        val value = modelEligibleObservation ?: return null
        if (!ScreenObservationPolicy.isFresh(
                value,
                nowElapsedRealtimeMs,
                expectedPackageName = value.packageName,
                expectedWindowGeneration = value.windowGeneration,
            )
        ) {
            modelEligibleObservation = null
            if (latestObservation?.observationId == value.observationId) {
                currentStatus =
                    "The observation is retained for display only. Its five-second AI context window expired; capture again."
            }
            return null
        }
        return value
    }

    /** Invalidates a matching in-flight claim/model context but retains display history. */
    @Synchronized
    fun invalidateForContentChange(packageName: String, windowGeneration: Long): Boolean {
        val claimMatches = activeClaim?.let {
            it.packageName == packageName && it.windowGeneration == windowGeneration
        } == true
        val modelMatches = modelEligibleObservation?.let {
            it.packageName == packageName && it.windowGeneration == windowGeneration
        } == true
        val displayMatches = latestObservation?.let {
            it.packageName == packageName && it.windowGeneration == windowGeneration
        } == true
        if (claimMatches) activeClaim = null
        if (modelMatches) modelEligibleObservation = null
        if (claimMatches || modelMatches || displayMatches) {
            currentStatus =
                "Screen content changed. The previous snapshot remains for display only; capture again before model analysis."
            return true
        }
        return false
    }

    /** Window changes revoke active claims and model context, but keep the old snapshot for display. */
    @Synchronized
    fun invalidateForWindowChange(): Boolean {
        val hadClaim = activeClaim != null
        val hadModelContext = modelEligibleObservation != null
        val hadDisplaySnapshot = latestObservation != null
        activeClaim = null
        modelEligibleObservation = null
        if (hadClaim || hadModelContext || hadDisplaySnapshot) {
            currentStatus =
                "The active window changed. The previous snapshot is display-only; capture again before model analysis."
            return true
        }
        return false
    }

    @Synchronized
    fun latest(nowElapsedRealtimeMs: Long): ScreenObservation? {
        val value = latestObservation ?: return null
        val age = nowElapsedRealtimeMs - value.capturedAtElapsedRealtimeMs
        if (age !in 0..ScreenObservationPolicy.MAX_DISPLAY_AGE_MS) {
            latestObservation = null
            modelEligibleObservation = null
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
        val eligible = modelEligibleObservation
        if (eligible != null && !ScreenObservationPolicy.isFresh(
                eligible,
                nowElapsedRealtimeMs,
                expectedPackageName = eligible.packageName,
                expectedWindowGeneration = eligible.windowGeneration,
            )
        ) {
            modelEligibleObservation = null
            if (latestObservation?.observationId == eligible.observationId) {
                currentStatus =
                    "The observation is retained for display only. Its five-second AI context window expired; capture again."
            }
        }
        val value = latestObservation
        if (value != null) {
            val age = nowElapsedRealtimeMs - value.capturedAtElapsedRealtimeMs
            if (age !in 0..ScreenObservationPolicy.MAX_DISPLAY_AGE_MS) {
                latestObservation = null
                modelEligibleObservation = null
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
        modelEligibleObservation = null
        currentStatus = "Screen observation cleared from memory."
    }

    @Synchronized
    internal fun resetForTests() {
        pending = null
        activeClaim = null
        latestObservation = null
        modelEligibleObservation = null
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
