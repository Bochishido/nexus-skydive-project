package com.bochishido.nexus.skydive.ui

import com.bochishido.nexus.skydive.BuildConfig
import android.net.Uri
import org.json.JSONObject
import androidx.camera.view.PreviewView
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.RepeatMode
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bochishido.nexus.skydive.chat.ChatHistoryPolicy
import com.bochishido.nexus.skydive.chat.SkydiveChatMessage
import com.bochishido.nexus.skydive.chat.SkydiveChatRole
import com.bochishido.nexus.skydive.character.CompanionIdentity
import com.bochishido.nexus.skydive.tts.NaraTtsVoiceCatalog
import com.bochishido.nexus.skydive.model.LocalModelUiState
import com.bochishido.nexus.skydive.runtime.ExecutionGateSnapshot
import com.bochishido.nexus.skydive.diagnostics.DeviceSelfTestReportSerializer
import com.bochishido.nexus.skydive.agent.AgentToolProposal
import com.bochishido.nexus.skydive.agent.AgentActionJournalEntry
import com.bochishido.nexus.skydive.agent.AgentActionJournalStatus
import com.bochishido.nexus.skydive.agent.AgentTaskGraph
import com.bochishido.nexus.skydive.agent.AgentTaskGraphPolicy
import com.bochishido.nexus.skydive.agent.AgentTaskApprovalView
import com.bochishido.nexus.skydive.agent.AgentTaskExecutionReceipt
import com.bochishido.nexus.skydive.agent.AgentTaskRisk
import com.bochishido.nexus.skydive.agent.AgentTaskStepStatus
import com.bochishido.nexus.skydive.agent.AgentTaskStatus
import com.bochishido.nexus.skydive.memory.MemoryKind
import com.bochishido.nexus.skydive.memory.MemoryRecord
import java.util.Locale

private val Ink = Color(0xFF0A0D12)
private val Panel = Color(0xFF111720)
private val PanelRaised = Color(0xFF1A242C)
private val Line = Color(0xFF29343B)
private val Paper = Color(0xFFF0ECE4)
private val Muted = Color(0xFF9AA6A8)
private val Copper = Color(0xFFD99B70)
private val SeaGlass = Color(0xFF91CFC0)
private val Iris = Color(0xFFB3A4E5)
private val Danger = Color(0xFFE58F88)
private val Blue = Color(0xFF91B9C3)
private val Mint = SeaGlass
private val Gold = Copper

private data class DeviceSelfTestCheckPreview(
    val status: String,
    val title: String,
    val summary: String,
    val durationMs: Long,
    val failureCode: String?,
)

private data class DeviceSelfTestReportPreview(
    val versionName: String,
    val versionCode: Int,
    val packageName: String,
    val sourceCommit: String,
    val sourceBranch: String,
    val buildType: String,
    val supportedAbis: String,
    val manufacturer: String,
    val model: String,
    val androidApiLevel: Int,
    val totalMemoryBytes: Long,
    val availableMemoryBytes: Long,
    val availableStorageBytes: Long,
    val thermalStatus: String,
    val capabilities: List<Pair<String, String>>,
    val checks: List<DeviceSelfTestCheckPreview>,
    val limitations: List<String>,
)

private fun parseDeviceSelfTestReportPreview(encoded: String): DeviceSelfTestReportPreview? =
    runCatching {
        // The preview is a view of the same validated report that sharing and upload
        // use. Never render unvalidated JSON or build a replacement export payload.
        require(DeviceSelfTestReportSerializer.isValidSerialized(encoded))
        val payload = JSONObject(encoded).getJSONObject("payload")
        val app = payload.getJSONObject("app")
        val device = payload.getJSONObject("device")
        val capability = payload.getJSONObject("capabilities")
        val checkArray = payload.getJSONArray("checks")
        val checks = (0 until checkArray.length()).map { index ->
            val item = checkArray.getJSONObject(index)
            DeviceSelfTestCheckPreview(
                status = item.getString("status"),
                title = item.getString("testId").replace('.', ' ').replace('_', ' ')
                    .lowercase().replaceFirstChar(Char::uppercase),
                summary = item.getString("summary"),
                durationMs = item.getLong("durationMs"),
                failureCode = item.optString("failureCode").takeIf { it.isNotBlank() },
            )
        }
        DeviceSelfTestReportPreview(
            versionName = app.getString("versionName"),
            versionCode = app.getInt("versionCode"),
            packageName = app.getString("packageName"),
            sourceCommit = app.getString("sourceCommit"),
            sourceBranch = app.getString("sourceBranch"),
            buildType = app.getString("buildType"),
            supportedAbis = (0 until app.getJSONArray("supportedAbis").length())
                .joinToString(", ") { app.getJSONArray("supportedAbis").getString(it) },
            manufacturer = device.getString("manufacturer"),
            model = device.getString("model"),
            androidApiLevel = device.getInt("androidApiLevel"),
            totalMemoryBytes = device.getLong("totalMemoryBytes"),
            availableMemoryBytes = device.getLong("availableMemoryBytes"),
            availableStorageBytes = device.getLong("availableStorageBytes"),
            thermalStatus = device.getString("thermalStatus"),
            capabilities = listOf(
                "Android Keystore" to if (capability.getBoolean("androidKeystoreAvailable")) "AVAILABLE" else "UNAVAILABLE",
                "NEXUS Core" to when {
                    capability.getBoolean("coreConnectionReady") -> "CONNECTED"
                    capability.getBoolean("coreConfigured") -> "CONFIGURED · NOT CONNECTED"
                    else -> "NOT CONFIGURED"
                },
                "Local model" to when {
                    capability.getBoolean("localModelEngineReady") -> "READY"
                    capability.getBoolean("localModelImported") -> "IMPORTED · NOT READY"
                    else -> "NOT IMPORTED"
                },
                "Camera permission" to if (capability.getBoolean("cameraPermissionGranted")) "GRANTED" else "BLOCKED",
                "Microphone permission" to if (capability.getBoolean("microphonePermissionGranted")) "GRANTED" else "BLOCKED",
                "Accessibility" to when {
                    capability.getBoolean("accessibilityServiceConnected") -> "CONNECTED"
                    capability.getBoolean("accessibilityEnabled") -> "ENABLED · NOT CONNECTED"
                    else -> "DISABLED"
                },
                "Offline ASR pack" to if (capability.getBoolean("offlineAsrPackInstalled")) "INSTALLED" else "NOT INSTALLED",
                "Offline voice pack" to if (capability.getBoolean("offlineVoicePackInstalled")) "INSTALLED" else "NOT INSTALLED",
            ),
            checks = checks,
            limitations = (0 until payload.getJSONArray("limitations").length())
                .map { payload.getJSONArray("limitations").getString(it) },
        )
    }.getOrNull()

private fun formatDiagnosticGiB(bytes: Long): String =
    String.format(Locale.US, "%.1f GiB", bytes.toDouble() / 1_073_741_824.0)


private enum class SkydiveDestination(val title: String, val glyph: String) {
    CHAT("Chat", "◉"),
    DASHBOARD("Overview", "⌂"),
    TASKS("Tasks", "▤"),
    MEMORY("Memory", "✦"),
    APPROVALS("Approvals", "◇"),
    ACTIVITY("Activity", "≋"),
    SETTINGS("Settings", "⚙");

    companion object {
        val primary = listOf(CHAT, DASHBOARD, TASKS, MEMORY, ACTIVITY, SETTINGS)
    }
}

