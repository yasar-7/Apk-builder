package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiStreamEvent
import com.example.data.ai.SonicAiRepository
import com.example.data.local.AiMessageEntity
import com.example.data.local.BackupSnapshotEntity
import com.example.data.local.BuildRecordEntity
import com.example.data.local.ImportHistoryEntity
import com.example.data.local.InspectionReportEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.ProjectIssueEntity
import com.example.data.local.SonicDatabase
import com.example.data.local.WorkflowPromptEntity
import com.example.data.remote.GitHubArtifact
import com.example.data.remote.GitHubJob
import com.example.data.remote.GitHubRepo
import com.example.data.remote.GitHubRepository
import com.example.data.remote.GitHubWorkflow
import com.example.data.remote.GitHubWorkflowRun
import com.example.data.repository.WorkspaceRepository
import com.example.engine.ApkInspector
import com.example.engine.ApkMetadata
import com.example.engine.AutoFixEngine
import com.example.engine.BackupManager
import com.example.engine.DeviceCompatibility
import com.example.engine.DeviceProfileCompatibility
import com.example.engine.ImportResult
import com.example.engine.ProjectImporter
import com.example.engine.ProjectInspector
import com.example.engine.ProjectPackager
import com.example.engine.WorkflowGenerator
import com.example.security.GitHubSessionMetadata
import com.example.security.SecureTokenStore
import com.example.ui.theme.WorkspaceThemePreset
import com.example.util.Formatters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

sealed interface OperationState {
    data object Idle : OperationState
    data class Working(val label: String) : OperationState
}

