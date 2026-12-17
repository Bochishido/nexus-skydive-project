package com.bochishido.nexus.skydive

import android.app.ActivityManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.os.storage.StorageManager
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import android.accessibilityservice.AccessibilityServiceInfo
import androidx.activity.ComponentActivity
import androidx.lifecycle.ViewModelProvider
import androidx.activity.compose.setContent
import androidx.core.net.toUri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.bochishido.nexus.skydive.accessibility.SkydiveAccessibilityService
import com.bochishido.nexus.skydive.live.LiveSessionPolicy
import com.bochishido.nexus.skydive.model.LiteRtMultimodalRuntime
import com.bochishido.nexus.skydive.model.LocalInferenceResponseAccumulator
import com.bochishido.nexus.skydive.model.LocalInferenceResponseOutcome
import com.bochishido.nexus.skydive.model.LocalModelStore
import com.bochishido.nexus.skydive.model.LocalModelUiState
import com.bochishido.nexus.skydive.model.ModelInputProvider
import com.bochishido.nexus.skydive.runtime.ExecutionGate
import com.bochishido.nexus.skydive.runtime.SkydiveRuntimeViewModel
import com.bochishido.nexus.skydive.runtime.ExecutionGateSnapshot
import com.bochishido.nexus.skydive.ui.SkydiveDashboard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

class MainActivity : ComponentActivity() {
    private var gateState by mutableStateOf(ExecutionGate.snapshot())
    private var localModelState by mutableStateOf(LocalModelUiState())
    private var modelStatus by mutableStateOf("No local model imported. Download a compatible .litertlm file, then select it here.")
    private var availableModelStorage by mutableStateOf("Checking...")
    private var availableModelMemory by mutableStateOf("Checking...")
    private var systemLowMemory = false
    private var isInitializingModel by mutableStateOf(false)
    private var inferenceStatus by mutableStateOf("No local inference test has run.")
    private var inferenceOutput by mutableStateOf("")
    private var isRunningInference by mutableStateOf(false)
    private var gateSubscription: AutoCloseable? = null

    private lateinit var modelStore: LocalModelStore
    private lateinit var runtimeViewModel: SkydiveRuntimeViewModel
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var importJob: Job? = null
    private var initializationJob: Job? = null
    private var inferenceJob: Job? = null
    private var modelRuntime: LiteRtMultimodalRuntime? = null


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runtimeViewModel = ViewModelProvider(this)[SkydiveRuntimeViewModel::class.java]
        modelRuntime = runtimeViewModel.runtime
        modelStore = LocalModelStore(
            modelDirectory = File(filesDir, "models"),
            inputProvider = ModelInputProvider { sourceUri ->
                contentResolver.openInputStream(sourceUri.toUri())
            },
            usableBytesProvider = ::getAllocatableModelBytes,
        )
        refreshModelStorage()
        refreshDeviceMemory()
        restoreModelMetadata()
        restoreRetainedRuntimeState()
        refreshAccessibilityState()

        gateSubscription = ExecutionGate.observe { snapshot ->
            runOnUiThread {
                gateState = snapshot
            }
        }