@Composable
fun SkydiveDashboard(
    companionName: String,
    onCompanionNameChange: (String) -> Unit,
    chatMessages: List<SkydiveChatMessage>,
    chatDraft: String,
    chatStatus: String,
    isSendingChat: Boolean,
    chatImageName: String?,
    onChatImageSelected: (Uri) -> Unit,
    onClearChatImage: () -> Unit,
    onChatDraftChange: (String) -> Unit,
    onSendChat: () -> Unit,
    onCancelChat: () -> Unit,
    ttsVoiceId: String,
    ttsVoiceInstalled: Boolean,
    autoSpeakReplies: Boolean,
    onAutoSpeakRepliesChange: (Boolean) -> Unit,
    isDownloadingTtsVoice: Boolean,
    ttsDownloadStatus: String,
    ttsDownloadProgress: String,
    ttsActiveMessageId: String?,
    onDownloadTtsVoice: (String) -> Unit,
    onSpeakMessage: (String, String) -> Unit,
    onStopSpeech: () -> Unit,
    gate: ExecutionGateSnapshot,
    screenObservationStatus: String,
    screenObservationText: String,
    pendingAgentTool: AgentToolProposal?,
    isResolvingAgentTool: Boolean,
    agentActionJournalEntries: List<AgentActionJournalEntry>,
    agentToolStatus: String,
    localModel: LocalModelUiState,
    modelStatus: String,
    availableModelStorage: String,
    availableModelMemory: String,
    isInitializingModel: Boolean,
    inferenceStatus: String,
    inferenceOutput: String,
    isRunningInference: Boolean,
    audioCaptureStatus: String,
    isCapturingAudio: Boolean,
    audioFramesCaptured: Long,
    audioSignalLevel: Float,
    cloudAudioTranscriptionEnabled: Boolean,
    isCheckingAudioTranscription: Boolean,
    audioTranscriptionStatus: String,
    audioTranscriptOutput: String,
    audioChunksDropped: Long,
    naraSarInstalled: Boolean,
    isDownloadingNaraSar: Boolean,
    naraSarDownloadStatus: String,
    naraSarDownloadProgress: String,
    offlineAudioTranscriptionEnabled: Boolean,
    onSetOfflineAudioTranscriptionEnabled: (Boolean) -> Unit,
    onDownloadNaraSar: () -> Unit,
    onSetCloudAudioTranscriptionEnabled: (Boolean) -> Unit,
    onStartMicrophoneCapture: () -> Unit,
    onStopMicrophoneCapture: () -> Unit,
    screenShareStatus: String,
    isScreenSharing: Boolean,
    onStartScreenSharing: () -> Unit,
    onStopScreenSharing: () -> Unit,
    hasLatestScreenFrame: Boolean,
    screenAnalysisStatus: String,
    screenAnalysisOutput: String,
    onAnalyzeLatestScreen: () -> Unit,
    cameraStatus: String,
    cameraFacingLabel: String,
    isCameraActive: Boolean,
    hasLatestCameraFrame: Boolean,
    isCapturingCameraImage: Boolean,
    isAnalyzingCameraImage: Boolean,
    cameraAnalysisStatus: String,
    cameraAnalysisOutput: String,
    onCameraPreviewViewChanged: (PreviewView?) -> Unit,
    onStartCamera: () -> Unit,
    onToggleCameraFacing: () -> Unit,
    onStopCamera: () -> Unit,
    onCaptureAndAnalyzeCameraImage: () -> Unit,
    onCancelCameraAnalysis: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onArmGate: () -> Unit,
    onEmergencyStop: () -> Unit,
    onRequestScreenObservation: () -> Unit,
    onClearScreenObservation: () -> Unit,
    onUseScreenObservation: () -> Unit,
    onApproveAgentTool: () -> Unit,
    onDenyAgentTool: () -> Unit,
    onModelSelected: (Uri) -> Unit,
    onCancelModelImport: () -> Unit,
    onInitializeModel: () -> Unit,
    onRunInferenceSmokeTest: () -> Unit,
    onCancelInference: () -> Unit,
    onOpenGemmaModel: () -> Unit,
    onOpenGemmaTerms: () -> Unit,
    coreEndpoint: String,
    coreTokenInput: String,
    hasSavedCoreCredentials: Boolean,
    coreConnectionStatus: String,
    coreConnectionReady: Boolean,
    isTestingCoreConnection: Boolean,
    onCoreEndpointChange: (String) -> Unit,
    onCoreTokenChange: (String) -> Unit,
    onSaveCoreSettings: () -> Unit,
    onTestCoreConnection: () -> Unit,
    onClearCoreSettings: () -> Unit,
    planObjective: String,
    planStatus: String,
    planOutput: String,
    isSubmittingPlan: Boolean,
    agentTaskGraphs: List<AgentTaskGraph>,
    agentTaskStorageStatus: String,
    pendingTaskApproval: AgentTaskApprovalView?,
    isExecutingTask: Boolean,
    taskExecutionStatus: String,
    taskExecutionReceipts: List<AgentTaskExecutionReceipt>,
    onCreateLocalTask: (String, String, String, String, String) -> Unit,
    onAcceptLocalTask: (String, Long) -> Unit,
    onRequestTaskApproval: (String, String, Long) -> Unit,
    onApproveTaskStep: (String, String, Long) -> Unit,
    onDenyTaskStep: (String, String, Long) -> Unit,
    onPauseLocalTask: (String, Long) -> Unit,
    onResumeLocalTask: (String, Long) -> Unit,
    onCancelLocalTask: (String, Long) -> Unit,
    onPlanObjectiveChange: (String) -> Unit,
    onCreatePlan: () -> Unit,
    deviceSelfTestStatus: String,
    deviceSelfTestSummary: String,
    deviceSelfTestReportPreview: String,
    isRunningDeviceSelfTest: Boolean,
    hasDeviceSelfTestReport: Boolean,
    onRunDeviceSelfTest: () -> Unit,
    onShareDeviceSelfTestReport: () -> Unit,
    githubReportTokenInput: String,
    hasSavedGitHubReportToken: Boolean,
    githubReportCredentialStatus: String,
    githubReportUploadStatus: String,
    githubReportUploadUrl: String,
    isSavingGitHubReportToken: Boolean,
    isUploadingGitHubReport: Boolean,
    onGitHubReportTokenChange: (String) -> Unit,
    onSaveGitHubReportToken: () -> Unit,
    onForgetGitHubReportToken: () -> Unit,
    onUploadDeviceSelfTestReport: () -> Unit,
    memoryRecords: List<MemoryRecord>,
    memoryStatus: String,
    memorySearchQuery: String,
    onMemorySearchChange: (String) -> Unit,
    onRefreshMemories: () -> Unit,
    onSaveMemory: (String, String, MemoryKind) -> Unit,
    onUpdateMemory: (String, String, String, MemoryKind) -> Unit,
    onArchiveMemory: (String) -> Unit,
    onForgetMemory: (String) -> Unit,
    canUndoMemoryForget: Boolean,
    onUndoMemoryForget: () -> Unit,
) {
    var destination by rememberSaveable { mutableStateOf(SkydiveDestination.CHAT) }
    var companionMinimal by rememberSaveable { mutableStateOf(false) }
    var showCompanionNamePicker by rememberSaveable { mutableStateOf(false) }
    var showTtsSetupDialog by rememberSaveable { mutableStateOf(false) }
    var ttsDialogVoiceId by rememberSaveable { mutableStateOf(ttsVoiceId) }
    val companionState = when {
        isCapturingAudio -> "LISTENING"
        isSendingChat || isRunningInference -> "THINKING"
        isAnalyzingCameraImage -> "OBSERVING"
        ttsActiveMessageId != null -> "SPEAKING"
        else -> "RESTING"
    }
    val modelPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { selectedUri -> if (selectedUri != null) onModelSelected(selectedUri) },
    )
    val chatImagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { selectedUri -> if (selectedUri != null) onChatImageSelected(selectedUri) },
    )

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Mint,
            onPrimary = Ink,
            secondary = Gold,
            onSecondary = Ink,
            tertiary = Blue,
            background = Ink,
            onBackground = Paper,
            surface = Panel,
            onSurface = Paper,
            surfaceVariant = PanelRaised,
            onSurfaceVariant = Muted,
            outline = Line,
            error = Danger,
        ),
    ) {
        Scaffold(
            containerColor = Ink,
            bottomBar = {
                NavigationBar(
                    containerColor = Panel,
                    contentColor = Paper,
                    tonalElevation = 0.dp,
                ) {
                    SkydiveDestination.primary.forEach { item ->
                        val selected = destination == item
                        NavigationBarItem(
                            selected = selected,
                            onClick = { destination = item },
                            icon = { Text(item.glyph, fontSize = 19.sp, fontWeight = FontWeight.Medium) },
                            label = { Text(item.title, fontSize = 11.sp, maxLines = 1, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal) },
                            alwaysShowLabel = true,
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Ink,
                                selectedTextColor = Mint,
                                indicatorColor = Mint,
                                unselectedIconColor = Muted,
                                unselectedTextColor = Muted,
                            ),
                        )
                    }
                }
            },
        ) { insets ->
            Column(Modifier.fillMaxSize().padding(insets)) {
                AppHeader(
                    destination = destination,
                    companionName = companionName,
                    companionState = companionState,
                    companionMinimal = companionMinimal,
                    onToggleCompanion = { companionMinimal = !companionMinimal },
                    onRequestNamePicker = { showCompanionNamePicker = true },
                    onOpenSafety = { destination = SkydiveDestination.APPROVALS },
                )
                if (showTtsSetupDialog) {
                    AlertDialog(
                        onDismissRequest = {
                            if (!isDownloadingTtsVoice) showTtsSetupDialog = false
                        },
                        title = { Text("Offline Burmese + English voice", color = Paper) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "Choose a voice she can use to read assistant replies aloud. The selected ONNX voice pack is about 181 MiB and is downloaded once to private app storage.",
                                    color = Muted,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                )
                                Text(
                                    "Speech synthesis is performed on this phone. Chat text and generated audio are not uploaded by this feature. Microphone permission is not required.",
                                    color = Paper,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                )
                                NaraTtsVoiceCatalog.voices.forEach { voice ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().clickable(enabled = !isDownloadingTtsVoice) {
                                            ttsDialogVoiceId = voice.id
                                        },
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        RadioButton(
                                            selected = ttsDialogVoiceId == voice.id,
                                            onClick = { ttsDialogVoiceId = voice.id },
                                            enabled = !isDownloadingTtsVoice,
                                        )
                                        Text(voice.label, color = Paper, fontSize = 14.sp)
                                    }
                                }
                                if (ttsDownloadStatus.isNotBlank()) {
                                    Text(ttsDownloadStatus, color = Muted, fontSize = 10.sp, lineHeight = 14.sp)
                                }
                                if (ttsDownloadProgress.isNotBlank()) {
                                    Text(ttsDownloadProgress, color = Mint, fontSize = 10.sp)
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(
                                enabled = !isDownloadingTtsVoice,
                                onClick = {
                                    onDownloadTtsVoice(ttsDialogVoiceId)
                                },
                            ) {
                                Text(
                                    if (isDownloadingTtsVoice) "Downloading…" else "Download / verify voice",
                                    color = Mint,
                                )
                            }
                        },
                        dismissButton = {
                            TextButton(
                                enabled = !isDownloadingTtsVoice,
                                onClick = { showTtsSetupDialog = false },
                            ) {
                                Text("Close", color = Muted)
                            }
                        },
                        containerColor = Panel,
                    )
                }
                if (showCompanionNamePicker) {
                    AlertDialog(
                        onDismissRequest = { showCompanionNamePicker = false },
                        title = { Text("Choose her name", color = Paper) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    "She has a few names she likes. Choose one for her; you can change it later.",
                                    color = Muted,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                )
                                CompanionIdentity.nameOptions.forEach { option ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth()
                                            .clickable {
                                                onCompanionNameChange(option)
                                                showCompanionNamePicker = false
                                            },
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        RadioButton(
                                            selected = companionName == option,
                                            onClick = {
                                                onCompanionNameChange(option)
                                                showCompanionNamePicker = false
                                            },
                                        )
                                        Text(option, color = Paper, fontSize = 14.sp)
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { showCompanionNamePicker = false }) {
                                Text("Done", color = Mint)
                            }
                        },
                        containerColor = Panel,
                    )
                }
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) {
                    when (destination) {
                    SkydiveDestination.CHAT -> ChatPage(
                        messages = chatMessages,
                        draft = chatDraft,
                        status = chatStatus,
                        modelReady = localModel.engineReady,
                        isSending = isSendingChat,
                        imageName = chatImageName,
                        onPickImage = { chatImagePickerLauncher.launch(arrayOf("image/*")) },
                        onClearImage = onClearChatImage,
                        onDraftChange = onChatDraftChange,
                        onSend = onSendChat,
                        onCancel = onCancelChat,
                        onOpenSettings = { destination = SkydiveDestination.SETTINGS },
                        isCapturingAudio = isCapturingAudio,
                        onStartMicrophoneCapture = onStartMicrophoneCapture,
                        onStopMicrophoneCapture = onStopMicrophoneCapture,
                        screenShareStatus = screenShareStatus,
                        isScreenSharing = isScreenSharing,
                        onStartScreenSharing = onStartScreenSharing,
                        onStopScreenSharing = onStopScreenSharing,
                        hasLatestScreenFrame = hasLatestScreenFrame,
                        screenAnalysisStatus = screenAnalysisStatus,
                        screenAnalysisOutput = screenAnalysisOutput,
                        onAnalyzeLatestScreen = onAnalyzeLatestScreen,
                        onOpenCamera = {
                            destination = SkydiveDestination.DASHBOARD
                            onStartCamera()
                        },
                        ttsVoiceId = ttsVoiceId,
                        ttsVoiceInstalled = ttsVoiceInstalled,
                        autoSpeakReplies = autoSpeakReplies,
                        onAutoSpeakRepliesChange = onAutoSpeakRepliesChange,
                        isDownloadingTtsVoice = isDownloadingTtsVoice,
                        ttsDownloadStatus = ttsDownloadStatus,
                        ttsDownloadProgress = ttsDownloadProgress,
                        ttsActiveMessageId = ttsActiveMessageId,
                        onOpenTtsSetup = {
                            ttsDialogVoiceId = ttsVoiceId
                            showTtsSetupDialog = true
                        },
                        onSpeakMessage = onSpeakMessage,
                        onStopSpeech = onStopSpeech,
                    )
                    SkydiveDestination.DASHBOARD -> DashboardPage(
                        gate, localModel, modelStatus, coreConnectionReady, inferenceStatus, inferenceOutput,
                        isInitializingModel, isRunningInference,
                        audioCaptureStatus, isCapturingAudio, audioFramesCaptured, audioSignalLevel,
                        cloudAudioTranscriptionEnabled, isCheckingAudioTranscription, audioTranscriptionStatus,
                        audioTranscriptOutput, audioChunksDropped,
                        naraSarInstalled, isDownloadingNaraSar, naraSarDownloadStatus, naraSarDownloadProgress,
                        offlineAudioTranscriptionEnabled, onSetOfflineAudioTranscriptionEnabled, onDownloadNaraSar,
                        onSetCloudAudioTranscriptionEnabled,
                        onStartMicrophoneCapture, onStopMicrophoneCapture,
                        cameraStatus = cameraStatus,
                        cameraFacingLabel = cameraFacingLabel,
                        isCameraActive = isCameraActive,
                        hasLatestCameraFrame = hasLatestCameraFrame,
                        isCapturingCameraImage = isCapturingCameraImage,
                        isAnalyzingCameraImage = isAnalyzingCameraImage,
                        cameraAnalysisStatus = cameraAnalysisStatus,
                        cameraAnalysisOutput = cameraAnalysisOutput,
                        onCameraPreviewViewChanged = onCameraPreviewViewChanged,
                        onStartCamera = onStartCamera,
                        onToggleCameraFacing = onToggleCameraFacing,
                        onStopCamera = onStopCamera,
                        onCaptureAndAnalyzeCameraImage = onCaptureAndAnalyzeCameraImage,
                        onCancelCameraAnalysis = onCancelCameraAnalysis,
                        onOpenSettings = { destination = SkydiveDestination.SETTINGS },
                        onRunInferenceSmokeTest = onRunInferenceSmokeTest,
                        onCancelInference = onCancelInference,
                    )
                    SkydiveDestination.TASKS -> TasksPage(
                        gate = gate,
                        coreConnectionReady = coreConnectionReady,
                        planObjective = planObjective,
                        planStatus = planStatus,
                        planOutput = planOutput,
                        isSubmittingPlan = isSubmittingPlan,
                        agentTaskGraphs = agentTaskGraphs,
                        agentTaskStorageStatus = agentTaskStorageStatus,
                        pendingTaskApproval = pendingTaskApproval,
                        isExecutingTask = isExecutingTask,
                        taskExecutionStatus = taskExecutionStatus,
                        taskExecutionReceipts = taskExecutionReceipts,
                        onCreateLocalTask = onCreateLocalTask,
                        onAcceptLocalTask = onAcceptLocalTask,
                        onRequestTaskApproval = onRequestTaskApproval,
                        onApproveTaskStep = onApproveTaskStep,
                        onDenyTaskStep = onDenyTaskStep,
                        onPauseLocalTask = onPauseLocalTask,
                        onResumeLocalTask = onResumeLocalTask,
                        onCancelLocalTask = onCancelLocalTask,
                        onPlanObjectiveChange = onPlanObjectiveChange,
                        onCreatePlan = onCreatePlan,
                        onOpenSettings = { destination = SkydiveDestination.SETTINGS },
                        onOpenApprovals = { destination = SkydiveDestination.APPROVALS },
                    )
                    SkydiveDestination.APPROVALS -> ApprovalsPage(
                        gate = gate,
                        screenObservationStatus = screenObservationStatus,
                        screenObservationText = screenObservationText,
                        pendingAgentTool = pendingAgentTool,
                        pendingTaskApproval = pendingTaskApproval,
                        isExecutingTask = isExecutingTask,
                        isResolvingAgentTool = isResolvingAgentTool,
                        agentToolStatus = agentToolStatus,
                        onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                        onArmGate = onArmGate,
                        onEmergencyStop = onEmergencyStop,
                        onRequestScreenObservation = onRequestScreenObservation,
                        onClearScreenObservation = onClearScreenObservation,
                        onUseScreenObservation = onUseScreenObservation,
                        onApproveAgentTool = onApproveAgentTool,
                        onDenyAgentTool = onDenyAgentTool,
                        onApproveTaskStep = onApproveTaskStep,
                        onDenyTaskStep = onDenyTaskStep,
                    )
                    SkydiveDestination.MEMORY -> MemoryPage(
                        records = memoryRecords,
                        status = memoryStatus,
                        searchQuery = memorySearchQuery,
                        onSearchChange = onMemorySearchChange,
                        onRefresh = onRefreshMemories,
                        onSave = onSaveMemory,
                        onUpdate = onUpdateMemory,
                        onArchive = onArchiveMemory,
                        onForget = onForgetMemory,
                        canUndoForget = canUndoMemoryForget,
                        onUndoForget = onUndoMemoryForget,
                    )
                    SkydiveDestination.ACTIVITY -> ActivityPage(
                        gate, localModel, inferenceStatus, agentActionJournalEntries, taskExecutionReceipts,
                    )
                    SkydiveDestination.SETTINGS -> SettingsPage(
                        gate = gate,
                        localModel = localModel,
                        modelStatus = modelStatus,
                        availableModelStorage = availableModelStorage,
                        availableModelMemory = availableModelMemory,
                        isInitializingModel = isInitializingModel,
                        isRunningInference = isRunningInference,
                        onModelSelected = { modelPickerLauncher.launch(arrayOf("*/*")) },
                        onCancelModelImport = onCancelModelImport,
                        onInitializeModel = onInitializeModel,
                        onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                        onArmGate = onArmGate,
                        onEmergencyStop = onEmergencyStop,
                        onOpenGemmaModel = onOpenGemmaModel,
                        onOpenGemmaTerms = onOpenGemmaTerms,
                        coreEndpoint = coreEndpoint,
                        coreTokenInput = coreTokenInput,
                        hasSavedCoreCredentials = hasSavedCoreCredentials,
                        coreConnectionStatus = coreConnectionStatus,
                        isTestingCoreConnection = isTestingCoreConnection,
                        onCoreEndpointChange = onCoreEndpointChange,
                        onCoreTokenChange = onCoreTokenChange,
                        onSaveCoreSettings = onSaveCoreSettings,
                        onTestCoreConnection = onTestCoreConnection,
                        onClearCoreSettings = onClearCoreSettings,
                        ttsVoiceId = ttsVoiceId,
                        ttsVoiceInstalled = ttsVoiceInstalled,
                        autoSpeakReplies = autoSpeakReplies,
                        onAutoSpeakRepliesChange = onAutoSpeakRepliesChange,
                        isDownloadingTtsVoice = isDownloadingTtsVoice,
                        ttsDownloadStatus = ttsDownloadStatus,
                        ttsDownloadProgress = ttsDownloadProgress,
                        onOpenTtsSetup = {
                            ttsDialogVoiceId = ttsVoiceId
                            showTtsSetupDialog = true
                        },
                        deviceSelfTestStatus = deviceSelfTestStatus,
                        deviceSelfTestSummary = deviceSelfTestSummary,
                        deviceSelfTestReportPreview = deviceSelfTestReportPreview,
                        isRunningDeviceSelfTest = isRunningDeviceSelfTest,
                        hasDeviceSelfTestReport = hasDeviceSelfTestReport,
                        onRunDeviceSelfTest = onRunDeviceSelfTest,
                        onShareDeviceSelfTestReport = onShareDeviceSelfTestReport,
                        githubReportTokenInput = githubReportTokenInput,
                        hasSavedGitHubReportToken = hasSavedGitHubReportToken,
                        githubReportCredentialStatus = githubReportCredentialStatus,
                        githubReportUploadStatus = githubReportUploadStatus,
                        githubReportUploadUrl = githubReportUploadUrl,
                        isSavingGitHubReportToken = isSavingGitHubReportToken,
                        isUploadingGitHubReport = isUploadingGitHubReport,
                        onGitHubReportTokenChange = onGitHubReportTokenChange,
                        onSaveGitHubReportToken = onSaveGitHubReportToken,
                        onForgetGitHubReportToken = onForgetGitHubReportToken,
                        onUploadDeviceSelfTestReport = onUploadDeviceSelfTestReport,
                        inferenceStatus = inferenceStatus,
                        onRunInferenceSmokeTest = onRunInferenceSmokeTest,
                        onCancelInference = onCancelInference,
                    )
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraPreviewSurface(onPreviewViewChanged: (PreviewView?) -> Unit) {
    val context = LocalContext.current
    val currentCallback by rememberUpdatedState(onPreviewViewChanged)
    val previewView = remember(context) {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    DisposableEffect(previewView) {
        currentCallback(previewView)
        onDispose { currentCallback(null) }
    }

    AndroidView(
        factory = { previewView },
        modifier = Modifier
            .fillMaxWidth()
            .height(248.dp)
            .clip(RoundedCornerShape(16.dp)),
        update = { currentCallback(it) },
    )
}

@Composable
private fun AppHeader(
    destination: SkydiveDestination,
    companionName: String,
    companionState: String,
    companionMinimal: Boolean,
    onToggleCompanion: () -> Unit,
    onRequestNamePicker: () -> Unit,
    onOpenSafety: () -> Unit,
) {
    Box(
        Modifier.fillMaxWidth()
            .height(88.dp)
            .background(Ink),
    ) {
        Row(
            modifier = Modifier.align(Alignment.CenterStart).padding(start = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OrbitalMark(Modifier.size(27.dp))
            Spacer(Modifier.width(9.dp))
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    "NEXUS",
                    color = SeaGlass,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.8.sp,
                )
                Text(
                    destination.title,
                    color = Paper,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    if (companionName == CompanionIdentity.DEFAULT_NAME) "Choose her name" else companionName,
                    modifier = Modifier.clickable(onClick = onRequestNamePicker),
                    color = Muted,
                    fontSize = 9.sp,
                    maxLines = 1,
                )
            }
        }

        // An open arch marks the in-app portal; it is deliberately not a fake OS capsule.
        Canvas(
            Modifier.align(Alignment.TopCenter)
                .width(118.dp)
                .height(54.dp),
        ) {
            val stroke = 1.2.dp.toPx()
            drawArc(
                color = SeaGlass.copy(alpha = 0.72f),
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(size.width * 0.12f, size.height * 0.05f),
                size = androidx.compose.ui.geometry.Size(size.width * 0.76f, size.height * 1.34f),
                style = Stroke(width = stroke),
            )
            drawArc(
                color = Copper.copy(alpha = 0.45f),
                startAngle = 198f,
                sweepAngle = 144f,
                useCenter = false,
                topLeft = Offset(size.width * 0.20f, size.height * 0.14f),
                size = androidx.compose.ui.geometry.Size(size.width * 0.60f, size.height * 1.10f),
                style = Stroke(width = 0.7.dp.toPx()),
            )
        }
        PortalCharacter(
            mood = companionState,
            minimal = companionMinimal,
            modifier = Modifier.align(Alignment.TopCenter)
                .padding(top = 20.dp)
                .size(if (companionMinimal) 48.dp else 62.dp)
                .clickable(onClick = onToggleCompanion),
        )
        Column(
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 15.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Surface(
                modifier = Modifier.clip(RoundedCornerShape(12.dp))
                    .heightIn(min = 48.dp)
                    .clickable(onClick = onOpenSafety),
                color = if (companionState == "LISTENING") SeaGlass.copy(alpha = 0.13f) else Panel,
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (companionState == "LISTENING") SeaGlass.copy(alpha = 0.42f) else Line,
                ),
            ) {
                Text(
                    "◇  SAFETY",
                    Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    color = if (companionState == "LISTENING") SeaGlass else Muted,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.7.sp,
                )
            }
            Text(
                companionState.lowercase(Locale.US),
                color = when (companionState) {
                    "LISTENING" -> SeaGlass
                    "THINKING" -> Iris
                    "SPEAKING" -> Copper
                    "OBSERVING" -> Blue
                    else -> Muted
                },
                fontSize = 9.sp,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PortalCharacter(
    mood: String,
    minimal: Boolean,
    modifier: Modifier = Modifier,
) {
    val motion = rememberInfiniteTransition(label = "nocturne-companion")
    val breathing by motion.animateFloat(
        initialValue = 1f,
        targetValue = 1.018f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2_800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breathing",
    )
    val blink by motion.animateFloat(
        initialValue = 1f,
        targetValue = 0.10f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 4_700
                1f at 0
                1f at 4_350
                0.10f at 4_410
                1f at 4_480
                1f at 4_700
            },
        ),
        label = "blink",
    )

    Canvas(modifier.graphicsLayer {
        scaleX = breathing
        scaleY = breathing
    }) {
        val scale = size.minDimension / if (minimal) 69f else 78f
        val cx = size.width / 2f
        val hair = Color(0xFF28232D)
        val skin = Color(0xFFF1CFBC)
        val cloth = Color(0xFF568A82)
        val clothLight = SeaGlass
        val eye = Color(0xFF342B3D)
        val cheek = Color(0xFFD98F82)

        drawCircle(Copper.copy(alpha = 0.10f), 35f * scale, Offset(cx, 38f * scale))
        if (!minimal) {
            drawRoundRect(
                color = cloth,
                topLeft = Offset(cx - 21f * scale, 52f * scale),
                size = androidx.compose.ui.geometry.Size(42f * scale, 28f * scale),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(13f * scale),
            )
            drawRoundRect(
                color = clothLight.copy(alpha = 0.72f),
                topLeft = Offset(cx - 3f * scale, 55f * scale),
                size = androidx.compose.ui.geometry.Size(6f * scale, 19f * scale),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(3f * scale),
            )
            drawLine(
                color = cloth,
                start = Offset(cx - 16f * scale, 57f * scale),
                end = Offset(cx - 24f * scale, 69f * scale),
                strokeWidth = 6f * scale,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = cloth,
                start = Offset(cx + 16f * scale, 57f * scale),
                end = Offset(cx + 23f * scale, 62f * scale),
                strokeWidth = 6f * scale,
                cap = StrokeCap.Round,
            )
            drawCircle(skin, 3.1f * scale, Offset(cx - 24f * scale, 69f * scale))
            drawCircle(skin, 3.1f * scale, Offset(cx + 23f * scale, 62f * scale))
            drawCircle(Copper, 1.7f * scale, Offset(cx, 59f * scale))
        } else {
            drawOval(
                color = cloth,
                topLeft = Offset(cx - 15f * scale, 49f * scale),
                size = androidx.compose.ui.geometry.Size(30f * scale, 23f * scale),
            )
            drawCircle(skin, 3f * scale, Offset(cx - 15f * scale, 55f * scale))
            drawCircle(skin, 3f * scale, Offset(cx + 15f * scale, 55f * scale))
            drawCircle(Copper, 1.5f * scale, Offset(cx, 57f * scale))
        }

        drawOval(
            color = hair,
            topLeft = Offset(cx - 20f * scale, 7f * scale),
            size = androidx.compose.ui.geometry.Size(40f * scale, 53f * scale),
        )
        drawCircle(skin, 4f * scale, Offset(cx - 16f * scale, 36f * scale))
        drawCircle(skin, 4f * scale, Offset(cx + 16f * scale, 36f * scale))
        drawOval(
            color = skin,
            topLeft = Offset(cx - 15.5f * scale, 18f * scale),
            size = androidx.compose.ui.geometry.Size(31f * scale, 39f * scale),
        )
        drawArc(
            color = hair,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(cx - 20f * scale, 7f * scale),
            size = androidx.compose.ui.geometry.Size(40f * scale, 34f * scale),
        )
        val fringe = androidx.compose.ui.graphics.Path().apply {
            moveTo(cx - 16f * scale, 26f * scale)
            quadraticTo(cx - 8f * scale, 10f * scale, cx, 23f * scale)
            quadraticTo(cx + 10f * scale, 9f * scale, cx + 17f * scale, 27f * scale)
            lineTo(cx + 10f * scale, 31f * scale)
            lineTo(cx + 4f * scale, 25f * scale)
            lineTo(cx - 3f * scale, 32f * scale)
            lineTo(cx - 9f * scale, 26f * scale)
            close()
        }
        drawPath(fringe, hair)

        val gazeOffset = when (mood) {
            "THINKING" -> -1.3f * scale
            "OBSERVING" -> -1.7f * scale
            "LISTENING" -> 0.7f * scale
            else -> 0f
        }
        val eyeY = if (mood == "THINKING") 34f * scale else 36f * scale
        val eyeHeight = 6.5f * scale * blink.coerceAtLeast(0.10f)
        drawOval(
            Color.White,
            Offset(cx - 10.5f * scale, eyeY - eyeHeight / 2f),
            androidx.compose.ui.geometry.Size(7f * scale, eyeHeight),
        )
        drawOval(
            Color.White,
            Offset(cx + 3.5f * scale, eyeY - eyeHeight / 2f),
            androidx.compose.ui.geometry.Size(7f * scale, eyeHeight),
        )
        if (blink > 0.34f) {
            drawCircle(eye, 2.1f * scale, Offset(cx - 7f * scale + gazeOffset, eyeY))
            drawCircle(eye, 2.1f * scale, Offset(cx + 7f * scale + gazeOffset, eyeY))
            drawCircle(Color.White, 0.8f * scale, Offset(cx - 7.8f * scale + gazeOffset, eyeY - 0.8f * scale))
            drawCircle(Color.White, 0.8f * scale, Offset(cx + 6.2f * scale + gazeOffset, eyeY - 0.8f * scale))
        } else {
            drawLine(
                eye,
                Offset(cx - 10.5f * scale, eyeY),
                Offset(cx - 3.5f * scale, eyeY),
                strokeWidth = 1.2f * scale,
                cap = StrokeCap.Round,
            )
            drawLine(
                eye,
                Offset(cx + 3.5f * scale, eyeY),
                Offset(cx + 10.5f * scale, eyeY),
                strokeWidth = 1.2f * scale,
                cap = StrokeCap.Round,
            )
        }
        drawCircle(cheek.copy(alpha = 0.22f), 2.1f * scale, Offset(cx - 11f * scale, 42f * scale))
        drawCircle(cheek.copy(alpha = 0.22f), 2.1f * scale, Offset(cx + 11f * scale, 42f * scale))

        when (mood) {
            "LISTENING" -> drawOval(
                color = cheek,
                topLeft = Offset(cx - 2.2f * scale, 43f * scale),
                size = androidx.compose.ui.geometry.Size(4.4f * scale, 4.8f * scale),
            )
            "SPEAKING" -> drawOval(
                color = cheek,
                topLeft = Offset(cx - 2.5f * scale, 43f * scale),
                size = androidx.compose.ui.geometry.Size(5f * scale, 5.8f * scale),
            )
            "THINKING" -> drawLine(
                cheek,
                Offset(cx - 2.8f * scale, 46f * scale),
                Offset(cx + 2.5f * scale, 45.6f * scale),
                strokeWidth = 1.3f * scale,
                cap = StrokeCap.Round,
            )
            else -> drawArc(
                color = cheek,
                startAngle = 12f,
                sweepAngle = 156f,
                useCenter = false,
                topLeft = Offset(cx - 3f * scale, 43f * scale),
                size = androidx.compose.ui.geometry.Size(6f * scale, 4f * scale),
                style = Stroke(width = 1.1f * scale),
            )
        }
        if (mood == "OBSERVING") drawCircle(Copper, 1.6f * scale, Offset(cx + 22f * scale, 26f * scale))
        if (mood == "THINKING") drawCircle(Iris, 1.4f * scale, Offset(cx - 22f * scale, 23f * scale))
        if (mood == "SPEAKING") drawArc(
            SeaGlass,
            200f,
            140f,
            false,
            topLeft = Offset(cx - 24f * scale, 9f * scale),
            size = androidx.compose.ui.geometry.Size(48f * scale, 48f * scale),
            style = Stroke(width = 1.0f * scale),
        )
    }
}

@Composable
private fun OrbitalMark(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension * 0.36f
        drawCircle(Mint.copy(alpha = 0.16f), size.minDimension * 0.48f, center)
        drawCircle(Mint, radius, center, style = Stroke(width = 1.6.dp.toPx()))
        drawArc(
            color = Gold,
            startAngle = -52f,
            sweepAngle = 204f,
            useCenter = false,
            topLeft = Offset(center.x - radius * 0.68f, center.y - radius * 0.68f),
            size = androidx.compose.ui.geometry.Size(radius * 1.36f, radius * 1.36f),
            style = Stroke(width = 2.dp.toPx()),
        )
        drawCircle(Paper, size.minDimension * 0.055f, center)
    }
}

@Composable
private fun ChatPage(
    messages: List<SkydiveChatMessage>,
    draft: String,
    status: String,
    modelReady: Boolean,
    isSending: Boolean,
    imageName: String?,
    onPickImage: () -> Unit,
    onClearImage: () -> Unit,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onCancel: () -> Unit,
    onOpenSettings: () -> Unit,
    isCapturingAudio: Boolean,
    onStartMicrophoneCapture: () -> Unit,
    onStopMicrophoneCapture: () -> Unit,
    screenShareStatus: String,
    isScreenSharing: Boolean,
    onStartScreenSharing: () -> Unit,
    onStopScreenSharing: () -> Unit,
    hasLatestScreenFrame: Boolean,
    screenAnalysisStatus: String,
    screenAnalysisOutput: String,
    onAnalyzeLatestScreen: () -> Unit,
    onOpenCamera: () -> Unit,
    ttsVoiceId: String,
    ttsVoiceInstalled: Boolean,
    autoSpeakReplies: Boolean,
    onAutoSpeakRepliesChange: (Boolean) -> Unit,
    isDownloadingTtsVoice: Boolean,
    ttsDownloadStatus: String,
    ttsDownloadProgress: String,
    ttsActiveMessageId: String?,
    onOpenTtsSetup: () -> Unit,
    onSpeakMessage: (String, String) -> Unit,
    onStopSpeech: () -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size)
    }
    LaunchedEffect(messages.lastOrNull()?.text) {
        if (messages.isNotEmpty()) {
            val lastVisibleIndex = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            if (ChatHistoryPolicy.shouldAutoFollowStreamingMessage(lastVisibleIndex, messages.lastIndex)) {
                listState.scrollToItem(messages.size)
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().imePadding(),
    ) {
        // Collapse secondary voice metadata when the usable viewport is short.
        // This responds to IME insets without reading version-sensitive inset values.
        val compactLayout = maxHeight < 520.dp
        Column(
            modifier = Modifier.fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "01 / CONVERSATION",
                        color = Copper,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.3.sp,
                    )
                    Text(
                        "A quieter place to think.",
                        color = Paper,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                    )
                }
                StatusPill(
                    if (modelReady) "LOCAL READY" else "MODEL NEEDED",
                    if (modelReady) SeaGlass else Copper,
                )
            }

            // Keep the conversation controls in view when the IME reduces the usable height.
            // Voice setup remains one tap away through the Voice action in the quick-action row.
            if (!compactLayout) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(if (ttsVoiceInstalled) SeaGlass else Muted))
                        Text(
                            if (ttsVoiceInstalled) (NaraTtsVoiceCatalog.find(ttsVoiceId)?.label ?: ttsVoiceId) + " · OFFLINE VOICE"
                            else "VOICE NOT INSTALLED",
                            color = if (ttsVoiceInstalled) SeaGlass else Muted,
                            fontSize = 9.sp,
                            letterSpacing = 0.4.sp,
                        )
                    }
                    TextButton(
                        onClick = onOpenTtsSetup,
                        contentPadding = PaddingValues(horizontal = 7.dp, vertical = 0.dp),
                    ) {
                        Text(if (isDownloadingTtsVoice) "Downloading…" else "Voice settings", color = SeaGlass, fontSize = 10.sp)
                    }
                }
                if (ttsDownloadProgress.isNotBlank()) {
                    Text(ttsDownloadProgress, color = Copper, fontSize = 10.sp, maxLines = 2)
                }
                if (isDownloadingTtsVoice || !ttsVoiceInstalled) {
                    Text(
                        ttsDownloadStatus,
                        color = Muted,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        maxLines = 2,
                    )
                }

                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Start,
                ) {
                    Checkbox(
                        checked = autoSpeakReplies,
                        onCheckedChange = onAutoSpeakRepliesChange,
                        enabled = ttsVoiceInstalled && !isDownloadingTtsVoice,
                    )
                    Text(
                        "Read completed replies aloud",
                        color = if (ttsVoiceInstalled) Paper else Muted,
                        fontSize = 11.sp,
                    )
                }
            }

            if (messages.isEmpty()) {
                Box(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("N O C T U R N E", color = Copper, fontSize = 9.sp, letterSpacing = 2.1.sp)
                        Text(
                            "Begin anywhere.",
                            color = Paper,
                            fontSize = 30.sp,
                            lineHeight = 35.sp,
                            fontWeight = FontWeight.Normal,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                        )
                        Text(
                            "Write in Burmese, English, or both. The conversation will use your initialized local model; no response is fabricated while the model is unavailable.",
                            color = Muted,
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                        )
                        if (!modelReady) {
                            OutlinedButton(
                                onClick = onOpenSettings,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = SeaGlass),
                                border = androidx.compose.foundation.BorderStroke(1.dp, SeaGlass.copy(alpha = 0.42f)),
                            ) {
                                Text("Set up a local model", fontSize = 12.sp)
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 12.dp),
                ) {
                    items(items = messages, key = { it.id }) { message ->
                        ChatMessageBubble(
                            message = message,
                            isSpeaking = ttsActiveMessageId == message.id,
                            onSpeak = {
                                if (ttsVoiceInstalled) onSpeakMessage(message.id, message.text)
                                else onOpenTtsSetup()
                            },
                            onStopSpeech = onStopSpeech,
                        )
                    }
                    item(key = "chat-bottom-anchor") {
                        Spacer(Modifier.height(1.dp))
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = if (isCapturingAudio) onStopMicrophoneCapture else onStartMicrophoneCapture,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    enabled = !isSending || isCapturingAudio,
                    contentPadding = PaddingValues(horizontal = 7.dp, vertical = 8.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = if (isCapturingAudio) Copper else SeaGlass,
                    ),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (isCapturingAudio) Copper.copy(alpha = 0.65f) else Line,
                    ),
                ) {
                    Text(if (isCapturingAudio) "Stop mic" else "Listen", fontSize = 10.sp, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onPickImage,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    enabled = !isSending,
                    contentPadding = PaddingValues(horizontal = 7.dp, vertical = 8.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = if (imageName != null) SeaGlass else Paper),
                    border = androidx.compose.foundation.BorderStroke(1.dp, if (imageName != null) SeaGlass.copy(alpha = 0.55f) else Line),
                ) {
                    Text(if (imageName != null) "Photo ready" else "Photo", fontSize = 10.sp, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenCamera,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 7.dp, vertical = 8.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Paper),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Line),
                ) {
                    Text("Camera", fontSize = 10.sp, maxLines = 1)
                }
                OutlinedButton(
                    onClick = if (isScreenSharing) onStopScreenSharing else onStartScreenSharing,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 5.dp, vertical = 8.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = if (isScreenSharing) Copper else SeaGlass,
                    ),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (isScreenSharing) Copper.copy(alpha = 0.7f) else SeaGlass.copy(alpha = 0.45f),
                    ),
                ) {
                    Text(if (isScreenSharing) "Stop share" else "Share", fontSize = 10.sp, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onAnalyzeLatestScreen,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    enabled = hasLatestScreenFrame && !isSending,
                    contentPadding = PaddingValues(horizontal = 5.dp, vertical = 8.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = if (hasLatestScreenFrame) SeaGlass else Muted,
                    ),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Line),
                ) {
                    Text("Analyze", fontSize = 10.sp, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenTtsSetup,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 7.dp, vertical = 8.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Paper),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Line),
                ) {
                    Text("Voice", fontSize = 10.sp, maxLines = 1)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    screenShareStatus,
                    color = if (isScreenSharing) SeaGlass else Muted,
                    fontSize = 10.sp,
                    maxLines = 2,
                )
                Text(screenAnalysisStatus, color = Muted, fontSize = 10.sp, maxLines = 2)
                if (screenAnalysisOutput.isNotBlank()) {
                    Text(screenAnalysisOutput, color = Paper, fontSize = 12.sp, maxLines = 5)
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = Panel,
                shape = RoundedCornerShape(18.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Line),
                tonalElevation = 0.dp,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(7.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (imageName != null) {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("PHOTO", color = SeaGlass, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(7.dp))
                            Text(
                                imageName,
                                modifier = Modifier.weight(1f),
                                color = Paper,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            TextButton(
                                onClick = onClearImage,
                                enabled = !isSending,
                                contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp),
                            ) { Text("Remove", color = Muted, fontSize = 10.sp) }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(1.dp),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = draft,
                            onValueChange = onDraftChange,
                            modifier = Modifier.weight(1f),
                            enabled = !isSending,
                            maxLines = 4,
                            placeholder = { Text("Message NEXUS…", color = Muted, fontSize = 13.sp) },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = { if (modelReady && (draft.isNotBlank() || imageName != null) && !isSending) onSend() },
                            ),
                        )
                        Button(
                            onClick = if (isSending) onCancel else onSend,
                            enabled = isSending || (modelReady && (draft.isNotBlank() || imageName != null)),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSending) Danger else SeaGlass,
                                contentColor = Ink,
                                disabledContainerColor = PanelRaised,
                                disabledContentColor = Muted,
                            ),
                            shape = RoundedCornerShape(13.dp),
                            modifier = Modifier.height(54.dp),
                            contentPadding = PaddingValues(horizontal = 13.dp),
                        ) {
                            Text(if (isSending) "Stop" else "Send", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                        }
                    }
                }
            }

            if (!compactLayout) {
                Text(
                    status,
                    modifier = Modifier.fillMaxWidth(),
                    color = Muted,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    maxLines = 2,
                )
            }
            }
    }
}

