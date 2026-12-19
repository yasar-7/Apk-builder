package com.example.ui.navigation

object Routes {
    const val DASHBOARD = "dashboard"
    const val PROJECTS = "projects"
    const val BUILD_STUDIO = "build_studio"
    const val DESIGN_STUDIO = "design_studio"
    const val ASSISTANT = "assistant"

    const val IMPORT_PROJECT = "import_project"
    const val INSPECTION = "inspection"
    const val WORKFLOW_GENERATOR = "workflow_generator"
    const val GITHUB_INSPECTOR = "github_inspector"
    const val AUTO_FIX = "auto_fix"
    const val ERROR_CENTRE = "error_centre"
    const val DEVICE_COMPAT = "device_compat"
    const val APK_MANAGER = "apk_manager"
    const val BUILD_HISTORY = "build_history"
    const val MODIFICATION_STUDIO = "modification_studio"
    const val SECURITY_CENTRE = "security_centre"
    const val PERMISSION_CENTRE = "permission_centre"
    const val BACKUP_RESTORE = "backup_restore"
    const val SETTINGS = "settings"
    const val FILE_EDITOR = "file_editor"

    val bottomTabRoutes = setOf(DASHBOARD, PROJECTS, BUILD_STUDIO, DESIGN_STUDIO, ASSISTANT)
}
