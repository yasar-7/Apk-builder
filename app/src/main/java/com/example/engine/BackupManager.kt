package com.example.engine

import android.content.Context
import com.example.data.local.BackupSnapshotEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.UiThemeEntity
import com.example.data.local.WorkflowPromptEntity
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Manages per-project file backup snapshots, safe rollback, and secret-free
 * workspace JSON export/import.
 */
object BackupManager {

    fun backupsRoot(context: Context): File = File(context.filesDir, "backups").apply { mkdirs() }
    fun exportsRoot(context: Context): File = File(context.filesDir, "exports").apply { mkdirs() }

    fun createFileBackup(
        context: Context,
        projectId: String,
        projectRoot: File,
        relativeFiles: List<String>,
        label: String,
        reason: String
    ): BackupSnapshotEntity {
        val snapshotId = UUID.randomUUID().toString()
        val snapDir = File(backupsRoot(context), "$projectId/$snapshotId").apply { mkdirs() }
        var totalSize = 0L
        val savedList = mutableListOf<String>()

        relativeFiles.forEach { rel ->
            val src = File(projectRoot, rel)
            if (src.exists() && src.isFile) {
                val dest = File(snapDir, rel)
                dest.parentFile?.mkdirs()
                src.copyTo(dest, overwrite = true)
                totalSize += dest.length()
                savedList.add(rel)
            }
        }

        return BackupSnapshotEntity(
            id = snapshotId,
            projectId = projectId,
            label = label,
            reason = reason,
            changedFilesCsv = savedList.joinToString(","),
            backupDirPath = snapDir.absolutePath,
            sizeBytes = totalSize,
            createdAt = System.currentTimeMillis()
        )
    }

    fun restoreSnapshot(snapshot: BackupSnapshotEntity, projectRoot: File): Pair<Boolean, String> {
        val snapDir = File(snapshot.backupDirPath)
        if (!snapDir.exists()) return false to "Backup directory no longer exists."
        var restored = 0
        snapDir.walkTopDown().filter { it.isFile }.forEach { backupFile ->
            val rel = backupFile.absolutePath.removePrefix(snapDir.absolutePath).trimStart('/')
            val dest = File(projectRoot, rel)
            dest.parentFile?.mkdirs()
            backupFile.copyTo(dest, overwrite = true)
            restored++
        }
        return true to "Restored $restored file(s) from '${snapshot.label}'."
    }

    /**
     * Serializes workspace metadata, workflow prompts, and UI themes to a clean JSON file.
     * Deliberately excludes GitHub tokens and signing credentials.
     */
    fun exportWorkspaceJson(
        context: Context,
        projects: List<ProjectEntity>,
        prompts: List<WorkflowPromptEntity>,
        themes: List<UiThemeEntity>
    ): File {
        val rootObj = JSONObject().apply {
            put("app", "Sonic AI APK Builder")
            put("formatVersion", 1)
            put("exportedAt", System.currentTimeMillis())
            put("secretsIncluded", false)

            put("projects", JSONArray().apply {
                projects.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id)
                        put("name", p.name)
                        put("appName", p.appName)
                        put("applicationId", p.applicationId)
                        put("packageName", p.packageName)
                        put("githubOwner", p.githubOwner)
                        put("githubRepo", p.githubRepo)
                        put("githubBranch", p.githubBranch)
                        put("workflowPath", p.workflowPath)
                        put("buildSystem", p.buildSystem)
                    })
                }
            })

            put("prompts", JSONArray().apply {
                prompts.forEach { wp ->
                    put(JSONObject().apply {
                        put("id", wp.id)
                        put("projectId", wp.projectId)
                        put("title", wp.title)
                        put("workflowPath", wp.workflowPath)
                        put("generatedYaml", wp.generatedYaml)
                        put("promptMarkdown", wp.promptMarkdown)
                    })
                }
            })

            put("themes", JSONArray().apply {
                themes.forEach { t ->
                    put(JSONObject().apply {
                        put("id", t.id)
                        put("projectId", t.projectId)
                        put("name", t.name)
                        put("configJson", t.configJson)
                    })
                }
            })
        }

        val outFile = File(exportsRoot(context), "sonic_backup_${System.currentTimeMillis()}.json")
        outFile.writeText(rootObj.toString(2))
        return outFile
    }
}
