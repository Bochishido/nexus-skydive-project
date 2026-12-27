package com.bochishido.nexus.skydive.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceSelfTestInferencePolicyTest {
    @Test
    fun userCancellationIsNotReportedAsABug() {
        val check = DeviceSelfTestInferencePolicy.createCheck(
            attempted = true,
            passed = false,
            running = false,
            cancelled = true,
            durationMs = 1_200L,
            failureCode = "LOCAL_INFERENCE_FAILED",
        )

        assertEquals(DeviceSelfTestStatus.NOT_RUN, check.status)
        assertNull(check.failureCode)
        assertTrue(check.summary.contains("cancelled by the user"))
    }

    @Test
    fun activeInferenceIsNotReportedAsACompletedFailure() {
        val check = DeviceSelfTestInferencePolicy.createCheck(
            attempted = true,
            passed = false,
            running = true,
            cancelled = false,
            durationMs = null,
            failureCode = null,
        )

        assertEquals(DeviceSelfTestStatus.NOT_RUN, check.status)
        assertNull(check.failureCode)
    }

    @Test
    fun successfulInferenceIsReportedAsPassWithoutFailureCode() {
        val check = DeviceSelfTestInferencePolicy.createCheck(
            attempted = true,
            passed = true,
            running = false,
            cancelled = false,
            durationMs = 2_000L,
            failureCode = null,
        )

        assertEquals(DeviceSelfTestStatus.PASS, check.status)
        assertNull(check.failureCode)
    }

    @Test
    fun failedInferencePreservesOnlyAStableFailureCode() {
        val check = DeviceSelfTestInferencePolicy.createCheck(
            attempted = true,
            passed = false,
            running = false,
            cancelled = false,
            durationMs = 4_200L,
            failureCode = "LOCAL_INFERENCE_OUT_OF_MEMORY",
        )

        assertEquals(DeviceSelfTestStatus.FAIL, check.status)
        assertEquals("LOCAL_INFERENCE_OUT_OF_MEMORY", check.failureCode)
    }

    @Test
    fun malformedFailureDetailsAreReplacedWithGenericCode() {
        val check = DeviceSelfTestInferencePolicy.createCheck(
            attempted = true,
            passed = false,
            running = false,
            cancelled = false,
            durationMs = 2L,
            failureCode = "private/path: token=secret",
        )

        assertEquals(DeviceSelfTestStatus.FAIL, check.status)
        assertEquals("LOCAL_INFERENCE_FAILED", check.failureCode)
        assertTrue(!check.summary.contains("secret"))
    }

    @Test
    fun preflightWithoutAnInferenceAttemptRemainsNotRun() {
        val check = DeviceSelfTestInferencePolicy.createCheck(
            attempted = false,
            passed = false,
            running = false,
            cancelled = false,
            durationMs = null,
            failureCode = null,
        )

        assertEquals(DeviceSelfTestStatus.NOT_RUN, check.status)
        assertNull(check.failureCode)
    }
}
