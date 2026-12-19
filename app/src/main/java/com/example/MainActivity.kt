package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.security.configureAppCheck
import com.example.ui.components.OfflineBanner
import com.example.ui.components.OperationProgressBanner
import com.example.ui.navigation.Routes
import com.example.ui.screens.ApkManagerScreen
import com.example.ui.screens.AssistantScreen
import com.example.ui.screens.AutoFixCentreScreen
import com.example.ui.screens.BackupRestoreScreen
import com.example.ui.screens.BuildHistoryScreen
import com.example.ui.screens.BuildStudioScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DesignStudioScreen
import com.example.ui.screens.DeviceCompatScreen
import com.example.ui.screens.ErrorCentreScreen
import com.example.ui.screens.FileEditorScreen
import com.example.ui.screens.GitHubInspectorScreen
import com.example.ui.screens.ImportProjectScreen
import com.example.ui.screens.InspectionScreen
import com.example.ui.screens.ModificationStudioScreen
import com.example.ui.screens.PermissionCentreScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.SecurityCentreScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WorkflowGeneratorScreen
import com.example.ui.theme.SonicBuilderTheme
import com.example.ui.viewmodel.DesignStudioViewModel
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.OperationState

private data class BottomTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val mainTabs = listOf(
    BottomTab(Routes.DASHBOARD, "Home", Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    BottomTab(Routes.PROJECTS, "Projects", Icons.Filled.FolderOpen, Icons.Outlined.FolderOpen),
    BottomTab(Routes.BUILD_STUDIO, "Build", Icons.Filled.RocketLaunch, Icons.Outlined.RocketLaunch),
    BottomTab(Routes.DESIGN_STUDIO, "Design", Icons.Filled.Palette, Icons.Outlined.Palette),
    BottomTab(Routes.ASSISTANT, "AI", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before UI, ViewModels, or AI calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            SonicAppRoot()
        }
    }
}

