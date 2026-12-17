package com.bochishido.nexus.skydive.ui

import android.net.Uri
import androidx.camera.view.PreviewView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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

private enum class SkydiveDestination(val title: String, val glyph: String) {
    CHAT("Chat", "◉"),
    DASHBOARD("Overview", "⌂"),
    TASKS("Tasks", "▤"),
    APPROVALS("Approvals", "◇"),
    ACTIVITY("Activity", "≋"),
    SETTINGS("Settings", "⚙");

    companion object {
        val primary = listOf(CHAT, DASHBOARD, TASKS, ACTIVITY, SETTINGS)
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
    cameraStatus: String,
    cameraFacingLabel: String,
    isCameraActive: Boolean,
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
    onPlanObjectiveChange: (String) -> Unit,
    onCreatePlan: () -> Unit,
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
                    containerColor = Color(0xFF0C121B),
                    contentColor = Paper,
                    tonalElevation = 0.dp,
                ) {
                    SkydiveDestination.primary.forEach { item ->
                        val selected = destination == item
                        NavigationBarItem(
                            selected = selected,
                            onClick = { destination = item },
                            icon = { Text(item.glyph, fontSize = 18.sp, fontWeight = FontWeight.Medium) },
                            label = { Text(item.title, fontSize = 10.sp, maxLines = 1, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal) },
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
                when (destination) {
                    SkydiveDestination.CHAT -> ChatPage(
                        messages = chatMessages,
                        draft = chatDraft,
                        status = chatStatus,
                        modelReady = localModel.engineReady,
                        isSending = isSendingChat,
                        onDraftChange = onChatDraftChange,
                        onSend = onSendChat,
                        onCancel = onCancelChat,
                        onOpenSettings = { destination = SkydiveDestination.SETTINGS },
                        isCapturingAudio = isCapturingAudio,
                        onStartMicrophoneCapture = onStartMicrophoneCapture,
                        onStopMicrophoneCapture = onStopMicrophoneCapture,
                        onOpenOverview = { destination = SkydiveDestination.DASHBOARD },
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
                        onRunInferenceSmokeTest, onCancelInference,
                    )
                    SkydiveDestination.TASKS -> TasksPage(
                        coreConnectionReady = coreConnectionReady,
                        planObjective = planObjective,
                        planStatus = planStatus,
                        planOutput = planOutput,
                        isSubmittingPlan = isSubmittingPlan,
                        onPlanObjectiveChange = onPlanObjectiveChange,
                        onCreatePlan = onCreatePlan,
                        onOpenSettings = { destination = SkydiveDestination.SETTINGS },
                    )
                    SkydiveDestination.APPROVALS -> ApprovalsPage(
                        gate, onOpenAccessibilitySettings, onArmGate, onEmergencyStop,
                    )
                    SkydiveDestination.ACTIVITY -> ActivityPage(gate, localModel, inferenceStatus)
                    SkydiveDestination.SETTINGS -> SettingsPage(
                        gate, localModel, modelStatus, availableModelStorage, availableModelMemory,
                        isInitializingModel, isRunningInference,
                        onModelSelected = { modelPickerLauncher.launch(arrayOf("*/*")) },
                        onCancelModelImport, onInitializeModel, onOpenAccessibilitySettings,
                        onArmGate, onEmergencyStop, onOpenGemmaModel, onOpenGemmaTerms,
                        coreEndpoint, coreTokenInput, hasSavedCoreCredentials, coreConnectionStatus,
                        isTestingCoreConnection, onCoreEndpointChange, onCoreTokenChange,
                        onSaveCoreSettings, onTestCoreConnection, onClearCoreSettings,
                    )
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
                    companionName,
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
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onCancel: () -> Unit,
    onOpenSettings: () -> Unit,
    isCapturingAudio: Boolean,
    onStartMicrophoneCapture: () -> Unit,
    onStopMicrophoneCapture: () -> Unit,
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

    Column(
        modifier = Modifier.fillMaxSize()
            .imePadding()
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
                modifier = Modifier.weight(1f).heightIn(min = 42.dp),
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
                Text(if (isCapturingAudio) "Stop listening" else "Listen", fontSize = 10.sp, maxLines = 1)
            }
            OutlinedButton(
                onClick = onOpenCamera,
                modifier = Modifier.weight(1f).heightIn(min = 42.dp),
                contentPadding = PaddingValues(horizontal = 7.dp, vertical = 8.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Paper),
                border = androidx.compose.foundation.BorderStroke(1.dp, Line),
            ) {
                Text("Camera", fontSize = 10.sp, maxLines = 1)
            }
            OutlinedButton(
                onClick = onOpenTtsSetup,
                modifier = Modifier.weight(1f).heightIn(min = 42.dp),
                contentPadding = PaddingValues(horizontal = 7.dp, vertical = 8.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Paper),
                border = androidx.compose.foundation.BorderStroke(1.dp, Line),
            ) {
                Text("Voice", fontSize = 10.sp, maxLines = 1)
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = Panel,
            shape = RoundedCornerShape(18.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, Line),
            tonalElevation = 0.dp,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(7.dp),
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
                        onSend = { if (modelReady && draft.isNotBlank() && !isSending) onSend() },
                    ),
                )
                Button(
                    onClick = if (isSending) onCancel else onSend,
                    enabled = isSending || (modelReady && draft.isNotBlank()),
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
        HeroPanel(
            "NEXUS CORE / ANDROID CLIENT",
            "Cloud reasoning.\nLocal when needed.",
            "Connect to your NEXUS Core Worker for free-tier planning and research. The on-device LiteRT-LM model remains an optional offline lane. No paid fallback is configured.",
            if (coreConnectionReady) "CORE CONNECTED" else "CORE NOT CONNECTED",
            if (coreConnectionReady) Mint else Gold,
        )

        SectionHeading("SYSTEM OVERVIEW", "Live state from this app")
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            MetricPanel(Modifier.weight(1f), "CORE", if (coreConnectionReady) "Connected" else "Offline", if (coreConnectionReady) Mint else Gold)
            MetricPanel(Modifier.weight(1f), "LOCAL MODEL", if (localModel.engineReady) "Ready" else "Optional", if (localModel.engineReady) Mint else Muted)
            MetricPanel(Modifier.weight(1f), "DEVICE GATE", if (gate.canDispatch) "Armed" else "Disarmed", if (gate.canDispatch) Gold else Muted)
        }

        SectionHeading("LIVE AUDIO INPUT", "Foreground microphone · explicit Android permission")
        PanelCard {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Microphone capture", color = Paper, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text("Offline capture · Nara SAR or explicit cloud mode", color = Muted, fontSize = 11.sp)
                }
                StatusPill(
                    if (isCapturingAudio) "MIC ACTIVE" else "MIC OFF",
                    if (isCapturingAudio) Mint else Muted,
                )
            }
            Text(
                "Microphone capture requires your Start action and Android permission. Nara SAR is an optional one-time download for offline Burmese/English recognition. Completed 1–10 second chunks are decoded on-device and added to the editable chat draft for review; they are never auto-sent. Cloud transcription is a separate opt-in route.",
                color = Muted, fontSize = 11.sp, lineHeight = 17.sp,
            )
            StateLine("Format", "16 kHz · mono · PCM16")
            StateLine("Frames received", audioFramesCaptured.toString())
            StateLine("Signal RMS", String.format(Locale.US, "%.3f", audioSignalLevel.coerceIn(0f, 1f)))
            Text(audioCaptureStatus, color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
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
                    Text("Use on-device Nara SAR", color = Paper, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (offlineAudioTranscriptionEnabled) "Enabled · offline CPU recognition · no upload"
                        else if (naraSarInstalled) "Installed · available for offline use"
                        else "~450 MB download · keep about 1 GB free",
                        color = if (offlineAudioTranscriptionEnabled) Mint else Muted,
                        fontSize = 10.sp,
                    )
                }
            }
            Button(
                onClick = onDownloadNaraSar,
                modifier = Modifier.fillMaxWidth(),
                enabled = !naraSarInstalled && !isDownloadingNaraSar && !isCapturingAudio,
                colors = ButtonDefaults.buttonColors(containerColor = PanelRaised, contentColor = Mint),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(if (isDownloadingNaraSar) "Downloading Nara SAR…" else if (naraSarInstalled) "Nara SAR installed" else "Download offline speech model (~450 MB; keep ~1 GB free)")
            }
            if (naraSarDownloadProgress.isNotBlank()) {
                Text(naraSarDownloadProgress, color = Blue, fontSize = 10.sp)
            }
            Text(naraSarDownloadStatus, color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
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
                    Text("Allow cloud transcription", color = Paper, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (cloudAudioTranscriptionEnabled) "Enabled · sends up to 10 seconds per request"
                        else "Off · no audio leaves this phone",
                        color = if (cloudAudioTranscriptionEnabled) Gold else Muted,
                        fontSize = 10.sp,
                    )
                }
            }
            if (isCheckingAudioTranscription) {
                Text("Checking Worker gate…", color = Blue, fontSize = 11.sp)
            }
            Text(audioTranscriptionStatus, color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
            if (audioChunksDropped > 0L) {
                Text("Chunks discarded to keep the queue bounded: $audioChunksDropped", color = Gold, fontSize = 10.sp)
            }
            if (audioTranscriptOutput.isNotBlank()) {
                Text("Recognized text · also appended to the editable chat draft", color = Muted, fontSize = 10.sp)
                Surface(Modifier.fillMaxWidth(), color = Ink, shape = RoundedCornerShape(14.dp)) {
                    Text(
                        audioTranscriptOutput,
                        Modifier.padding(12.dp),
                        color = Paper,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                    )
                }
            }
            Button(
                onClick = onStartMicrophoneCapture,
                modifier = Modifier.fillMaxWidth(),
                enabled = !isCapturingAudio,
                colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Ink),
                shape = RoundedCornerShape(14.dp),
            ) { Text("Start microphone", fontWeight = FontWeight.SemiBold) }
            OutlinedButton(
                onClick = onStopMicrophoneCapture,
                modifier = Modifier.fillMaxWidth(),
                enabled = isCapturingAudio,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger),
            ) { Text("Stop microphone") }
        }

        SectionHeading("LIVE CAMERA INPUT", "Foreground CameraX preview · explicit still capture")
        PanelCard {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Camera perception", color = Paper, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text("One still image · local LiteRT-LM only", color = Muted, fontSize = 11.sp)
                }
                StatusPill(
                    if (isCameraActive) "$cameraFacingLabel CAMERA ACTIVE" else "CAMERA OFF",
                    if (isCameraActive) Mint else Muted,
                )
            }
            Text(
                "Camera permission is requested only after Start camera. Press Capture & analyze to take one still and send it to the installed local model. No continuous recording, cloud upload or automatic photo saving is used. The temporary image is deleted after analysis.",
                color = Muted, fontSize = 11.sp, lineHeight = 17.sp,
            )
            if (isCameraActive) {
                CameraPreviewSurface(onCameraPreviewViewChanged)
            }
            Text(cameraStatus, color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
            OutlinedButton(
                onClick = onToggleCameraFacing,
                modifier = Modifier.fillMaxWidth(),
                enabled = isCameraActive && !isCapturingCameraImage && !isAnalyzingCameraImage,
            ) {
                Text("Switch to ${if (cameraFacingLabel == "FRONT") "back" else "front"} camera")
            }
            if (cameraAnalysisOutput.isNotBlank()) {
                Surface(Modifier.fillMaxWidth(), color = Ink, shape = RoundedCornerShape(14.dp)) {
                    Text(
                        cameraAnalysisOutput,
                        Modifier.padding(12.dp),
                        color = Paper,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                    )
                }
            }
            Text(cameraAnalysisStatus, color = if (isAnalyzingCameraImage) Blue else Muted, fontSize = 11.sp, lineHeight = 16.sp)
            Button(
                onClick = onStartCamera,
                modifier = Modifier.fillMaxWidth(),
                enabled = !isCameraActive && !isCapturingCameraImage,
                colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Ink),
                shape = RoundedCornerShape(14.dp),
            ) { Text("Start camera", fontWeight = FontWeight.SemiBold) }
            OutlinedButton(
                onClick = onStopCamera,
                modifier = Modifier.fillMaxWidth(),
                enabled = isCameraActive,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger),
            ) { Text("Stop camera") }
            Button(
                onClick = onCaptureAndAnalyzeCameraImage,
                modifier = Modifier.fillMaxWidth(),
                enabled = isCameraActive && localModel.engineReady && !isCapturingCameraImage && !isAnalyzingCameraImage,
                colors = ButtonDefaults.buttonColors(containerColor = Blue, contentColor = Ink),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(
                    when {
                        isCapturingCameraImage -> "Capturing…"
                        isAnalyzingCameraImage -> "Analyzing locally…"
                        else -> "Capture & analyze locally"
                    },
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (isCapturingCameraImage || isAnalyzingCameraImage) {
                OutlinedButton(
                    onClick = onCancelCameraAnalysis,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Cancel image analysis") }
            }
            if (!localModel.engineReady) {
                Text("Initialize a compatible local model in Settings to enable image reasoning. Camera capture remains separate and does not upload images.", color = Gold, fontSize = 10.sp, lineHeight = 15.sp)
            }
        }

        SectionHeading("INTELLIGENCE", "Cloud Core first · optional local fallback")
        PanelCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Model workspace", color = Paper, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        localModel.displayName ?: "No model installed on this phone",
                        color = Muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                StatusPill(if (localModel.integrityVerified) "VERIFIED" else "SETUP", if (localModel.integrityVerified) Mint else Gold)
            }
            Text(modelStatus, color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
            Button(
                onClick = onOpenSettings,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Ink),
                shape = RoundedCornerShape(14.dp),
            ) { Text("Open model setup", fontWeight = FontWeight.SemiBold) }
        }

        PanelCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("INFERENCE CONSOLE", color = Mint, fontSize = 9.sp, letterSpacing = 1.3.sp, fontWeight = FontWeight.Bold)
                    Text("Local response test", color = Paper, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                }
                StatusPill(if (localModel.engineReady) "READY TO TEST" else "LOCKED", if (localModel.engineReady) Mint else Gold)
            }
            Text(
                "A short text-only prompt checks whether the installed model can actually generate a response. This does not test image, audio or video understanding.",
                color = Muted, fontSize = 12.sp, lineHeight = 18.sp,
            )
            if (inferenceOutput.isNotBlank()) {
                Surface(Modifier.fillMaxWidth(), color = Ink, shape = RoundedCornerShape(14.dp)) {
                    Text(inferenceOutput, Modifier.padding(14.dp), color = Paper, fontSize = 13.sp, lineHeight = 19.sp)
                }
            }
            Text(inferenceStatus, color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
            Button(
                onClick = onRunInferenceSmokeTest,
                modifier = Modifier.fillMaxWidth(),
                enabled = localModel.canStartLiveSession && !isInitializingModel && !isRunningInference,
                colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Ink),
                shape = RoundedCornerShape(14.dp),
            ) { Text(if (isRunningInference) "Generating…" else "Run local inference", fontWeight = FontWeight.SemiBold) }
            if (isRunningInference) {
                OutlinedButton(onClick = onCancelInference, modifier = Modifier.fillMaxWidth()) { Text("Stop generation") }
            }
        }

        SectionHeading("PERCEPTION ROADMAP", "Honest capability status")
        PanelCard {
            CapabilityRow("TEXT", "Runtime path implemented; real model response pending", Mint)
            DividerLine()
            CapabilityRow("IMAGE", "Alpha.21: explicit camera still → local model; device acceptance pending", Gold)
            DividerLine()
            CapabilityRow("AUDIO", "Foreground PCM capture implemented; ASR/VAD not connected", Mint)
            DividerLine()
            CapabilityRow("VIDEO", "Local decoding and timestamped analysis not implemented", Muted)
        }
    }
}

