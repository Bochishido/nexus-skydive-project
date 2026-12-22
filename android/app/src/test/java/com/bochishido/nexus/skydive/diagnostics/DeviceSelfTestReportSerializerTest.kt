package com.bochishido.nexus.skydive.diagnostics

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

class DeviceSelfTestReportSerializerTest {
    private fun sampleReport(checks: List<DeviceSelfTestCheck> = listOf(
        DeviceSelfTestCheck(
            testId = "app.identity",
            status = DeviceSelfTestStatus.PASS,
            summary = "Package and version identity are readable.",
            durationMs = 1L,
        ),
        DeviceSelfTestCheck(
            testId = "model.inference",
            status = DeviceSelfTestStatus.NOT_RUN,
            summary = "No model generation was started by the safe diagnostic.",
        ),
    )) = DeviceSelfTestReport(
        reportId = "123e4567-e89b-42d3-a456-426614174000",
        createdAtEpochMs = 1_797_000_000_000L,
        app = DeviceSelfTestAppInfo(
            versionName = "0.1.0-alpha.33",
            versionCode = 33,
            packageName = "com.bochishido.nexus.skydive.m14test",
            sourceCommit = "c8724663d255401eb12f3bd3bb3e63a410f705c5",
            sourceBranch = "feature/m1-5-device-self-test",
            buildType = "debug",
            supportedAbis = listOf("arm64-v8a"),
        ),
        device = DeviceSelfTestDeviceInfo(
            manufacturer = "HONOR",
            model = "ALI-AN00",
            androidApiLevel = 35,
            totalMemoryBytes = 8_000_000_000L,
            availableMemoryBytes = 1_500_000_000L,
            availableStorageBytes = 20_000_000_000L,
            thermalStatus = "NONE",
        ),
        capabilities = DeviceSelfTestCapabilities(
            androidKeystoreAvailable = true,
            coreConfigured = false,
            coreConnectionReady = false,
            localModelImported = false,
            localModelIntegrityVerified = false,
            localModelEngineReady = false,
            cameraPermissionGranted = false,
            microphonePermissionGranted = false,
            accessibilityEnabled = false,
            accessibilityServiceConnected = false,
        ),
        checks = checks,
        limitations = listOf("No camera, microphone, screen capture, or network request was started."),
    )

    @Test
    fun serializesVersionedReportWithIntegrityDigestAndSafeFieldsOnly() {
        val encoded = DeviceSelfTestReportSerializer.serialize(sampleReport())
        val root = JSONObject(encoded)
        val payload = root.getJSONObject("payload")

        assertEquals("nexus-device-self-test/v1", payload.getString("schemaVersion"))
        assertEquals("in_app", payload.getString("source"))
        assertEquals("c8724663d255401eb12f3bd3bb3e63a410f705c5", payload.getJSONObject("app").getString("sourceCommit"))
        assertEquals("HONOR", payload.getJSONObject("device").getString("manufacturer"))
        assertEquals("NOT_RUN", payload.getJSONArray("checks").getJSONObject(1).getString("status"))

        val digest = root.getString("payloadSha256")
        assertTrue(digest.matches(Regex("^[a-f0-9]{64}$")))
        assertEquals(sha256(payload.toString()), digest)

        val forbiddenKeys = setOf(
            "accesstoken", "authorization", "github_pat", "privatekey", "chatmessages",
            "chatdraft", "rawaudio", "rawimage", "clipboard", "android_id", "serialnumber",
            "imei", "phonenumber", "latitude", "longitude",
        )
        assertNoForbiddenKeys(payload, forbiddenKeys)
    }