@Composable
private fun ChatMessageBubble(
    message: SkydiveChatMessage,
    isSpeaking: Boolean,
    onSpeak: () -> Unit,
    onStopSpeech: () -> Unit,
) {
    val fromUser = message.role == SkydiveChatRole.USER
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (fromUser) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top,
    ) {
        if (!fromUser) {
            OrbitalMark(Modifier.padding(top = 5.dp).size(19.dp))
            Spacer(Modifier.width(7.dp))
        }
        Surface(
            modifier = Modifier.widthIn(max = 316.dp),
            color = if (fromUser) Color(0xFF1D3032) else Panel,
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomEnd = if (fromUser) 5.dp else 16.dp,
                bottomStart = if (fromUser) 16.dp else 5.dp,
            ),
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                if (fromUser) SeaGlass.copy(alpha = 0.24f) else Line,
            ),
            tonalElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    if (fromUser) "YOU" else "NEXUS",
                    color = if (fromUser) SeaGlass else Copper,
                    fontSize = 9.sp,
                    letterSpacing = 1.1.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    message.text.ifBlank { "…" },
                    color = Paper,
                    fontSize = 14.sp,
                    lineHeight = 22.sp,
                )
                if (!fromUser) {
                    TextButton(
                        onClick = if (isSpeaking) onStopSpeech else onSpeak,
                        enabled = message.text.isNotBlank() && message.text != "Thinking…",
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                    ) {
                        Text(
                            if (isSpeaking) "Stop voice" else "Speak",
                            color = if (isSpeaking) Copper else SeaGlass,
                            fontSize = 10.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardPage(
    gate: ExecutionGateSnapshot,
    localModel: LocalModelUiState,
    modelStatus: String,
    coreConnectionReady: Boolean,
    inferenceStatus: String,
    inferenceOutput: String,
    isInitializingModel: Boolean,
    isRunningInference: Boolean,
    audioCaptureStatus: String,
    isCapturingAudio: Boolean,
    audioFramesCaptured: Long,
    audioSignalLevel: Float,
    cloudAudioTranscriptionEnabled: Boolean,
    isCheckingAudioTranscription: Boolean,
    audioTranscriptionStatus: String,
    audioTranscriptOutput: String,
    audioChunksDropped: Long,
    naraSarInstalled: Boolean,
    isDownloadingNaraSar: Boolean,
    naraSarDownloadStatus: String,
    naraSarDownloadProgress: String,
    offlineAudioTranscriptionEnabled: Boolean,
    onSetOfflineAudioTranscriptionEnabled: (Boolean) -> Unit,
    onDownloadNaraSar: () -> Unit,
    onSetCloudAudioTranscriptionEnabled: (Boolean) -> Unit,
    onStartMicrophoneCapture: () -> Unit,
    onStopMicrophoneCapture: () -> Unit,
    cameraStatus: String,
    cameraFacingLabel: String,
    isCameraActive: Boolean,
    hasLatestCameraFrame: Boolean,
    isCapturingCameraImage: Boolean,
    isAnalyzingCameraImage: Boolean,
    cameraAnalysisStatus: String,
    cameraAnalysisOutput: String,
    onCameraPreviewViewChanged: (PreviewView?) -> Unit,
    onStartCamera: () -> Unit,
    onToggleCameraFacing: () -> Unit,
    onStopCamera: () -> Unit,
    onCaptureAndAnalyzeCameraImage: () -> Unit,
    onCancelCameraAnalysis: () -> Unit,
    onOpenSettings: () -> Unit,
    onRunInferenceSmokeTest: () -> Unit,
    onCancelInference: () -> Unit,
) {
    ScrollPage {
        PageIntro(
            "00 / OBSERVATORY",
            "System overview",
            "Live state from this phone. No simulated uptime or invented activity.",
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricPanel(
                Modifier.weight(1f),
                "NEXUS CORE",
                if (coreConnectionReady) "Connected" else "Offline",
                if (coreConnectionReady) SeaGlass else Copper,
            )
            MetricPanel(
                Modifier.weight(1f),
                "LOCAL MODEL",
                if (localModel.engineReady) "Ready" else "Not ready",
                if (localModel.engineReady) SeaGlass else Muted,
            )
            MetricPanel(
                Modifier.weight(1f),
                "SAFETY GATE",
                if (gate.emergencyStopped) "Stopped" else if (gate.canDispatch) "Test armed" else "Disarmed",
                if (gate.emergencyStopped) Danger else if (gate.canDispatch) Copper else Muted,
            )
        }

        SectionHeading("CONNECTION", "Cloud planning and local inference")
        PanelCard {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("NEXUS Core Worker", color = Paper, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (coreConnectionReady) "HTTPS connection verified by this app."
                        else "No verified Worker connection.",
                        color = Muted,
                        fontSize = 11.sp,
                    )
                }
                StatusPill(if (coreConnectionReady) "ONLINE" else "NOT SET", if (coreConnectionReady) SeaGlass else Copper)
            }
            StateLine("Local inference", if (localModel.engineReady) "Engine initialized" else "Optional · not initialized")
            StateLine("Storage available", modelStatus.take(120))
            OutlinedButton(
                onClick = onOpenSettings,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = SeaGlass),
            ) {
                Text("Connection and model settings")
            }
        }

        SectionHeading("VOICE INPUT", "Foreground microphone · user started")
        PanelCard {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(if (isCapturingAudio) "Listening" else "Microphone idle", color = Paper, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text("Burmese / English · 16 kHz mono PCM16", color = Muted, fontSize = 10.sp)
                }
                StatusPill(if (isCapturingAudio) "MIC ACTIVE" else "MIC OFF", if (isCapturingAudio) SeaGlass else Muted)
            }
            StateLine("Captured frames", audioFramesCaptured.toString())
            StateLine("Signal RMS", String.format(Locale.US, "%.3f", audioSignalLevel.coerceIn(0f, 1f)))
            StateLine("Dropped chunks", audioChunksDropped.toString())
            Text(audioCaptureStatus, color = Muted, fontSize = 10.sp, lineHeight = 15.sp)

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = offlineAudioTranscriptionEnabled,
                    onCheckedChange = onSetOfflineAudioTranscriptionEnabled,
                    enabled = naraSarInstalled && !isCapturingAudio && !isDownloadingNaraSar && !cloudAudioTranscriptionEnabled,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Offline Nara SAR", color = Paper, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Text(
                        when {
                            offlineAudioTranscriptionEnabled -> "On · recognition stays on this phone"
                            naraSarInstalled -> "Installed · available for local transcription"
                            else -> "Not installed · about 450 MB download"
                        },
                        color = if (offlineAudioTranscriptionEnabled) SeaGlass else Muted,
                        fontSize = 10.sp,
                    )
                }
            }
            OutlinedButton(
                onClick = onDownloadNaraSar,
                modifier = Modifier.fillMaxWidth(),
                enabled = !naraSarInstalled && !isDownloadingNaraSar && !isCapturingAudio,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = SeaGlass),
            ) {
                Text(if (isDownloadingNaraSar) "Downloading Nara SAR…" else if (naraSarInstalled) "Nara SAR installed" else "Download offline speech model")
            }
            if (naraSarDownloadProgress.isNotBlank()) Text(naraSarDownloadProgress, color = Blue, fontSize = 10.sp)
            if (!naraSarInstalled || isDownloadingNaraSar) Text(naraSarDownloadStatus, color = Muted, fontSize = 10.sp, lineHeight = 14.sp)

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = cloudAudioTranscriptionEnabled,
                    onCheckedChange = onSetCloudAudioTranscriptionEnabled,
                    enabled = !isCapturingAudio && !isCheckingAudioTranscription && !offlineAudioTranscriptionEnabled,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Allow cloud transcription", color = Paper, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Text(
                        if (cloudAudioTranscriptionEnabled) "Opted in · up to 10 seconds per request"
                        else "Off · audio does not leave this phone",
                        color = if (cloudAudioTranscriptionEnabled) Copper else Muted,
                        fontSize = 10.sp,
                    )
                }
            }
            if (isCheckingAudioTranscription) Text("Checking Worker policy…", color = Blue, fontSize = 10.sp)
            Text(audioTranscriptionStatus, color = Muted, fontSize = 10.sp, lineHeight = 14.sp)
            if (audioTranscriptOutput.isNotBlank()) {
                SectionHeading("LATEST TRANSCRIPT", "Added to the editable chat draft; not auto-sent")
                Surface(Modifier.fillMaxWidth(), color = Ink, shape = RoundedCornerShape(12.dp)) {
                    Text(audioTranscriptOutput, Modifier.padding(12.dp), color = Paper, fontSize = 12.sp, lineHeight = 18.sp)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onStartMicrophoneCapture,
                    modifier = Modifier.weight(1f),
                    enabled = !isCapturingAudio,
                    colors = ButtonDefaults.buttonColors(containerColor = SeaGlass, contentColor = Ink),
                ) { Text("Start", fontSize = 12.sp) }
                OutlinedButton(
                    onClick = onStopMicrophoneCapture,
                    modifier = Modifier.weight(1f),
                    enabled = isCapturingAudio,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger),
                ) { Text("Stop", fontSize = 12.sp) }
            }
        }

        SectionHeading("VISUAL INPUT", "CameraX latest-frame analysis · local model only")
        PanelCard {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Camera", color = Paper, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text("One sampled frame at a time · memory only", color = Muted, fontSize = 10.sp)
                }
                StatusPill(if (isCameraActive) "$cameraFacingLabel ACTIVE" else "OFF", if (isCameraActive) SeaGlass else Muted)
            }
            Text(
                "The camera opens only after your action and keeps at most one sampled frame in memory. Nothing is sent to the model until you tap Analyze latest frame. No recording or cloud request is made.",
                color = Muted,
                fontSize = 10.sp,
                lineHeight = 15.sp,
            )
            if (isCameraActive) CameraPreviewSurface(onCameraPreviewViewChanged)
            Text(cameraStatus, color = Muted, fontSize = 10.sp, lineHeight = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onStartCamera,
                    modifier = Modifier.weight(1f),
                    enabled = !isCameraActive && !isCapturingCameraImage,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SeaGlass),
                ) { Text("Open camera", fontSize = 11.sp) }
                OutlinedButton(
                    onClick = onStopCamera,
                    modifier = Modifier.weight(1f),
                    enabled = isCameraActive,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger),
                ) { Text("Close camera", fontSize = 11.sp) }
            }
            if (isCameraActive) {
                OutlinedButton(
                    onClick = onToggleCameraFacing,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isCapturingCameraImage && !isAnalyzingCameraImage,
                ) { Text("Switch to " + (if (cameraFacingLabel == "FRONT") "back" else "front") + " camera") }
            }
            if (cameraAnalysisOutput.isNotBlank()) {
                Surface(Modifier.fillMaxWidth(), color = Ink, shape = RoundedCornerShape(12.dp)) {
                    Text(cameraAnalysisOutput, Modifier.padding(12.dp), color = Paper, fontSize = 12.sp, lineHeight = 18.sp)
                }
            }
            Text(
                cameraAnalysisStatus,
                color = if (isAnalyzingCameraImage) Blue else Muted,
                fontSize = 10.sp,
                lineHeight = 14.sp,
            )
            Button(
                onClick = onCaptureAndAnalyzeCameraImage,
                modifier = Modifier.fillMaxWidth(),
                enabled = isCameraActive && hasLatestCameraFrame && localModel.engineReady && !isCapturingCameraImage && !isAnalyzingCameraImage,
                colors = ButtonDefaults.buttonColors(containerColor = SeaGlass, contentColor = Ink),
            ) {
                Text(
                    when {
                        isCapturingCameraImage -> "Encoding frame…"
                        isAnalyzingCameraImage -> "Analyzing locally…"
                        !hasLatestCameraFrame -> "Waiting for fresh frame…"
                        else -> "Analyze latest frame"
                    },
                    fontSize = 12.sp,
                )
            }
            if (isCapturingCameraImage || isAnalyzingCameraImage) {
                OutlinedButton(
                    onClick = onCancelCameraAnalysis,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger),
                ) { Text("Cancel analysis", fontSize = 11.sp) }
            }
            if (!localModel.engineReady) {
                Text("Initialize a compatible model in Settings to enable image analysis.", color = Copper, fontSize = 10.sp)
            }
        }

        SectionHeading("LOCAL INTELLIGENCE", "A model is not ready until initialization succeeds")
        PanelCard {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(localModel.displayName ?: "No local model", color = Paper, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(if (localModel.engineReady) "Engine initialized" else "Optional offline engine not initialized", color = Muted, fontSize = 10.sp)
                }
                StatusPill(
                    if (localModel.engineReady) "READY" else if (localModel.integrityVerified) "VERIFIED" else "EMPTY",
                    if (localModel.engineReady) SeaGlass else Copper,
                )
            }
            Text(modelStatus, color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
            if (inferenceOutput.isNotBlank()) {
                Surface(Modifier.fillMaxWidth(), color = Ink, shape = RoundedCornerShape(12.dp)) {
                    Text(inferenceOutput, Modifier.padding(12.dp), color = Paper, fontSize = 12.sp, lineHeight = 18.sp)
                }
            }
            Text(inferenceStatus, color = Muted, fontSize = 10.sp, lineHeight = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onRunInferenceSmokeTest,
                    modifier = Modifier.weight(1f),
                    enabled = localModel.canStartLiveSession && !isInitializingModel && !isRunningInference,
                    colors = ButtonDefaults.buttonColors(containerColor = SeaGlass, contentColor = Ink),
                ) { Text(if (isRunningInference) "Generating…" else "Test model", fontSize = 11.sp) }
                OutlinedButton(
                    onClick = onCancelInference,
                    modifier = Modifier.weight(1f),
                    enabled = isRunningInference,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger),
                ) { Text("Stop test", fontSize = 11.sp) }
            }
            OutlinedButton(
                onClick = onOpenSettings,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Paper),
            ) { Text("Manage local model", fontSize = 11.sp) }
        }

        SectionHeading("CAPABILITY NOTES", "Current scope · not roadmap promises")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CapabilityRow("TEXT", if (localModel.engineReady) "Local engine initialized; generation still needs a real prompt test." else "Local model not initialized.", if (localModel.engineReady) SeaGlass else Muted)
            DividerLine()
            CapabilityRow("AUDIO", if (naraSarInstalled) "Nara SAR assets installed; this is bounded chunk transcription, not streaming ASR." else "Offline speech model not installed.", if (naraSarInstalled) SeaGlass else Copper)
            DividerLine()
            CapabilityRow("IMAGE", "User-started CameraX still → local model. Not continuous vision.", Blue)
            DividerLine()
            CapabilityRow(
                "VIDEO",
                "User-approved MediaProjection capture and explicit one-frame local analysis are implemented. Continuous video and temporal audiovisual reasoning are not.",
                Muted,
            )
        }
    }
}

