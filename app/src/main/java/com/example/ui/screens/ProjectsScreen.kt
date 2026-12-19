package com.example.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ProjectEntity
import com.example.ui.components.EmptyWorkspaceState
import com.example.ui.components.GlassCard
import com.example.ui.components.SonicTopBar
import com.example.ui.components.StatusBadge
import com.example.ui.components.healthColor
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.HealthEmerald
import com.example.ui.theme.WarnAmber
import com.example.util.Formatters

@Composable
fun ProjectsScreen(
    projects: List<ProjectEntity>,
    onImportClick: () -> Unit,
    onInspectProject: (String) -> Unit,
    onGenerateWorkflow: (String) -> Unit,
    onDeleteProject: (ProjectEntity) -> Unit
) {
    var pendingDelete by remember { mutableStateOf<ProjectEntity?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        SonicTopBar(
            title = "My Projects",
            subtitle = "${projects.size} independent workspace(s)",
            actions = {
                IconButton(
                    onClick = onImportClick,
                    modifier = Modifier.testTag("projects_import_icon")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "Import Android Project", tint = MaterialTheme.colorScheme.primary)
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (projects.isEmpty()) {
                item {
                    EmptyWorkspaceState(
                        icon = Icons.Outlined.FolderOpen,
                        title = "No saved project workspaces",
                        description = "Import an Android Studio ZIP, extracted project folder, or GitHub repository. Each app gets its own isolated workspace."
                    ) {
                        Button(onClick = onImportClick, modifier = Modifier.testTag("projects_empty_import_btn")) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Import Project")
                        }
                    }
                }
            } else {
                items(projects, key = { it.id }) { p ->
                    GlassCard(
                        onClick = { onInspectProject(p.id) },
                        modifier = Modifier.testTag("project_card_${p.id.take(6)}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(p.appName, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    p.applicationId.ifBlank { p.packageName.ifBlank { "Package not detected" } },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                StatusBadge(label = "Health ${p.healthScore}", color = healthColor(p.healthScore))
                                IconButton(onClick = { pendingDelete = p }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Delete project", tint = ErrorCoral.copy(alpha = 0.85f))
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        MetaRow("Project", "${p.name} • ${p.projectType}")
                        MetaRow("Size / Files", "${Formatters.bytes(p.totalSizeBytes)} • ${p.fileCount} files")
                        MetaRow("Version", if (p.versionName.isNotBlank()) "${p.versionName} (${p.versionCode})" else "Not specified")
                        MetaRow("Last Inspection", Formatters.shortDate(p.lastInspectionAt))
                        MetaRow("Last Build", "${p.lastBuildStatus} • ${Formatters.shortDate(p.lastBuildAt)}")
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusBadge(
                                label = if (p.githubRepo.isNotBlank()) "GitHub: ${p.githubRepo}" else "GitHub: Unlinked",
                                color = if (p.githubRepo.isNotBlank()) HealthEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            StatusBadge(
                                label = "CI: ${p.workflowStatus}",
                                color = when (p.workflowStatus) {
                                    "Valid" -> HealthEmerald
                                    "Missing" -> WarnAmber
                                    else -> ErrorCoral
                                }
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onInspectProject(p.id) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("Inspect")
                            }
                            FilledTonalButton(
                                onClick = { onGenerateWorkflow(p.id) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("Workflow")
                            }
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete workspace?") },
            text = { Text("Remove '${target.appName}', its extracted local files, reports, and backups from this device?") },
            confirmButton = {
                TextButton(onClick = { onDeleteProject(target); pendingDelete = null }) {
                    Text("Delete", color = ErrorCoral)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun MetaRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 12.dp)
        )
    }
}
