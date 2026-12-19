package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SonicDao {
    // Projects
    @Query("SELECT * FROM projects ORDER BY lastInspectionAt DESC, createdAt DESC")
    fun observeProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getProjectById(id: String): ProjectEntity?

    @Query("SELECT * FROM projects WHERE applicationId = :appId AND applicationId != '' LIMIT 1")
    suspend fun findByApplicationId(appId: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: ProjectEntity)

    @Update
    suspend fun updateProject(project: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteProjectById(id: String)

    // Inspection Reports
    @Query("SELECT * FROM inspection_reports WHERE projectId = :projectId ORDER BY createdAt DESC LIMIT 1")
    fun observeLatestReport(projectId: String): Flow<InspectionReportEntity?>

    @Query("SELECT * FROM inspection_reports WHERE projectId = :projectId ORDER BY createdAt DESC LIMIT 1")
    suspend fun getLatestReport(projectId: String): InspectionReportEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReport(report: InspectionReportEntity)

    // Issues
    @Query("SELECT * FROM project_issues ORDER BY CASE severity WHEN 'CRITICAL' THEN 0 WHEN 'HIGH' THEN 1 WHEN 'MEDIUM' THEN 2 ELSE 3 END, createdAt DESC")
    fun observeAllIssues(): Flow<List<ProjectIssueEntity>>

    @Query("SELECT * FROM project_issues WHERE projectId = :projectId ORDER BY CASE status WHEN 'OPEN' THEN 0 ELSE 1 END, CASE severity WHEN 'CRITICAL' THEN 0 WHEN 'HIGH' THEN 1 WHEN 'MEDIUM' THEN 2 ELSE 3 END")
    fun observeIssuesForProject(projectId: String): Flow<List<ProjectIssueEntity>>

    @Query("SELECT * FROM project_issues WHERE projectId = :projectId")
    suspend fun getIssuesForProject(projectId: String): List<ProjectIssueEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIssues(issues: List<ProjectIssueEntity>)

    @Update
    suspend fun updateIssue(issue: ProjectIssueEntity)

    @Query("DELETE FROM project_issues WHERE projectId = :projectId AND status = 'OPEN'")
    suspend fun clearOpenIssues(projectId: String)

    // Workflow Prompts
    @Query("SELECT * FROM workflow_prompts WHERE projectId = :projectId ORDER BY createdAt DESC")
    fun observeWorkflowPrompts(projectId: String): Flow<List<WorkflowPromptEntity>>

    @Query("SELECT * FROM workflow_prompts ORDER BY createdAt DESC")
    fun observeAllWorkflowPrompts(): Flow<List<WorkflowPromptEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorkflowPrompt(prompt: WorkflowPromptEntity)

    @Query("DELETE FROM workflow_prompts WHERE id = :id")
    suspend fun deleteWorkflowPrompt(id: String)

    // Build Records
    @Query("SELECT * FROM build_records ORDER BY startedAt DESC")
    fun observeAllBuilds(): Flow<List<BuildRecordEntity>>

    @Query("SELECT * FROM build_records WHERE projectId = :projectId ORDER BY startedAt DESC")
    fun observeBuildsForProject(projectId: String): Flow<List<BuildRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBuild(build: BuildRecordEntity)

    @Query("DELETE FROM build_records WHERE id = :id")
    suspend fun deleteBuild(id: String)

    // Backups
    @Query("SELECT * FROM backup_snapshots ORDER BY createdAt DESC")
    fun observeAllBackups(): Flow<List<BackupSnapshotEntity>>

    @Query("SELECT * FROM backup_snapshots WHERE projectId = :projectId ORDER BY createdAt DESC")
    fun observeBackupsForProject(projectId: String): Flow<List<BackupSnapshotEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBackup(backup: BackupSnapshotEntity)

    @Query("DELETE FROM backup_snapshots WHERE id = :id")
    suspend fun deleteBackup(id: String)

    // UI Themes
    @Query("SELECT * FROM ui_themes ORDER BY updatedAt DESC")
    fun observeUiThemes(): Flow<List<UiThemeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUiTheme(theme: UiThemeEntity)

    @Query("DELETE FROM ui_themes WHERE id = :id")
    suspend fun deleteUiTheme(id: String)

    // AI Messages
    @Query("SELECT * FROM ai_messages WHERE projectId = :projectId ORDER BY createdAt ASC")
    fun observeAiMessages(projectId: String): Flow<List<AiMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAiMessage(message: AiMessageEntity)

    @Query("DELETE FROM ai_messages WHERE projectId = :projectId")
    suspend fun clearAiMessages(projectId: String)

    // Import History
    @Query("SELECT * FROM import_history ORDER BY importedAt DESC LIMIT 50")
    fun observeImportHistory(): Flow<List<ImportHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertImportHistory(entry: ImportHistoryEntity)

    // Cascade cleanup helper
    @Query("DELETE FROM inspection_reports WHERE projectId = :projectId")
    suspend fun deleteReportsForProject(projectId: String)

    @Query("DELETE FROM project_issues WHERE projectId = :projectId")
    suspend fun deleteIssuesForProject(projectId: String)

    @Query("DELETE FROM workflow_prompts WHERE projectId = :projectId")
    suspend fun deletePromptsForProject(projectId: String)

    @Query("DELETE FROM build_records WHERE projectId = :projectId")
    suspend fun deleteBuildsForProject(projectId: String)

    @Query("DELETE FROM backup_snapshots WHERE projectId = :projectId")
    suspend fun deleteBackupsForProject(projectId: String)
}
