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
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.local.BuildRecordEntity
import com.example.engine.ApkMetadata
import com.example.engine.DeviceProfileCompatibility
import com.example.ui.components.EmptyWorkspaceState
import com.example.ui.components.GlassCard
import com.example.ui.components.SonicTopBar
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.HealthEmerald
import com.example.ui.theme.WarnAmber
import com.example.util.Formatters
import java.io.File

@Composable
fun ApkManagerScreen(
    apks: List<ApkMetadata>,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onDelete: (String) -> Unit
) {
    val context = LocalContext.current

    Column(modifier = Modifier.fillMaxSize()) {
        SonicTopBar(
            title = "APK Manager",
            subtitle = "${apks.size} verified local artifact(s)",
            onBack = onBack,
            actions = {
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Refresh APKs", tint = MaterialTheme.colorScheme.primary)
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (apks.isEmpty()) {
                item {
                    EmptyWorkspaceState(
                        icon = Icons.Outlined.Inventory2,
                        title = "No built APKs downloaded yet",
                        description = "Trigger a real GitHub Actions build and download its artifact from GitHub Inspector to inspect, verify SHA-256, and share via FileProvider."
                    )
                }
            } else {
                items(apks, key = { it.absolutePath }) { apk ->
                    GlassCard {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Top) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(apk.fileName, style = MaterialTheme.typography.titleSmall)
                                Text(apk.packageName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            StatusBadge(
                                if (apk.isValidZip) apk.signingStatus else "INVALID",
                                if (apk.signingStatus.contains("Verified")) HealthEmerald else WarnAmber
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Version: ${apk.versionName} (${apk.versionCode}) • Size: ${Formatters.bytes(apk.sizeBytes)}", style = MaterialTheme.typography.bodySmall)
                        Text("SDK: min ${apk.minSdk} / target ${apk.targetSdk} • ABIs: ${apk.abis.joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("SHA-256: ${apk.sha256.take(24)}…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    Formatters.shareFile(
                                        context,
                                        File(apk.absolutePath),
                                        "application/vnd.android.package-archive",
                                        "Share / Export APK"
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("Share / Export")
                            }
                            IconButton(onClick = { onDelete(apk.absolutePath) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Delete APK", tint = ErrorCoral)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BuildHistoryScreen(
    builds: List<BuildRecordEntity>,
    onBack: () -> Unit,
    onDeleteBuild: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        SonicTopBar(
            title = "Build History",
            subtitle = "${builds.size} recorded cloud build(s)",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (builds.isEmpty()) {
                item {
                    EmptyWorkspaceState(
                        icon = Icons.Outlined.History,
                        title = "No cloud builds recorded yet",
                        description = "Dispatched GitHub Actions builds and downloaded artifacts appear here with real status, branch, profile, and SHA-256 checksums."
                    )
                }
            } else {
                items(builds, key = { it.id }) { b ->
                    GlassCard {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${b.workflowName} • ${b.buildType}", style = MaterialTheme.typography.titleSmall)
                                Text("${b.branch} • ${b.targetProfile} • ${Formatters.dateTime(b.startedAt)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StatusBadge(
                                b.conclusion.ifBlank { b.status }.uppercase(),
                                when (b.conclusion) {
                                    "success" -> HealthEmerald
                                    "failure" -> ErrorCoral
                                    else -> WarnAmber
                                }
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(b.logSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (b.apkSizeBytes > 0L) {
                            Text("Artifact: ${Formatters.bytes(b.apkSizeBytes)} • ${b.signingStatus} • ${b.architecture}", style = MaterialTheme.typography.labelSmall, color = HealthEmerald)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            IconButton(onClick = { onDeleteBuild(b.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Remove record", tint = ErrorCoral.copy(0.8f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DeviceCompatScreen(
    compatibility: List<DeviceProfileCompatibility>,
    selectedProfile: String,
    onBack: () -> Unit,
    onSelectProfile: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        SonicTopBar(
            title = "Device Compatibility",
            subtitle = "Build, Install, Runtime & UI layers separated",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (compatibility.isEmpty()) {
                item {
                    EmptyWorkspaceState(
                        icon = Icons.Outlined.Devices,
                        title = "Select a project first",
                        description = "Import and inspect an Android project to evaluate Phone, Tablet, Foldable, Android TV, ChromeOS, Wear OS, and Automotive OS compatibility."
                    )
                }
            } else {
                items(compatibility, key = { it.profileKey }) { c ->
                    GlassCard(
                        onClick = { onSelectProfile(c.profileKey) },
                        borderColor = if (selectedProfile == c.profileKey) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(0.6f)
                    ) {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(c.title, style = MaterialTheme.typography.titleMedium)
                                Text(c.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StatusBadge(
                                if (c.isSupported) "READY" else "ADAPT",
                                if (c.isSupported) HealthEmerald else WarnAmber
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusBadge("Build: ${c.buildCompat}", if (c.buildCompat == "Supported") HealthEmerald else WarnAmber)
                            StatusBadge("Install: ${c.installCompat}", if (c.installCompat == "Ready") HealthEmerald else WarnAmber)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusBadge("Run: ${c.runtimeCompat}", if (c.runtimeCompat == "Ready") HealthEmerald else WarnAmber)
                            StatusBadge("UI: ${c.uiCompat}", if (c.uiCompat == "Responsive") HealthEmerald else WarnAmber)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        c.notes.forEach { n ->
                            Text("• $n", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("Gradle hint: ${c.gradleHint}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}