@Composable
private fun TasksPage(
    coreConnectionReady: Boolean,
    planObjective: String,
    planStatus: String,
    planOutput: String,
    isSubmittingPlan: Boolean,
    onPlanObjectiveChange: (String) -> Unit,
    onCreatePlan: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    ScrollPage {
        HeroPanel(
            "NEXUS CORE / 02",
            "Think first.\nAct only with approval.",
            "Create a structured plan through your connected NEXUS Core Worker. This first Android integration returns a proposal only; it does not execute task steps.",
            if (coreConnectionReady) "CORE READY" else "CONNECT CORE",
            if (coreConnectionReady) Mint else Gold,
        )
        PanelCard {
            Text("NEW TASK PLAN", color = Mint, fontSize = 9.sp, letterSpacing = 1.3.sp, fontWeight = FontWeight.Bold)
            Text("What should NEXUS work on?", color = Paper, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = planObjective,
                onValueChange = onPlanObjectiveChange,
                modifier = Modifier.fillMaxWidth(),
                enabled = !isSubmittingPlan,
                minLines = 3,
                maxLines = 7,
                placeholder = { Text("Describe a research, engineering, science or general task…", color = Muted) },
                supportingText = { Text("${planObjective.trim().length} / 4,000 characters", color = Muted) },
            )
            Text(
                "NEXUS sends this task description to the HTTPS Worker you configured. Do not include passwords, access tokens or other secrets.",
                color = Muted, fontSize = 11.sp, lineHeight = 17.sp,
            )
            Button(
                onClick = onCreatePlan,
                modifier = Modifier.fillMaxWidth(),
                enabled = coreConnectionReady && !isSubmittingPlan && planObjective.trim().length in 8..4_000,
                colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Ink),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(if (isSubmittingPlan) "Creating proposal…" else "Create task proposal", fontWeight = FontWeight.SemiBold)
            }
            if (!coreConnectionReady) {
                OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
                    Text("Configure NEXUS Core connection")
                }
            }
            Text(planStatus, color = Muted, fontSize = 11.sp, lineHeight = 17.sp)
            if (planOutput.isNotBlank()) {
                Surface(Modifier.fillMaxWidth(), color = Ink, shape = RoundedCornerShape(14.dp)) {
                    Text(planOutput, Modifier.padding(14.dp), color = Paper, fontSize = 12.sp, lineHeight = 18.sp)
                }
            }
        }
        PanelCard {
            StatusPill("PROPOSAL ONLY", Gold)
            Text("Execution is not enabled in this Android build.", color = Paper, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "The Core Worker can draft and validate a plan. Persistent Android task orchestration, per-step approvals, execution and recovery are separate capabilities and are not represented as complete here.",
                color = Muted, fontSize = 12.sp, lineHeight = 18.sp,
            )
        }
    }
}

