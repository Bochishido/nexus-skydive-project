package com.bochishido.nexus.skydive

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import android.accessibilityservice.AccessibilityServiceInfo
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.bochishido.nexus.skydive.accessibility.SkydiveAccessibilityService
import com.bochishido.nexus.skydive.live.LiveSessionPolicy
import com.bochishido.nexus.skydive.model.LiteRtMultimodalRuntime
import com.bochishido.nexus.skydive.model.LocalModelStore
import com.bochishido.nexus.skydive.model.LocalModelUiState
import com.bochishido.nexus.skydive.model.ModelInputProvider
import com.bochishido.nexus.skydive.runtime.ExecutionGate
import com.bochishido.nexus.skydive.runtime.ExecutionGateSnapshot
import com.bochishido.nexus.skydive.ui.SkydiveDashboard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {
    private var gateState by mutableStateOf(ExecutionGate.snapshot())
    private var localModelState by mutableStateOf(LocalModelUiState())
    private var modelStatus by mutableStateOf("No local model imported. Download a compatible .litertlm file, then select it here.")
    private var isInitializingModel by mutableStateOf(false)
    private var gateSubscription: AutoCloseable? = null

    private lateinit var modelStore: LocalModelStore
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var importJob: Job? = null
    private var initializationJob: Job? = null
    private var modelRuntime: LiteRtMultimodalRuntime? = null

    private val modelPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importModel(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        modelStore = LocalModelStore(
            modelDirectory = File(filesDir, "models"),
            inputProvider = ModelInputProvider { sourceUri ->
                contentResolver.openInputStream(Uri.parse(sourceUri))
            },
        )
        restoreModelMetadata()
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
                isInitializingModel = isInitializingModel,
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
                onPickModel = {
                    if (!localModelState.isImporting && !isInitializingModel) {
                        modelPicker.launch(arrayOf("*/*"))
                    }
                },
                onCancelModelImport = {
                    importJob?.cancel()
                    modelStatus = "Cancelling model import..."
                },
                onInitializeModel = ::initializeLocalModel,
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
        refreshAccessibilityState()
    }

    override fun onDestroy() {
        importJob?.cancel()
        initializationJob?.cancel()
        gateSubscription?.close()
        gateSubscription = null

        val runtimeToClose = modelRuntime
        modelRuntime = null
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runtimeToClose?.close()
        }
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

    private fun importModel(uri: Uri) {
        if (importJob?.isActive == true || isInitializingModel) return

        val metadata = try {
            readDocumentMetadata(uri)
        } catch (failure: Exception) {
            null
        }
        if (metadata == null) {
            modelStatus = "Could not read the selected file name or size. Choose a local .litertlm file from Android Files."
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
            try {
                val result = runInterruptible(Dispatchers.IO) {
                    modelStore.importModel(
                        sourceUri = uri.toString(),
                        displayName = displayName,
                        declaredSizeBytes = declaredSizeBytes,
                        onProgress = { copiedBytes, totalBytes ->
                            runOnUiThread {
                                if (localModelState.isImporting) {
                                    localModelState = localModelState.copy(
                                        copiedBytes = copiedBytes,
                                        totalBytes = totalBytes,
                                    )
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
                if (name.isNullOrBlank() || size < 0L) null else name to size
            }
        }
    }

    private fun initializeLocalModel() {
        if (localModelState.isImporting || isInitializingModel) return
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
                candidate = null
                withContext(Dispatchers.IO) {
                    previousRuntime?.close()
                }

                localModelState = localModelState.copy(engineReady = true)
                modelStatus = "LiteRT-LM Engine and Conversation initialized. Actual text/image/audio inference still needs a separate smoke test."
            } catch (cancelled: CancellationException) {
                candidate?.let { failedCandidate ->
                    withContext(Dispatchers.IO) { failedCandidate.close() }
                }
                localModelState = previousState
                modelStatus = "Model initialization cancelled."
                throw cancelled
            } catch (failure: Exception) {
                candidate?.let { failedCandidate ->
                    withContext(Dispatchers.IO) { failedCandidate.close() }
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

    private suspend fun closeModelRuntime() {
        val previousRuntime = modelRuntime
        modelRuntime = null
        withContext(Dispatchers.IO) {
            previousRuntime?.close()
        }
    }

    private fun openExternalUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: ActivityNotFoundException) {
            modelStatus = "No browser is available to open the model information page."
        }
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
        const val GEMMA_MODEL_URL = "https://huggingface.co/google/gemma-3n-E2B-it-litert-lm"
        const val GEMMA_TERMS_URL = "https://ai.google.dev/gemma/terms"
    }
}
