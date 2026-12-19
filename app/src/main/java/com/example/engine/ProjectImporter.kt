package com.example.engine

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID
import java.util.zip.ZipInputStream

data class ImportResult(
    val projectId: String,
    val projectRoot: File,
    val sourceName: String,
    val totalSizeBytes: Long,
    val fileCount: Int,
    val missingFiles: List<String>,
    val rootDetectionNote: String
)

/**
 * Low-RAM streaming project importer supporting ZIP archives, SAF folder trees,
 * GitHub zipballs, Zip-Slip protection, and multi-depth Android project-root detection.
 */
object ProjectImporter {
    private const val BUFFER_SIZE = 8 * 1024
    private const val MAX_FILES = 15_000
    private const val MAX_UNCOMPRESSED_BYTES = 250L * 1024L * 1024L // 250 MB guard for 4 GB RAM phones
    private val skipDirNames = setOf(".git", "build", ".gradle", ".idea", "node_modules")

    fun workspacesDir(context: Context): File =
        File(context.filesDir, "workspaces").apply { mkdirs() }

    fun importZipFromUri(
        context: Context,
        uri: Uri,
        displayName: String
    ): ImportResult {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Unable to open selected ZIP archive.")
        stream.use { input ->
            return importZipStream(context, input, displayName)
        }
    }

