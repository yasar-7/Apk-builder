package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.local.ProjectEntity
import com.example.security.GitHubSessionMetadata
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SonicTopBar
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.HealthEmerald
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.SonicCyan
import com.example.ui.theme.WarnAmber
import com.example.ui.viewmodel.AutoBuildUiState
import com.example.util.Formatters
import java.io.File

@Composable
fun BuildStudioScreen(
    project: ProjectEntity?,
    selectedProfile: String,
    selectedBuildType: String,
    ghSession: GitHubSessionMetadata,
    ghError: String?,
    ghLoading: Boolean,
    autoBuildState: AutoBuildUiState,
    onProfileChange: (String) -> Unit,
    onBuildTypeChange: (String) -> Unit,
    onTogglePublicRepo: (Boolean) -> Unit,
    onConnectGitHub: (String, String) -> Unit,
    onUploadZipAndBuild: (Uri, String, String) -> Unit,
    onStartAutoBuild: (ProjectEntity, String, String) -> Unit,
    onCancelAutoBuild: () -> Unit,
    onAskAiToFix: (String) -> Unit,
    onOpenGitHub: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenApks: () -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    var tokenDraft by remember { mutableStateOf("") }
    var showTokenBox by remember { mutableStateOf(!ghSession.isConnected) }

    val zipBuildLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onUploadZipAndBuild(uri, selectedBuildType, selectedProfile)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SonicTopBar(
            title = "Build APK Studio",
            subtitle = "Upload ZIP → Auto-Fix → Cloud Build → Verified APK"
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // STEP 1: Direct ZIP Upload right inside Build Studio
            item {
                GlassCard(borderColor = SonicCyan.copy(alpha = 0.55f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Outlined.FolderZip, contentDescription = null, tint = SonicCyan, modifier = Modifier.size(26.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("1. Upload Project ZIP (Any AI or Android Studio)", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Pick your Android ZIP and the app runs inspection, safe fixes, workflow setup, and APK build automatically step by step.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { zipBuildLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*")) },
                        enabled = !autoBuildState.isRunning,
                        modifier = Modifier.fillMaxWidth().testTag("upload_zip_and_build_btn"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Upload ZIP & Build APK")
                    }
                    if (project != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "Or build current workspace: ${project.appName} (${project.applicationId.ifBlank { project.buildSystem }})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // STEP 2: Target Options
            item {
                GlassCard {
                    Text("2. Target Device & APK Type", style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("PHONE", "TABLET", "FOLDABLE", "ANDROID_TV", "CHROMEOS").forEach { prof ->
                            FilterChip(
                                selected = selectedProfile == prof,
                                onClick = { onProfileChange(prof) },
                                label = { Text(prof.replace("_", " ")) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = selectedBuildType == "debug",
                            onClick = { onBuildTypeChange("debug") },
                            label = { Text("Debug APK (Fastest)") }
                        )
                        FilterChip(
                            selected = selectedBuildType == "release",
                            onClick = { onBuildTypeChange("release") },
                            label = { Text("Release APK") }
                        )
                    }
                }
            }

            // STEP 3: Simple Inline GitHub Cloud Engine Setup (no screen switching!)
            item {
                GlassCard(
                    borderColor = if (ghSession.isConnected) HealthEmerald.copy(alpha = 0.55f) else WarnAmber.copy(alpha = 0.45f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("3. Cloud APK Compiler (GitHub Actions)", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (ghSession.isConnected) "Connected as @${ghSession.username} — ready to auto-upload & compile!"
                                else "Optional for ZIP export, required for automatic cloud APK compilation.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusBadge(
                            if (ghSession.isConnected) "READY" else "OPTIONAL",
                            if (ghSession.isConnected) HealthEmerald else WarnAmber
                        )
                    }

                    if (ghSession.isConnected) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Create Public Repo (Free Unlimited Minutes)", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    if (autoBuildState.createPublicRepo) "Public: unlimited free runner minutes (code visible on GitHub)"
                                    else "Private: keeps code private (uses monthly free-tier minutes)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(autoBuildState.createPublicRepo, onTogglePublicRepo)
                        }
                    } else {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "On a 4 GB RAM phone without root, full Gradle compilation runs on GitHub's free Linux cloud runners. Connect once in 30 seconds:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val url = "https://github.com/settings/tokens/new?description=Sonic+AI+APK+Builder&scopes=repo,workflow"
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("Get Token")
                            }
                            FilledTonalButton(
                                onClick = { showTokenBox = !showTokenBox },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (showTokenBox) "Hide Box" else "Paste Token")
                            }
                        }
                        if (showTokenBox) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = tokenDraft,
                                onValueChange = { tokenDraft = it },
                                label = { Text("Paste GitHub Token (ghp_...)") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth().testTag("inline_github_token_input")
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Button(
                                onClick = {
                                    onConnectGitHub(tokenDraft, "90 days")
                                    tokenDraft = ""
                                },
                                enabled = tokenDraft.isNotBlank() && !ghLoading,
                                modifier = Modifier.fillMaxWidth().testTag("inline_github_connect_btn")
                            ) {
                                if (ghLoading) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("Verifying token...")
                                } else {
                                    Text("Connect GitHub (Encrypted)")
                                }
                            }
                            ghError?.let { err ->
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(err, style = MaterialTheme.typography.bodySmall, color = ErrorCoral)
                            }
                        }
                    }
                }
            }

            // BIG Automatic Build Button
            if (project != null) {
                item {
                    if (autoBuildState.isRunning) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            OutlinedButton(
                                onClick = onCancelAutoBuild,
                                modifier = Modifier.fillMaxWidth().testTag("cancel_auto_build_btn")
                            ) {
                                Icon(Icons.Outlined.Stop, contentDescription = null, tint = ErrorCoral, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Cancel Running Pipeline", color = ErrorCoral)
                            }
                        }
                    } else {
                        Button(
                            onClick = { onStartAutoBuild(project, selectedBuildType, selectedProfile) },
                            modifier = Modifier.fillMaxWidth().height(54.dp).testTag("start_auto_build_btn")
                        ) {
                            Icon(Icons.Outlined.RocketLaunch, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(
                                if (ghSession.isConnected) "BUILD APK AUTOMATICALLY (CLOUD)"
                                else "PREPARE & PACKAGE BUILD-READY ZIP"
                            )
                        }
                    }
                }
            }

            // Live Step-by-Step Progress
            if (autoBuildState.steps.isNotEmpty()) {
                item {
                    SectionHeader(title = "Automatic Step-by-Step Progress")
                    if (autoBuildState.statusHeadline.isNotBlank()) {
                        Text(
                            text = autoBuildState.statusHeadline,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                items(autoBuildState.steps, key = { it.index }) { step ->
                    val statusColor = when (step.status) {
                        "DONE" -> HealthEmerald
                        "FAILED" -> ErrorCoral
                        "RUNNING" -> SonicCyan
                        "SKIPPED" -> WarnAmber
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    GlassCard(
                        borderColor = if (step.status == "RUNNING" || step.status == "FAILED") statusColor.copy(alpha = 0.6f)
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                    ) {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    when (step.status) {
                                        "DONE" -> Icons.Outlined.CheckCircle
                                        "FAILED" -> Icons.Outlined.ErrorOutline
                                        "SKIPPED" -> Icons.Outlined.SkipNext
                                        else -> Icons.Outlined.Schedule
                                    },
                                    contentDescription = step.status,
                                    tint = statusColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text("${step.index}. ${step.title}", style = MaterialTheme.typography.titleSmall)
                                    if (step.detail.isNotBlank()) {
                                        Text(step.detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            StatusBadge(step.status, statusColor)
                        }
                    }
                }
            }

            // Verified Built APK Output Card!
            autoBuildState.builtApk?.let { apk ->
                item {
                    GlassCard(borderColor = HealthEmerald.copy(alpha = 0.8f)) {
                        Text("Verified APK Ready!", style = MaterialTheme.typography.titleLarge, color = HealthEmerald)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(apk.fileName, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Package: ${apk.packageName} • Version: ${apk.versionName} (${apk.versionCode})\nSize: ${Formatters.bytes(apk.sizeBytes)} • Signing: ${apk.signingStatus}\nABIs: ${apk.abis.joinToString(", ")}\nSHA-256: ${apk.sha256.take(24)}…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = {
                                Formatters.shareFile(
                                    context,
                                    File(apk.absolutePath),
                                    "application/vnd.android.package-archive",
                                    "Share / Install Verified APK"
                                )
                            },
                            modifier = Modifier.fillMaxWidth().testTag("share_built_apk_btn")
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Share / Export APK")
                        }
                    }
                }
            }

            // Build-Ready Fixed ZIP Output (works even without GitHub!)
            autoBuildState.readyZipPath?.let { zipPath ->
                val zipFile = File(zipPath)
                if (zipFile.exists()) {
                    item {
                        GlassCard(borderColor = SonicCyan.copy(alpha = 0.55f)) {
                            Text("Build-Ready Fixed ZIP Packaged", style = MaterialTheme.typography.titleSmall, color = SonicCyan)
                            Text(
                                "Contains your auto-fixes, validated ${autoBuildState.generatedWorkflowPath}, and build guide — ready to upload to GitHub or open in Android Studio.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(
                                    onClick = {
                                        Formatters.shareFile(context, zipFile, "application/zip", "Share Build-Ready ZIP")
                                    },
                                    modifier = Modifier.weight(1f).testTag("share_ready_zip_btn")
                                ) {
                                    Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text("Export ZIP")
                                }
                                autoBuildState.generatedWorkflowYaml?.let { yaml ->
                                    OutlinedButton(
                                        onClick = {
                                            Formatters.copyToClipboard(context, "Workflow YAML", yaml)
                                            onNotify("Workflow YAML copied to clipboard.")
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text("Copy YAML")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Run Link & Error Details
            if (!autoBuildState.runHtmlUrl.isNullOrBlank()) {
                item {
                    OutlinedButton(
                        onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(autoBuildState.runHtmlUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Open Live Run on GitHub")
                    }
                }
            }

            autoBuildState.errorDetail?.let { err ->
                item {
                    GlassCard(borderColor = ErrorCoral.copy(alpha = 0.65f)) {
                        Text("Build Log / Error Details", style = MaterialTheme.typography.titleSmall, color = ErrorCoral)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(err, style = MonoCodeStyle, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(modifier = Modifier.height(8.dp))
                        FilledTonalButton(
                            onClick = { onAskAiToFix("My APK build failed with this exact log/error. Explain the root cause and give the exact fix:\n$err") },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Ask AI Assistant to Fix This Error")
                        }
                    }
                }
            }

            // Quick utility links
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = onOpenGitHub, modifier = Modifier.weight(1f)) {
                        Text("GitHub Runs")
                    }
                    FilledTonalButton(onClick = onOpenHistory, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.History, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("History")
                    }
                    FilledTonalButton(onClick = onOpenApks, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Inventory2, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("APKs")
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
