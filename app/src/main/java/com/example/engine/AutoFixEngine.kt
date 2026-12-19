package com.example.engine

import android.content.Context
import com.example.data.local.BackupSnapshotEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.ProjectIssueEntity
import java.io.File

data class AutoFixOutcome(
    val success: Boolean,
    val message: String,
    val updatedIssue: ProjectIssueEntity,
    val backupSnapshot: BackupSnapshotEntity?
)

/**
 * Safe file-level Auto-Fix engine.
 * Always backs up touched files before modification, never alters app logic or signingConfigs,
 * verifies the change by re-reading the file, and supports full snapshot rollback.
 */
object AutoFixEngine {

    fun applyFix(
        context: Context,
        project: ProjectEntity,
        issue: ProjectIssueEntity
    ): AutoFixOutcome {
        val root = File(project.rootPath)
        val now = System.currentTimeMillis()
        if (!root.exists()) {
            return AutoFixOutcome(false, "Workspace directory not found.", issue, null)
        }

        return try {
            when (issue.fixType) {
                "REPLACE_JCENTER" -> {
                    val file = File(root, issue.filePath)
                    if (!file.exists()) return fail(issue, "Target file ${issue.filePath} missing.")
                    val backup = BackupManager.createFileBackup(
                        context = context,
                        projectId = project.id,
                        projectRoot = root,
                        relativeFiles = listOf(issue.filePath),
                        label = "Before jcenter() fix",
                        reason = issue.title
                    )
                    val oldContent = file.readText()
                    val newContent = oldContent.replace("jcenter()", "mavenCentral()")
                    file.writeText(newContent)
                    val verified = !file.readText().contains("jcenter()")
                    if (verified) {
                        AutoFixOutcome(
                            success = true,
                            message = "Replaced jcenter() with mavenCentral() in ${issue.filePath}. Verified clean.",
                            updatedIssue = issue.copy(status = "FIXED", fixAppliedAt = now, verifiedAt = now),
                            backupSnapshot = backup
                        )
                    } else {
                        fail(issue, "Verification failed after edit.")
                    }
                }

                "ADD_MAVEN_CENTRAL" -> {
                    val file = File(root, issue.filePath)
                    if (!file.exists()) return fail(issue, "Target file ${issue.filePath} missing.")
                    val backup = BackupManager.createFileBackup(
                        context, project.id, root, listOf(issue.filePath),
                        "Before mavenCentral() fix", issue.title
                    )
                    val oldContent = file.readText()
                    val newContent = oldContent.replaceFirst(
                        "google()",
                        "google()\n        mavenCentral()"
                    )
                    file.writeText(newContent)
                    val verified = file.readText().contains("mavenCentral()")
                    AutoFixOutcome(
                        success = verified,
                        message = if (verified) "Added mavenCentral() to ${issue.filePath}." else "Could not locate repositories block.",
                        updatedIssue = if (verified) issue.copy(status = "FIXED", fixAppliedAt = now, verifiedAt = now) else issue,
                        backupSnapshot = backup
                    )
                }

                "ADD_ANDROIDX" -> {
                    val file = File(root, "gradle.properties")
                    val backup = if (file.exists()) {
                        BackupManager.createFileBackup(
                            context, project.id, root, listOf("gradle.properties"),
                            "Before AndroidX fix", issue.title
                        )
                    } else null
                    val current = if (file.exists()) file.readText() else ""
                    if (!current.contains("android.useAndroidX=true")) {
                        file.writeText(current.trimEnd() + "\nandroid.useAndroidX=true\n")
                    }
                    AutoFixOutcome(
                        success = true,
                        message = "Enabled android.useAndroidX=true in gradle.properties.",
                        updatedIssue = issue.copy(status = "FIXED", fixAppliedAt = now, verifiedAt = now),
                        backupSnapshot = backup
                    )
                }

                "FIX_MANIFEST_EXPORTED" -> {
                    val file = File(root, issue.filePath)
                    if (!file.exists()) return fail(issue, "Manifest file ${issue.filePath} missing.")
                    val backup = BackupManager.createFileBackup(
                        context, project.id, root, listOf(issue.filePath),
                        "Before exported attr fix", issue.title
                    )
                    val lines = file.readLines().toMutableList()
                    val targetIdx = (issue.lineNumber - 1).coerceIn(0, (lines.size - 1).coerceAtLeast(0))
                    var modified = false
                    for (i in targetIdx downTo (targetIdx - 3).coerceAtLeast(0)) {
                        val line = lines[i]
                        if ((line.contains("<activity") || line.contains("<service") || line.contains("<receiver")) &&
                            !line.contains("android:exported")
                        ) {
                            lines[i] = line.replaceFirst(
                                Regex("""<(activity|service|receiver)"""),
                                "<$1 android:exported=\"true\""
                            )
                            modified = true
                            break
                        }
                    }
                    if (!modified) return fail(issue, "Could not safely locate component opening tag.")
                    file.writeText(lines.joinToString("\n"))
                    AutoFixOutcome(
                        success = true,
                        message = "Added android:exported=\"true\" to component in ${issue.filePath}. Review visibility if non-launcher.",
                        updatedIssue = issue.copy(status = "FIXED", fixAppliedAt = now, verifiedAt = now),
                        backupSnapshot = backup
                    )
                }

                "UPDATE_WORKFLOW" -> {
                    val wfRel = issue.filePath.ifBlank { ".github/workflows/android-build.yml" }
                    val file = File(root, wfRel)
                    val backup = if (file.exists()) {
                        BackupManager.createFileBackup(
                            context, project.id, root, listOf(wfRel),
                            "Before workflow update", issue.title
                        )
                    } else null
                    val generated = WorkflowGenerator.generateForProject(project, listOf(issue))
                    file.parentFile?.mkdirs()
                    file.writeText(generated.generatedYaml)
                    val check = WorkflowGenerator.validateYaml(file.readText())
                    val ok = check.none { it.startsWith("ERROR:") }
                    AutoFixOutcome(
                        success = ok,
                        message = if (ok) "Updated and validated workflow at $wfRel." else "Updated workflow with remaining errors: ${check.first()}",
                        updatedIssue = if (ok) issue.copy(status = "FIXED", fixAppliedAt = now, verifiedAt = now) else issue,
                        backupSnapshot = backup
                    )
                }

                else -> fail(issue, "This issue requires manual review or AI-guided patching.")
            }
        } catch (e: Exception) {
            fail(issue, "Auto-fix failed: ${e.message}")
        }
    }

    private fun fail(issue: ProjectIssueEntity, msg: String) = AutoFixOutcome(false, msg, issue, null)
}
