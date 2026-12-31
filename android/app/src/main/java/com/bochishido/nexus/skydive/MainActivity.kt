package com.bochishido.nexus.skydive

import android.Manifest
import android.app.ActivityManager
import android.content.pm.PackageManager
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.os.SystemClock
import android.os.Handler
import android.os.Looper
import android.os.storage.StorageManager
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.Surface
import android.view.accessibility.AccessibilityManager
import android.accessibilityservice.AccessibilityServiceInfo
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.activity.compose.setContent
import androidx.camera.core.CameraSelector
import androidx.camera.view.PreviewView
import androidx.exifinterface.media.ExifInterface
import androidx.core.net.toUri
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.bochishido.nexus.skydive.accessibility.SkydiveAccessibilityService
import com.bochishido.nexus.skydive.accessibility.ScreenObservationPolicy
import com.bochishido.nexus.skydive.accessibility.ScreenObservationStore
import com.bochishido.nexus.skydive.agent.AgentToolPolicy
import com.bochishido.nexus.skydive.agent.AgentToolProposal
import com.bochishido.nexus.skydive.agent.AgentActionJournal
import com.bochishido.nexus.skydive.agent.AgentActionJournalEntry
import com.bochishido.nexus.skydive.agent.AgentActionJournalStatus
import com.bochishido.nexus.skydive.agent.AgentActionOutcomePolicy
import com.bochishido.nexus.skydive.agent.AgentTaskGraph
import com.bochishido.nexus.skydive.agent.AgentTaskGraphStore
import com.bochishido.nexus.skydive.agent.AgentTaskGraphStoreException
import com.bochishido.nexus.skydive.agent.AgentTaskStatus
import com.bochishido.nexus.skydive.agent.AgentTaskStepStatus
import com.bochishido.nexus.skydive.agent.AgentTaskGraphInput
import com.bochishido.nexus.skydive.agent.AgentTaskStepPlan
import com.bochishido.nexus.skydive.agent.AgentTaskBudget
import com.bochishido.nexus.skydive.agent.AgentApprovalCapabilityStore
import com.bochishido.nexus.skydive.agent.AgentTaskApprovalView
import com.bochishido.nexus.skydive.agent.AgentTaskExecutionCoordinator
import com.bochishido.nexus.skydive.agent.AgentTaskExecutionCoordinatorException
import com.bochishido.nexus.skydive.agent.AgentTaskExecutionResult
import com.bochishido.nexus.skydive.agent.AgentTaskDispatchResult
import com.bochishido.nexus.skydive.agent.AgentTaskExecutionJournal
import com.bochishido.nexus.skydive.agent.AgentTaskExecutionJournalException
import com.bochishido.nexus.skydive.agent.AgentTaskExecutionReceipt
import com.bochishido.nexus.skydive.agent.RegisteredAndroidTaskToolAdapter
import com.bochishido.nexus.skydive.model.ToolResponseInput
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.ToolCall
import kotlinx.coroutines.flow.Flow
import com.bochishido.nexus.skydive.character.CompanionIdentity
import com.bochishido.nexus.skydive.camera.CameraCapturePolicy
import com.bochishido.nexus.skydive.camera.CameraXLiveAnalysisSession
import com.bochishido.nexus.skydive.camera.LatestOnlyLiveVideoFrameBuffer
import com.bochishido.nexus.skydive.camera.LiveVideoFrame
import com.bochishido.nexus.skydive.camera.Yuv420888JpegEncoder
import com.bochishido.nexus.skydive.screen.ScreenCapturePolicy
import com.bochishido.nexus.skydive.screen.ScreenCaptureService
import com.bochishido.nexus.skydive.screen.ScreenFrame
import com.bochishido.nexus.skydive.screen.ScreenFrameDelivery
import com.bochishido.nexus.skydive.chat.ChatHistoryPolicy
import com.bochishido.nexus.skydive.chat.ChatImageAttachmentPolicy
import com.bochishido.nexus.skydive.chat.SkydiveChatHistoryStore
import com.bochishido.nexus.skydive.chat.SkydiveChatMessage
import com.bochishido.nexus.skydive.chat.SkydiveChatRole
import com.bochishido.nexus.skydive.audio.AndroidMicrophoneCapture
import com.bochishido.nexus.skydive.asr.NaraSarAsrPolicy
import com.bochishido.nexus.skydive.asr.NaraSarAsrRuntime
import com.bochishido.nexus.skydive.asr.NaraSarDownloadProgress
import com.bochishido.nexus.skydive.asr.NaraSarModelStore
import com.bochishido.nexus.skydive.audio.BoundedAudioChunkQueue
import com.bochishido.nexus.skydive.audio.AudioCapturePolicy
import com.bochishido.nexus.skydive.audio.AudioPcmWavChunk
import com.bochishido.nexus.skydive.audio.AudioPcmWavChunker
import com.bochishido.nexus.skydive.voice.Pcm16VadWindowBuffer
import com.bochishido.nexus.skydive.voice.SileroVadDownloadProgress
import com.bochishido.nexus.skydive.voice.SileroVadModelCatalog
import com.bochishido.nexus.skydive.voice.SileroVadModelStore
import com.bochishido.nexus.skydive.voice.SileroVadRuntime
import com.bochishido.nexus.skydive.voice.SpeechSegmentWavEncoder
import com.bochishido.nexus.skydive.voice.VoiceActivitySegmenter
import com.bochishido.nexus.skydive.voice.HandsFreeVoiceTurnQueue
import com.bochishido.nexus.skydive.voice.HandsFreeVoiceTurnOffer
import com.bochishido.nexus.skydive.voice.HandsFreeVoiceTranscriptAssembler
import com.bochishido.nexus.skydive.voice.HandsFreeVoiceTranscriptAssembly
import com.bochishido.nexus.skydive.core.CoreApiException
import com.bochishido.nexus.skydive.core.CoreConnectionConfig
import com.bochishido.nexus.skydive.core.CoreEndpointPolicy
import com.bochishido.nexus.skydive.core.NexusCoreApiClient
import com.bochishido.nexus.skydive.core.NexusCoreCredentialStore
import com.bochishido.nexus.skydive.live.LiveSessionPolicy
import com.bochishido.nexus.skydive.model.LiteRtMultimodalRuntime
import com.bochishido.nexus.skydive.model.LocalInferenceResponseAccumulator
import com.bochishido.nexus.skydive.model.LocalInferenceResponseOutcome
import com.bochishido.nexus.skydive.model.LocalModelStore
import com.bochishido.nexus.skydive.model.LocalModelMemoryPolicy
import com.bochishido.nexus.skydive.model.LocalModelOperationPolicy
import com.bochishido.nexus.skydive.model.LocalModelOperationState
import com.bochishido.nexus.skydive.model.RuntimePerformanceSummary
import com.bochishido.nexus.skydive.model.LocalModelUiState
import com.bochishido.nexus.skydive.model.ModelInputProvider
import com.bochishido.nexus.skydive.runtime.ExecutionGate
import com.bochishido.nexus.skydive.runtime.SkydiveRuntimeViewModel
import com.bochishido.nexus.skydive.runtime.ExecutionGateSnapshot
import com.bochishido.nexus.skydive.ui.SkydiveDashboard
import com.bochishido.nexus.skydive.tts.NaraTtsDownloadProgress
import com.bochishido.nexus.skydive.tts.NaraTtsRuntime
import com.bochishido.nexus.skydive.tts.NaraTtsAutoSpeakPolicy
import com.bochishido.nexus.skydive.tts.NaraTtsVoiceCatalog
import com.bochishido.nexus.skydive.tts.NaraTtsVoiceStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.TimeoutException
import java.io.FileOutputStream
import java.util.UUID
import com.bochishido.nexus.skydive.diagnostics.DeviceSelfTestInputs
import com.bochishido.nexus.skydive.diagnostics.DeviceSelfTestReportSerializer
import com.bochishido.nexus.skydive.diagnostics.DeviceSelfTestRunner
import com.bochishido.nexus.skydive.diagnostics.DeviceSelfTestStatus
import com.bochishido.nexus.skydive.diagnostics.GitHubDeviceReportClient
import com.bochishido.nexus.skydive.diagnostics.GitHubDeviceReportException
import com.bochishido.nexus.skydive.diagnostics.GitHubReportCredentialStore
import com.bochishido.nexus.skydive.diagnostics.GitHubReportPolicy
import java.util.Locale

class MainActivity : ComponentActivity() {
    private var gateState by mutableStateOf(ExecutionGate.snapshot())
    private var screenObservationStatus by mutableStateOf(ScreenObservationStore.status(SystemClock.elapsedRealtime()))
    private var screenObservationText by mutableStateOf("")
    private var agentToolStatus by mutableStateOf("No pending local AI tool requests.")
    private var isResolvingAgentTool by mutableStateOf(false)
    private var agentActionJournalEntries by mutableStateOf<List<AgentActionJournalEntry>>(emptyList())
    private var agentTaskGraphs by mutableStateOf<List<AgentTaskGraph>>(emptyList())
    private var agentTaskStorageStatus by mutableStateOf("Local task store is initializing.")
    private var pendingTaskApproval by mutableStateOf<AgentTaskApprovalView?>(null)
    private var isExecutingLocalTask by mutableStateOf(false)
    private var taskExecutionStatus by mutableStateOf("Native task execution is idle. Create and accept a local task to request a one-shot approval.")
    private var agentTaskExecutionReceipts by mutableStateOf<List<AgentTaskExecutionReceipt>>(emptyList())
    private var agentToolApprovalsThisTurn = 0
    private val deniedAgentToolFingerprints = mutableSetOf<String>()
    private var localModelState by mutableStateOf(LocalModelUiState())
    private var modelStatus by mutableStateOf("No local model imported. Download a compatible .litertlm file, then select it here.")
    private var availableModelStorage by mutableStateOf("Checking...")
    private var availableModelMemory by mutableStateOf("Checking...")
    private var systemLowMemory = false
    private var isInitializingModel by mutableStateOf(false)
    private var inferenceStatus by mutableStateOf("No local inference test has run.")
    private var inferenceOutput by mutableStateOf("")
    private var isRunningInference by mutableStateOf(false)
    // Timings from the last separately-run local smoke test. Diagnostics only report these values;
    // they never start another inference request.
    private var lastLocalInferenceSmokeTestAttempted by mutableStateOf(false)
    private var lastLocalInferenceSmokeTestPassed by mutableStateOf(false)
    private var lastLocalInferenceSmokeTestCancelled by mutableStateOf(false)
    private var lastLocalInferenceSmokeTestFailureCode by mutableStateOf<String?>(null)
    private var lastLocalInferenceTotalDurationMs by mutableStateOf<Long?>(null)
    private var lastLocalInferenceFirstTokenDurationMs by mutableStateOf<Long?>(null)
    private var companionName by mutableStateOf(CompanionIdentity.DEFAULT_NAME)
    private var chatDraft by mutableStateOf("")
    private var selectedChatImageUri: Uri? = null
    private var selectedChatImageName by mutableStateOf<String?>(null)
    private var chatStatus by mutableStateOf("Local chat is ready when a compatible model is initialized.")
    private var isSendingChat by mutableStateOf(false)
    private var ttsVoiceId by mutableStateOf("shoon")
    private var ttsVoiceInstalled by mutableStateOf(false)
    private var autoSpeakReplies by mutableStateOf(false)
    private var isDownloadingTtsVoice by mutableStateOf(false)
    private var ttsDownloadStatus by mutableStateOf("Offline speech is not set up. Choose a voice and confirm its one-time download.")
    private var ttsDownloadProgress by mutableStateOf("")
    private var ttsActiveMessageId by mutableStateOf<String?>(null)

    private var audioCaptureStatus by mutableStateOf("Microphone is off. Audio is never captured unless you explicitly start it.")
    private var isCapturingAudio by mutableStateOf(false)
    private var audioFramesCaptured by mutableLongStateOf(0L)
    private var audioSignalLevel by mutableFloatStateOf(0f)
    private var audioStopRequested = false
    private var flushPartialAudioOnStop = false
    private var cloudAudioTranscriptionEnabled by mutableStateOf(false)
    private var isCheckingAudioTranscription by mutableStateOf(false)
    private var audioTranscriptionStatus by mutableStateOf("Cloud transcription is off. Audio stays on this phone.")
    private var audioTranscriptOutput by mutableStateOf("")
    private var audioChunksDropped by mutableLongStateOf(0L)
    private var audioChunker: AudioPcmWavChunker? = null
    // Keep at most one completed offline chunk behind the active decode. This bounds queued PCM to 320 KiB.
    private val offlineAudioChunkQueue = BoundedAudioChunkQueue<AudioPcmWavChunk>(MAX_PENDING_OFFLINE_ASR_CHUNKS)
    private var naraSarInstalled by mutableStateOf(false)
    private var isDownloadingNaraSar by mutableStateOf(false)
    private var naraSarDownloadStatus by mutableStateOf("Offline Burmese/English recognition is not installed. Download it once to use it without cloud transcription.")
    private var naraSarDownloadProgress by mutableStateOf("")
    private var offlineAudioTranscriptionEnabled by mutableStateOf(false)
    private var naraSarModelStore: NaraSarModelStore? = null
    private var naraSarRuntime: NaraSarAsrRuntime? = null
    private var naraSarDownloadJob: Job? = null
    private var sileroVadInstalled by mutableStateOf(false)
    private var isDownloadingSileroVad by mutableStateOf(false)
    private var sileroVadDownloadStatus by mutableStateOf("Not installed. Optional one-time download is about 1.25 MB.")
    private var sileroVadDownloadProgress by mutableStateOf("")
    private var handsFreeVadEnabled by mutableStateOf(false)
    private var handsFreeConversationEnabled by mutableStateOf(false)
    private var microphoneForegroundServiceActive = false
    private var microphoneForegroundServiceRequested = false
    private var voiceActivityStatus by mutableStateOf("Voice activity detection is off.")
    private val handsFreeVoiceTurnQueue = HandsFreeVoiceTurnQueue()
    private val handsFreeVoiceTranscriptAssembler = HandsFreeVoiceTranscriptAssembler()
    private var handsFreeVoiceTurnJob: Job? = null
    private var sileroVadModelStore: SileroVadModelStore? = null
    private var sileroVadRuntime: SileroVadRuntime? = null
    private var sileroVadDownloadJob: Job? = null

