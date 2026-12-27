package com.bochishido.nexus.skydive.diagnostics

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

enum class DeviceSelfTestStatus { PASS, FAIL, BLOCKED, NOT_RUN }

data class DeviceSelfTestCheck(
    val testId: String,
    val status: DeviceSelfTestStatus,
    val summary: String,
    val durationMs: Long = 0L,
    val failureCode: String? = null,
)

data class DeviceSelfTestAppInfo(
    val versionName: String,
    val versionCode: Int,
    val packageName: String,
    val sourceCommit: String,
    val sourceBranch: String,
    val buildType: String,
    val supportedAbis: List<String>,
)

data class DeviceSelfTestDeviceInfo(
    val manufacturer: String,
    val model: String,
    val androidApiLevel: Int,
    val totalMemoryBytes: Long,
    val availableMemoryBytes: Long,
    val availableStorageBytes: Long,
    val thermalStatus: String,
)

data class DeviceSelfTestCapabilities(
    val androidKeystoreAvailable: Boolean,
    val coreConfigured: Boolean,
    val coreConnectionReady: Boolean,
    val localModelImported: Boolean,
    val localModelIntegrityVerified: Boolean,
    val localModelEngineReady: Boolean,
    val cameraPermissionGranted: Boolean,
    val microphonePermissionGranted: Boolean,
    val accessibilityEnabled: Boolean,
    val accessibilityServiceConnected: Boolean,
    val offlineAsrPackInstalled: Boolean = false,
    val offlineVoicePackInstalled: Boolean = false,
)

data class DeviceSelfTestReport(
    val reportId: String,
    val createdAtEpochMs: Long,
    val app: DeviceSelfTestAppInfo,
    val device: DeviceSelfTestDeviceInfo,
    val capabilities: DeviceSelfTestCapabilities,
    val checks: List<DeviceSelfTestCheck>,
    val limitations: List<String>,
)

object DeviceSelfTestReportSerializer {
    const val SCHEMA_VERSION = "nexus-device-self-test/v1"
    const val MAX_REPORT_BYTES = 32 * 1024
    const val MAX_CHECKS = 32
    private const val MAX_SUMMARY_LENGTH = 240
    private const val MAX_LIMITATIONS = 12
    private val THERMAL_STATES = setOf(
        "NONE", "LIGHT", "MODERATE", "SEVERE", "CRITICAL", "EMERGENCY", "SHUTDOWN", "UNAVAILABLE",
    )

