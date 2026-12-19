package com.bochishido.nexus.skydive.model

import java.util.Locale

/**
 * Human-readable, device-measured LiteRT-LM timing and memory diagnostics.
 *
 * Values are snapshots/elapsed durations, not performance guarantees. PSS is
 * the app's proportional set size after initialization, not peak process RAM.
 */
object RuntimePerformanceSummary {
    fun modelStartup(
        integrityVerificationMs: Long,
        engineInitializationMs: Long,
        availableMemoryBeforeBytes: Long?,
        availableMemoryAfterBytes: Long?,
        processPssKilobytes: Long?,
    ): String {
        val parts = mutableListOf(
            "SHA-256 ${formatDuration(integrityVerificationMs)}",
            "engine ${formatDuration(engineInitializationMs)}",
        )
        val before = availableMemoryBeforeBytes?.takeIf { it >= 0L }
        val after = availableMemoryAfterBytes?.takeIf { it >= 0L }
        if (before != null && after != null) {
            parts += "available RAM ${formatGib(before)} → ${formatGib(after)} GiB"
        }
        processPssKilobytes?.takeIf { it >= 0L }?.let {
            parts += "app PSS after init ${formatMegabytes(it)} MiB"
        }
        return "Startup measurements · " + parts.joinToString(" · ")
    }

    fun inference(totalDurationMs: Long, firstTokenDurationMs: Long?): String {
        val firstToken = firstTokenDurationMs
            ?.takeIf { it >= 0L }
            ?.let { formatDuration(it) }
            ?: "not observed"
        return "first token $firstToken · total ${formatDuration(totalDurationMs)}"
    }

    private fun formatDuration(milliseconds: Long): String =
        if (milliseconds < 0L) {
            "not measured"
        } else {
            String.format(Locale.US, "%.2f s", milliseconds / 1_000.0)
        }

    private fun formatGib(bytes: Long): String =
        String.format(Locale.US, "%.2f", bytes / GIBIBYTE)

    private fun formatMegabytes(kilobytes: Long): String =
        String.format(Locale.US, "%.1f", kilobytes / 1_024.0)

    private const val GIBIBYTE = 1_073_741_824.0
}
