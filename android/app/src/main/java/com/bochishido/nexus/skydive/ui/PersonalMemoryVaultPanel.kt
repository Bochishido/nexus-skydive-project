package com.bochishido.nexus.skydive.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bochishido.nexus.skydive.memory.PersonalMemoryCategory
import com.bochishido.nexus.skydive.memory.PersonalMemoryPolicy
import com.bochishido.nexus.skydive.memory.PersonalMemoryRecord

@Composable
internal fun PersonalMemoryVaultPanel(
    memories: List<PersonalMemoryRecord>,
    draft: String,
    status: String,
    canUndoForget: Boolean,
    isMutating: Boolean,
    includeInLocalChat: Boolean,
    onDraftChange: (String) -> Unit,
    onSave: (PersonalMemoryCategory) -> Unit,
    onUpdate: (String, String) -> Unit,
    onForget: (String) -> Unit,
    onUndoForget: () -> Unit,
    onIncludeInLocalChatChange: (Boolean) -> Unit,
) {
    var selectedCategoryName by rememberSaveable { mutableStateOf(PersonalMemoryCategory.FACT.name) }
    var search by rememberSaveable { mutableStateOf("") }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingText by rememberSaveable { mutableStateOf("") }
    var pendingForgetId by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedCategory = PersonalMemoryCategory.valueOf(selectedCategoryName)
    val normalizedSearch = search.trim()
    val visibleMemories = memories.filter {
        normalizedSearch.isBlank() ||
            it.content.contains(normalizedSearch, ignoreCase = true) ||
            it.category.name.contains(normalizedSearch, ignoreCase = true)
    }.take(16)
    val canSave = PersonalMemoryPolicy.normalizeContent(draft) != null

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "PERSONAL MEMORY VAULT",
                color = MaterialTheme.colorScheme.primary,
                fontSize = 10.sp,
                letterSpacing = 1.2.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "Only notes you type and save are stored. Chats, model replies, screen content and microphone data are never added automatically.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Use saved notes in local chat", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
                    Text(
                        "Off by default. When enabled, relevant notes are added only to on-device LiteRT chat context.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                    )
                }
                Switch(
                    checked = includeInLocalChat,
                    onCheckedChange = onIncludeInLocalChatChange,
                    enabled = !isMutating,
                )
            }
            OutlinedTextField(
                value = draft,
                onValueChange = onDraftChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Write a memory") },
                placeholder = { Text("A fact, preference, goal or project detail…") },
                supportingText = {
                    Text("${draft.length}/${PersonalMemoryPolicy.MAX_CONTENT_CHARACTERS} characters")
                },
                minLines = 2,
                maxLines = 4,
                enabled = !isMutating,
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PersonalMemoryCategory.values().forEach { category ->
                    FilterChip(
                        selected = selectedCategory == category,
                        onClick = { selectedCategoryName = category.name },
                        label = { Text(category.name.lowercase().replaceFirstChar(Char::uppercase)) },
                        enabled = !isMutating,
                    )
                }
            }
            Button(
                onClick = { onSave(selectedCategory) },
                enabled = canSave && !isMutating,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (isMutating) "Saving…" else "Save memory")
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "SAVED NOTES · ${memories.size}/${PersonalMemoryPolicy.MAX_MEMORIES}",
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (canUndoForget) {
                    TextButton(onClick = onUndoForget, enabled = !isMutating) {
                        Text("Undo last delete")
                    }
                }
            }
            OutlinedTextField(
                value = search,
                onValueChange = { search = it.take(80) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Search saved notes") },
                singleLine = true,
            )
            Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, lineHeight = 16.sp)
            if (visibleMemories.isEmpty()) {
                Text(
                    if (memories.isEmpty()) "No memories saved yet." else "No saved note matches this search.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            } else {
                visibleMemories.forEach { memory ->
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            "${memory.category.name} · USER ENTERED · SAVED ON THIS PHONE",
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 9.sp,
                            letterSpacing = 0.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (editingId == memory.id) {
                            OutlinedTextField(
                                value = editingText,
                                onValueChange = { editingText = PersonalMemoryPolicy.boundedDraft(it) },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Edit saved note") },
                                minLines = 2,
                                maxLines = 4,
                                enabled = !isMutating,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = {
                                        onUpdate(memory.id, editingText)
                                        editingId = null
                                        editingText = ""
                                    },
                                    enabled = !isMutating && PersonalMemoryPolicy.normalizeContent(editingText) != null,
                                ) { Text("Save edit") }
                                TextButton(
                                    onClick = { editingId = null; editingText = "" },
                                    enabled = !isMutating,
                                ) { Text("Cancel") }
                            }
                        } else {
                            Text(
                                memory.content,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = { editingId = memory.id; editingText = memory.content },
                                    enabled = !isMutating,
                                ) { Text("Edit") }
                                TextButton(
                                    onClick = { pendingForgetId = memory.id },
                                    enabled = !isMutating,
                                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                ) { Text("Forget") }
                            }
                        }
                    }
                }
                if (memories.size > visibleMemories.size && normalizedSearch.isBlank()) {
                    Text(
                        "Showing the 16 most recently updated notes. Search can find older records.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp,
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                "Storage is private to this app and excluded from Android backup. It is not encrypted at rest in this version. Do not save passwords, recovery codes or other secrets.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp,
                lineHeight = 15.sp,
            )
        }
    }

    val forgetting = memories.firstOrNull { it.id == pendingForgetId }
    if (forgetting != null) {
        AlertDialog(
            onDismissRequest = { pendingForgetId = null },
            title = { Text("Forget this memory?") },
            text = {
                Text("This note will be removed from the active vault. One-item undo is available for up to 10 minutes in this app session.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onForget(forgetting.id)
                        pendingForgetId = null
                        if (editingId == forgetting.id) {
                            editingId = null
                            editingText = ""
                        }
                    },
                    enabled = !isMutating,
                ) { Text("Forget") }
            },
            dismissButton = {
                TextButton(onClick = { pendingForgetId = null }) { Text("Cancel") }
            },
        )
    }
}