    fun serialize(report: DeviceSelfTestReport): String {
        validate(report)

        val supportedAbis = JSONArray().apply { report.app.supportedAbis.forEach(::put) }
        val app = JSONObject()
            .put("versionName", report.app.versionName)
            .put("versionCode", report.app.versionCode)
            .put("packageName", report.app.packageName)
            .put("sourceCommit", report.app.sourceCommit)
            .put("sourceBranch", report.app.sourceBranch)
            .put("buildType", report.app.buildType)
            .put("supportedAbis", supportedAbis)

        val device = JSONObject()
            .put("manufacturer", report.device.manufacturer)
            .put("model", report.device.model)
            .put("androidApiLevel", report.device.androidApiLevel)
            .put("totalMemoryBytes", report.device.totalMemoryBytes)
            .put("availableMemoryBytes", report.device.availableMemoryBytes)
            .put("availableStorageBytes", report.device.availableStorageBytes)
            .put("thermalStatus", report.device.thermalStatus)

        val capabilities = JSONObject()
            .put("androidKeystoreAvailable", report.capabilities.androidKeystoreAvailable)
            .put("coreConfigured", report.capabilities.coreConfigured)
            .put("coreConnectionReady", report.capabilities.coreConnectionReady)
            .put("localModelImported", report.capabilities.localModelImported)
            .put("localModelIntegrityVerified", report.capabilities.localModelIntegrityVerified)
            .put("localModelEngineReady", report.capabilities.localModelEngineReady)
            .put("cameraPermissionGranted", report.capabilities.cameraPermissionGranted)
            .put("microphonePermissionGranted", report.capabilities.microphonePermissionGranted)
            .put("accessibilityEnabled", report.capabilities.accessibilityEnabled)
            .put("accessibilityServiceConnected", report.capabilities.accessibilityServiceConnected)
            .put("offlineAsrPackInstalled", report.capabilities.offlineAsrPackInstalled)
            .put("offlineVoicePackInstalled", report.capabilities.offlineVoicePackInstalled)

        val checks = JSONArray().apply {
            report.checks.forEach { check ->
                val item = JSONObject()
                    .put("testId", check.testId)
                    .put("status", check.status.name)
                    .put("summary", check.summary)
                    .put("durationMs", check.durationMs)
                check.failureCode?.let { item.put("failureCode", it) }
                put(item)
            }
        }
        val limitations = JSONArray().apply { report.limitations.forEach(::put) }

        val payload = JSONObject()
            .put("schemaVersion", SCHEMA_VERSION)
            .put("source", "in_app")
            .put("reportId", report.reportId)
            .put("createdAtEpochMs", report.createdAtEpochMs)
            .put("app", app)
            .put("device", device)
            .put("capabilities", capabilities)
            .put("checks", checks)
            .put("limitations", limitations)

        val digest = sha256(payload.toString())
        val output = JSONObject()
            .put("payload", payload)
            .put("payloadSha256", digest)
            .toString()
        require(output.toByteArray(Charsets.UTF_8).size <= MAX_REPORT_BYTES) {
            "DEVICE_SELF_TEST_REPORT_TOO_LARGE"
        }
        return output
    }

