package com.example.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.local.AiMessageEntity
import com.example.data.local.BackupSnapshotEntity
import com.example.data.local.BuildRecordEntity
import com.example.data.local.ImportHistoryEntity
import com.example.data.local.InspectionReportEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.ProjectIssueEntity
import com.example.data.local.SonicDao
import com.example.data.local.UiThemeEntity
import com.example.data.local.WorkflowPromptEntity
import kotlinx.coroutines.flow.Flow
import java.io.File

class WorkspaceRepository(
    private val context: Context,
    private val dao: SonicDao
) {
    val projects: Flow<List<ProjectEntity>> = dao.observeProjects()
    val allIssues: Flow<List<ProjectIssueEntity>> = dao.observeAllIssues()
    val allBuilds: Flow<List<BuildRecordEntity>> = dao.observeAllBuilds()
    val allBackups: Flow<List<BackupSnapshotEntity>> = dao.observeAllBackups()
    val allPrompts: Flow<List<WorkflowPromptEntity>> = dao.observeAllWorkflowPrompts()
    val uiThemes: Flow<List<UiThemeEntity>> = dao.observeUiThemes()
    val importHistory: Flow<List<ImportHistoryEntity>> = dao.observeImportHistory()

    fun observeLatestReport(projectId: String): Flow<InspectionReportEntity?> = dao.observeLatestReport(projectId)
    fun observeIssuesForProject(projectId: String): Flow<List<ProjectIssueEntity>> = dao.observeIssuesForProject(projectId)
    fun observePromptsForProject(projectId: String): Flow<List<WorkflowPromptEntity>> = dao.observeWorkflowPrompts(projectId)
    fun observeBuildsForProject(projectId: String): Flow<List<BuildRecordEntity>> = dao.observeBuildsForProject(projectId)
    fun observeBackupsForProject(projectId: String): Flow<List<BackupSnapshotEntity>> = dao.observeBackupsForProject(projectId)
    fun observeAiMessages(projectId: String): Flow<List<AiMessageEntity>> = dao.observeAiMessages(projectId)

    suspend fun getProjectById(id: String): ProjectEntity? = dao.getProjectById(id)
    suspend fun findByApplicationId(appId: String): ProjectEntity? = dao.findByApplicationId(appId)
    suspend fun upsertProject(project: ProjectEntity) = dao.upsertProject(project)
    suspend fun upsertReport(report: InspectionReportEntity) = dao.upsertReport(report)
    suspend fun getLatestReport(projectId: String): InspectionReportEntity? = dao.getLatestReport(projectId)
    suspend fun getIssuesForProject(projectId: String): List<ProjectIssueEntity> = dao.getIssuesForProject(projectId)
    suspend fun clearOpenIssues(projectId: String) = dao.clearOpenIssues(projectId)
    suspend fun insertIssues(issues: List<ProjectIssueEntity>) = dao.insertIssues(issues)
    suspend fun updateIssue(issue: ProjectIssueEntity) = dao.updateIssue(issue)
    suspend fun insertWorkflowPrompt(prompt: WorkflowPromptEntity) = dao.insertWorkflowPrompt(prompt)
    suspend fun deleteWorkflowPrompt(id: String) = dao.deleteWorkflowPrompt(id)
    suspend fun upsertBuild(build: BuildRecordEntity) = dao.upsertBuild(build)
    suspend fun deleteBuild(id: String) = dao.deleteBuild(id)
    suspend fun insertBackup(backup: BackupSnapshotEntity) = dao.insertBackup(backup)
    suspend fun deleteBackup(id: String) = dao.deleteBackup(id)
    suspend fun upsertUiTheme(theme: UiThemeEntity) = dao.upsertUiTheme(theme)
    suspend fun deleteUiTheme(id: String) = dao.deleteUiTheme(id)
    suspend fun insertAiMessage(msg: AiMessageEntity) = dao.insertAiMessage(msg)
    suspend fun clearAiMessages(projectId: String) = dao.clearAiMessages(projectId)
    suspend fun insertImportHistory(entry: ImportHistoryEntity) = dao.insertImportHistory(entry)

    suspend fun deleteProjectCompletely(project: ProjectEntity) {
        dao.deleteReportsForProject(project.id)
        dao.deleteIssuesForProject(project.id)
        dao.deletePromptsForProject(project.id)
        dao.deleteBuildsForProject(project.id)
        dao.deleteBackupsForProject(project.id)
        dao.deleteProjectById(project.id)
        try {
            File(context.filesDir, "workspaces/${project.id}").deleteRecursively()
            File(context.filesDir, "backups/${project.id}").deleteRecursively()
        } catch (_: Exception) {
            // Safe cleanup
        }
    }

    fun isOnline(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
}
