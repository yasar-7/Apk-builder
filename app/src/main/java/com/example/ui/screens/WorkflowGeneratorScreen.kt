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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.ProjectEntity
import com.example.data.local.WorkflowPromptEntity
import com.example.engine.WorkflowGenerator
import com.example.ui.components.EmptyWorkspaceState
import com.example.ui.components.GlassCard
import com.example.ui.components.SonicTopBar
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.HealthEmerald
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.WarnAmber
import com.example.util.Formatters

@Composable
fun WorkflowGeneratorScreen(
    project: ProjectEntity?,
    prompts: List<WorkflowPromptEntity>,
    selectedProfile: String,
    selectedBuildType: String,
    isGitHubConnected: Boolean,
    onBack: () -> Unit,
    onProfileChange: (String) -> Unit,
    onBuildTypeChange: (String) -> Unit,
    onGenerate: (String, String, String) -> Unit,
    onSaveLocal: (String, String, String) -> Unit,
    onExportFile: (String, String) -> java.io.File,
    onCommitToGitHub: (String, String, String, String, String, String) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val active = prompts.firstOrNull()
    var tabIdx by remember { mutableIntStateOf(0) }
    var editableYaml by remember(active?.id) { mutableStateOf(active?.generatedYaml.orEmpty()) }
    var validationResult by remember(active?.id) { mutableStateOf<List<String>>(emptyList()) }
    var showCommitDialog by remember { mutableStateOf(false) }
    var commitMessage by remember { mutableStateOf("ci: update GitHub Actions APK build workflow") }

    LaunchedEffect(active?.id) {
        if (active != null) {
            editableYaml = active.generatedYaml
            validationResult = WorkflowGenerator.validateYaml(active.generatedYaml)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SonicTopBar(
            title = "Workflow Generator",
            subtitle = project?.appName ?: "Select a project",
            onBack = onBack
        )

        if (project == null) {
            LazyColumn(contentPadding = PaddingValues(16.dp)) {
                item {
                    EmptyWorkspaceState(
                        icon = Icons.Outlined.Verified,
                        title = "No project selected",
                        description = "Import and inspect an Android project to generate its exact GitHub workflow update prompt."
                    )
                }
            }
            return@Column
        }

        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                listOf("PHONE", "TABLET", "ANDROID_TV", "FOLDABLE", "CHROMEOS").forEach { prof ->
                    FilterChip(
                        selected = selectedProfile == prof,
                        onClick = { onProfileChange(prof) },
                        label = { Text(prof.replace("_", " ")) }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = selectedBuildType == "debug",
                    onClick = { onBuildTypeChange("debug") },
                    label = { Text("Debug APK") }
                )
                FilterChip(
                    selected = selectedBuildType == "release",
                    onClick = { onBuildTypeChange("release") },
                    label = { Text("Release APK") }
                )
                Spacer(modifier = Modifier.weight(1f))
                Button(
                    onClick = { onGenerate(project.id, selectedProfile, selectedBuildType) },
                    modifier = Modifier.testTag("workflow_generate_btn")
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(if (active == null) "Generate" else "Regenerate")
                }
            }
        }

        if (active == null) {
            LazyColumn(contentPadding = PaddingValues(16.dp)) {
                item {
                    GlassCard {
                        Text("Ready to generate", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Generates a tailored 20-section GitHub workflow update prompt and validated YAML strictly from ${project.appName}'s actual modules (${project.modulesCsv.ifBlank { ":app" }}), build system (${project.buildSystem}), JDK (${project.javaVersion}), and existing workflow.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            return@Column
        }

        ScrollableTabRow(selectedTabIndex = tabIdx, edgePadding = 12.dp) {
            listOf("Update Prompt", "YAML Editor", "Compare Diff", "Validation").forEachIndexed { idx, t ->
                Tab(selected = tabIdx == idx, onClick = { tabIdx = idx }, text = { Text(t) })
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = {
                            Formatters.copyToClipboard(context, "Workflow Prompt", active.promptMarkdown)
                            onNotify("20-section prompt copied to clipboard.")
                        },
                        modifier = Modifier.weight(1f).testTag("copy_prompt_btn")
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Copy Prompt")
                    }
                    OutlinedButton(
                        onClick = {
                            val file = onExportFile("${project.appName}_workflow_prompt.md", active.promptMarkdown)
                            Formatters.shareFile(context, file, "text/markdown", "Export Workflow Prompt")
                        },
                        modifier = Modifier.weight(1f).testTag("export_prompt_btn")
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Download")
                    }
                }
            }

            when (tabIdx) {
                0 -> {
                    item {
                        GlassCard {
                            Text(active.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                            Text("Target path: ${active.workflowPath}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = active.promptMarkdown,
                                style = MonoCodeStyle,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                1 -> {
                    item {
                        OutlinedTextField(
                            value = editableYaml,
                            onValueChange = { editableYaml = it },
                            label = { Text(active.workflowPath) },
                            textStyle = MonoCodeStyle,
                            modifier = Modifier.fillMaxWidth().height(340.dp).testTag("yaml_editor_input")
                        )
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    validationResult = WorkflowGenerator.validateYaml(editableYaml)
                                    val errs = validationResult.count { it.startsWith("ERROR:") }
                                    onNotify(if (errs == 0) "YAML passed syntax validation." else "$errs error(s) found in YAML.")
                                },
                                modifier = Modifier.weight(1f).testTag("validate_yaml_btn")
                            ) {
                                Icon(Icons.Outlined.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("Validate")
                            }
                            FilledTonalButton(
                                onClick = { onSaveLocal(project.id, active.workflowPath, editableYaml) },
                                modifier = Modifier.weight(1f).testTag("save_yaml_local_btn")
                            ) {
                                Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("Save Local")
                            }
                        }
                    }
                    item {
                        Button(
                            onClick = { showCommitDialog = true },
                            enabled = isGitHubConnected && project.githubOwner.isNotBlank() && project.githubRepo.isNotBlank(),
                            modifier = Modifier.fillMaxWidth().testTag("commit_yaml_github_btn")
                        ) {
                            Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(
                                if (!isGitHubConnected) "Connect GitHub to Commit"
                                else if (project.githubRepo.isBlank()) "Link GitHub Repo First"
                                else "Review & Commit to ${project.githubOwner}/${project.githubRepo}"
                            )
                        }
                    }
                }
                2 -> {
                    item {
                        GlassCard {
                            Text("Diff: Existing vs Generated Workflow", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = WorkflowGenerator.computeLineDiff(active.existingYaml, editableYaml),
                                style = MonoCodeStyle,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                3 -> {
                    item {
                        val findings = validationResult.ifEmpty { WorkflowGenerator.validateYaml(editableYaml) }
                        GlassCard {
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                Text("YAML Validation Report", style = MaterialTheme.typography.titleSmall)
                                StatusBadge(
                                    if (findings.none { it.startsWith("ERROR:") }) "VALID" else "ERRORS",
                                    if (findings.none { it.startsWith("ERROR:") }) HealthEmerald else ErrorCoral
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            if (findings.isEmpty()) {
                                Text("No errors or warnings detected. Uses spaces only, v4 actions, explicit permissions, and valid triggers.", style = MaterialTheme.typography.bodySmall, color = HealthEmerald)
                            } else {
                                findings.forEach { f ->
                                    Text(
                                        text = "• $f",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (f.startsWith("ERROR:")) ErrorCoral else WarnAmber,
                                        modifier = Modifier.padding(vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showCommitDialog && project != null && active != null) {
        AlertDialog(
            onDismissRequest = { showCommitDialog = false },
            title = { Text("Approve GitHub Commit") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "You are about to commit ${active.workflowPath} to ${project.githubOwner}/${project.githubRepo} (${project.githubBranch}).",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = commitMessage,
                        onValueChange = { commitMessage = it },
                        label = { Text("Commit message") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onCommitToGitHub(
                        project.githubOwner,
                        project.githubRepo,
                        project.githubBranch.ifBlank { "main" },
                        active.workflowPath,
                        editableYaml,
                        commitMessage
                    )
                    showCommitDialog = false
                }) { Text("Approve & Commit") }
            },
            dismissButton = {
                TextButton(onClick = { showCommitDialog = false }) { Text("Cancel") }
            }
        )
    }
}
