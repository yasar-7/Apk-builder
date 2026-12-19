package com.example.engine

import com.example.data.local.ProjectEntity
import com.example.data.local.ProjectIssueEntity
import com.example.data.local.WorkflowPromptEntity
import java.io.File
import java.util.UUID

/**
 * Generates project-specific GitHub Actions YAML workflows, validates YAML syntax,
 * builds line-by-line diffs, and produces comprehensive 20-section AI implementation prompts
 * grounded strictly in the selected project's real structure.
 */
object WorkflowGenerator {

    fun generateForProject(
        project: ProjectEntity,
        issues: List<ProjectIssueEntity>,
        targetProfile: String = "PHONE",
        buildType: String = "debug"
    ): WorkflowPromptEntity {
        val root = File(project.rootPath)
        val workflowPath = project.workflowPath.ifBlank { ".github/workflows/android-build.yml" }
        val existingFile = if (project.workflowPath.isNotBlank()) File(root, project.workflowPath) else null
        val existingYaml = if (existingFile != null && existingFile.exists()) {
            try { existingFile.readText() } catch (_: Exception) { "" }
        } else ""

        val modules = project.modulesCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
        val primaryModule = modules.firstOrNull { it == ":app" } ?: modules.firstOrNull() ?: ":app"
        val cleanModDir = primaryModule.trimStart(':').replace(':', '/')
        val taskPrefix = if (primaryModule == ":app") "" else "$primaryModule:"
        val gradleTask = if (buildType.equals("release", true)) {
            "${taskPrefix}assembleRelease"
        } else {
            "${taskPrefix}assembleDebug"
        }
        val apkGlob = if (buildType.equals("release", true)) {
            "$cleanModDir/build/outputs/apk/release/*.apk"
        } else {
            "$cleanModDir/build/outputs/apk/debug/*.apk"
        }

        val jdkVersion = when {
            project.javaVersion.startsWith("21") -> "21"
            project.javaVersion.startsWith("17") -> "17"
            project.javaVersion.startsWith("11") -> "17" // AGP 8+/9+ runs reliably on JDK 17
            else -> "17"
        }
        val compileSdk = project.compileSdk.toIntOrNull() ?: 35
        val existingValidation = if (existingYaml.isNotBlank()) validateYaml(existingYaml) else emptyList()
        val hasGradlew = File(root, "gradlew").exists()
        val generatedYaml = buildTailoredYaml(
            project = project,
            gradleTask = gradleTask,
            apkGlob = apkGlob,
            jdkVersion = jdkVersion,
            compileSdk = compileSdk,
            hasGradlew = hasGradlew,
            targetProfile = targetProfile,
            buildType = buildType,
            existingYaml = existingYaml
        )
        val newValidation = validateYaml(generatedYaml)
        val diffText = computeLineDiff(existingYaml, generatedYaml)

        val repoTree = buildCompactTree(root)
        val promptMarkdown = build20SectionPrompt(
            project = project,
            workflowPath = workflowPath,
            repoTree = repoTree,
            existingYaml = existingYaml,
            existingIssues = existingValidation,
            projectIssues = issues.filter { it.status == "OPEN" },
            generatedYaml = generatedYaml,
            gradleTask = gradleTask,
            apkGlob = apkGlob,
            jdkVersion = jdkVersion,
            compileSdk = compileSdk,
            targetProfile = targetProfile,
            buildType = buildType,
            hasGradlew = hasGradlew
        )

        return WorkflowPromptEntity(
            id = UUID.randomUUID().toString(),
            projectId = project.id,
            title = "${project.appName} • ${targetProfile.lowercase().replaceFirstChar { it.uppercase() }} ($buildType)",
            workflowPath = workflowPath,
            promptMarkdown = promptMarkdown,
            generatedYaml = generatedYaml,
            existingYaml = existingYaml,
            validationErrors = newValidation.joinToString("\n"),
            diffText = diffText,
            createdAt = System.currentTimeMillis()
        )
    }

