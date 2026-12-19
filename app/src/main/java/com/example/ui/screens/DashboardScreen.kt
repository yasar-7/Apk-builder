package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.BuildRecordEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.ProjectIssueEntity
import com.example.ui.components.EmptyWorkspaceState
import com.example.ui.components.GlassCard
import com.example.ui.components.QuickTile
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.components.healthColor
import com.example.ui.components.severityColor
import com.example.ui.navigation.Routes
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.HealthEmerald
import com.example.ui.theme.SonicBlue
import com.example.ui.theme.SonicCyan
import com.example.ui.theme.SonicViolet
import com.example.ui.theme.WarnAmber
import com.example.util.Formatters

@Composable
fun DashboardScreen(
    projects: List<ProjectEntity>,
    issues: List<ProjectIssueEntity>,
    builds: List<BuildRecordEntity>,
    isGitHubConnected: Boolean,
    isDeveloperMode: Boolean,
    isOnline: Boolean,
    onNavigate: (String) -> Unit,
    onOpenProject: (String) -> Unit
) {
    val openIssues = issues.filter { it.status == "OPEN" }
    val avgHealth = if (projects.isEmpty()) 0 else projects.map { it.healthScore }.average().toInt()
    val criticalCount = openIssues.count { it.severity == "CRITICAL" }

    val toolTiles = listOf(
        Triple(Icons.Outlined.UploadFile, "Import Project", Routes.IMPORT_PROJECT) to SonicCyan,
        Triple(Icons.Outlined.FolderOpen, "My Projects", Routes.PROJECTS) to SonicBlue,
        Triple(Icons.Outlined.Search, "App Inspection", Routes.INSPECTION) to HealthEmerald,
        Triple(Icons.Outlined.CloudDownload, "GitHub Inspector", Routes.GITHUB_INSPECTOR) to SonicViolet,
        Triple(Icons.Outlined.Code, "Workflow Generator", Routes.WORKFLOW_GENERATOR) to SonicCyan,
        Triple(Icons.Outlined.Devices, "Device Profiles", Routes.DEVICE_COMPAT) to SonicBlue,
        Triple(Icons.Outlined.RocketLaunch, "Build Studio", Routes.BUILD_STUDIO) to HealthEmerald,
        Triple(Icons.Outlined.AutoFixHigh, "Auto Fix Centre", Routes.AUTO_FIX) to WarnAmber,
        Triple(Icons.Outlined.ErrorOutline, "Error Centre", Routes.ERROR_CENTRE) to ErrorCoral,
        Triple(Icons.Outlined.Palette, "UI Design Studio", Routes.DESIGN_STUDIO) to SonicViolet,
        Triple(Icons.Outlined.Inventory2, "APK Manager", Routes.APK_MANAGER) to SonicCyan,
        Triple(Icons.Outlined.History, "Build History", Routes.BUILD_HISTORY) to SonicBlue,
        Triple(Icons.Outlined.Tune, "Modify App Studio", Routes.MODIFICATION_STUDIO) to HealthEmerald,
        Triple(Icons.Outlined.Policy, "Permission Centre", Routes.PERMISSION_CENTRE) to WarnAmber,
        Triple(Icons.Outlined.Security, "Security Centre", Routes.SECURITY_CENTRE) to ErrorCoral,
        Triple(Icons.Outlined.Backup, "Backup & Restore", Routes.BACKUP_RESTORE) to SonicCyan,
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Hero Header Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.sonic_dashboard_hero_1797706361854),
                    contentDescription = "Sonic AI APK Builder hero banner",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color(0xE80B0F19),
                                    Color(0x990B0F19),
                                    Color(0x440B0F19)
                                )
                            )
                        )
                )
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusBadge(
                            label = if (isDeveloperMode) "DEV MODE" else "BEGINNER",
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StatusBadge(
                                label = if (isOnline) "ONLINE" else "OFFLINE",
                                color = if (isOnline) HealthEmerald else WarnAmber
                            )
                            IconButton(
                                onClick = { onNavigate(Routes.SETTINGS) },
                                modifier = Modifier.testTag("dashboard_settings_btn")
                            ) {
                                Icon(
                                    Icons.Outlined.Settings,
                                    contentDescription = "Settings",
                                    tint = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "SONIC AI",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "APK Builder Studio",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Inspect real projects • Generate exact CI workflows • Cloud build APKs",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { onNavigate(Routes.IMPORT_PROJECT) },
                            modifier = Modifier.testTag("hero_import_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Import Project")
                        }
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.Build,
                                    contentDescription = null,
                                    tint = if (isGitHubConnected) HealthEmerald else WarnAmber,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (isGitHubConnected) "GitHub Ready" else "GitHub Unlinked",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        // Honest Real Metrics Row (no fabricated numbers!)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricMiniCard("Projects", projects.size.toString(), SonicCyan, Modifier.weight(1f))
                MetricMiniCard(
                    "Health",
                    if (projects.isEmpty()) "—" else "$avgHealth%",
                    if (projects.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else healthColor(avgHealth),
                    Modifier.weight(1f)
                )
                MetricMiniCard(
                    "Open Issues",
                    openIssues.size.toString(),
                    if (criticalCount > 0) ErrorCoral else if (openIssues.isNotEmpty()) WarnAmber else HealthEmerald,
                    Modifier.weight(1f)
                )
                MetricMiniCard("Builds", builds.size.toString(), SonicBlue, Modifier.weight(1f))
            }
        }

        // All 16 Workspace Modules Grid (2 columns)
        item {
            SectionHeader(title = "Studio Modules", trailingText = "Settings", onTrailingClick = { onNavigate(Routes.SETTINGS) })
        }
        items(toolTiles.chunked(2)) { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                pair.forEach { (triple, accent) ->
                    val (icon, label, route) = triple
                    val badge = when (route) {
                        Routes.AUTO_FIX -> openIssues.count { it.canAutoFix }.takeIf { it > 0 }?.toString()
                        Routes.ERROR_CENTRE -> openIssues.size.takeIf { it > 0 }?.toString()
                        Routes.PROJECTS -> projects.size.takeIf { it > 0 }?.toString()
                        Routes.BUILD_HISTORY -> builds.size.takeIf { it > 0 }?.toString()
                        else -> null
                    }
                    QuickTile(
                        icon = icon,
                        label = label,
                        accent = accent,
                        badge = badge,
                        onClick = { onNavigate(route) },
                        modifier = Modifier.weight(1f).testTag("tile_$route")
                    )
                }
                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }

        // Recent Projects
        item {
            SectionHeader(
                title = "Recent Projects",
                trailingText = if (projects.isNotEmpty()) "View all" else null,
                onTrailingClick = { onNavigate(Routes.PROJECTS) }
            )
        }
        if (projects.isEmpty()) {
            item {
                EmptyWorkspaceState(
                    icon = Icons.Outlined.FolderOpen,
                    title = "No projects imported yet",
                    description = "All metrics start honestly at zero. Import an Android ZIP, pick an extracted folder, or clone a GitHub repository to begin."
                ) {
                    Button(onClick = { onNavigate(Routes.IMPORT_PROJECT) }) {
                        Text("Import First Project")
                    }
                }
            }
        } else {
            items(projects.take(3), key = { it.id }) { proj ->
                GlassCard(onClick = { onOpenProject(proj.id) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(proj.appName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                proj.applicationId.ifBlank { proj.packageName.ifBlank { "Package not detected" } },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                "${proj.buildSystem} • ${Formatters.bytes(proj.totalSizeBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusBadge(label = "${proj.healthScore}/100", color = healthColor(proj.healthScore))
                    }
                }
            }
        }

        // Actual Recent Issues
        if (openIssues.isNotEmpty()) {
            item {
                SectionHeader(title = "Top Detected Issues", trailingText = "Auto Fix", onTrailingClick = { onNavigate(Routes.AUTO_FIX) })
            }
            items(openIssues.take(3), key = { it.id }) { iss ->
                GlassCard(onClick = { onNavigate(Routes.ERROR_CENTRE) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(iss.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${iss.filePath}${if (iss.lineNumber > 0) ":${iss.lineNumber}" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusBadge(label = iss.severity, color = severityColor(iss.severity))
                    }
                }
            }
        }

        // Recent Builds
        if (builds.isNotEmpty()) {
            item {
                SectionHeader(title = "Recent Cloud Builds", trailingText = "History", onTrailingClick = { onNavigate(Routes.BUILD_HISTORY) })
            }
            items(builds.take(2), key = { it.id }) { b ->
                GlassCard(onClick = { onNavigate(Routes.BUILD_HISTORY) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${b.workflowName} (${b.buildType})", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${b.targetProfile} • ${Formatters.shortDate(b.startedAt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusBadge(
                            label = b.conclusion.ifBlank { b.status }.uppercase(),
                            color = when (b.conclusion) {
                                "success" -> HealthEmerald
                                "failure" -> ErrorCoral
                                else -> WarnAmber
                            }
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun MetricMiniCard(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.9f),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = color,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