    @Test
    fun preservesLocalInferenceTotalAndFirstTokenTimingsWithoutGeneratedText() {
        val report = sampleReport(
            listOf(
                DeviceSelfTestCheck(
                    testId = "model.inference",
                    status = DeviceSelfTestStatus.PASS,
                    summary = "A previous local text-only smoke test completed; output excluded.",
                    durationMs = 4_321L,
                ),
                DeviceSelfTestCheck(
                    testId = "model.first_token_latency",
                    status = DeviceSelfTestStatus.PASS,
                    summary = "First readable local output timing; generated text excluded.",
                    durationMs = 876L,
                ),
                DeviceSelfTestCheck(
                    testId = "diagnostics.checks_runtime",
                    status = DeviceSelfTestStatus.PASS,
                    summary = "Safe local diagnostic runtime.",
                    durationMs = 12L,
                ),
            ),
        )
        val payload = JSONObject(DeviceSelfTestReportSerializer.serialize(report)).getJSONObject("payload")
        val checks = payload.getJSONArray("checks")

        assertEquals("model.inference", checks.getJSONObject(0).getString("testId"))
        assertEquals(4_321L, checks.getJSONObject(0).getLong("durationMs"))
        assertEquals(876L, checks.getJSONObject(1).getLong("durationMs"))
        assertEquals(12L, checks.getJSONObject(2).getLong("durationMs"))
        assertFalse(payload.toString().contains("generated model output"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsFirstTokenLatencyGreaterThanTotalInferenceDuration() {
        DeviceSelfTestReportSerializer.serialize(
            sampleReport(
                listOf(
                    DeviceSelfTestCheck(
                        testId = "model.inference",
                        status = DeviceSelfTestStatus.PASS,
                        summary = "Local inference completed.",
                        durationMs = 1_000L,
                    ),
                    DeviceSelfTestCheck(
                        testId = "model.first_token_latency",
                        status = DeviceSelfTestStatus.PASS,
                        summary = "First token timing.",
                        durationMs = 1_001L,
                    ),
                ),
            ),
        )
    }

    @Test
    fun structuredFailureCodesAreSerializedWithoutRawExceptionText() {
        val report = sampleReport(
            listOf(
                DeviceSelfTestCheck(
                    testId = "model.inference",
                    status = DeviceSelfTestStatus.FAIL,
                    summary = "The local inference smoke test did not complete successfully.",
                    failureCode = "LOCAL_INFERENCE_OUT_OF_MEMORY",
                ),
            ),
        )
        val payload = JSONObject(DeviceSelfTestReportSerializer.serialize(report))
            .getJSONObject("payload")
        val check = payload.getJSONArray("checks").getJSONObject(0)

        assertEquals("FAIL", check.getString("status"))
        assertEquals("LOCAL_INFERENCE_OUT_OF_MEMORY", check.getString("failureCode"))
        assertFalse(payload.toString().contains("OutOfMemoryError: heap dump path /data/user/0"))
    }

    @Test
    fun persistedValidationRejectsInvalidFailureCodeEvenWhenDigestMatches() {
        val report = sampleReport(
            listOf(
                DeviceSelfTestCheck(
                    testId = "app.identity",
                    status = DeviceSelfTestStatus.FAIL,
                    summary = "App identity validation failed.",
                    failureCode = "APP_IDENTITY_INVALID",
                ),
                DeviceSelfTestCheck(
                    testId = "model.inference",
                    status = DeviceSelfTestStatus.NOT_RUN,
                    summary = "No model inference was requested.",
                ),
            ),
        )
        val root = JSONObject(DeviceSelfTestReportSerializer.serialize(report))
        val payload = root.getJSONObject("payload")
        payload.getJSONArray("checks").getJSONObject(0).put("failureCode", "private/path=secret")
        root.put("payloadSha256", sha256(payload.toString()))

        assertFalse(DeviceSelfTestReportSerializer.isValidSerialized(root.toString()))
    }

    @Test
    fun persistedValidationRejectsInvalidAppMetadataEvenWhenDigestMatches() {
        val root = JSONObject(DeviceSelfTestReportSerializer.serialize(sampleReport()))
        val payload = root.getJSONObject("payload")
        payload.getJSONObject("app").put("sourceBranch", "branch\nwith-control")
        root.put("payloadSha256", sha256(payload.toString()))

        assertFalse(DeviceSelfTestReportSerializer.isValidSerialized(root.toString()))
    }

    @Test
    fun persistedValidationRejectsImpossibleLatencyEvenWhenDigestMatches() {
        val report = sampleReport(
            listOf(
                DeviceSelfTestCheck(
                    testId = "model.inference",
                    status = DeviceSelfTestStatus.PASS,
                    summary = "Local inference completed.",
                    durationMs = 1_000L,
                ),
                DeviceSelfTestCheck(
                    testId = "model.first_token_latency",
                    status = DeviceSelfTestStatus.PASS,
                    summary = "First token timing.",
                    durationMs = 500L,
                ),
            ),
        )
        val encoded = DeviceSelfTestReportSerializer.serialize(report)
        val root = JSONObject(encoded)
        val payload = root.getJSONObject("payload")
        payload.getJSONArray("checks").getJSONObject(1).put("durationMs", 1_001L)
        root.put("payloadSha256", sha256(payload.toString()))

        assertFalse(DeviceSelfTestReportSerializer.isValidSerialized(root.toString()))
    }

    @Test
    fun serializationIsDeterministicForTheSameReport() {
        val report = sampleReport()
        assertEquals(
            DeviceSelfTestReportSerializer.serialize(report),
            DeviceSelfTestReportSerializer.serialize(report),
        )
    }

    @Test
    fun maximumAllowedReportFieldsRemainWithinThe32KiBBound() {
        val base = sampleReport()
        val checks = (1..32).map { index ->
            DeviceSelfTestCheck(
                testId = "diagnostic.$index",
                status = DeviceSelfTestStatus.NOT_RUN,
                summary = "x".repeat(240),
                durationMs = 3_600_000L,
                failureCode = "CHECK_NOT_RUN",
            )
        }
        val report = base.copy(
            app = base.app.copy(
                versionName = "v".repeat(64),
                sourceBranch = "b".repeat(128),
                supportedAbis = listOf("a".repeat(32), "b".repeat(32), "c".repeat(32), "d".repeat(32)),
            ),
            device = base.device.copy(
                manufacturer = "m".repeat(64),
                model = "d".repeat(64),
                thermalStatus = "SHUTDOWN",
            ),
            checks = checks,
            limitations = (1..12).map { "l".repeat(180) },
        )

        val encoded = DeviceSelfTestReportSerializer.serialize(report)
        assertTrue(encoded.toByteArray(Charsets.UTF_8).size <= DeviceSelfTestReportSerializer.MAX_REPORT_BYTES)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsMoreThanTheMaximumNumberOfChecks() {
        val checks = (1..33).map {
            DeviceSelfTestCheck("diagnostic.$it", DeviceSelfTestStatus.NOT_RUN, "Not run.")
        }
        DeviceSelfTestReportSerializer.serialize(sampleReport(checks))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsAnOversizedCheckSummary() {
        val report = sampleReport(listOf(
            DeviceSelfTestCheck("app.identity", DeviceSelfTestStatus.PASS, "x".repeat(241)),
        ))
        DeviceSelfTestReportSerializer.serialize(report)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNegativeResourceMeasurements() {
        val report = sampleReport().copy(
            device = sampleReport().device.copy(availableMemoryBytes = -1L),
        )
        DeviceSelfTestReportSerializer.serialize(report)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsMalformedSourceCommit() {
        val report = sampleReport().copy(
            app = sampleReport().app.copy(sourceCommit = "not-a-commit"),
        )
        DeviceSelfTestReportSerializer.serialize(report)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsDuplicateCheckIds() {
        val report = sampleReport(
            listOf(
                DeviceSelfTestCheck("app.identity", DeviceSelfTestStatus.PASS, "Identity readable."),
                DeviceSelfTestCheck("app.identity", DeviceSelfTestStatus.FAIL, "Duplicate identity check."),
            ),
        )
        DeviceSelfTestReportSerializer.serialize(report)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsTooManyLimitations() {
        val report = sampleReport().copy(limitations = (1..13).map { "Limitation $it" })
        DeviceSelfTestReportSerializer.serialize(report)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsEngineReadyWithoutImportedAndVerifiedModel() {
        val report = sampleReport().copy(
            capabilities = sampleReport().capabilities.copy(
                localModelImported = false,
                localModelIntegrityVerified = false,
                localModelEngineReady = true,
            ),
        )
        DeviceSelfTestReportSerializer.serialize(report)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidThermalState() {
        val report = sampleReport().copy(
            device = sampleReport().device.copy(thermalStatus = "HOT"),
        )
        DeviceSelfTestReportSerializer.serialize(report)
    }

    @Test
    fun persistedReportIntegrityCheckAcceptsValidSerializedPayload() {
        assertTrue(DeviceSelfTestReportSerializer.isValidSerialized(
            DeviceSelfTestReportSerializer.serialize(sampleReport()),
        ))
    }

    @Test
    fun persistedReportIntegrityCheckRejectsTamperedAndOversizedPayloads() {
        val encoded = DeviceSelfTestReportSerializer.serialize(sampleReport())
        assertFalse(DeviceSelfTestReportSerializer.isValidSerialized(encoded.replace("HONOR", "OTHER")))
        assertFalse(
            DeviceSelfTestReportSerializer.isValidSerialized(
                " ".repeat(DeviceSelfTestReportSerializer.MAX_REPORT_BYTES + 1),
            ),
        )
    }

    private fun assertNoForbiddenKeys(value: Any?, forbidden: Set<String>) {
        when (value) {
            is JSONObject -> {
                val keys = value.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    assertFalse("Report contains forbidden field: $key", key.lowercase() in forbidden)
                    assertNoForbiddenKeys(value.opt(key), forbidden)
                }
            }
            is JSONArray -> {
                for (index in 0 until value.length()) {
                    assertNoForbiddenKeys(value.opt(index), forbidden)
                }
            }
        }
    }

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}