@Composable
private fun SonicAppRoot(
    mainVm: MainViewModel = viewModel(),
    studioVm: DesignStudioViewModel = viewModel()
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val navBackStack by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStack?.destination?.route ?: Routes.DASHBOARD

    val projects by mainVm.projects.collectAsStateWithLifecycle()
    val allIssues by mainVm.allIssues.collectAsStateWithLifecycle()
    val allBuilds by mainVm.allBuilds.collectAsStateWithLifecycle()
    val allBackups by mainVm.allBackups.collectAsStateWithLifecycle()
    val importHistory by mainVm.importHistory.collectAsStateWithLifecycle()
    val savedThemes by mainVm.savedThemes.collectAsStateWithLifecycle()

    val selectedProject by mainVm.selectedProject.collectAsStateWithLifecycle()
    val selectedReport by mainVm.selectedReport.collectAsStateWithLifecycle()
    val selectedIssues by mainVm.selectedIssues.collectAsStateWithLifecycle()
    val selectedPrompts by mainVm.selectedPrompts.collectAsStateWithLifecycle()
    val selectedAiMessages by mainVm.selectedAiMessages.collectAsStateWithLifecycle()

    val isDevMode by mainVm.isDeveloperMode.collectAsStateWithLifecycle()
    val lowRamMode by mainVm.lowRamMode.collectAsStateWithLifecycle()
    val requireApproval by mainVm.requireUploadApproval.collectAsStateWithLifecycle()
    val maxRetries by mainVm.maxRetries.collectAsStateWithLifecycle()
    val themePreset by mainVm.themePreset.collectAsStateWithLifecycle()
    val isOnline by mainVm.isOnline.collectAsStateWithLifecycle()
    val selectedProfile by mainVm.selectedProfile.collectAsStateWithLifecycle()
    val selectedBuildType by mainVm.selectedBuildType.collectAsStateWithLifecycle()
    val operation by mainVm.operation.collectAsStateWithLifecycle()
    val compat by mainVm.deviceCompat.collectAsStateWithLifecycle()
    val ghState by mainVm.githubState.collectAsStateWithLifecycle()
    val localApks by mainVm.localApks.collectAsStateWithLifecycle()
    val autoBuildState by mainVm.autoBuildState.collectAsStateWithLifecycle()

    val aiStream by mainVm.aiStreamingText.collectAsStateWithLifecycle()
    val aiModel by mainVm.aiActiveModel.collectAsStateWithLifecycle()
    val aiBusy by mainVm.aiBusy.collectAsStateWithLifecycle()
    val aiError by mainVm.aiError.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        mainVm.snackbar.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val navigateTo: (String) -> Unit = { route ->
        if (route in Routes.bottomTabRoutes) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        } else {
            navController.navigate(route) { launchSingleTop = true }
        }
    }

    SonicBuilderTheme(preset = themePreset) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp
            val showChrome = currentRoute in Routes.bottomTabRoutes

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (showChrome && !useRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            tonalElevation = 0.dp
                        ) {
                            mainTabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTo(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label, maxLines = 1) }
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (showChrome && useRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.windowInsetsPadding(WindowInsets(0))
                        ) {
                            mainTabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTo(tab.route) },
                                    icon = {
                                        Icon(
                                            if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) }
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f).fillMaxSize()) {
                        OfflineBanner(isOnline = isOnline)
                        OperationProgressBanner(
                            label = (operation as? OperationState.Working)?.label
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            NavHost(navController = navController, startDestination = Routes.DASHBOARD) {
                                composable(Routes.DASHBOARD) {
                                    DashboardScreen(
                                        projects = projects,
                                        issues = allIssues,
                                        builds = allBuilds,
                                        isGitHubConnected = ghState.session.isConnected,
                                        isDeveloperMode = isDevMode,
                                        isOnline = isOnline,
                                        onNavigate = navigateTo,
                                        onOpenProject = { id ->
                                            mainVm.selectProject(id)
                                            navigateTo(Routes.INSPECTION)
                                        }
                                    )
                                }
                                composable(Routes.PROJECTS) {
                                    ProjectsScreen(
                                        projects = projects,
                                        onImportClick = { navigateTo(Routes.IMPORT_PROJECT) },
                                        onInspectProject = { id ->
                                            mainVm.selectProject(id)
                                            navigateTo(Routes.INSPECTION)
                                        },
                                        onGenerateWorkflow = { id ->
                                            mainVm.selectProject(id)
                                            navigateTo(Routes.WORKFLOW_GENERATOR)
                                        },
                                        onDeleteProject = mainVm::deleteProject
                                    )
                                }
                                composable(Routes.IMPORT_PROJECT) {
                                    ImportProjectScreen(
                                        importHistory = importHistory,
                                        onBack = { navController.popBackStack() },
                                        onImportZip = { uri ->
                                            mainVm.importZipUri(uri) { navigateTo(Routes.INSPECTION) }
                                        },
                                        onImportFolder = { uri ->
                                            mainVm.importFolderTreeUri(uri) { navigateTo(Routes.INSPECTION) }
                                        },
                                        onOpenGitHubImport = { navigateTo(Routes.GITHUB_INSPECTOR) },
                                        onLoadDiagnosticSample = {
                                            mainVm.loadDiagnosticSampleWorkspace { navigateTo(Routes.INSPECTION) }
                                        }
                                    )
                                }
                                composable(Routes.INSPECTION) {
                                    InspectionScreen(
                                        project = selectedProject,
                                        report = selectedReport,
                                        issues = selectedIssues,
                                        compatibility = compat,
                                        onBack = { navController.popBackStack() },
                                        onReInspect = mainVm::runInspection,
                                        onOpenWorkflowPromptGenerator = { id ->
                                            mainVm.selectProject(id)
                                            mainVm.generateWorkflowPrompt(id)
                                            navigateTo(Routes.WORKFLOW_GENERATOR)
                                        },
                                        onOpenAutoFix = { navigateTo(Routes.AUTO_FIX) },
                                        onOpenFileEditor = { navigateTo(Routes.FILE_EDITOR) },
                                        onOpenImport = { navigateTo(Routes.IMPORT_PROJECT) }
                                    )
                                }
                                composable(Routes.WORKFLOW_GENERATOR) {
                                    WorkflowGeneratorScreen(
                                        project = selectedProject,
                                        prompts = selectedPrompts,
                                        selectedProfile = selectedProfile,
                                        selectedBuildType = selectedBuildType,
                                        isGitHubConnected = ghState.session.isConnected,
                                        onBack = { navController.popBackStack() },
                                        onProfileChange = mainVm::setSelectedProfile,
                                        onBuildTypeChange = mainVm::setSelectedBuildType,
                                        onGenerate = { id, prof, bt -> mainVm.generateWorkflowPrompt(id, prof, bt) },
                                        onSaveLocal = mainVm::saveWorkflowToLocalWorkspace,
                                        onExportFile = mainVm::exportTextToFile,
                                        onCommitToGitHub = mainVm::commitWorkflowToGitHub,
                                        onNotify = mainVm::notify
                                    )
                                }
                                composable(Routes.GITHUB_INSPECTOR) {
                                    GitHubInspectorScreen(
                                        state = ghState,
                                        selectedProject = selectedProject,
                                        onBack = { navController.popBackStack() },
                                        onConnect = mainVm::connectGitHub,
                                        onDisconnect = mainVm::disconnectGitHub,
                                        onRefreshRepos = mainVm::loadGitHubRepos,
                                        onSelectRepo = mainVm::selectGitHubRepo,
                                        onLinkRepo = mainVm::linkRepoToSelectedProject,
                                        onImportRepo = { repo ->
                                            mainVm.importGitHubRepo(repo) { navigateTo(Routes.INSPECTION) }
                                        },
                                        onInspectRun = mainVm::inspectWorkflowRun,
                                        onCancelRun = mainVm::cancelRun,
                                        onRerunRun = mainVm::rerunRun,
                                        onDownloadArtifact = mainVm::downloadArtifact
                                    )
                                }
                                composable(Routes.BUILD_STUDIO) {
                                    BuildStudioScreen(
                                        project = selectedProject,
                                        selectedProfile = selectedProfile,
                                        selectedBuildType = selectedBuildType,
                                        ghSession = ghState.session,
                                        ghError = ghState.errorMessage,
                                        ghLoading = ghState.isLoading,
                                        autoBuildState = autoBuildState,
                                        onProfileChange = mainVm::setSelectedProfile,
                                        onBuildTypeChange = mainVm::setSelectedBuildType,
                                        onTogglePublicRepo = mainVm::setAutoBuildPublicRepo,
                                        onConnectGitHub = mainVm::connectGitHub,
                                        onUploadZipAndBuild = mainVm::importZipAndAutoBuild,
                                        onStartAutoBuild = mainVm::runAutomaticBuildPipeline,
                                        onCancelAutoBuild = mainVm::cancelAutoBuild,
                                        onAskAiToFix = { prompt ->
                                            mainVm.sendAiPrompt(prompt)
                                            navigateTo(Routes.ASSISTANT)
                                        },
                                        onOpenGitHub = { navigateTo(Routes.GITHUB_INSPECTOR) },
                                        onOpenHistory = { navigateTo(Routes.BUILD_HISTORY) },
                                        onOpenApks = { navigateTo(Routes.APK_MANAGER) },
                                        onNotify = mainVm::notify
                                    )
                                }
                                composable(Routes.AUTO_FIX) {
                                    AutoFixCentreScreen(
                                        project = selectedProject,
                                        issues = if (selectedProject != null) selectedIssues else allIssues,
                                        backups = allBackups,
                                        onBack = { navController.popBackStack() },
                                        onApplyFix = mainVm::applyAutoFix,
                                        onApplyAllSafe = mainVm::applyAllSafeFixes,
                                        onRollback = mainVm::restoreSnapshot
                                    )
                                }
                                composable(Routes.ERROR_CENTRE) {
                                    ErrorCentreScreen(
                                        issues = if (selectedProject != null) selectedIssues else allIssues,
                                        onBack = { navController.popBackStack() },
                                        onApplyFix = mainVm::applyAutoFix,
                                        onAskAiExplain = { iss ->
                                            mainVm.sendAiPrompt(
                                                "Explain this build error in detail using only our real workspace context and give the exact fix without inventing files: [${iss.severity}] ${iss.title} at ${iss.filePath}:${iss.lineNumber} — ${iss.message}"
                                            )
                                            navigateTo(Routes.ASSISTANT)
                                        }
                                    )
                                }
                                composable(Routes.DEVICE_COMPAT) {
                                    DeviceCompatScreen(
                                        compatibility = compat,
                                        selectedProfile = selectedProfile,
                                        onBack = { navController.popBackStack() },
                                        onSelectProfile = {
                                            mainVm.setSelectedProfile(it)
                                            mainVm.notify("Selected target profile: ${it.replace('_', ' ')}")
                                        }
                                    )
                                }
                                composable(Routes.DESIGN_STUDIO) {
                                    DesignStudioScreen(
                                        studioVm = studioVm,
                                        activeProjectId = selectedProject?.id ?: "__global__",
                                        savedThemes = savedThemes,
                                        onNotify = mainVm::notify
                                    )
                                }
                                composable(Routes.ASSISTANT) {
                                    AssistantScreen(
                                        project = selectedProject,
                                        messages = selectedAiMessages,
                                        streamingText = aiStream,
                                        activeModel = aiModel,
                                        isBusy = aiBusy,
                                        errorMessage = aiError,
                                        onSend = mainVm::sendAiPrompt,
                                        onClear = mainVm::clearAiChat
                                    )
                                }
                                composable(Routes.APK_MANAGER) {
                                    ApkManagerScreen(
                                        apks = localApks,
                                        onBack = { navController.popBackStack() },
                                        onRefresh = mainVm::refreshApks,
                                        onDelete = mainVm::deleteApkFile
                                    )
                                }
                                composable(Routes.BUILD_HISTORY) {
                                    BuildHistoryScreen(
                                        builds = allBuilds,
                                        onBack = { navController.popBackStack() },
                                        onDeleteBuild = mainVm::deleteBuildRecord
                                    )
                                }
                                composable(Routes.MODIFICATION_STUDIO) {
                                    ModificationStudioScreen(
                                        project = selectedProject,
                                        report = selectedReport,
                                        onBack = { navController.popBackStack() },
                                        onSendModificationRequestToAi = { req ->
                                            mainVm.sendAiPrompt(req)
                                            navigateTo(Routes.ASSISTANT)
                                        },
                                        onOpenFileEditor = { navigateTo(Routes.FILE_EDITOR) }
                                    )
                                }
                                composable(Routes.SECURITY_CENTRE) {
                                    SecurityCentreScreen(
                                        session = ghState.session,
                                        issues = allIssues,
                                        requireUploadApproval = requireApproval,
                                        onRequireUploadApprovalChange = mainVm::setRequireUploadApproval,
                                        onDisconnectGitHub = mainVm::disconnectGitHub,
                                        onOpenGitHubAuth = { navigateTo(Routes.GITHUB_INSPECTOR) },
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                                composable(Routes.PERMISSION_CENTRE) {
                                    PermissionCentreScreen(
                                        isOnline = isOnline,
                                        isGitHubConnected = ghState.session.isConnected,
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                                composable(Routes.BACKUP_RESTORE) {
                                    BackupRestoreScreen(
                                        backups = allBackups,
                                        onBack = { navController.popBackStack() },
                                        onExportJson = mainVm::exportWorkspaceBackupJson,
                                        onRestoreSnapshot = mainVm::restoreSnapshot
                                    )
                                }
                                composable(Routes.SETTINGS) {
                                    SettingsScreen(
                                        isDeveloperMode = isDevMode,
                                        lowRamMode = lowRamMode,
                                        requireUploadApproval = requireApproval,
                                        maxRetries = maxRetries,
                                        themePreset = themePreset,
                                        onDeveloperModeChange = mainVm::setDeveloperMode,
                                        onLowRamModeChange = mainVm::setLowRamMode,
                                        onRequireApprovalChange = mainVm::setRequireUploadApproval,
                                        onMaxRetriesChange = mainVm::setMaxRetries,
                                        onThemePresetChange = mainVm::setThemePreset,
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                                composable(Routes.FILE_EDITOR) {
                                    FileEditorScreen(
                                        project = selectedProject,
                                        onLoadFiles = mainVm::listProjectFiles,
                                        onSaveFile = mainVm::saveEditedFile,
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
