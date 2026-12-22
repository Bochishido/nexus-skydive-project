package com.bochishido.nexus.skydive.diagnostics

import com.bochishido.nexus.skydive.BuildConfig

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.os.StatFs
import android.os.SystemClock
import java.io.File
import java.io.FileOutputStream
import java.security.KeyStore
import java.util.UUID

data class DeviceSelfTestInputs(
    val coreConfigured: Boolean,
    val coreConnectionReady: Boolean,
    val localModelImported: Boolean,
    val localModelIntegrityVerified: Boolean,
    val localModelEngineReady: Boolean,
    val accessibilityEnabled: Boolean,
    val accessibilityServiceConnected: Boolean,
    val offlineAsrPackInstalled: Boolean,
    val offlineVoicePackInstalled: Boolean,
    val localInferenceSmokeTestAttempted: Boolean,
    val localInferenceSmokeTestPassed: Boolean,
    val localInferenceSmokeTestRunning: Boolean,
    val localInferenceSmokeTestDurationMs: Long? = null,
    val localInferenceFirstTokenDurationMs: Long? = null,
)

class DeviceSelfTestRunner(private val context: Context) {
    fun run(inputs: DeviceSelfTestInputs): DeviceSelfTestReport {
        val diagnosticsStartedAtMs = SystemClock.elapsedRealtime()
        val checks = mutableListOf<DeviceSelfTestCheck>()
        val inferenceDurationMs = inputs.localInferenceSmokeTestDurationMs
            ?.takeIf { it in 0L..3_600_000L }
        val firstTokenDurationMs = inputs.localInferenceFirstTokenDurationMs
            ?.takeIf { inferenceDurationMs != null && it in 0L..inferenceDurationMs }

        checks += DeviceSelfTestCheck(
            testId = "app.identity",
            status = if (BuildConfig.VERSION_NAME.isNotBlank() && context.packageName.isNotBlank()) {
                DeviceSelfTestStatus.PASS
            } else DeviceSelfTestStatus.FAIL,
            summary = "App package and build version metadata are readable.",
            failureCode = if (BuildConfig.VERSION_NAME.isNotBlank() && context.packageName.isNotBlank()) {
                null
            } else "APP_IDENTITY_METADATA_UNAVAILABLE",
        )
        checks += storageRoundTripCheck()
        checks += keystoreProviderCheck()

        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memory = ActivityManager.MemoryInfo().also(activityManager::getMemoryInfo)
        val availableStorage = runCatching {
            StatFs(context.filesDir.absolutePath).availableBytes
        }.getOrDefault(0L)

        checks += DeviceSelfTestCheck(
            testId = "device.memory_snapshot",
            status = if (memory.totalMem > 0L && memory.availMem in 0L..memory.totalMem) {
                DeviceSelfTestStatus.PASS
            } else DeviceSelfTestStatus.FAIL,
            summary = "Android memory totals were read without inspecting other apps or their data.",
            failureCode = if (memory.totalMem > 0L && memory.availMem in 0L..memory.totalMem) {
                null
            } else "DEVICE_MEMORY_SNAPSHOT_INVALID",
        )
        checks += DeviceSelfTestCheck(
            testId = "device.storage_snapshot",
            status = if (availableStorage > 0L) DeviceSelfTestStatus.PASS else DeviceSelfTestStatus.FAIL,
            summary = "Available app-volume storage was measured; no user files were opened.",
            failureCode = if (availableStorage > 0L) null else "DEVICE_STORAGE_SNAPSHOT_UNAVAILABLE",
        )

        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val thermalStatus = thermalStatusLabel(powerManager?.currentThermalStatus)
        checks += DeviceSelfTestCheck(
            testId = "device.thermal_snapshot",
            status = if (thermalStatus == "UNAVAILABLE") DeviceSelfTestStatus.NOT_RUN else DeviceSelfTestStatus.PASS,
            summary = "Android thermal status was read without starting a workload.",
        )

        val cameraPermission = context.checkSelfPermission(Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        val microphonePermission = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        checks += permissionCheck(
            "permission.camera_state",
            cameraPermission,
            "Camera permission is already granted; no camera was opened.",
            "Camera permission is not granted; no permission prompt was requested.",
        )
        checks += permissionCheck(
            "permission.microphone_state",
            microphonePermission,
            "Microphone permission is already granted; no microphone was started.",
            "Microphone permission is not granted; no permission prompt was requested.",
        )
        checks += permissionCheck(
            "accessibility.service_state",
            inputs.accessibilityEnabled && inputs.accessibilityServiceConnected,
            "NEXUS Accessibility service is enabled and connected; no screen text was read.",
            "NEXUS Accessibility service is not fully enabled and connected; no settings were changed.",
        )
        checks += permissionCheck(
            "core.configuration_state",
            inputs.coreConfigured,
            "NEXUS Core credentials are configured; no URL or credential was included in the report.",
            "NEXUS Core is not configured on this app installation.",
        )
        checks += DeviceSelfTestCheck(
            testId = "core.live_connection",
            status = DeviceSelfTestStatus.NOT_RUN,
            summary = if (inputs.coreConnectionReady) {
                "A previous authenticated connection test was marked ready; this diagnostic made no network request."
            } else "No live Core connection request was made by this diagnostic.",
        )
        checks += permissionCheck(
            "model.import_state",
            inputs.localModelImported,
            "A local model file is registered; its name and path were not exported.",
            "No local model file is registered in this app installation.",
        )
        checks += permissionCheck(
            "model.integrity_state",
            inputs.localModelIntegrityVerified,
            "The local model integrity flag is verified; no model bytes were exported.",
            "Local model integrity has not been verified.",
        )
        checks += permissionCheck(
            "model.engine_state",
            inputs.localModelEngineReady,
            "The local inference engine reports ready; no generation was started by the safe diagnostic.",
            "The local inference engine is not ready.",
        )
        checks += DeviceSelfTestCheck(
            testId = "model.inference",
            status = when {
                inputs.localInferenceSmokeTestRunning -> DeviceSelfTestStatus.NOT_RUN
                inputs.localInferenceSmokeTestPassed -> DeviceSelfTestStatus.PASS
                inputs.localInferenceSmokeTestAttempted -> DeviceSelfTestStatus.FAIL
                else -> DeviceSelfTestStatus.NOT_RUN
            },
            summary = when {
                inputs.localInferenceSmokeTestRunning ->
                    "A local inference smoke test is in progress; its output was not included."
                inputs.localInferenceSmokeTestPassed ->
                    "The app's latest text-only local inference smoke test completed; generated text was excluded."
                inputs.localInferenceSmokeTestAttempted ->
                    "The app's latest local inference smoke test did not complete successfully; generated text was excluded."
                else -> "No model generation was started by the safe diagnostic."
            },
            durationMs = inferenceDurationMs ?: 0L,
            failureCode = if (inputs.localInferenceSmokeTestAttempted &&
                !inputs.localInferenceSmokeTestPassed && !inputs.localInferenceSmokeTestRunning
            ) "LOCAL_INFERENCE_FAILED" else null,
        )
        checks += DeviceSelfTestCheck(
            testId = "model.first_token_latency",
            status = if (firstTokenDurationMs != null) DeviceSelfTestStatus.PASS else DeviceSelfTestStatus.NOT_RUN,
            summary = if (firstTokenDurationMs != null) {
                "Elapsed time until the first readable token in the last local smoke test; generated text was excluded."
            } else {
                "No valid first-token timing from a completed or partially streamed local smoke test is available."
            },
            durationMs = firstTokenDurationMs ?: 0L,
        )
        checks += DeviceSelfTestCheck(
            testId = "diagnostics.checks_runtime",
            status = DeviceSelfTestStatus.PASS,
            summary = "Elapsed time for local self-test checks before report serialization; no model generation or network request was started.",
            durationMs = (SystemClock.elapsedRealtime() - diagnosticsStartedAtMs).coerceIn(0L, 3_600_000L),
        )

        val keystoreAvailable = checks.first { it.testId == "keystore.provider" }.status == DeviceSelfTestStatus.PASS
        return DeviceSelfTestReport(
            reportId = UUID.randomUUID().toString(),
            createdAtEpochMs = System.currentTimeMillis(),
            app = DeviceSelfTestAppInfo(
                versionName = BuildConfig.VERSION_NAME,
                versionCode = BuildConfig.VERSION_CODE,
                packageName = context.packageName,
                sourceCommit = BuildConfig.SOURCE_COMMIT,
                sourceBranch = BuildConfig.SOURCE_BRANCH,
                buildType = BuildConfig.BUILD_TYPE,
                supportedAbis = Build.SUPPORTED_ABIS.take(4),
            ),
            device = DeviceSelfTestDeviceInfo(
                manufacturer = Build.MANUFACTURER.take(64),
                model = Build.MODEL.take(64),
                androidApiLevel = Build.VERSION.SDK_INT,
                totalMemoryBytes = memory.totalMem,
                availableMemoryBytes = memory.availMem,
                availableStorageBytes = availableStorage,
                thermalStatus = thermalStatus,
            ),
            capabilities = DeviceSelfTestCapabilities(
                androidKeystoreAvailable = keystoreAvailable,
                coreConfigured = inputs.coreConfigured,
                coreConnectionReady = inputs.coreConnectionReady,
                localModelImported = inputs.localModelImported,
                localModelIntegrityVerified = inputs.localModelIntegrityVerified,
                localModelEngineReady = inputs.localModelEngineReady,
                cameraPermissionGranted = cameraPermission,
                microphonePermissionGranted = microphonePermission,
                accessibilityEnabled = inputs.accessibilityEnabled,
                accessibilityServiceConnected = inputs.accessibilityServiceConnected,
                offlineAsrPackInstalled = inputs.offlineAsrPackInstalled,
                offlineVoicePackInstalled = inputs.offlineVoicePackInstalled,
            ),
            checks = checks,
            limitations = listOf(
                "No chat messages, prompts, model output, clipboard, contacts, notifications, location, or unique device identifiers were collected.",
                "No microphone, camera, screen recording, or Accessibility screen observation was started.",
                "No network request, cloud inference, file upload, or device action was performed.",
                "The local model inference result is included only when the app's separate text-only smoke test was previously run.",
                "Permission state does not prove that related hardware or services work correctly.",
            ),
        )
    }

    private fun storageRoundTripCheck(): DeviceSelfTestCheck {
        val started = SystemClock.elapsedRealtime()
        val file = File(context.cacheDir, "nexus-device-self-test-${UUID.randomUUID()}.tmp")
        val expected = byteArrayOf(0x4e, 0x45, 0x58, 0x55, 0x53, 0x2d, 0x51, 0x41)
        var status = DeviceSelfTestStatus.PASS
        var summary = "A tiny temporary app-cache file was written, read back and verified."
        var failureCode: String? = null

        try {
            FileOutputStream(file).use { output ->
                output.write(expected)
                output.fd.sync()
            }
            val actual = file.inputStream().use { it.readBytes() }
            if (!actual.contentEquals(expected)) {
                status = DeviceSelfTestStatus.FAIL
                summary = "The temporary app-cache round-trip returned unexpected bytes."
                failureCode = "STORAGE_ROUND_TRIP_MISMATCH"
            }
        } catch (_: Exception) {
            status = DeviceSelfTestStatus.FAIL
            summary = "The temporary app-cache round-trip could not be completed."
            failureCode = "APP_PRIVATE_STORAGE_IO"
        }

        val cleanupSucceeded = runCatching { !file.exists() || file.delete() }.getOrDefault(false)
        if (!cleanupSucceeded && status == DeviceSelfTestStatus.PASS) {
            status = DeviceSelfTestStatus.FAIL
            summary = "The temporary app-cache round-trip succeeded, but its test file could not be removed."
            failureCode = "STORAGE_TEMP_FILE_CLEANUP"
        }

        return DeviceSelfTestCheck(
            testId = "storage.private_round_trip",
            status = status,
            summary = summary,
            durationMs = SystemClock.elapsedRealtime() - started,
            failureCode = failureCode,
        )
    }

    private fun keystoreProviderCheck(): DeviceSelfTestCheck {
        val started = SystemClock.elapsedRealtime()
        return try {
            KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            DeviceSelfTestCheck(
                testId = "keystore.provider",
                status = DeviceSelfTestStatus.PASS,
                summary = "Android Keystore provider is available; no key aliases or key material were read or exported.",
                durationMs = SystemClock.elapsedRealtime() - started,
            )
        } catch (_: Exception) {
            DeviceSelfTestCheck(
                testId = "keystore.provider",
                status = DeviceSelfTestStatus.FAIL,
                summary = "Android Keystore provider could not be opened.",
                durationMs = SystemClock.elapsedRealtime() - started,
                failureCode = "KEYSTORE_PROVIDER_UNAVAILABLE",
            )
        }
    }

    private fun permissionCheck(
        id: String,
        granted: Boolean,
        grantedSummary: String,
        blockedSummary: String,
    ) = DeviceSelfTestCheck(
        testId = id,
        status = if (granted) DeviceSelfTestStatus.PASS else DeviceSelfTestStatus.BLOCKED,
        summary = if (granted) grantedSummary else blockedSummary,
    )

    private fun thermalStatusLabel(status: Int?): String = when (status) {
        null -> "UNAVAILABLE"
        PowerManager.THERMAL_STATUS_NONE -> "NONE"
        PowerManager.THERMAL_STATUS_LIGHT -> "LIGHT"
        PowerManager.THERMAL_STATUS_MODERATE -> "MODERATE"
        PowerManager.THERMAL_STATUS_SEVERE -> "SEVERE"
        PowerManager.THERMAL_STATUS_CRITICAL -> "CRITICAL"
        PowerManager.THERMAL_STATUS_EMERGENCY -> "EMERGENCY"
        PowerManager.THERMAL_STATUS_SHUTDOWN -> "SHUTDOWN"
        else -> "UNAVAILABLE"
    }
}
