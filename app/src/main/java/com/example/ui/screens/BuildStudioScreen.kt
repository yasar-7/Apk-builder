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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.ProjectEntity
import com.example.ui.components.EmptyWorkspaceState
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SonicTopBar
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.HealthEmerald
import com.example.ui.theme.WarnAmber
import com.example.ui.viewmodel.PipelineStep

@Composable
fun BuildStudioScreen(
    project: ProjectEntity?,
    selectedProfile: String,
    selectedBuildType: String,
    isGitHubConnected: Boolean,
    requireUploadApproval: Boolean,
    maxRetries: Int,
    pipelineSteps: List<PipelineStep>,
    onProfileChange: (String) -> Unit,
    onBuildTypeChange: (String) -> Unit,
    onStartCloudBuild: (ProjectEntity, String, String, String) -> Unit,
    onOpenGitHub: () -> Unit,
    onOpenWorkflowGen: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenApks: () -> Unit,
    onOpenImport: () -> Unit
) {
    var confirmDispatch by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        SonicTopBar(
            title = "Build Studio",
            subtitle = "GitHub Actions Cloud APK Pipeline"
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (project == null) {
                item {
                    EmptyWorkspaceState(
                        icon = Icons.Outlined.RocketLaunch,
                        title = "Select a project to build",
                        description = "Cloud builds compile via real GitHub Actions runners so your 4 GB RAM device stays cool and responsive."
                    ) {
                        Button(onClick = onOpenImport) { Text("Import Project") }
                    }
                }
            } else {
                item {
                    GlassCard {
                        Text(project.appName, style = MaterialTheme.typography.titleLarge)
                        Text(
                            "${project.applicationId.ifBlank { project.packageName }} • ${project.buildSystem}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusBadge(
                                if (isGitHubConnected) "GitHub Connected" else "GitHub Not Connected",
                                if (isGitHubConnected) HealthEmerald else WarnAmber
                            )
                            StatusBadge("CI: ${project.workflowStatus}", if (project.workflowStatus == "Valid") HealthEmerald else WarnAmber)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (project.githubRepo.isNotBlank()) {
                                "Linked repository: ${project.githubOwner}/${project.githubRepo} (${project.githubBranch})"
                            } else {
                                "No GitHub repository linked yet. Link one in GitHub Inspector to dispatch real cloud builds."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                item {
                    GlassCard {
                        Text("Target Device Profile", style = MaterialTheme.typography.titleSmall)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("PHONE", "TABLET", "FOLDABLE", "ANDROID_TV", "CHROMEOS").forEach { prof ->
                                FilterChip(
                                    selected = selectedProfile == prof,
                                    onClick = { onProfileChange(prof) },
                                    label = { Text(prof.replace("_", " ")) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Build Variant", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = selectedBuildType == "debug",
                                onClick = { onBuildTypeChange("debug") },
                                label = { Text("Debug APK") }
                            )
                            FilterChip(
                                selected = selectedBuildType == "release",
                                onClick = { onBuildTypeChange("release") },
                                label = { Text("Release APK (Secrets)") }
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "Note: GitHub-hosted free-tier runners apply monthly minute limits for private repositories. Never promises unlimited free builds. Auto-retry cap: $maxRetries.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = {
                                if (requireUploadApproval) confirmDispatch = true
                                else onStartCloudBuild(project, project.workflowPath, selectedBuildType, selectedProfile)
                            },
                            modifier = Modifier.fillMaxWidth().testTag("start_cloud_build_btn")
                        ) {
                            Icon(Icons.Outlined.RocketLaunch, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Start Cloud Build")
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = onOpenGitHub, modifier = Modifier.weight(1f)) {
                                Text("GitHub Runs")
                            }
                            OutlinedButton(onClick = onOpenWorkflowGen, modifier = Modifier.weight(1f)) {
                                Text("Workflow")
                            }
                        }
                    }
                }

                if (pipelineSteps.isNotEmpty()) {
                    item { SectionHeader("Live Dispatch Pipeline") }
                    items(pipelineSteps, key = { it.index }) { step ->
                        GlassCard {
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(
                                        when (step.status) {
                                            "DONE" -> Icons.Outlined.CheckCircle
                                            "FAILED" -> Icons.Outlined.ErrorOutline
                                            else -> Icons.Outlined.Schedule
                                        },
                                        contentDescription = step.status,
                                        tint = when (step.status) {
                                            "DONE" -> HealthEmerald
                                            "FAILED" -> ErrorCoral
                                            else -> WarnAmber
                                        }
                                    )
                                    Text("${step.index}. ${step.title}", style = MaterialTheme.typography.bodyMedium)
                                }
                                StatusBadge(
                                    step.status,
                                    when (step.status) {
                                        "DONE" -> HealthEmerald
                                        "FAILED" -> ErrorCoral
                                        else -> WarnAmber
                                    }
                                )
                            }
                        }
                    }
                }

                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = onOpenHistory, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.History, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Build History")
                        }
                        FilledTonalButton(onClick = onOpenApks, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.Inventory2, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("APK Manager")
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (confirmDispatch && project != null) {
        AlertDialog(
            onDismissRequest = { confirmDispatch = false },
            title = { Text("Confirm Cloud Build Dispatch") },
            text = {
                Text("Trigger GitHub Actions workflow '${project.workflowPath.ifBlank { "android-build.yml" }}' on ${project.githubOwner}/${project.githubRepo} (${project.githubBranch}) for $selectedProfile / $selectedBuildType?")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDispatch = false
                    onStartCloudBuild(project, project.workflowPath, selectedBuildType, selectedProfile)
                }) { Text("Dispatch Build") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDispatch = false }) { Text("Cancel") }
            }
        )
    }
}
