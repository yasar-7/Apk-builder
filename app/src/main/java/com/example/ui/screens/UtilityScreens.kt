package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.local.BackupSnapshotEntity
import com.example.data.local.InspectionReportEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.ProjectIssueEntity
import com.example.security.GitHubSessionMetadata
import com.example.ui.components.EmptyWorkspaceState
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SonicTopBar
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.HealthEmerald
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.WarnAmber
import com.example.ui.theme.WorkspaceThemePreset
import com.example.util.Formatters
import java.io.File
import kotlin.math.roundToInt

@Composable
fun SecurityCentreScreen(
    session: GitHubSessionMetadata,
    issues: List<ProjectIssueEntity>,
    requireUploadApproval: Boolean,
    onRequireUploadApprovalChange: (Boolean) -> Unit,
    onDisconnectGitHub: () -> Unit,
    onOpenGitHubAuth: () -> Unit,
    onBack: () -> Unit
) {
    val secretIssues = issues.filter { it.category == "Security" }

    Column(modifier = Modifier.fillMaxSize()) {
        SonicTopBar("Security Centre", "Keystore vault, secret scanner & log sanitizer", onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                GlassCard {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text("GitHub Token Vault", style = MaterialTheme.typography.titleMedium)
                        StatusBadge(if (session.isConnected) "KEYSTORE AES-256" else "DISCONNECTED", if (session.isConnected) HealthEmerald else WarnAmber)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        if (session.isConnected) "Signed in as @${session.username}\nScopes: ${session.scopes}\nSaved: ${Formatters.dateTime(session.savedAtMs)}"
                        else "No GitHub credentials stored on device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    if (session.isConnected) {
                        OutlinedButton(onClick = onDisconnectGitHub, modifier = Modifier.fillMaxWidth()) {
                            Text("Revoke & Clear Local Token", color = ErrorCoral)
                        }
                    } else {
                        Button(onClick = onOpenGitHubAuth, modifier = Modifier.fillMaxWidth()) {
                            Text("Connect GitHub Securely")
                        }
                    }
                }
            }
            item {
                GlassCard {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Require Approval Before Upload / Dispatch", style = MaterialTheme.typography.titleSmall)
                            Text("Prevents accidental commits or private repo actions.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(requireUploadApproval, onRequireUploadApprovalChange)
                    }
                }
            }
            item { SectionHeader("Secret Scanner Findings (${secretIssues.size})") }
            if (secretIssues.isEmpty()) {
                item {
                    GlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Security, contentDescription = null, tint = HealthEmerald)
                            Text("No hardcoded tokens, private keys, or signing passwords detected.", style = MaterialTheme.typography.bodySmall, color = HealthEmerald)
                        }
                    }
                }
            } else {
                items(secretIssues, key = { it.id }) { s ->
                    GlassCard(borderColor = ErrorCoral.copy(0.6f)) {
                        Text(s.title, style = MaterialTheme.typography.titleSmall, color = ErrorCoral)
                        Text("${s.filePath}:${s.lineNumber}", style = MaterialTheme.typography.labelSmall)
                        Text(s.exactSolution, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item {
                GlassCard {
                    Text("Backup & Log Protections", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Text("• Encrypted token prefs excluded from Android Auto Backup.\n• All GitHub logs pass through regex secret redaction.\n• Workspace JSON exports never include credentials.\n• Cleartext HTTP disabled in AndroidManifest.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
fun PermissionCentreScreen(
    isOnline: Boolean,
    isGitHubConnected: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var notifGranted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else true
        )
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notifGranted = granted
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SonicTopBar("Permission Centre", "Actual live status — least privilege design", onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                PermCard("Internet & Network State", "Install-time normal permissions for GitHub API & AI Logic.", if (isOnline) "ONLINE" else "OFFLINE", isOnline)
            }
            item {
                PermCard("Storage Access Framework (SAF)", "Zero-permission scoped picker replaces broad READ_EXTERNAL_STORAGE.", "ACTIVE (NO BROAD PERM)", true)
            }
            item {
                GlassCard {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Notifications (Android 13+)", style = MaterialTheme.typography.titleSmall)
                            Text("Optional alerts for cloud build completions.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StatusBadge(if (notifGranted) "GRANTED" else "NOT GRANTED", if (notifGranted) HealthEmerald else WarnAmber)
                    }
                    if (!notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Request Notification Permission")
                        }
                    }
                }
            }
            item {
                PermCard("GitHub Cloud Access", "Fine-grained PAT scoped by user (Contents, Actions, Workflows).", if (isGitHubConnected) "AUTHORIZED" else "NOT CONNECTED", isGitHubConnected)
            }
            item {
                PermCard("Shizuku / Root", "Not required for inspection, editing, workflow gen, or cloud APK building.", "NOT REQUIRED", true)
            }
        }
    }
}

@Composable
private fun PermCard(title: String, desc: String, status: String, ok: Boolean) {
    GlassCard {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            StatusBadge(status, if (ok) HealthEmerald else WarnAmber)
        }
    }
}

@Composable
fun BackupRestoreScreen(
    backups: List<BackupSnapshotEntity>,
    onBack: () -> Unit,
    onExportJson: ((File) -> Unit) -> Unit,
    onRestoreSnapshot: (BackupSnapshotEntity) -> Unit
) {
    val context = LocalContext.current

    Column(modifier = Modifier.fillMaxSize()) {
        SonicTopBar("Backup & Restore", "Snapshots, rollback & secret-free JSON export", onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Button(
                    onClick = {
                        onExportJson { file ->
                            Formatters.shareFile(context, file, "application/json", "Export Workspace Backup")
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("export_backup_json_btn")
                ) {
                    Icon(Icons.Outlined.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Export Workspace Backup (JSON, No Secrets)")
                }
            }
            item { SectionHeader("File Modification Snapshots (${backups.size})") }
            if (backups.isEmpty()) {
                item {
                    EmptyWorkspaceState(
                        icon = Icons.Outlined.Backup,
                        title = "No snapshots yet",
                        description = "Every Auto-Fix, workflow save, or manual file edit automatically records a restorable backup snapshot."
                    )
                }
            } else {
                items(backups, key = { it.id }) { snap ->
                    GlassCard {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(snap.label, style = MaterialTheme.typography.titleSmall)
                                Text(snap.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("${snap.changedFilesCsv} • ${Formatters.bytes(snap.sizeBytes)} • ${Formatters.shortDate(snap.createdAt)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            OutlinedButton(onClick = { onRestoreSnapshot(snap) }) {
                                Icon(Icons.Outlined.Undo, contentDescription = "Restore", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("Restore")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    isDeveloperMode: Boolean,
    lowRamMode: Boolean,
    requireUploadApproval: Boolean,
    maxRetries: Int,
    themePreset: WorkspaceThemePreset,
    onDeveloperModeChange: (Boolean) -> Unit,
    onLowRamModeChange: (Boolean) -> Unit,
    onRequireApprovalChange: (Boolean) -> Unit,
    onMaxRetriesChange: (Int) -> Unit,
    onThemePresetChange: (WorkspaceThemePreset) -> Unit,
    onBack: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        SonicTopBar("Settings", "Workspace mode, low-RAM & theme preferences", onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                GlassCard {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(if (isDeveloperMode) "Developer Mode" else "Beginner Mode", style = MaterialTheme.typography.titleMedium)
                            Text("Switch freely without losing workspace settings.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(isDeveloperMode, onDeveloperModeChange, modifier = Modifier.testTag("dev_mode_switch"))
                    }
                }
            }
            item {
                GlassCard {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Low-RAM Optimization (4 GB)", style = MaterialTheme.typography.titleSmall)
                            Text("Tuned for Realme 8 5G (Android 13). Skips build caches & uses streaming IO.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(lowRamMode, onLowRamModeChange)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Require Upload/Dispatch Approval", style = MaterialTheme.typography.titleSmall)
                            Text("Always prompt before committing or dispatching CI.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(requireUploadApproval, onRequireApprovalChange)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Controlled Cloud Retry Limit: $maxRetries", style = MaterialTheme.typography.titleSmall)
                    Slider(value = maxRetries.toFloat(), onValueChange = { onMaxRetriesChange(it.roundToInt()) }, valueRange = 0f..5f, steps = 4)
                }
            }
            item {
                GlassCard {
                    Text("Workspace Dark Theme Preset", style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WorkspaceThemePreset.entries.forEach { preset ->
                            FilterChip(
                                selected = themePreset == preset,
                                onClick = { onThemePresetChange(preset) },
                                label = { Text(preset.displayName) }
                            )
                        }
                    }
                }
            }
            item {
                GlassCard {
                    Text("About Sonic AI APK Builder", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Text("Version 1.0 • Independent studio workspace.\nUses local Room storage for offline inspection, Android Keystore AES-256-GCM for GitHub tokens, real GitHub Actions for cloud APK builds, and Firebase AI Logic for grounded assistance.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
fun ModificationStudioScreen(
    project: ProjectEntity?,
    report: InspectionReportEntity?,
    onBack: () -> Unit,
    onSendModificationRequestToAi: (String) -> Unit,
    onOpenFileEditor: () -> Unit
) {
    var goalText by remember { mutableStateOf("Improve the UI polish with dark glass cards and smoother transitions while preserving all existing features, package name, database, and signing config.") }

    Column(modifier = Modifier.fillMaxSize()) {
        SonicTopBar("App Modification Studio", "Preserve identity, data & features safely", onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (project == null) {
                item {
                    EmptyWorkspaceState(
                        icon = Icons.Outlined.AutoAwesome,
                        title = "Select an existing project",
                        description = "Import an existing Android project first to inspect its identity, database, and features before modifying it."
                    )
                }
            } else {
                item {
                    GlassCard {
                        Text("Preserved Identity Checklist", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "• App Name: ${project.appName}\n• Application ID: ${project.applicationId}\n• Package: ${project.packageName}\n• Architecture: ${report?.architecture}\n• Existing Features: ${report?.existingFeatures}\n• Signing: ${report?.signingSummary}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                item {
                    GlassCard {
                        OutlinedTextField(
                            value = goalText,
                            onValueChange = { goalText = it },
                            label = { Text("Requested Changes") },
                            modifier = Modifier.fillMaxWidth().height(140.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = {
                                onSendModificationRequestToAi(
                                    "Plan safe modifications for ${project.appName} (${project.applicationId}). Preserve all existing features, package name, database, permissions, and signing configs. Requested change: $goalText"
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Generate Safe Modification Plan (AI)")
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        FilledTonalButton(onClick = onOpenFileEditor, modifier = Modifier.fillMaxWidth()) {
                            Text("Open Direct Source File Editor")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FileEditorScreen(
    project: ProjectEntity?,
    onLoadFiles: suspend (ProjectEntity) -> List<File>,
    onSaveFile: (ProjectEntity, String, String) -> Unit,
    onBack: () -> Unit
) {
    var files by remember { mutableStateOf<List<File>>(emptyList()) }
    var selectedFile by remember { mutableStateOf<File?>(null) }
    var editorText by remember { mutableStateOf("") }

    LaunchedEffect(project?.id) {
        if (project != null) {
            files = onLoadFiles(project)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SonicTopBar(
            title = selectedFile?.name ?: "Project Files",
            subtitle = project?.appName ?: "Select a project",
            onBack = {
                if (selectedFile != null) selectedFile = null else onBack()
            },
            actions = {
                if (selectedFile != null && project != null) {
                    val rel = selectedFile!!.absolutePath.removePrefix(project.rootPath).trimStart('/')
                    FilledTonalButton(onClick = { onSaveFile(project, rel, editorText) }) {
                        Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Save")
                    }
                }
            }
        )

        if (project == null) {
            LazyColumn(contentPadding = PaddingValues(16.dp)) {
                item { EmptyWorkspaceState(Icons.Outlined.Save, "No project selected", "Import a project to browse and edit real source files.") }
            }
        } else if (selectedFile == null) {
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(files, key = { it.absolutePath }) { f ->
                    val rel = f.absolutePath.removePrefix(project.rootPath).trimStart('/')
                    GlassCard(onClick = {
                        selectedFile = f
                        editorText = try { f.readText() } catch (e: Exception) { "Error reading file: ${e.message}" }
                    }) {
                        Text(rel, style = MonoCodeStyle, color = MaterialTheme.colorScheme.onSurface)
                        Text(Formatters.bytes(f.length()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else {
            OutlinedTextField(
                value = editorText,
                onValueChange = { editorText = it },
                textStyle = MonoCodeStyle,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