@Composable
private fun TasksPage(
    gate: ExecutionGateSnapshot,
    coreConnectionReady: Boolean,
    planObjective: String,
    planStatus: String,
    planOutput: String,
    isSubmittingPlan: Boolean,
    agentTaskGraphs: List<AgentTaskGraph>,
    agentTaskStorageStatus: String,
    pendingTaskApproval: AgentTaskApprovalView?,
    isExecutingTask: Boolean,
    taskExecutionStatus: String,
    taskExecutionReceipts: List<AgentTaskExecutionReceipt>,
    onCreateLocalTask: (String, String, String, String, String) -> Unit,
    onAcceptLocalTask: (String, Long) -> Unit,
    onRequestTaskApproval: (String, String, Long) -> Unit,
    onApproveTaskStep: (String, String, Long) -> Unit,
    onDenyTaskStep: (String, String, Long) -> Unit,
    onPauseLocalTask: (String, Long) -> Unit,
    onResumeLocalTask: (String, Long) -> Unit,
    onCancelLocalTask: (String, Long) -> Unit,
    onPlanObjectiveChange: (String) -> Unit,
    onCreatePlan: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenApprovals: () -> Unit,
) {
    ScrollPage {
        PageIntro(
            "02 / PLANNER",
            "Task proposals",
            "NEXUS Core plans remain proposals. Local Android tasks are separate and require explicit acceptance and one-step approval.",
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("NEXUS CORE", color = Muted, fontSize = 10.sp, letterSpacing = 1.1.sp)
            StatusPill(
                if (coreConnectionReady) "CONNECTED" else "NOT CONNECTED",
                if (coreConnectionReady) SeaGlass else Copper,
            )
        }
        PanelCard {
            Text("NEW PROPOSAL", color = Copper, fontSize = 9.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "What should NEXUS work on?",
                color = Paper,
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
            )
            OutlinedTextField(
                value = planObjective,
                onValueChange = onPlanObjectiveChange,
                modifier = Modifier.fillMaxWidth(),
                enabled = !isSubmittingPlan,
                minLines = 3,
                maxLines = 7,
                placeholder = { Text("Research, engineering, science…", color = Muted) },
                supportingText = { Text(planObjective.trim().length.toString() + " / 4,000", color = Muted) },
            )
            Text(
                "The objective is sent to your configured HTTPS Worker. Do not include credentials or private tokens.",
                color = Muted,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
            Button(
                onClick = onCreatePlan,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                enabled = coreConnectionReady && !isSubmittingPlan && planObjective.trim().length in 8..4_000,
                colors = ButtonDefaults.buttonColors(containerColor = SeaGlass, contentColor = Ink),
                shape = RoundedCornerShape(13.dp),
            ) {
                Text(if (isSubmittingPlan) "Preparing proposal…" else "Create task proposal", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            if (!coreConnectionReady) {
                OutlinedButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SeaGlass),
                ) { Text("Configure NEXUS Core", fontSize = 11.sp) }
            }
            Text(planStatus, color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
            if (planOutput.isNotBlank()) {
                DividerLine()
                SectionHeading("WORKER RESPONSE", "Returned content · proposal only")
                Surface(Modifier.fillMaxWidth(), color = Ink, shape = RoundedCornerShape(12.dp)) {
                    Text(planOutput, Modifier.padding(13.dp), color = Paper, fontSize = 12.sp, lineHeight = 19.sp)
                }
            }
        }
        var localObjective by rememberSaveable { mutableStateOf("Check the local Skydive runtime status") }
        var localSuccessCriteria by rememberSaveable { mutableStateOf("A current runtime status snapshot is returned to the user") }
        var selectedLocalTool by rememberSaveable { mutableStateOf("get_skydive_status") }
        var localPackageName by rememberSaveable { mutableStateOf("com.android.settings") }
        var localReason by rememberSaveable { mutableStateOf("Open Android Settings at the user's request") }

        PanelCard {
            Text("NEW LOCAL TASK", color = Copper, fontSize = 9.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.SemiBold)
            Text("Create an explicit on-device task", color = Paper, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "This is separate from NEXUS Core cloud plans. A Core response is never imported as an executable phone task. Only these two registered tools are available in this M1.4 slice.",
                color = Muted, fontSize = 11.sp, lineHeight = 16.sp,
            )
            OutlinedTextField(
                value = localObjective,
                onValueChange = { localObjective = it.take(500) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Task objective") },
                minLines = 2,
                maxLines = 4,
            )
            OutlinedTextField(
                value = localSuccessCriteria,
                onValueChange = { localSuccessCriteria = it.take(300) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Success criteria") },
                minLines = 2,
                maxLines = 3,
            )
            Text("REGISTERED TOOL", color = Copper, fontSize = 9.sp, letterSpacing = 1.1.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(
                    selected = selectedLocalTool == "get_skydive_status",
                    onClick = { selectedLocalTool = "get_skydive_status" },
                    enabled = !isExecutingTask,
                )
                Text("Read Skydive status", color = Paper, fontSize = 11.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(
                    selected = selectedLocalTool == "open_installed_app",
                    onClick = { selectedLocalTool = "open_installed_app" },
                    enabled = !isExecutingTask,
                )
                Text("Open one installed app", color = Paper, fontSize = 11.sp)
            }
            if (selectedLocalTool == "open_installed_app") {
                OutlinedTextField(
                    value = localPackageName,
                    onValueChange = { localPackageName = it.take(180) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Exact installed package name") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = localReason,
                    onValueChange = { localReason = it.take(180) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Why this app should open") },
                    minLines = 2,
                    maxLines = 3,
                )
                Text(
                    "The package is resolved again immediately before dispatch. A launch request is not proof that the app opened successfully.",
                    color = Muted, fontSize = 10.sp, lineHeight = 15.sp,
                )
            }
            Button(
                onClick = {
                    onCreateLocalTask(
                        localObjective.trim(),
                        localSuccessCriteria.trim(),
                        selectedLocalTool,
                        localPackageName.trim(),
                        localReason.trim(),
                    )
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                enabled = !isExecutingTask &&
                    localObjective.trim().length in 8..500 &&
                    localSuccessCriteria.trim().length in 8..300 &&
                    (selectedLocalTool != "open_installed_app" ||
                        (localPackageName.trim().contains('.') && localReason.trim().length in 4..180)),
                colors = ButtonDefaults.buttonColors(containerColor = SeaGlass, contentColor = Ink),
                shape = RoundedCornerShape(13.dp),
            ) {
                Text("Create local task proposal", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        if (pendingTaskApproval != null) {
            PanelCard {
                Text("NATIVE TASK APPROVAL PENDING", color = Copper, fontSize = 9.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.SemiBold)
                Text("A task is waiting for your one-time decision.", color = Paper, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "Review the exact operation, target, arguments and expiry on the Approvals screen. No action is dispatched until you approve it there.",
                    color = Muted, fontSize = 11.sp, lineHeight = 16.sp,
                )
                OutlinedButton(
                    onClick = onOpenApprovals,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SeaGlass),
                ) { Text("Review pending approval", fontSize = 12.sp) }
            }
        }

        PanelCard {
            Text("LOCAL EXECUTION STATUS", color = Copper, fontSize = 9.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.SemiBold)
            Text(taskExecutionStatus, color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
            Text("Android device-action gate: ${if (gate.canDispatch) "ARMED" else "DISARMED"}", color = if (gate.canDispatch) SeaGlass else Copper, fontSize = 10.sp)
            Text("No automatic retries. A dispatched or timed-out action may require manual inspection; NEXUS will not replay it.", color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
        }

        if (taskExecutionReceipts.isNotEmpty()) {
            PanelCard {
                Text("DURABLE PLATFORM RECEIPTS", color = Copper, fontSize = 9.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.SemiBold)
                Text("These are Android adapter results, not independent verification of the resulting app state.", color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
                taskExecutionReceipts.takeLast(8).asReversed().forEach { receipt ->
                    DividerLine()
                    Text("${receipt.toolName} · ${receipt.state.name}", color = Paper, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text("Task ${receipt.taskId} / step ${receipt.stepId} · target ${receipt.targetIdentity}", color = Muted, fontSize = 10.sp)
                    Text(receipt.platformResult ?: "Dispatch was started; no final platform result was recorded.", color = Paper, fontSize = 10.sp, lineHeight = 15.sp)
                }
            }
        }

        PanelCard {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("LOCAL TASK RECORDS", color = Copper, fontSize = 9.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.SemiBold)
                StatusPill(if (agentTaskGraphs.isEmpty()) "EMPTY" else "${agentTaskGraphs.size} STORED", if (agentTaskGraphs.isEmpty()) Muted else SeaGlass)
            }
            Text(agentTaskStorageStatus, color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
            if (agentTaskGraphs.isEmpty()) {
                Text(
                    "No local task snapshots yet. Create a local task above, then explicitly accept it before requesting a one-shot step approval. Cloud worker proposals remain separate.",
                    color = Muted,
                    fontSize = 11.sp,
                    lineHeight = 17.sp,
                )
            } else {
                agentTaskGraphs.forEach { task ->
                    DividerLine()
                    val statusColor = when (task.status) {
                        AgentTaskStatus.COMPLETED -> SeaGlass
                        AgentTaskStatus.FAILED,
                        AgentTaskStatus.CANCELLED,
                        AgentTaskStatus.OUTCOME_UNKNOWN -> Danger
                        AgentTaskStatus.PAUSED,
                        AgentTaskStatus.INTERRUPTED,
                        AgentTaskStatus.AWAITING_APPROVAL -> Copper
                        else -> Blue
                    }
                    Text(task.objective, color = Paper, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${task.steps.size} steps · ${task.toolCallsUsed}/${task.budget.maxToolCalls} tool calls · revision ${task.checkpointRevision}",
                            color = Muted,
                            fontSize = 10.sp,
                        )
                        StatusPill(task.status.name.replace('_', ' '), statusColor)
                    }
                    Text(task.successCriteria, color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
                    task.steps.forEach { step ->
                        Text(
                            "${step.description} · ${step.toolName} · ${step.targetIdentity} · ${step.risk.name} · ${step.status.name}",
                            color = Muted, fontSize = 10.sp, lineHeight = 15.sp,
                        )
                    }
                    task.knownLimitations.firstOrNull()?.let { limitation ->
                        Text("Limit: $limitation", color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
                    }
                    when (task.status) {
                        AgentTaskStatus.PROPOSED -> OutlinedButton(
                            onClick = { onAcceptLocalTask(task.id, task.checkpointRevision) },
                            enabled = !isExecutingTask,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Accept this local task", fontSize = 11.sp) }
                        AgentTaskStatus.PLANNED, AgentTaskStatus.RUNNING -> {
                            val ready = AgentTaskGraphPolicy.nextStepReadyForApproval(task, System.currentTimeMillis())
                            if (ready != null) {
                                Button(
                                    onClick = { onRequestTaskApproval(task.id, ready.id, task.checkpointRevision) },
                                    enabled = !isExecutingTask && pendingTaskApproval == null,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(containerColor = SeaGlass, contentColor = Ink),
                                ) { Text("Request approval for: ${ready.description}", fontSize = 11.sp) }
                            }
                            val actionUnresolved = task.steps.any {
                                it.status in setOf(
                                    AgentTaskStepStatus.DISPATCHED,
                                    AgentTaskStepStatus.ACCEPTED_UNVERIFIED,
                                    AgentTaskStepStatus.OBSERVATION_PENDING,
                                    AgentTaskStepStatus.OBSERVED,
                                    AgentTaskStepStatus.VERIFYING,
                                    AgentTaskStepStatus.INTERRUPTED,
                                )
                            }
                            if (actionUnresolved) {
                                OutlinedButton(
                                    onClick = { onCancelLocalTask(task.id, task.checkpointRevision) },
                                    enabled = !isExecutingTask,
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text("Stop and mark outcome unknown", fontSize = 11.sp) }
                            } else {
                                OutlinedButton(
                                    onClick = { onPauseLocalTask(task.id, task.checkpointRevision) },
                                    enabled = !isExecutingTask,
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text("Pause task", fontSize = 11.sp) }
                                if (task.status == AgentTaskStatus.PLANNED) {
                                    OutlinedButton(
                                        onClick = { onCancelLocalTask(task.id, task.checkpointRevision) },
                                        enabled = !isExecutingTask,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) { Text("Cancel task", fontSize = 11.sp) }
                                }
                            }
                        }
                        AgentTaskStatus.PAUSED -> {
                            OutlinedButton(
                                onClick = { onResumeLocalTask(task.id, task.checkpointRevision) },
                                enabled = !isExecutingTask,
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("Resume task", fontSize = 11.sp) }
                            OutlinedButton(
                                onClick = { onCancelLocalTask(task.id, task.checkpointRevision) },
                                enabled = !isExecutingTask,
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("Cancel paused task", fontSize = 11.sp) }
                        }
                        AgentTaskStatus.AWAITING_APPROVAL -> OutlinedButton(
                            onClick = { onCancelLocalTask(task.id, task.checkpointRevision) },
                            enabled = !isExecutingTask,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Cancel pending approval", fontSize = 11.sp) }
                        AgentTaskStatus.OUTCOME_UNKNOWN -> Text(
                            "Outcome unknown. Inspect the device manually; this task will not be retried automatically.",
                            color = Danger, fontSize = 10.sp, lineHeight = 15.sp,
                        )
                        else -> Unit
                    }
                }
            }
        }
        PanelCard {
            Text("M1.4 SAFE EXECUTION BOUNDARY", color = Copper, fontSize = 9.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.SemiBold)
            Text("One explicit approval. One bounded dispatch.", color = Paper, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "Only get_skydive_status and open_installed_app are registered. Android persists the dispatch boundary before the tool adapter runs. A launch request remains ACCEPTED_UNVERIFIED; no completion is claimed until a later independent verification milestone.",
                color = Muted, fontSize = 11.sp, lineHeight = 17.sp,
            )
        }
    }
}

@Composable
private fun ApprovalsPage(
    gate: ExecutionGateSnapshot,
    screenObservationStatus: String,
    screenObservationText: String,
    pendingAgentTool: AgentToolProposal?,
    pendingTaskApproval: AgentTaskApprovalView?,
    isExecutingTask: Boolean,
    isResolvingAgentTool: Boolean,
    agentToolStatus: String,
    onOpenAccessibilitySettings: () -> Unit,
    onArmGate: () -> Unit,
    onEmergencyStop: () -> Unit,
    onRequestScreenObservation: () -> Unit,
    onClearScreenObservation: () -> Unit,
    onUseScreenObservation: () -> Unit,
    onApproveAgentTool: () -> Unit,
    onDenyAgentTool: () -> Unit,
    onApproveTaskStep: (String, String, Long) -> Unit,
    onDenyTaskStep: (String, String, Long) -> Unit,
) {
    var approvalElapsedNow by remember { mutableStateOf(0L) }
    val approvalExpiry = pendingTaskApproval?.expiresAtElapsedRealtimeMs
    LaunchedEffect(approvalExpiry) {
        if (approvalExpiry == null) return@LaunchedEffect
        while (true) {
            val now = SystemClock.elapsedRealtime()
            approvalElapsedNow = now
            if (now >= approvalExpiry) break
            kotlinx.coroutines.delay(250L)
        }
    }
    ScrollPage {
        PageIntro(
            "03 / SAFETY",
            "Control stays yours",
            "The gate is fail-closed. Only individually approved app launches are dispatched; taps, typing, swipes and scrolling remain disabled.",
        )
        PanelCard {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("SESSION CONTROL", color = Copper, fontSize = 9.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        when {
                            gate.emergencyStopped -> "Emergency stop is active"
                            gate.canDispatch -> "Test gate is armed"
                            else -> "Session is disarmed"
                        },
                        color = Paper,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                StatusPill(
                    if (gate.emergencyStopped) "STOPPED" else if (gate.canDispatch) "TEST ONLY" else "SAFE",
                    if (gate.emergencyStopped) Danger else if (gate.canDispatch) Copper else SeaGlass,
                )
            }
            Text(
                "Emergency stop is always available. Arming enables only the allowlisted app-launch request; every launch still requires a separate approval.",
                color = Muted,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
            OutlinedButton(
                onClick = onEmergencyStop,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger),
                border = androidx.compose.foundation.BorderStroke(1.dp, Danger.copy(alpha = 0.6f)),
            ) {
                Text("Emergency stop", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            Button(
                onClick = onArmGate,
                modifier = Modifier.fillMaxWidth(),
                enabled = gate.canArm,
                colors = ButtonDefaults.buttonColors(containerColor = PanelRaised, contentColor = Paper),
            ) { Text("Arm device-action session", fontSize = 12.sp) }
        }
        SectionHeading("DEVICE ACCESS", "Android system permission state")
        PanelCard {
            StateLine("Accessibility enabled", if (gate.accessibilityEnabled) "Yes" else "No")
            StateLine("Service connection", if (gate.serviceConnected) "Connected" else "Disconnected")
            Button(
                onClick = onOpenAccessibilitySettings,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = SeaGlass, contentColor = Ink),
            ) { Text("Open Android access settings", fontSize = 12.sp) }
            Text(
                "Screen text is read only after a one-shot request. Password and editable-field values are omitted. No gestures or device actions are available.",
                color = Muted,
                fontSize = 10.sp,
                lineHeight = 15.sp,
            )
        }
        SectionHeading("SCREEN OBSERVATION", "One external app · one capture · memory only")
        PanelCard {
            Text(screenObservationStatus, color = Paper, fontSize = 12.sp, lineHeight = 18.sp)
            Button(
                onClick = onRequestScreenObservation,
                enabled = gate.serviceConnected && gate.accessibilityEnabled,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = SeaGlass, contentColor = Ink),
            ) { Text("Inspect next app once", fontSize = 12.sp) }
            Text(
                "After pressing, switch to the app you want inspected. NEXUS ignores its own app, the launcher and System UI, then reads one bounded visible-text snapshot. The request expires after 60 seconds.",
                color = Muted,
                fontSize = 10.sp,
                lineHeight = 15.sp,
            )
            if (screenObservationText.isNotBlank()) {
                Text(
                    screenObservationText,
                    color = Paper,
                    fontSize = 10.sp,
                    lineHeight = 15.sp,
                    maxLines = 24,
                    overflow = TextOverflow.Ellipsis,
                )
                OutlinedButton(
                    onClick = onUseScreenObservation,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SeaGlass),
                ) { Text("Prepare local chat analysis", fontSize = 12.sp) }
            }
            OutlinedButton(
                onClick = onClearScreenObservation,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger),
            ) { Text("Cancel / clear observation", fontSize = 11.sp) }
        }
        SectionHeading("NATIVE TASK APPROVAL", "M1.4 · task-bound · one-time authorization")
        PanelCard {
            val approval = pendingTaskApproval
            if (approval == null) {
                Text("No pending native task approval", color = Paper, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "Create and accept a local task in Tasks. Any step requiring execution approval will appear here.",
                    color = Muted, fontSize = 11.sp, lineHeight = 16.sp,
                )
            } else {
                val secondsRemaining = ((approval.expiresAtElapsedRealtimeMs - approvalElapsedNow).coerceAtLeast(0L) / 1_000L)
                Text("WAITING FOR YOUR DECISION", color = Copper, fontSize = 9.sp, letterSpacing = 1.3.sp, fontWeight = FontWeight.SemiBold)
                Text(approval.objective, color = Paper, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text(approval.stepDescription, color = Paper, fontSize = 13.sp)
                DividerLine()
                Text("Operation: ${approval.toolName}", color = Paper, fontSize = 11.sp)
                Text("Target: ${approval.targetIdentity}", color = Paper, fontSize = 11.sp)
                Text(
                    "Arguments: " + approval.normalizedArguments.toSortedMap().entries.joinToString(" · ") { "${it.key}=${it.value}" },
                    color = Muted, fontSize = 10.sp, lineHeight = 15.sp,
                )
                Text(
                    "Risk: ${approval.risk.name}",
                    color = if (approval.risk == AgentTaskRisk.READ_ONLY) SeaGlass else Copper,
                    fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                )
                Text(
                    if (approval.risk == AgentTaskRisk.DEVICE_CONTROL)
                        "Consequence: Android will receive a launch request for this exact package. The resulting app state remains unverified."
                    else
                        "Consequence: Skydive will read its current local runtime status. This is not independent verification.",
                    color = Muted, fontSize = 11.sp, lineHeight = 16.sp,
                )
                Text(
                    "Revision ${approval.checkpointRevision} · expires in approximately ${secondsRemaining}s",
                    color = if (secondsRemaining > 0) Muted else Danger,
                    fontSize = 10.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { onApproveTaskStep(approval.taskId, approval.stepId, approval.checkpointRevision) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        enabled = !isExecutingTask && secondsRemaining > 0,
                        colors = ButtonDefaults.buttonColors(containerColor = SeaGlass, contentColor = Ink),
                    ) { Text(if (isExecutingTask) "Processing…" else "Approve once", fontSize = 11.sp) }
                    OutlinedButton(
                        onClick = { onDenyTaskStep(approval.taskId, approval.stepId, approval.checkpointRevision) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        enabled = !isExecutingTask,
                    ) { Text("Deny", fontSize = 11.sp) }
                }
                Text(
                    "The approval is bound to this task, step, target and argument set. It expires shortly and cannot be reused.",
                    color = Muted, fontSize = 10.sp, lineHeight = 15.sp,
                )
            }
        }
        SectionHeading("LOCAL AI TOOL APPROVAL", "One request at a time · no automatic execution")
        PanelCard {
            if (isResolvingAgentTool) {
                Text("SAVING DECISION / PROCESSING ONE REQUEST", color = Copper, fontSize = 9.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.SemiBold)
                Text("Your action is being recorded", color = Paper, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(agentToolStatus, color = Muted, fontSize = 11.sp, lineHeight = 17.sp)
            } else if (pendingAgentTool != null) {
                Text("WAITING FOR YOUR DECISION", color = Copper, fontSize = 9.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.SemiBold)
                Text(pendingAgentTool.title, color = Paper, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text(pendingAgentTool.summary, color = Muted, fontSize = 11.sp, lineHeight = 17.sp)
                if (pendingAgentTool.requiresArmedSession) {
                    Text(
                        "This action also requires the device-action session gate to be armed. Your approval is still required for this exact request.",
                        color = Danger,
                        fontSize = 10.sp,
                        lineHeight = 15.sp,
                    )
                }
                Button(
                    onClick = onApproveAgentTool,
                    enabled = !pendingAgentTool.requiresArmedSession || gate.canDispatch,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = SeaGlass, contentColor = Ink),
                ) { Text("Approve this exact request", fontSize = 12.sp) }
                OutlinedButton(
                    onClick = onDenyAgentTool,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger),
                ) { Text("Reject request", fontSize = 12.sp) }
            } else {
                Text("No pending approvals", color = Paper, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(agentToolStatus, color = Muted, fontSize = 11.sp, lineHeight = 17.sp)
                Text(
                    "LiteRT-LM automatic tool execution is disabled. Unsupported and multi-action tool requests are rejected. Device changes require an individually approved request.",
                    color = Muted,
                    fontSize = 10.sp,
                    lineHeight = 15.sp,
                )
            }
        }
    }
}

@Composable
private fun ActivityPage(
    gate: ExecutionGateSnapshot,
    localModel: LocalModelUiState,
    inferenceStatus: String,
    journalEntries: List<AgentActionJournalEntry>,
    taskExecutionReceipts: List<AgentTaskExecutionReceipt>,
) {
    ScrollPage {
        PageIntro(
            "04 / RECORD",
            "Activity",
            "A bounded, local-only record of approvals and action outcomes. Prompts and screen content are never stored.",
        )
        PanelCard {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("EVENT JOURNAL", color = Copper, fontSize = 9.sp, letterSpacing = 1.3.sp, fontWeight = FontWeight.SemiBold)
                StatusPill("OFFLINE", Copper)
            }
            if (journalEntries.isEmpty()) {
                Text(
                    "Nothing to report yet.",
                    color = Paper,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                )
                Text(
                    "Approved tool requests and action outcomes appear here. Prompts, screen text and media are never stored in this journal.",
                    color = Muted,
                    fontSize = 11.sp,
                    lineHeight = 17.sp,
                )
            } else {
                journalEntries.takeLast(12).asReversed().forEach { entry ->
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            entry.status.label.uppercase(),
                            color = when (entry.status) {
                                AgentActionJournalStatus.OUTCOME_UNKNOWN,
                                AgentActionJournalStatus.FAILED -> Danger
                                AgentActionJournalStatus.DENIED,
                                AgentActionJournalStatus.CANCELLED_AFTER_RESTART -> Copper
                                else -> SeaGlass
                            },
                            fontSize = 9.sp,
                            letterSpacing = 1.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(entry.summary, color = Paper, fontSize = 11.sp, lineHeight = 16.sp)
                        Text(
                            java.text.SimpleDateFormat("MMM d · HH:mm:ss", Locale.US)
                                .format(java.util.Date(entry.timestampEpochMs)),
                            color = Muted,
                            fontSize = 9.sp,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
        SectionHeading("NATIVE TASK EXECUTION", "Durable Android adapter receipts · not independent outcome verification")
        PanelCard {
            if (taskExecutionReceipts.isEmpty()) {
                Text("No native task receipts yet.", color = Paper, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "After an approved M1.4 task is dispatched, its durable adapter receipt will appear here.",
                    color = Muted, fontSize = 11.sp, lineHeight = 16.sp,
                )
            } else {
                taskExecutionReceipts.takeLast(12).asReversed().forEach { receipt ->
                    val receiptColor = when (receipt.state.name) {
                        "FAILED_WITHOUT_SIDE_EFFECT", "OUTCOME_UNKNOWN" -> Danger
                        "DISPATCH_STARTED" -> Copper
                        else -> SeaGlass
                    }
                    Text(receipt.state.name.replace('_', ' '), color = receiptColor, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp)
                    Text("${receipt.toolName} · ${receipt.targetIdentity}", color = Paper, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    Text("Task ${receipt.taskId.take(8)} · step ${receipt.stepId} · revision ${receipt.checkpointRevision}", color = Muted, fontSize = 9.sp)
                    Text(
                        receipt.platformResult ?: "Dispatch started; no final adapter result is recorded.",
                        color = Muted, fontSize = 10.sp, lineHeight = 15.sp, maxLines = 4, overflow = TextOverflow.Ellipsis,
                    )
                    DividerLine()
                }
                Text(
                    "ACCEPTED_UNVERIFIED means Android accepted the launch request; it does not prove the target app reached the requested state.",
                    color = Copper, fontSize = 10.sp, lineHeight = 15.sp,
                )
            }
        }
        SectionHeading("CURRENT STATE", "Live values · not historical events")
        PanelCard {
            StateLine("Local model", if (localModel.engineReady) "Engine initialized" else "Not initialized")
            StateLine("Device service", if (gate.serviceConnected) "Connected" else "Disconnected")
            StateLine("Accessibility", if (gate.accessibilityEnabled) "Enabled" else "Not enabled")
            StateLine("Session gate", when {
                gate.emergencyStopped -> "Emergency stop active"
                gate.canDispatch -> "Armed · test only"
                else -> "Disarmed"
            })
            StateLine("Last inference", inferenceStatus)
        }
    }
}

@Composable
private fun SettingsPage(
    gate: ExecutionGateSnapshot,
    localModel: LocalModelUiState,
    modelStatus: String,
    availableModelStorage: String,
    availableModelMemory: String,
    isInitializingModel: Boolean,
    isRunningInference: Boolean,
    onModelSelected: () -> Unit,
    onCancelModelImport: () -> Unit,
    onInitializeModel: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onArmGate: () -> Unit,
    onEmergencyStop: () -> Unit,
    onOpenGemmaModel: () -> Unit,
    onOpenGemmaTerms: () -> Unit,
    coreEndpoint: String,
    coreTokenInput: String,
    hasSavedCoreCredentials: Boolean,
    coreConnectionStatus: String,
    isTestingCoreConnection: Boolean,
    onCoreEndpointChange: (String) -> Unit,
    onCoreTokenChange: (String) -> Unit,
    onSaveCoreSettings: () -> Unit,
    onTestCoreConnection: () -> Unit,
    onClearCoreSettings: () -> Unit,
    ttsVoiceId: String,
    ttsVoiceInstalled: Boolean,
    autoSpeakReplies: Boolean,
    onAutoSpeakRepliesChange: (Boolean) -> Unit,
    isDownloadingTtsVoice: Boolean,
    ttsDownloadStatus: String,
    ttsDownloadProgress: String,
    onOpenTtsSetup: () -> Unit,
    deviceSelfTestStatus: String,
    deviceSelfTestSummary: String,
    deviceSelfTestReportPreview: String,
    isRunningDeviceSelfTest: Boolean,
    hasDeviceSelfTestReport: Boolean,
    onRunDeviceSelfTest: () -> Unit,
    onShareDeviceSelfTestReport: () -> Unit,
    githubReportTokenInput: String,
    hasSavedGitHubReportToken: Boolean,
    githubReportCredentialStatus: String,
    githubReportUploadStatus: String,
    githubReportUploadUrl: String,
    isSavingGitHubReportToken: Boolean,
    isUploadingGitHubReport: Boolean,
    onGitHubReportTokenChange: (String) -> Unit,
    onSaveGitHubReportToken: () -> Unit,
    onForgetGitHubReportToken: () -> Unit,
    onUploadDeviceSelfTestReport: () -> Unit,
    inferenceStatus: String,
    onRunInferenceSmokeTest: () -> Unit,
    onCancelInference: () -> Unit,
) {
    var selfTestExpanded by rememberSaveable { mutableStateOf(false) }
    var showDeviceSelfTestReportPreview by rememberSaveable { mutableStateOf(false) }
    var githubReportExpanded by rememberSaveable { mutableStateOf(false) }
    var coreExpanded by rememberSaveable { mutableStateOf(false) }
    var modelExpanded by rememberSaveable { mutableStateOf(true) }
    var voiceExpanded by rememberSaveable { mutableStateOf(false) }
    var accessExpanded by rememberSaveable { mutableStateOf(false) }
    var safetyExpanded by rememberSaveable { mutableStateOf(false) }
    var buildExpanded by rememberSaveable { mutableStateOf(false) }

    ScrollPage {
        PageIntro(
            "05 / PREFERENCES",
            "Settings",
            "Local models, private connections, voice and system access.",
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MetricPanel(
                Modifier.weight(1f),
                "LOCAL ENGINE",
                if (localModel.engineReady) "Ready" else "Not ready",
                if (localModel.engineReady) SeaGlass else Copper,
            )
            MetricPanel(
                Modifier.weight(1f),
                "CORE LINK",
                if (hasSavedCoreCredentials) "Configured" else "Not set",
                if (hasSavedCoreCredentials) Blue else Muted,
            )
            MetricPanel(
                Modifier.weight(1f),
                "SAFETY",
                if (gate.emergencyStopped) "Stopped" else "Fail-closed",
                if (gate.emergencyStopped) Danger else SeaGlass,
            )
        }

        SettingGroup(
            title = "DEVICE SELF-TEST",
            summary = deviceSelfTestStatus,
            expanded = selfTestExpanded,
            onToggle = { selfTestExpanded = !selfTestExpanded },
        ) {
            Text(
                "Safe local diagnostics for app identity, private storage, Android Keystore, memory, storage, thermal state and permission readiness. This does not read chats, capture media, contact the network or change permissions.",
                color = Muted,
                fontSize = 10.sp,
                lineHeight = 15.sp,
            )
            StateLine("Result", deviceSelfTestStatus)
            Text(deviceSelfTestSummary, color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
            StateLine("GitHub upload", githubReportUploadStatus)
            if (githubReportUploadUrl.isNotBlank()) {
                Text(githubReportUploadUrl, color = Blue, fontSize = 9.sp, lineHeight = 12.sp)
            }
            Button(
                onClick = onRunDeviceSelfTest,
                modifier = Modifier.fillMaxWidth(),
                enabled = !isRunningDeviceSelfTest,
                colors = ButtonDefaults.buttonColors(containerColor = SeaGlass, contentColor = Ink),
            ) {
                Text(if (isRunningDeviceSelfTest) "Running safe checks…" else "Run safe device self-test", fontSize = 11.sp)
            }
            OutlinedButton(
                onClick = { showDeviceSelfTestReportPreview = true },
                modifier = Modifier.fillMaxWidth(),
                enabled = hasDeviceSelfTestReport && !isRunningDeviceSelfTest,
            ) { Text("Review and share report", fontSize = 11.sp) }
            if (showDeviceSelfTestReportPreview) {
                AlertDialog(
                    onDismissRequest = { showDeviceSelfTestReportPreview = false },
                    title = { Text("Review diagnostic report") },
                    text = {
                        Column(
                            Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                "Review the app/device metadata and check statuses. The report excludes chats, prompts, media, location and unique device IDs. GitHub upload is a separate explicit action.",
                                color = Muted,
                                fontSize = 11.sp,
                            )
                            val parsedPreview = remember(deviceSelfTestReportPreview) {
                                parseDeviceSelfTestReportPreview(deviceSelfTestReportPreview)
                            }
                            if (parsedPreview == null) {
                                Text(
                                    "This diagnostic report could not be validated for display. The original report has not been changed; close this preview and rerun the safe device self-test.",
                                    color = Danger,
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                )
                            } else {
                                DeviceSelfTestReportSummary(parsedPreview)
                            }
                        }
                    },
                    confirmButton = {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (hasSavedGitHubReportToken) {
                                TextButton(
                                    onClick = {
                                        showDeviceSelfTestReportPreview = false
                                        onUploadDeviceSelfTestReport()
                                    },
                                    enabled = !isUploadingGitHubReport && !isSavingGitHubReportToken,
                                ) {
                                    Text(if (isUploadingGitHubReport) "Uploading…" else "Upload to GitHub")
                                }
                            }
                            TextButton(onClick = {
                                showDeviceSelfTestReportPreview = false
                                onShareDeviceSelfTestReport()
                            }) { Text("Share report") }
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showDeviceSelfTestReportPreview = false }) {
                            Text("Cancel")
                        }
                    },
                )
            }
            DividerLine()
            Text(
                "Optional model test. It runs a short text-only prompt on the local model, can use CPU/RAM and battery, and does not use cloud fallback.",
                color = Muted,
                fontSize = 10.sp,
                lineHeight = 15.sp,
            )
            StateLine("Local inference", inferenceStatus)
            OutlinedButton(
                onClick = onRunInferenceSmokeTest,
                modifier = Modifier.fillMaxWidth(),
                enabled = localModel.engineReady && !isRunningInference && !isRunningDeviceSelfTest,
            ) { Text("Run local model inference test", fontSize = 11.sp) }
            OutlinedButton(
                onClick = onCancelInference,
                modifier = Modifier.fillMaxWidth(),
                enabled = isRunningInference,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger),
            ) { Text("Cancel local inference", fontSize = 11.sp) }
        }

        SettingGroup(
            title = "GITHUB REPORT RELAY",
            summary = when {
                isUploadingGitHubReport -> "Uploading reviewed diagnostic"
                hasSavedGitHubReportToken -> "Encrypted token · nexus-device-reports"
                else -> "Optional · not configured"
            },
            expanded = githubReportExpanded,
            onToggle = { githubReportExpanded = !githubReportExpanded },
        ) {
            Text(
                "Optional direct report relay for this repository. This repository is currently PUBLIC, so uploaded reports are publicly readable. Use a fine-grained token restricted to this repository with Contents: read and write. NEXUS stores it encrypted with Android Keystore; the token is never included in reports or logs.",
                color = Muted,
                fontSize = 10.sp,
                lineHeight = 15.sp,
            )
            OutlinedTextField(
                value = githubReportTokenInput,
                onValueChange = onGitHubReportTokenChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(if (hasSavedGitHubReportToken) "Replace GitHub token" else "GitHub fine-grained token") },
                placeholder = { Text(if (hasSavedGitHubReportToken) "A token is already encrypted on this phone" else "github_pat_…") },
                visualTransformation = PasswordVisualTransformation(),
                enabled = !isSavingGitHubReportToken && !isUploadingGitHubReport,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onSaveGitHubReportToken,
                    modifier = Modifier.weight(1f),
                    enabled = githubReportTokenInput.isNotBlank() &&
                        !isSavingGitHubReportToken && !isUploadingGitHubReport,
                ) {
                    Text(if (isSavingGitHubReportToken) "Verifying…" else "Encrypt & verify")
                }
                OutlinedButton(
                    onClick = onForgetGitHubReportToken,
                    modifier = Modifier.weight(1f),
                    enabled = hasSavedGitHubReportToken &&
                        !isSavingGitHubReportToken && !isUploadingGitHubReport,
                ) { Text("Forget token") }
            }
            StateLine("Credential", githubReportCredentialStatus)
            Text(
                "Uploads are never automatic. After reviewing a self-test report, you must tap Upload to GitHub. Files go only to the isolated nexus-device-reports branch under qa/device-self-tests; the default branch is not changed. Do not upload reports if you do not agree to publish the included device model, Android version, memory snapshot and diagnostic statuses.",
                color = Muted,
                fontSize = 10.sp,
                lineHeight = 15.sp,
            )
        }

        SettingGroup(
            title = "NEXUS CORE CONNECTION",
            summary = if (hasSavedCoreCredentials) coreConnectionStatus else "HTTPS Worker · not configured",
            expanded = coreExpanded,
            onToggle = { coreExpanded = !coreExpanded },
        ) {
            OutlinedTextField(
                value = coreEndpoint,
                onValueChange = onCoreEndpointChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Core Worker URL") },
                placeholder = { Text("https://your-worker.workers.dev") },
                enabled = !isTestingCoreConnection,
            )
            OutlinedTextField(
                value = coreTokenInput,
                onValueChange = onCoreTokenChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(if (hasSavedCoreCredentials) "Replace access token (optional)" else "Access token") },
                placeholder = { Text(if (hasSavedCoreCredentials) "Saved token is encrypted on this phone" else "Paste Worker bearer token") },
                visualTransformation = PasswordVisualTransformation(),
                enabled = !isTestingCoreConnection,
            )
            Text(
                "Credentials are encrypted with Android Keystore. Cleartext HTTP and redirects are blocked.",
                color = Muted,
                fontSize = 10.sp,
                lineHeight = 15.sp,
            )
            Text(
                "Free-first reminder: confirm your Cloudflare plan and model eligibility in your account. This app cannot verify billing or guarantee unlimited free usage.",
                color = Copper,
                fontSize = 10.sp,
                lineHeight = 15.sp,
            )
            Button(
                onClick = onSaveCoreSettings,
                modifier = Modifier.fillMaxWidth(),
                enabled = !isTestingCoreConnection && coreEndpoint.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = SeaGlass, contentColor = Ink),
            ) { Text("Save securely", fontSize = 12.sp) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onTestCoreConnection,
                    modifier = Modifier.weight(1f),
                    enabled = hasSavedCoreCredentials && !isTestingCoreConnection,
                ) { Text(if (isTestingCoreConnection) "Testing…" else "Test link", fontSize = 11.sp) }
                OutlinedButton(
                    onClick = onClearCoreSettings,
                    modifier = Modifier.weight(1f),
                    enabled = hasSavedCoreCredentials && !isTestingCoreConnection,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger),
                ) { Text("Forget", fontSize = 11.sp) }
            }
            StateLine("Connection state", coreConnectionStatus)
        }

        SettingGroup(
            title = "LOCAL MODEL",
            summary = localModel.displayName ?: "No .litertlm model imported",
            expanded = modelExpanded,
            onToggle = { modelExpanded = !modelExpanded },
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(localModel.displayName ?: "No model selected", color = Paper, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (localModel.sizeBytes > 0L) formatBytes(localModel.sizeBytes) else "Model weights are separate from the APK",
                        color = Muted,
                        fontSize = 10.sp,
                    )
                }
                StatusPill(
                    if (localModel.engineReady) "READY" else if (localModel.integrityVerified) "VERIFIED" else "EMPTY",
                    if (localModel.engineReady) SeaGlass else Copper,
                )
            }
            StateLine("SHA-256", if (localModel.integrityVerified) "Verified" else "Not verified")
            StateLine("LiteRT-LM engine", if (isInitializingModel) "Initializing…" else if (localModel.engineReady) "Initialized" else "Not initialized")
            StateLine("Available app storage", availableModelStorage)
            StateLine("Available / total RAM", availableModelMemory)
            Text(modelStatus, color = Muted, fontSize = 10.sp, lineHeight = 15.sp)

            if (localModel.isImporting) {
                Text(
                    if (localModel.totalBytes > 0L) "Import progress · " + localModel.progressPercent + "%"
                    else "Import progress · " + formatBytes(localModel.copiedBytes) + " copied · source size unknown",
                    color = SeaGlass,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                OutlinedButton(
                    onClick = onCancelModelImport,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger),
                ) { Text("Cancel import", fontSize = 11.sp) }
            }
            Button(
                onClick = onModelSelected,
                modifier = Modifier.fillMaxWidth(),
                enabled = !localModel.isImporting && !isInitializingModel && !isRunningInference,
                colors = ButtonDefaults.buttonColors(containerColor = SeaGlass, contentColor = Ink),
            ) {
                Text(if (localModel.displayName == null) "Choose model file" else "Replace model file", fontSize = 12.sp)
            }
            OutlinedButton(
                onClick = onInitializeModel,
                modifier = Modifier.fillMaxWidth(),
                enabled = localModel.displayName != null && !localModel.isImporting && !isInitializingModel && !isRunningInference && !localModel.engineReady,
            ) {
                Text(if (isInitializingModel) "Initializing…" else "Verify and initialize", fontSize = 11.sp)
            }
            Text(
                "Import and initialization do not prove that the model can generate on this phone. Measure real inference separately.",
                color = Muted,
                fontSize = 10.sp,
                lineHeight = 15.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpenGemmaModel, modifier = Modifier.weight(1f)) { Text("Model source", fontSize = 11.sp) }
                OutlinedButton(onClick = onOpenGemmaTerms, modifier = Modifier.weight(1f)) { Text("Terms", fontSize = 11.sp) }
            }
        }

        SettingGroup(
            title = "OFFLINE VOICE",
            summary = if (ttsVoiceInstalled) (NaraTtsVoiceCatalog.find(ttsVoiceId)?.label ?: ttsVoiceId) + " · installed" else "Nara TTS · pack not installed",
            expanded = voiceExpanded,
            onToggle = { voiceExpanded = !voiceExpanded },
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(NaraTtsVoiceCatalog.find(ttsVoiceId)?.label ?: ttsVoiceId, color = Paper, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(if (ttsVoiceInstalled) "Synthesis runs locally on this phone." else "Select and download a voice pack once.", color = Muted, fontSize = 10.sp)
                }
                StatusPill(if (ttsVoiceInstalled) "INSTALLED" else "NOT SET", if (ttsVoiceInstalled) SeaGlass else Copper)
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = autoSpeakReplies,
                    onCheckedChange = onAutoSpeakRepliesChange,
                    enabled = ttsVoiceInstalled && !isDownloadingTtsVoice,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Read completed replies aloud", color = Paper, fontSize = 12.sp)
                    Text("Uses the selected offline voice.", color = Muted, fontSize = 10.sp)
                }
            }
            if (ttsDownloadProgress.isNotBlank()) Text(ttsDownloadProgress, color = SeaGlass, fontSize = 10.sp)
            if (isDownloadingTtsVoice || !ttsVoiceInstalled) Text(ttsDownloadStatus, color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
            Button(
                onClick = onOpenTtsSetup,
                modifier = Modifier.fillMaxWidth(),
                enabled = !isDownloadingTtsVoice,
                colors = ButtonDefaults.buttonColors(containerColor = SeaGlass, contentColor = Ink),
            ) {
                Text(if (isDownloadingTtsVoice) "Downloading voice…" else "Choose / manage voice", fontSize = 11.sp)
            }
        }

        SettingGroup(
            title = "DEVICE PERMISSIONS",
            summary = if (gate.accessibilityEnabled) "Accessibility enabled" else "No accessibility access",
            expanded = accessExpanded,
            onToggle = { accessExpanded = !accessExpanded },
        ) {
            StateLine("Accessibility", if (gate.accessibilityEnabled) "Enabled" else "Not enabled")
            StateLine("Service connection", if (gate.serviceConnected) "Connected" else "Disconnected")
            Button(
                onClick = onOpenAccessibilitySettings,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = PanelRaised, contentColor = Paper),
            ) { Text("Open Android access settings", fontSize = 11.sp) }
            Text(
                "The current service reports its connection state only. It does not read screen contents or perform device actions.",
                color = Muted,
                fontSize = 10.sp,
                lineHeight = 15.sp,
            )
        }

        SettingGroup(
            title = "SAFETY CONTROLS",
            summary = when {
                gate.emergencyStopped -> "Emergency stop active"
                gate.canDispatch -> "Test gate armed · no dispatcher"
                else -> "Fail-closed · disarmed"
            },
            expanded = safetyExpanded,
            onToggle = { safetyExpanded = !safetyExpanded },
        ) {
            StateLine("Session gate", when {
                gate.emergencyStopped -> "Emergency stop active"
                gate.canDispatch -> "Armed · test only"
                else -> "Disarmed"
            })
            Button(
                onClick = onArmGate,
                modifier = Modifier.fillMaxWidth(),
                enabled = gate.canArm,
                colors = ButtonDefaults.buttonColors(containerColor = PanelRaised, contentColor = Paper),
            ) { Text("Arm test gate", fontSize = 11.sp) }
            OutlinedButton(
                onClick = onEmergencyStop,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger),
                border = androidx.compose.foundation.BorderStroke(1.dp, Danger.copy(alpha = 0.55f)),
            ) { Text("Emergency stop", fontSize = 12.sp) }
        }

        SettingGroup(
            title = "BUILD INFORMATION",
            summary = "Development channel · ARM64",
            expanded = buildExpanded,
            onToggle = { buildExpanded = !buildExpanded },
        ) {
            StateLine("Application", "NEXUS Skydive")
            StateLine("Version", BuildConfig.VERSION_NAME)
            StateLine("Package", BuildConfig.APPLICATION_ID)
            StateLine("Build type", BuildConfig.BUILD_TYPE)
            StateLine("Source commit", BuildConfig.SOURCE_COMMIT.take(12))
            StateLine("Source branch", BuildConfig.SOURCE_BRANCH)
            StateLine("Inference", "NEXUS Core HTTPS · optional local CPU")
            StateLine("Network", "HTTPS only · Keystore credentials")
            StateLine("Signing", if (BuildConfig.DEBUG) "Debug certificate" else "Release signing")
        }
    }
}

@Composable
private fun MemoryPage(
    records: List<MemoryRecord>,
    status: String,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onSave: (String, String, MemoryKind) -> Unit,
    onUpdate: (String, String, String, MemoryKind) -> Unit,
    onArchive: (String) -> Unit,
    onForget: (String) -> Unit,
    canUndoForget: Boolean,
    onUndoForget: () -> Unit,
) {
    var newTitle by rememberSaveable { mutableStateOf("") }
    var newContent by rememberSaveable { mutableStateOf("") }
    var newKindName by rememberSaveable { mutableStateOf(MemoryKind.CORE.name) }
    var approveNewSave by rememberSaveable { mutableStateOf(false) }
    var editingRecord by remember { mutableStateOf<MemoryRecord?>(null) }
    var editingTitle by remember { mutableStateOf("") }
    var editingContent by remember { mutableStateOf("") }
    var editingKindName by remember { mutableStateOf(MemoryKind.CORE.name) }
    var approveEdit by remember { mutableStateOf(false) }
    var forgettingRecord by remember { mutableStateOf<MemoryRecord?>(null) }

    ScrollPage {
        PageIntro(
            "06",
            "Memory Vault",
            "Private, editable notes stored on this phone. Nothing is saved from a model suggestion unless you explicitly review and approve it.",
        )
        PanelCard {
            SectionHeading("LOCAL MEMORY", "Search and manage only the notes stored in this app's private database.")
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Search saved memories") },
                placeholder = { Text("A preference, project, decision…") },
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(status, Modifier.weight(1f), color = Muted, fontSize = 10.sp, lineHeight = 14.sp)
                TextButton(onClick = onRefresh) { Text("Refresh", color = SeaGlass) }
            }
            if (canUndoForget) {
                OutlinedButton(onClick = onUndoForget, modifier = Modifier.fillMaxWidth()) {
                    Text("Undo most recent forget · 10 min window")
                }
            }
        }
        PanelCard {
            SectionHeading("SAVE A MEMORY", "Use this for stable facts, useful experiences or procedures. AI-generated guesses must be checked before saving.")
            OutlinedTextField(
                value = newTitle,
                onValueChange = { newTitle = it.take(120) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Title") },
                placeholder = { Text("For example: Work preferences") },
            )
            OutlinedTextField(
                value = newContent,
                onValueChange = { newContent = it.take(3_500) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                maxLines = 6,
                label = { Text("Memory") },
                placeholder = { Text("Write the fact or experience to remember…") },
            )
            Text("TYPE", color = Copper, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.1.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                MemoryKind.values().forEach { item ->
                    TextButton(
                        onClick = { newKindName = item.name },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            item.name.lowercase().replaceFirstChar(Char::uppercase),
                            color = if (newKindName == item.name) SeaGlass else Muted,
                            fontSize = 10.sp,
                            fontWeight = if (newKindName == item.name) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = approveNewSave, onCheckedChange = { approveNewSave = it })
                Text(
                    "I reviewed this note and approve storing it on this phone.",
                    color = Paper,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                )
            }
            Button(
                onClick = {
                    onSave(newTitle.trim(), newContent.trim(), MemoryKind.valueOf(newKindName))
                    approveNewSave = false
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = approveNewSave && newTitle.isNotBlank() && newContent.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = SeaGlass, contentColor = Ink),
            ) { Text("Save reviewed memory") }
        }

        SectionHeading("SAVED NOTES", "${records.size} matching active record(s). Unreviewed imported/model notes are visible but are not added to AI context.")
        if (records.isEmpty()) {
            PanelCard {
                EmptyStateMark("✦", Iris)
                Text(
                    "No saved memories match this search. Add a reviewed note above; saving is always a separate user action.",
                    color = Muted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
            }
        }
        records.forEach { record ->
            PanelCard {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(record.title, Modifier.weight(1f), color = Paper, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(6.dp))
                    StatusPill(record.kind.name, SeaGlass)
                }
                Text(record.content, color = Paper, fontSize = 11.sp, lineHeight = 16.sp)
                StateLine("Origin", record.origin.name.replace('_', ' '))
                StateLine("Verification", record.verification.name.replace('_', ' '))
                StateLine("Confidence", record.confidence.name)
                if (record.sources.isNotEmpty()) {
                    Text(
                        "Sources: " + record.sources.joinToString { it.label }.take(360),
                        color = Muted,
                        fontSize = 9.sp,
                        lineHeight = 13.sp,
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            editingRecord = record
                            editingTitle = record.title
                            editingContent = record.content
                            editingKindName = record.kind.name
                            approveEdit = false
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("Edit", fontSize = 10.sp) }
                    OutlinedButton(
                        onClick = { onArchive(record.id) },
                        modifier = Modifier.weight(1f),
                    ) { Text("Archive", fontSize = 10.sp) }
                    OutlinedButton(
                        onClick = { forgettingRecord = record },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger),
                    ) { Text("Forget", fontSize = 10.sp) }
                }
            }
        }
    }

    forgettingRecord?.let { record ->
        AlertDialog(
            onDismissRequest = { forgettingRecord = null },
            title = { Text("Forget this memory?") },
            text = {
                Text(
                    "The database row and its source links will be deleted. A private undo copy is held in memory for up to ten minutes and is lost if the app process ends.\n\n${record.title}",
                    color = Muted,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onForget(record.id)
                    forgettingRecord = null
                }) { Text("Forget", color = Danger) }
            },
            dismissButton = { TextButton(onClick = { forgettingRecord = null }) { Text("Cancel") } },
            containerColor = Panel,
        )
    }

    editingRecord?.let { record ->
        AlertDialog(
            onDismissRequest = { editingRecord = null },
            title = { Text("Edit memory") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editingTitle,
                        onValueChange = { editingTitle = it.take(120) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Title") },
                    )
                    OutlinedTextField(
                        value = editingContent,
                        onValueChange = { editingContent = it.take(3_500) },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3,
                        maxLines = 6,
                        label = { Text("Memory") },
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        MemoryKind.values().forEach { item ->
                            TextButton(
                                onClick = { editingKindName = item.name },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    item.name.lowercase().replaceFirstChar(Char::uppercase),
                                    color = if (editingKindName == item.name) SeaGlass else Muted,
                                    fontSize = 9.sp,
                                )
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = approveEdit, onCheckedChange = { approveEdit = it })
                        Text("I approve this edit.", color = Paper, fontSize = 11.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = approveEdit && editingTitle.isNotBlank() && editingContent.isNotBlank(),
                    onClick = {
                        onUpdate(record.id, editingTitle.trim(), editingContent.trim(), MemoryKind.valueOf(editingKindName))
                        editingRecord = null
                    },
                ) { Text("Save edit", color = SeaGlass) }
            },
            dismissButton = { TextButton(onClick = { editingRecord = null }) { Text("Cancel") } },
            containerColor = Panel,
        )
    }
}

@Composable
private fun ScrollPage(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 17.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp),
        content = content,
    )
}

@Composable
private fun PageIntro(index: String, title: String, description: String) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            index,
            color = Copper,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.5.sp,
        )
        Text(
            title,
            color = Paper,
            fontSize = 27.sp,
            lineHeight = 31.sp,
            fontWeight = FontWeight.Normal,
            fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
        )
        Text(
            description,
            color = Muted,
            fontSize = 12.sp,
            lineHeight = 17.sp,
        )
        Box(
            Modifier.fillMaxWidth()
                .padding(top = 4.dp)
                .height(1.dp)
                .background(Line),
        )
    }
}

@Composable
private fun SettingGroup(
    title: String,
    summary: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Panel,
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Line),
        tonalElevation = 0.dp,
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .heightIn(min = 58.dp)
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 15.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        title,
                        color = Paper,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.4.sp,
                    )
                    Text(
                        summary,
                        color = Muted,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    if (expanded) "−" else "+",
                    color = SeaGlass,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Light,
                )
            }
            if (expanded) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content = content,
                )
            }
        }
    }
}


