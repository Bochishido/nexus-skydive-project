package com.bochishido.nexus.skydive.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RuntimePerformanceSummaryTest {
    @Test
    fun modelStartupReportsHashEngineMemoryAndPssSeparately() {
        val result = RuntimePerformanceSummary.modelStartup(
            integrityVerificationMs = 1_250L,
            engineInitializationMs = 12_500L,
            availableMemoryBeforeBytes = 3L * 1_073_741_824L,
            availableMemoryAfterBytes = 2L * 1_073_741_824L,
            processPssKilobytes = 1_572_864L,
        )

        assertTrue(result.contains("SHA-256 1.25 s"))
        assertTrue(result.contains("engine 12.50 s"))
        assertTrue(result.contains("available RAM 3.00 → 2.00 GiB"))
        assertTrue(result.contains("app PSS after init 1536.0 MiB"))
    }

    @Test
    fun modelStartupOmitsUnavailableMemoryAndPssMeasurements() {
        val result = RuntimePerformanceSummary.modelStartup(
            integrityVerificationMs = 0L,
            engineInitializationMs = -1L,
            availableMemoryBeforeBytes = -1L,
            availableMemoryAfterBytes = null,
            processPssKilobytes = null,
        )

        assertTrue(result.contains("SHA-256 0.00 s"))
        assertTrue(result.contains("engine not measured"))
        assertTrue(!result.contains("available RAM"))
        assertTrue(!result.contains("app PSS"))
    }

    @Test
    fun inferenceReportsFirstTokenAndTotalDuration() {
        assertEquals(
            "first token 0.42 s · total 2.75 s",
            RuntimePerformanceSummary.inference(2_750L, 420L),
        )
    }

    @Test
    fun inferenceDoesNotInventFirstTokenWhenNoTextArrived() {
        assertEquals(
            "first token not observed · total 1.00 s",
            RuntimePerformanceSummary.inference(1_000L, null),
        )
    }
}