    private fun buildTailoredYaml(
        project: ProjectEntity,
        gradleTask: String,
        apkGlob: String,
        jdkVersion: String,
        compileSdk: Int,
        hasGradlew: Boolean,
        targetProfile: String,
        buildType: String,
        existingYaml: String
    ): String {
        val branch = project.githubBranch.ifBlank { "main" }
        val preserveSigning = buildType.equals("release", true) || existingYaml.contains("KEYSTORE")
        val gradleCmd = if (hasGradlew) "./gradlew" else "gradle"
        val cleanName = project.appName.replace(Regex("""[^A-Za-z0-9._-]+"""), "-").lowercase().trim('-').ifBlank { "android-app" }
        val testTask = if (gradleTask.startsWith(":")) {
            gradleTask.substringBeforeLast(":") + ":testDebugUnitTest"
        } else {
            "testDebugUnitTest"
        }

        return buildString {
            appendLine("name: ${project.appName} Cloud APK Build")
            appendLine()
            appendLine("on:")
            appendLine("  push:")
            appendLine("    branches: [ \"$branch\" ]")
            appendLine("  pull_request:")
            appendLine("    branches: [ \"$branch\" ]")
            appendLine("  workflow_dispatch:")
            appendLine("    inputs:")
            appendLine("      build_type:")
            appendLine("        description: \"Build variant (${buildType})\"")
            appendLine("        required: false")
            appendLine("        default: \"$buildType\"")
            appendLine("      device_profile:")
            appendLine("        description: \"Target device profile\"")
            appendLine("        required: false")
            appendLine("        default: \"$targetProfile\"")
            appendLine()
            appendLine("permissions:")
            appendLine("  contents: read")
            appendLine()
            appendLine("concurrency:")
            appendLine("  group: \${{ github.workflow }}-\${{ github.ref }}")
            appendLine("  cancel-in-progress: true")
            appendLine()
            appendLine("jobs:")
            appendLine("  build:")
            appendLine("    name: Build APK ($targetProfile • $buildType)")
            appendLine("    runs-on: ubuntu-latest")
            appendLine("    timeout-minutes: 25")
            appendLine("    steps:")
            appendLine("      - name: Checkout repository")
            appendLine("        uses: actions/checkout@v4")
            appendLine()
            appendLine("      - name: Set up JDK $jdkVersion")
            appendLine("        uses: actions/setup-java@v4")
            appendLine("        with:")
            appendLine("          distribution: \"temurin\"")
            appendLine("          java-version: \"$jdkVersion\"")
            appendLine()
            appendLine("      - name: Set up Android SDK")
            appendLine("        uses: android-actions/setup-android@v3")
            appendLine("        with:")
            appendLine("          packages: \"platform-tools platforms;android-$compileSdk\"")
            appendLine()
            appendLine("      - name: Setup Gradle with caching")
            appendLine("        uses: gradle/actions/setup-gradle@v4")
            if (hasGradlew) {
                appendLine()
                appendLine("      - name: Ensure gradlew is executable")
                appendLine("        run: chmod +x ./gradlew")
            }
            if (preserveSigning) {
                appendLine()
                appendLine("      - name: Restore release keystore (if configured)")
                appendLine("        if: \${{ env.RELEASE_KEYSTORE_BASE64 != '' }}")
                appendLine("        env:")
                appendLine("          RELEASE_KEYSTORE_BASE64: \${{ secrets.RELEASE_KEYSTORE_BASE64 }}")
                appendLine("        run: echo \"\$RELEASE_KEYSTORE_BASE64\" | base64 --decode > keystore.jks")
            }
            appendLine()
            appendLine("      - name: Run unit tests")
            appendLine("        continue-on-error: true")
            appendLine("        run: $gradleCmd $testTask --stacktrace --no-daemon")
            appendLine()
            appendLine("      - name: Build APK ($gradleTask)")
            appendLine("        env:")
            appendLine("          KEYSTORE_PATH: \${{ github.workspace }}/keystore.jks")
            appendLine("          STORE_PASSWORD: \${{ secrets.KEYSTORE_STORE_PASSWORD }}")
            appendLine("          KEY_ALIAS: \${{ secrets.KEYSTORE_KEY_ALIAS }}")
            appendLine("          KEY_PASSWORD: \${{ secrets.KEYSTORE_KEY_PASSWORD }}")
            appendLine("        run: $gradleCmd $gradleTask --stacktrace --no-daemon -Dorg.gradle.jvmargs=-Xmx3g")
            appendLine()
            appendLine("      - name: Verify generated APK outputs")
            appendLine("        run: ls -lh $apkGlob")
            appendLine()
            appendLine("      - name: Upload APK Artifact")
            appendLine("        if: success()")
            appendLine("        uses: actions/upload-artifact@v4")
            appendLine("        with:")
            appendLine("          name: $cleanName-$targetProfile-$buildType")
            appendLine("          path: $apkGlob")
            appendLine("          if-no-files-found: error")
            appendLine("          retention-days: 14")
            appendLine()
            appendLine("      - name: Upload build diagnostics on failure")
            appendLine("        if: failure()")
            appendLine("        uses: actions/upload-artifact@v4")
            appendLine("        with:")
            appendLine("          name: $cleanName-failure-reports")
            appendLine("          path: |")
            appendLine("            **/build/reports/**")
            appendLine("            **/build/outputs/logs/**")
            appendLine("          if-no-files-found: ignore")
            appendLine("          retention-days: 7")
        }.trimEnd()
    }