@Composable
private fun DeviceSelfTestReportSummary(report: DeviceSelfTestReportPreview) {
    val totals = report.checks.groupingBy { it.status }.eachCount()
    val totalsLabel = listOf(
        "${totals["PASS"] ?: 0} PASS",
        "${totals["FAIL"] ?: 0} FAIL",
        "${totals["BLOCKED"] ?: 0} BLOCKED",
        "${totals["NOT_RUN"] ?: 0} NOT RUN",
    ).joinToString(" · ")

    PanelCard {
        SectionHeading("APP & BUILD", "Exact identity of the app that generated this report.")
        StateLine("Version", "${report.versionName} (${report.versionCode})")
        StateLine("Package", report.packageName)
        StateLine("Build", report.buildType.uppercase())
        StateLine("ABI", report.supportedAbis)
        StateLine("Source", report.sourceCommit.take(12))
        StateLine("Branch", report.sourceBranch)
    }

    PanelCard {
        SectionHeading("DEVICE", "Resource snapshot at the time the self-test ran.")
        StateLine("Device", "${report.manufacturer} ${report.model}")
        StateLine("Android API", report.androidApiLevel.toString())
        StateLine(
            "Memory available",
            "${formatDiagnosticGiB(report.availableMemoryBytes)} / ${formatDiagnosticGiB(report.totalMemoryBytes)}",
        )
        StateLine("Free storage", formatDiagnosticGiB(report.availableStorageBytes))
        StateLine("Thermal state", report.thermalStatus.replace('_', ' '))
    }

    PanelCard {
        SectionHeading("CAPABILITIES", "Permission and component readiness. A blocked capability was not exercised.")
        report.capabilities.forEach { (label, value) ->
            StateLine(label, value)
        }
    }

    PanelCard {
        SectionHeading("CHECK RESULTS", totalsLabel)
        report.checks.forEachIndexed { index, check ->
            if (index > 0) DividerLine()
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        check.title,
                        Modifier.weight(1f),
                        color = Paper,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.width(8.dp))
                    val statusColor = when (check.status) {
                        "PASS" -> SeaGlass
                        "FAIL" -> Danger
                        "BLOCKED" -> Copper
                        else -> Muted
                    }
                    StatusPill(check.status.replace('_', ' '), statusColor)
                }
                Text(check.summary, color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
                check.failureCode?.let { code ->
                    StateLine("Failure code", code)
                }
                if (check.durationMs > 0L) {
                    StateLine("Duration", "${check.durationMs} ms")
                }
            }
        }
    }

    if (report.limitations.isNotEmpty()) {
        PanelCard {
            SectionHeading("LIMITATIONS", "What this diagnostic did not prove.")
            report.limitations.forEach { limitation ->
                Text("• $limitation", color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
            }
        }
    }
}

