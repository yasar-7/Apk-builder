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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.BackupSnapshotEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.ProjectIssueEntity
import com.example.ui.components.EmptyWorkspaceState
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SonicTopBar
import com.example.ui.components.StatusBadge
import com.example.ui.components.severityColor
import com.example.ui.theme.HealthEmerald
import com.example.ui.theme.MonoCodeStyle
import com.example.util.Formatters

@Composable
fun AutoFixCentreScreen(
    project: ProjectEntity?,
    issues: List<ProjectIssueEntity>,
    backups: List<BackupSnapshotEntity>,
    onBack: () -> Unit,
    onApplyFix: (ProjectIssueEntity) -> Unit,
    onApplyAllSafe: (String) -> Unit,
    onRollback: (BackupSnapshotEntity) -> Unit
) {
    val fixable = issues.filter { it.status == "OPEN" && it.canAutoFix }
    val fixed = issues.filter { it.status == "FIXED" }

    Column(modifier = Modifier.fillMaxSize()) {
        SonicTopBar(
            title = "Auto Fix Centre",
            subtitle = "${fixable.size} safe fix(es) available • Backup before every edit",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (project != null && fixable.isNotEmpty()) {
                item {
                    Button(
                        onClick = { onApplyAllSafe(project.id) },
                        modifier = Modifier.fillMaxWidth().testTag("apply_all_safe_fixes_btn")
                    ) {
                        Icon(Icons.Outlined.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Backup & Apply All ${fixable.size} Safe Fixes")
                    }
                }
            }

            if (fixable.isEmpty()) {
                item {
                    EmptyWorkspaceState(
                        icon = Icons.Outlined.CheckCircle,
                        title = "No open auto-fixable issues",
                        description = "Run App Inspection after importing or editing a project to detect safe Gradle, manifest, or workflow repairs."
                    )
                }
            } else {
                items(fixable, key = { it.id }) { iss ->
                    GlassCard {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            Text(iss.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            StatusBadge(iss.severity, severityColor(iss.severity))
                        }
                        Text("${iss.filePath}:${iss.lineNumber}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Root cause: ${iss.rootCause}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (iss.proposedPatch.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Patch: ${iss.proposedPatch}", style = MonoCodeStyle, color = HealthEmerald)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(onClick = { onApplyFix(iss) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Backup & Apply Safe Fix")
                        }
                    }
                }
            }

            if (fixed.isNotEmpty()) {
                item { SectionHeader("Fixed & Verified (${fixed.size})") }
                items(fixed, key = { it.id }) { iss ->
                    GlassCard {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            Text(iss.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            StatusBadge("VERIFIED", HealthEmerald)
                        }
                        Text("${iss.filePath} • ${Formatters.shortDate(iss.verifiedAt)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            val recentSnaps = backups.filter { project == null || it.projectId == project.id }.take(5)
            if (recentSnaps.isNotEmpty()) {
                item { SectionHeader("Undo / Rollback Snapshots") }
                items(recentSnaps, key = { it.id }) { snap ->
                    GlassCard {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(snap.label, style = MaterialTheme.typography.titleSmall)
                                Text("${snap.changedFilesCsv} • ${Formatters.shortDate(snap.createdAt)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            OutlinedButton(onClick = { onRollback(snap) }) {
                                Icon(Icons.Outlined.Undo, contentDescription = "Rollback", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("Undo")
                            }
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
fun ErrorCentreScreen(
    issues: List<ProjectIssueEntity>,
    onBack: () -> Unit,
    onApplyFix: (ProjectIssueEntity) -> Unit,
    onAskAiExplain: (ProjectIssueEntity) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        SonicTopBar(
            title = "Error Explanation Centre",
            subtitle = "${issues.count { it.status == "OPEN" }} active • ${issues.size} total recorded",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (issues.isEmpty()) {
                item {
                    EmptyWorkspaceState(
                        icon = Icons.Outlined.ErrorOutline,
                        title = "Zero errors recorded",
                        description = "Every detected Gradle, manifest, XML, workflow, or security error appears here with root cause, impact, and exact fixes."
                    )
                }
            } else {
                items(issues, key = { it.id }) { iss ->
                    GlassCard {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            Text(iss.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            StatusBadge(
                                if (iss.status == "FIXED") "FIXED" else iss.severity,
                                if (iss.status == "FIXED") HealthEmerald else severityColor(iss.severity)
                            )
                        }
                        Text("${iss.category} • ${iss.filePath}${if (iss.lineNumber > 0) ":${iss.lineNumber}" else ""}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Message: ${iss.message}", style = MaterialTheme.typography.bodySmall)
                        Text("Root cause: ${iss.rootCause}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Why it occurred: ${iss.whyOccurred}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Impact: ${iss.impact}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Exact solution: ${iss.exactSolution}", style = MaterialTheme.typography.bodySmall, color = HealthEmerald)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (iss.canAutoFix && iss.status == "OPEN") {
                                Button(onClick = { onApplyFix(iss) }, modifier = Modifier.weight(1f)) {
                                    Text("Auto Fix")
                                }
                            }
                            FilledTonalButton(onClick = { onAskAiExplain(iss) }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("AI Explain")
                            }
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