    fun isValidSerialized(encoded: String): Boolean = runCatching {
        require(encoded.toByteArray(Charsets.UTF_8).size in 1..MAX_REPORT_BYTES)
        val root = JSONObject(encoded)
        require(root.keys().asSequence().toSet() == setOf("payload", "payloadSha256"))
        val payload = root.getJSONObject("payload")
        require(payload.keys().asSequence().toSet() == setOf(
            "schemaVersion", "source", "reportId", "createdAtEpochMs",
            "app", "device", "capabilities", "checks", "limitations",
        ))
        require(payload.getString("schemaVersion") == SCHEMA_VERSION)
        require(payload.getString("source") == "in_app")

        val appJson = payload.getJSONObject("app")
        require(appJson.keys().asSequence().toSet() == setOf(
            "versionName", "versionCode", "packageName", "sourceCommit",
            "sourceBranch", "buildType", "supportedAbis",
        ))
        val abiArray = appJson.getJSONArray("supportedAbis")
        val app = DeviceSelfTestAppInfo(
            versionName = appJson.getString("versionName"),
            versionCode = appJson.getInt("versionCode"),
            packageName = appJson.getString("packageName"),
            sourceCommit = appJson.getString("sourceCommit"),
            sourceBranch = appJson.getString("sourceBranch"),
            buildType = appJson.getString("buildType"),
            supportedAbis = (0 until abiArray.length()).map { abiArray.getString(it) },
        )

        val deviceJson = payload.getJSONObject("device")
        require(deviceJson.keys().asSequence().toSet() == setOf(
            "manufacturer", "model", "androidApiLevel", "totalMemoryBytes",
            "availableMemoryBytes", "availableStorageBytes", "thermalStatus",
        ))
        val device = DeviceSelfTestDeviceInfo(
            manufacturer = deviceJson.getString("manufacturer"),
            model = deviceJson.getString("model"),
            androidApiLevel = deviceJson.getInt("androidApiLevel"),
            totalMemoryBytes = deviceJson.getLong("totalMemoryBytes"),
            availableMemoryBytes = deviceJson.getLong("availableMemoryBytes"),
            availableStorageBytes = deviceJson.getLong("availableStorageBytes"),
            thermalStatus = deviceJson.getString("thermalStatus"),
        )

        val capabilityJson = payload.getJSONObject("capabilities")
        require(capabilityJson.keys().asSequence().toSet() == setOf(
            "androidKeystoreAvailable", "coreConfigured", "coreConnectionReady",
            "localModelImported", "localModelIntegrityVerified", "localModelEngineReady",
            "cameraPermissionGranted", "microphonePermissionGranted",
            "accessibilityEnabled", "accessibilityServiceConnected",
            "offlineAsrPackInstalled", "offlineVoicePackInstalled",
        ))
        val capabilities = DeviceSelfTestCapabilities(
            androidKeystoreAvailable = capabilityJson.getBoolean("androidKeystoreAvailable"),
            coreConfigured = capabilityJson.getBoolean("coreConfigured"),
            coreConnectionReady = capabilityJson.getBoolean("coreConnectionReady"),
            localModelImported = capabilityJson.getBoolean("localModelImported"),
            localModelIntegrityVerified = capabilityJson.getBoolean("localModelIntegrityVerified"),
            localModelEngineReady = capabilityJson.getBoolean("localModelEngineReady"),
            cameraPermissionGranted = capabilityJson.getBoolean("cameraPermissionGranted"),
            microphonePermissionGranted = capabilityJson.getBoolean("microphonePermissionGranted"),
            accessibilityEnabled = capabilityJson.getBoolean("accessibilityEnabled"),
            accessibilityServiceConnected = capabilityJson.getBoolean("accessibilityServiceConnected"),
            offlineAsrPackInstalled = capabilityJson.getBoolean("offlineAsrPackInstalled"),
            offlineVoicePackInstalled = capabilityJson.getBoolean("offlineVoicePackInstalled"),
        )

        val checkArray = payload.getJSONArray("checks")
        require(checkArray.length() in 1..MAX_CHECKS)
        val checks = (0 until checkArray.length()).map { index ->
            val item = checkArray.getJSONObject(index)
            val itemKeys = item.keys().asSequence().toSet()
            require(
                itemKeys == setOf("testId", "status", "summary", "durationMs") ||
                    itemKeys == setOf("testId", "status", "summary", "durationMs", "failureCode"),
            )
            DeviceSelfTestCheck(
                testId = item.getString("testId"),
                status = DeviceSelfTestStatus.valueOf(item.getString("status")),
                summary = item.getString("summary"),
                durationMs = item.getLong("durationMs"),
                failureCode = if (item.has("failureCode")) item.getString("failureCode") else null,
            )
        }

        val limitationArray = payload.getJSONArray("limitations")
        require(limitationArray.length() <= MAX_LIMITATIONS)
        val limitations = (0 until limitationArray.length()).map { limitationArray.getString(it) }

        val report = DeviceSelfTestReport(
            reportId = payload.getString("reportId"),
            createdAtEpochMs = payload.getLong("createdAtEpochMs"),
            app = app,
            device = device,
            capabilities = capabilities,
            checks = checks,
            limitations = limitations,
        )
        // Re-run every creation-time semantic constraint before an export or upload.
        validate(report)

        val digest = root.getString("payloadSha256")
        require(digest.matches(Regex("^[a-f0-9]{64}$")))
        require(digest == sha256(payload.toString()))
        true
    }.getOrDefault(false)