    private fun build20SectionPrompt(
        project: ProjectEntity,
        workflowPath: String,
        repoTree: String,
        existingYaml: String,
        existingIssues: List<String>,
        projectIssues: List<ProjectIssueEntity>,
        generatedYaml: String,
        gradleTask: String,
        apkGlob: String,
        jdkVersion: String,
        compileSdk: Int,
        targetProfile: String,
        buildType: String,
        hasGradlew: Boolean
    ): String = buildString {
        appendLine("# GITHUB ACTIONS WORKFLOW UPDATE PROMPT — ${project.appName.uppercase()}")
        appendLine()
        appendLine("Update the GitHub Actions CI/CD workflow for **${project.appName}** (`${project.applicationId.ifBlank { project.packageName }}`) strictly following its actual inspected project structure. Preserve all existing app functionality, package names, application IDs, and signing configs.")
        appendLine()
        appendLine("## 1. Exact Repository Structure (Inspected)")
        appendLine("```text")
        appendLine(repoTree)
        appendLine("```")
        appendLine()
        appendLine("## 2. Exact Workflow File Path")
        appendLine("`$workflowPath`")
        appendLine()
        appendLine("## 3. Existing Workflow Analysis")
        if (existingYaml.isBlank()) {
            appendLine("No existing workflow file was found. Create a new workflow at `$workflowPath`.")
        } else {
            appendLine("Existing workflow detected (${existingYaml.lines().size} lines). Preserve valid branch triggers and secret names while upgrading outdated actions and fixing errors.")
        }
        appendLine()
        appendLine("## 4. Identified Workflow & Project Problems")
        if (existingIssues.isEmpty() && projectIssues.isEmpty()) {
            appendLine("- No critical workflow syntax issues detected; apply standardized caching, failure diagnostics, and v4 actions.")
        } else {
            existingIssues.forEach { appendLine("- [Workflow] $it") }
            projectIssues.take(10).forEach {
                appendLine("- [${it.severity}] ${it.title} (${it.filePath}:${it.lineNumber}) — ${it.exactSolution}")
            }
        }
        appendLine()
        appendLine("## 5. Required Workflow Changes")
        appendLine("- Build System detected: **${project.buildSystem}** (AGP `${project.agpVersion}`, Gradle `${project.gradleVersion}`, Kotlin `${project.kotlinVersion}`)")
        appendLine("- Modules detected: `${project.modulesCsv.ifBlank { ":app" }}`")
        appendLine("- Upgrade legacy actions (`checkout@v3`, `upload-artifact@v3`) to `v4`.")
        appendLine("- Add `concurrency` cancellation to avoid wasted free-tier runner minutes.")
        appendLine("- Keep minimal `permissions: contents: read`.")
        appendLine()
        appendLine("## 6. Exact Gradle Build Command")
        appendLine("`${if (hasGradlew) "./gradlew" else "gradle"} $gradleTask --stacktrace --no-daemon -Dorg.gradle.jvmargs=-Xmx3g`")
        appendLine()
        appendLine("## 7. JDK Configuration")
        appendLine("Use `actions/setup-java@v4` with Temurin **JDK $jdkVersion** (project declares `${project.javaVersion}`).")
        appendLine()
        appendLine("## 8. Android SDK Setup")
        appendLine("Use `android-actions/setup-android@v3` installing `platform-tools` and `platforms;android-$compileSdk` (matches `compileSdk = ${project.compileSdk.ifBlank { compileSdk.toString() }}`, `minSdk = ${project.minSdk}`, `targetSdk = ${project.targetSdk}`).")
        appendLine()
        appendLine("## 9. Dependency Caching")
        appendLine("Use `gradle/actions/setup-gradle@v4` for automatic Gradle wrapper, caches, and build scans.")
        appendLine()
        appendLine("## 10. Build Configuration")
        appendLine("- Target variant: `$buildType` | Device profile: `$targetProfile`")
        appendLine("- Version: `${project.versionName.ifBlank { "unknown" }}` (code `${project.versionCode.ifBlank { "unknown" }}`)")
        appendLine()
        appendLine("## 11. Exact APK Output Paths")
        appendLine("`$apkGlob`")
        appendLine()
        appendLine("## 12. Artifact Upload Configuration")
        appendLine("Upload via `actions/upload-artifact@v4` with `if-no-files-found: error` and 14-day retention.")
        appendLine()
        appendLine("## 13. Build Failure Reporting & 14. Build Logs")
        appendLine("Pass `--stacktrace` and add a `if: failure()` upload step archiving `**/build/reports/**` and `**/build/outputs/logs/**`.")
        appendLine()
        appendLine("## 15. Permissions & 16. Secret Handling")
        appendLine("- Use least-privilege `permissions: contents: read`.")
        appendLine("- Never hardcode tokens or passwords in YAML or Kotlin/Gradle files.")
        appendLine("- Sanitize logs and never print secret env vars.")
        appendLine()
        appendLine("## 17. Signing Configuration")
        appendLine("Store release keystore secrets in GitHub Secrets: `RELEASE_KEYSTORE_BASE64`, `KEYSTORE_STORE_PASSWORD`, `KEYSTORE_KEY_ALIAS`, `KEYSTORE_KEY_PASSWORD`. Do not overwrite existing `signingConfigs`.")
        appendLine()
        appendLine("## 18. Device-Specific Build Profile")
        appendLine("Target profile: **$targetProfile**. Verify manifest features and responsive layouts match before distributing.")
        appendLine()
        appendLine("## 19. Validation & 20. Testing Requirements")
        appendLine("- Validate YAML syntax (spaces only, no tabs, valid action tags).")
        appendLine("- Execute unit tests before/with packaging when tests exist.")
        appendLine("- Confirm APK exists with `ls -lh $apkGlob` before upload.")
        appendLine("- **Rollback instruction**: Back up existing `$workflowPath` before editing; restore previous commit with `git checkout HEAD~1 -- $workflowPath` if needed.")
        appendLine()
        appendLine("## Complete Updated Workflow YAML")
        appendLine("```yaml")
        appendLine(generatedYaml)
        appendLine("```")
    }.trimEnd()