    private var screenShareStatus by mutableStateOf("Screen sharing is off. Android will ask before every capture session.")
    private var isScreenSharing by mutableStateOf(false)
    private var screenShareStartedWithMicrophone = false
    private var isScreenShareConsentPending = false
    private var hasLatestScreenFrame by mutableStateOf(false)
    private var screenAnalysisStatus by mutableStateOf("No shared screen frame has been analyzed.")
    private var screenAnalysisOutput by mutableStateOf("")
    private var latestScreenFrame: ScreenFrame? = null
    private var screenFrameCollectorJob: Job? = null
    private var screenAnalysisJob: Job? = null
    private var screenShareReceiverRegistered = false
    private val screenShareStatusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: Intent?) {
            if (intent?.action != ScreenCaptureService.ACTION_STATUS_CHANGED) return
            val active = intent.getBooleanExtra(ScreenCaptureService.EXTRA_ACTIVE, false)
            val microphoneActive = intent.getBooleanExtra(ScreenCaptureService.EXTRA_MICROPHONE_ACTIVE, false)
            val microphoneWasActive = intent.getBooleanExtra(ScreenCaptureService.EXTRA_MICROPHONE_WAS_ACTIVE, false)
            microphoneForegroundServiceActive = microphoneActive
            if (!microphoneActive && microphoneWasActive) microphoneForegroundServiceRequested = false
            isScreenSharing = active
            screenShareStartedWithMicrophone = active && microphoneActive
            if (active && isCapturingAudio && !microphoneActive) {
                stopMicrophoneCapture(flushPartial = false)
                audioCaptureStatus = "Screen sharing started without a microphone foreground-service session. Voice capture was stopped."
            }
            screenShareStatus = intent.getStringExtra(ScreenCaptureService.EXTRA_STATUS)
                ?: if (active) "Screen sharing active." else "Screen sharing stopped."
            if (active) {
                startScreenFrameCollector()
            } else {
                screenFrameCollectorJob?.cancel()
                screenFrameCollectorJob = null
                latestScreenFrame?.close()
                latestScreenFrame = null
                hasLatestScreenFrame = false
                ScreenFrameDelivery.clearPending()
                if (isCapturingAudio && microphoneWasActive && !microphoneActive) {
                    stopMicrophoneCapture(flushPartial = false)
                    audioCaptureStatus = "The foreground microphone session stopped. Audio capture was stopped as well."
                } else if (isCapturingAudio && !microphoneActive &&
                    !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                ) {
                    stopMicrophoneCapture(flushPartial = false)
                }
            }
        }
    }

    private var cameraStatus by mutableStateOf("Camera is off. No image is captured unless you explicitly start the camera.")
    private var cameraLensFacing by mutableStateOf(CameraSelector.LENS_FACING_BACK)
    private var isCameraActive by mutableStateOf(false)
    private var isCapturingCameraImage by mutableStateOf(false)
    private var isAnalyzingCameraImage by mutableStateOf(false)
    private var cameraAnalysisStatus by mutableStateOf("Local camera analysis is idle.")
    private var cameraAnalysisOutput by mutableStateOf("")
    private var cameraPreviewView: PreviewView? = null
    private var cameraFrameBuffer: LatestOnlyLiveVideoFrameBuffer? = null
    private var hasLatestCameraFrame by mutableStateOf(false)
    private var cameraSession: CameraXLiveAnalysisSession? = null
    private var cameraImageJob: Job? = null
    private var chatJob: Job? = null
    private lateinit var chatHistoryStore: SkydiveChatHistoryStore
    private lateinit var ttsVoiceStore: NaraTtsVoiceStore
    private var ttsRuntime: NaraTtsRuntime? = null
    private var ttsDownloadJob: Job? = null
    private var ttsJob: Job? = null

    private var coreEndpointInput by mutableStateOf("")
    private var coreTokenInput by mutableStateOf("")
    private var hasSavedCoreCredentials by mutableStateOf(false)
    private var coreConnectionStatus by mutableStateOf("Not configured")
    private var deviceSelfTestStatus by mutableStateOf("Not run")
    private var deviceSelfTestSummary by mutableStateOf("Check app identity, private storage, Keystore and device resource state. No media or network access is performed.")
    private var deviceSelfTestReportText by mutableStateOf("")
    private var isRunningDeviceSelfTest by mutableStateOf(false)
    private var githubReportTokenInput by mutableStateOf("")
    private var hasSavedGitHubReportToken by mutableStateOf(false)
    private var githubReportCredentialStatus by mutableStateOf("No upload token saved. Reports remain private on this phone.")
    private var githubReportUploadStatus by mutableStateOf("Not uploaded")
    private var githubReportUploadUrl by mutableStateOf("")
    private var isSavingGitHubReportToken by mutableStateOf(false)
    private var isUploadingGitHubReport by mutableStateOf(false)
    private var coreConnectionReady by mutableStateOf(false)
    private var isTestingCoreConnection by mutableStateOf(false)
    private var planObjective by mutableStateOf("")
    private var planStatus by mutableStateOf("Connect NEXUS Core to create a cloud task proposal.")
    private var planOutput by mutableStateOf("")
    private var isSubmittingPlan by mutableStateOf(false)
    private var savedCoreConfig: CoreConnectionConfig? = null
    private var gateSubscription: AutoCloseable? = null

    private val microphonePermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                beginMicrophoneCapture()
            } else {
                isCapturingAudio = false
                audioCaptureStatus = "Microphone permission denied. No audio is captured."
            }
        }

    private val screenCaptureLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            isScreenShareConsentPending = false
            val resultData = result.data
            if (result.resultCode == RESULT_OK && resultData != null) {
                try {
                    isScreenSharing = true
                    screenShareStartedWithMicrophone =
                        isCapturingAudio &&
                        checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    startForegroundService(
                        ScreenCaptureService.startIntent(
                            this,
                            result.resultCode,
                            resultData,
                            microphoneActive = screenShareStartedWithMicrophone,
                        ),
                    )
                    screenShareStatus = "Starting Android screen sharing…"
                } catch (failure: Exception) {
                    isScreenSharing = false
                    screenShareStartedWithMicrophone = false
                    screenShareStatus = "Could not start screen sharing: ${failure.message ?: failure.javaClass.simpleName}"
                }
            } else {
                isScreenSharing = false
                screenShareStartedWithMicrophone = false
                startService(ScreenCaptureService.stopIntent(this))
                screenShareStatus = "Screen sharing was not approved. Nothing is being captured."
            }
        }

    private val cameraPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                isCameraActive = true
                cameraStatus = "Camera permission granted. Opening the back camera…"
                bindCameraPreviewIfReady()
            } else {
                isCameraActive = false
                cameraStatus = "Camera permission denied. No image was captured."
            }
        }

    private lateinit var modelStore: LocalModelStore
    private lateinit var runtimeViewModel: SkydiveRuntimeViewModel
    private lateinit var coreCredentialStore: NexusCoreCredentialStore
    private lateinit var githubReportCredentialStore: GitHubReportCredentialStore
    private lateinit var agentActionJournal: AgentActionJournal
    private lateinit var agentTaskGraphStore: AgentTaskGraphStore
    private lateinit var agentTaskExecutionCoordinator: AgentTaskExecutionCoordinator
    private lateinit var agentTaskExecutionJournal: AgentTaskExecutionJournal
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val nativeCleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var naraSarCleanupJob: Job? = null
    private var importJob: Job? = null
    private var initializationJob: Job? = null
    private var inferenceJob: Job? = null
    private var coreConnectionJob: Job? = null
    private var planJob: Job? = null
    private var audioCaptureJob: Job? = null
    private var audioTranscriptionJob: Job? = null
    private var audioTranscriptionCheckJob: Job? = null
    private var modelRuntime: LiteRtMultimodalRuntime? = null


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        registerScreenShareStatusReceiver()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        runtimeViewModel = ViewModelProvider(this)[SkydiveRuntimeViewModel::class.java]
        modelRuntime = runtimeViewModel.runtime
        agentActionJournal = AgentActionJournal(File(filesDir, "activity/agent-actions.v1.json"))
        agentTaskGraphStore = AgentTaskGraphStore(File(filesDir, "agent/tasks.v1.json"))
        agentTaskExecutionJournal = AgentTaskExecutionJournal(File(filesDir, "agent/task-execution-receipts.v1.json"))
        agentTaskExecutionCoordinator = AgentTaskExecutionCoordinator(
            taskStore = agentTaskGraphStore,
            capabilityStore = AgentApprovalCapabilityStore(File(filesDir, "agent/approvals.v1.json")),
            executionJournal = agentTaskExecutionJournal,
            gateSnapshot = { ExecutionGate.snapshot() },
            adapter = object : RegisteredAndroidTaskToolAdapter {
                override fun dispatch(
                    step: com.bochishido.nexus.skydive.agent.AgentTaskStep,
                ): AgentTaskDispatchResult =
                    dispatchNativeTaskStep(step, ExecutionGate.snapshot().dispatchEpoch)

                override fun dispatch(
                    step: com.bochishido.nexus.skydive.agent.AgentTaskStep,
                    dispatchEpoch: Long,
                ): AgentTaskDispatchResult =
                    dispatchNativeTaskStep(step, dispatchEpoch)
            },
        )
        pendingTaskApproval = agentTaskExecutionCoordinator.pendingApproval()
        activityScope.launch {
            try {
                val taskSnapshot = withContext(Dispatchers.IO) {
                    agentTaskGraphStore.recoverAfterProcessRestart(System.currentTimeMillis())
                }
                agentTaskGraphs = taskSnapshot
                try {
                    agentTaskExecutionReceipts = withContext(Dispatchers.IO) {
                        agentTaskExecutionJournal.records()
                    }
                } catch (failure: AgentTaskExecutionJournalException) {
                    agentTaskExecutionReceipts = emptyList()
                    taskExecutionStatus = "Execution receipts unavailable (${failure.code}); no result was inferred."
                }
                val unknownTasks = taskSnapshot.count { graph ->
                    graph.status == AgentTaskStatus.OUTCOME_UNKNOWN ||
                        graph.steps.any { it.status == AgentTaskStepStatus.OUTCOME_UNKNOWN }
                }
                agentTaskStorageStatus = when {
                    unknownTasks > 0 ->
                        "${unknownTasks} task(s) have an uncertain action outcome. No action was replayed; reconcile them manually."
                    taskSnapshot.isEmpty() ->
                        "App-private task storage is ready. No native task graphs have been accepted yet."
                    else ->
                        "Loaded ${taskSnapshot.size} durable local task record(s). No task was resumed automatically."
                }
            } catch (failure: AgentTaskGraphStoreException) {
                agentTaskGraphs = emptyList()
                agentTaskStorageStatus =
                    "Local task storage is unavailable (${failure.code}). The existing snapshot was preserved; no task was loaded."
            } catch (_: Exception) {
                agentTaskGraphs = emptyList()
                agentTaskStorageStatus =
                    "Local task storage could not be recovered. The existing snapshot was not replaced."
            }

            val preservedApprovalId = runtimeViewModel.pendingAgentToolProposal?.approvalId
            agentActionJournalEntries = withContext(Dispatchers.IO) {
                agentActionJournal.recoverInterrupted(System.currentTimeMillis(), preservedApprovalId)
            }
            if (agentActionJournalEntries.any {
                it.status == AgentActionJournalStatus.OUTCOME_UNKNOWN ||
                    it.status == AgentActionJournalStatus.CANCELLED_AFTER_RESTART
            }) {
                agentToolStatus = "An interrupted tool request was reconciled. No action was replayed; check any target app manually."
            }
        }
        activityScope.launch {
            val savedDiagnostic = withContext(Dispatchers.IO) {
                readPersistedDeviceSelfTestReport()
            }
            if (savedDiagnostic != null) {
                deviceSelfTestReportText = savedDiagnostic
                deviceSelfTestStatus = "Saved report ready"
                deviceSelfTestSummary =
                    "Restored the latest diagnostic report from app-private storage. Review it before choosing a share destination."
            }
        }
        companionName = getSharedPreferences(COMPANION_PREFERENCES, MODE_PRIVATE)
            .getString(COMPANION_NAME_KEY, CompanionIdentity.DEFAULT_NAME)
            ?.takeIf(CompanionIdentity::isValidName)
            ?: CompanionIdentity.DEFAULT_NAME
        chatHistoryStore = SkydiveChatHistoryStore(File(filesDir, "chat/history.v1"))
        runtimeViewModel.restoreChatMessages(chatHistoryStore.read())
        if (runtimeViewModel.pendingAgentToolProposal == null) {
            val interruptedApproval = runtimeViewModel.chatMessages.lastOrNull()
                ?.takeIf { it.role != SkydiveChatRole.USER && it.text.startsWith("Approval required:") }
            if (interruptedApproval != null) {
                runtimeViewModel.updateChatMessage(
                    interruptedApproval.id,
                    "The previous tool request was interrupted by a process restart. Its outcome may be unknown; NEXUS will not replay it. Check the target app before asking again.",
                )
                chatStatus = "A pending approval was safely cancelled after process restart."
            }
        }
        ttsVoiceId = getSharedPreferences(TTS_PREFERENCES, MODE_PRIVATE)
            .getString(TTS_VOICE_KEY, "shoon")
            ?.takeIf { NaraTtsVoiceCatalog.find(it) != null }
            ?: "shoon"
        autoSpeakReplies = getSharedPreferences(TTS_PREFERENCES, MODE_PRIVATE)
            .getBoolean(AUTO_SPEAK_KEY, false)
        ttsVoiceStore = NaraTtsVoiceStore(
            root = File(filesDir, "tts/nara/voices"),
            usableBytesProvider = ::getAllocatableModelBytes,
        )
        naraSarModelStore = NaraSarModelStore(
            directory = File(filesDir, "asr/nara-sar"),
            usableBytesProvider = ::getAllocatableModelBytes,
        )
        sileroVadModelStore = SileroVadModelStore(
            directory = File(filesDir, "vad/silero-vad"),
            usableBytesProvider = ::getAllocatableModelBytes,
        )
        handsFreeVadEnabled = getSharedPreferences(VOICE_PREFERENCES, MODE_PRIVATE)
            .getBoolean(HANDS_FREE_VAD_KEY, false)
        handsFreeConversationEnabled = getSharedPreferences(VOICE_PREFERENCES, MODE_PRIVATE)
            .getBoolean(HANDS_FREE_CONVERSATION_KEY, false)
        offlineAudioTranscriptionEnabled = getSharedPreferences(VOICE_PREFERENCES, MODE_PRIVATE)
            .getBoolean(OFFLINE_AUDIO_TRANSCRIPTION_KEY, false)
        activityScope.launch {
            val store = sileroVadModelStore
            val installed = withContext(Dispatchers.IO) { store?.verifyInstalled() == true }
            sileroVadInstalled = installed
            sileroVadDownloadStatus = if (installed) {
                "Silero VAD v6.3 is installed and checksum-verified."
            } else {
                "Not installed. Optional one-time download is about 1.25 MB; no weights are bundled in the APK."
            }
            if (!installed && (handsFreeVadEnabled || handsFreeConversationEnabled)) {
                handsFreeVadEnabled = false
                handsFreeConversationEnabled = false
                getSharedPreferences(VOICE_PREFERENCES, MODE_PRIVATE)
                    .edit()
                    .putBoolean(HANDS_FREE_VAD_KEY, false)
                    .putBoolean(HANDS_FREE_CONVERSATION_KEY, false)
                    .apply()
            }
        }
        activityScope.launch {
            val installed = withContext(Dispatchers.IO) {
                naraSarModelStore?.isInstalled() == true
            }
            naraSarInstalled = installed
            if (!installed && offlineAudioTranscriptionEnabled) {
                offlineAudioTranscriptionEnabled = false
                getSharedPreferences(VOICE_PREFERENCES, MODE_PRIVATE)
                    .edit()
                    .putBoolean(OFFLINE_AUDIO_TRANSCRIPTION_KEY, false)
                    .apply()
            }
            naraSarDownloadStatus = if (installed) {
                "Nara SAR is installed. Recognition runs offline on this phone; transcripts are placed in the editable chat draft."
            } else {
                "Not installed. The one-time download is approximately 450 MB; no model weights are bundled in the APK."
            }
            if (!installed && (handsFreeVadEnabled || handsFreeConversationEnabled)) {
                handsFreeVadEnabled = false
                handsFreeConversationEnabled = false
                getSharedPreferences(VOICE_PREFERENCES, MODE_PRIVATE)
                    .edit()
                    .putBoolean(HANDS_FREE_VAD_KEY, false)
                    .putBoolean(HANDS_FREE_CONVERSATION_KEY, false)
                    .apply()
                voiceActivityStatus = "Hands-free turns were disabled because the offline Nara SAR model is unavailable."
            }
        }
        activityScope.launch {
            val selectedVoice = ttsVoiceId
            val installed = withContext(Dispatchers.IO) { ttsVoiceStore.verifyVoice(selectedVoice) }
            if (selectedVoice == ttsVoiceId) {
                ttsVoiceInstalled = installed
                ttsDownloadStatus = if (installed) {
                    "Offline voice ready. Speech is synthesized locally on this phone."
                } else {
                    if (handsFreeConversationEnabled) {
                        handsFreeConversationEnabled = false
                        getSharedPreferences(VOICE_PREFERENCES, MODE_PRIVATE)
                            .edit()
                            .putBoolean(HANDS_FREE_CONVERSATION_KEY, false)
                            .apply()
                        voiceActivityStatus = "Hands-free conversation was disabled because the selected offline voice is unavailable."
                    }
                    "Offline speech is not set up. Choose a voice and confirm its one-time download."
                }
            }
        }
        if (runtimeViewModel.chatMessages.isNotEmpty()) {
            chatStatus = "Previous chat restored. The local model will use recent transcript context for this session."
        }
        coreCredentialStore = NexusCoreCredentialStore(applicationContext)
        githubReportCredentialStore = GitHubReportCredentialStore(applicationContext)
        restoreCoreCredentials()
        activityScope.launch {
            val restored = withContext(Dispatchers.IO) {
                githubReportCredentialStore.load() != null
            }
            hasSavedGitHubReportToken = restored
            githubReportCredentialStatus = if (restored) {
                "Fine-grained token encrypted with Android Keystore. Repository identity can be checked before upload."
            } else {
                "No upload token saved. Reports remain private on this phone."
            }
        }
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
        cleanupStaleCameraFiles()
        refreshAccessibilityState()

        gateSubscription = ExecutionGate.observe { snapshot ->
            runOnUiThread {
                gateState = snapshot
            }
        }

        setContent {
            SkydiveDashboard(
                companionName = companionName,
                onCompanionNameChange = ::updateCompanionName,
                chatMessages = runtimeViewModel.chatMessages,
                chatDraft = chatDraft,
                chatStatus = chatStatus,
                isSendingChat = isSendingChat,
                chatImageName = selectedChatImageName,
                onChatImageSelected = ::selectChatImage,
                onClearChatImage = ::clearChatImage,
                onChatDraftChange = { chatDraft = ChatHistoryPolicy.boundedText(it, 4_000) },
                onSendChat = ::sendChatMessage,
                onCancelChat = ::cancelChatMessage,
                ttsVoiceId = ttsVoiceId,
                ttsVoiceInstalled = ttsVoiceInstalled,
                autoSpeakReplies = autoSpeakReplies,
                onAutoSpeakRepliesChange = ::updateAutoSpeakReplies,
                isDownloadingTtsVoice = isDownloadingTtsVoice,
                ttsDownloadStatus = ttsDownloadStatus,
                ttsDownloadProgress = ttsDownloadProgress,
                ttsActiveMessageId = ttsActiveMessageId,
                onDownloadTtsVoice = ::downloadTtsVoice,
                onSpeakMessage = ::speakChatMessage,
                onStopSpeech = ::stopTtsPlayback,
                gate = gateState,
                screenObservationStatus = screenObservationStatus,
                screenObservationText = screenObservationText,
                pendingAgentTool = runtimeViewModel.pendingAgentToolProposal,
                isResolvingAgentTool = isResolvingAgentTool,
                agentActionJournalEntries = agentActionJournalEntries,
                agentToolStatus = agentToolStatus,
                localModel = localModelState,
                modelStatus = modelStatus,
                availableModelStorage = availableModelStorage,
                availableModelMemory = availableModelMemory,
                isInitializingModel = isInitializingModel,
                inferenceStatus = inferenceStatus,
                inferenceOutput = inferenceOutput,
                isRunningInference = isRunningInference,
                audioCaptureStatus = audioCaptureStatus,
                isCapturingAudio = isCapturingAudio,
                audioFramesCaptured = audioFramesCaptured,
                audioSignalLevel = audioSignalLevel,
                cloudAudioTranscriptionEnabled = cloudAudioTranscriptionEnabled,
                isCheckingAudioTranscription = isCheckingAudioTranscription,
                audioTranscriptionStatus = audioTranscriptionStatus,
                audioTranscriptOutput = audioTranscriptOutput,
                audioChunksDropped = audioChunksDropped,
                naraSarInstalled = naraSarInstalled,
                isDownloadingNaraSar = isDownloadingNaraSar,
                naraSarDownloadStatus = naraSarDownloadStatus,
                naraSarDownloadProgress = naraSarDownloadProgress,
                sileroVadInstalled = sileroVadInstalled,
                isDownloadingSileroVad = isDownloadingSileroVad,
                sileroVadDownloadStatus = sileroVadDownloadStatus,
                sileroVadDownloadProgress = sileroVadDownloadProgress,
                handsFreeVadEnabled = handsFreeVadEnabled,
                handsFreeConversationEnabled = handsFreeConversationEnabled,
                voiceActivityStatus = voiceActivityStatus,
                onDownloadSileroVad = ::downloadSileroVad,
                onSetHandsFreeVadEnabled = ::updateHandsFreeVadEnabled,
                onSetHandsFreeConversationEnabled = ::updateHandsFreeConversationEnabled,
                offlineAudioTranscriptionEnabled = offlineAudioTranscriptionEnabled,
                onSetOfflineAudioTranscriptionEnabled = ::updateOfflineAudioTranscriptionEnabled,
                onDownloadNaraSar = ::downloadNaraSar,
                onSetCloudAudioTranscriptionEnabled = ::updateCloudAudioTranscriptionEnabled,
                onStartMicrophoneCapture = ::startMicrophoneCapture,
                onStopMicrophoneCapture = ::stopMicrophoneCapture,
                screenShareStatus = screenShareStatus,
                isScreenSharing = isScreenSharing,
                onStartScreenSharing = ::startScreenSharing,
                onStopScreenSharing = ::stopScreenSharing,
                hasLatestScreenFrame = hasLatestScreenFrame,
                screenAnalysisStatus = screenAnalysisStatus,
                screenAnalysisOutput = screenAnalysisOutput,
                onAnalyzeLatestScreen = ::analyzeLatestScreenFrame,
                cameraStatus = cameraStatus,
                cameraFacingLabel = if (cameraLensFacing == CameraSelector.LENS_FACING_FRONT) "FRONT" else "BACK",
                isCameraActive = isCameraActive,
                hasLatestCameraFrame = hasLatestCameraFrame,
                isCapturingCameraImage = isCapturingCameraImage,
                isAnalyzingCameraImage = isAnalyzingCameraImage,
                cameraAnalysisStatus = cameraAnalysisStatus,
                cameraAnalysisOutput = cameraAnalysisOutput,
                onCameraPreviewViewChanged = ::onCameraPreviewViewChanged,
                onStartCamera = ::startCameraCapture,
                onToggleCameraFacing = ::toggleCameraFacing,
                onStopCamera = ::stopCameraCapture,
                onCaptureAndAnalyzeCameraImage = ::captureAndAnalyzeCameraImage,
                onCancelCameraAnalysis = ::cancelCameraAnalysis,
                onOpenAccessibilitySettings = {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                },
                onArmGate = {
                    ExecutionGate.armSession()
                    gateState = ExecutionGate.snapshot()
                },
                onEmergencyStop = ::requestNativeEmergencyStop,
                onRequestScreenObservation = ::requestOneShotScreenObservation,
                onClearScreenObservation = ::clearScreenObservation,
                onUseScreenObservation = ::prepareScreenObservationForLocalChat,
                onApproveAgentTool = ::approvePendingAgentTool,
                onDenyAgentTool = ::denyPendingAgentTool,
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
                coreEndpoint = coreEndpointInput,
                coreTokenInput = coreTokenInput,
                hasSavedCoreCredentials = hasSavedCoreCredentials,
                coreConnectionStatus = coreConnectionStatus,
                coreConnectionReady = coreConnectionReady,
                isTestingCoreConnection = isTestingCoreConnection,
                onCoreEndpointChange = { coreEndpointInput = it },
                onCoreTokenChange = { coreTokenInput = it },
                onSaveCoreSettings = ::saveCoreSettings,
                onTestCoreConnection = ::testCoreConnection,
                onClearCoreSettings = ::clearCoreSettings,
                planObjective = planObjective,
                planStatus = planStatus,
                planOutput = planOutput,
                isSubmittingPlan = isSubmittingPlan,
                agentTaskGraphs = agentTaskGraphs,
                agentTaskStorageStatus = agentTaskStorageStatus,
                pendingTaskApproval = pendingTaskApproval,
                isExecutingTask = isExecutingLocalTask,
                taskExecutionStatus = taskExecutionStatus,
                taskExecutionReceipts = agentTaskExecutionReceipts,
                onCreateLocalTask = ::createNativeLocalTask,
                onAcceptLocalTask = ::acceptNativeLocalTask,
                onRequestTaskApproval = ::requestNativeTaskApproval,
                onApproveTaskStep = ::approveNativeTaskStep,
                onDenyTaskStep = ::denyNativeTaskStep,
                onPauseLocalTask = ::pauseNativeLocalTask,
                onResumeLocalTask = ::resumeNativeLocalTask,
                onCancelLocalTask = ::cancelNativeLocalTask,
                onPlanObjectiveChange = { planObjective = it.take(4_000) },
                onCreatePlan = ::createCorePlan,
                deviceSelfTestStatus = deviceSelfTestStatus,
                deviceSelfTestSummary = deviceSelfTestSummary,
                deviceSelfTestReportPreview = deviceSelfTestReportText,
                isRunningDeviceSelfTest = isRunningDeviceSelfTest,
                hasDeviceSelfTestReport = deviceSelfTestReportText.isNotBlank(),
                onRunDeviceSelfTest = ::runDeviceSelfTest,
                onShareDeviceSelfTestReport = ::shareDeviceSelfTestReport,
                githubReportTokenInput = githubReportTokenInput,
                hasSavedGitHubReportToken = hasSavedGitHubReportToken,
                githubReportCredentialStatus = githubReportCredentialStatus,
                githubReportUploadStatus = githubReportUploadStatus,
                githubReportUploadUrl = githubReportUploadUrl,
                isSavingGitHubReportToken = isSavingGitHubReportToken,
                isUploadingGitHubReport = isUploadingGitHubReport,
                onGitHubReportTokenChange = { githubReportTokenInput = it.take(GitHubReportPolicy.MAX_TOKEN_CHARACTERS) },
                onSaveGitHubReportToken = ::saveGitHubReportToken,
                onForgetGitHubReportToken = ::forgetGitHubReportToken,
                onUploadDeviceSelfTestReport = ::uploadDeviceSelfTestReport,
            )
        }
    }

    override fun onResume() {
        super.onResume()
        refreshModelStorage()
        refreshDeviceMemory()
        refreshAccessibilityState()
        refreshScreenObservationUi()
    }

    private fun requestOneShotScreenObservation() {
        if (!gateState.serviceConnected || !gateState.accessibilityEnabled) {
            screenObservationStatus = "Enable and connect the NEXUS accessibility service first."
            return
        }
        val accepted = ScreenObservationStore.requestOneShot(SystemClock.elapsedRealtime())
        refreshScreenObservationUi()
        if (!accepted) screenObservationStatus = ScreenObservationStore.status(SystemClock.elapsedRealtime())
    }

    private fun clearScreenObservation() {
        ScreenObservationStore.clear()
        refreshScreenObservationUi()
    }

    private fun refreshScreenObservationUi() {
        val now = SystemClock.elapsedRealtime()
        screenObservationStatus = ScreenObservationStore.status(now)
        screenObservationText = ScreenObservationStore.latest(now)
            ?.let(ScreenObservationPolicy::formatForDisplay).orEmpty()
    }

    private fun prepareScreenObservationForLocalChat() {
        val latest = ScreenObservationStore.latest(SystemClock.elapsedRealtime())
        if (latest == null) {
            refreshScreenObservationUi()
            screenObservationStatus = "No current observation is available. Capture another app first."
            return
        }
        chatDraft = ScreenObservationPolicy.formatForLocalChat(latest).take(3_900)
        chatStatus = "Screen context prepared as a draft. Review it in Chat before pressing Send."
        screenObservationStatus = "Prepared a local-chat draft. Nothing has been sent."
    }
    private enum class AgentTurnOutcome { COMPLETED, AWAITING_APPROVAL, BLOCKED }

    private fun toolFingerprint(proposal: AgentToolProposal): String =
        proposal.name + ":" + proposal.arguments.toSortedMap().entries.joinToString("|") {
            "${it.key}=${it.value}"
        }

    /**
     * LiteRT-LM automatic tool execution is disabled. Every ToolCall is
     * revalidated here; supported calls become one approval card at a time.
     */
    private suspend fun collectAgentTurn(
        runtime: LiteRtMultimodalRuntime,
        startingFlow: Flow<Message>,
        responseId: String,
        accumulator: LocalInferenceResponseAccumulator,
        onFirstReadableText: (() -> Unit)? = null,
    ): AgentTurnOutcome {
        var activeFlow = startingFlow
        var rejectedRounds = 0
        while (true) {
            val calls = mutableListOf<ToolCall>()
            activeFlow.collect { message ->
                if (message.toolCalls.isNotEmpty()) {
                    calls.addAll(message.toolCalls)
                } else {
                    val wasBlank = accumulator.text.isBlank()
                    accumulator.accept(message)
                    if (wasBlank && accumulator.text.isNotBlank()) onFirstReadableText?.invoke()
                    if (accumulator.text.isNotBlank()) {
                        runtimeViewModel.updateChatMessage(responseId, accumulator.text)
                    }
                }
            }
            if (calls.isEmpty()) return AgentTurnOutcome.COMPLETED

            if (calls.size > MAX_AGENT_TOOL_BATCH_SIZE) {
                runtime.resetConversation()
                runtimeViewModel.markChatContextNeedsRestore()
                runtimeViewModel.updateChatMessage(
                    responseId,
                    "NEXUS rejected an oversized tool batch. No tool was executed.",
                )
                agentToolStatus = "Oversized tool batch rejected and the local conversation was safely reset."
                return AgentTurnOutcome.BLOCKED
            }

            val proposal = calls.singleOrNull()?.let { AgentToolPolicy.parse(it.name, it.arguments) }
            val proposalWasDenied = proposal?.let { deniedAgentToolFingerprints.contains(toolFingerprint(it)) } == true
            if (proposal != null && !proposalWasDenied &&
                agentToolApprovalsThisTurn < AgentToolPolicy.MAX_TOOL_APPROVALS_PER_TURN
            ) {
                agentActionJournalEntries = withContext(Dispatchers.IO) {
                    agentActionJournal.append(
                        proposal.approvalId,
                        proposal.name,
                        proposal.arguments["package_name"],
                        AgentActionJournalStatus.PROPOSED,
                        System.currentTimeMillis(),
                    )
                }
                agentToolApprovalsThisTurn += 1
                runtimeViewModel.setPendingAgentTool(proposal, responseId)
                runtimeViewModel.markChatContextHydrated()
                agentToolStatus = "Waiting for your decision. No tool action has run."
                runtimeViewModel.updateChatMessage(
                    responseId,
                    "Approval required: ${proposal.title}. Nothing has been executed.",
                )
                return AgentTurnOutcome.AWAITING_APPROVAL
            }

            val denial = when {
                calls.size > 1 ->
                    "NEXUS rejected this multi-tool batch. One tool request at a time is allowed. No action was executed."
                proposal == null ->
                    "NEXUS rejected this unsupported or malformed tool request. No action was executed."
                proposalWasDenied ->
                    "The user already rejected this exact request. Do not repeat it. No action was executed."
                else ->
                    "NEXUS reached its four-proposal limit for this turn. No further tool action was executed."
            }
            if (rejectedRounds >= MAX_REJECTED_AGENT_TOOL_ROUNDS) {
                runtime.resetConversation()
                runtimeViewModel.markChatContextNeedsRestore()
                runtimeViewModel.updateChatMessage(
                    responseId,
                    "NEXUS stopped repeated or unsupported tool requests. No device action was executed.",
                )
                agentToolStatus = "Tool requests halted by the safety policy. Start a new chat turn to continue."
                return AgentTurnOutcome.BLOCKED
            }
            rejectedRounds += 1
            activeFlow = runtime.streamToolResponses(
                calls.take(MAX_AGENT_TOOL_BATCH_SIZE).map { ToolResponseInput(it.name, denial) },
            )
        }
    }

    private fun approvePendingAgentTool() = decidePendingAgentTool(approved = true)

    private fun denyPendingAgentTool() = decidePendingAgentTool(approved = false)

    private fun decidePendingAgentTool(approved: Boolean) {
        val proposal = runtimeViewModel.pendingAgentToolProposal ?: return
        val responseId = runtimeViewModel.pendingAgentToolResponseId ?: return
        if (isSendingChat || isResolvingAgentTool) {
            agentToolStatus = "Another local model or approval operation is already active."
            return
        }
        runtimeViewModel.clearPendingAgentTool()
        if (!approved) deniedAgentToolFingerprints.add(toolFingerprint(proposal))
        isResolvingAgentTool = true
        isSendingChat = true
        agentToolStatus = if (approved) {
            "Recording your approval before running the requested tool…"
        } else {
            "Recording your rejection…"
        }

        activityScope.launch {
            var result = ""
            var dispatchStarted = false
            try {
                agentActionJournalEntries = withContext(Dispatchers.IO) {
                    agentActionJournal.append(
                        proposal.approvalId,
                        proposal.name,
                        proposal.arguments["package_name"],
                        if (approved) AgentActionJournalStatus.APPROVED else AgentActionJournalStatus.DENIED,
                        System.currentTimeMillis(),
                    )
                }
                if (!approved) {
                    agentToolStatus = "The requested tool action was denied. Nothing was executed."
                    result = "DENIED_BY_USER: The user rejected this exact tool request. Do not retry it."
                } else {
                    // Persist the dispatch boundary before any approved tool side effect.
                    agentActionJournalEntries = withContext(Dispatchers.IO) {
                        agentActionJournal.append(
                            proposal.approvalId,
                            proposal.name,
                            proposal.arguments["package_name"],
                            AgentActionJournalStatus.ACTION_STARTED,
                            System.currentTimeMillis(),
                        )
                    }
                    dispatchStarted = true
                    result = executeApprovedAgentTool(proposal)
                    val terminalStatus = AgentActionOutcomePolicy.statusFor(result)
                    agentActionJournalEntries = withContext(Dispatchers.IO) {
                        agentActionJournal.append(
                            proposal.approvalId,
                            proposal.name,
                            proposal.arguments["package_name"],
                            terminalStatus,
                            System.currentTimeMillis(),
                        )
                    }
                }
            } catch (cancelled: CancellationException) {
                // Leave ACTION_STARTED nonterminal. The next Activity records OUTCOME_UNKNOWN.
                isSendingChat = false
                throw cancelled
            } catch (failure: Exception) {
                result = "FAILED: NEXUS could not safely finish this approved tool request. No retry was attempted."
                agentToolStatus = if (dispatchStarted) {
                    "The action outcome could not be durably recorded. Check the target app manually."
                } else {
                    "The approval could not be recorded. The tool was not executed."
                }
                if (dispatchStarted) {
                    runCatching {
                        agentActionJournalEntries = withContext(Dispatchers.IO) {
                            agentActionJournal.append(
                                proposal.approvalId,
                                proposal.name,
                                proposal.arguments["package_name"],
                                AgentActionJournalStatus.OUTCOME_UNKNOWN,
                                System.currentTimeMillis(),
                            )
                        }
                    }
                }
            } finally {
                // Keep the model-operation gate held until the approved tool result is
                // handed back to the current Conversation below.
                isResolvingAgentTool = false
                runCatching {
                    agentActionJournalEntries = withContext(Dispatchers.IO) {
                        agentActionJournal.recent()
                    }
                }
            }
            resumeAgentTurnWithToolResponse(proposal.name, result, responseId)
        }
    }

    /** Executes only the allowlisted request displayed in the user approval card. */
    private fun executeApprovedAgentTool(proposal: AgentToolProposal): String =
        when (proposal.name) {
            "request_screen_observation" -> {
                if (!gateState.accessibilityEnabled || !gateState.serviceConnected) {
                    agentToolStatus = "Screen observation was not started. Enable and connect Accessibility first."
                    "NOT_EXECUTED: The NEXUS accessibility service is not enabled and connected."
                } else if (!ScreenObservationStore.requestOneShot(SystemClock.elapsedRealtime())) {
                    agentToolStatus = "A screen-observation request is already pending."
                    "NOT_EXECUTED: Another one-shot screen-observation request is already pending."
                } else {
                    refreshScreenObservationUi()
                    agentToolStatus = "One-shot observation armed. Switch to the app you want NEXUS to inspect."
                    "REQUEST_ARMED: One external app may be observed after the user switches to it. The request expires in 60 seconds; no screen has been read yet."
                }
            }
            "read_current_screen_observation" -> {
                val latest = ScreenObservationStore.latest(SystemClock.elapsedRealtime())
                if (latest == null) {
                    agentToolStatus = "No current screen observation is available."
                    "NO_OBSERVATION: The user must request and capture a screen observation first."
                } else {
                    refreshScreenObservationUi()
                    agentToolStatus = "The existing screen observation was shared with the local model."
                    "OBSERVATION_READ: " + ScreenObservationPolicy.formatForLocalChat(latest).take(2_800)
                }
            }
            "clear_current_screen_observation" -> {
                ScreenObservationStore.clear()
                refreshScreenObservationUi()
                agentToolStatus = "In-memory screen observation cleared."
                "CLEARED: The in-memory screen observation was removed."
            }
            "get_skydive_status" -> {
                agentToolStatus = "Local Skydive status was read."
                "STATUS_READ: " + buildString {
                    append("Local model ready: ").append(modelRuntime?.isReady == true).append('\n')
                    append("Accessibility enabled: ").append(gateState.accessibilityEnabled).append('\n')
                    append("Accessibility service connected: ").append(gateState.serviceConnected).append('\n')
                    append("Device-action session armed: ").append(gateState.canDispatch).append('\n')
                    append("Nara SAR installed: ").append(naraSarInstalled).append('\n')
                    append("Nara TTS installed: ").append(ttsVoiceInstalled).append('\n')
                    append("Android-reported available memory: ").append(availableModelMemory)
                }.take(1_200)
            }
            "open_installed_app" -> {
                val packageName = proposal.arguments["package_name"].orEmpty()
                val currentGate = ExecutionGate.snapshot()
                if (!currentGate.canDispatch) {
                    agentToolStatus = "App launch blocked. Arm the device-action session first."
                    "BLOCKED: The device-action session is not armed. No app was opened."
                } else if (packageName.isBlank() || packageName == this.packageName) {
                    agentToolStatus = "The requested app target is invalid."
                    "BLOCKED: NEXUS cannot launch itself or an invalid package."
                } else {
                    val appInfo = runCatching {
                        packageManager.getApplicationInfo(packageName, 0)
                    }.getOrNull()
                    val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
                    if (appInfo == null || launchIntent == null) {
                        agentToolStatus = "The requested package is not an installed launchable app."
                        "NOT_EXECUTED: No launchable installed app was found for package $packageName."
                    } else {
                        val appLabel = packageManager.getApplicationLabel(appInfo).toString().take(100)
                        try {
                            startActivity(launchIntent)
                            agentToolStatus = "Android accepted the launch request for $appLabel."
                            "LAUNCH_ACCEPTED: Android accepted a launch request for $appLabel ($packageName). NEXUS has not independently verified the resulting app screen."
                        } catch (_: Exception) {
                            agentToolStatus = "Android did not accept the app launch request."
                            "LAUNCH_FAILED: Android rejected the launch request for $appLabel. No successful launch is claimed."
                        }
                    }
                }
            }
            else -> {
                agentToolStatus = "Tool request was rejected as unsupported."
                "BLOCKED: NEXUS does not implement this tool."
            }
        }

    private fun resumeAgentTurnWithToolResponse(
        toolName: String,
        result: String,
        responseId: String,
    ) {
        val runtime = modelRuntime
        if (runtime?.isReady != true) {
            agentToolStatus = "The local model runtime is not available. The action result was not sent to the model."
            runtimeViewModel.updateChatMessage(responseId, "Approved action result: $result")
            isSendingChat = false
            chatJob = null
            return
        }
        isSendingChat = true
        chatStatus = "Returning the approved tool result to the local model…"
        chatJob = activityScope.launch {
            var completedNormally = false
            val accumulator = LocalInferenceResponseAccumulator()
            try {
                val outcome = collectAgentTurn(
                    runtime = runtime,
                    startingFlow = runtime.streamToolResponses(
                        listOf(ToolResponseInput(toolName, result.take(5_800))),
                    ),
                    responseId = responseId,
                    accumulator = accumulator,
                )
                when (outcome) {
                    AgentTurnOutcome.COMPLETED -> {
                        completedNormally = true
                        runtimeViewModel.markChatContextHydrated()
                        val finalOutcome = accumulator.outcomeAfterNormalCompletion()
                        chatStatus = when (finalOutcome) {
                            LocalInferenceResponseOutcome.COMPLETE -> "Approved tool result processed by the local model."
                            LocalInferenceResponseOutcome.DISPLAY_TRUNCATED -> "Local response reached the transcript display cap."
                            LocalInferenceResponseOutcome.EMPTY_RESPONSE -> "Tool result returned; the local model produced no readable follow-up."
                            LocalInferenceResponseOutcome.INTERRUPTED -> "Local follow-up was interrupted."
                        }
                        if (NaraTtsAutoSpeakPolicy.shouldSpeakReply(autoSpeakReplies, ttsVoiceInstalled, finalOutcome)) {
                            speakChatMessage(responseId, accumulator.text)
                        }
                    }
                    AgentTurnOutcome.AWAITING_APPROVAL -> {
                        completedNormally = true
                        chatStatus = agentToolStatus
                    }
                    AgentTurnOutcome.BLOCKED -> {
                        completedNormally = true
                        chatStatus = agentToolStatus
                    }
                }
            } catch (cancelled: CancellationException) {
                runtimeViewModel.updateChatMessage(responseId, "Approved tool result processing was cancelled.")
                chatStatus = "Tool result processing cancelled."
                throw cancelled
            } catch (_: Exception) {
                runtimeViewModel.updateChatMessage(responseId, "NEXUS could not complete the local tool response.")
                chatStatus = "Local tool response failed. No additional device action was attempted."
            } finally {
                if (!completedNormally) runtimeViewModel.markChatContextNeedsRestore()
                val transcript = runtimeViewModel.chatMessages.toList()
                withContext(NonCancellable + Dispatchers.IO) {
                    runCatching { chatHistoryStore.write(transcript) }
                }
                isSendingChat = false
                chatJob = null
            }
        }
    }




    private fun restoreCoreCredentials() {
        val restored = runCatching { coreCredentialStore.load() }.getOrNull()
        savedCoreConfig = restored
        hasSavedCoreCredentials = restored != null
        coreEndpointInput = restored?.baseUrl.orEmpty()
        coreTokenInput = ""
        coreConnectionReady = false
        coreConnectionStatus = if (restored != null) {
            "Encrypted credentials found. Test the Worker connection before use."
        } else {
            "Not configured"
        }
    }

    private fun saveCoreSettings() {
        val normalizedUrl = CoreEndpointPolicy.normalizeBaseUrl(coreEndpointInput)
        if (normalizedUrl == null) {
            coreConnectionStatus = "Invalid Worker URL. Use an HTTPS Worker origin without a path."
            coreConnectionReady = false
            return
        }
        val existing = savedCoreConfig?.takeIf { it.baseUrl == normalizedUrl }
        val token = coreTokenInput.trim().ifBlank { existing?.accessToken.orEmpty() }
        if (!CoreEndpointPolicy.isValidAccessToken(token)) {
            coreConnectionStatus = "Enter a valid Core bearer token (at least 24 characters)."
            coreConnectionReady = false
            return
        }

        val config = CoreConnectionConfig(normalizedUrl, token)
        activityScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    coreCredentialStore.save(config)
                }
                savedCoreConfig = config
                hasSavedCoreCredentials = true
                coreEndpointInput = normalizedUrl
                coreTokenInput = ""
                coreConnectionReady = false
                coreConnectionStatus = "Credentials encrypted on this phone. Test the connection next."
                planStatus = "Core settings saved. Test the Worker before creating a plan."
            } catch (_: Exception) {
                coreConnectionReady = false
                coreConnectionStatus = "Could not save encrypted Core credentials. No plaintext fallback was used."
            }
        }
    }

    private fun testCoreConnection() {
        val config = savedCoreConfig
        if (config == null || isTestingCoreConnection) {
            coreConnectionStatus = "Save a valid HTTPS Worker URL and bearer token first."
            return
        }
        isTestingCoreConnection = true
        coreConnectionReady = false
        coreConnectionStatus = "Checking HTTPS connection and Core authentication…"
        coreConnectionJob = activityScope.launch {
            try {
                val status = withContext(Dispatchers.IO) {
                    NexusCoreApiClient(config).testConnection()
                }
                coreConnectionReady = status.authenticated && status.status == "AI_BINDING_READY"
                coreConnectionStatus = when {
                    coreConnectionReady -> "Connected · ${status.provider} · ${status.model}"
                    status.status == "AI_BINDING_MISSING" ->
                        "Authenticated, but the Worker's Workers AI binding is missing."
                    else -> "Worker responded, but AI is not ready (${status.status})."
                }
                planStatus = if (coreConnectionReady) {
                    "Core is ready. New requests are proposals only and consume the configured free inference allowance."
                } else {
                    "Core is not ready for inference. No plan request was sent."
                }
            } catch (failure: CoreApiException) {
                coreConnectionReady = false
                coreConnectionStatus = failure.message ?: "Core connection failed (${failure.code})."
                planStatus = "Core connection failed. No task proposal was sent."
            } catch (_: Exception) {
                coreConnectionReady = false
                coreConnectionStatus = "Could not reach NEXUS Core. Check internet access, Worker URL and token."
                planStatus = "Core connection failed. No task proposal was sent."
            } finally {
                isTestingCoreConnection = false
                coreConnectionJob = null
            }
        }
    }

    private fun downloadNaraSar() {
        if (isDownloadingNaraSar || isCapturingAudio) return
        val store = naraSarModelStore
        if (store == null) {
            naraSarDownloadStatus = "Private Nara SAR storage is unavailable."
            return
        }
        isDownloadingNaraSar = true
        naraSarDownloadProgress = "Preparing the pinned offline model download…"
        naraSarDownloadStatus = "Downloading Nara SAR INT8 acoustic model, bilingual language model and matching metadata."
        naraSarDownloadJob = activityScope.launch {
            try {
                store.ensureDownloaded { progress: NaraSarDownloadProgress ->
                    runOnUiThread {
                        naraSarDownloadProgress = String.format(
                            Locale.US,
                            "%s · %.1f / %.1f MB",
                            progress.asset,
                            progress.downloadedBytes / 1_000_000.0,
                            (progress.assetBytes ?: progress.downloadedBytes) / 1_000_000.0,
                        )
                    }
                }
                naraSarInstalled = withContext(Dispatchers.IO) { store.isInstalled() }
                check(naraSarInstalled) { "The verified Nara SAR installation marker is missing." }
                naraSarDownloadStatus =
                    "Nara SAR is installed and checksum-verified. It runs offline; review each transcript before sending."
                naraSarDownloadProgress =
                    "Verified · revision ${com.bochishido.nexus.skydive.asr.NaraSarModelCatalog.REVISION.take(8)}"
            } catch (cancelled: CancellationException) {
                naraSarDownloadStatus = "Download cancelled. Partial files are not treated as installed."
                naraSarDownloadProgress = ""
                throw cancelled
            } catch (failure: Exception) {
                naraSarInstalled = runCatching { store.isInstalled() }.getOrDefault(false)
                naraSarDownloadStatus =
                    "Nara SAR download failed: ${failure.message ?: failure.javaClass.simpleName}"
                naraSarDownloadProgress = ""
            } finally {
                isDownloadingNaraSar = false
                naraSarDownloadJob = null
            }
        }
    }

    private fun downloadSileroVad() {
        if (isDownloadingSileroVad || isCapturingAudio) return
        val store = sileroVadModelStore
        if (store == null) {
            sileroVadDownloadStatus = "Private Silero VAD storage is unavailable."
            return
        }
        isDownloadingSileroVad = true
        sileroVadDownloadProgress = "Preparing pinned Silero VAD v6.3 download…"
        sileroVadDownloadStatus = "Downloading the 16 kHz CPU VAD model from its pinned upstream commit."
        sileroVadDownloadJob = activityScope.launch {
            try {
                store.ensureDownloaded { progress: SileroVadDownloadProgress ->
                    runOnUiThread {
                        sileroVadDownloadProgress = String.format(
                            Locale.US,
                            "%.2f / %.2f MB",
                            progress.downloadedBytes / 1_000_000.0,
                            progress.totalBytes / 1_000_000.0,
                        )
                    }
                }
                sileroVadInstalled = withContext(Dispatchers.IO) { store.verifyInstalled() }
                check(sileroVadInstalled) { "Silero VAD failed its post-install SHA-256 verification." }
                sileroVadDownloadStatus =
                    "Silero VAD v6.3 installed and verified. Inference runs locally on this phone."
                sileroVadDownloadProgress =
                    "Verified · upstream revision ${SileroVadModelCatalog.REVISION.take(8)} · SHA-256 checked"
            } catch (cancelled: CancellationException) {
                sileroVadDownloadStatus = "Download cancelled. Partial model files are not treated as installed."
                sileroVadDownloadProgress = ""
                throw cancelled
            } catch (failure: Exception) {
                sileroVadInstalled = runCatching { store.verifyInstalled() }.getOrDefault(false)
                sileroVadDownloadStatus =
                    "Silero VAD download failed: ${failure.message ?: failure.javaClass.simpleName}"
                sileroVadDownloadProgress = ""
            } finally {
                isDownloadingSileroVad = false
                sileroVadDownloadJob = null
            }
        }
    }

    private fun updateHandsFreeVadEnabled(enabled: Boolean) {
        if (isCapturingAudio) {
            voiceActivityStatus = "Stop the microphone before changing hands-free turn detection."
            return
        }
        if (!enabled) {
            if (handsFreeConversationEnabled) updateHandsFreeConversationEnabled(false)
            handsFreeVadEnabled = false
            getSharedPreferences(VOICE_PREFERENCES, MODE_PRIVATE)
                .edit()
                .putBoolean(HANDS_FREE_VAD_KEY, false)
                .apply()
            voiceActivityStatus = "Hands-free turn detection is off. Microphone use remains manual."
            return
        }
        if (!offlineAudioTranscriptionEnabled || !naraSarInstalled) {
            voiceActivityStatus = "Enable and install offline Nara SAR before enabling hands-free recognition."
            return
        }
        if (!sileroVadInstalled) {
            voiceActivityStatus = "Download and verify the local Silero VAD model before enabling hands-free turns."
            return
        }
        handsFreeVadEnabled = true
        getSharedPreferences(VOICE_PREFERENCES, MODE_PRIVATE)
            .edit()
            .putBoolean(HANDS_FREE_VAD_KEY, true)
            .apply()
        voiceActivityStatus =
            "Hands-free turns enabled. Speech detection stays on this phone; transcripts remain editable and are not auto-sent."
    }

    private fun updateHandsFreeConversationEnabled(enabled: Boolean) {
        if (isCapturingAudio) {
            voiceActivityStatus = "Stop the microphone before changing hands-free conversation mode."
            return
        }
        if (!enabled) {
            handsFreeConversationEnabled = false
            getSharedPreferences(VOICE_PREFERENCES, MODE_PRIVATE)
                .edit()
                .putBoolean(HANDS_FREE_CONVERSATION_KEY, false)
                .apply()
            handsFreeVoiceTurnQueue.drain().forEach { appendVoiceTranscriptToDraft(it.transcript) }
            voiceActivityStatus = "Hands-free conversation is off. New speech turns remain editable and require manual sending."
            return
        }
        if (!handsFreeVadEnabled || !offlineAudioTranscriptionEnabled || !naraSarInstalled || !sileroVadInstalled) {
            voiceActivityStatus = "Enable verified offline Nara SAR, Silero VAD and hands-free turn detection first."
            return
        }
        if (cloudAudioTranscriptionEnabled) {
            voiceActivityStatus = "Disable cloud transcription before starting a local-only voice conversation."
            return
        }
        if (!localModelState.canStartLiveSession || modelRuntime?.isReady != true) {
            voiceActivityStatus = "Initialize a compatible local LiteRT-LM model before enabling hands-free conversation."
            return
        }
        if (!ttsVoiceInstalled || isDownloadingTtsVoice) {
            voiceActivityStatus = "Download and verify an offline Nara voice before enabling spoken replies."
            return
        }
        if (runtimeViewModel.pendingAgentToolProposal != null) {
            voiceActivityStatus = "Resolve the pending tool approval before enabling hands-free conversation."
            return
        }

        handsFreeConversationEnabled = true
        getSharedPreferences(VOICE_PREFERENCES, MODE_PRIVATE)
            .edit()
            .putBoolean(HANDS_FREE_CONVERSATION_KEY, true)
            .apply()
        voiceActivityStatus =
            "Hands-free conversation enabled. Recognized turns are sent to the local model and complete replies are spoken offline. Device actions still require approval."
    }

    private suspend fun requireSileroVadRuntime(): SileroVadRuntime {
        sileroVadRuntime?.let { return it }
        val store = sileroVadModelStore
            ?: throw IllegalStateException("Silero VAD private storage is unavailable.")
        val prepared = withContext(Dispatchers.IO) {
            if (!store.verifyInstalled()) {
                sileroVadInstalled = false
                throw IllegalStateException("Silero VAD SHA-256 verification failed. Download the model again.")
            }
            SileroVadRuntime(store.modelFile)
        }
        sileroVadRuntime = prepared
        return prepared
    }

    private fun updateOfflineAudioTranscriptionEnabled(enabled: Boolean) {
        if (isCapturingAudio) {
            audioTranscriptionStatus = "Stop the microphone before changing the recognition mode."
            return
        }
        if (!enabled) {
            if (handsFreeConversationEnabled) updateHandsFreeConversationEnabled(false)
            if (handsFreeVadEnabled) updateHandsFreeVadEnabled(false)
            offlineAudioTranscriptionEnabled = false
            getSharedPreferences(VOICE_PREFERENCES, MODE_PRIVATE)
                .edit()
                .putBoolean(OFFLINE_AUDIO_TRANSCRIPTION_KEY, false)
                .apply()
            audioChunker?.clear()
            audioChunker = null
            clearPendingOfflineAudioChunks()
            audioTranscriptionJob?.cancel()
            audioTranscriptionStatus = "Offline Nara SAR recognition disabled. Pending audio was cleared and no new chunks will be processed."
            return
        }
        if (isCapturingAudio) {
            audioTranscriptionStatus = "Stop the microphone before changing the recognition mode."
            return
        }
        if (cloudAudioTranscriptionEnabled) {
            audioTranscriptionStatus = "Disable cloud transcription first. Only one recognition route can be active at a time."
            return
        }
        if (!naraSarInstalled || naraSarModelStore?.isInstalled() != true) {
            offlineAudioTranscriptionEnabled = false
            getSharedPreferences(VOICE_PREFERENCES, MODE_PRIVATE)
                .edit()
                .putBoolean(OFFLINE_AUDIO_TRANSCRIPTION_KEY, false)
                .apply()
            audioTranscriptionStatus = "Download and verify Nara SAR before enabling offline recognition."
            return
        }
        offlineAudioTranscriptionEnabled = true
        getSharedPreferences(VOICE_PREFERENCES, MODE_PRIVATE)
            .edit()
            .putBoolean(OFFLINE_AUDIO_TRANSCRIPTION_KEY, true)
            .apply()
        audioTranscriptOutput = ""
        audioChunksDropped = 0L
        audioTranscriptionStatus = if (handsFreeConversationEnabled) {
            "Nara SAR offline recognition enabled. Hands-free conversation is already opted in; completed turns are sent to the local model and replies are spoken offline."
        } else {
            "Nara SAR offline recognition enabled. Completed turns go into the editable chat draft and are not sent automatically."
        }
    }

    private suspend fun requireOfflineNaraSarRuntime(): NaraSarAsrRuntime {
        naraSarCleanupJob?.join()
        naraSarRuntime?.let { return it }
        val manager = getSystemService(ActivityManager::class.java)
            ?: throw IllegalStateException("Android memory information is unavailable.")
        val memoryInfo = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(memoryInfo)
        if (!NaraSarAsrPolicy.canInitialize(memoryInfo.availMem, memoryInfo.lowMemory)) {
            throw IllegalStateException(
                "Nara SAR needs at least 1 GiB available system memory and a healthy Android memory state. " +
                    "Close other apps and retry; no partial runtime was loaded.",
            )
        }
        val store = naraSarModelStore ?: throw IllegalStateException("Nara SAR storage is unavailable.")
        val prepared = withContext(Dispatchers.IO) {
            if (!store.verifyInstalled()) {
                naraSarInstalled = false
                throw IllegalStateException("Nara SAR asset SHA-256 verification failed. Re-download the model.")
            }
            NaraSarAsrRuntime(store.directory)
        }
        naraSarRuntime = prepared
        return prepared
    }

    private fun startMicrophoneCapture() {
        if (audioCaptureJob?.isActive == true || isCapturingAudio) return

        val granted = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!AudioCapturePolicy.canStart(granted, alreadyCapturing = false)) {
            audioCaptureStatus = "Microphone permission is required. Android will ask before capture starts."
            microphonePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        beginMicrophoneCapture()
    }

    private fun beginMicrophoneCapture() {
        if (audioCaptureJob?.isActive == true || isCapturingAudio) return
        if (!ScreenCapturePolicy.canStartMicrophoneDuringScreenShare(
                screenSharingActive = isScreenSharing,
                microphoneForegroundTypeRequested = screenShareStartedWithMicrophone,
            )
        ) {
            audioCaptureStatus = "To use voice while sharing, stop screen sharing, start Listen, then start screen sharing again. Android requires the microphone foreground-service type when the share session starts."
            return
        }
        val granted = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!AudioCapturePolicy.canStart(granted, alreadyCapturing = false)) {
            audioCaptureStatus = "Microphone permission is not available. Capture remains stopped."
            isCapturingAudio = false
            return
        }

        val useOfflineAsr = offlineAudioTranscriptionEnabled
        val useCloudAsr = cloudAudioTranscriptionEnabled
        val useHandsFreeVad = handsFreeVadEnabled && useOfflineAsr
        if (handsFreeVadEnabled && !useHandsFreeVad) {
            voiceActivityStatus = "Hands-free recognition requires installed offline Nara SAR."
            return
        }
        if (useHandsFreeVad && !sileroVadInstalled) {
            voiceActivityStatus = "Silero VAD is not installed and verified. No microphone capture was started."
            return
        }
        val useHandsFreeConversation = handsFreeConversationEnabled && useHandsFreeVad
        var activeVoiceTurnId: String? = null
        if (handsFreeConversationEnabled && !useHandsFreeConversation) {
            voiceActivityStatus = "Hands-free conversation requires verified offline speech recognition and VAD."
            return
        }
        if (useHandsFreeConversation && (!ttsVoiceInstalled || isDownloadingTtsVoice)) {
            voiceActivityStatus = "Offline voice playback is not ready. Install and verify a Nara voice first."
            return
        }
        if (useHandsFreeConversation && (!localModelState.canStartLiveSession || modelRuntime?.isReady != true)) {
            voiceActivityStatus = "The local chat model is not initialized. Voice turns will not be auto-sent."
            return
        }
        if (useHandsFreeConversation && !isScreenSharing) {
            try {
                microphoneForegroundServiceRequested = true
                ContextCompat.startForegroundService(
                    applicationContext,
                    ScreenCaptureService.microphoneOnlyIntent(this),
                )
            } catch (failure: Exception) {
                microphoneForegroundServiceRequested = false
                voiceActivityStatus =
                    "Android could not start the microphone foreground service: ${failure.message ?: failure.javaClass.simpleName}"
                return
            }
        }

        audioStopRequested = false
        audioFramesCaptured = 0L
        audioSignalLevel = 0f
        isCapturingAudio = true
        audioCaptureStatus = "Starting foreground microphone capture…"

        val source = AndroidMicrophoneCapture(applicationContext)
        val chunker = if ((useOfflineAsr && !useHandsFreeVad) || useCloudAsr) AudioPcmWavChunker() else null
        audioChunker = chunker
        audioCaptureJob = activityScope.launch {
            var localRuntime: NaraSarAsrRuntime? = null
            var localVadRuntime: SileroVadRuntime? = null
            val vadWindowBuffer = if (useHandsFreeVad) Pcm16VadWindowBuffer() else null
            val segmenter = if (useHandsFreeVad) VoiceActivitySegmenter() else null
            var nextSpeechChunkIndex = 0L
            try {
                if (useOfflineAsr) {
                    audioTranscriptionStatus = if (useHandsFreeVad) {
                        "Preparing local Nara SAR and Silero VAD. No audio will be uploaded."
                    } else {
                        "Checking memory admission and verifying Nara SAR before microphone capture…"
                    }
                    localRuntime = requireOfflineNaraSarRuntime()
                    if (useHandsFreeVad) {
                        localVadRuntime = requireSileroVadRuntime()
                        localVadRuntime?.reset()
                        voiceActivityStatus =
                            "Silero VAD active · speech onset confirmation 256 ms · end silence 608 ms."
                        audioTranscriptionStatus =
                            "Hands-free recognition active. Silero detects speech locally; Nara SAR transcribes completed turns offline."
                    } else {
                        audioTranscriptionStatus =
                            "Nara SAR is ready. Completed 1–10 second chunks are decoded locally on this phone."
                    }
                }

                source.frames().collect { frame ->
                    try {
                        audioFramesCaptured += 1L
                        audioSignalLevel = frame.normalizedRms
                        audioCaptureStatus =
                            "Microphone active · 16 kHz mono PCM16 · ${frame.durationMs} ms frames · " +
                            "sequence ${frame.sequenceNumber}" + when {
                                useHandsFreeVad -> ". Local Silero VAD detects turns; completed speech is sent to local Nara SAR only."
                                useOfflineAsr -> ". Nara SAR processes completed chunks locally; no audio upload."
                                useCloudAsr -> ". Cloud transcription is enabled; chunks are sent only after 10 seconds."
                                else -> ". No audio leaves this phone."
                            }

                        if (useHandsFreeVad) {
                            if (frame.echoCancellationEnabled) {
                                voiceActivityStatus = "Silero VAD active · Android acoustic echo cancellation enabled."
                            }
                            val activeVad = localVadRuntime
                                ?: throw IllegalStateException("SILERO_VAD_RUNTIME_NOT_READY")
                            val activeBuffer = vadWindowBuffer
                                ?: throw IllegalStateException("VAD_WINDOW_BUFFER_NOT_READY")
                            val activeSegmenter = segmenter
                                ?: throw IllegalStateException("VAD_SEGMENTER_NOT_READY")

                            if (ttsJob?.isActive == true && !frame.echoCancellationEnabled) {
                                // Without an enabled AEC effect, the microphone can hear
                                // NEXUS's own speaker output. Drop this frame rather than
                                // recognizing the assistant's speech as a new user turn.
                                activeBuffer.reset()
                                activeSegmenter.reset()
                                activeVad.reset()
                                voiceActivityStatus =
                                    "Assistant speech is playing, but echo cancellation is unavailable. Voice turn detection is paused until playback stops."
                            } else {
                                val windows = withContext(Dispatchers.Default) {
                                    activeBuffer.append(frame)
                                }
                                for (window in windows) {
                                    val update = try {
                                        withContext(Dispatchers.Default) {
                                            val probability = activeVad.speechProbability(window.samples)
                                            activeSegmenter.process(
                                                pcm16Window = window.samples,
                                                speechProbability = probability,
                                                windowStartedAtElapsedRealtimeNs = window.startedAtElapsedRealtimeNs,
                                            )
                                        }
                                    } finally {
                                        window.samples.fill(0)
                                    }

                                    if (update.speechStarted) {
                                        if (useHandsFreeConversation && activeVoiceTurnId == null) {
                                            activeVoiceTurnId = UUID.randomUUID().toString()
                                        }
                                        voiceActivityStatus = "Speech detected · waiting for end of your turn."
                                        if (ttsJob?.isActive == true && frame.echoCancellationEnabled) {
                                            stopTtsPlayback()
                                        } else if (chatJob?.isActive == true) {
                                            cancelChatMessage()
                                        }
                                    }
                                    if (update.speechEnded) {
                                        voiceActivityStatus = "Speech turn ended · decoding locally."
                                    }
                                    val completedSegment = update.completedSegment
                                    if (completedSegment != null) {
                                        try {
                                            val completedChunk = SpeechSegmentWavEncoder.encode(
                                                completedSegment,
                                                nextSpeechChunkIndex++,
                                                voiceTurnId = activeVoiceTurnId,
                                            )
                                            submitOfflineAudioChunk(completedChunk, localRuntime)
                                        } finally {
                                            completedSegment.pcm16.fill(0)
                                        }
                                    }
                                    if (update.speechEnded && useHandsFreeConversation) {
                                        activeVoiceTurnId?.let { turnId ->
                                            handleHandsFreeVoiceTranscriptAssembly(
                                                handsFreeVoiceTranscriptAssembler.endTurn(turnId),
                                            )
                                        }
                                        activeVoiceTurnId = null
                                    }
                                }
                                if (ttsJob?.isActive != true &&
                                    voiceActivityStatus.startsWith("Assistant speech is playing")
                                ) {
                                    voiceActivityStatus = if (frame.echoCancellationEnabled) {
                                        "Silero VAD active with Android acoustic echo cancellation."
                                    } else {
                                        "Silero VAD active. Android echo cancellation is unavailable; voice turns pause while NEXUS speaks."
                                    }
                                }
                            }
                        } else if (chunker != null && audioChunker === chunker) {
                            val completedChunk = chunker.append(frame)
                            if (completedChunk != null) {
                                if (useOfflineAsr) submitOfflineAudioChunk(completedChunk, localRuntime)
                                else if (useCloudAsr) submitAudioChunk(completedChunk)
                            }
                        }
                    } finally {
                        frame.pcm16le.fill(0)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: SecurityException) {
                if (isScreenSharing) screenShareStartedWithMicrophone = false
                if (!audioStopRequested) {
                    audioCaptureStatus = "Microphone permission was revoked. Capture stopped."
                }
            } catch (_: OutOfMemoryError) {
                audioTranscriptionStatus = "Android ran out of memory while preparing or running local speech recognition. Recognition stopped; close other apps before retrying."
                voiceActivityStatus = "Voice detection stopped after an out-of-memory condition."
                val failedRuntime = naraSarRuntime
                naraSarRuntime = null
                if (failedRuntime != null) {
                    naraSarCleanupJob = nativeCleanupScope.launch { failedRuntime.close() }
                }
                val failedVadRuntime = sileroVadRuntime
                sileroVadRuntime = null
                if (failedVadRuntime != null) {
                    nativeCleanupScope.launch { runCatching { failedVadRuntime.close() } }
                }
            } catch (failure: Exception) {
                if (!audioStopRequested) {
                    audioCaptureStatus = "Microphone capture failed: " +
                        (failure.message ?: failure.javaClass.simpleName)
                }
                if (useHandsFreeVad) {
                    voiceActivityStatus = "Voice detection stopped: ${failure.message ?: failure.javaClass.simpleName}"
                }
            } finally {
                val finalChunk = if (audioStopRequested && flushPartialAudioOnStop && !useHandsFreeVad) {
                    chunker?.flush()
                } else {
                    null
                }
                val finalSpeechSegment = if (audioStopRequested && flushPartialAudioOnStop && useHandsFreeVad) {
                    segmenter?.flush()
                } else {
                    null
                }
                if (finalSpeechSegment != null) {
                    try {
                        if (localRuntime != null) {
                            val completedChunk = SpeechSegmentWavEncoder.encode(
                                finalSpeechSegment,
                                nextSpeechChunkIndex++,
                                voiceTurnId = activeVoiceTurnId,
                            )
                            submitOfflineAudioChunk(completedChunk, localRuntime)
                        }
                    } finally {
                        finalSpeechSegment.pcm16.fill(0)
                    }
                } else if (useHandsFreeVad && audioStopRequested && flushPartialAudioOnStop) {
                    audioTranscriptionStatus = "Stopped. No completed speech turn was ready for transcription."
                }

                if (useHandsFreeConversation) {
                    activeVoiceTurnId?.let { turnId ->
                        val assembly = if (audioStopRequested && flushPartialAudioOnStop) {
                            handsFreeVoiceTranscriptAssembler.endTurn(turnId)
                        } else {
                            handsFreeVoiceTranscriptAssembler.abortTurn(turnId)
                        }
                        handleHandsFreeVoiceTranscriptAssembly(assembly)
                    }
                    activeVoiceTurnId = null
                }
                segmenter?.reset()
                vadWindowBuffer?.reset()
                if (useHandsFreeVad) {
                    runCatching { localVadRuntime?.reset() }
                    voiceActivityStatus = "Hands-free voice session stopped."
                }
                chunker?.clear()
                if (audioChunker === chunker) audioChunker = null
                isCapturingAudio = false
                audioSignalLevel = 0f
                if (finalChunk != null) {
                    if (offlineAudioTranscriptionEnabled && localRuntime != null) {
                        submitOfflineAudioChunk(finalChunk, localRuntime)
                    } else if (cloudAudioTranscriptionEnabled) {
                        submitAudioChunk(finalChunk)
                    }
                } else if (audioStopRequested && chunker != null &&
                    (offlineAudioTranscriptionEnabled || cloudAudioTranscriptionEnabled)
                ) {
                    audioTranscriptionStatus = "Stopped. A partial chunk shorter than one second was discarded."
                }
                if (audioStopRequested) {
                    audioCaptureStatus = "Microphone stopped. No audio file was saved."
                    audioStopRequested = false
                    flushPartialAudioOnStop = false
                } else if (audioCaptureStatus.startsWith("Starting") ||
                    audioCaptureStatus.startsWith("Microphone active")
                ) {
                    audioCaptureStatus = "Microphone capture stopped."
                }
                audioCaptureJob = null
                if (microphoneForegroundServiceRequested) {
                    if (isScreenSharing) {
                        startService(ScreenCaptureService.stopMicrophoneKeepProjectionIntent(this@MainActivity))
                    } else {
                        startService(ScreenCaptureService.stopIntent(this@MainActivity))
                    }
                    microphoneForegroundServiceRequested = false
                }
            }
        }
    }

    private fun updateCloudAudioTranscriptionEnabled(enabled: Boolean) {
        if (enabled && (
                offlineAudioTranscriptionEnabled ||
                    handsFreeVadEnabled ||
                    handsFreeConversationEnabled
            )
        ) {
            audioTranscriptionStatus =
                "Disable offline Nara SAR and hands-free modes first. Only one recognition route can be active at a time."
            return
        }
        if (!enabled) {
            val requestWasActive = audioTranscriptionJob?.isActive == true
            cloudAudioTranscriptionEnabled = false
            audioChunker?.clear()
            audioChunker = null
            audioTranscriptionJob?.cancel()
            audioTranscriptOutput = ""
            audioTranscriptionStatus = if (requestWasActive) {
                "Cloud transcription disabled. Pending work was cancelled; an already transmitted request may not be recallable. No new microphone chunks will be uploaded."
            } else {
                "Cloud transcription disabled. New microphone audio stays on this phone."
            }
            return
        }
        if (isCapturingAudio) {
            audioTranscriptionStatus = "Stop the microphone before changing cloud transcription consent."
            return
        }
        if (isCheckingAudioTranscription) return
        val config = savedCoreConfig
        if (!coreConnectionReady || config == null) {
            cloudAudioTranscriptionEnabled = false
            audioTranscriptionStatus = "Connect and test your NEXUS Core Worker before enabling cloud transcription."
            return
        }

        isCheckingAudioTranscription = true
        audioTranscriptionStatus = "Checking the Worker administrator's Cloudflare Free-plan gate…"
        audioTranscriptionCheckJob = activityScope.launch {
            try {
                val enabledByWorker = runInterruptible(Dispatchers.IO) {
                    NexusCoreApiClient(config).isAudioTranscriptionEnabled()
                }
                if (enabledByWorker) {
                    cloudAudioTranscriptionEnabled = true
                    audioTranscriptOutput = ""
                    audioChunksDropped = 0L
                    audioTranscriptionStatus =
                        "Worker gate enabled. This is an administrator attestation, not live Cloudflare billing verification. Maximum request: 10 seconds per chunk."
                } else {
                    cloudAudioTranscriptionEnabled = false
                    audioTranscriptionStatus =
                        "Worker gate is disabled. The owner must verify the Cloudflare Workers Free plan and set NEXUS_CLOUDFLARE_FREE_PLAN_CONFIRMED=true. No request was sent."
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                cloudAudioTranscriptionEnabled = false
                audioTranscriptionStatus =
                    "Could not verify Worker audio readiness: ${failure.message ?: failure.javaClass.simpleName}"
            } finally {
                isCheckingAudioTranscription = false
                audioTranscriptionCheckJob = null
            }
        }
    }

    private fun handleHandsFreeVoiceTranscriptAssembly(
        assembly: HandsFreeVoiceTranscriptAssembly?,
    ) {
        if (assembly == null) return
        val transcript = assembly.transcript.trim()
        if (transcript.isBlank()) {
            audioTranscriptionStatus =
                "Speech turn finished without a usable transcript. Nothing was sent to the local model."
            return
        }
        if (!assembly.isComplete || !handsFreeConversationEnabled) {
            appendVoiceTranscriptToDraft(transcript)
            audioTranscriptionStatus = if (assembly.isComplete) {
                "Recognized turn saved to the editable draft because hands-free conversation is off."
            } else {
                "The full speech turn could not be decoded reliably. Partial text was saved to the editable draft and not auto-sent."
            }
            return
        }

        when (handsFreeVoiceTurnQueue.offer(assembly.turnId, transcript)) {
            HandsFreeVoiceTurnOffer.ACCEPTED -> {
                audioTranscriptionStatus =
                    "Nara SAR finished the full speech turn. Sending it to the local model."
                scheduleHandsFreeVoiceTurnWorker()
            }
            HandsFreeVoiceTurnOffer.QUEUE_FULL -> {
                appendVoiceTranscriptToDraft(transcript)
                audioTranscriptionStatus =
                    "The voice-response queue is full. This transcript was preserved in the editable draft instead of being auto-sent."
            }
            HandsFreeVoiceTurnOffer.DUPLICATE -> {
                audioTranscriptionStatus = "Duplicate recognized speech turn ignored."
            }
            HandsFreeVoiceTurnOffer.EMPTY -> Unit
            HandsFreeVoiceTurnOffer.INVALID -> {
                appendVoiceTranscriptToDraft(transcript)
                audioTranscriptionStatus =
                    "Transcript exceeded the voice turn limit and was preserved in the editable draft."
            }
        }
    }

    private fun submitOfflineAudioChunk(
        chunk: AudioPcmWavChunk,
        runtime: NaraSarAsrRuntime?,
    ) {
        val voiceTurnId = chunk.voiceTurnId
        if (voiceTurnId != null && !handsFreeVoiceTranscriptAssembler.registerSegment(voiceTurnId)) {
            chunk.wavPcm16Mono.fill(0)
            audioChunksDropped += 1L
            audioTranscriptionStatus =
                "The local voice-turn buffer reached its limit. This speech was not partially auto-sent."
            return
        }
        if (!offlineAudioTranscriptionEnabled) {
            if (voiceTurnId != null) {
                handleHandsFreeVoiceTranscriptAssembly(
                    handsFreeVoiceTranscriptAssembler.failSegment(voiceTurnId),
                )
            }
            chunk.wavPcm16Mono.fill(0)
            return
        }
        if (runtime == null) {
            if (voiceTurnId != null) {
                handleHandsFreeVoiceTranscriptAssembly(
                    handsFreeVoiceTranscriptAssembler.failSegment(voiceTurnId),
                )
            }
            chunk.wavPcm16Mono.fill(0)
            audioChunksDropped += 1L
            audioTranscriptionStatus = "Offline Nara SAR runtime was unavailable. This audio chunk was discarded locally."
            return
        }
        if (!offlineAudioChunkQueue.offer(chunk)) {
            // One active decode plus one waiting chunk is the hard memory bound.
            // Rejecting the newest chunk preserves FIFO ordering for accepted audio.
            if (voiceTurnId != null) {
                handleHandsFreeVoiceTranscriptAssembly(
                    handsFreeVoiceTranscriptAssembler.failSegment(voiceTurnId),
                )
            }
            chunk.wavPcm16Mono.fill(0)
            audioChunksDropped += 1L
            audioTranscriptionStatus =
                "Nara SAR is behind. One pending chunk is buffered; this newer chunk was discarded to keep memory bounded."
            return
        }
        if (audioTranscriptionJob?.isActive == true) {
            audioTranscriptionStatus =
                "Nara SAR is decoding locally. One completed chunk is buffered for the active speech turn."
            return
        }
        startOfflineAudioTranscriptionWorker(runtime)
    }

    /**
     * Owns the single local ASR worker. If a microphone session is stopped and
     * restarted while the previous decoder is cancelling, chunks accepted by
     * the new session are picked up after the old job exits.
     */
    private fun startOfflineAudioTranscriptionWorker(runtime: NaraSarAsrRuntime) {
        if (!offlineAudioTranscriptionEnabled || audioTranscriptionJob?.isActive == true) return
        audioTranscriptionJob = activityScope.launch {
            try {
                while (offlineAudioTranscriptionEnabled) {
                    val nextChunk = offlineAudioChunkQueue.poll() ?: break
                    try {
                        audioTranscriptionStatus =
                            "Running Nara SAR CTC beam decoding locally · chunk ${nextChunk.chunkIndex + 1}…"
                        val transcript = runInterruptible(Dispatchers.IO) {
                            runtime.transcribePcm16MonoWav(nextChunk.wavPcm16Mono)
                        }
                        if (transcript.isNotBlank()) {
                            val entry = "Nara SAR · chunk ${nextChunk.chunkIndex + 1}\n$transcript"
                            audioTranscriptOutput =
                                (audioTranscriptOutput + (if (audioTranscriptOutput.isBlank()) "" else "\n\n") + entry)
                                    .takeLast(MAX_AUDIO_TRANSCRIPT_CHARS)
                            if (nextChunk.voiceTurnId != null) {
                                handleHandsFreeVoiceTranscriptAssembly(
                                    handsFreeVoiceTranscriptAssembler.completeSegment(
                                        nextChunk.voiceTurnId,
                                        transcript,
                                    ),
                                )
                            } else {
                                appendVoiceTranscriptToDraft(transcript)
                                audioTranscriptionStatus =
                                    "Nara SAR offline · ${nextChunk.durationMs} ms · transcript added to the editable chat draft. Review it before sending."
                            }
                        } else {
                            if (nextChunk.voiceTurnId != null) {
                                handleHandsFreeVoiceTranscriptAssembly(
                                    handsFreeVoiceTranscriptAssembler.failSegment(nextChunk.voiceTurnId),
                                )
                            }
                            audioTranscriptionStatus =
                                "Nara SAR finished this chunk but returned no speech. No draft text was added."
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: OutOfMemoryError) {
                        audioTranscriptionStatus =
                            "Android ran out of memory during Nara SAR. Recognition stopped; close other apps before retrying."
                        offlineAudioTranscriptionEnabled = false
                        getSharedPreferences(VOICE_PREFERENCES, MODE_PRIVATE)
                            .edit()
                            .putBoolean(OFFLINE_AUDIO_TRANSCRIPTION_KEY, false)
                            .apply()
                        clearPendingOfflineAudioChunks()
                        val failedRuntime = naraSarRuntime
                        naraSarRuntime = null
                        if (failedRuntime != null) {
                            naraSarCleanupJob = nativeCleanupScope.launch { failedRuntime.close() }
                        }
                        break
                    } catch (failure: Exception) {
                        if (nextChunk.voiceTurnId != null) {
                            handleHandsFreeVoiceTranscriptAssembly(
                                handsFreeVoiceTranscriptAssembler.failSegment(nextChunk.voiceTurnId),
                            )
                        }
                        audioTranscriptionStatus =
                            "Offline Nara SAR failed: ${failure.message ?: failure.javaClass.simpleName}"
                    } finally {
                        // PCM is sensitive transient data; zero it after success, failure or cancellation.
                        nextChunk.wavPcm16Mono.fill(0)
                    }
                }
            } finally {
                audioTranscriptionJob = null
                if (!offlineAudioTranscriptionEnabled) {
                    clearPendingOfflineAudioChunks()
                } else if (offlineAudioChunkQueue.size > 0) {
                    // A fresh session may have queued work while this job was cancelling.
                    startOfflineAudioTranscriptionWorker(runtime)
                }
            }
        }
    }

    private fun appendVoiceTranscriptToDraft(transcript: String) {
        if (transcript.isBlank()) return
        chatDraft = ChatHistoryPolicy.boundedText(
            listOf(chatDraft.trim(), transcript.trim()).filter { it.isNotBlank() }.joinToString("\n"),
            4_000,
        )
    }

    private fun scheduleHandsFreeVoiceTurnWorker() {
        if (handsFreeVoiceTurnJob?.isActive == true) return
        handsFreeVoiceTurnJob = activityScope.launch {
            try {
                while (true) {
                    val turn = handsFreeVoiceTurnQueue.poll() ?: break
                    if (!handsFreeConversationEnabled) {
                        appendVoiceTranscriptToDraft(turn.transcript)
                        continue
                    }
                    chatJob?.join()
                    if (!handsFreeConversationEnabled) {
                        appendVoiceTranscriptToDraft(turn.transcript)
                        continue
                    }
                    if (runtimeViewModel.pendingAgentToolProposal != null) {
                        appendVoiceTranscriptToDraft(turn.transcript)
                        voiceActivityStatus = "A device action is awaiting approval. This voice turn was saved to the draft, not executed."
                        continue
                    }
                    if (!sendVoiceChatMessage(turn.transcript)) {
                        appendVoiceTranscriptToDraft(turn.transcript)
                        voiceActivityStatus = "The local model is unavailable or busy. This voice turn was saved to the editable draft."
                        continue
                    }
                    val responseJob = chatJob
                    responseJob?.join()
                    val playbackJob = ttsJob
                    playbackJob?.join()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } finally {
                handsFreeVoiceTurnJob = null
            }
        }
    }

    private fun clearPendingOfflineAudioChunks() {
        offlineAudioChunkQueue.drain().forEach { pending ->
            pending.wavPcm16Mono.fill(0)
        }
        handsFreeVoiceTranscriptAssembler.clear()
    }

    private fun submitAudioChunk(chunk: AudioPcmWavChunk) {
        if (!cloudAudioTranscriptionEnabled) return
        val config = savedCoreConfig
        if (!coreConnectionReady || config == null) {
            audioTranscriptionStatus = "Core connection is not ready. This chunk was discarded without upload."
            audioChunksDropped += 1L
            return
        }
        if (audioTranscriptionJob?.isActive == true) {
            // Keep memory and network use bounded: never queue microphone audio
            // behind a slow provider request.
            audioChunksDropped += 1L
            audioTranscriptionStatus = "A previous transcription is still running. This chunk was discarded (no queue)."
            return
        }

        audioTranscriptionStatus = "Sending audio chunk ${chunk.chunkIndex + 1} (${chunk.durationMs} ms) to your NEXUS Core Worker…"
        audioTranscriptionJob = activityScope.launch {
            try {
                val result = runInterruptible(Dispatchers.IO) {
                    NexusCoreApiClient(config).transcribeAudioChunk(
                        wavPcm16Mono = chunk.wavPcm16Mono,
                        durationMs = chunk.durationMs,
                    )
                }
                val entry = "Chunk ${chunk.chunkIndex + 1} · ${chunk.durationMs} ms\n${result.transcript}"
                audioTranscriptOutput = (audioTranscriptOutput + "\n\n" + entry).takeLast(MAX_AUDIO_TRANSCRIPT_CHARS)
                audioTranscriptionStatus =
                    "Transcribed by ${result.model}" +
                    (result.latencyMs?.let { " · ${it} ms" } ?: "") +
                    ". Audio was not stored by this endpoint."
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: CoreApiException) {
                audioTranscriptionStatus = "Transcription rejected (${failure.code}): ${failure.message}"
            } catch (failure: Exception) {
                audioTranscriptionStatus =
                    "Cloud transcription failed: ${failure.message ?: failure.javaClass.simpleName}"
            } finally {
                audioTranscriptionJob = null
            }
        }
    }

    private fun stopMicrophoneCapture() {
        stopMicrophoneCapture(flushPartial = true)
    }

    private fun stopMicrophoneCapture(flushPartial: Boolean) {
        val job = audioCaptureJob
        if (job == null || !job.isActive) return
        audioStopRequested = true
        flushPartialAudioOnStop = flushPartial
        audioCaptureStatus = "Stopping microphone capture…"
        if (!flushPartial) {
            audioTranscriptionJob?.cancel()
            clearPendingOfflineAudioChunks()
            audioTranscriptionCheckJob?.cancel()
            audioTranscriptionStatus = if (cloudAudioTranscriptionEnabled) {
                "Microphone stopped. Pending cloud work was cancelled where possible; an already transmitted request may not be recallable. Local audio buffers were cleared."
            } else {
                "Microphone stopped. Pending offline transcription was cancelled and queued audio buffers were cleared."
            }
        }
        job.cancel()
    }

    private fun registerScreenShareStatusReceiver() {
        if (screenShareReceiverRegistered) return
        val filter = IntentFilter(ScreenCaptureService.ACTION_STATUS_CHANGED)
        // Use the AndroidX compatibility API on every supported API level so
        // this app-private status broadcast is never exported to other apps.
        ContextCompat.registerReceiver(
            this,
            screenShareStatusReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        screenShareReceiverRegistered = true
    }

    private fun startScreenFrameCollector() {
        if (screenFrameCollectorJob?.isActive == true) return
        screenFrameCollectorJob = activityScope.launch {
            try {
                while (isScreenSharing) {
                    val frame = ScreenFrameDelivery.receive()
                    val previous = latestScreenFrame
                    latestScreenFrame = frame
                    previous?.close()
                    hasLatestScreenFrame = true
                    screenShareStatus = "Screen sharing active · latest bounded frame ready for local analysis."
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } finally {
                if (!isScreenSharing) screenFrameCollectorJob = null
            }
        }
    }

    private fun analyzeLatestScreenFrame() {
        val frame = latestScreenFrame
        if (!isScreenSharing || frame == null || frame.isClosed) {
            screenAnalysisStatus = "Start screen sharing and wait for a fresh frame before analysis."
            return
        }
        if (!ScreenCapturePolicy.isFrameFresh(frame.capturedAtNs, SystemClock.elapsedRealtimeNanos())) {
            frame.close()
            if (latestScreenFrame === frame) latestScreenFrame = null
            hasLatestScreenFrame = false
            screenAnalysisStatus = "The latest shared-screen frame is stale. Wait for a fresh frame before analyzing."
            return
        }
        val runtime = modelRuntime
        if (!localModelState.canStartLiveSession || runtime?.isReady != true) {
            screenAnalysisStatus = "Import and initialize a compatible local LiteRT-LM model first. No screen content was uploaded."
            return
        }
        if (!canStartLocalModelOperation()) {
            screenAnalysisStatus = "Finish or stop the current model operation before analyzing the shared screen."
            return
        }
        val inputBytes = frame.copyJpegBytes()
        screenAnalysisOutput = ""
        screenAnalysisStatus = "Analyzing the newest shared-screen frame locally…"
        screenAnalysisJob = activityScope.launch {
            val accumulator = LocalInferenceResponseAccumulator()
            try {
                runtime.streamMultimodalBytes(
                    prompt = "Describe the current Android screen. Identify the active app, visible interface, important text and controls, and what appears to be happening. Be precise; distinguish readable text from inference.",
                    imageBytes = inputBytes,
                ).collect { message ->
                    accumulator.accept(message)
                    screenAnalysisOutput = accumulator.text.takeLast(MAX_CAMERA_OUTPUT_CHARS)
                }
                screenAnalysisStatus = when (accumulator.outcomeAfterNormalCompletion()) {
                    LocalInferenceResponseOutcome.COMPLETE -> "Shared-screen frame analyzed locally. Temporary image bytes wiped."
                    LocalInferenceResponseOutcome.DISPLAY_TRUNCATED -> "Analysis completed; displayed response was capped. Temporary image bytes wiped."
                    LocalInferenceResponseOutcome.EMPTY_RESPONSE -> "The local model returned no readable screen analysis."
                    LocalInferenceResponseOutcome.INTERRUPTED -> "Screen analysis was interrupted."
                }
            } catch (cancelled: CancellationException) {
                screenAnalysisStatus = "Screen analysis cancelled."
                throw cancelled
            } catch (failure: OutOfMemoryError) {
                screenAnalysisStatus = "Android ran out of memory during screen analysis. The request was stopped."
            } catch (failure: Exception) {
                screenAnalysisStatus = "Local screen analysis failed: ${failure.message ?: failure.javaClass.simpleName}"
            } finally {
                inputBytes.fill(0)
                screenAnalysisJob = null
            }
        }
    }

    private fun startScreenSharing() {
        if (isScreenSharing) return
        val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        screenShareStatus = "Waiting for Android's screen-sharing approval…"
        isScreenShareConsentPending = true
        if (isCapturingAudio) {
            // Start the microphone foreground-service type while the Activity is
            // visible, then promote the same service after projection consent.
            try {
                microphoneForegroundServiceRequested = true
                ContextCompat.startForegroundService(
                    applicationContext,
                    ScreenCaptureService.microphoneOnlyIntent(this),
                )
            } catch (failure: Exception) {
                microphoneForegroundServiceRequested = false
                screenShareStatus = "Could not prepare microphone capture for screen sharing: ${failure.message ?: failure.javaClass.simpleName}"
                return
            }
        }
        screenCaptureLauncher.launch(manager.createScreenCaptureIntent())
    }

    private fun stopScreenSharing() {
        if (!isScreenSharing) return
        if (isCapturingAudio && microphoneForegroundServiceRequested) {
            startService(ScreenCaptureService.stopProjectionKeepMicrophoneIntent(this))
        } else {
            startService(ScreenCaptureService.stopIntent(this))
        }
        isScreenSharing = false
        screenShareStartedWithMicrophone = false
        screenFrameCollectorJob?.cancel()
        screenFrameCollectorJob = null
        latestScreenFrame?.close()
        latestScreenFrame = null
        hasLatestScreenFrame = false
        screenAnalysisJob?.cancel()
        ScreenFrameDelivery.clearPending()
        screenShareStatus = "Stopping screen sharing…"
    }

    private fun startCameraCapture() {
        if (isCameraActive || cameraSession != null) return
        val permissionGranted =
            checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (!CameraCapturePolicy.canStart(permissionGranted, alreadyActive = false)) {
            cameraStatus = "Android camera permission is required. The camera remains off until you grant it."
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            return
        }
        isCameraActive = true
        hasLatestCameraFrame = false
        cameraStatus = "Opening the ${cameraFacingName()} camera preview and memory-only frame analyzer…"
        bindCameraPreviewIfReady()
    }

    private fun onCameraPreviewViewChanged(view: PreviewView?) {
        if (cameraPreviewView === view) return
        cameraPreviewView = view
        if (view == null) {
            if (isCameraActive || cameraSession != null) {
                stopCameraCapture("Camera preview closed. Camera has stopped.")
            }
        } else if (isCameraActive) {
            bindCameraPreviewIfReady()
        }
    }

    private fun bindCameraPreviewIfReady() {
        if (!isCameraActive || cameraSession != null) return
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            isCameraActive = false
            hasLatestCameraFrame = false
            cameraStatus = "Camera permission is unavailable. Camera remains off."
            return
        }
        val view = cameraPreviewView
        if (view == null) {
            cameraStatus = "Preparing the camera preview surface…"
            return
        }

        val frameBuffer = LatestOnlyLiveVideoFrameBuffer()
        lateinit var session: CameraXLiveAnalysisSession
        session = CameraXLiveAnalysisSession(
            context = applicationContext,
            lifecycleOwner = this,
            frameBuffer = frameBuffer,
            previewView = view,
            lensFacing = cameraLensFacing,
            onReady = {
                if (cameraSession === session && isCameraActive) {
                    cameraStatus = "${cameraFacingName()} camera active · one sampled frame maximum · memory only. Nothing reaches the model until you tap Analyze latest frame."
                } else {
                    session.close()
                }
            },
            onFrameAvailable = {
                runOnUiThread {
                    if (cameraSession === session && isCameraActive) {
                        hasLatestCameraFrame = frameBuffer.depth > 0
                        cameraStatus = "${cameraFacingName()} camera active · newest bounded frame ready in memory."
                    }
                }
            },
            onFailure = { message ->
                if (cameraSession === session) {
                    cameraSession = null
                    cameraFrameBuffer = null
                    isCameraActive = false
                    hasLatestCameraFrame = false
                    cameraStatus = message
                    session.close()
                }
            },
        )
        cameraFrameBuffer = frameBuffer
        cameraSession = session
        session.start()
    }

    private fun toggleCameraFacing() {
        if (!isCameraActive) {
            cameraStatus = "Start the camera preview before switching between front and back cameras."
            return
        }
        if (isCapturingCameraImage || isAnalyzingCameraImage || cameraImageJob?.isActive == true) {
            cameraStatus = "Finish or cancel the current image analysis before switching cameras."
            return
        }
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            stopCameraCapture("Camera permission was revoked. Camera remains off.")
            return
        }

        val nextFacing = if (cameraLensFacing == CameraSelector.LENS_FACING_BACK) {
            CameraSelector.LENS_FACING_FRONT
        } else {
            CameraSelector.LENS_FACING_BACK
        }
        val previousSession = cameraSession
        cameraSession = null
        cameraFrameBuffer = null
        hasLatestCameraFrame = false
        previousSession?.close()
        cameraLensFacing = nextFacing
        cameraStatus = "Switching to the ${cameraFacingName()} camera…"
        bindCameraPreviewIfReady()
    }

    private fun cameraFacingName(): String =
        if (cameraLensFacing == CameraSelector.LENS_FACING_FRONT) "front" else "back"

    private fun stopCameraCapture(
        message: String = "Camera stopped. No video was recorded.",
    ) {
        val previous = cameraSession
        cameraSession = null
        cameraFrameBuffer = null
        hasLatestCameraFrame = false
        isCameraActive = false
        previous?.close()
        cameraImageJob?.cancel()
        cameraStatus = message
    }

    private fun captureAndAnalyzeCameraImage() {
        val frameBuffer = cameraFrameBuffer
        if (!isCameraActive || cameraSession == null || frameBuffer == null) {
            cameraAnalysisStatus = "Start the camera preview before analyzing a frame."
            return
        }
        if (!hasLatestCameraFrame || frameBuffer.depth == 0) {
            cameraAnalysisStatus = "Waiting for a fresh sampled frame. Keep the camera preview open and try again."
            return
        }
        val runtime = modelRuntime
        if (!localModelState.canStartLiveSession || runtime?.isReady != true) {
            cameraAnalysisStatus = "Import and initialize a compatible local LiteRT-LM model before local image analysis. No image was uploaded."
            return
        }
        if (!canStartLocalModelOperation()) {
            cameraAnalysisStatus =
                "Finish the active chat, resolve its tool approval, or stop the current model operation before analyzing a camera frame."
            return
        }

        cameraAnalysisOutput = ""
        isCapturingCameraImage = true
        isAnalyzingCameraImage = false
        cameraAnalysisStatus = "Taking the newest sampled frame from the one-frame memory buffer. Nothing is submitted automatically."

        cameraImageJob = activityScope.launch {
            var frame: LiveVideoFrame? = null
            var modelInputBytes: ByteArray? = null
            try {
                frame = frameBuffer.takeLatest()
                    ?: error("No fresh camera frame was available. Wait for the next sample and try again.")
                hasLatestCameraFrame = frameBuffer.depth > 0
                val ownedFrame = checkNotNull(frame)
                cameraAnalysisStatus = "Encoding one bounded camera frame in memory…"
                modelInputBytes = withContext(NonCancellable + Dispatchers.IO) {
                    try {
                        Yuv420888JpegEncoder().encode(ownedFrame)
                    } finally {
                        ownedFrame.close()
                    }
                }
                currentCoroutineContext().ensureActive()
                isCapturingCameraImage = false
                isAnalyzingCameraImage = true
                cameraAnalysisStatus = "Analyzing the requested frame with local LiteRT-LM. No network request is made."
                val encoded = checkNotNull(modelInputBytes)
                val inputBytes = encoded.size
                val accumulator = LocalInferenceResponseAccumulator()
                runtime.streamMultimodalBytes(
                    prompt = CAMERA_IMAGE_PROMPT,
                    imageBytes = encoded,
                ).collect { message ->
                    accumulator.accept(message)
                    cameraAnalysisOutput = accumulator.text.takeLast(MAX_CAMERA_OUTPUT_CHARS)
                }

                cameraAnalysisStatus = when (accumulator.outcomeAfterNormalCompletion()) {
                    LocalInferenceResponseOutcome.COMPLETE ->
                        "Local frame analysis completed · $inputBytes bytes · frame and JPEG buffers wiped."
                    LocalInferenceResponseOutcome.DISPLAY_TRUNCATED ->
                        "Local frame analysis completed; displayed text was capped · $inputBytes bytes · buffers wiped."
                    LocalInferenceResponseOutcome.EMPTY_RESPONSE ->
                        "The local model returned no text for this frame. This is not counted as a successful analysis."
                    LocalInferenceResponseOutcome.INTERRUPTED ->
                        "Local frame analysis was interrupted."
                }
            } catch (cancelled: CancellationException) {
                cameraAnalysisStatus = "Local camera analysis cancelled. In-memory frame and JPEG buffers will be wiped."
                throw cancelled
            } catch (failure: OutOfMemoryError) {
                cameraAnalysisStatus = "Android ran out of memory while encoding or analyzing this frame. The request was stopped."
            } catch (failure: Exception) {
                cameraAnalysisStatus =
                    "Local camera analysis failed: ${failure.message ?: failure.javaClass.simpleName}. No cloud fallback was attempted."
            } finally {
                isCapturingCameraImage = false
                isAnalyzingCameraImage = false
                withContext(NonCancellable + Dispatchers.IO) {
                    frame?.close()
                    modelInputBytes?.fill(0)
                }
                hasLatestCameraFrame = isCameraActive && cameraFrameBuffer?.depth == 1
                cameraImageJob = null
            }
        }
    }

    private fun cancelCameraAnalysis() {
        if (cameraImageJob?.isActive == true) {
            cameraAnalysisStatus = "Cancelling local camera analysis…"
            cameraImageJob?.cancel()
        }
    }

    private fun prepareCameraImageForLocalModel(source: File, destination: File): Long {
        check(CameraCapturePolicy.isSourceCaptureSizeAllowed(source.length())) {
            "The captured JPEG is empty or larger than the 24 MiB source bound."
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(source.absolutePath, bounds)
        val sourceWidth = bounds.outWidth
        val sourceHeight = bounds.outHeight
        check(sourceWidth > 0 && sourceHeight > 0) {
            "The camera returned an invalid JPEG image."
        }

        // CameraX writes orientation metadata into JPEG EXIF. Normalize it before
        // resizing so the model receives upright pixels, not a rotated bitmap.
        val exif = ExifInterface(source)
        val rotationDegrees = exif.rotationDegrees
        val flipHorizontal = exif.isFlipped
        check(rotationDegrees in setOf(0, 90, 180, 270)) {
            "The camera JPEG contains an unsupported EXIF rotation."
        }
        val swapsDimensions = rotationDegrees == 90 || rotationDegrees == 270
        val orientedWidth = if (swapsDimensions) sourceHeight else sourceWidth
        val orientedHeight = if (swapsDimensions) sourceWidth else sourceHeight
        val dimensions = CameraCapturePolicy.boundedDimensions(orientedWidth, orientedHeight)
            ?: error("The camera returned an unsupported image size.")
        val sampleSize = CameraCapturePolicy.decodeSampleSize(sourceWidth, sourceHeight)
        val decoded = BitmapFactory.decodeFile(
            source.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sampleSize },
        ) ?: error("The captured JPEG could not be decoded.")

        var oriented: Bitmap = decoded
        try {
            if (rotationDegrees != 0 || flipHorizontal) {
                val transform = Matrix().apply {
                    setRotate(rotationDegrees.toFloat())
                    if (flipHorizontal) {
                        // ExifInterface defines orientation as flip first, then rotate.
                        preScale(-1f, 1f)
                    }
                }
                oriented = Bitmap.createBitmap(
                    decoded, 0, 0, decoded.width, decoded.height, transform, true,
                )
            }

            val normalized = if (
                oriented.width != dimensions.width || oriented.height != dimensions.height
            ) {
                Bitmap.createScaledBitmap(oriented, dimensions.width, dimensions.height, true)
            } else {
                oriented
            }
            try {
                FileOutputStream(destination).use { output ->
                    check(normalized.compress(Bitmap.CompressFormat.JPEG, CAMERA_JPEG_QUALITY, output)) {
                        "The local camera image could not be encoded."
                    }
                    output.flush()
                }
            } finally {
                if (normalized !== oriented && normalized !== decoded) normalized.recycle()
            }
        } finally {
            if (oriented !== decoded) oriented.recycle()
            decoded.recycle()
        }

        val outputBytes = destination.length()
        if (!CameraCapturePolicy.isModelInputSizeAllowed(outputBytes)) {
            destination.delete()
            error("The resized model image exceeds the 6 MiB inference input bound.")
        }
        return outputBytes
    }

    private fun cleanupStaleCameraFiles() {
        activityScope.launch(Dispatchers.IO) {
            cacheDir.listFiles()
                ?.filter {
                    it.name.startsWith("nexus-camera-source-") ||
                        it.name.startsWith("nexus-camera-input-") ||
                        it.name.startsWith("nexus-chat-source-") ||
                        it.name.startsWith("nexus-chat-input-")
                }
                ?.forEach { it.delete() }
        }
    }

    private fun runDeviceSelfTest() {
        if (isRunningDeviceSelfTest) return
        isRunningDeviceSelfTest = true
        deviceSelfTestStatus = "Running"
        deviceSelfTestSummary = "Running safe, local-only checks. No permission prompts or network requests will be made."

        val inputs = DeviceSelfTestInputs(
            coreConfigured = hasSavedCoreCredentials,
            coreConnectionReady = coreConnectionReady,
            localModelImported = localModelState.displayName != null,
            localModelIntegrityVerified = localModelState.integrityVerified,
            localModelEngineReady = localModelState.engineReady,
            accessibilityEnabled = gateState.accessibilityEnabled,
            accessibilityServiceConnected = gateState.serviceConnected,
            offlineAsrPackInstalled = naraSarInstalled,
            offlineVoicePackInstalled = ttsVoiceInstalled,
            localInferenceSmokeTestAttempted = lastLocalInferenceSmokeTestAttempted,
            localInferenceSmokeTestPassed = lastLocalInferenceSmokeTestPassed,
            localInferenceSmokeTestRunning = isRunningInference,
            localInferenceSmokeTestCancelled = lastLocalInferenceSmokeTestCancelled,
            localInferenceSmokeTestFailureCode = lastLocalInferenceSmokeTestFailureCode,
            localInferenceSmokeTestDurationMs = lastLocalInferenceTotalDurationMs,
            localInferenceFirstTokenDurationMs = lastLocalInferenceFirstTokenDurationMs,
        )

        activityScope.launch {
            try {
                val report = withContext(Dispatchers.IO) {
                    DeviceSelfTestRunner(applicationContext).run(inputs)
                }
                val encoded = DeviceSelfTestReportSerializer.serialize(report)
                deviceSelfTestReportText = encoded
                githubReportUploadStatus = "Not uploaded · review the report before sending it to GitHub."
                githubReportUploadUrl = ""
                val saved = withContext(Dispatchers.IO) { persistDeviceSelfTestReport(encoded) }
                val totals = report.checks.groupingBy { it.status }.eachCount()
                val pass = totals[DeviceSelfTestStatus.PASS] ?: 0
                val fail = totals[DeviceSelfTestStatus.FAIL] ?: 0
                val blocked = totals[DeviceSelfTestStatus.BLOCKED] ?: 0
                val notRun = totals[DeviceSelfTestStatus.NOT_RUN] ?: 0
                val diagnosticDurationMs = report.checks
                    .firstOrNull { it.testId == "diagnostics.checks_runtime" }?.durationMs ?: 0L
                val firstTokenDurationMs = report.checks
                    .firstOrNull { it.testId == "model.first_token_latency" && it.status == DeviceSelfTestStatus.PASS }
                    ?.durationMs
                val timingSummary = buildString {
                    append("$diagnosticDurationMs ms local diagnostics")
                    firstTokenDurationMs?.let { append(" · $it ms model first-token latency (last local test)") }
                }
                deviceSelfTestStatus = "Report ready"
                deviceSelfTestSummary = "$pass PASS · $fail FAIL · $blocked BLOCKED · $notRun NOT RUN · $timingSummary. " +
                    if (saved) {
                        "Saved privately on this phone. Review it before choosing GitHub upload or Android sharing."
                    } else {
                        "Report is ready to share, but private local storage could not save a copy."
                    }
            } catch (cancelled: CancellationException) {
                deviceSelfTestStatus = "Cancelled"
                deviceSelfTestSummary = "The safe device self-test was cancelled."
                throw cancelled
            } catch (_: Exception) {
                deviceSelfTestStatus = "Failed"
                deviceSelfTestSummary = "The diagnostic report could not be generated. No external data was uploaded."
                deviceSelfTestReportText = ""
            } finally {
                isRunningDeviceSelfTest = false
            }
        }
    }

    private fun readPersistedDeviceSelfTestReport(): String? {
        val reportFile = File(filesDir, "diagnostics/latest-device-self-test.json")
        if (!reportFile.isFile || reportFile.length() !in 1L..DeviceSelfTestReportSerializer.MAX_REPORT_BYTES.toLong()) {
            return null
        }
        val encoded = runCatching { reportFile.readText(Charsets.UTF_8) }.getOrNull() ?: return null
        return encoded.takeIf { DeviceSelfTestReportSerializer.isValidSerialized(it) }
    }

    private fun persistDeviceSelfTestReport(content: String): Boolean = runCatching {
        require(content.toByteArray(Charsets.UTF_8).size <= DeviceSelfTestReportSerializer.MAX_REPORT_BYTES)
        val directory = File(filesDir, "diagnostics")
        check(directory.exists() || directory.mkdirs()) { "DIAGNOSTICS_DIRECTORY_UNAVAILABLE" }
        val temporary = File(directory, "latest-device-self-test.json.tmp")
        val destination = File(directory, "latest-device-self-test.json")
        FileOutputStream(temporary).use { output ->
            output.write(content.toByteArray(Charsets.UTF_8))
            output.fd.sync()
        }
        check(temporary.renameTo(destination)) { "DIAGNOSTICS_REPORT_ATOMIC_RENAME_FAILED" }
        true
    }.getOrDefault(false)

    private fun shareDeviceSelfTestReport() {
        val report = deviceSelfTestReportText
        if (report.isBlank()) return
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "NEXUS Skydive device self-test report")
            putExtra(Intent.EXTRA_TEXT, report)
        }
        try {
            startActivity(Intent.createChooser(intent, "Share device self-test report"))
        } catch (_: ActivityNotFoundException) {
            deviceSelfTestStatus = "Share unavailable"
            deviceSelfTestSummary = "Android did not provide a compatible share destination. The report remains saved privately on this phone."
        }
    }

    private fun saveGitHubReportToken() {
        if (isSavingGitHubReportToken || isUploadingGitHubReport) return
        val token = GitHubReportPolicy.normalizeFineGrainedToken(githubReportTokenInput)
        if (token == null) {
            githubReportCredentialStatus =
                "Enter a valid GitHub fine-grained token beginning with github_pat_."
            return
        }
        isSavingGitHubReportToken = true
        githubReportCredentialStatus = "Checking repository access before encrypting the token…"
        activityScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    GitHubDeviceReportClient(token).verifyRepositoryAccess()
                    githubReportCredentialStore.save(token)
                }
                githubReportTokenInput = ""
                hasSavedGitHubReportToken = true
                githubReportCredentialStatus =
                    "Token encrypted with Android Keystore. Contents: write permission is checked when you upload."
            } catch (failure: GitHubDeviceReportException) {
                githubReportCredentialStatus = githubReportUserMessage(failure.code)
            } catch (_: Exception) {
                githubReportCredentialStatus =
                    "GitHub token could not be verified or saved. No plaintext fallback was used."
            } finally {
                isSavingGitHubReportToken = false
            }
        }
    }

    private fun forgetGitHubReportToken() {
        if (isSavingGitHubReportToken || isUploadingGitHubReport) return
        activityScope.launch {
            try {
                withContext(Dispatchers.IO) { githubReportCredentialStore.clear() }
                githubReportTokenInput = ""
                hasSavedGitHubReportToken = false
                githubReportCredentialStatus = "GitHub report token removed from this phone."
                githubReportUploadStatus = "Not uploaded · no GitHub token is saved."
                githubReportUploadUrl = ""
            } catch (_: Exception) {
                githubReportCredentialStatus = "GitHub report token could not be completely removed."
            }
        }
    }

    private fun uploadDeviceSelfTestReport() {
        if (isUploadingGitHubReport || isRunningDeviceSelfTest || isSavingGitHubReportToken) return
        val report = deviceSelfTestReportText
        if (!DeviceSelfTestReportSerializer.isValidSerialized(report)) {
            githubReportUploadStatus = "Upload blocked · no valid self-test report is available."
            return
        }
        if (!hasSavedGitHubReportToken) {
            githubReportUploadStatus = "Upload blocked · configure a fine-grained GitHub token first."
            return
        }

        isUploadingGitHubReport = true
        githubReportUploadStatus = "Uploading the reviewed diagnostic report to the report branch…"
        activityScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val token = githubReportCredentialStore.load()
                        ?: throw GitHubDeviceReportException("GITHUB_REPORT_TOKEN_INVALID")
                    GitHubDeviceReportClient(token).uploadReport(report)
                }
                githubReportUploadUrl = result.fileUrl
                val commitLabel = result.commitSha?.take(7) ?: "created"
                githubReportUploadStatus = if (result.alreadyPresent) {
                    "Already uploaded · no duplicate commit was created."
                } else {
                    "Uploaded · commit $commitLabel."
                }
                deviceSelfTestSummary =
                    "Device self-test report is stored locally and available on GitHub. " +
                    "The upload contains only the reviewed diagnostic JSON."
            } catch (cancelled: CancellationException) {
                githubReportUploadStatus = "Upload cancelled. The local report remains saved on this phone."
                throw cancelled
            } catch (failure: GitHubDeviceReportException) {
                githubReportUploadStatus = githubReportUserMessage(failure.code) +
                    " The local diagnostic report remains saved on this phone."
            } catch (_: Exception) {
                githubReportUploadStatus =
                    "GitHub upload failed. No alternate destination was tried; the local report remains saved."
            } finally {
                isUploadingGitHubReport = false
            }
        }
    }

    private fun githubReportUserMessage(code: String): String = when (code) {
        "GITHUB_REPORT_TOKEN_INVALID", "GITHUB_REPORT_TOKEN_REJECTED" ->
            "GitHub rejected the token. Replace it with a valid fine-grained token."
        "GITHUB_REPORT_PERMISSION_OR_RATE_LIMIT" ->
            "GitHub denied the request or rate-limited it. Confirm repository Contents: write permission."
        "GITHUB_REPORT_REPOSITORY_OR_REF_NOT_FOUND", "GITHUB_REPORT_REPOSITORY_MISMATCH" ->
            "The configured GitHub repository or report branch could not be verified."
        "GITHUB_REPORT_NETWORK_UNAVAILABLE", "GITHUB_REPORT_TIMEOUT" ->
            "GitHub could not be reached. Check the network and retry manually."
        "GITHUB_REPORT_SERVICE_UNAVAILABLE" ->
            "GitHub is temporarily unavailable. The report is still stored locally."
        "GITHUB_REPORT_RESPONSE_TOO_LARGE" ->
            "GitHub returned an unexpected oversized response. The report was not marked uploaded."
        "GITHUB_REPORT_PATH_CONFLICT", "GITHUB_REPORT_EXISTING_FILE_UNVERIFIABLE" ->
            "A report file already exists at this path but does not match this report. No overwrite was attempted; the local report remains saved."
        else -> "GitHub report operation failed ($code). The local report remains available."
    }

    private fun clearCoreSettings() {
        if (isTestingCoreConnection) return
        activityScope.launch {
            try {
                withContext(Dispatchers.IO) { coreCredentialStore.clear() }
                savedCoreConfig = null
                hasSavedCoreCredentials = false
                coreEndpointInput = ""
                coreTokenInput = ""
                coreConnectionReady = false
                coreConnectionStatus = "Core credentials removed from this phone."
                planOutput = ""
                planStatus = "Connect NEXUS Core to create a cloud task proposal."
            } catch (_: Exception) {
                coreConnectionStatus = "Could not completely clear Core settings."
                coreConnectionReady = false
            }
        }
    }

    /**
     * Disarm the device-action gate synchronously, then reconcile the native
     * coordinator off the UI thread. The coordinator may be waiting for a
     * bounded in-flight adapter call while holding its serialization lock.
     */
    private fun requestNativeEmergencyStop() {
        // The gate transition is synchronous and independent of the coordinator lock.
        ExecutionGate.emergencyStop()
        gateState = ExecutionGate.snapshot()
        taskExecutionStatus = "Emergency stop engaged. Device actions are disarmed; pending task approval cleanup is running."

        // Use the process-level cleanup scope so Activity teardown or rotation cannot
        // cancel approval revocation after the immediate gate disarm.
        nativeCleanupScope.launch {
            val cleanupResult = runCatching {
                agentTaskExecutionCoordinator.emergencyStop()
            }
            val taskSnapshot = runCatching { agentTaskGraphStore.list() }
            val receiptSnapshot = runCatching { agentTaskExecutionJournal.records() }

            withContext(Dispatchers.Main.immediate) {
                if (isFinishing || isDestroyed) return@withContext

                pendingTaskApproval = agentTaskExecutionCoordinator.pendingApproval()
                taskSnapshot.onSuccess { graphs ->
                    agentTaskGraphs = graphs
                    agentTaskStorageStatus = if (graphs.isEmpty()) {
                        "App-private task storage is ready. No native task graphs have been accepted yet."
                    } else {
                        "Loaded ${graphs.size} local task record(s). No task is resumed automatically."
                    }
                }.onFailure { failure ->
                    agentTaskStorageStatus = "Task records are unavailable (${(failure as? AgentTaskGraphStoreException)?.code ?: "TASK_STORE_UNAVAILABLE"}); the existing snapshot was preserved."
                }
                receiptSnapshot.onSuccess { receipts ->
                    agentTaskExecutionReceipts = receipts
                }.onFailure {
                    agentTaskExecutionReceipts = emptyList()
                }

                taskExecutionStatus = when {
                    cleanupResult.isFailure ->
                        "Emergency stop remains engaged. Pending approval cleanup failed; inspect local task state before starting another action."
                    taskSnapshot.isFailure || receiptSnapshot.isFailure ->
                        "Emergency stop remains engaged and pending approval cleanup ran, but local task or receipt data could not be refreshed. Inspect local state before another action."
                    else ->
                        "Emergency stop remains engaged. The gate is disarmed and any unconsumed task approval was revoked. A platform call already in progress cannot be forcibly interrupted; its final app state remains unverified."
                }
            }
        }
    }

    private fun runNativeTaskOperation(
        label: String,
        operation: () -> String,
    ) {
        if (isExecutingLocalTask) return
        isExecutingLocalTask = true
        activityScope.launch {
            val operationResult = withContext(Dispatchers.IO) {
                runCatching(operation)
            }
            val taskSnapshot = withContext(Dispatchers.IO) {
                runCatching { agentTaskGraphStore.list() }
            }
            val receiptSnapshot = withContext(Dispatchers.IO) {
                runCatching { agentTaskExecutionJournal.records() }
            }
            if (operationResult.isSuccess) {
                taskExecutionStatus = operationResult.getOrThrow()
            } else {
                val failure = operationResult.exceptionOrNull()
                taskExecutionStatus = when (failure) {
                    is AgentTaskGraphStoreException ->
                        "$label rejected (${failure.code}). No action was automatically retried."
                    is AgentTaskExecutionJournalException ->
                        "$label stopped because the durable execution receipt failed (${failure.code})."
                    is AgentTaskExecutionCoordinatorException ->
                        "$label rejected (${failure.code}). No action was automatically retried."
                    else ->
                        "$label failed (${failure?.message ?: failure?.javaClass?.simpleName ?: "unknown error"})."
                }
            }
            taskSnapshot.onSuccess { graphs ->
                agentTaskGraphs = graphs
                agentTaskStorageStatus = if (graphs.isEmpty()) {
                    "App-private task storage is ready. No native task graphs have been accepted yet."
                } else {
                    "Loaded ${graphs.size} local task record(s). No task is resumed automatically."
                }
            }.onFailure { failure ->
                agentTaskStorageStatus = "Task records are unavailable (${(failure as? AgentTaskGraphStoreException)?.code ?: "TASK_STORE_UNAVAILABLE"}); the existing snapshot was preserved."
            }
            receiptSnapshot.onSuccess { receipts ->
                agentTaskExecutionReceipts = receipts
            }.onFailure { failure ->
                agentTaskExecutionReceipts = emptyList()
                taskExecutionStatus = "Execution receipt journal unavailable (${(failure as? AgentTaskExecutionJournalException)?.code ?: "EXECUTION_JOURNAL_UNAVAILABLE"}); no result was inferred."
            }
            pendingTaskApproval = agentTaskExecutionCoordinator.pendingApproval()
            isExecutingLocalTask = false
        }
    }

    private fun createNativeLocalTask(
        objective: String,
        successCriteria: String,
        toolName: String,
        packageName: String,
        reason: String,
    ) {
        runNativeTaskOperation("Local task creation") {
            val rawArguments = when (toolName) {
                "get_skydive_status" -> emptyMap()
                "open_installed_app" -> mapOf("package_name" to packageName, "reason" to reason)
                else -> throw AgentTaskExecutionCoordinatorException("TOOL_NOT_REGISTERED")
            }
            val proposal = AgentToolPolicy.parse(toolName, rawArguments)
                ?: throw AgentTaskExecutionCoordinatorException("TOOL_ARGUMENTS_INVALID")
            val step = AgentTaskStepPlan(
                id = if (toolName == "get_skydive_status") "read-status" else "open-app",
                description = proposal.title,
                acceptanceCriteria = successCriteria,
                toolName = proposal.name,
                arguments = proposal.arguments,
                timeoutMs = 25_000L,
            )
            val graph = agentTaskExecutionCoordinator.createLocalTask(
                AgentTaskGraphInput(
                    objective = objective,
                    successCriteria = successCriteria,
                    steps = listOf(step),
                    budget = AgentTaskBudget(maxSteps = 1, maxToolCalls = 1, maxElapsedMs = 60_000L),
                    knownLimitations = listOf(
                        "M1.4 records Android dispatch acceptance only; independent post-action verification belongs to M1.5.",
                    ),
                    id = "nx-task-${UUID.randomUUID().toString().replace("-", "").take(12)}",
                ),
                System.currentTimeMillis(),
            )
            "Local task ${graph.id} created as PROPOSED. It will not run until you explicitly accept it and approve its exact step."
        }
    }

    private fun acceptNativeLocalTask(taskId: String, expectedRevision: Long) {
        runNativeTaskOperation("Local task acceptance") {
            val graph = agentTaskExecutionCoordinator.acceptLocalTask(
                taskId, expectedRevision, System.currentTimeMillis(),
            )
            "Task ${graph.id} accepted locally. Request approval for its ready step when you are ready."
        }
    }

    private fun requestNativeTaskApproval(taskId: String, stepId: String, expectedRevision: Long) {
        runNativeTaskOperation("Approval request") {
            val view = agentTaskExecutionCoordinator.requestApproval(
                taskId = taskId,
                stepId = stepId,
                expectedRevision = expectedRevision,
                nowEpochMs = System.currentTimeMillis(),
                nowElapsedRealtimeMs = SystemClock.elapsedRealtime(),
            )
            "One-shot approval prepared for ${view.toolName}, target ${view.targetIdentity}. It expires after 30 seconds."
        }
    }

    private fun approveNativeTaskStep(taskId: String, stepId: String, expectedRevision: Long) {
        runNativeTaskOperation("Approved task dispatch") {
            when (val result = agentTaskExecutionCoordinator.approve(
                taskId = taskId,
                stepId = stepId,
                expectedRevision = expectedRevision,
                nowEpochMs = System.currentTimeMillis(),
                nowElapsedRealtimeMs = SystemClock.elapsedRealtime(),
            )) {
                is AgentTaskExecutionResult.AcceptedUnverified ->
                    "ACCEPTED_UNVERIFIED: ${result.platformResult}. This is not proof of the requested outcome."
                is AgentTaskExecutionResult.Failed ->
                    "FAILED before a confirmed side effect: ${result.reason}"
                is AgentTaskExecutionResult.OutcomeUnknown ->
                    "OUTCOME_UNKNOWN: ${result.reason} Manual device inspection is required; no retry was attempted."
            }
        }
    }

    private fun denyNativeTaskStep(taskId: String, stepId: String, expectedRevision: Long) {
        runNativeTaskOperation("Approval denial") {
            val graph = agentTaskExecutionCoordinator.deny(
                taskId, stepId, expectedRevision, System.currentTimeMillis(),
            )
            "Approval denied. Task ${graph.id} was cancelled; no tool was dispatched."
        }
    }

    private fun pauseNativeLocalTask(taskId: String, expectedRevision: Long) {
        runNativeTaskOperation("Task pause") {
            val graph = agentTaskExecutionCoordinator.pause(
                taskId, expectedRevision, System.currentTimeMillis(),
            )
            "Task ${graph.id} paused. Any pending approval was revoked."
        }
    }

    private fun resumeNativeLocalTask(taskId: String, expectedRevision: Long) {
        runNativeTaskOperation("Task resume") {
            val graph = agentTaskExecutionCoordinator.resume(
                taskId, expectedRevision, System.currentTimeMillis(),
            )
            "Task ${graph.id} resumed in PAUSED-safe mode. A fresh step approval is required."
        }
    }

    private fun cancelNativeLocalTask(taskId: String, expectedRevision: Long) {
        runNativeTaskOperation("Task stop") {
            val graph = agentTaskExecutionCoordinator.cancel(
                taskId, expectedRevision, System.currentTimeMillis(),
            )
            if (graph.status == AgentTaskStatus.OUTCOME_UNKNOWN) {
                "OUTCOME_UNKNOWN: dispatch may have occurred. Inspect the device manually. NEXUS will not retry."
            } else {
                "Task ${graph.id} cancelled. No future dispatch is permitted."
            }
        }
    }

    private fun dispatchNativeTaskStep(
        step: com.bochishido.nexus.skydive.agent.AgentTaskStep,
        expectedDispatchEpoch: Long,
    ): AgentTaskDispatchResult {
        val validated = AgentToolPolicy.parse(step.toolName, step.arguments)
            ?: return AgentTaskDispatchResult.FailedWithoutSideEffect("The registered tool arguments no longer validate.")
        if (validated.arguments != step.arguments) {
            return AgentTaskDispatchResult.FailedWithoutSideEffect("The normalized tool arguments changed before dispatch.")
        }
        return when (step.toolName) {
            "get_skydive_status" -> {
                val snapshot = "model=${localModelState.displayName ?: "not imported"}; accessibilityEnabled=${gateState.accessibilityEnabled}; " +
                    "accessibilityConnected=${gateState.serviceConnected}; actionSessionArmed=${gateState.sessionArmed}; " +
                    "emergencyStopped=${gateState.emergencyStopped}; naraSarInstalled=$naraSarInstalled; " +
                    "ttsVoiceInstalled=$ttsVoiceInstalled; availableMemory=$availableModelMemory"
                AgentTaskDispatchResult.AcceptedUnverified("STATUS_READ: $snapshot")
            }
            "open_installed_app" -> {
                val gateAtTargetResolution = ExecutionGate.snapshot()
                if (!gateAtTargetResolution.canDispatch ||
                    gateAtTargetResolution.dispatchEpoch != expectedDispatchEpoch
                ) {
                    return AgentTaskDispatchResult.FailedWithoutSideEffect(
                        "The device-action authorization changed before target resolution completed.",
                    )
                }
                val packageName = validated.arguments["package_name"]
                    ?: return AgentTaskDispatchResult.FailedWithoutSideEffect("The exact package name is missing.")
                if (packageName == this.packageName) {
                    return AgentTaskDispatchResult.FailedWithoutSideEffect("Opening Skydive itself is not allowed by this tool.")
                }
                val launchIntent = try {
                    packageManager.getApplicationInfo(packageName, 0)
                    packageManager.getLaunchIntentForPackage(packageName)
                } catch (_: PackageManager.NameNotFoundException) {
                    null
                } catch (_: SecurityException) {
                    return AgentTaskDispatchResult.FailedWithoutSideEffect(
                        "Android package visibility or permission checks rejected the exact target before dispatch.",
                    )
                } ?: return AgentTaskDispatchResult.FailedWithoutSideEffect(
                    "The exact package is not installed or has no launchable activity.",
                )
                val completed = CountDownLatch(1)
                val cancelledBeforeLaunch = AtomicBoolean(false)
                val dispatched = AtomicReference<AgentTaskDispatchResult?>()
                val dispatchFailure = AtomicReference<Exception?>()
                val posted = Handler(Looper.getMainLooper()).post {
                    try {
                        if (cancelledBeforeLaunch.get() || isFinishing || isDestroyed) {
                            dispatched.set(AgentTaskDispatchResult.FailedWithoutSideEffect(
                                "The Activity stopped or the bounded handoff expired before Android received the launch request.",
                            ))
                        } else {
                            val gateAtLaunch = ExecutionGate.snapshot()
                            if (!gateAtLaunch.canDispatch ||
                                gateAtLaunch.dispatchEpoch != expectedDispatchEpoch
                            ) {
                                dispatched.set(AgentTaskDispatchResult.FailedWithoutSideEffect(
                                    "The device-action session stopped or changed after approval; this launch was not submitted.",
                                ))
                            } else {
                                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                startActivity(launchIntent)
                                dispatched.set(AgentTaskDispatchResult.AcceptedUnverified(
                                    "Android accepted the launch request for $packageName. The resulting app screen is not independently verified.",
                                ))
                            }
                        }
                    } catch (failure: Exception) {
                        dispatchFailure.set(failure)
                    } finally {
                        completed.countDown()
                    }
                }
                if (!posted) {
                    return AgentTaskDispatchResult.FailedWithoutSideEffect(
                        "The Android main-thread launch handoff is unavailable; no launch was submitted.",
                    )
                }
                if (!completed.await(step.timeoutMs, TimeUnit.MILLISECONDS)) {
                    cancelledBeforeLaunch.set(true)
                    throw TimeoutException(
                        "The bounded launch handoff exceeded ${step.timeoutMs}ms; the outcome is treated as unknown.",
                    )
                }
                dispatchFailure.get()?.let { throw it }
                dispatched.get() ?: throw IllegalStateException("Android returned no launch handoff result.")
            }
            else -> AgentTaskDispatchResult.FailedWithoutSideEffect("The tool is outside the two-tool M1.4 allowlist.")
        }
    }

    private fun createCorePlan() {
        if (isSubmittingPlan || planJob?.isActive == true) return
        val config = savedCoreConfig
        val objective = planObjective.trim()
        if (!coreConnectionReady || config == null) {
            planStatus = "Test and connect NEXUS Core before sending a task proposal."
            return
        }
        if (objective.length !in 8..4_000) {
            planStatus = "Describe the objective using 8 to 4,000 characters."
            return
        }

        isSubmittingPlan = true
        planOutput = ""
        planStatus = "Sending a bounded planning request to NEXUS Core. No task steps will execute."
        planJob = activityScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    NexusCoreApiClient(config).createPlan(objective = objective, taskType = "general")
                }
                if (result.executed) {
                    throw CoreApiException(
                        "UNEXPECTED_EXECUTION_FLAG",
                        "The Worker returned an unexpected execution flag. The response was not accepted.",
                    )
                }
                planOutput = result.toDisplayText()
                val usageText = result.usageTotalTokens?.let { " · $it tokens" }.orEmpty()
                val latencyText = result.latencyMs?.let { " · ${it}ms" }.orEmpty()
                planStatus = "Proposal received · not executed${usageText}${latencyText}"
            } catch (failure: CoreApiException) {
                planStatus = failure.message ?: "Core planning failed (${failure.code})."
            } catch (_: Exception) {
                planStatus = "Core planning failed. The request was not marked as completed."
            } finally {
                isSubmittingPlan = false
                planJob = null
            }
        }
    }

    override fun onStop() {
        // A started microphone foreground-service session may continue while the
        // Activity is stopped. Other microphone sessions remain foreground-only.
        val keepHandsFreeVoiceSession =
            handsFreeConversationEnabled && isCapturingAudio && microphoneForegroundServiceRequested
        if (!isScreenSharing && !isScreenShareConsentPending && !keepHandsFreeVoiceSession) {
            stopMicrophoneCapture(flushPartial = false)
            stopTtsPlayback()
            audioTranscriptionJob?.cancel()
            clearPendingOfflineAudioChunks()
            audioTranscriptionCheckJob?.cancel()
            naraSarDownloadJob?.cancel()
            sileroVadDownloadJob?.cancel()
            val activeVoiceCaptureJob = audioCaptureJob
            val activeSileroVadRuntime = sileroVadRuntime
            sileroVadRuntime = null
            if (activeSileroVadRuntime != null) {
                nativeCleanupScope.launch {
                    activeVoiceCaptureJob?.cancelAndJoin()
                    activeSileroVadRuntime.close()
                }
            }
            val activeNaraSarRuntime = naraSarRuntime
            naraSarRuntime = null
            if (activeNaraSarRuntime != null) {
                val activeAsrJob = audioTranscriptionJob
                naraSarCleanupJob = nativeCleanupScope.launch {
                    activeAsrJob?.cancelAndJoin()
                    activeNaraSarRuntime.close()
                }
            }
        }
        stopCameraCapture("Camera stopped because NEXUS left the foreground.")
        super.onStop()
    }

    override fun onDestroy() {
        handsFreeVoiceTurnJob?.cancel()
        handsFreeVoiceTurnQueue.clear()
        if (isCapturingAudio) stopMicrophoneCapture(flushPartial = false)
        if (microphoneForegroundServiceRequested) {
            if (isScreenSharing) {
                startService(ScreenCaptureService.stopMicrophoneKeepProjectionIntent(this))
            } else {
                startService(ScreenCaptureService.stopIntent(this))
            }
            microphoneForegroundServiceRequested = false
        }
        importJob?.cancel()
        initializationJob?.cancel()
        inferenceJob?.cancel()
        chatJob?.cancel()
        ttsDownloadJob?.cancel()
        ttsJob?.cancel()
        ttsRuntime?.close()
        ttsRuntime = null
        naraSarDownloadJob?.cancel()
        sileroVadDownloadJob?.cancel()
        val activeVoiceCaptureJob = audioCaptureJob
        val activeSileroVadRuntime = sileroVadRuntime
        sileroVadRuntime = null
        if (activeSileroVadRuntime != null) {
            nativeCleanupScope.launch {
                activeVoiceCaptureJob?.cancelAndJoin()
                activeSileroVadRuntime.close()
            }
        }
        val activeNaraSarRuntime = naraSarRuntime
        naraSarRuntime = null
        if (activeNaraSarRuntime != null) {
            naraSarCleanupJob = nativeCleanupScope.launch { activeNaraSarRuntime.close() }
        }
        coreConnectionJob?.cancel()
        planJob?.cancel()
        audioCaptureJob?.cancel()
        cameraImageJob?.cancel()
        cameraSession?.close()
        cameraSession = null
        cameraPreviewView = null
        isScreenShareConsentPending = false
        if (isScreenSharing) stopScreenSharing()
        screenFrameCollectorJob?.cancel()
        screenAnalysisJob?.cancel()
        latestScreenFrame?.close()
        latestScreenFrame = null
        if (screenShareReceiverRegistered) {
            unregisterReceiver(screenShareStatusReceiver)
            screenShareReceiverRegistered = false
        }
        ScreenFrameDelivery.clearPending()
        audioTranscriptionJob?.cancel()
        clearPendingOfflineAudioChunks()
        audioTranscriptionCheckJob?.cancel()
        audioChunker?.clear()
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

    private fun canStartLocalModelOperation(): Boolean =
        LocalModelOperationPolicy.canStart(
            LocalModelOperationState(
                importing = localModelState.isImporting || importJob?.isActive == true,
                initializing = isInitializingModel || initializationJob?.isActive == true,
                inferenceActive = isRunningInference || inferenceJob?.isActive == true,
                chatOrApprovalActive = isSendingChat || chatJob?.isActive == true || isResolvingAgentTool,
                pendingToolApproval = runtimeViewModel.pendingAgentToolProposal != null,
                cameraAnalysisActive = isCapturingCameraImage || isAnalyzingCameraImage ||
                    cameraImageJob?.isActive == true || screenAnalysisJob?.isActive == true,
            ),
        )

    private fun importModel(uri: Uri) {
        if (!canStartLocalModelOperation()) {
            modelStatus =
                "Finish the active chat, resolve its tool approval, or stop the current model operation before importing or replacing a model."
            return
        }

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
        if (!canStartLocalModelOperation()) {
            modelStatus =
                "Finish the active chat, resolve its tool approval, or stop the current model operation before initializing LiteRT-LM."
            return
        }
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
                val integrityStartedAtMs = SystemClock.elapsedRealtime()
                val stored = withContext(Dispatchers.IO) {
                    val active = modelStore.currentModel()
                        ?: error("No valid active local model was found.")
                    check(modelStore.verifyModelIntegrity()) {
                        "Model SHA-256 verification failed. Re-import the model before using it."
                    }
                    active
                }
                val integrityVerificationMs = SystemClock.elapsedRealtime() - integrityStartedAtMs
                integrityVerified = true

                // Re-read Android's current memory state after the SHA-256 pass.
                // The initial Activity snapshot may be stale by the time the
                // native LiteRT-LM Engine is about to allocate its working set.
                val memoryManager = getSystemService(ActivityManager::class.java)
                    ?: error("Android memory information is unavailable.")
                val memoryInfo = ActivityManager.MemoryInfo()
                memoryManager.getMemoryInfo(memoryInfo)
                val availableMemoryBeforeInitializationBytes = memoryInfo.availMem
                val admissionError = LocalModelMemoryPolicy.validate(
                    modelSizeBytes = stored.sizeBytes,
                    availableMemoryBytes = availableMemoryBeforeInitializationBytes,
                    systemLowMemory = memoryInfo.lowMemory,
                )
                if (admissionError != null) {
                    val detail = when (admissionError) {
                        LocalModelMemoryPolicy.SYSTEM_LOW_MEMORY ->
                            "Android reports low system memory. Close other apps and retry."
                        LocalModelMemoryPolicy.MEMORY_UNAVAILABLE ->
                            "Android did not provide a valid available-memory measurement."
                        LocalModelMemoryPolicy.INSUFFICIENT_AVAILABLE_MEMORY -> {
                            val required = stored.sizeBytes +
                                LocalModelMemoryPolicy.MIN_ENGINE_HEADROOM_BYTES
                            val requiredGb = required.toDouble() / 1_000_000_000.0
                            val availableGb = memoryInfo.availMem.toDouble() / 1_000_000_000.0
                            "Model preflight requires at least %.2f GB available RAM " +
                                "(model file plus a 1 GiB reserve); Android reports %.2f GB."
                                .format(Locale.US, requiredGb, availableGb)
                        }
                        else -> "The selected model size is outside the supported import range."
                    }
                    error(detail)
                }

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
                val engineInitializationStartedAtMs = SystemClock.elapsedRealtime()
                candidate.initialize()
                val engineInitializationMs = SystemClock.elapsedRealtime() - engineInitializationStartedAtMs

                val previousRuntime = modelRuntime
                modelRuntime = candidate
                runtimeViewModel.runtime = candidate
                candidate = null
                withContext(Dispatchers.IO) {
                    previousRuntime?.close()
                }

                val postInitializationMemoryInfo = ActivityManager.MemoryInfo()
                memoryManager.getMemoryInfo(postInitializationMemoryInfo)
                val processPssKilobytes = withContext(Dispatchers.IO) {
                    runCatching { android.os.Debug.getPss() }.getOrNull()
                }
                refreshDeviceMemory()

                runtimeViewModel.markChatContextNeedsRestore()
                localModelState = localModelState.copy(engineReady = true)
                val startupMeasurements = RuntimePerformanceSummary.modelStartup(
                    integrityVerificationMs = integrityVerificationMs,
                    engineInitializationMs = engineInitializationMs,
                    availableMemoryBeforeBytes = availableMemoryBeforeInitializationBytes,
                    availableMemoryAfterBytes = postInitializationMemoryInfo.availMem,
                    processPssKilobytes = processPssKilobytes,
                )
                modelStatus = "$startupMeasurements. Run the local text smoke test to verify actual streamed model output."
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

    private fun selectTtsVoice(voiceId: String) {
        if (NaraTtsVoiceCatalog.find(voiceId) == null) return
        if (ttsActiveMessageId != null) stopTtsPlayback()
        ttsVoiceId = voiceId
        getSharedPreferences(TTS_PREFERENCES, MODE_PRIVATE)
            .edit()
            .putString(TTS_VOICE_KEY, voiceId)
            .apply()
        isDownloadingTtsVoice = false
        ttsDownloadProgress = ""
        activityScope.launch {
            val installed = withContext(Dispatchers.IO) { ttsVoiceStore.verifyVoice(voiceId) }
            if (voiceId == ttsVoiceId) {
                ttsVoiceInstalled = installed
                ttsDownloadStatus = if (installed) {
                    "${NaraTtsVoiceCatalog.find(voiceId)?.label} is installed. Speech stays on this phone."
                } else {
                    "${NaraTtsVoiceCatalog.find(voiceId)?.label} is not downloaded yet."
                }
            }
        }
    }

    private fun updateAutoSpeakReplies(enabled: Boolean) {
        if (enabled && !ttsVoiceInstalled) {
            ttsDownloadStatus = "Download and verify an offline voice before enabling automatic read-aloud."
            return
        }
        autoSpeakReplies = enabled
        getSharedPreferences(TTS_PREFERENCES, MODE_PRIVATE)
            .edit()
            .putBoolean(AUTO_SPEAK_KEY, enabled)
            .apply()
    }

    private fun downloadTtsVoice(voiceId: String) {
        if (isDownloadingTtsVoice) return
        if (NaraTtsVoiceCatalog.find(voiceId) == null) return
        selectTtsVoice(voiceId)
        isDownloadingTtsVoice = true
        ttsVoiceInstalled = false
        ttsDownloadProgress = ""
        ttsDownloadStatus = "Downloading verified offline voice files. No speech or chat text is uploaded."
        ttsDownloadJob = activityScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    ttsVoiceStore.ensureVoice(voiceId) { progress ->
                        val total = if (progress.totalBytes > 0L) progress.totalBytes else 0L
                        val current = String.format(
                            Locale.US,
                            "%s · %.1f / %.1f MiB",
                            progress.fileName,
                            progress.downloadedBytes / (1024.0 * 1024.0),
                            total / (1024.0 * 1024.0),
                        )
                        runOnUiThread { ttsDownloadProgress = current }
                    }
                }
                val verified = withContext(Dispatchers.IO) { ttsVoiceStore.verifyVoice(voiceId) }
                check(verified) { "The voice pack did not pass its final SHA-256 verification." }
                if (voiceId == ttsVoiceId) {
                    ttsVoiceInstalled = true
                    ttsDownloadStatus = "Offline voice installed and SHA-256 verified. Audio generation stays on-device."
                }
            } catch (cancelled: CancellationException) {
                ttsDownloadStatus = "Offline voice download cancelled. Partial files are not treated as installed."
                throw cancelled
            } catch (failure: Exception) {
                ttsDownloadStatus = "Offline voice download failed: ${failure.message ?: failure.javaClass.simpleName}"
                ttsVoiceInstalled = false
            } finally {
                isDownloadingTtsVoice = false
                ttsDownloadJob = null
                ttsDownloadProgress = ""
            }
        }
    }

    private fun speakChatMessage(messageId: String, rawText: String) {
        if (isDownloadingTtsVoice) {
            ttsDownloadStatus = "Wait for the offline voice download to finish."
            return
        }
        if (!ttsVoiceInstalled) {
            ttsDownloadStatus = "Choose and download an offline voice before using Speak."
            return
        }
        val text = ChatHistoryPolicy.boundedText(rawText, MAX_TTS_TEXT_CHARACTERS).trim()
        if (text.isBlank()) return

        ttsJob?.cancel()
        ttsRuntime?.stop()
        val runtime = ttsRuntime ?: NaraTtsRuntime(applicationContext, ttsVoiceStore).also { ttsRuntime = it }
        val voiceId = ttsVoiceId
        ttsActiveMessageId = messageId
        ttsDownloadStatus = "Preparing offline speech…"
        ttsJob = activityScope.launch {
            try {
                runtime.prepare(voiceId)
                ttsDownloadStatus = "Speaking locally · ${NaraTtsVoiceCatalog.find(voiceId)?.label ?: voiceId}"
                runtime.speak(text, voiceId)
                ttsDownloadStatus = "Speech finished · generated locally on this phone."
            } catch (cancelled: CancellationException) {
                ttsDownloadStatus = "Speech stopped."
                throw cancelled
            } catch (failure: OutOfMemoryError) {
                if (ttsRuntime === runtime) ttsRuntime = null
                runCatching { runtime.close() }
                if (handsFreeConversationEnabled) {
                    handsFreeConversationEnabled = false
                    getSharedPreferences(VOICE_PREFERENCES, MODE_PRIVATE)
                        .edit()
                        .putBoolean(HANDS_FREE_CONVERSATION_KEY, false)
                        .apply()
                    voiceActivityStatus =
                        "Hands-free auto-send was disabled after offline speech ran out of memory. Local recognition remains active; new transcripts will be saved to the draft."
                }
                ttsDownloadStatus =
                    "Android ran out of memory during offline speech playback. The voice runtime was released. Close other apps before retrying."
            } catch (failure: Exception) {
                ttsDownloadStatus = "Offline speech failed: ${failure.message ?: failure.javaClass.simpleName}"
            } finally {
                if (ttsActiveMessageId == messageId) {
                    ttsActiveMessageId = null
                    ttsJob = null
                }
            }
        }
    }

    private fun stopTtsPlayback() {
        ttsRuntime?.stop()
        ttsJob?.cancel()
        ttsJob = null
        ttsActiveMessageId = null
        if (!isDownloadingTtsVoice) ttsDownloadStatus = "Speech stopped. The offline voice remains on this phone."
    }

    private fun updateCompanionName(name: String) {
        if (!CompanionIdentity.isValidName(name)) return
        companionName = name
        getSharedPreferences(COMPANION_PREFERENCES, MODE_PRIVATE)
            .edit()
            .putString(COMPANION_NAME_KEY, name)
            .apply()
    }

    private fun selectChatImage(uri: Uri) {
        if (isSendingChat) {
            chatStatus = "Wait for the active response to finish before changing its photo."
            return
        }
        selectedChatImageUri = null
        selectedChatImageName = null
        val mimeType = runCatching { contentResolver.getType(uri) }.getOrNull()
        if (!ChatImageAttachmentPolicy.isSupportedMimeType(mimeType)) {
            chatStatus = "Choose a JPEG, PNG or WebP image. This file type is not supported."
            return
        }
        val displayName = runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (column >= 0) cursor.getString(column) else null
                } else null
            }
        }.getOrNull()
        selectedChatImageUri = uri
        selectedChatImageName = ChatImageAttachmentPolicy.safeDisplayName(displayName)
        chatStatus = "Photo selected. It will be resized and analyzed locally; no cloud upload."
    }

    private fun clearChatImage() {
        if (isSendingChat) return
        selectedChatImageUri = null
        selectedChatImageName = null
        chatStatus = "Photo removed. No image was copied or analyzed."
    }

    private suspend fun prepareChatImageForLocalModel(uri: Uri): File {
        val sourceFile = File(cacheDir, "nexus-chat-source-" + UUID.randomUUID() + ".image")
        val modelInputFile = File(cacheDir, "nexus-chat-input-" + UUID.randomUUID() + ".jpg")
        try {
            withContext(Dispatchers.IO) {
                val mimeType = contentResolver.getType(uri)
                check(ChatImageAttachmentPolicy.isSupportedMimeType(mimeType)) {
                    "The selected file is not a supported JPEG, PNG or WebP image."
                }
                val source = contentResolver.openInputStream(uri)
                    ?: error("Android could not open the selected photo.")
                source.use { input ->
                    FileOutputStream(sourceFile).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var copiedBytes = 0L
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            if (read == 0) continue
                            copiedBytes += read.toLong()
                            check(ChatImageAttachmentPolicy.isSourceSizeAllowed(copiedBytes)) {
                                "The selected image exceeds the 24 MiB source limit."
                            }
                            output.write(buffer, 0, read)
                        }
                        output.flush()
                    }
                }
                check(ChatImageAttachmentPolicy.isSourceSizeAllowed(sourceFile.length())) {
                    "The selected image is empty or exceeds the 24 MiB source limit."
                }
                prepareCameraImageForLocalModel(sourceFile, modelInputFile)
            }
            return modelInputFile
        } catch (failure: Throwable) {
            modelInputFile.delete()
            throw failure
        } finally {
            sourceFile.delete()
        }
    }

    private fun sendChatMessage() {
        startChatMessage(voiceTranscript = null)
    }

    private fun sendVoiceChatMessage(transcript: String): Boolean =
        startChatMessage(voiceTranscript = transcript)

    private fun startChatMessage(voiceTranscript: String?): Boolean {
        val typedPrompt = ChatHistoryPolicy.boundedText((voiceTranscript ?: chatDraft).trim(), 4_000)
        val imageUri = if (voiceTranscript == null) selectedChatImageUri else null
        if (voiceTranscript != null && !handsFreeConversationEnabled) return false
        if ((typedPrompt.isBlank() && imageUri == null) || isSendingChat) return false
        if (!canStartLocalModelOperation()) {
            chatStatus = if (runtimeViewModel.pendingAgentToolProposal != null) {
                "Approve or reject the pending AI tool request in the Approvals screen before starting another turn."
            } else {
                "Finish or stop the current local model operation before sending another chat message."
            }
            return false
        }
        if (!localModelState.canStartLiveSession || modelRuntime?.isReady != true) {
            chatStatus = "Import a compatible .litertlm model, verify it and initialize LiteRT-LM in Settings first."
            return false
        }
        agentToolApprovalsThisTurn = 0
        deniedAgentToolFingerprints.clear()
        val prompt = typedPrompt.ifBlank { "Please describe the attached photo." }
        val transcriptPrompt = if (imageUri != null) prompt + "\n[Photo attached]" else prompt
        val userId = UUID.randomUUID().toString()
        val responseId = UUID.randomUUID().toString()
        runtimeViewModel.appendChatMessage(
            SkydiveChatMessage(
                id = userId,
                role = SkydiveChatRole.USER,
                text = transcriptPrompt,
                createdAtEpochMillis = System.currentTimeMillis(),
            ),
        )
        runtimeViewModel.appendChatMessage(
            SkydiveChatMessage(
                id = responseId,
                role = SkydiveChatRole.ASSISTANT,
                text = "Thinking…",
                createdAtEpochMillis = System.currentTimeMillis(),
            ),
        )
        if (voiceTranscript == null) chatDraft = ""
        isSendingChat = true
        chatStatus = if (imageUri != null) {
            "Preparing your photo on this phone · no upload · local LiteRT-LM only."
        } else {
            "Thinking on this phone · local LiteRT-LM only · no automatic cloud fallback."
        }
        val runtime = checkNotNull(modelRuntime)
        val runtimePrompt = runtimeViewModel.promptWithRestoredContext(prompt)
        val accumulator = LocalInferenceResponseAccumulator()

        chatJob = activityScope.launch {
            var completedNormally = false
            var modelImageFile: File? = null
            try {
                val preparedImage = if (imageUri != null) {
                    prepareChatImageForLocalModel(imageUri).also { modelImageFile = it }
                } else null
                if (preparedImage != null) {
                    chatStatus = "Analyzing the selected photo locally · temporary input · no network request."
                }
                val responseStartedAtMs = SystemClock.elapsedRealtime()
                var firstTokenElapsedMs: Long? = null
                val responseFlow = if (preparedImage != null) {
                    runtime.streamMultimodal(prompt = runtimePrompt, imageFile = preparedImage)
                } else {
                    runtime.streamText(runtimePrompt)
                }
                val turnOutcome = collectAgentTurn(
                    runtime = runtime,
                    startingFlow = responseFlow,
                    responseId = responseId,
                    accumulator = accumulator,
                    onFirstReadableText = {
                        if (firstTokenElapsedMs == null) {
                            firstTokenElapsedMs = SystemClock.elapsedRealtime() - responseStartedAtMs
                        }
                    },
                )
                if (turnOutcome == AgentTurnOutcome.AWAITING_APPROVAL ||
                    turnOutcome == AgentTurnOutcome.BLOCKED
                ) {
                    completedNormally = true
                    chatStatus = agentToolStatus
                    return@launch
                }
                completedNormally = true
                runtimeViewModel.markChatContextHydrated()
                val outcome = accumulator.outcomeAfterNormalCompletion()
                val timingSummary = RuntimePerformanceSummary.inference(
                    totalDurationMs = SystemClock.elapsedRealtime() - responseStartedAtMs,
                    firstTokenDurationMs = firstTokenElapsedMs,
                )
                when (outcome) {
                    LocalInferenceResponseOutcome.COMPLETE ->
                        chatStatus = "Response complete · generated locally · $timingSummary."
                    LocalInferenceResponseOutcome.DISPLAY_TRUNCATED ->
                        chatStatus = "Response complete · transcript display cap reached · $timingSummary."
                    LocalInferenceResponseOutcome.EMPTY_RESPONSE -> {
                        runtimeViewModel.updateChatMessage(
                            responseId,
                            "The local model finished but returned no readable text for this message.",
                        )
                        chatStatus = "No readable model text · $timingSummary · not counted as a successful turn."
                    }
                    LocalInferenceResponseOutcome.INTERRUPTED ->
                        chatStatus = "The local response was interrupted · $timingSummary."
                }
                if (imageUri != null && selectedChatImageUri == imageUri) {
                    selectedChatImageUri = null
                    selectedChatImageName = null
                }
                if (NaraTtsAutoSpeakPolicy.shouldSpeakReply(
                        autoSpeakReplies || handsFreeConversationEnabled,
                        ttsVoiceInstalled,
                        outcome,
                    )
                ) {
                    speakChatMessage(responseId, accumulator.text)
                }
            } catch (cancelled: CancellationException) {
                if (accumulator.text.isBlank()) {
                    runtimeViewModel.updateChatMessage(responseId, "Response cancelled.")
                }
                chatStatus = "Response cancelled. The local model session is recovering."
                throw cancelled
            } catch (failure: OutOfMemoryError) {
                runtimeViewModel.updateChatMessage(
                    responseId,
                    "Android ran out of memory during this response. Free memory before trying again.",
                )
                chatStatus = "Local inference stopped after an out-of-memory condition."
            } catch (failure: Exception) {
                runtimeViewModel.updateChatMessage(
                    responseId,
                    "The local model could not complete this response.",
                )
                chatStatus = if (imageUri != null) {
                    "Local photo analysis failed · the selected photo remains available for retry · no cloud fallback."
                } else {
                    "Local response failed · no cloud fallback was attempted."
                }
            } finally {
                if (!completedNormally) runtimeViewModel.markChatContextNeedsRestore()
                val transcriptSnapshot = runtimeViewModel.chatMessages.toList()
                withContext(NonCancellable + Dispatchers.IO) {
                    modelImageFile?.delete()
                    runCatching { chatHistoryStore.write(transcriptSnapshot) }
                }
                isSendingChat = false
                chatJob = null
                if (!completedNormally && chatStatus.startsWith("Thinking")) {
                    chatStatus = "Local response stopped."
                }
            }
        }
        return true
    }

    private fun cancelChatMessage() {
        if (chatJob?.isActive == true) {
            chatStatus = "Stopping the local response…"
            chatJob?.cancel()
        }
    }

    private fun runLocalInferenceSmokeTest() {
        if (!canStartLocalModelOperation()) {
            inferenceStatus =
                "Finish the active chat, resolve its tool approval, or stop the current model operation before starting the local smoke test."
            return
        }

        val runtime = modelRuntime
        if (!localModelState.canStartLiveSession || runtime?.isReady != true) {
            inferenceStatus = "Import the model, verify its SHA-256, and initialize LiteRT-LM before running inference."
            return
        }

        lastLocalInferenceSmokeTestAttempted = true
        lastLocalInferenceSmokeTestPassed = false
        lastLocalInferenceSmokeTestCancelled = false
        lastLocalInferenceSmokeTestFailureCode = null
        isRunningInference = true
        lastLocalInferenceTotalDurationMs = null
        lastLocalInferenceFirstTokenDurationMs = null
        inferenceOutput = ""
        inferenceStatus = "Sending a text-only diagnostic prompt to the on-device model..."
        val accumulator = LocalInferenceResponseAccumulator()

        inferenceJob = activityScope.launch {
            val requestStartedAtMs = SystemClock.elapsedRealtime()
            var firstTokenElapsedMs: Long? = null
            try {
                runtime.streamText(SMOKE_TEST_PROMPT).collect { message ->
                    accumulator.accept(message)
                    if (firstTokenElapsedMs == null && accumulator.text.isNotBlank()) {
                        firstTokenElapsedMs = SystemClock.elapsedRealtime() - requestStartedAtMs
                    }
                    inferenceOutput = accumulator.text
                }
                val timingSummary = RuntimePerformanceSummary.inference(
                    totalDurationMs = SystemClock.elapsedRealtime() - requestStartedAtMs,
                    firstTokenDurationMs = firstTokenElapsedMs,
                )

                when (accumulator.outcomeAfterNormalCompletion()) {
                    LocalInferenceResponseOutcome.COMPLETE -> {
                        lastLocalInferenceSmokeTestPassed = true
                        inferenceStatus = "Completed: model-authored local stream · $timingSummary."
                    }
                    LocalInferenceResponseOutcome.DISPLAY_TRUNCATED -> {
                        lastLocalInferenceSmokeTestPassed = true
                        inferenceStatus = "Completed: display capped at ${LocalInferenceResponseAccumulator.DEFAULT_MAX_DISPLAY_CHARACTERS} characters · $timingSummary."
                    }
                    LocalInferenceResponseOutcome.EMPTY_RESPONSE -> {
                        lastLocalInferenceSmokeTestFailureCode = "LOCAL_INFERENCE_EMPTY_RESPONSE"
                        inferenceStatus = "No model-authored text was returned · $timingSummary · not counted as a successful inference."
                    }
                    LocalInferenceResponseOutcome.INTERRUPTED -> {
                        lastLocalInferenceSmokeTestFailureCode = "LOCAL_INFERENCE_INTERRUPTED"
                        inferenceStatus = "The local inference stream was interrupted · $timingSummary."
                    }
                }
            } catch (cancelled: CancellationException) {
                lastLocalInferenceSmokeTestCancelled = true
                lastLocalInferenceSmokeTestFailureCode = null
                inferenceStatus = "Local inference was cancelled."
                throw cancelled
            } catch (failure: OutOfMemoryError) {
                lastLocalInferenceSmokeTestFailureCode = "LOCAL_INFERENCE_OUT_OF_MEMORY"
                inferenceStatus = "Android ran out of memory during local inference. The request was stopped; retry only after freeing memory."
            } catch (failure: Exception) {
                lastLocalInferenceSmokeTestFailureCode = "LOCAL_INFERENCE_FAILED"
                inferenceStatus = "Local inference failed: " +
                    (failure.message ?: failure.javaClass.simpleName)
            } finally {
                val totalElapsedMs = (SystemClock.elapsedRealtime() - requestStartedAtMs)
                    .coerceIn(0L, 3_600_000L)
                lastLocalInferenceTotalDurationMs = totalElapsedMs
                lastLocalInferenceFirstTokenDurationMs = firstTokenElapsedMs
                    ?.coerceIn(0L, totalElapsedMs)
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
                info?.let { serviceInfo ->
                    serviceInfo.packageName == packageName &&
                        serviceInfo.name == SkydiveAccessibilityService::class.java.name
                } == true
            }

        ExecutionGate.updateAccessibilityEnabled(isEnabled)
        gateState = ExecutionGate.snapshot()
    }

    private companion object {
        const val MAX_REJECTED_AGENT_TOOL_ROUNDS = 2
        const val MAX_AGENT_TOOL_BATCH_SIZE = 4
        const val TTS_PREFERENCES = "nexus_tts_settings"
        const val VOICE_PREFERENCES = "nexus_voice_settings"
        const val HANDS_FREE_VAD_KEY = "hands_free_vad_enabled"
        const val HANDS_FREE_CONVERSATION_KEY = "hands_free_conversation_enabled"
        const val OFFLINE_AUDIO_TRANSCRIPTION_KEY = "offline_audio_transcription_enabled"
        const val TTS_VOICE_KEY = "voice_id"
        const val AUTO_SPEAK_KEY = "auto_speak_replies"
        const val MAX_TTS_TEXT_CHARACTERS = 3_000
        const val COMPANION_PREFERENCES = "nexus_companion_identity"
        const val COMPANION_NAME_KEY = "display_name"
        const val PROGRESS_UPDATE_BYTES = 8L * 1024L * 1024L
        const val MAX_AUDIO_TRANSCRIPT_CHARS = 3_000
        const val MAX_PENDING_OFFLINE_ASR_CHUNKS = 1
        const val MAX_CAMERA_OUTPUT_CHARS = 3_000
        const val CAMERA_JPEG_QUALITY = 80
        const val CAMERA_IMAGE_PROMPT =
            "Describe only what is visibly present in this image. Distinguish direct visual evidence from uncertainty. Do not infer identity, sensitive attributes, location or intent. If details are unclear, say so."
        const val PROGRESS_UPDATE_INTERVAL_MS = 250L
        const val SMOKE_TEST_PROMPT = "Reply with exactly this text and nothing else: NEXUS local inference OK"
        const val GEMMA_MODEL_URL = "https://huggingface.co/google/gemma-3n-E2B-it-litert-lm"
        const val GEMMA_TERMS_URL = "https://ai.google.dev/gemma/terms"
    }
}