    private fun validate(report: DeviceSelfTestReport) {
        require(report.reportId.matches(Regex("^[A-Za-z0-9-]{1,64}$"))) { "INVALID_DEVICE_SELF_TEST_REPORT_ID" }
        require(report.createdAtEpochMs > 0L) { "INVALID_DEVICE_SELF_TEST_TIMESTAMP" }

        val app = report.app
        requireText(app.versionName, 64, "INVALID_APP_VERSION")
        require(app.versionCode >= 0) { "INVALID_APP_VERSION_CODE" }
        require(app.packageName.matches(Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$"))) {
            "INVALID_APP_PACKAGE"
        }
        require(app.sourceCommit == "unknown" || app.sourceCommit.matches(Regex("^[a-fA-F0-9]{40}$"))) {
            "INVALID_SOURCE_COMMIT"
        }
        requireText(app.sourceBranch, 128, "INVALID_SOURCE_BRANCH")
        require(app.buildType in setOf("debug", "release", "unknown")) { "INVALID_BUILD_TYPE" }
        require(app.supportedAbis.isNotEmpty() && app.supportedAbis.size <= 4) { "INVALID_SUPPORTED_ABIS" }
        app.supportedAbis.forEach { requireText(it, 32, "INVALID_SUPPORTED_ABI") }

        val device = report.device
        requireText(device.manufacturer, 64, "INVALID_DEVICE_MANUFACTURER")
        requireText(device.model, 64, "INVALID_DEVICE_MODEL")
        require(device.androidApiLevel >= 1) { "INVALID_ANDROID_API_LEVEL" }
        require(device.totalMemoryBytes > 0L) { "INVALID_TOTAL_MEMORY" }
        require(device.availableMemoryBytes in 0L..device.totalMemoryBytes) { "INVALID_AVAILABLE_MEMORY" }
        require(device.availableStorageBytes >= 0L) { "INVALID_AVAILABLE_STORAGE" }
        require(device.thermalStatus in THERMAL_STATES) { "INVALID_THERMAL_STATUS" }

        val capability = report.capabilities
        require(!capability.coreConnectionReady || capability.coreConfigured) { "CORE_CONNECTION_WITHOUT_CONFIGURATION" }
        require(!capability.localModelIntegrityVerified || capability.localModelImported) { "MODEL_INTEGRITY_WITHOUT_MODEL" }
        require(!capability.localModelEngineReady ||
            (capability.localModelImported && capability.localModelIntegrityVerified)
        ) { "MODEL_ENGINE_WITHOUT_VERIFIED_MODEL" }
        require(!capability.accessibilityServiceConnected || capability.accessibilityEnabled) {
            "ACCESSIBILITY_SERVICE_WITHOUT_PERMISSION"
        }

        require(report.checks.isNotEmpty() && report.checks.size <= MAX_CHECKS) {
            "INVALID_DEVICE_SELF_TEST_CHECK_COUNT"
        }
        require(report.checks.map { it.testId }.toSet().size == report.checks.size) {
            "DUPLICATE_DEVICE_SELF_TEST_CHECK_ID"
        }
        report.checks.forEach { check ->
            require(check.testId.matches(Regex("^[a-z0-9][a-z0-9._-]{1,79}$"))) { "INVALID_DEVICE_SELF_TEST_CHECK_ID" }
            requireText(check.summary, MAX_SUMMARY_LENGTH, "INVALID_DEVICE_SELF_TEST_SUMMARY")
            require(check.durationMs in 0L..3_600_000L) { "INVALID_DEVICE_SELF_TEST_DURATION" }
            check.failureCode?.let {
                require(it.matches(Regex("^[A-Z0-9_]{1,64}$"))) { "INVALID_DEVICE_SELF_TEST_FAILURE_CODE" }
            }
        }
        validateInferenceTimingChecks(report.checks)
        require(report.limitations.size <= MAX_LIMITATIONS) { "TOO_MANY_DEVICE_SELF_TEST_LIMITATIONS" }
        report.limitations.forEach { requireText(it, 180, "INVALID_DEVICE_SELF_TEST_LIMITATION") }
    }

    private fun validateInferenceTimingChecks(checks: List<DeviceSelfTestCheck>) {
        val firstToken = checks.firstOrNull { it.testId == "model.first_token_latency" } ?: return
        if (firstToken.status != DeviceSelfTestStatus.PASS) return

        val inference = checks.firstOrNull { it.testId == "model.inference" }
            ?: throw IllegalArgumentException("FIRST_TOKEN_WITHOUT_INFERENCE_CHECK")
        require(firstToken.durationMs <= inference.durationMs) {
            "FIRST_TOKEN_LATENCY_EXCEEDS_INFERENCE_DURATION"
        }
    }

    private fun requireText(value: String, maxLength: Int, errorCode: String) {
        require(value.isNotBlank() && value.length <= maxLength && value.none { Character.isISOControl(it) }) {
            errorCode
        }
    }

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
}