    fun importZipStream(
        context: Context,
        inputStream: InputStream,
        sourceName: String
    ): ImportResult {
        val projectId = UUID.randomUUID().toString()
        val workspaceDir = File(workspacesDir(context), projectId).apply { mkdirs() }
        val canonicalBase = workspaceDir.canonicalPath + File.separator

        var totalBytes = 0L
        var fileCount = 0
        val buffer = ByteArray(BUFFER_SIZE)

        ZipInputStream(BufferedInputStream(inputStream, BUFFER_SIZE)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val entryName = entry.name.replace('\\', '/')
                // Skip heavy build caches and VCS internals to keep RAM/storage lean
                val parts = entryName.split('/')
                if (parts.any { it in skipDirNames }) {
                    zis.closeEntry()
                    entry = zis.nextEntry
                    continue
                }

                val outFile = File(workspaceDir, entryName)
                val canonicalOut = outFile.canonicalPath
                // Strict Zip-Slip path traversal protection
                if (!canonicalOut.startsWith(canonicalBase) && canonicalOut != workspaceDir.canonicalPath) {
                    zis.closeEntry()
                    throw SecurityException("Blocked unsafe ZIP entry path: $entryName")
                }

                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    if (fileCount >= MAX_FILES) {
                        throw IllegalStateException("Archive exceeds safe file limit ($MAX_FILES files).")
                    }
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { fos ->
                        var read: Int
                        while (zis.read(buffer).also { read = it } != -1) {
                            totalBytes += read
                            if (totalBytes > MAX_UNCOMPRESSED_BYTES) {
                                workspaceDir.deleteRecursively()
                                throw IllegalStateException("Archive exceeds safe extracted size limit (250 MB).")
                            }
                            fos.write(buffer, 0, read)
                        }
                    }
                    fileCount++
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val (detectedRoot, note) = detectProjectRoot(workspaceDir)
        val missing = detectMissingStandardFiles(detectedRoot)
        return ImportResult(
            projectId = projectId,
            projectRoot = detectedRoot,
            sourceName = sourceName,
            totalSizeBytes = totalBytes,
            fileCount = fileCount,
            missingFiles = missing,
            rootDetectionNote = note
        )
    }

    fun importFolderFromTreeUri(
        context: Context,
        treeUri: Uri,
        displayName: String
    ): ImportResult {
        val projectId = UUID.randomUUID().toString()
        val workspaceDir = File(workspacesDir(context), projectId).apply { mkdirs() }
        val docId = DocumentsContract.getTreeDocumentId(treeUri)
        val stats = CopyStats()
        copySafTree(context, treeUri, docId, workspaceDir, stats)

        val (detectedRoot, note) = detectProjectRoot(workspaceDir)
        val missing = detectMissingStandardFiles(detectedRoot)
        return ImportResult(
            projectId = projectId,
            projectRoot = detectedRoot,
            sourceName = displayName,
            totalSizeBytes = stats.totalBytes,
            fileCount = stats.fileCount,
            missingFiles = missing,
            rootDetectionNote = note
        )
    }

    private data class CopyStats(var fileCount: Int = 0, var totalBytes: Long = 0L)

    private fun copySafTree(
        context: Context,
        treeUri: Uri,
        parentDocId: String,
        targetDir: File,
        stats: CopyStats
    ) {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        val buffer = ByteArray(BUFFER_SIZE)
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val childId = cursor.getString(0) ?: continue
                val childName = cursor.getString(1) ?: continue
                val mimeType = cursor.getString(2) ?: ""
                if (childName in skipDirNames) continue

                val safeName = childName.replace(Regex("""[/\\]"""), "_")
                val dest = File(targetDir, safeName)
                if (mimeType == DocumentsContract.Document.MIME_TYPE_DIR) {
                    dest.mkdirs()
                    copySafTree(context, treeUri, childId, dest, stats)
                } else {
                    if (stats.fileCount >= MAX_FILES || stats.totalBytes >= MAX_UNCOMPRESSED_BYTES) return
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                    context.contentResolver.openInputStream(docUri)?.use { input ->
                        dest.parentFile?.mkdirs()
                        FileOutputStream(dest).use { out ->
                            var read: Int
                            while (input.read(buffer).also { read = it } != -1) {
                                stats.totalBytes += read
                                out.write(buffer, 0, read)
                            }
                        }
                        stats.fileCount++
                    }
                }
            }
        }
    }

    /**
     * Scores directories up to depth 4 to find the real Android/Gradle project root
     * rather than blindly assuming the first extracted directory.
     */
    fun detectProjectRoot(baseDir: File): Pair<File, String> {
        var bestDir = baseDir
        var bestScore = -1
        var bestReason = "Base directory"

        baseDir.walkTopDown()
            .maxDepth(4)
            .onEnter { it.name !in skipDirNames }
            .filter { it.isDirectory }
            .forEach { dir ->
                var score = 0
                val signals = mutableListOf<String>()
                if (File(dir, "settings.gradle.kts").exists() || File(dir, "settings.gradle").exists()) {
                    score += 40; signals.add("settings.gradle")
                }
                if (File(dir, "build.gradle.kts").exists() || File(dir, "build.gradle").exists()) {
                    score += 30; signals.add("root build.gradle")
                }
                if (File(dir, "gradlew").exists()) {
                    score += 15; signals.add("gradlew")
                }
                if (File(dir, "gradle/wrapper/gradle-wrapper.properties").exists()) {
                    score += 10; signals.add("gradle-wrapper")
                }
                if (File(dir, "app/build.gradle.kts").exists() || File(dir, "app/build.gradle").exists()) {
                    score += 25; signals.add("app module")
                }
                if (File(dir, "src/main/AndroidManifest.xml").exists()) {
                    score += 20; signals.add("AndroidManifest.xml")
                }
                if (File(dir, "gradle/libs.versions.toml").exists()) {
                    score += 8; signals.add("version catalog")
                }
                // Favor shallower path when tied
                if (score > bestScore) {
                    bestScore = score
                    bestDir = dir
                    bestReason = if (signals.isEmpty()) "No Gradle markers found" else signals.joinToString(", ")
                }
            }

        val relative = bestDir.absolutePath.removePrefix(baseDir.absolutePath).trimStart('/')
        val note = if (relative.isEmpty()) {
            "Detected at archive root ($bestReason)"
        } else {
            "Detected in '$relative' ($bestReason)"
        }
        return bestDir to note
    }

    fun detectMissingStandardFiles(root: File): List<String> {
        val missing = mutableListOf<String>()
        if (!File(root, "settings.gradle.kts").exists() && !File(root, "settings.gradle").exists()) {
            missing.add("settings.gradle(.kts)")
        }
        if (!File(root, "build.gradle.kts").exists() && !File(root, "build.gradle").exists()) {
            missing.add("build.gradle(.kts)")
        }
        if (!File(root, "gradlew").exists()) {
            missing.add("gradlew")
        }
        if (!File(root, "gradle/wrapper/gradle-wrapper.properties").exists()) {
            missing.add("gradle/wrapper/gradle-wrapper.properties")
        }
        val hasManifest = root.walkTopDown().maxDepth(5)
            .onEnter { it.name !in skipDirNames }
            .any { it.isFile && it.name == "AndroidManifest.xml" && it.path.contains("src/main") }
        if (!hasManifest) {
            missing.add("src/main/AndroidManifest.xml")
        }
        return missing
    }

    /**
     * Explicit opt-in diagnostic sample project creator (never loaded automatically).
     * Creates a real multi-file Android Kotlin DSL project on disk containing real
     * inspectable issues (missing exported attr, deprecated jcenter, outdated workflow tab/action)
     * so users can verify the inspector, auto-fixer, and workflow generator immediately.
     */
    fun createDiagnosticSampleWorkspace(context: Context): ImportResult {
        val projectId = UUID.randomUUID().toString()
        val root = File(workspacesDir(context), projectId).apply { mkdirs() }

        fun write(rel: String, content: String) {
            val f = File(root, rel)
            f.parentFile?.mkdirs()
            f.writeText(content)
        }

        write(
            "settings.gradle.kts",
            """
            pluginManagement {
                repositories {
                    google()
                    mavenCentral()
                    jcenter()
                }
            }
            rootProject.name = "SonicSampleDiag"
            include(":app")
            """.trimIndent()
        )
        write(
            "build.gradle.kts",
            """
            plugins {
                id("com.android.application") version "8.9.1" apply false
                id("org.jetbrains.kotlin.android") version "2.1.0" apply false
                id("org.jetbrains.kotlin.plugin.compose") version "2.1.0" apply false
            }
            """.trimIndent()
        )
        write(
            "gradle/wrapper/gradle-wrapper.properties",
            """
            distributionBase=GRADLE_USER_HOME
            distributionPath=wrapper/dists
            distributionUrl=https\://services.gradle.org/distributions/gradle-8.11.1-bin.zip
            zipStoreBase=GRADLE_USER_HOME
            zipStorePath=wrapper/dists
            """.trimIndent()
        )
        write("gradlew", "#!/bin/sh\necho gradle wrapper\n")
        write(
            "gradle.properties",
            """
            org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
            android.useAndroidX=true
            kotlin.code.style=official
            """.trimIndent()
        )
        write(
            "app/build.gradle.kts",
            """
            plugins {
                id("com.android.application")
                id("org.jetbrains.kotlin.android")
                id("org.jetbrains.kotlin.plugin.compose")
            }
            android {
                namespace = "com.sonic.samplediag"
                compileSdk = 35
                defaultConfig {
                    applicationId = "com.sonic.samplediag"
                    minSdk = 24
                    targetSdk = 35
                    versionCode = 12
                    versionName = "1.2.0"
                }
                buildTypes {
                    release {
                        isMinifyEnabled = true
                        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
                    }
                }
                compileOptions {
                    sourceCompatibility = JavaVersion.VERSION_17
                    targetCompatibility = JavaVersion.VERSION_17
                }
                buildFeatures {
                    compose = true
                }
            }
            dependencies {
                implementation("androidx.core:core-ktx:1.15.0")
                implementation("androidx.activity:activity-compose:1.10.0")
                implementation(platform("androidx.compose:compose-bom:2025.02.00"))
                implementation("androidx.compose.material3:material3")
                implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
                implementation("androidx.room:room-runtime:2.6.1")
            }
            """.trimIndent()
        )
        write("app/proguard-rules.pro", "-keepattributes *Annotation*\n")
        write(
            "app/src/main/AndroidManifest.xml",
            """
            <?xml version="1.0" encoding="utf-8"?>
            <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                <uses-permission android:name="android.permission.INTERNET" />
                <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
                <application
                    android:allowBackup="true"
                    android:label="@string/app_name">
                    <activity android:name=".MainActivity">
                        <intent-filter>
                            <action android:name="android.intent.action.MAIN" />
                            <category android:name="android.intent.category.LAUNCHER" />
                        </intent-filter>
                    </activity>
                </application>
            </manifest>
            """.trimIndent()
        )
        write(
            "app/src/main/res/values/strings.xml",
            """
            <resources>
                <string name="app_name">Sample Diagnostic App</string>
            </resources>
            """.trimIndent()
        )
        write(
            "app/src/main/java/com/sonic/samplediag/MainActivity.kt",
            """
            package com.sonic.samplediag

            import android.os.Bundle
            import androidx.activity.ComponentActivity
            import androidx.activity.compose.setContent
            import androidx.compose.material3.Text

            class MainActivity : ComponentActivity() {
                override fun onCreate(savedInstanceState: Bundle?) {
                    super.onCreate(savedInstanceState)
                    setContent { Text("Sample Diagnostic Workspace") }
                }
            }
            """.trimIndent()
        )
        write(
            ".github/workflows/android.yml",
            """
            name: Android Build
            on:
              push:
                branches: [ main ]
            jobs:
              build:
                runs-on: ubuntu-latest
                steps:
                  - uses: actions/checkout@v3
                  - name: Build Debug
                    run: ./gradlew assembleDebug
                  - uses: actions/upload-artifact@v3
                    with:
                      name: app-debug
                      path: app/build/outputs/apk/debug/*.apk
            """.trimIndent()
        )

        var fileCount = 0
        var size = 0L
        root.walkTopDown().filter { it.isFile }.forEach { fileCount++; size += it.length() }

        return ImportResult(
            projectId = projectId,
            projectRoot = root,
            sourceName = "SampleDiagnosticWorkspace (Built-in)",
            totalSizeBytes = size,
            fileCount = fileCount,
            missingFiles = emptyList(),
            rootDetectionNote = "Diagnostic sample workspace ready for inspection"
        )
    }
}
