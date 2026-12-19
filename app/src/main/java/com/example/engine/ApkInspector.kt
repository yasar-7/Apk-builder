package com.example.engine

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.zip.ZipFile

data class ApkMetadata(
    val fileName: String,
    val absolutePath: String,
    val sizeBytes: Long,
    val sha256: String,
    val packageName: String,
    val versionName: String,
    val versionCode: String,
    val minSdk: String,
    val targetSdk: String,
    val abis: List<String>,
    val signingStatus: String,
    val isValidZip: Boolean
)

/**
 * Reads genuine APK metadata from local or downloaded cloud build artifacts.
 */
object ApkInspector {

    fun apksDir(context: Context): File = File(context.filesDir, "apks").apply { mkdirs() }

    @Suppress("DEPRECATION")
    fun inspectApk(context: Context, apkFile: File): ApkMetadata {
        val sha256 = computeSha256(apkFile)
        val abis = mutableSetOf<String>()
        var isValid = false
        var hasMetaInfSig = false
        try {
            ZipFile(apkFile).use { zip ->
                isValid = zip.getEntry("AndroidManifest.xml") != null
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val name = entries.nextElement().name
                    if (name.startsWith("lib/")) {
                        val parts = name.split('/')
                        if (parts.size >= 2) abis.add(parts[1])
                    }
                    if (name.startsWith("META-INF/") && (name.endsWith(".RSA") || name.endsWith(".DSA") || name.endsWith(".EC"))) {
                        hasMetaInfSig = true
                    }
                }
            }
        } catch (_: Exception) {
            isValid = false
        }

        var pkgName = "Unknown"
        var versionName = "Unknown"
        var versionCode = "?"
        var minSdk = "?"
        var targetSdk = "?"
        var signingStatus = if (hasMetaInfSig) "V1/JAR Signed" else "Unsigned / Check V2+"

        try {
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                PackageManager.GET_SIGNATURES
            }
            val info = context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, flags)
            if (info != null) {
                pkgName = info.packageName ?: pkgName
                versionName = info.versionName ?: versionName
                versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    info.longVersionCode.toString()
                } else {
                    info.versionCode.toString()
                }
                val appInfo = info.applicationInfo
                if (appInfo != null) {
                    minSdk = appInfo.minSdkVersion.toString()
                    targetSdk = appInfo.targetSdkVersion.toString()
                }
                val hasSigning = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    info.signingInfo?.hasMultipleSigners() == true ||
                        (info.signingInfo?.apkContentsSigners?.isNotEmpty() == true)
                } else {
                    info.signatures?.isNotEmpty() == true
                }
                if (hasSigning) signingStatus = "Verified Signed APK"
            }
        } catch (_: Exception) {
            // Keep archive fallback metadata
        }

        return ApkMetadata(
            fileName = apkFile.name,
            absolutePath = apkFile.absolutePath,
            sizeBytes = apkFile.length(),
            sha256 = sha256,
            packageName = pkgName,
            versionName = versionName,
            versionCode = versionCode,
            minSdk = minSdk,
            targetSdk = targetSdk,
            abis = abis.sorted().ifEmpty { listOf("Universal / Pure DEX") },
            signingStatus = signingStatus,
            isValidZip = isValid
        )
    }

    fun computeSha256(file: File): String = try {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(8192)
        FileInputStream(file).use { fis ->
            var read: Int
            while (fis.read(buf).also { read = it } != -1) {
                digest.update(buf, 0, read)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    } catch (_: Exception) {
        ""
    }
}
