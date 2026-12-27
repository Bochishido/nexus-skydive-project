package com.bochishido.nexus.skydive.diagnostics

/**
 * Maps the last explicitly-started local smoke-test outcome to safe report metadata.
 * No exception text or generated model text is accepted by this policy.
 */
object DeviceSelfTestInferencePolicy {
    fun createCheck(
        attempted: Boolean,
        passed: Boolean,
        running: Boolean,
        cancelled: Boolean,
        durationMs: Long?,
        failureCode: String?,
    ): DeviceSelfTestCheck {
        val status = when {
            running -> DeviceSelfTestStatus.NOT_RUN
            cancelled -> DeviceSelfTestStatus.NOT_RUN
            passed -> DeviceSelfTestStatus.PASS
            attempted -> DeviceSelfTestStatus.FAIL
            else -> DeviceSelfTestStatus.NOT_RUN
        }
        val summary = when {
            running -> "A local inference smoke test is in progress; its output was not included."
            cancelled -> "The previous local inference smoke test was cancelled by the user; it is not counted as a failure."
            passed -> "The app's latest text-only local inference smoke test completed; generated text was excluded."
            attempted -> "The app's latest local inference smoke test did not complete successfully; generated text was excluded."
            else -> "No model generation was started by the safe diagnostic."
        }
        val safeFailureCode = if (status == DeviceSelfTestStatus.FAIL) {
            failureCode?.takeIf { it.matches(Regex("^[A-Z0-9_]{1,64}$")) }
                ?: "LOCAL_INFERENCE_FAILED"
        } else {
            null
        }

        return DeviceSelfTestCheck(
            testId = "model.inference",
            status = status,
            summary = summary,
            durationMs = (durationMs ?: 0L).coerceIn(0L, 3_600_000L),
            failureCode = safeFailureCode,
        )
    }
}
