package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.AiMessageEntity
import com.example.data.local.ProjectEntity
import com.example.ui.components.GlassCard
import com.example.ui.components.SonicTopBar
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.SonicViolet

@Composable
fun AssistantScreen(
    project: ProjectEntity?,
    messages: List<AiMessageEntity>,
    streamingText: String,
    activeModel: String,
    isBusy: Boolean,
    errorMessage: String?,
    onSend: (String) -> Unit,
    onClear: () -> Unit
) {
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val quickPrompts = listOf(
        "Inspect this app & summarize architecture",
        "Generate a GitHub workflow update strategy",
        "Explain the top build error & exact fix",
        "Adapt this app for Android TV safely",
        "Suggest low-RAM UI improvements preserving features"
    )

    LaunchedEffect(messages.size, streamingText.length) {
        if (messages.isNotEmpty() || streamingText.isNotEmpty()) {
            listState.animateScrollToItem((messages.size + if (streamingText.isNotEmpty()) 1 else 0).coerceAtLeast(0))
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SonicTopBar(
            title = "Project AI Assistant",
            subtitle = if (project != null) "Context: ${project.appName}" else "No workspace selected",
            actions = {
                if (activeModel.isNotBlank()) {
                    StatusBadge(activeModel, SonicViolet)
                }
                IconButton(onClick = onClear) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Clear conversation")
                }
            }
        )

        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            quickPrompts.forEach { qp ->
                AssistChip(
                    onClick = { if (!isBusy) onSend(qp) },
                    label = { Text(qp, maxLines = 1) }
                )
            }
        }

        if (isBusy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (messages.isEmpty() && streamingText.isEmpty()) {
                item {
                    GlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = SonicViolet)
                            Text("Grounded in Real Workspace Data", style = MaterialTheme.typography.titleSmall)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Powered by Gemini via Firebase AI Logic with App Check. Every prompt attaches your selected project's real Gradle, SDK, manifest, issues, and workflow metadata so the assistant never invents files or tasks.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            items(messages, key = { it.id }) { msg ->
                val isUser = msg.role == "user"
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = if (isUser) "You" else "Sonic AI (${msg.modelUsed.ifBlank { "gemini" }})",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isUser) MaterialTheme.colorScheme.primary else SonicViolet
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(msg.content, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (streamingText.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("Sonic AI ($activeModel) • streaming...", style = MaterialTheme.typography.labelMedium, color = SonicViolet)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(streamingText, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            if (!errorMessage.isNullOrBlank()) {
                item {
                    GlassCard(borderColor = ErrorCoral.copy(alpha = 0.6f)) {
                        Text("AI Request Error", style = MaterialTheme.typography.titleSmall, color = ErrorCoral)
                        Text(errorMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Ask about this workspace...") },
                modifier = Modifier.weight(1f).testTag("ai_prompt_input"),
                maxLines = 3
            )
            IconButton(
                onClick = {
                    if (input.isNotBlank()) {
                        onSend(input)
                        input = ""
                    }
                },
                enabled = !isBusy && input.isNotBlank(),
                modifier = Modifier.size(48.dp).testTag("ai_send_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send message", tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
