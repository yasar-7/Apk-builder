package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Science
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
import com.example.data.local.ImportHistoryEntity
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SonicTopBar
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.HealthEmerald
import com.example.ui.theme.SonicCyan
import com.example.util.Formatters

@Composable
fun ImportProjectScreen(
    importHistory: List<ImportHistoryEntity>,
    onBack: () -> Unit,
    onImportZip: (android.net.Uri) -> Unit,
    onImportFolder: (android.net.Uri) -> Unit,
    onOpenGitHubImport: () -> Unit,
    onLoadDiagnosticSample: () -> Unit
) {
    val zipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onImportZip(uri) }

    val folderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri -> if (uri != null) onImportFolder(uri) }

    Column(modifier = Modifier.fillMaxSize()) {
        SonicTopBar(
            title = "Import Project",
            subtitle = "SAF zero-permission ZIP, Folder & GitHub import",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Outlined.FolderZip, contentDescription = null, tint = SonicCyan, modifier = Modifier.size(26.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Android Studio ZIP Project", style = MaterialTheme.typography.titleMedium)
                            Text("Supports Kotlin/Java, Groovy & Kotlin DSL, multi-module archives with Zip-Slip protection.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { zipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*")) },
                        modifier = Modifier.fillMaxWidth().testTag("import_zip_btn")
                    ) {
                        Text("Select Project ZIP")
                    }
                }
            }

            item {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Outlined.FolderOpen, contentDescription = null, tint = HealthEmerald, modifier = Modifier.size(26.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Extracted Folder (SAF)", style = MaterialTheme.typography.titleMedium)
                            Text("Auto-detects the true project root rather than assuming the top folder. Skips build/ and .gradle/ to save RAM.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    FilledTonalButton(
                        onClick = { folderLauncher.launch(null) },
                        modifier = Modifier.fillMaxWidth().testTag("import_folder_btn")
                    ) {
                        Text("Select Project Folder")
                    }
                }
            }

            item {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Outlined.CloudDownload, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(26.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("GitHub Repository Import", style = MaterialTheme.typography.titleMedium)
                            Text("Download and inspect any accessible public or private GitHub repo directly.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onOpenGitHubImport,
                        modifier = Modifier.fillMaxWidth().testTag("import_github_btn")
                    ) {
                        Text("Browse GitHub Repositories")
                    }
                }
            }

            item {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Outlined.Science, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Optional Diagnostic Sample", style = MaterialTheme.typography.titleSmall)
                            Text("Creates a real multi-file Android Kotlin DSL project locally with real lint/manifest/workflow issues to test inspection and auto-fix. Never added automatically.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onLoadDiagnosticSample,
                        modifier = Modifier.fillMaxWidth().testTag("load_sample_btn")
                    ) {
                        Text("Load Sample Diagnostic Workspace")
                    }
                }
            }

            item { SectionHeader(title = "Import History (${importHistory.size})") }
            if (importHistory.isEmpty()) {
                item {
                    Text(
                        "No imports recorded yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(importHistory, key = { it.id }) { h ->
                    GlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(h.sourceName, style = MaterialTheme.typography.titleSmall)
                                Text("${h.sourceType} • ${Formatters.shortDate(h.importedAt)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StatusBadge(h.status, if (h.status == "SUCCESS") HealthEmerald else ErrorCoral)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(h.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