@Composable
private fun ApprovalsPage(
    gate: ExecutionGateSnapshot,
    onOpenAccessibilitySettings: () -> Unit,
    onArmGate: () -> Unit,
    onEmergencyStop: () -> Unit,
) {
    ScrollPage {
        HeroPanel(
            "SAFETY / 03",
            "Nothing moves\nwithout consent.",
            "The execution gate is deliberately fail-closed. This build does not yet expose a device-action dispatcher.",
            if (gate.emergencyStopped) "STOPPED" else if (gate.canDispatch) "TEST GATE ARMED" else "DISARMED",
            if (gate.emergencyStopped) Danger else if (gate.canDispatch) Gold else Mint,
        )
        PanelCard {
            SectionHeading("DEVICE ACCESS", "Current Android service state")
            StateLine("Accessibility enabled", if (gate.accessibilityEnabled) "Yes" else "No")
            StateLine("Service connection", if (gate.serviceConnected) "Connected" else "Disconnected")
            StateLine("Session gate", when {
                gate.emergencyStopped -> "Emergency stop active"
                gate.canDispatch -> "Armed — test gate only"
                else -> "Disarmed"
            })
            Button(
                onClick = onOpenAccessibilitySettings, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Ink),
                shape = RoundedCornerShape(14.dp),
            ) { Text("Open Android access settings", fontWeight = FontWeight.SemiBold) }
            Button(
                onClick = onArmGate, modifier = Modifier.fillMaxWidth(), enabled = gate.canArm,
                colors = ButtonDefaults.buttonColors(containerColor = PanelRaised, contentColor = Paper),
                shape = RoundedCornerShape(14.dp),
            ) { Text("Arm test session gate") }
            OutlinedButton(
                onClick = onEmergencyStop, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger),
            ) { Text("Emergency stop") }
        }
        PanelCard {
            StatusPill("APPROVAL QUEUE NOT IMPLEMENTED", Gold)
            Text("No pending approvals", color = Paper, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "Exact-action approval cards, fresh screen observations and an action policy engine are not connected yet. The armed state shown above is only a test gate; it cannot authorize or dispatch device actions.",
                color = Muted, fontSize = 12.sp, lineHeight = 19.sp,
            )
        }
    }
}