        setContent {
            SkydiveDashboard(
                gate = gateState,
                localModel = localModelState,
                modelStatus = modelStatus,
                availableModelStorage = availableModelStorage,
                availableModelMemory = availableModelMemory,
                isInitializingModel = isInitializingModel,
                inferenceStatus = inferenceStatus,
                inferenceOutput = inferenceOutput,
                isRunningInference = isRunningInference,
                onOpenAccessibilitySettings = {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                },
                onArmGate = {
                    ExecutionGate.armSession()
                    gateState = ExecutionGate.snapshot()
                },
                onEmergencyStop = {
                    ExecutionGate.emergencyStop()
                    gateState = ExecutionGate.snapshot()
                },
                onModelSelected = ::importModel,
                onCancelModelImport = {
                    importJob?.cancel()
                    modelStatus = "Cancelling model import..."
                },
                onInitializeModel = ::initializeLocalModel,
                onRunInferenceSmokeTest = ::runLocalInferenceSmokeTest,
                onCancelInference = ::cancelLocalInference,
                onOpenGemmaModel = {
                    openExternalUrl(GEMMA_MODEL_URL)
                },
                onOpenGemmaTerms = {
                    openExternalUrl(GEMMA_TERMS_URL)
                },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        refreshModelStorage()
        refreshDeviceMemory()
        refreshAccessibilityState()
    }

    override fun onDestroy() {
        importJob?.cancel()
        initializationJob?.cancel()
        inferenceJob?.cancel()
        gateSubscription?.close()
        gateSubscription = null

        // The ViewModel retains native resources across configuration changes.
        // Its onCleared callback disposes them after permanent Activity removal.
        activityScope.cancel()
        super.onDestroy()
    }

    private fun restoreModelMetadata() {
        val stored = modelStore.currentModel()
        if (stored == null) {
            localModelState = LocalModelUiState()
            return
        }

        // Metadata and file length are not a fresh SHA-256 verification. The
        // full hash is recomputed immediately before the engine is initialized.
        localModelState = LocalModelUiState(
            displayName = stored.displayName,
            sizeBytes = stored.sizeBytes,
            integrityVerified = false,
            engineReady = false,
        )
        modelStatus = "Existing model found. Verify its SHA-256 and initialize the local engine."
    }

    private fun restoreRetainedRuntimeState() {
        val retainedRuntime = runtimeViewModel.runtime ?: return
        modelRuntime = retainedRuntime
        activityScope.launch {
            val ready = try {
                retainedRuntime.awaitReady()
            } catch (_: Exception) {
                false
            }
            val stored = withContext(Dispatchers.IO) { modelStore.currentModel() }
            if (!ready || stored == null) {
                if (modelRuntime === retainedRuntime) closeModelRuntime()
                return@launch
            }
            localModelState = LocalModelUiState(
                displayName = stored.displayName,
                sizeBytes = stored.sizeBytes,
                integrityVerified = true,
                engineReady = true,
            )
            modelStatus = "The local LiteRT-LM runtime was retained across Activity recreation. Run the text smoke test to verify a fresh response."
        }
    }

    private fun importModel(uri: Uri) {
        if (importJob?.isActive == true || isInitializingModel || isRunningInference) return

        val metadata = try {
            readDocumentMetadata(uri)
        } catch (failure: Exception) {
            null
        }
        if (metadata == null) {
            modelStatus = "Could not read the selected file name. Choose a .litertlm file from Android Files."
            return
        }

        val (displayName, declaredSizeBytes) = metadata
        val previousState = localModelState
        localModelState = previousState.copy(
            isImporting = true,
            copiedBytes = 0L,
            totalBytes = declaredSizeBytes,
        )
        modelStatus = "Copying the selected model into private app storage and calculating SHA-256..."

        importJob = activityScope.launch {
            var lastUiProgressBytes = 0L
            var lastUiProgressAtMs = SystemClock.elapsedRealtime()
            try {
                val result = runInterruptible(Dispatchers.IO) {
                    modelStore.importModel(
                        sourceUri = uri.toString(),
                        displayName = displayName,
                        declaredSizeBytes = declaredSizeBytes,
                        onProgress = { copiedBytes, totalBytes ->
                            val nowMs = SystemClock.elapsedRealtime()
                            val shouldPost = (totalBytes > 0L && copiedBytes == totalBytes) ||
                                copiedBytes - lastUiProgressBytes >= PROGRESS_UPDATE_BYTES ||
                                nowMs - lastUiProgressAtMs >= PROGRESS_UPDATE_INTERVAL_MS
                            if (shouldPost) {
                                lastUiProgressBytes = copiedBytes
                                lastUiProgressAtMs = nowMs
                                runOnUiThread {
                                    if (localModelState.isImporting) {
                                        localModelState = localModelState.copy(
                                            copiedBytes = copiedBytes,
                                            totalBytes = totalBytes,
                                        )
                                    }
                                }
                            }
                        },
                    )
                }

                if (result.isSuccess) {
                    closeModelRuntime()
                    val stored = checkNotNull(result.model)
                    localModelState = LocalModelUiState(
                        displayName = stored.displayName,
                        sizeBytes = stored.sizeBytes,
                        integrityVerified = true,
                        engineReady = false,
                    )
                    refreshModelStorage()
                    modelStatus = "Import complete. SHA-256 was verified during copying. Initialize LiteRT-LM to test model compatibility."
                } else {
                    localModelState = previousState
                    modelStatus = when (result.error) {
                        null -> "Model import failed."
                        else -> "Model import failed: ${result.error.name}"
                    }
                }
            } catch (cancelled: CancellationException) {
                localModelState = previousState
                modelStatus = "Import cancelled. Any previously active model remains selected."
                throw cancelled
            } catch (failure: Exception) {
                localModelState = previousState
                modelStatus = "Model import failed: ${failure.message ?: failure.javaClass.simpleName}"
            } finally {
                refreshModelStorage()
                importJob = null
            }
        }
    }

    private fun readDocumentMetadata(uri: Uri): Pair<String, Long>? {
        return contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null,
        )?.use { cursor ->
            if (!cursor.moveToFirst()) {
                null
            } else {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                val name = if (nameIndex >= 0) cursor.getString(nameIndex) else null
                val size = if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                    cursor.getLong(sizeIndex)
                } else {
                    -1L
                }
                if (name.isNullOrBlank()) {
                    null
                } else {
                    name to if (size >= 0L) size else
                        com.bochishido.nexus.skydive.model.LocalModelFilePolicy.UNKNOWN_SIZE_BYTES
                }
            }
        }
    }

    private fun initializeLocalModel() {
        if (localModelState.isImporting || isInitializingModel || isRunningInference) return
        if (systemLowMemory) {
            modelStatus = "Android reports low available memory. Close other apps and retry model initialization."
            return
        }
        if (localModelState.displayName.isNullOrBlank()) {
            modelStatus = "Choose and import a .litertlm model first."
            return
        }

        val previousState = localModelState
        isInitializingModel = true
        modelStatus = "Rechecking the complete model SHA-256 before engine initialization..."

        initializationJob = activityScope.launch {
            var candidate: LiteRtMultimodalRuntime? = null
            var integrityVerified = false
            try {
                val stored = withContext(Dispatchers.IO) {
                    val active = modelStore.currentModel()
                        ?: error("No valid active local model was found.")
                    check(modelStore.verifyModelIntegrity()) {
                        "Model SHA-256 verification failed. Re-import the model before using it."
                    }
                    active
                }
                integrityVerified = true
                localModelState = LocalModelUiState(
                    displayName = stored.displayName,
                    sizeBytes = stored.sizeBytes,
                    integrityVerified = true,
                    engineReady = false,
                )

                modelStatus = "Initializing LiteRT-LM Engine and Conversation on the CPU backend. Large models may take time to load..."
                candidate = LiteRtMultimodalRuntime(
                    modelFile = stored.file,
                    cacheDirectory = File(cacheDir, "litertlm"),
                )
                candidate.initialize()

                val previousRuntime = modelRuntime
                modelRuntime = candidate
                runtimeViewModel.runtime = candidate
                candidate = null
                withContext(Dispatchers.IO) {
                    previousRuntime?.close()
                }

                localModelState = localModelState.copy(engineReady = true)
                modelStatus = "LiteRT-LM Engine and Conversation initialized. Run the local text smoke test below to verify actual streamed model output."
            } catch (cancelled: CancellationException) {
                candidate?.let { failedCandidate ->
                    withContext(NonCancellable + Dispatchers.IO) { failedCandidate.close() }
                }
                localModelState = previousState
                modelStatus = "Model initialization cancelled."
                throw cancelled
            } catch (failure: OutOfMemoryError) {
                candidate?.let { failedCandidate ->
                    withContext(NonCancellable + Dispatchers.IO) { failedCandidate.close() }
                }
                localModelState = previousState.copy(
                    integrityVerified = integrityVerified,
                    engineReady = integrityVerified && modelRuntime?.isReady == true,
                )
                modelStatus = "Android ran out of memory while loading this model. The local engine was not marked ready. Close other apps or try a smaller compatible model."
            } catch (failure: Exception) {
                candidate?.let { failedCandidate ->
                    withContext(NonCancellable + Dispatchers.IO) { failedCandidate.close() }
                }
                if (!integrityVerified) {
                    closeModelRuntime()
                }
                localModelState = previousState.copy(
                    integrityVerified = integrityVerified,
                    engineReady = integrityVerified && modelRuntime?.isReady == true,
                )
                modelStatus = "Model initialization failed: ${failure.message ?: failure.javaClass.simpleName}"
            } finally {
                isInitializingModel = false
                initializationJob = null
            }
        }
    }

    private fun runLocalInferenceSmokeTest() {
        if (isRunningInference || inferenceJob?.isActive == true) return

        val runtime = modelRuntime
        if (!localModelState.canStartLiveSession || runtime?.isReady != true) {
            inferenceStatus = "Import the model, verify its SHA-256, and initialize LiteRT-LM before running inference."
            return
        }

        isRunningInference = true
        inferenceOutput = ""
        inferenceStatus = "Sending a text-only diagnostic prompt to the on-device model..."
        val accumulator = LocalInferenceResponseAccumulator()

        inferenceJob = activityScope.launch {
            try {
                runtime.streamText(SMOKE_TEST_PROMPT).collect { message ->
                    accumulator.accept(message)
                    inferenceOutput = accumulator.text
                }

                inferenceStatus = when (accumulator.outcomeAfterNormalCompletion()) {
                    LocalInferenceResponseOutcome.COMPLETE ->
                        "Completed: LiteRT-LM returned model-authored text through the local streaming API."
                    LocalInferenceResponseOutcome.DISPLAY_TRUNCATED ->
                        "Completed: the local model returned text; the display was capped at ${LocalInferenceResponseAccumulator.DEFAULT_MAX_DISPLAY_CHARACTERS} characters."
                    LocalInferenceResponseOutcome.EMPTY_RESPONSE ->
                        "The stream ended normally but contained no model-authored text. This is not counted as a successful inference."
                    LocalInferenceResponseOutcome.INTERRUPTED ->
                        "The local inference stream was interrupted."
                }
            } catch (cancelled: CancellationException) {
                inferenceStatus = "Local inference was cancelled."
                throw cancelled
            } catch (failure: OutOfMemoryError) {
                inferenceStatus = "Android ran out of memory during local inference. The request was stopped; retry only after freeing memory."
            } catch (failure: Exception) {
                inferenceStatus = "Local inference failed: " +
                    (failure.message ?: failure.javaClass.simpleName)
            } finally {
                isRunningInference = false
                inferenceJob = null
            }
        }
    }

    private fun cancelLocalInference() {
        if (inferenceJob?.isActive == true) {
            inferenceStatus = "Cancelling local inference..."
            inferenceJob?.cancel()
        }
    }

    private suspend fun closeModelRuntime() {
        val previousRuntime = modelRuntime
        modelRuntime = null
        if (runtimeViewModel.runtime === previousRuntime) {
            runtimeViewModel.runtime = null
        }
        withContext(NonCancellable + Dispatchers.IO) {
            previousRuntime?.close()
        }
    }

    private fun openExternalUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
        } catch (_: ActivityNotFoundException) {
            modelStatus = "No browser is available to open the model information page."
        }
    }

    private fun getAllocatableModelBytes(): Long {
        val storageManager = getSystemService(StorageManager::class.java) ?: return 0L
        return runCatching {
            storageManager.getAllocatableBytes(storageManager.getUuidForPath(filesDir))
                .coerceAtLeast(0L)
        }.getOrDefault(0L)
    }

    private fun refreshModelStorage() {
        val availableBytes = getAllocatableModelBytes()
        availableModelStorage = if (availableBytes > 0L) {
            String.format(Locale.US, "%.2f GB", availableBytes.toDouble() / 1_000_000_000.0)
        } else {
            "Unavailable"
        }
    }

    private fun refreshDeviceMemory() {
        val manager = getSystemService(ActivityManager::class.java)
        if (manager == null) {
            availableModelMemory = "Unavailable"
            systemLowMemory = false
            return
        }
        val memoryInfo = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(memoryInfo)
        systemLowMemory = memoryInfo.lowMemory
        val availableGb = memoryInfo.availMem.toDouble() / 1_000_000_000.0
        val totalGb = memoryInfo.totalMem.toDouble() / 1_000_000_000.0
        availableModelMemory = String.format(
            Locale.US,
            "%.2f GB available / %.2f GB total%s",
            availableGb,
            totalGb,
            if (memoryInfo.lowMemory) " (system low-memory)" else "",
        )
    }

    private fun refreshAccessibilityState() {
        val manager = getSystemService(ACCESSIBILITY_SERVICE) as AccessibilityManager
        val isEnabled = manager
            .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { service ->
                val info = service.resolveInfo?.serviceInfo
                info?.packageName == packageName &&
                    info.name == SkydiveAccessibilityService::class.java.name
            }

        ExecutionGate.updateAccessibilityEnabled(isEnabled)
        gateState = ExecutionGate.snapshot()
    }

    private companion object {
        const val PROGRESS_UPDATE_BYTES = 8L * 1024L * 1024L
        const val PROGRESS_UPDATE_INTERVAL_MS = 250L
        const val SMOKE_TEST_PROMPT = "Reply with exactly this text and nothing else: NEXUS local inference OK"
        const val GEMMA_MODEL_URL = "https://huggingface.co/google/gemma-3n-E2B-it-litert-lm"
        const val GEMMA_TERMS_URL = "https://ai.google.dev/gemma/terms"
    }
}
