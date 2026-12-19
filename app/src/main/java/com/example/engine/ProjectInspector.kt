package com.example.engine

import com.example.data.local.InspectionReportEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.ProjectIssueEntity
import com.example.security.SecretScanner
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.io.StringReader
import java.util.UUID

data class FullInspectionBundle(
    val updatedProject: ProjectEntity,
    val report: InspectionReportEntity,
    val issues: List<ProjectIssueEntity>,
    val compatibility: List<DeviceProfileCompatibility>
)

data class ManifestParsedInfo(
    val packageName: String = "",
    val permissions: List<String> = emptyList(),
    val activities: List<String> = emptyList(),
    val services: List<String> = emptyList(),
    val receivers: List<String> = emptyList(),
    val providers: List<String> = emptyList(),
    val missingExportedTags: List<Pair<String, Int>> = emptyList(),
    val hasLeanback: Boolean = false,
    val hasWear: Boolean = false,
    val hasAuto: Boolean = false,
    val parseError: String? = null
)

/**
 * Performs real static analysis on an imported Android project on disk.
 * Optimized for low RAM (4 GB Android 13 phones) by streaming text files and skipping build/ dirs.
 */
object ProjectInspector {
    private val skipDirs = setOf(".git", "build", ".gradle", ".idea", "node_modules")