@Composable
private fun ActivityPage(
    gate: ExecutionGateSnapshot,
    localModel: LocalModelUiState,
    inferenceStatus: String,
) {
    ScrollPage {
        HeroPanel(
            "OBSERVABILITY / 04",
            "Know what\nactually happened.",
            "A transparent local event stream is planned for model activity, observations, approvals, stops and recovery.",
            "JOURNAL OFFLINE",
            Gold,
        )
        PanelCard {
            EmptyStateMark("≋", Blue)
            Text("No event history is available yet.", color = Paper, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "The durable activity journal has not been implemented. This screen does not invent events or claim to record actions that the app does not perform.",
                color = Muted, fontSize = 13.sp, lineHeight = 20.sp,
            )
        }
        SectionHeading("LIVE STATUS SNAPSHOT", "Read-only state, not event history")
        PanelCard {
            StateLine("Local model", if (localModel.engineReady) "Engine initialized" else "Not initialized")
            StateLine("Device service", if (gate.serviceConnected) "Connected" else "Disconnected")
            StateLine("Session gate", if (gate.canDispatch) "Armed (test only)" else "Disarmed")
            StateLine("Last inference status", inferenceStatus)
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
) {
    ScrollPage {
        HeroPanel(
            "PREFERENCES / 05",
            "Your phone.\nYour connection.",
            "Connect the free-first NEXUS Core Worker securely. Keep the local LiteRT-LM model available as an optional offline fallback.",
            "CLOUD FIRST",
            Blue,
        )

        SectionHeading("NEXUS CORE CONNECTION", "HTTPS Worker URL and private bearer token")
        PanelCard {
            StateLine("Connection", coreConnectionStatus)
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
                placeholder = { Text(if (hasSavedCoreCredentials) "Saved token is encrypted on this phone" else "Paste the Worker bearer token") },
                visualTransformation = PasswordVisualTransformation(),
                enabled = !isTestingCoreConnection,
            )
            Text(
                "The URL and token are encrypted using Android Keystore (AES-GCM). Redirects and cleartext HTTP are blocked. No credential is bundled in the APK or sent to GitHub.",
                color = Muted, fontSize = 11.sp, lineHeight = 17.sp,
            )
            Text(
                "Free-tier safety: use a Cloudflare Workers Free account and a Free-eligible Workers AI model. This app cannot verify your account billing plan or Neuron balance. Do not upgrade to a paid plan or configure paid/BYOK fallbacks; check actual usage in the Cloudflare dashboard.",
                color = Gold, fontSize = 11.sp, lineHeight = 17.sp,
            )
            Button(
                onClick = onSaveCoreSettings,
                modifier = Modifier.fillMaxWidth(),
                enabled = !isTestingCoreConnection && coreEndpoint.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Ink),
            ) { Text("Save connection securely", fontWeight = FontWeight.SemiBold) }
            OutlinedButton(
                onClick = onTestCoreConnection,
                modifier = Modifier.fillMaxWidth(),
                enabled = hasSavedCoreCredentials && !isTestingCoreConnection,
            ) { Text(if (isTestingCoreConnection) "Checking Worker…" else "Test Core connection") }
            OutlinedButton(
                onClick = onClearCoreSettings,
                modifier = Modifier.fillMaxWidth(),
                enabled = hasSavedCoreCredentials && !isTestingCoreConnection,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger),
            ) { Text("Forget Core credentials") }
        }

        SectionHeading("LOCAL MODEL", "Optional on-device fallback · import a compatible .litertlm file")
        PanelCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(localModel.displayName ?: "No model selected", color = Paper, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (localModel.sizeBytes > 0L) formatBytes(localModel.sizeBytes) else "Model weights are downloaded separately",
                        color = Muted, fontSize = 11.sp,
                    )
                }
                StatusPill(
                    if (localModel.engineReady) "READY" else if (localModel.integrityVerified) "VERIFIED" else "EMPTY",
                    if (localModel.engineReady) Mint else Gold,
                )
            }
            StateLine("SHA-256", if (localModel.integrityVerified) "Verified" else "Not verified")
            StateLine("LiteRT-LM engine", if (isInitializingModel) "Initializing…" else if (localModel.engineReady) "Initialized" else "Not initialized")
            StateLine("Available app storage", availableModelStorage)
            StateLine("Available / total RAM", availableModelMemory)
            Text(modelStatus, color = Muted, fontSize = 11.sp, lineHeight = 17.sp)

            if (localModel.isImporting) {
                Text(
                    if (localModel.totalBytes > 0L) {
                        "Import progress · ${localModel.progressPercent}%"
                    } else {
                        "Import progress · ${formatBytes(localModel.copiedBytes)} copied · source size unknown"
                    },
                    color = Mint, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                )
                Button(
                    onClick = onCancelModelImport, modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = PanelRaised, contentColor = Paper),
                ) { Text("Cancel import") }
            }

            Button(
                onClick = onModelSelected, modifier = Modifier.fillMaxWidth(),
                enabled = !localModel.isImporting && !isInitializingModel && !isRunningInference,
                colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Ink),
                shape = RoundedCornerShape(14.dp),
            ) { Text(if (localModel.displayName == null) "Choose model file" else "Replace model file", fontWeight = FontWeight.SemiBold) }
            OutlinedButton(
                onClick = onInitializeModel, modifier = Modifier.fillMaxWidth(),
                enabled = localModel.displayName != null && !localModel.isImporting && !isInitializingModel && !isRunningInference && !localModel.engineReady,
            ) { Text("Verify and initialize engine") }
            Text(
                "Model weights are not included in the APK. A successful file import or engine initialization does not prove that generation works on this phone.",
                color = Muted, fontSize = 11.sp, lineHeight = 17.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpenGemmaModel, modifier = Modifier.weight(1f)) { Text("Model source") }
                OutlinedButton(onClick = onOpenGemmaTerms, modifier = Modifier.weight(1f)) { Text("Gemma terms") }
            }
        }

        SectionHeading("DEVICE PERMISSIONS", "User-controlled Android access")
        PanelCard {
            StateLine("Accessibility", if (gate.accessibilityEnabled) "Enabled" else "Not enabled")
            StateLine("Service connection", if (gate.serviceConnected) "Connected" else "Disconnected")
            Button(
                onClick = onOpenAccessibilitySettings, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = PanelRaised, contentColor = Paper),
            ) { Text("Open accessibility settings") }
            Text(
                "This build only reports the service connection. It does not read screen content, capture screenshots or perform device actions.",
                color = Muted, fontSize = 11.sp, lineHeight = 17.sp,
            )
        }

        SectionHeading("SAFETY", "Fail-closed session controls")
        PanelCard {
            StateLine("Session gate", when {
                gate.emergencyStopped -> "Emergency stop active"
                gate.canDispatch -> "Armed — test only"
                else -> "Disarmed"
            })
            Button(
                onClick = onArmGate, modifier = Modifier.fillMaxWidth(), enabled = gate.canArm,
                colors = ButtonDefaults.buttonColors(containerColor = PanelRaised, contentColor = Paper),
            ) { Text("Arm test gate") }
            OutlinedButton(
                onClick = onEmergencyStop, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger),
            ) { Text("Emergency stop") }
        }

        SectionHeading("BUILD INFORMATION", "Development channel")
        PanelCard {
            StateLine("Application", "NEXUS Skydive")
            StateLine("Version", "0.1.0-alpha.28")
            StateLine("Package", "com.bochishido.nexus.skydive")
            StateLine("Inference", "NEXUS Core HTTPS · optional local CPU")
            StateLine("Network security", "HTTPS only · Keystore credentials")
            StateLine("Signing", "Debug certificate")
        }
    }
}