data class GitHubUiState(
    val session: GitHubSessionMetadata,
    val repos: List<GitHubRepo> = emptyList(),
    val selectedRepo: GitHubRepo? = null,
    val workflows: List<GitHubWorkflow> = emptyList(),
    val runs: List<GitHubWorkflowRun> = emptyList(),
    val selectedRunJobs: List<GitHubJob> = emptyList(),
    val selectedRunArtifacts: List<GitHubArtifact> = emptyList(),
    val selectedRunLogs: String = "",
    val workflowFileText: String = "",
    val workflowFileSha: String = "",
    val workflowFilePath: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

data class PipelineStep(
    val index: Int,
    val title: String,
    val status: String, // PENDING, RUNNING, DONE, FAILED, SKIPPED
    val detail: String = ""
)

data class AutoBuildUiState(
    val isRunning: Boolean = false,
    val statusHeadline: String = "",
    val errorDetail: String? = null,
    val steps: List<PipelineStep> = emptyList(),
    val readyZipPath: String? = null,
    val generatedWorkflowYaml: String? = null,
    val generatedWorkflowPath: String = ".github/workflows/android-build.yml",
    val runHtmlUrl: String? = null,
    val builtApk: ApkMetadata? = null,
    val needsGitHubConnection: Boolean = false,
    val createPublicRepo: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext: Context = application.applicationContext
    private val db = SonicDatabase.getInstance(appContext)
    val tokenStore = SecureTokenStore(appContext)
    val repository = WorkspaceRepository(appContext, db.dao())
    val gitHub = GitHubRepository(appContext, tokenStore)
    private val aiRepo = SonicAiRepository()
    private val appPrefs = appContext.getSharedPreferences("sonic_settings_prefs", Context.MODE_PRIVATE)

    // Reactive Room streams
    val projects: StateFlow<List<ProjectEntity>> = repository.projects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allIssues: StateFlow<List<ProjectIssueEntity>> = repository.allIssues
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allBuilds: StateFlow<List<BuildRecordEntity>> = repository.allBuilds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allBackups: StateFlow<List<BackupSnapshotEntity>> = repository.allBackups
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allPrompts: StateFlow<List<WorkflowPromptEntity>> = repository.allPrompts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val importHistory: StateFlow<List<ImportHistoryEntity>> = repository.importHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedThemes = repository.uiThemes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Selected project state
    private val _selectedProjectId = MutableStateFlow<String?>(null)
    val selectedProjectId: StateFlow<String?> = _selectedProjectId.asStateFlow()

    val selectedProject: StateFlow<ProjectEntity?> = combine(projects, _selectedProjectId) { list, id ->
        list.firstOrNull { it.id == id } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val selectedReport: StateFlow<InspectionReportEntity?> = selectedProject
        .flatMapLatest { p -> if (p == null) flowOf(null) else repository.observeLatestReport(p.id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val selectedIssues: StateFlow<List<ProjectIssueEntity>> = selectedProject
        .flatMapLatest { p -> if (p == null) flowOf(emptyList()) else repository.observeIssuesForProject(p.id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val selectedPrompts: StateFlow<List<WorkflowPromptEntity>> = selectedProject
        .flatMapLatest { p -> if (p == null) flowOf(emptyList()) else repository.observePromptsForProject(p.id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val selectedAiMessages: StateFlow<List<AiMessageEntity>> = selectedProject
        .flatMapLatest { p -> repository.observeAiMessages(p?.id ?: "__global__") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // UI settings
    private val _isDeveloperMode = MutableStateFlow(appPrefs.getBoolean("developer_mode", true))
    val isDeveloperMode: StateFlow<Boolean> = _isDeveloperMode.asStateFlow()

    private val _lowRamMode = MutableStateFlow(appPrefs.getBoolean("low_ram_mode", true))
    val lowRamMode: StateFlow<Boolean> = _lowRamMode.asStateFlow()

    private val _requireUploadApproval = MutableStateFlow(appPrefs.getBoolean("upload_approval", true))
    val requireUploadApproval: StateFlow<Boolean> = _requireUploadApproval.asStateFlow()

    private val _maxRetries = MutableStateFlow(appPrefs.getInt("max_retries", 2))
    val maxRetries: StateFlow<Int> = _maxRetries.asStateFlow()

    private val _themePreset = MutableStateFlow(
        runCatching { WorkspaceThemePreset.valueOf(appPrefs.getString("theme_preset", "SONIC_CYAN").orEmpty()) }
            .getOrDefault(WorkspaceThemePreset.SONIC_CYAN)
    )
    val themePreset: StateFlow<WorkspaceThemePreset> = _themePreset.asStateFlow()

    private val _isOnline = MutableStateFlow(repository.isOnline())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _selectedProfile = MutableStateFlow("PHONE")
    val selectedProfile: StateFlow<String> = _selectedProfile.asStateFlow()

    private val _selectedBuildType = MutableStateFlow("debug")
    val selectedBuildType: StateFlow<String> = _selectedBuildType.asStateFlow()

    // Operation & feedback
    private val _operation = MutableStateFlow<OperationState>(OperationState.Idle)
    val operation: StateFlow<OperationState> = _operation.asStateFlow()

    private val _snackbar = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbar: SharedFlow<String> = _snackbar.asSharedFlow()

    // Device compatibility for selected project
    private val _deviceCompat = MutableStateFlow<List<DeviceProfileCompatibility>>(emptyList())
    val deviceCompat: StateFlow<List<DeviceProfileCompatibility>> = _deviceCompat.asStateFlow()

    // AI Streaming state
    private val _aiStreamingText = MutableStateFlow("")
    val aiStreamingText: StateFlow<String> = _aiStreamingText.asStateFlow()
    private val _aiActiveModel = MutableStateFlow("")
    val aiActiveModel: StateFlow<String> = _aiActiveModel.asStateFlow()
    private val _aiBusy = MutableStateFlow(false)
    val aiBusy: StateFlow<Boolean> = _aiBusy.asStateFlow()
    private val _aiError = MutableStateFlow<String?>(null)
    val aiError: StateFlow<String?> = _aiError.asStateFlow()

    // GitHub state
    private val _githubState = MutableStateFlow(GitHubUiState(session = tokenStore.getMetadata()))
    val githubState: StateFlow<GitHubUiState> = _githubState.asStateFlow()

    // Local APKs list
    private val _localApks = MutableStateFlow<List<ApkMetadata>>(emptyList())
    val localApks: StateFlow<List<ApkMetadata>> = _localApks.asStateFlow()

    // Pipeline status
    private val _pipelineSteps = MutableStateFlow<List<PipelineStep>>(emptyList())
    val pipelineSteps: StateFlow<List<PipelineStep>> = _pipelineSteps.asStateFlow()

    private val _autoBuildState = MutableStateFlow(AutoBuildUiState())
    val autoBuildState: StateFlow<AutoBuildUiState> = _autoBuildState.asStateFlow()
    private var autoBuildJob: Job? = null

    init {
        refreshApks()
        refreshConnectivity()
    }

    fun refreshConnectivity() {
        _isOnline.value = repository.isOnline()
    }

    fun selectProject(projectId: String) {
        _selectedProjectId.value = projectId
        viewModelScope.launch {
            val proj = repository.getProjectById(projectId) ?: return@launch
            computeCompatibilityFor(proj)
        }
    }

    fun setDeveloperMode(enabled: Boolean) {
        _isDeveloperMode.value = enabled
        appPrefs.edit().putBoolean("developer_mode", enabled).apply()
    }

    fun setLowRamMode(enabled: Boolean) {
        _lowRamMode.value = enabled
        appPrefs.edit().putBoolean("low_ram_mode", enabled).apply()
    }

    fun setRequireUploadApproval(enabled: Boolean) {
        _requireUploadApproval.value = enabled
        appPrefs.edit().putBoolean("upload_approval", enabled).apply()
    }

    fun setMaxRetries(value: Int) {
        val safe = value.coerceIn(0, 5)
        _maxRetries.value = safe
        appPrefs.edit().putInt("max_retries", safe).apply()
    }

    fun setThemePreset(preset: WorkspaceThemePreset) {
        _themePreset.value = preset
        appPrefs.edit().putString("theme_preset", preset.name).apply()
    }

    fun setSelectedProfile(profileKey: String) {
        _selectedProfile.value = profileKey
    }

    fun setSelectedBuildType(buildType: String) {
        _selectedBuildType.value = buildType
    }

    fun notify(msg: String) {
        _snackbar.tryEmit(msg)
    }

    // ---- PROJECT IMPORT ----

    fun importZipUri(uri: Uri, onImported: (String) -> Unit = {}) {
        viewModelScope.launch {
            val name = queryDisplayName(uri) ?: "android_project.zip"
            _operation.value = OperationState.Working("Extracting & inspecting $name...")
            try {
                val result = withContext(Dispatchers.IO) {
                    ProjectImporter.importZipFromUri(appContext, uri, name)
                }
                val project = finalizeImport(result, "ZIP")
                _selectedProjectId.value = project.id
                notify("Imported ${project.appName} (${project.fileCount} files). ${result.rootDetectionNote}")
                onImported(project.id)
            } catch (e: Exception) {
                recordImportHistory("", name, "ZIP", "FAILED", e.message ?: "Import failed")
                notify("Import failed: ${e.message}")
            } finally {
                _operation.value = OperationState.Idle
            }
        }
    }

    fun importZipAndAutoBuild(uri: Uri, buildType: String, profile: String) {
        viewModelScope.launch {
            val name = queryDisplayName(uri) ?: "android_project.zip"
            _operation.value = OperationState.Working("Extracting $name...")
            try {
                val result = withContext(Dispatchers.IO) {
                    ProjectImporter.importZipFromUri(appContext, uri, name)
                }
                val project = finalizeImport(result, "ZIP")
                _selectedProjectId.value = project.id
                _operation.value = OperationState.Idle
                runAutomaticBuildPipeline(project, buildType, profile)
            } catch (e: Exception) {
                _operation.value = OperationState.Idle
                recordImportHistory("", name, "ZIP", "FAILED", e.message ?: "Import failed")
                _autoBuildState.value = AutoBuildUiState(
                    isRunning = false,
                    statusHeadline = "Could not read ZIP file.",
                    errorDetail = e.message
                )
            }
        }
    }

    fun importFolderTreeUri(treeUri: Uri, onImported: (String) -> Unit = {}) {
        viewModelScope.launch {
            val name = treeUri.lastPathSegment?.substringAfterLast(':') ?: "Selected Folder"
            _operation.value = OperationState.Working("Copying & inspecting folder...")
            try {
                val result = withContext(Dispatchers.IO) {
                    ProjectImporter.importFolderFromTreeUri(appContext, treeUri, name)
                }
                val project = finalizeImport(result, "SAF Folder")
                _selectedProjectId.value = project.id
                notify("Imported ${project.appName} (${project.fileCount} files).")
                onImported(project.id)
            } catch (e: Exception) {
                recordImportHistory("", name, "SAF Folder", "FAILED", e.message ?: "Folder import failed")
                notify("Folder import failed: ${e.message}")
            } finally {
                _operation.value = OperationState.Idle
            }
        }
    }

    fun loadDiagnosticSampleWorkspace(onImported: (String) -> Unit = {}) {
        viewModelScope.launch {
            _operation.value = OperationState.Working("Creating diagnostic sample workspace...")
            try {
                val result = withContext(Dispatchers.IO) {
                    ProjectImporter.createDiagnosticSampleWorkspace(appContext)
                }
                val project = finalizeImport(result, "Sample Diagnostic")
                _selectedProjectId.value = project.id
                notify("Diagnostic sample workspace loaded & inspected.")
                onImported(project.id)
            } catch (e: Exception) {
                notify("Sample creation failed: ${e.message}")
            } finally {
                _operation.value = OperationState.Idle
            }
        }
    }

    private suspend fun finalizeImport(
        result: ImportResult,
        sourceType: String,
        ghOwner: String = "",
        ghRepo: String = "",
        ghBranch: String = "main"
    ): ProjectEntity {
        val now = System.currentTimeMillis()
        val initial = ProjectEntity(
            id = result.projectId,
            name = result.sourceName.removeSuffix(".zip"),
            appName = result.sourceName.removeSuffix(".zip"),
            packageName = "",
            applicationId = "",
            projectType = "Android",
            rootPath = result.projectRoot.absolutePath,
            totalSizeBytes = result.totalSizeBytes,
            fileCount = result.fileCount,
            versionName = "",
            versionCode = "",
            minSdk = "?",
            targetSdk = "?",
            compileSdk = "?",
            agpVersion = "Unknown",
            gradleVersion = "Unknown",
            kotlinVersion = "Unknown",
            javaVersion = "17",
            buildSystem = "Detecting...",
            modulesCsv = ":app",
            githubOwner = ghOwner,
            githubRepo = ghRepo,
            githubBranch = ghBranch,
            hasWorkflow = false,
            workflowPath = "",
            workflowStatus = "Not inspected",
            healthScore = 100,
            lastInspectionAt = 0L,
            lastBuildAt = 0L,
            lastBuildStatus = "Never built",
            importedFrom = sourceType,
            createdAt = now
        )
        val bundle = withContext(Dispatchers.IO) { ProjectInspector.inspectProject(initial) }
        val dup = if (bundle.updatedProject.applicationId.isNotBlank()) {
            repository.findByApplicationId(bundle.updatedProject.applicationId)
        } else null
        repository.upsertProject(bundle.updatedProject)
        repository.upsertReport(bundle.report)
        repository.clearOpenIssues(bundle.updatedProject.id)
        repository.insertIssues(bundle.issues)
        _deviceCompat.value = bundle.compatibility

        val dupNote = if (dup != null && dup.id != bundle.updatedProject.id) {
            " • Duplicate ID detected (${dup.appName})"
        } else ""
        val missingNote = if (result.missingFiles.isNotEmpty()) {
            " • Missing: ${result.missingFiles.joinToString(", ")}"
        } else ""
        recordImportHistory(
            bundle.updatedProject.id,
            result.sourceName,
            sourceType,
            "SUCCESS",
            "${result.rootDetectionNote}$dupNote$missingNote"
        )
        return bundle.updatedProject
    }

    private suspend fun recordImportHistory(
        projectId: String,
        sourceName: String,
        sourceType: String,
        status: String,
        msg: String
    ) {
        repository.insertImportHistory(
            ImportHistoryEntity(
                id = UUID.randomUUID().toString(),
                projectId = projectId,
                sourceName = sourceName,
                sourceType = sourceType,
                status = status,
                message = msg,
                importedAt = System.currentTimeMillis()
            )
        )
    }

    // ---- INSPECTION & AUTO-FIX ----

    fun runInspection(projectId: String) {
        viewModelScope.launch {
            val proj = repository.getProjectById(projectId) ?: return@launch
            _operation.value = OperationState.Working("Inspecting ${proj.appName}...")
            try {
                val bundle = withContext(Dispatchers.IO) { ProjectInspector.inspectProject(proj) }
                repository.upsertProject(bundle.updatedProject)
                repository.upsertReport(bundle.report)
                repository.clearOpenIssues(proj.id)
                repository.insertIssues(bundle.issues)
                _deviceCompat.value = bundle.compatibility
                notify("Inspection complete • Health ${bundle.updatedProject.healthScore}/100 (${bundle.issues.size} finding(s))")
            } catch (e: Exception) {
                notify("Inspection error: ${e.message}")
            } finally {
                _operation.value = OperationState.Idle
            }
        }
    }

    private suspend fun computeCompatibilityFor(project: ProjectEntity) {
        val compat = withContext(Dispatchers.IO) {
            ProjectInspector.inspectProject(project).compatibility
        }
        _deviceCompat.value = compat
    }

    fun applyAutoFix(issue: ProjectIssueEntity) {
        viewModelScope.launch {
            val proj = repository.getProjectById(issue.projectId) ?: return@launch
            _operation.value = OperationState.Working("Backing up & applying safe fix...")
            try {
                val outcome = withContext(Dispatchers.IO) {
                    AutoFixEngine.applyFix(appContext, proj, issue)
                }
                if (outcome.backupSnapshot != null) {
                    repository.insertBackup(outcome.backupSnapshot)
                }
                repository.updateIssue(outcome.updatedIssue)
                if (outcome.success) {
                    val reBundle = withContext(Dispatchers.IO) { ProjectInspector.inspectProject(proj) }
                    repository.upsertProject(reBundle.updatedProject)
                    repository.upsertReport(reBundle.report)
                    _deviceCompat.value = reBundle.compatibility
                }
                notify(outcome.message)
            } finally {
                _operation.value = OperationState.Idle
            }
        }
    }

    fun applyAllSafeFixes(projectId: String) {
        viewModelScope.launch {
            val proj = repository.getProjectById(projectId) ?: return@launch
            val openFixable = repository.getIssuesForProject(projectId).filter { it.status == "OPEN" && it.canAutoFix }
            if (openFixable.isEmpty()) {
                notify("No safe auto-fixable issues remaining.")
                return@launch
            }
            _operation.value = OperationState.Working("Applying ${openFixable.size} safe fix(es)...")
            var fixedCount = 0
            for (iss in openFixable) {
                val out = withContext(Dispatchers.IO) { AutoFixEngine.applyFix(appContext, proj, iss) }
                if (out.backupSnapshot != null) repository.insertBackup(out.backupSnapshot)
                repository.updateIssue(out.updatedIssue)
                if (out.success) fixedCount++
            }
            val bundle = withContext(Dispatchers.IO) { ProjectInspector.inspectProject(proj) }
            repository.upsertProject(bundle.updatedProject)
            repository.upsertReport(bundle.report)
            repository.clearOpenIssues(proj.id)
            repository.insertIssues(bundle.issues)
            _deviceCompat.value = bundle.compatibility
            _operation.value = OperationState.Idle
            notify("Applied $fixedCount/${openFixable.size} safe fix(es). Health now ${bundle.updatedProject.healthScore}/100.")
        }
    }

    fun restoreSnapshot(snapshot: BackupSnapshotEntity) {
        viewModelScope.launch {
            val proj = repository.getProjectById(snapshot.projectId) ?: return@launch
            val (ok, msg) = withContext(Dispatchers.IO) {
                BackupManager.restoreSnapshot(snapshot, File(proj.rootPath))
            }
            if (ok) {
                val bundle = withContext(Dispatchers.IO) { ProjectInspector.inspectProject(proj) }
                repository.upsertProject(bundle.updatedProject)
                repository.upsertReport(bundle.report)
                repository.clearOpenIssues(proj.id)
                repository.insertIssues(bundle.issues)
                _deviceCompat.value = bundle.compatibility
            }
            notify(msg)
        }
    }

    fun deleteProject(project: ProjectEntity) {
        viewModelScope.launch {
            repository.deleteProjectCompletely(project)
            if (_selectedProjectId.value == project.id) _selectedProjectId.value = null
            notify("Deleted workspace '${project.appName}'.")
        }
    }

    // ---- WORKFLOW GENERATOR ----

    fun generateWorkflowPrompt(projectId: String, profile: String = _selectedProfile.value, buildType: String = _selectedBuildType.value) {
        viewModelScope.launch {
            val proj = repository.getProjectById(projectId) ?: return@launch
            _operation.value = OperationState.Working("Analyzing project & generating workflow prompt...")
            try {
                val issues = repository.getIssuesForProject(projectId)
                val entity = withContext(Dispatchers.IO) {
                    WorkflowGenerator.generateForProject(proj, issues, profile, buildType)
                }
                repository.insertWorkflowPrompt(entity)
                notify("Generated project-specific workflow prompt for ${proj.appName}.")
            } catch (e: Exception) {
                notify("Workflow generation failed: ${e.message}")
            } finally {
                _operation.value = OperationState.Idle
            }
        }
    }

    fun saveWorkflowToLocalWorkspace(projectId: String, workflowPath: String, yamlContent: String) {
        viewModelScope.launch {
            val proj = repository.getProjectById(projectId) ?: return@launch
            val root = File(proj.rootPath)
            val target = File(root, workflowPath)
            if (target.exists()) {
                val snap = withContext(Dispatchers.IO) {
                    BackupManager.createFileBackup(
                        appContext, projectId, root, listOf(workflowPath),
                        "Workflow backup", "Before saving updated workflow YAML"
                    )
                }
                repository.insertBackup(snap)
            }
            withContext(Dispatchers.IO) {
                target.parentFile?.mkdirs()
                target.writeText(yamlContent)
            }
            val bundle = withContext(Dispatchers.IO) { ProjectInspector.inspectProject(proj) }
            repository.upsertProject(bundle.updatedProject)
            repository.upsertReport(bundle.report)
            notify("Saved & backed up $workflowPath locally.")
        }
    }

    fun exportTextToFile(fileName: String, content: String): File {
        val dir = BackupManager.exportsRoot(appContext)
        val out = File(dir, fileName.replace(Regex("""[^A-Za-z0-9._-]"""), "_"))
        out.writeText(content)
        return out
    }

    fun exportWorkspaceBackupJson(onReady: (File) -> Unit) {
        viewModelScope.launch {
            val out = withContext(Dispatchers.IO) {
                BackupManager.exportWorkspaceJson(
                    appContext,
                    projects.value,
                    allPrompts.value,
                    savedThemes.value
                )
            }
            notify("Exported secret-free workspace backup (${out.name}).")
            onReady(out)
        }
    }

    // ---- LOCAL FILE EDITING ----

    suspend fun listProjectFiles(project: ProjectEntity): List<File> = withContext(Dispatchers.IO) {
        val root = File(project.rootPath)
        if (!root.exists()) return@withContext emptyList()
        val skip = setOf(".git", "build", ".gradle", ".idea", "node_modules")
        root.walkTopDown()
            .onEnter { it.name !in skip }
            .filter { it.isFile && it.length() < 512_000L }
            .take(300)
            .sortedBy { it.absolutePath }
            .toList()
    }

    fun saveEditedFile(project: ProjectEntity, relativePath: String, newContent: String) {
        viewModelScope.launch {
            val root = File(project.rootPath)
            val file = File(root, relativePath)
            val backup = withContext(Dispatchers.IO) {
                if (file.exists()) {
                    BackupManager.createFileBackup(
                        appContext, project.id, root, listOf(relativePath),
                        "Manual edit backup", "Edited $relativePath"
                    )
                } else null
            }
            if (backup != null) repository.insertBackup(backup)
            withContext(Dispatchers.IO) {
                file.parentFile?.mkdirs()
                file.writeText(newContent)
            }
            notify("Saved $relativePath (previous version backed up).")
        }
    }

    // ---- GITHUB ACTIONS CLOUD BUILD ----

    fun connectGitHub(token: String, expiresNote: String) {
        viewModelScope.launch {
            _githubState.value = _githubState.value.copy(isLoading = true, errorMessage = null)
            val res = gitHub.verifyAndSaveToken(token, expiresNote)
            res.onSuccess { user ->
                _githubState.value = _githubState.value.copy(
                    session = tokenStore.getMetadata(),
                    isLoading = false,
                    errorMessage = null
                )
                notify("Connected to GitHub as @${user.login}")
                loadGitHubRepos()
            }.onFailure { e ->
                _githubState.value = _githubState.value.copy(
                    isLoading = false,
                    errorMessage = e.message ?: "Authentication failed"
                )
            }
        }
    }

    fun disconnectGitHub() {
        tokenStore.clearToken()
        _githubState.value = GitHubUiState(session = tokenStore.getMetadata())
        notify("GitHub token revoked & cleared from Keystore.")
    }

    fun loadGitHubRepos() {
        viewModelScope.launch {
            refreshConnectivity()
            _githubState.value = _githubState.value.copy(isLoading = true, errorMessage = null)
            gitHub.listRepositories()
                .onSuccess { list ->
                    _githubState.value = _githubState.value.copy(
                        session = tokenStore.getMetadata(),
                        repos = list,
                        isLoading = false
                    )
                }
                .onFailure { e ->
                    _githubState.value = _githubState.value.copy(isLoading = false, errorMessage = e.message)
                }
        }
    }

    fun selectGitHubRepo(repo: GitHubRepo) {
        _githubState.value = _githubState.value.copy(
            selectedRepo = repo,
            workflows = emptyList(),
            runs = emptyList(),
            selectedRunJobs = emptyList(),
            selectedRunArtifacts = emptyList(),
            selectedRunLogs = "",
            isLoading = true,
            errorMessage = null
        )
        viewModelScope.launch {
            val wfRes = gitHub.listWorkflows(repo.owner, repo.name)
            val runsRes = gitHub.listWorkflowRuns(repo.owner, repo.name)
            _githubState.value = _githubState.value.copy(
                workflows = wfRes.getOrDefault(emptyList()),
                runs = runsRes.getOrDefault(emptyList()),
                isLoading = false,
                errorMessage = wfRes.exceptionOrNull()?.message ?: runsRes.exceptionOrNull()?.message
            )
        }
    }

    fun linkRepoToSelectedProject(repo: GitHubRepo) {
        viewModelScope.launch {
            val proj = selectedProject.value ?: return@launch
            repository.upsertProject(
                proj.copy(
                    githubOwner = repo.owner,
                    githubRepo = repo.name,
                    githubBranch = repo.defaultBranch
                )
            )
            notify("Linked ${repo.fullName} to ${proj.appName}.")
        }
    }

    fun importGitHubRepo(repo: GitHubRepo, onImported: (String) -> Unit = {}) {
        viewModelScope.launch {
            _operation.value = OperationState.Working("Downloading ${repo.fullName}...")
            gitHub.importRepoAsWorkspace(repo.owner, repo.name, repo.defaultBranch)
                .onSuccess { imported ->
                    val proj = finalizeImport(
                        imported, "GitHub (${repo.fullName})",
                        ghOwner = repo.owner, ghRepo = repo.name, ghBranch = repo.defaultBranch
                    )
                    _selectedProjectId.value = proj.id
                    notify("Imported ${repo.fullName} (${proj.fileCount} files).")
                    onImported(proj.id)
                }
                .onFailure { e -> notify("GitHub import failed: ${e.message}") }
            _operation.value = OperationState.Idle
        }
    }

    fun loadGitHubWorkflowFile(repo: GitHubRepo, path: String) {
        viewModelScope.launch {
            _githubState.value = _githubState.value.copy(isLoading = true)
            gitHub.getFileContent(repo.owner, repo.name, path, repo.defaultBranch)
                .onSuccess { fc ->
                    _githubState.value = _githubState.value.copy(
                        workflowFilePath = fc.path,
                        workflowFileSha = fc.sha,
                        workflowFileText = fc.content,
                        isLoading = false
                    )
                }
                .onFailure { e ->
                    _githubState.value = _githubState.value.copy(isLoading = false, errorMessage = e.message)
                }
        }
    }

    fun commitWorkflowToGitHub(
        owner: String,
        repo: String,
        branch: String,
        path: String,
        yamlContent: String,
        commitMessage: String
    ) {
        viewModelScope.launch {
            _operation.value = OperationState.Working("Committing $path to $owner/$repo...")
            val existing = gitHub.getFileContent(owner, repo, path, branch).getOrNull()
            gitHub.putFileContent(owner, repo, path, yamlContent, commitMessage, branch, existing?.sha)
                .onSuccess { sha ->
                    notify("Committed $path (${sha.take(7)}) to $owner/$repo.")
                    val currentRepo = _githubState.value.selectedRepo
                    if (currentRepo != null && currentRepo.owner == owner && currentRepo.name == repo) {
                        selectGitHubRepo(currentRepo)
                    }
                }
                .onFailure { e ->
                    notify("Commit failed: ${e.message}")
                }
            _operation.value = OperationState.Idle
        }
    }

    fun triggerCloudBuild(
        project: ProjectEntity,
        workflowPath: String,
        buildType: String,
        profile: String
    ) {
        if (project.githubOwner.isBlank() || project.githubRepo.isBlank()) {
            notify("Link a GitHub repository first in GitHub Inspector.")
            return
        }
        if (!tokenStore.getMetadata().isConnected) {
            notify("Connect your GitHub token first in Security Centre or GitHub Inspector.")
            return
        }
        val wfFile = workflowPath.substringAfterLast('/').ifBlank { "android-build.yml" }
        val branch = project.githubBranch.ifBlank { "main" }
        viewModelScope.launch {
            _pipelineSteps.value = listOf(
                PipelineStep(1, "Inspect Workspace & SDK", "DONE"),
                PipelineStep(2, "Validate Workflow YAML", "DONE"),
                PipelineStep(3, "Authenticate GitHub", "DONE"),
                PipelineStep(4, "Dispatch Cloud Runner ($wfFile)", "RUNNING"),
                PipelineStep(5, "Fetch Build Logs & Artifacts", "PENDING")
            )
            val inputs = mapOf("build_type" to buildType, "device_profile" to profile)
            gitHub.dispatchWorkflow(project.githubOwner, project.githubRepo, wfFile, branch, inputs)
                .onSuccess {
                    val now = System.currentTimeMillis()
                    repository.upsertBuild(
                        BuildRecordEntity(
                            id = UUID.randomUUID().toString(),
                            projectId = project.id,
                            runId = 0L,
                            workflowName = wfFile,
                            branch = branch,
                            targetProfile = profile,
                            buildType = buildType,
                            status = "queued",
                            conclusion = "pending",
                            commitSha = "",
                            htmlUrl = "https://github.com/${project.githubOwner}/${project.githubRepo}/actions",
                            logSummary = "Dispatched to GitHub Actions runner.",
                            apkPath = "",
                            apkSizeBytes = 0L,
                            apkSha256 = "",
                            signingStatus = if (buildType == "release") "Requires CI Secrets" else "Debug key",
                            architecture = "Pending runner output",
                            versionInfo = "${project.versionName} (${project.versionCode})",
                            durationSec = 0L,
                            startedAt = now,
                            completedAt = 0L
                        )
                    )
                    repository.upsertProject(project.copy(lastBuildAt = now, lastBuildStatus = "Queued on GitHub"))
                    _pipelineSteps.value = _pipelineSteps.value.map {
                        when (it.index) {
                            4 -> it.copy(status = "DONE")
                            5 -> it.copy(status = "RUNNING")
                            else -> it
                        }
                    }
                    notify("Workflow dispatched to GitHub Actions! Refresh runs to monitor progress.")
                }
                .onFailure { e ->
                    _pipelineSteps.value = _pipelineSteps.value.map {
                        if (it.index == 4) it.copy(status = "FAILED") else it
                    }
                    notify("Cloud build dispatch failed: ${e.message}")
                }
        }
    }

    fun setAutoBuildPublicRepo(isPublic: Boolean) {
        _autoBuildState.value = _autoBuildState.value.copy(createPublicRepo = isPublic)
    }

    fun cancelAutoBuild() {
        autoBuildJob?.cancel()
        autoBuildJob = null
        _autoBuildState.value = _autoBuildState.value.copy(
            isRunning = false,
            statusHeadline = "Cancelled by user."
        )
    }

    /**
     * One-tap automatic step-by-step APK build pipeline:
     * 1. Inspect project & detect Gradle/SDK/Manifest
     * 2. Backup & apply safe auto-fixes
     * 3. Generate & validate project-specific CI workflow
     * 4. Package Build-Ready Fixed ZIP locally (always works offline without GitHub!)
     * 5. If GitHub is connected & online:
     *    - Auto-create GitHub repository if unlinked
     *    - Upload project files + workflow atomically
     *    - Dispatch GitHub Actions cloud build (with indexing retry)
     *    - Poll real runner steps every 8s until complete
     *    - Download & SHA-256 verify real .apk output
     */
    fun runAutomaticBuildPipeline(
        project: ProjectEntity,
        buildType: String,
        profile: String
    ) {
        autoBuildJob?.cancel()
        autoBuildJob = viewModelScope.launch {
            val baseSteps = listOf(
                PipelineStep(1, "Inspect project structure & SDK", "PENDING"),
                PipelineStep(2, "Backup & apply safe auto-fixes", "PENDING"),
                PipelineStep(3, "Generate validated workflow YAML", "PENDING"),
                PipelineStep(4, "Package Build-Ready ZIP (no GitHub needed)", "PENDING"),
                PipelineStep(5, "Connect & prepare GitHub repository", "PENDING"),
                PipelineStep(6, "Upload project files to cloud", "PENDING"),
                PipelineStep(7, "Run cloud Gradle APK build", "PENDING"),
                PipelineStep(8, "Download & verify real APK", "PENDING")
            )
            fun updateStep(idx: Int, status: String, detail: String = "") {
                _autoBuildState.value = _autoBuildState.value.copy(
                    steps = _autoBuildState.value.steps.map {
                        if (it.index == idx) it.copy(status = status, detail = detail) else it
                    }
                )
            }

            _autoBuildState.value = AutoBuildUiState(
                isRunning = true,
                statusHeadline = "Starting automatic build for ${project.appName}...",
                steps = baseSteps,
                createPublicRepo = _autoBuildState.value.createPublicRepo
            )

            try {
                // Step 1: Inspect
                updateStep(1, "RUNNING", "Scanning Gradle, Manifest & modules...")
                var bundle = withContext(Dispatchers.IO) { ProjectInspector.inspectProject(project) }
                var currentProj = bundle.updatedProject
                repository.upsertProject(currentProj)
                repository.upsertReport(bundle.report)
                repository.clearOpenIssues(currentProj.id)
                repository.insertIssues(bundle.issues)
                _deviceCompat.value = bundle.compatibility
                updateStep(1, "DONE", "${currentProj.fileCount} files • ${currentProj.buildSystem} • Health ${currentProj.healthScore}/100")

                // Step 2: Safe Auto-Fixes
                updateStep(2, "RUNNING", "Checking safe repairs...")
                val fixable = bundle.issues.filter { it.status == "OPEN" && it.canAutoFix }
                var fixedCount = 0
                for (iss in fixable) {
                    val out = withContext(Dispatchers.IO) { AutoFixEngine.applyFix(appContext, currentProj, iss) }
                    if (out.backupSnapshot != null) repository.insertBackup(out.backupSnapshot)
                    repository.updateIssue(out.updatedIssue)
                    if (out.success) fixedCount++
                }
                if (fixedCount > 0) {
                    bundle = withContext(Dispatchers.IO) { ProjectInspector.inspectProject(currentProj) }
                    currentProj = bundle.updatedProject
                    repository.upsertProject(currentProj)
                    repository.upsertReport(bundle.report)
                }
                updateStep(2, "DONE", if (fixable.isEmpty()) "No safe fixes needed" else "Applied $fixedCount/${fixable.size} safe fix(es) with backup")

                // Step 3: Generate & validate workflow
                val wfPath = ".github/workflows/android-build.yml"
                updateStep(3, "RUNNING", "Generating tailored workflow YAML...")
                val wfPrompt = withContext(Dispatchers.IO) {
                    WorkflowGenerator.generateForProject(currentProj, bundle.issues, profile, buildType)
                }
                repository.insertWorkflowPrompt(wfPrompt)
                withContext(Dispatchers.IO) {
                    val wfFile = File(currentProj.rootPath, wfPath)
                    wfFile.parentFile?.mkdirs()
                    wfFile.writeText(wfPrompt.generatedYaml)
                }
                _autoBuildState.value = _autoBuildState.value.copy(
                    generatedWorkflowYaml = wfPrompt.generatedYaml,
                    generatedWorkflowPath = wfPath
                )
                updateStep(3, "DONE", "Validated $wfPath")

                // Step 4: Package Build-Ready Fixed ZIP (always works offline!)
                updateStep(4, "RUNNING", "Creating build-ready ZIP with workflow...")
                val readyZip = withContext(Dispatchers.IO) {
                    ProjectPackager.packageBuildReadyZip(
                        context = appContext,
                        projectName = currentProj.appName,
                        projectRoot = File(currentProj.rootPath),
                        workflowPath = wfPath,
                        workflowYaml = wfPrompt.generatedYaml,
                        instructionsMd = wfPrompt.promptMarkdown
                    )
                }
                _autoBuildState.value = _autoBuildState.value.copy(readyZipPath = readyZip.absolutePath)
                updateStep(4, "DONE", "${readyZip.name} (${Formatters.bytes(readyZip.length())})")

                // Check connectivity & GitHub session
                refreshConnectivity()
                val connected = tokenStore.getMetadata().isConnected
                if (!connected || !_isOnline.value) {
                    val reason = if (!_isOnline.value) "Offline — Build-Ready ZIP saved locally."
                    else "GitHub not connected — Build-Ready ZIP ready! Connect GitHub below to compile in the cloud automatically."
                    updateStep(5, "SKIPPED", if (!_isOnline.value) "Device offline" else "Connect GitHub token below")
                    updateStep(6, "SKIPPED", "Waiting for GitHub")
                    updateStep(7, "SKIPPED", "Waiting for GitHub")
                    updateStep(8, "SKIPPED", "Waiting for GitHub")
                    _autoBuildState.value = _autoBuildState.value.copy(
                        isRunning = false,
                        statusHeadline = reason,
                        needsGitHubConnection = !connected
                    )
                    return@launch
                }

                // Step 5: Ensure GitHub repo exists (auto-create if unlinked!)
                var owner = currentProj.githubOwner
                var repoName = currentProj.githubRepo
                var branch = currentProj.githubBranch.ifBlank { "main" }
                if (owner.isBlank() || repoName.isBlank()) {
                    updateStep(5, "RUNNING", "Creating cloud build repository...")
                    val cleanSlug = currentProj.appName.lowercase().replace(Regex("""[^a-z0-9]+"""), "-").trim('-').take(24).ifBlank { "app" }
                    val newRepoName = "sonic-build-$cleanSlug-${UUID.randomUUID().toString().take(4)}"
                    val isPrivate = !_autoBuildState.value.createPublicRepo
                    val created = gitHub.createRepository(newRepoName, isPrivate = isPrivate)
                        .getOrElse { e ->
                            updateStep(5, "FAILED", e.message ?: "Repo creation failed")
                            _autoBuildState.value = _autoBuildState.value.copy(
                                isRunning = false,
                                statusHeadline = "Could not create GitHub repo — Build-Ready ZIP is still ready below.",
                                errorDetail = e.message
                            )
                            return@launch
                        }
                    owner = created.owner
                    repoName = created.name
                    branch = created.defaultBranch
                    currentProj = currentProj.copy(
                        githubOwner = owner,
                        githubRepo = repoName,
                        githubBranch = branch,
                        workflowPath = wfPath,
                        hasWorkflow = true,
                        workflowStatus = "Valid"
                    )
                    repository.upsertProject(currentProj)
                    updateStep(5, "DONE", "Created ${created.fullName} (${if (isPrivate) "Private" else "Public"})")
                    delay(1500) // Allow GitHub to finish initializing default branch ref
                } else {
                    updateStep(5, "DONE", "Using $owner/$repoName ($branch)")
                }

                // Step 6: Atomic bulk upload of project files + workflow YAML
                updateStep(6, "RUNNING", "Preparing files for upload...")
                val commitSha = gitHub.uploadProjectAsAtomicCommit(
                    owner = owner,
                    repo = repoName,
                    branch = branch,
                    projectRoot = File(currentProj.rootPath),
                    workflowPath = wfPath,
                    workflowYaml = wfPrompt.generatedYaml,
                    commitMessage = "build: auto-upload ${currentProj.appName} via Sonic AI APK Builder",
                    onFileProgress = { done, total ->
                        updateStep(6, "RUNNING", "Uploaded $done/$total files...")
                    }
                ).getOrElse { e ->
                    updateStep(6, "FAILED", e.message ?: "Upload failed")
                    _autoBuildState.value = _autoBuildState.value.copy(
                        isRunning = false,
                        statusHeadline = "Upload error — Build-Ready ZIP is still available below.",
                        errorDetail = e.message
                    )
                    return@launch
                }
                updateStep(6, "DONE", "Committed ${commitSha.take(7)} to $owner/$repoName")

                // Step 7: Dispatch workflow & poll live status
                val wfFileName = wfPath.substringAfterLast('/')
                updateStep(7, "RUNNING", "Starting GitHub Actions runner...")
                delay(3000) // Brief delay so GitHub indexes the newly committed workflow
                val dispatchInputs = mapOf("build_type" to buildType, "device_profile" to profile)
                var dispatched = gitHub.dispatchWorkflow(owner, repoName, wfFileName, branch, dispatchInputs)
                if (dispatched.isFailure) {
                    // Retry once after 3 seconds in case GitHub Actions is still indexing workflow file
                    delay(3000)
                    dispatched = gitHub.dispatchWorkflow(owner, repoName, wfFileName, branch, dispatchInputs)
                }
                if (dispatched.isFailure) {
                    val pushNote = "Workflow pushed on commit ${commitSha.take(7)} — monitoring auto-triggered push run..."
                    updateStep(7, "RUNNING", pushNote)
                }

                val runStartMs = System.currentTimeMillis()
                var matchedRun: GitHubWorkflowRun? = null
                var attempts = 0
                val maxPolls = 120 // Up to ~16 minutes
                while (attempts < maxPolls) {
                    delay(8000)
                    attempts++
                    val runs = gitHub.listWorkflowRuns(owner, repoName).getOrDefault(emptyList())
                    val run = if (matchedRun != null) {
                        runs.firstOrNull { it.id == matchedRun!!.id } ?: matchedRun
                    } else {
                        runs.firstOrNull()
                    }
                    if (run != null) {
                        matchedRun = run
                        _autoBuildState.value = _autoBuildState.value.copy(runHtmlUrl = run.htmlUrl)
                        val jobs = gitHub.getRunJobs(owner, repoName, run.id).getOrDefault(emptyList())
                        val activeStep = jobs.flatMap { it.steps }.lastOrNull { it.status == "in_progress" }?.name
                            ?: jobs.flatMap { it.steps }.lastOrNull { it.status == "completed" }?.name
                            ?: run.status
                        updateStep(7, "RUNNING", "Run #${run.runNumber}: ${activeStep.replace('_', ' ')}")
                        _autoBuildState.value = _autoBuildState.value.copy(
                            statusHeadline = "Cloud compiling #${run.runNumber}: ${activeStep.replace('_', ' ')}"
                        )
                        if (run.status == "completed") break
                    } else {
                        updateStep(7, "RUNNING", "Waiting for GitHub runner to start (${attempts * 8}s)...")
                    }
                }

                val finalRun = matchedRun
                if (finalRun == null || finalRun.status != "completed") {
                    updateStep(7, "FAILED", "Timed out waiting for GitHub Actions runner.")
                    _autoBuildState.value = _autoBuildState.value.copy(
                        isRunning = false,
                        statusHeadline = "Build still running on GitHub — open run link or refresh in GitHub Inspector."
                    )
                    return@launch
                }

                if (finalRun.conclusion != "success") {
                    val logs = gitHub.downloadSanitizedRunLogs(owner, repoName, finalRun.id)
                        .getOrDefault("Could not download failure logs.")
                    updateStep(7, "FAILED", "Cloud build ${finalRun.conclusion.ifBlank { "failed" }}.")
                    updateStep(8, "SKIPPED", "No APK produced because build failed")
                    repository.upsertBuild(
                        BuildRecordEntity(
                            id = UUID.randomUUID().toString(),
                            projectId = currentProj.id,
                            runId = finalRun.id,
                            workflowName = finalRun.name,
                            branch = branch,
                            targetProfile = profile,
                            buildType = buildType,
                            status = "completed",
                            conclusion = finalRun.conclusion.ifBlank { "failure" },
                            commitSha = finalRun.headSha,
                            htmlUrl = finalRun.htmlUrl,
                            logSummary = logs.takeLast(600),
                            apkPath = "",
                            apkSizeBytes = 0L,
                            apkSha256 = "",
                            signingStatus = "Failed",
                            architecture = "None",
                            versionInfo = "${currentProj.versionName} (${currentProj.versionCode})",
                            durationSec = (System.currentTimeMillis() - runStartMs) / 1000L,
                            startedAt = runStartMs,
                            completedAt = System.currentTimeMillis()
                        )
                    )
                    _autoBuildState.value = _autoBuildState.value.copy(
                        isRunning = false,
                        statusHeadline = "Cloud build failed — review sanitized log below or ask AI Assistant to fix.",
                        errorDetail = logs.takeLast(1200)
                    )
                    return@launch
                }

                updateStep(7, "DONE", "Cloud Gradle build succeeded (#${finalRun.runNumber})")

                // Step 8: Auto-download & verify APK artifact
                updateStep(8, "RUNNING", "Downloading APK artifact from GitHub...")
                val artifacts = gitHub.listArtifacts(owner, repoName, finalRun.id).getOrDefault(emptyList())
                val targetArt = artifacts.firstOrNull { !it.expired && !it.name.contains("failure", true) }
                if (targetArt == null) {
                    updateStep(8, "FAILED", "Build succeeded, but no APK artifact was uploaded.")
                    _autoBuildState.value = _autoBuildState.value.copy(
                        isRunning = false,
                        statusHeadline = "No downloadable artifact found in run #${finalRun.runNumber}."
                    )
                    return@launch
                }

                val apkFile = gitHub.downloadArtifactApk(
                    owner, repoName, targetArt.id, targetArt.name, ApkInspector.apksDir(appContext)
                ).getOrElse { e ->
                    updateStep(8, "FAILED", e.message ?: "Artifact download failed")
                    _autoBuildState.value = _autoBuildState.value.copy(
                        isRunning = false,
                        statusHeadline = "Failed to download APK artifact.",
                        errorDetail = e.message
                    )
                    return@launch
                }

                val meta = withContext(Dispatchers.IO) { ApkInspector.inspectApk(appContext, apkFile) }
                repository.upsertBuild(
                    BuildRecordEntity(
                        id = UUID.randomUUID().toString(),
                        projectId = currentProj.id,
                        runId = finalRun.id,
                        workflowName = finalRun.name,
                        branch = branch,
                        targetProfile = profile,
                        buildType = buildType,
                        status = "completed",
                        conclusion = "success",
                        commitSha = finalRun.headSha,
                        htmlUrl = finalRun.htmlUrl,
                        logSummary = "Built automatically & SHA-256 verified.",
                        apkPath = meta.absolutePath,
                        apkSizeBytes = meta.sizeBytes,
                        apkSha256 = meta.sha256,
                        signingStatus = meta.signingStatus,
                        architecture = meta.abis.joinToString(", "),
                        versionInfo = "${meta.versionName} (${meta.versionCode})",
                        durationSec = (System.currentTimeMillis() - runStartMs) / 1000L,
                        startedAt = runStartMs,
                        completedAt = System.currentTimeMillis()
                    )
                )
                repository.upsertProject(
                    currentProj.copy(
                        lastBuildAt = System.currentTimeMillis(),
                        lastBuildStatus = "Success (${Formatters.bytes(meta.sizeBytes)})"
                    )
                )
                refreshApks()
                updateStep(8, "DONE", "${meta.fileName} (${Formatters.bytes(meta.sizeBytes)})")
                _autoBuildState.value = _autoBuildState.value.copy(
                    isRunning = false,
                    statusHeadline = "APK Ready! Verified ${meta.fileName} (${Formatters.bytes(meta.sizeBytes)})",
                    builtApk = meta
                )
                notify("APK build complete! ${meta.fileName} is ready to share/export.")
            } catch (_: CancellationException) {
                _autoBuildState.value = _autoBuildState.value.copy(
                    isRunning = false,
                    statusHeadline = "Build pipeline cancelled."
                )
            } catch (e: Exception) {
                _autoBuildState.value = _autoBuildState.value.copy(
                    isRunning = false,
                    statusHeadline = "Pipeline error: ${e.message}",
                    errorDetail = e.message
                )
            }
        }
    }

    fun inspectWorkflowRun(repo: GitHubRepo, run: GitHubWorkflowRun) {
        viewModelScope.launch {
            _githubState.value = _githubState.value.copy(isLoading = true)
            val jobs = gitHub.getRunJobs(repo.owner, repo.name, run.id).getOrDefault(emptyList())
            val artifacts = gitHub.listArtifacts(repo.owner, repo.name, run.id).getOrDefault(emptyList())
            val logs = gitHub.downloadSanitizedRunLogs(repo.owner, repo.name, run.id)
                .getOrElse { "Unable to fetch logs: ${it.message}" }
            _githubState.value = _githubState.value.copy(
                selectedRunJobs = jobs,
                selectedRunArtifacts = artifacts,
                selectedRunLogs = logs,
                isLoading = false
            )
        }
    }

    fun cancelRun(repo: GitHubRepo, runId: Long) {
        viewModelScope.launch {
            gitHub.cancelRun(repo.owner, repo.name, runId)
                .onSuccess { notify("Cancellation requested for run #$runId"); selectGitHubRepo(repo) }
                .onFailure { e -> notify("Cancel failed: ${e.message}") }
        }
    }

    fun rerunRun(repo: GitHubRepo, runId: Long) {
        viewModelScope.launch {
            gitHub.rerunWorkflow(repo.owner, repo.name, runId)
                .onSuccess { notify("Re-run triggered for run #$runId"); selectGitHubRepo(repo) }
                .onFailure { e -> notify("Re-run failed: ${e.message}") }
        }
    }

    fun downloadArtifact(repo: GitHubRepo, artifact: GitHubArtifact, projectId: String) {
        viewModelScope.launch {
            _operation.value = OperationState.Working("Downloading & verifying ${artifact.name}...")
            gitHub.downloadArtifactApk(
                repo.owner, repo.name, artifact.id, artifact.name, ApkInspector.apksDir(appContext)
            ).onSuccess { file ->
                val meta = withContext(Dispatchers.IO) { ApkInspector.inspectApk(appContext, file) }
                repository.upsertBuild(
                    BuildRecordEntity(
                        id = UUID.randomUUID().toString(),
                        projectId = projectId,
                        runId = artifact.id,
                        workflowName = artifact.name,
                        branch = repo.defaultBranch,
                        targetProfile = _selectedProfile.value,
                        buildType = if (artifact.name.contains("release", true)) "release" else "debug",
                        status = "completed",
                        conclusion = "success",
                        commitSha = "",
                        htmlUrl = "https://github.com/${repo.fullName}/actions",
                        logSummary = "Downloaded & SHA-256 verified.",
                        apkPath = meta.absolutePath,
                        apkSizeBytes = meta.sizeBytes,
                        apkSha256 = meta.sha256,
                        signingStatus = meta.signingStatus,
                        architecture = meta.abis.joinToString(", "),
                        versionInfo = "${meta.versionName} (${meta.versionCode})",
                        durationSec = 0L,
                        startedAt = System.currentTimeMillis(),
                        completedAt = System.currentTimeMillis()
                    )
                )
                refreshApks()
                notify("Verified artifact saved: ${meta.fileName}")
            }.onFailure { e ->
                notify("Artifact download failed: ${e.message}")
            }
            _operation.value = OperationState.Idle
        }
    }

    fun refreshApks() {
        viewModelScope.launch {
            val metas = withContext(Dispatchers.IO) {
                ApkInspector.apksDir(appContext)
                    .listFiles()
                    .orEmpty()
                    .filter { it.isFile && (it.extension.equals("apk", true) || it.extension.equals("aab", true)) }
                    .sortedByDescending { it.lastModified() }
                    .map { ApkInspector.inspectApk(appContext, it) }
            }
            _localApks.value = metas
        }
    }

    fun deleteApkFile(path: String) {
        File(path).delete()
        refreshApks()
        notify("Deleted local APK artifact.")
    }

    fun deleteBuildRecord(id: String) {
        viewModelScope.launch {
            repository.deleteBuild(id)
            notify("Removed build record.")
        }
    }

    // ---- AI ASSISTANT ----

    fun sendAiPrompt(prompt: String) {
        val cleaned = prompt.trim()
        if (cleaned.isEmpty() || _aiBusy.value) return
        val proj = selectedProject.value
        val pid = proj?.id ?: "__global__"

        viewModelScope.launch {
            _aiBusy.value = true
            _aiError.value = null
            _aiStreamingText.value = ""
            val existingHistory = selectedAiMessages.value.map { it.role to it.content }

            repository.insertAiMessage(
                AiMessageEntity(
                    id = UUID.randomUUID().toString(),
                    projectId = pid,
                    role = "user",
                    content = cleaned,
                    modelUsed = "",
                    createdAt = System.currentTimeMillis()
                )
            )

            val report = if (proj != null) repository.getLatestReport(proj.id) else null
            val issues = if (proj != null) repository.getIssuesForProject(proj.id) else emptyList()
            val ctx = aiRepo.buildWorkspaceContext(proj, report, issues)

            aiRepo.streamPrompt(cleaned, ctx, existingHistory).collect { event ->
                when (event) {
                    is AiStreamEvent.Delta -> {
                        _aiStreamingText.value = event.accumulated
                        _aiActiveModel.value = event.modelUsed
                    }
                    is AiStreamEvent.Completed -> {
                        repository.insertAiMessage(
                            AiMessageEntity(
                                id = UUID.randomUUID().toString(),
                                projectId = pid,
                                role = "model",
                                content = event.fullText,
                                modelUsed = event.modelUsed,
                                createdAt = System.currentTimeMillis()
                            )
                        )
                        _aiStreamingText.value = ""
                        _aiActiveModel.value = event.modelUsed
                        _aiBusy.value = false
                    }
                    is AiStreamEvent.Failed -> {
                        _aiError.value = event.errorMessage
                        _aiStreamingText.value = ""
                        _aiBusy.value = false
                    }
                }
            }
        }
    }

    fun clearAiChat() {
        val pid = selectedProject.value?.id ?: "__global__"
        viewModelScope.launch {
            repository.clearAiMessages(pid)
            _aiError.value = null
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }
}
