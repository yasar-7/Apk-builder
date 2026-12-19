package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val appName: String,
    val packageName: String,
    val applicationId: String,
    val projectType: String,
    val rootPath: String,
    val totalSizeBytes: Long,
    val fileCount: Int,
    val versionName: String,
    val versionCode: String,
    val minSdk: String,
    val targetSdk: String,
    val compileSdk: String,
    val agpVersion: String,
    val gradleVersion: String,
    val kotlinVersion: String,
    val javaVersion: String,
    val buildSystem: String,
    val modulesCsv: String,
    val githubOwner: String,
    val githubRepo: String,
    val githubBranch: String,
    val hasWorkflow: Boolean,
    val workflowPath: String,
    val workflowStatus: String,
    val healthScore: Int,
    val lastInspectionAt: Long,
    val lastBuildAt: Long,
    val lastBuildStatus: String,
    val importedFrom: String,
    val createdAt: Long
)

@Entity(tableName = "inspection_reports")
data class InspectionReportEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val summary: String,
    val architecture: String,
    val existingFeatures: String,
    val buildReadiness: String,
    val dependencyHealth: String,
    val securityIssuesCount: Int,
    val permissionsList: String,
    val componentsSummary: String,
    val resourceStats: String,
    val deviceCompatSummary: String,
    val workflowAnalysis: String,
    val missingConfig: String,
    val suggestions: String,
    val limitations: String,
    val buildVariants: String,
    val signingSummary: String,
    val fileCountKotlin: Int,
    val fileCountJava: Int,
    val fileCountXml: Int,
    val fileCountAssets: Int,
    val fileCountTests: Int,
    val hasNdk: Boolean,
    val hasProGuard: Boolean,
    val hasVersionCatalog: Boolean,
    val createdAt: Long
)

@Entity(tableName = "project_issues")
data class ProjectIssueEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val category: String,
    val severity: String,
    val title: String,
    val message: String,
    val filePath: String,
    val lineNumber: Int,
    val rootCause: String,
    val whyOccurred: String,
    val impact: String,
    val exactSolution: String,
    val canAutoFix: Boolean,
    val fixType: String,
    val proposedPatch: String,
    val status: String, // OPEN, FIXED, DISMISSED, ROLLED_BACK
    val fixAppliedAt: Long,
    val verifiedAt: Long,
    val createdAt: Long
)

@Entity(tableName = "workflow_prompts")
data class WorkflowPromptEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val title: String,
    val workflowPath: String,
    val promptMarkdown: String,
    val generatedYaml: String,
    val existingYaml: String,
    val validationErrors: String,
    val diffText: String,
    val createdAt: Long
)

@Entity(tableName = "build_records")
data class BuildRecordEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val runId: Long,
    val workflowName: String,
    val branch: String,
    val targetProfile: String,
    val buildType: String,
    val status: String,
    val conclusion: String,
    val commitSha: String,
    val htmlUrl: String,
    val logSummary: String,
    val apkPath: String,
    val apkSizeBytes: Long,
    val apkSha256: String,
    val signingStatus: String,
    val architecture: String,
    val versionInfo: String,
    val durationSec: Long,
    val startedAt: Long,
    val completedAt: Long
)

@Entity(tableName = "backup_snapshots")
data class BackupSnapshotEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val label: String,
    val reason: String,
    val changedFilesCsv: String,
    val backupDirPath: String,
    val sizeBytes: Long,
    val createdAt: Long
)

@Entity(tableName = "ui_themes")
data class UiThemeEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val name: String,
    val configJson: String,
    val isDefault: Boolean,
    val updatedAt: Long
)

@Entity(tableName = "ai_messages")
data class AiMessageEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val role: String, // user, model
    val content: String,
    val modelUsed: String,
    val createdAt: Long
)

@Entity(tableName = "import_history")
data class ImportHistoryEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val sourceName: String,
    val sourceType: String,
    val status: String,
    val message: String,
    val importedAt: Long
)