@Composable
private fun ScrollPage(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 19.dp, vertical = 17.dp),
        verticalArrangement = Arrangement.spacedBy(15.dp),
        content = content,
    )
}

@Composable
private fun HeroPanel(eyebrow: String, title: String, description: String, badge: String, badgeColor: Color) {
    val shape = RoundedCornerShape(25.dp)
    Box(
        modifier = Modifier.fillMaxWidth().clip(shape).background(
            Brush.linearGradient(
                colors = listOf(Color(0xFF1B3540), Color(0xFF172637), Color(0xFF111B2A)),
                start = Offset.Zero,
                end = Offset(720f, 520f),
            ),
        ).border(1.dp, Color.White.copy(alpha = 0.08f), shape),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val step = 38.dp.toPx()
            var x = 0f
            while (x < size.width) {
                drawLine(Color.White.copy(alpha = 0.035f), Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                x += step
            }
            var y = 0f
            while (y < size.height) {
                drawLine(Color.White.copy(alpha = 0.025f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                y += step
            }
            drawCircle(Mint.copy(alpha = 0.08f), size.minDimension * 0.42f, Offset(size.width * 0.92f, size.height * 0.12f))
        }
        Column(Modifier.padding(21.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Text(eyebrow, color = Mint, fontSize = 9.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
            Text(title, color = Paper, fontSize = 28.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold)
            Text(description, color = Color(0xFFB6C4D0), fontSize = 12.sp, lineHeight = 18.sp)
            StatusPill(badge, badgeColor)
        }
    }
}

@Composable
private fun PanelCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Panel,
        shape = RoundedCornerShape(21.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Line),
        tonalElevation = 0.dp,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp), content = content)
    }
}

