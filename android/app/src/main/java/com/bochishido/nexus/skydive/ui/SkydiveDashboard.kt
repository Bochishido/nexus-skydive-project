package com.bochishido.nexus.skydive.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bochishido.nexus.skydive.model.LocalModelUiState
import com.bochishido.nexus.skydive.runtime.ExecutionGateSnapshot
import java.util.Locale

@Composable
fun SkydiveDashboard(
    gate: ExecutionGateSnapshot,
    localModel: LocalModelUiState,
    modelStatus: String,
    availableModelStorage: String,
    availableModelMemory: String,
    isInitializingModel: Boolean,
    inferenceStatus: String,
    inferenceOutput: String,
    isRunningInference: Boolean,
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
) {
    val modelPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { selectedUri ->
            if (selectedUri != null) onModelSelected(selectedUri)
        },
    )

    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = androidx.compose.ui.graphics.Color(0xFF244A73),
            secondary = androidx.compose.ui.graphics.Color(0xFF587A9B),
            background = androidx.compose.ui.graphics.Color(0xFFF4F6F9),
            surface = androidx.compose.ui.graphics.Color.White,
        ),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "NEXUS",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Skydive",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Android device workspace",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Local AI model", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "Model files are stored privately on this phone. Import, integrity verification, and engine initialization are separate steps.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        StatusRow("Model file", localModel.displayName ?: "Not imported")
                        StatusRow(
                            "File size",
                            if (localModel.sizeBytes > 0L) {
                                String.format(Locale.US, "%.2f GB", localModel.sizeBytes.toDouble() / 1_000_000_000.0)
                            } else {
                                "—"
                            },
                        )
                        StatusRow("Allocatable app storage", availableModelStorage)
                        StatusRow("Device memory", availableModelMemory)
                        StatusRow("SHA-256 integrity", if (localModel.integrityVerified) "Verified" else "Not verified")
                        StatusRow(
                            "LiteRT-LM engine",
                            when {
                                isInitializingModel -> "Initializing"
                                localModel.engineReady -> "Initialized"
                                else -> "Not initialized"
                            },
                        )
                        Text(modelStatus, style = MaterialTheme.typography.bodySmall)
                        if (localModel.isImporting) {
                            Text(
                                "Import progress: ${localModel.progressPercent}%",
                                style = MaterialTheme.typography.labelMedium,
                            )
                            OutlinedButton(
                                onClick = onCancelModelImport,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Cancel import")
                            }
                        }
                        Button(
                            onClick = { modelPickerLauncher.launch(arrayOf("*/*")) },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !localModel.isImporting && !isInitializingModel && !isRunningInference,
                        ) {
                            Text(if (localModel.displayName == null) "Choose local .litertlm model" else "Import / replace model")
                        }
                        OutlinedButton(
                            onClick = onInitializeModel,
                            modifier = Modifier.fillMaxWidth(),
                            enabled = localModel.displayName != null &&
                                !localModel.isImporting &&
                                !isInitializingModel &&
                                !isRunningInference &&
                                !localModel.engineReady,
                        ) {
                            Text("Verify and initialize local engine")
                        }
                        Text(
                            text = "Gemma 3n E2B int4 remains a candidate, not a verified device match. The model is a separate multi-gigabyte download and is not bundled in this APK. Available RAM and storage are diagnostics only; they do not guarantee that a model will fit or run on this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "Gemma uses its own license terms and gated model access; it is not an OSI-approved open-source model. Review the current terms before downloading or importing it.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(onClick = onOpenGemmaModel, modifier = Modifier.weight(1f)) {
                                Text("Model page")
                            }
                            OutlinedButton(onClick = onOpenGemmaTerms, modifier = Modifier.weight(1f)) {
                                Text("License terms")
                            }
                        }
                    }
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Local inference test", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "This sends a short text prompt to the initialized model on this phone and displays streamed response chunks. It does not use a cloud API. A successful text test does not yet verify image or audio understanding.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(inferenceStatus, style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = inferenceOutput.ifBlank { "No streamed response yet." },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Button(
                            onClick = onRunInferenceSmokeTest,
                            modifier = Modifier.fillMaxWidth(),
                            enabled = localModel.canStartLiveSession && !isInitializingModel && !isRunningInference,
                        ) {
                            Text(if (isRunningInference) "Running local inference..." else "Run local text inference test")
                        }
                        if (isRunningInference) {
                            OutlinedButton(
                                onClick = onCancelInference,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Cancel inference")
                            }
                        }
                    }
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Device access", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        StatusRow("Accessibility setting", if (gate.accessibilityEnabled) "Enabled" else "Not enabled")
                        StatusRow("Service connection", if (gate.serviceConnected) "Connected" else "Disconnected")
                        StatusRow("Session gate", when {
                            gate.canDispatch -> "Armed (test gate only)"
                            gate.emergencyStopped -> "Stopped"
                            else -> "Disarmed"
                        })
                        Button(
                            onClick = onOpenAccessibilitySettings,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (gate.accessibilityEnabled) "Review accessibility settings" else "Enable device access")
                        }
                    }
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Safety controls", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "The service must be enabled by you in Android Settings. This build only verifies the service connection and session gate; it does not read screen content, take screenshots, or perform device actions.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = onArmGate,
                            modifier = Modifier.fillMaxWidth(),
                            enabled = gate.canArm,
                        ) {
                            Text("Arm test session gate")
                        }
                        OutlinedButton(
                            onClick = onEmergencyStop,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Emergency stop")
                        }
                    }
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Current build", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Text("0.1.0-alpha.15", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "Alpha.15 hardens native cancellation, response classification and Activity lifecycle retention. A real local model response still requires model import and Android runtime validation. Image/audio inference, camera and microphone capture, video decoding and synchronized A/V reasoning are not yet accepted capabilities.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Phone-only • Free-first • User-controlled",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}