@Composable
private fun PanelCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Panel,
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Line),
        tonalElevation = 0.dp,
    ) {
        Column(
            Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

@Composable
private fun SectionHeading(title: String, detail: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            title,
            color = Copper,
            fontSize = 9.sp,
            letterSpacing = 1.3.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(detail, color = Muted, fontSize = 11.sp, lineHeight = 15.sp)
    }
}

@Composable
private fun MetricPanel(modifier: Modifier, label: String, value: String, accent: Color) {
    Surface(
        modifier = modifier.heightIn(min = 68.dp),
        color = Panel,
        shape = RoundedCornerShape(13.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Line),
        tonalElevation = 0.dp,
    ) {
        Column(
            Modifier.padding(horizontal = 10.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Text(
                label,
                color = Muted,
                fontSize = 8.sp,
                letterSpacing = 0.65.sp,
                maxLines = 1,
            )
            Text(
                value,
                color = accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                lineHeight = 15.sp,
            )
        }
    }
}

@Composable
private fun StatusPill(text: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.10f),
        shape = CircleShape,
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.34f)),
        tonalElevation = 0.dp,
    ) {
        Text(
            text,
            Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            color = color,
            fontSize = 9.sp,
            letterSpacing = 0.45.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun CapabilityRow(label: String, description: String, color: Color) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier.width(42.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(color.copy(alpha = 0.11f))
                .padding(vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, color = color, fontSize = 8.sp, fontWeight = FontWeight.Bold)
        }
        Text(
            description,
            Modifier.weight(1f),
            color = Muted,
            fontSize = 11.sp,
            lineHeight = 16.sp,
        )
    }
}

@Composable
private fun StateLine(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            label,
            Modifier.weight(0.9f),
            color = Muted,
            fontSize = 11.sp,
            lineHeight = 16.sp,
        )
        Text(
            value,
            Modifier.weight(1.1f),
            color = Paper,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 16.sp,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun EmptyStateMark(glyph: String, color: Color) {
    Box(
        Modifier.size(51.dp).clip(RoundedCornerShape(16.dp)).background(color.copy(alpha = 0.10f)),
        contentAlignment = Alignment.Center,
    ) { Text(glyph, color = color, fontSize = 25.sp) }
}

@Composable
private fun DividerLine() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
}

private fun formatBytes(bytes: Long): String =
    String.format(Locale.US, "%.2f GB", bytes.toDouble() / 1_000_000_000.0)