@Composable
private fun SectionHeading(title: String, detail: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, color = Mint, fontSize = 9.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
        Text(detail, color = Muted, fontSize = 11.sp)
    }
}

@Composable
private fun MetricPanel(modifier: Modifier, label: String, value: String, accent: Color) {
    Surface(modifier, color = Panel, shape = RoundedCornerShape(16.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Line)) {
        Column(Modifier.padding(horizontal = 11.dp, vertical = 13.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(label, color = Muted, fontSize = 8.sp, letterSpacing = 0.7.sp, maxLines = 1)
            Text(value, color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
private fun StatusPill(text: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.11f),
        shape = CircleShape,
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.28f)),
    ) {
        Text(
            text, Modifier.padding(horizontal = 10.dp, vertical = 6.dp), color = color,
            fontSize = 8.sp, letterSpacing = 0.7.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        )
    }
}

@Composable
private fun CapabilityRow(label: String, description: String, color: Color) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(color.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, color = color, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
        Text(description, Modifier.weight(1f), color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
    }
}

@Composable
private fun StateLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
        Text(label, Modifier.weight(0.9f), color = Muted, fontSize = 11.sp)
        Spacer(Modifier.width(9.dp))
        Text(
            value, Modifier.weight(1.1f), color = Paper, fontSize = 11.sp, fontWeight = FontWeight.Medium,
            maxLines = 3, overflow = TextOverflow.Ellipsis,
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
