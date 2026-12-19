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
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.InspectionReportEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.ProjectIssueEntity
import com.example.engine.DeviceProfileCompatibility
import com.example.ui.components.EmptyWorkspaceState
import com.example.ui.components.GlassCard
import com.example.ui.components.SonicTopBar
import com.example.ui.components.StatusBadge
import com.example.ui.components.healthColor
import com.example.ui.components.severityColor
import com.example.ui.theme.HealthEmerald
import com.example.ui.theme.SonicCyan
import com.example.ui.theme.WarnAmber
import com.example.util.Formatters

@Composable
fun InspectionScreen(
    project: ProjectEntity?,
    report: InspectionReportEntity?,
    issues: List<ProjectIssueEntity>,
    compatibility: List<DeviceProfileCompatibility>,
    onBack: () -> Unit,
    onReInspect: (String) -> Unit,
    onOpenWorkflowPromptGenerator: (String) -> Unit,
    onOpenAutoFix: () -> Unit,
    onOpenFileEditor: () -> Unit,
    onOpenImport: () -> Unit
) {
    var tabIdx by remember { mutableIntStateOf(0) }
    val tabs = listOf("Overview", "Manifest", "Build & Files", "Issues (${issues.count { it.status == "OPEN" }})", "Devices")

    Column(modifier = Modifier.fillMaxSize()) {
        SonicTopBar(
            title = project?.appName ?: "App Inspection",
            subtitle = project?.applicationId?.ifBlank { project.buildSystem } ?: "Select or import a project",
            onBack = onBack,
            actions = {
                if (project != null) {
                    IconButton(onClick = { onReInspect(project.id) }, modifier = Modifier.testTag("reinspect_btn")) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Re-inspect project", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        )

        if (project == null) {
            LazyColumn(contentPadding = PaddingValues(16.dp)) {
                item {
                    EmptyWorkspaceState(
                        icon = Icons.Outlined.Search,
                        title = "No project selected",
                        description = "Import an Android project to generate a complete real source inspection report."
                    ) {
                        Button(onClick = onOpenImport) { Text("Import Project") }
                    }
                }
            }
            return@Column
        }

        // Critical CTA: GENERATE GITHUB WORKFLOW UPDATE PROMPT
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = SonicCyan.copy(alpha = 0.6f)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Health ${project.healthScore}/100 • ${report?.buildReadiness ?: "Inspecting"}", style = MaterialTheme.typography.titleSmall, color = healthColor(project.healthScore))
                    Text("Last inspected: ${Formatters.dateTime(project.lastInspectionAt)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusBadge(project.workflowStatus, if (project.workflowStatus == "Valid") HealthEmerald else WarnAmber)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = { onOpenWorkflowPromptGenerator(project.id) },
                modifier = Modifier.fillMaxWidth().testTag("generate_workflow_prompt_cta")
            ) {
                Icon(Icons.Outlined.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text("GENERATE GITHUB WORKFLOW UPDATE PROMPT")
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onOpenAutoFix, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(4.dp))
                    Text("Auto-Fix")
                }
                FilledTonalButton(onClick = onOpenFileEditor, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(4.dp))
                    Text("Browse Files")
                }
            }
        }

        ScrollableTabRow(selectedTabIndex = tabIdx, edgePadding = 12.dp) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = tabIdx == idx,
                    onClick = { tabIdx = idx },
                    text = { Text(title, maxLines = 1) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (tabIdx) {
                0 -> {
                    item {
                        InfoCard("Project Summary", report?.summary ?: "No report yet.")
                    }
                    item {
                        InfoCard("Architecture & Features", "Architecture: ${report?.architecture}\n\nDetected Features:\n${report?.existingFeatures}")
                    }
                    item {
                        InfoCard("Workflow Analysis", report?.workflowAnalysis ?: "Not inspected.")
                    }
                    item {
                        InfoCard("Missing Configuration", report?.missingConfig ?: "None.")
                    }
                    item {
                        InfoCard("Suggested Improvements", report?.suggestions ?: "None.")
                    }
                    item {
                        InfoCard("Existing Limitations", report?.limitations ?: "None.")
                    }
                }
                1 -> {
                    item {
                        InfoCard("Components", report?.componentsSummary ?: "No manifest parsed.")
                    }
                    item {
                        InfoCard("Permissions Declared", report?.permissionsList ?: "None declared.")
                    }
                    item {
                        InfoCard("Signing & Security", "${report?.signingSummary}\nHardcoded Secret Findings: ${report?.securityIssuesCount ?: 0}")
                    }
                }
                2 -> {
                    item {
                        InfoCard(
                            "Gradle & SDK Matrix",
                            buildString {
                                appendLine("Build System: ${project.buildSystem}")
                                appendLine("Modules: ${project.modulesCsv.ifBlank { ":app" }}")
                                appendLine("Application ID: ${project.applicationId}")
                                appendLine("Package Name: ${project.packageName}")
                                appendLine("Version: ${project.versionName} (${project.versionCode})")
                                appendLine("SDK: min ${project.minSdk} / target ${project.targetSdk} / compile ${project.compileSdk}")
                                appendLine("AGP: ${project.agpVersion} | Gradle: ${project.gradleVersion}")
                                appendLine("Kotlin: ${project.kotlinVersion} | Java: ${project.javaVersion}")
                                appendLine("Variants: ${report?.buildVariants}")
                                appendLine("Version Catalog: ${if (report?.hasVersionCatalog == true) "Yes" else "No"}")
                                appendLine("ProGuard/R8: ${if (report?.hasProGuard == true) "Present" else "Missing"}")
                                appendLine("NDK / Native: ${if (report?.hasNdk == true) "Detected" else "None"}")
                            }.trimEnd()
                        )
                    }
                    item {
                        InfoCard(
                            "Source & Resource Inventory",
                            "Kotlin files: ${report?.fileCountKotlin}\nJava files: ${report?.fileCountJava}\nXML files: ${report?.fileCountXml}\nAssets: ${report?.fileCountAssets}\nTest files: ${report?.fileCountTests}\n${report?.resourceStats}"
                        )
                    }
                    item {
                        InfoCard("Dependency Health", report?.dependencyHealth ?: "Standard")
                    }
                }
                3 -> {
                    if (issues.isEmpty()) {
                        item { InfoCard("Clean Inspection", "No structural, manifest, workflow, or secret issues detected.") }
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
                                Text("${iss.filePath}${if (iss.lineNumber > 0) ":${iss.lineNumber}" else ""}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(iss.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("Fix: ${iss.exactSolution}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
                4 -> {
                    items(compatibility, key = { it.profileKey }) { c ->
                        GlassCard {
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(c.title, style = MaterialTheme.typography.titleSmall)
                                    Text(c.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                StatusBadge(if (c.isSupported) "SUPPORTED" else "ADAPT", if (c.isSupported) HealthEmerald else WarnAmber)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Build: ${c.buildCompat} • Install: ${c.installCompat} • Runtime: ${c.runtimeCompat} • UI: ${c.uiCompat}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun InfoCard(title: String, body: String) {
    GlassCard {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.height(6.dp))
        Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
    }
}
