package com.example.data.ai

import android.util.Log
import com.example.data.local.InspectionReportEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.ProjectIssueEntity
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val TAG = "SonicAiRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

sealed interface AiStreamEvent {
    data class Delta(val accumulated: String, val modelUsed: String) : AiStreamEvent
    data class Completed(val fullText: String, val modelUsed: String) : AiStreamEvent
    data class Failed(val errorMessage: String) : AiStreamEvent
}

/**
 * Project-aware AI engine powered by Firebase AI Logic (Gemini with App Check).
 * Strictly follows transient-only failover from gemini-4-hydrogen (LOW) to
 * gemini-3.5-flash-lite (MINIMAL). Never invents mock responses.
 */
class SonicAiRepository {

    private fun systemText(): String =
        """
        You are the Project-Aware Engineering Assistant inside Sonic AI APK Builder.
        Rules:
        1. Rely strictly on the real workspace context supplied in the prompt.
        2. NEVER invent file paths, Gradle tasks, dependency versions, build outputs, or test results.
        3. If data is missing from the supplied context, state clearly what was not inspected.
        4. Preserve existing package names, application IDs, databases, signing configs, and app features unless explicitly asked to change them.
        5. Produce concise, technically accurate, actionable Android/Kotlin/Gradle/GitHub Actions guidance.
        """.trimIndent()

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content { text(systemText()) },
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryModel by lazy {
        createModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
        }
        return false
    }

    fun buildWorkspaceContext(
        project: ProjectEntity?,
        report: InspectionReportEntity?,
        issues: List<ProjectIssueEntity>
    ): String {
        if (project == null) {
            return "Active Workspace: None selected. Answer general Android/GitHub Actions questions concisely and remind the user to select or import a project for file-level analysis."
        }
        return buildString {
            appendLine("=== ACTIVE WORKSPACE CONTEXT ===")
            appendLine("App Name: ${project.appName}")
            appendLine("Package / Application ID: ${project.applicationId.ifBlank { project.packageName }}")
            appendLine("Project Type: ${project.projectType} | Build System: ${project.buildSystem}")
            appendLine("Modules: ${project.modulesCsv.ifBlank { ":app" }}")
            appendLine("Version: ${project.versionName} (code ${project.versionCode})")
            appendLine("SDK: min=${project.minSdk}, target=${project.targetSdk}, compile=${project.compileSdk}")
            appendLine("Versions: AGP=${project.agpVersion}, Gradle=${project.gradleVersion}, Kotlin=${project.kotlinVersion}, Java=${project.javaVersion}")
            appendLine("GitHub: ${if (project.githubRepo.isNotBlank()) "${project.githubOwner}/${project.githubRepo} (${project.githubBranch})" else "Not linked"}")
            appendLine("Workflow: ${project.workflowPath.ifBlank { "None" }} (status: ${project.workflowStatus})")
            appendLine("Health Score: ${project.healthScore}/100 | Files: ${project.fileCount}")
            if (report != null) {
                appendLine("Architecture: ${report.architecture}")
                appendLine("Features: ${report.existingFeatures}")
                appendLine("Build Readiness: ${report.buildReadiness}")
                appendLine("Missing Config: ${report.missingConfig}")
                appendLine("Signing: ${report.signingSummary}")
                appendLine("Workflow Analysis: ${report.workflowAnalysis}")
            }
            if (issues.isNotEmpty()) {
                appendLine("Open Issues (${issues.count { it.status == "OPEN" }}):")
                issues.filter { it.status == "OPEN" }.take(12).forEach {
                    appendLine("- [${it.severity}] ${it.title} @ ${it.filePath}:${it.lineNumber} | ${it.message}")
                }
            }
        }
    }

    fun streamPrompt(
        userPrompt: String,
        workspaceContext: String,
        historyPairs: List<Pair<String, String>> = emptyList()
    ): Flow<AiStreamEvent> = flow {
        val enrichedPrompt = "$workspaceContext\n\n=== USER REQUEST ===\n$userPrompt"
        val history: List<Content> = historyPairs.takeLast(8).flatMap { (role, text) ->
            listOf(content(role) { text(text) })
        }

        suspend fun executeOn(model: GenerativeModel, label: String, timeoutMs: Long): String {
            return withTimeout(timeoutMs) {
                val acc = StringBuilder()
                val stream = if (history.isNotEmpty()) {
                    model.startChat(history = history).sendMessageStream(enrichedPrompt)
                } else {
                    model.generateContentStream(enrichedPrompt)
                }
                stream.collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        acc.append(delta)
                        emit(AiStreamEvent.Delta(acc.toString(), label))
                    }
                }
                acc.toString()
            }
        }

        try {
            val (resultText, usedModel) = try {
                val out = executeOn(primaryModel, "gemini-4-hydrogen", PRIMARY_TIMEOUT_MS)
                out to "gemini-4-hydrogen"
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Primary model timed out; failing over to gemini-3.5-flash-lite", e)
                val out = executeOn(fallbackModel, "gemini-3.5-flash-lite", FALLBACK_TIMEOUT_MS)
                out to "gemini-3.5-flash-lite"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isTransientAiFailure(e)) throw e
                Log.w(TAG, "Primary model transient error; failing over to gemini-3.5-flash-lite", e)
                val out = executeOn(fallbackModel, "gemini-3.5-flash-lite", FALLBACK_TIMEOUT_MS)
                out to "gemini-3.5-flash-lite"
            }

            if (resultText.isBlank()) {
                emit(AiStreamEvent.Failed("Model returned an empty response. Check network and retry."))
            } else {
                emit(AiStreamEvent.Completed(resultText, usedModel))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI generation timed out on both primary and fallback models", e)
            emit(AiStreamEvent.Failed("AI request timed out. Please check your connection and try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI generation failed", e)
            emit(AiStreamEvent.Failed(e.localizedMessage ?: "AI request failed. Verify Firebase App Check and connectivity."))
        }
    }
}
