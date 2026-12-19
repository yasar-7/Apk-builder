package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ProjectEntity
import com.example.data.remote.GitHubArtifact
import com.example.data.remote.GitHubRepo
import com.example.data.remote.GitHubWorkflowRun
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SonicTopBar
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.HealthEmerald
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.WarnAmber
import com.example.ui.viewmodel.GitHubUiState
import com.example.util.Formatters

@Composable
fun GitHubInspectorScreen(
    state: GitHubUiState,
    selectedProject: ProjectEntity?,
    onBack: () -> Unit,
    onConnect: (String, String) -> Unit,
    onDisconnect: () -> Unit,
    onRefreshRepos: () -> Unit,
    onSelectRepo: (GitHubRepo) -> Unit,
    onLinkRepo: (GitHubRepo) -> Unit,
    onImportRepo: (GitHubRepo) -> Unit,
    onInspectRun: (GitHubRepo, GitHubWorkflowRun) -> Unit,
    onCancelRun: (GitHubRepo, Long) -> Unit,
    onRerunRun: (GitHubRepo, Long) -> Unit,
    onDownloadArtifact: (GitHubRepo, GitHubArtifact, String) -> Unit
) {
    var tokenInput by remember { mutableStateOf("") }
    var expiryNote by remember { mutableStateOf("90 days") }

    Column(modifier = Modifier.fillMaxSize()) {
        SonicTopBar(
            title = "GitHub Inspector",
            subtitle = if (state.session.isConnected) "@${state.session.username} • Connected" else "Not connected",
            onBack = onBack,
            actions = {
                if (state.session.isConnected) {
                    IconButton(onClick = onRefreshRepos, modifier = Modifier.testTag("gh_refresh_repos_btn")) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh repositories", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!state.session.isConnected) {
                item {
                    GlassCard {
                        Text("Secure GitHub Connection", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Enter a GitHub Personal Access Token (fine-grained recommended with Contents + Actions + Workflows permissions). Encrypted inside Android Keystore AES-256-GCM and never exposed in logs or backups.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = tokenInput,
                            onValueChange = { tokenInput = it },
                            label = { Text("GitHub Token (PAT)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("github_token_input")
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = expiryNote,
                            onValueChange = { expiryNote = it },
                            label = { Text("Expiry note (e.g., 30 days / 90 days)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { onConnect(tokenInput, expiryNote); tokenInput = "" },
                            enabled = tokenInput.isNotBlank() && !state.isLoading,
                            modifier = Modifier.fillMaxWidth().testTag("github_connect_btn")
                        ) {
                            Text(if (state.isLoading) "Verifying..." else "Connect Securely")
                        }
                        state.errorMessage?.let { err ->
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(err, style = MaterialTheme.typography.bodySmall, color = ErrorCoral)
                        }
                    }
                }
            } else {
                // Connected Session Status Card
                item {
                    GlassCard(borderColor = HealthEmerald.copy(alpha = 0.5f)) {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("@${state.session.username}", style = MaterialTheme.typography.titleMedium)
                                Text("Scopes: ${state.session.scopes}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (state.session.rateLimit > 0) {
                                    Text("API Rate Limit: ${state.session.rateRemaining} / ${state.session.rateLimit}", style = MaterialTheme.typography.labelSmall, color = HealthEmerald)
                                }
                            }
                            StatusBadge("ACTIVE", HealthEmerald)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = onRefreshRepos, modifier = Modifier.weight(1f)) {
                                Text("Load Repos")
                            }
                            OutlinedButton(onClick = onDisconnect, modifier = Modifier.weight(1f).testTag("gh_disconnect_btn")) {
                                Text("Disconnect", color = ErrorCoral)
                            }
                        }
                        state.errorMessage?.let {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(it, style = MaterialTheme.typography.bodySmall, color = ErrorCoral)
                        }
                    }
                }

                // Selected Repo Details
                val selectedRepo = state.selectedRepo
                if (selectedRepo != null) {
                    item {
                        SectionHeader("Selected: ${selectedRepo.fullName}")
                    }
                    item {
                        GlassCard {
                            Text("${selectedRepo.owner}/${selectedRepo.name} • branch '${selectedRepo.defaultBranch}'", style = MaterialTheme.typography.titleSmall)
                            Text("Workflows: ${state.workflows.size} • Recent Runs: ${state.runs.size}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onImportRepo(selectedRepo) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text("Import Zip")
                                }
                                if (selectedProject != null) {
                                    FilledTonalButton(
                                        onClick = { onLinkRepo(selectedRepo) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text("Link App")
                                    }
                                }
                            }
                        }
                    }

                    if (state.workflows.isNotEmpty()) {
                        item { SectionHeader("Workflows") }
                        items(state.workflows, key = { it.id }) { wf ->
                            GlassCard {
                                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(wf.name, style = MaterialTheme.typography.titleSmall)
                                        Text(wf.path, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                    StatusBadge(wf.state.uppercase(), if (wf.state == "active") HealthEmerald else WarnAmber)
                                }
                            }
                        }
                    }

                    if (state.runs.isNotEmpty()) {
                        item { SectionHeader("Workflow Runs") }
                        items(state.runs.take(8), key = { it.id }) { run ->
                            GlassCard {
                                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("#${run.runNumber} • ${run.name}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${run.headBranch} (${run.headSha}) • ${run.status}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    StatusBadge(
                                        run.conclusion.ifBlank { run.status }.uppercase(),
                                        when (run.conclusion) {
                                            "success" -> HealthEmerald
                                            "failure" -> ErrorCoral
                                            else -> WarnAmber
                                        }
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilledTonalButton(onClick = { onInspectRun(selectedRepo, run) }, modifier = Modifier.weight(1f)) {
                                        Text("Logs / APKs")
                                    }
                                    if (run.status == "in_progress" || run.status == "queued") {
                                        OutlinedButton(onClick = { onCancelRun(selectedRepo, run.id) }) {
                                            Icon(Icons.Outlined.Cancel, contentDescription = "Cancel run", modifier = Modifier.size(16.dp))
                                        }
                                    } else {
                                        OutlinedButton(onClick = { onRerunRun(selectedRepo, run.id) }) {
                                            Icon(Icons.Outlined.Replay, contentDescription = "Rerun", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (state.selectedRunArtifacts.isNotEmpty()) {
                        item { SectionHeader("Run Artifacts (APK Download)") }
                        items(state.selectedRunArtifacts, key = { it.id }) { art ->
                            GlassCard {
                                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(art.name, style = MaterialTheme.typography.titleSmall)
                                        Text(Formatters.bytes(art.sizeBytes), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Button(
                                        onClick = { onDownloadArtifact(selectedRepo, art, selectedProject?.id.orEmpty()) },
                                        enabled = !art.expired
                                    ) {
                                        Text(if (art.expired) "Expired" else "Download")
                                    }
                                }
                            }
                        }
                    }

                    if (state.selectedRunLogs.isNotBlank()) {
                        item { SectionHeader("Sanitized Build Logs") }
                        item {
                            GlassCard {
                                Text(
                                    state.selectedRunLogs.take(6000),
                                    style = MonoCodeStyle,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                // Repositories list
                item { SectionHeader("Your Repositories (${state.repos.size})") }
                items(state.repos, key = { it.id }) { repo ->
                    GlassCard(onClick = { onSelectRepo(repo) }) {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                                Icon(
                                    if (repo.isPrivate) Icons.Outlined.Lock else Icons.Outlined.Public,
                                    contentDescription = if (repo.isPrivate) "Private" else "Public",
                                    tint = if (repo.isPrivate) WarnAmber else HealthEmerald,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(repo.fullName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${repo.language} • branch ${repo.defaultBranch}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            StatusBadge(if (repo.isPrivate) "PRIVATE" else "PUBLIC", if (repo.isPrivate) WarnAmber else HealthEmerald)
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