    /**
     * Lightweight offline YAML validator catching common GitHub Actions mistakes.
     */
    fun validateYaml(yaml: String): List<String> {
        val findings = mutableListOf<String>()
        if (yaml.isBlank()) {
            findings.add("ERROR: Workflow YAML is empty")
            return findings
        }
        val lines = yaml.lines()
        lines.forEachIndexed { idx, line ->
            val lineNo = idx + 1
            if (line.contains('\t')) {
                findings.add("ERROR: Tab character found on line $lineNo — YAML requires spaces only")
            }
            if (line.contains("actions/checkout@v2") || line.contains("actions/checkout@v3")) {
                findings.add("WARN: Outdated actions/checkout on line $lineNo — upgrade to @v4")
            }
            if (line.contains("actions/upload-artifact@v2") || line.contains("actions/upload-artifact@v3")) {
                findings.add("WARN: Deprecated upload-artifact on line $lineNo — upgrade to @v4")
            }
            if (line.contains("actions/setup-java@v2") || line.contains("actions/setup-java@v3")) {
                findings.add("WARN: Outdated setup-java on line $lineNo — upgrade to @v4")
            }
            if (line.contains("secrets.") && line.contains("echo ") && !line.contains("base64")) {
                findings.add("WARN: Potential secret echo on line $lineNo — avoid printing secrets in logs")
            }
        }
        if (!yaml.contains(Regex("""(?m)^on:"""))) findings.add("ERROR: Missing top-level 'on:' trigger block")
        if (!yaml.contains(Regex("""(?m)^jobs:"""))) findings.add("ERROR: Missing top-level 'jobs:' block")
        if (!yaml.contains("runs-on:")) findings.add("ERROR: Missing 'runs-on:' runner definition")
        if (!yaml.contains("steps:")) findings.add("ERROR: Missing 'steps:' sequence in job")
        if (!yaml.contains(Regex("""(?m)^permissions:"""))) {
            findings.add("WARN: Missing explicit 'permissions:' block — add 'contents: read' for least privilege")
        }
        return findings
    }

    fun computeLineDiff(oldText: String, newText: String): String {
        val oldLines = if (oldText.isBlank()) emptyList() else oldText.lines()
        val newLines = newText.lines()
        val sb = StringBuilder()
        if (oldLines.isEmpty()) {
            newLines.forEach { sb.appendLine("+ $it") }
            return sb.toString().trimEnd()
        }
        val oldSet = oldLines.toSet()
        val newSet = newLines.toSet()
        oldLines.forEach { line ->
            if (line !in newSet) sb.appendLine("- $line")
        }
        newLines.forEach { line ->
            if (line !in oldSet) sb.appendLine("+ $line")
        }
        return if (sb.isEmpty()) "No changes — workflow matches generated configuration." else sb.toString().trimEnd()
    }

    private fun buildCompactTree(root: File): String {
        if (!root.exists()) return "(workspace unavailable)"
        val skip = setOf(".git", "build", ".gradle", ".idea", "node_modules")
        val items = mutableListOf<String>()
        root.walkTopDown()
            .maxDepth(3)
            .onEnter { it.name !in skip }
            .filter { it != root }
            .take(60)
            .forEach { f ->
                val rel = f.absolutePath.removePrefix(root.absolutePath).trimStart('/')
                items.add(if (f.isDirectory) "$rel/" else rel)
            }
        return items.sorted().joinToString("\n").ifBlank { "(empty directory)" }
    }
}