    fun inspectProject(existing: ProjectEntity): FullInspectionBundle {
        val root = File(existing.rootPath)
        val now = System.currentTimeMillis()
        val issues = mutableListOf<ProjectIssueEntity>()

        if (!root.exists()) {
            val missingIssue = issue(
                projectId = existing.id,
                category = "Project Structure",
                severity = "CRITICAL",
                title = "Workspace directory missing",
                message = "The local workspace folder could not be found on disk.",
                filePath = existing.rootPath,
                lineNumber = 0,
                rootCause = "Workspace files were deleted or storage was cleared.",
                whyOccurred = "The project path stored in the database no longer exists.",
                impact = "Inspection, editing, and cloud upload cannot proceed.",
                solution = "Re-import the project ZIP or folder from the Import screen.",
                canAutoFix = false,
                fixType = "NONE"
            )
            return FullInspectionBundle(
                updatedProject = existing.copy(healthScore = 0, lastInspectionAt = now),
                report = InspectionReportEntity(
                    id = UUID.randomUUID().toString(),
                    projectId = existing.id,
                    summary = "Workspace missing from disk.",
                    architecture = "Unavailable",
                    existingFeatures = "Unknown",
                    buildReadiness = "Blocked",
                    dependencyHealth = "Unknown",
                    securityIssuesCount = 0,
                    permissionsList = "",
                    componentsSummary = "",
                    resourceStats = "",
                    deviceCompatSummary = "",
                    workflowAnalysis = "Not inspected",
                    missingConfig = "Entire workspace directory",
                    suggestions = "Re-import project ZIP or folder.",
                    limitations = "Cannot inspect missing files.",
                    buildVariants = "",
                    signingSummary = "",
                    fileCountKotlin = 0,
                    fileCountJava = 0,
                    fileCountXml = 0,
                    fileCountAssets = 0,
                    fileCountTests = 0,
                    hasNdk = false,
                    hasProGuard = false,
                    hasVersionCatalog = false,
                    createdAt = now
                ),
                issues = listOf(missingIssue),
                compatibility = emptyList()
            )
        }

        // Gather file stats in one lightweight pass
        var kotlinCount = 0
        var javaCount = 0
        var xmlCount = 0
        var layoutCount = 0
        var drawableCount = 0
        var fontCount = 0
        var assetCount = 0
        var animCount = 0
        var testCount = 0
        var nativeCount = 0
        var totalSize = 0L
        var fileCount = 0
        val workflowFiles = mutableListOf<File>()
        val manifestFiles = mutableListOf<File>()
        val gradleFiles = mutableListOf<File>()

        root.walkTopDown()
            .onEnter { it.name !in skipDirs }
            .filter { it.isFile }
            .forEach { file ->
                fileCount++
                totalSize += file.length()
                val rel = file.absolutePath.removePrefix(root.absolutePath).trimStart('/')
                val lower = rel.lowercase()
                when {
                    lower.endsWith(".kt") -> {
                        kotlinCount++
                        if (lower.contains("/test/") || lower.contains("/androidtest/")) testCount++
                    }
                    lower.endsWith(".java") -> {
                        javaCount++
                        if (lower.contains("/test/") || lower.contains("/androidtest/")) testCount++
                    }
                    lower.endsWith(".xml") -> {
                        xmlCount++
                        if (lower.contains("/res/layout")) layoutCount++
                        if (lower.contains("/res/drawable")) drawableCount++
                        if (lower.contains("/res/anim")) animCount++
                        if (file.name == "AndroidManifest.xml" && lower.contains("src/main")) manifestFiles.add(file)
                    }
                    lower.endsWith(".ttf") || lower.endsWith(".otf") -> fontCount++
                    lower.contains("/assets/") -> assetCount++
                    lower.endsWith(".so") || lower.endsWith(".cpp") || lower.endsWith(".c") || file.name == "CMakeLists.txt" -> nativeCount++
                    lower.contains(".github/workflows/") && (lower.endsWith(".yml") || lower.endsWith(".yaml")) -> workflowFiles.add(file)
                    file.name == "build.gradle" || file.name == "build.gradle.kts" -> gradleFiles.add(file)
                }
            }

        // Settings & Modules
        val settingsKts = File(root, "settings.gradle.kts")
        val settingsGroovy = File(root, "settings.gradle")
        val settingsFile = when {
            settingsKts.exists() -> settingsKts
            settingsGroovy.exists() -> settingsGroovy
            else -> null
        }
        val settingsText = settingsFile?.safeRead().orEmpty()
        val isKotlinDsl = settingsKts.exists() || gradleFiles.any { it.name == "build.gradle.kts" }
        val buildSystem = when {
            isKotlinDsl -> "Gradle Kotlin DSL (.kts)"
            gradleFiles.isNotEmpty() -> "Gradle Groovy"
            else -> "Unknown / Missing Gradle"
        }

        val modules = parseModules(settingsText).ifEmpty {
            if (File(root, "app/build.gradle.kts").exists() || File(root, "app/build.gradle").exists()) {
                listOf(":app")
            } else emptyList()
        }

        // Check settings repos
        if (settingsFile != null) {
            if (settingsText.contains("jcenter()")) {
                issues.add(
                    issue(
                        projectId = existing.id,
                        category = "Gradle / Dependencies",
                        severity = "HIGH",
                        title = "Deprecated jcenter() repository",
                        message = "jcenter() is shut down and causes dependency resolution failures.",
                        filePath = settingsFile.name,
                        lineNumber = findLineNumber(settingsText, "jcenter()"),
                        rootCause = "Project references deprecated Bintray/JCenter repository.",
                        whyOccurred = "Legacy Android project template or older library guide.",
                        impact = "Cloud builds may fail or stall trying to reach jcenter.",
                        solution = "Replace jcenter() with mavenCentral().",
                        canAutoFix = true,
                        fixType = "REPLACE_JCENTER",
                        proposedPatch = "Replace jcenter() → mavenCentral() in ${settingsFile.name}"
                    )
                )
            }
            if (!settingsText.contains("mavenCentral()")) {
                issues.add(
                    issue(
                        projectId = existing.id,
                        category = "Gradle / Dependencies",
                        severity = "MEDIUM",
                        title = "Missing mavenCentral() repository",
                        message = "settings file does not declare mavenCentral().",
                        filePath = settingsFile.name,
                        lineNumber = 1,
                        rootCause = "Incomplete repository configuration.",
                        whyOccurred = "Custom settings file omitted Maven Central.",
                        impact = "Third-party libraries and Kotlin artifacts may fail to resolve.",
                        solution = "Add mavenCentral() inside dependencyResolutionManagement/pluginManagement.",
                        canAutoFix = true,
                        fixType = "ADD_MAVEN_CENTRAL",
                        proposedPatch = "Insert mavenCentral() repository block"
                    )
                )
            }
        } else {
            issues.add(
                issue(
                    projectId = existing.id,
                    category = "Project Structure",
                    severity = "CRITICAL",
                    title = "Missing settings.gradle(.kts)",
                    message = "No Gradle settings file found at detected project root.",
                    filePath = "/",
                    lineNumber = 0,
                    rootCause = "Archive may be incomplete or missing root Gradle files.",
                    whyOccurred = "Only a subdirectory or partial project was exported.",
                    impact = "Gradle cannot discover modules or run assembleDebug.",
                    solution = "Re-export the full Android Studio project including settings.gradle.kts.",
                    canAutoFix = false,
                    fixType = "NONE"
                )
            )
        }

        // Gradle wrapper
        val wrapperProps = File(root, "gradle/wrapper/gradle-wrapper.properties")
        val gradleVersion = if (wrapperProps.exists()) {
            Regex("""gradle-([0-9]+\.[0-9]+(?:\.[0-9]+)?)-""").find(wrapperProps.safeRead())?.groupValues?.get(1) ?: "Unknown"
        } else {
            issues.add(
                issue(
                    projectId = existing.id,
                    category = "Gradle Wrapper",
                    severity = "HIGH",
                    title = "Missing gradle-wrapper.properties",
                    message = "GitHub Actions cannot determine the Gradle distribution version.",
                    filePath = "gradle/wrapper/gradle-wrapper.properties",
                    lineNumber = 0,
                    rootCause = "Gradle wrapper directory was excluded from the archive.",
                    whyOccurred = "Some ZIP exports skip hidden or wrapper folders.",
                    impact = "Cloud build fails unless workflow invokes setup-gradle with an explicit version.",
                    solution = "Generate gradle wrapper files via `gradle wrapper` or configure gradle/actions/setup-gradle.",
                    canAutoFix = false,
                    fixType = "NONE"
                )
            )
            "Missing"
        }

        // gradle.properties low-RAM / AndroidX check
        val gradlePropsFile = File(root, "gradle.properties")
        if (gradlePropsFile.exists()) {
            val propsText = gradlePropsFile.safeRead()
            if (!propsText.contains("android.useAndroidX=true")) {
                issues.add(
                    issue(
                        projectId = existing.id,
                        category = "Gradle Config",
                        severity = "MEDIUM",
                        title = "AndroidX flag not explicitly enabled",
                        message = "android.useAndroidX=true is missing from gradle.properties.",
                        filePath = "gradle.properties",
                        lineNumber = 1,
                        rootCause = "Property omitted from gradle.properties.",
                        whyOccurred = "Older template or trimmed configuration.",
                        impact = "Modern Jetpack/Compose dependencies require AndroidX enabled.",
                        solution = "Add android.useAndroidX=true to gradle.properties.",
                        canAutoFix = true,
                        fixType = "ADD_ANDROIDX",
                        proposedPatch = "Append android.useAndroidX=true to gradle.properties"
                    )
                )
            }
        }

        // Version catalog
        val catalogFile = File(root, "gradle/libs.versions.toml")
        val catalogText = if (catalogFile.exists()) catalogFile.safeRead() else ""

        // Root & App Gradle parsing
        val rootGradleText = gradleFiles.firstOrNull { it.parentFile == root }?.safeRead().orEmpty()
        val appGradleFile = gradleFiles.firstOrNull {
            it.parentFile?.name == "app"
        } ?: gradleFiles.firstOrNull { it.parentFile != root }
        val appGradleText = appGradleFile?.safeRead().orEmpty()
        val combinedGradle = "$rootGradleText\n$catalogText\n$appGradleText"

        if (appGradleFile != null && appGradleText.contains("jcenter()")) {
            val rel = appGradleFile.absolutePath.removePrefix(root.absolutePath).trimStart('/')
            issues.add(
                issue(
                    projectId = existing.id,
                    category = "Gradle / Dependencies",
                    severity = "HIGH",
                    title = "Deprecated jcenter() in module build file",
                    message = "jcenter() found in $rel.",
                    filePath = rel,
                    lineNumber = findLineNumber(appGradleText, "jcenter()"),
                    rootCause = "Module build script uses shut-down JCenter repository.",
                    whyOccurred = "Legacy Gradle configuration.",
                    impact = "Dependency fetch errors during cloud build.",
                    solution = "Replace jcenter() with mavenCentral().",
                    canAutoFix = true,
                    fixType = "REPLACE_JCENTER",
                    proposedPatch = "Replace jcenter() → mavenCentral() in $rel"
                )
            )
        }

        val applicationId = firstMatch(
            appGradleText,
            listOf(
                Regex("""applicationId\s*=\s*"([^"]+)""""),
                Regex("""applicationId\s+["']([^"']+)["']""")
            )
        ).ifBlank { existing.applicationId }
        val namespace = firstMatch(
            appGradleText,
            listOf(
                Regex("""namespace\s*=\s*"([^"]+)""""),
                Regex("""namespace\s+["']([^"']+)["']""")
            )
        )
        val compileSdk = firstMatch(
            appGradleText,
            listOf(
                Regex("""compileSdk\s*\{\s*version\s*=\s*release\((\d+)\)"""),
                Regex("""compileSdk\s*=?\s*(\d+)"""),
                Regex("""compileSdkVersion\s+(\d+)""")
            )
        )
        val minSdk = firstMatch(
            appGradleText,
            listOf(
                Regex("""minSdk\s*=?\s*(\d+)"""),
                Regex("""minSdkVersion\s+(\d+)""")
            )
        )
        val targetSdk = firstMatch(
            appGradleText,
            listOf(
                Regex("""targetSdk\s*=?\s*(\d+)"""),
                Regex("""targetSdkVersion\s+(\d+)""")
            )
        )
        val versionCode = firstMatch(
            appGradleText,
            listOf(
                Regex("""versionCode\s*=?\s*(\d+)""")
            )
        )
        val versionName = firstMatch(
            appGradleText,
            listOf(
                Regex("""versionName\s*=?\s*["']([^"']+)["']""")
            )
        )
        val agpVersion = firstMatch(
            combinedGradle,
            listOf(
                Regex("""agp\s*=\s*"([^"]+)""""),
                Regex("""com\.android\.application["']?\s*(?:version\s*["']|:)([0-9.]+)"""),
                Regex("""com\.android\.tools\.build:gradle:([0-9.]+)""")
            )
        )
        val kotlinVersion = firstMatch(
            combinedGradle,
            listOf(
                Regex("""kotlin\s*=\s*"([^"]+)""""),
                Regex("""org\.jetbrains\.kotlin\.android["']?\s*version\s*["']([0-9.]+)""")
            )
        )
        val javaVersion = firstMatch(
            appGradleText,
            listOf(
                Regex("""JavaVersion\.VERSION_([0-9_]+)"""),
                Regex("""jvmTarget\s*=\s*["']([0-9.]+)["']""")
            )
        ).replace("_", ".").ifBlank { "17" }

        // Compatibility checks
        val targetSdkInt = targetSdk.toIntOrNull() ?: 0
        val minSdkInt = minSdk.toIntOrNull() ?: 24
        if (targetSdkInt in 1..32) {
            issues.add(
                issue(
                    projectId = existing.id,
                    category = "SDK Configuration",
                    severity = "MEDIUM",
                    title = "Outdated targetSdk ($targetSdkInt)",
                    message = "targetSdk $targetSdkInt is older than Android 13/14+ store & runtime expectations.",
                    filePath = appGradleFile?.absolutePath?.removePrefix(root.absolutePath)?.trimStart('/') ?: "app/build.gradle",
                    lineNumber = findLineNumber(appGradleText, "targetSdk"),
                    rootCause = "Project targets an older Android API level.",
                    whyOccurred = "Project has not been migrated to a newer SDK.",
                    impact = "Google Play restrictions and missing Android 13+ notification/permission behaviors.",
                    solution = "Plan a tested upgrade to targetSdk 35/36 while validating runtime permissions.",
                    canAutoFix = false,
                    fixType = "NONE"
                )
            )
        }

        // Manifest analysis
        val mainManifest = manifestFiles.firstOrNull { it.path.contains("/app/") } ?: manifestFiles.firstOrNull()
        val manifestText = mainManifest?.safeRead().orEmpty()
        val manifestInfo = if (mainManifest != null) parseManifest(manifestText) else ManifestParsedInfo()
        val manifestRel = mainManifest?.absolutePath?.removePrefix(root.absolutePath)?.trimStart('/') ?: "AndroidManifest.xml"

        if (manifestInfo.parseError != null) {
            issues.add(
                issue(
                    projectId = existing.id,
                    category = "Manifest / XML",
                    severity = "CRITICAL",
                    title = "AndroidManifest.xml syntax error",
                    message = manifestInfo.parseError,
                    filePath = manifestRel,
                    lineNumber = 1,
                    rootCause = "Malformed XML structure in AndroidManifest.xml.",
                    whyOccurred = "Unclosed tag, duplicate attribute, or invalid entity.",
                    impact = "Manifest merger and AAPT2 immediately fail the build.",
                    solution = "Fix the XML syntax error at the reported line and re-inspect.",
                    canAutoFix = false,
                    fixType = "NONE"
                )
            )
        }

        manifestInfo.missingExportedTags.forEach { (componentName, line) ->
            issues.add(
                issue(
                    projectId = existing.id,
                    category = "Manifest Merger",
                    severity = "CRITICAL",
                    title = "Missing android:exported on $componentName",
                    message = "Component with <intent-filter> lacks android:exported (required on Android 12+).",
                    filePath = manifestRel,
                    lineNumber = line,
                    rootCause = "Android 12 (API 31+) strictly requires explicit android:exported on components with intent-filters.",
                    whyOccurred = "Older project template or manually added activity/receiver/service.",
                    impact = "Manifest merger fails during assembleDebug/assembleRelease on API 31+.",
                    solution = "Add android:exported=\"true\" (for launchers/external intents) or \"false\" to <$componentName>.",
                    canAutoFix = true,
                    fixType = "FIX_MANIFEST_EXPORTED",
                    proposedPatch = "Add android:exported=\"true\" to component line $line in $manifestRel"
                )
            )
        }

        // Check XML resource files for well-formedness & invalid filenames (low-RAM cap)
        val resBadFiles = mutableListOf<String>()
        root.walkTopDown()
            .onEnter { it.name !in skipDirs }
            .filter { it.isFile && it.path.contains("/res/") && !it.path.contains("/res/values") }
            .take(500)
            .forEach { f ->
                val base = f.nameWithoutExtension
                if (!base.matches(Regex("""[a-z0-9_.]+"""))) {
                    resBadFiles.add(f.absolutePath.removePrefix(root.absolutePath).trimStart('/'))
                }
            }
        resBadFiles.take(5).forEach { bad ->
            issues.add(
                issue(
                    projectId = existing.id,
                    category = "Resource Naming",
                    severity = "HIGH",
                    title = "Invalid Android resource filename",
                    message = "Resource name must contain only lowercase a-z, 0-9, or underscore.",
                    filePath = bad,
                    lineNumber = 0,
                    rootCause = "Uppercase letters, hyphens, or spaces in res/ filename.",
                    whyOccurred = "Copied asset file was not renamed to Android resource syntax.",
                    impact = "AAPT2 resource compilation fails.",
                    solution = "Rename file to lowercase snake_case and update references.",
                    canAutoFix = false,
                    fixType = "NONE"
                )
            )
        }

        // App name from strings.xml
        val stringsFile = root.walkTopDown().maxDepth(6)
            .onEnter { it.name !in skipDirs }
            .firstOrNull { it.isFile && it.name == "strings.xml" && it.path.contains("/res/values/") }
        val extractedAppName = if (stringsFile != null) {
            Regex("""<string\s+name="app_name">([^<]+)</string>""").find(stringsFile.safeRead())?.groupValues?.get(1)?.trim()
                ?: existing.appName
        } else existing.appName

        // Secret scanning
        val secretFindings = SecretScanner.scanProject(root)
        secretFindings.forEach { s ->
            issues.add(
                issue(
                    projectId = existing.id,
                    category = "Security",
                    severity = s.severity,
                    title = "Potential secret: ${s.type}",
                    message = "Detected ${s.maskedPreview} in source file.",
                    filePath = s.filePath,
                    lineNumber = s.lineNumber,
                    rootCause = "Hardcoded sensitive token or password found in project files.",
                    whyOccurred = "Credential placed directly in code or config instead of environment secrets.",
                    impact = "Credential exposure if uploaded to GitHub or shipped in an APK.",
                    solution = s.recommendation,
                    canAutoFix = false,
                    fixType = "NONE"
                )
            )
        }

        // Workflow inspection
        val primaryWorkflow = workflowFiles.firstOrNull()
        val workflowText = primaryWorkflow?.safeRead().orEmpty()
        val workflowRel = primaryWorkflow?.absolutePath?.removePrefix(root.absolutePath)?.trimStart('/') ?: ""
        val workflowIssues = if (primaryWorkflow != null) {
            WorkflowGenerator.validateYaml(workflowText)
        } else emptyList()

        workflowIssues.forEach { wi ->
            issues.add(
                issue(
                    projectId = existing.id,
                    category = "GitHub Workflow",
                    severity = if (wi.startsWith("ERROR:")) "HIGH" else "MEDIUM",
                    title = wi.substringBefore("—").trim(),
                    message = wi,
                    filePath = workflowRel,
                    lineNumber = Regex("""line (\d+)""").find(wi)?.groupValues?.get(1)?.toIntOrNull() ?: 0,
                    rootCause = "GitHub Actions YAML issue or deprecated action version.",
                    whyOccurred = "Legacy workflow template or indentation mistake.",
                    impact = "Cloud APK builds may fail, warn, or miss artifact uploads.",
                    solution = "Regenerate/update workflow in the Workflow Generator tab.",
                    canAutoFix = true,
                    fixType = "UPDATE_WORKFLOW",
                    proposedPatch = "Generate validated workflow at $workflowRel"
                )
            )
        }

        // Architecture & feature detection
        val hasCompose = combinedGradle.contains("compose")
        val hasRoom = combinedGradle.contains("androidx.room") || combinedGradle.contains("room-runtime")
        val hasRetrofit = combinedGradle.contains("retrofit")
        val hasHilt = combinedGradle.contains("hilt")
        val hasFirebase = combinedGradle.contains("firebase")
        val hasViewModel = combinedGradle.contains("viewmodel")
        val hasNavigation = combinedGradle.contains("navigation")
        val hasProGuard = root.walkTopDown().maxDepth(4).any { it.name == "proguard-rules.pro" }
        val hasSigningConfig = appGradleText.contains("signingConfigs")
        val hasFlavors = appGradleText.contains("productFlavors")
        val buildTypes = Regex("""buildTypes\s*\{([\s\S]{0,600})\}""").find(appGradleText)?.let {
            buildList {
                if (it.groupValues[1].contains("debug")) add("debug")
                if (it.groupValues[1].contains("release")) add("release")
            }
        }?.joinToString(", ").orEmpty().ifBlank { "debug, release" }

        val arch = buildString {
            append(if (hasCompose) "Jetpack Compose" else "XML Views")
            if (hasViewModel) append(" + MVVM")
            if (hasRoom) append(" + Room DB")
            if (hasRetrofit) append(" + Retrofit")
            if (hasHilt) append(" + Hilt DI")
            if (hasFirebase) append(" + Firebase")
            if (modules.size > 1) append(" (${modules.size} modules)")
        }

        val features = buildList {
            if (manifestInfo.permissions.any { it.contains("INTERNET") }) add("Networking")
            if (manifestInfo.permissions.any { it.contains("CAMERA") }) add("Camera")
            if (manifestInfo.permissions.any { it.contains("LOCATION") }) add("Location")
            if (manifestInfo.permissions.any { it.contains("POST_NOTIFICATIONS") }) add("Notifications")
            if (manifestInfo.permissions.any { it.contains("RECORD_AUDIO") }) add("Audio Recording")
            if (hasCompose) add("Modern Compose UI")
            if (hasRoom) add("Local SQLite Database")
            if (hasNavigation) add("Multi-screen Navigation")
            if (manifestInfo.hasLeanback) add("Android TV Support")
            if (manifestInfo.hasWear) add("Wear OS Target")
            if (nativeCount > 0) add("Native C/C++/NDK")
        }.ifEmpty { listOf("Standard Android Application") }

        val compatibility = DeviceCompatibility.evaluate(
            manifestText = manifestText,
            gradleText = combinedGradle,
            minSdk = minSdkInt,
            hasCompose = hasCompose,
            hasLeanback = manifestInfo.hasLeanback,
            hasWear = manifestInfo.hasWear,
            hasAutomotive = manifestInfo.hasAuto
        )

        // Health score computed honestly from real issues
        var score = 100
        issues.forEach {
            score -= when (it.severity) {
                "CRITICAL" -> 18
                "HIGH" -> 10
                "MEDIUM" -> 5
                else -> 2
            }
        }
        val healthScore = score.coerceIn(10, 100)
        val criticalCount = issues.count { it.severity == "CRITICAL" }
        val highCount = issues.count { it.severity == "HIGH" }

        val buildReadiness = when {
            criticalCount > 0 -> "Blocked ($criticalCount critical)"
            highCount > 0 -> "Needs Fixes ($highCount high)"
            workflowFiles.isEmpty() -> "Ready locally • Needs CI workflow"
            else -> "Ready for Cloud Build"
        }

        val missingCfg = buildList {
            if (settingsFile == null) add("settings.gradle(.kts)")
            if (!wrapperProps.exists()) add("gradle-wrapper.properties")
            if (workflowFiles.isEmpty()) add(".github/workflows/android-build.yml")
            if (!hasProGuard) add("proguard-rules.pro")
            if (!hasSigningConfig) add("release signingConfig")
        }.joinToString(", ").ifBlank { "None detected" }

        val suggestions = buildList {
            if (workflowFiles.isEmpty()) add("Generate a project-specific GitHub Actions workflow.")
            if (workflowIssues.isNotEmpty()) add("Update workflow actions to v4 and fix YAML warnings.")
            if (!hasProGuard) add("Add ProGuard/R8 rules for smaller release APKs.")
            if (!hasSigningConfig) add("Configure CI keystore signing via GitHub Actions Secrets.")
            if (issues.any { it.canAutoFix }) add("Run Auto-Fix Centre to safely repair ${issues.count { it.canAutoFix }} detected issue(s).")
            if (testCount == 0) add("Add unit tests to catch regressions inside CI.")
        }.joinToString("\n• ", prefix = "• ")

        val updatedProject = existing.copy(
            appName = extractedAppName.ifBlank { existing.name },
            packageName = manifestInfo.packageName.ifBlank { namespace }.ifBlank { existing.packageName },
            applicationId = applicationId.ifBlank { namespace }.ifBlank { existing.applicationId },
            projectType = if (kotlinCount >= javaCount) "Kotlin Android" else "Java Android",
            totalSizeBytes = totalSize,
            fileCount = fileCount,
            versionName = versionName.ifBlank { existing.versionName },
            versionCode = versionCode.ifBlank { existing.versionCode },
            minSdk = minSdk.ifBlank { "?" },
            targetSdk = targetSdk.ifBlank { "?" },
            compileSdk = compileSdk.ifBlank { "?" },
            agpVersion = agpVersion.ifBlank { "Unknown" },
            gradleVersion = gradleVersion,
            kotlinVersion = kotlinVersion.ifBlank { if (kotlinCount > 0) "Detected" else "None" },
            javaVersion = javaVersion,
            buildSystem = buildSystem,
            modulesCsv = modules.joinToString(","),
            hasWorkflow = workflowFiles.isNotEmpty(),
            workflowPath = workflowRel,
            workflowStatus = when {
                workflowFiles.isEmpty() -> "Missing"
                workflowIssues.any { it.startsWith("ERROR:") } -> "Needs Repair"
                workflowIssues.isNotEmpty() -> "Outdated / Warnings"
                else -> "Valid"
            },
            healthScore = healthScore,
            lastInspectionAt = now
        )

        val report = InspectionReportEntity(
            id = UUID.randomUUID().toString(),
            projectId = existing.id,
            summary = "${updatedProject.appName} (${updatedProject.applicationId.ifBlank { "unknown id" }}) uses $arch with $buildSystem across ${modules.size.coerceAtLeast(1)} module(s).",
            architecture = arch,
            existingFeatures = features.joinToString(", "),
            buildReadiness = buildReadiness,
            dependencyHealth = when {
                combinedGradle.contains("jcenter()") -> "Degraded (deprecated jcenter)"
                catalogFile.exists() -> "Good (Version Catalog)"
                else -> "Standard"
            },
            securityIssuesCount = secretFindings.size,
            permissionsList = manifestInfo.permissions.joinToString("\n").ifBlank { "None declared" },
            componentsSummary = "Activities: ${manifestInfo.activities.size} | Services: ${manifestInfo.services.size} | Receivers: ${manifestInfo.receivers.size} | Providers: ${manifestInfo.providers.size}",
            resourceStats = "XML: $xmlCount | Layouts: $layoutCount | Drawables: $drawableCount | Fonts: $fontCount | Assets: $assetCount | Anims: $animCount | Native: $nativeCount",
            deviceCompatSummary = compatibility.joinToString(" | ") { "${it.title}: ${it.buildCompat}" },
            workflowAnalysis = if (workflowFiles.isEmpty()) {
                "No .github/workflows/*.yml file detected."
            } else {
                "Found ${workflowFiles.size} workflow(s). Primary: $workflowRel (${workflowIssues.size} finding(s))."
            },
            missingConfig = missingCfg,
            suggestions = suggestions,
            limitations = buildList {
                if (!hasSigningConfig) add("Unsigned release builds cannot be installed directly without signing.")
                if (nativeCount > 0) add("Native NDK/CMake requires matching NDK version in CI runner.")
                if (minSdkInt > 28) add("minSdk $minSdkInt excludes older Android devices.")
                if (javaCount > 0 && kotlinCount == 0) add("Java-only project — Compose features require Kotlin setup.")
            }.joinToString("\n").ifBlank { "No major structural limitations found." },
            buildVariants = buildTypes + if (hasFlavors) " (+ productFlavors)" else "",
            signingSummary = if (hasSigningConfig) "signingConfigs block detected" else "No release signingConfigs detected",
            fileCountKotlin = kotlinCount,
            fileCountJava = javaCount,
            fileCountXml = xmlCount,
            fileCountAssets = assetCount,
            fileCountTests = testCount,
            hasNdk = nativeCount > 0,
            hasProGuard = hasProGuard,
            hasVersionCatalog = catalogFile.exists(),
            createdAt = now
        )

        return FullInspectionBundle(
            updatedProject = updatedProject,
            report = report,
            issues = issues,
            compatibility = compatibility
        )
    }

    private fun parseModules(settingsText: String): List<String> {
        val modules = mutableSetOf<String>()
        Regex("""include\s*\(([^)]+)\)""").findAll(settingsText).forEach { m ->
            Regex("""["'](:[A-Za-z0-9_\-:]+)["']""").findAll(m.groupValues[1]).forEach { modules.add(it.groupValues[1]) }
        }
        Regex("""include\s+["'](:[A-Za-z0-9_\-:]+)["']""").findAll(settingsText).forEach {
            modules.add(it.groupValues[1])
        }
        return modules.toList()
    }

    private fun parseManifest(xml: String): ManifestParsedInfo {
        if (xml.isBlank()) return ManifestParsedInfo()
        val permissions = mutableListOf<String>()
        val activities = mutableListOf<String>()
        val services = mutableListOf<String>()
        val receivers = mutableListOf<String>()
        val providers = mutableListOf<String>()
        val missingExported = mutableListOf<Pair<String, Int>>()
        var pkg = ""
        var hasLeanback = false
        var hasWear = false
        var hasAuto = false

        var activeComponentTag: String? = null
        var activeComponentName = ""
        var activeComponentLine = 0
        var activeHasExported = false
        var activeHasIntentFilter = false

        return try {
            val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
            val parser = factory.newPullParser()
            parser.setInput(StringReader(xml))
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name
                        val nameAttr = parser.getAttributeValue("http://schemas.android.com/apk/res/android", "name")
                            ?: parser.getAttributeValue(null, "android:name")
                            ?: parser.getAttributeValue(null, "name")
                            ?: ""
                        val exportedAttr = parser.getAttributeValue("http://schemas.android.com/apk/res/android", "exported")
                            ?: parser.getAttributeValue(null, "android:exported")
                        when (tag) {
                            "manifest" -> pkg = parser.getAttributeValue(null, "package").orEmpty()
                            "uses-permission" -> if (nameAttr.isNotBlank()) permissions.add(nameAttr)
                            "uses-feature" -> {
                                if (nameAttr.contains("leanback", true)) hasLeanback = true
                                if (nameAttr.contains("type.watch", true)) hasWear = true
                                if (nameAttr.contains("automotive", true)) hasAuto = true
                            }
                            "activity", "service", "receiver", "provider" -> {
                                when (tag) {
                                    "activity" -> activities.add(nameAttr.ifBlank { "UnnamedActivity" })
                                    "service" -> services.add(nameAttr.ifBlank { "UnnamedService" })
                                    "receiver" -> receivers.add(nameAttr.ifBlank { "UnnamedReceiver" })
                                    "provider" -> providers.add(nameAttr.ifBlank { "UnnamedProvider" })
                                }
                                if (tag != "provider") {
                                    activeComponentTag = tag
                                    activeComponentName = nameAttr.ifBlank { tag }
                                    activeComponentLine = parser.lineNumber
                                    activeHasExported = exportedAttr != null
                                    activeHasIntentFilter = false
                                }
                            }
                            "intent-filter" -> if (activeComponentTag != null) activeHasIntentFilter = true
                            "category" -> if (nameAttr.contains("LEANBACK_LAUNCHER", true)) hasLeanback = true
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val tag = parser.name
                        if (tag == activeComponentTag) {
                            if (activeHasIntentFilter && !activeHasExported) {
                                missingExported.add(activeComponentName to activeComponentLine)
                            }
                            activeComponentTag = null
                        }
                    }
                }
                event = parser.next()
            }
            ManifestParsedInfo(
                packageName = pkg,
                permissions = permissions.distinct(),
                activities = activities,
                services = services,
                receivers = receivers,
                providers = providers,
                missingExportedTags = missingExported,
                hasLeanback = hasLeanback,
                hasWear = hasWear,
                hasAuto = hasAuto
            )
        } catch (e: Exception) {
            ManifestParsedInfo(parseError = "XML parse error: ${e.message}")
        }
    }

    private fun File.safeRead(): String = try {
        if (length() > 1_000_000L) "" else readText()
    } catch (_: Exception) {
        ""
    }

    private fun firstMatch(text: String, regexes: List<Regex>): String {
        for (r in regexes) {
            val m = r.find(text)
            if (m != null && m.groupValues.size > 1) return m.groupValues[1].trim()
        }
        return ""
    }

    private fun findLineNumber(text: String, needle: String): Int {
        val lines = text.lines()
        val idx = lines.indexOfFirst { it.contains(needle) }
        return if (idx >= 0) idx + 1 else 0
    }

    private fun issue(
        projectId: String,
        category: String,
        severity: String,
        title: String,
        message: String,
        filePath: String,
        lineNumber: Int,
        rootCause: String,
        whyOccurred: String,
        impact: String,
        solution: String,
        canAutoFix: Boolean,
        fixType: String,
        proposedPatch: String = ""
    ) = ProjectIssueEntity(
        id = UUID.randomUUID().toString(),
        projectId = projectId,
        category = category,
        severity = severity,
        title = title,
        message = message,
        filePath = filePath,
        lineNumber = lineNumber,
        rootCause = rootCause,
        whyOccurred = whyOccurred,
        impact = impact,
        exactSolution = solution,
        canAutoFix = canAutoFix,
        fixType = fixType,
        proposedPatch = proposedPatch,
        status = "OPEN",
        fixAppliedAt = 0L,
        verifiedAt = 0L,
        createdAt = System.currentTimeMillis()
    )
}
