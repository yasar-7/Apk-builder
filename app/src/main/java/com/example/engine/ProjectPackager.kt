package com.example.engine

import android.content.Context
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Packages a local project workspace (including auto-fixes and the generated
 * .github/workflows/android-build.yml) into a clean Build-Ready ZIP archive.
 */
object ProjectPackager {
    private val skipDirs = setOf(".git", "build", ".gradle", ".idea", "node_modules")

    fun packageBuildReadyZip(
        context: Context,
        projectName: String,
        projectRoot: File,
        workflowPath: String,
        workflowYaml: String,
        instructionsMd: String
    ): File {
        val safeName = projectName.replace(Regex("""[^A-Za-z0-9._-]+"""), "-").trim('-').ifBlank { "android-app" }
        val outFile = File(BackupManager.exportsRoot(context), "${safeName}-build-ready.zip")
        val normalizedWf = workflowPath.trimStart('/').replace('\\', '/')
        val buffer = ByteArray(8 * 1024)

        ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile))).use { zos ->
            // Add project files
            projectRoot.walkTopDown()
                .onEnter { it.name !in skipDirs }
                .filter { it.isFile }
                .forEach { file ->
                    val rel = file.absolutePath.removePrefix(projectRoot.absolutePath)
                        .trimStart('/')
                        .replace('\\', '/')
                    if (rel == normalizedWf || rel == "SONIC_BUILD_INSTRUCTIONS.md") return@forEach
                    zos.putNextEntry(ZipEntry(rel))
                    FileInputStream(file).use { fis ->
                        var r: Int
                        while (fis.read(buffer).also { r = it } != -1) {
                            zos.write(buffer, 0, r)
                        }
                    }
                    zos.closeEntry()
                }

            // Inject generated validated workflow
            zos.putNextEntry(ZipEntry(normalizedWf))
            zos.write(workflowYaml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            // Inject quick build instructions
            zos.putNextEntry(ZipEntry("SONIC_BUILD_INSTRUCTIONS.md"))
            zos.write(instructionsMd.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }

        return outFile
    }
}
