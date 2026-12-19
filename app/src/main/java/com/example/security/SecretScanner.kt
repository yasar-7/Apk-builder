package com.example.security

import java.io.File

data class SecretFinding(
    val type: String,
    val severity: String,
    val filePath: String,
    val lineNumber: Int,
    val maskedPreview: String,
    val recommendation: String
)

/**
 * Scans project source files locally for accidental hardcoded credentials, API keys,
 * GitHub tokens, private keys, and plaintext keystore passwords.
 */
object SecretScanner {
    private data class Rule(
        val type: String,
        val severity: String,
        val regex: Regex,
        val recommendation: String
    )

    private val rules = listOf(
        Rule(
            type = "GitHub Personal Access Token",
            severity = "CRITICAL",
            regex = Regex("""(gh[pousr]_[A-Za-z0-9_]{20,}|github_pat_[A-Za-z0-9_]{20,})"""),
            recommendation = "Revoke immediately on GitHub and store in GitHub Actions Secrets or Keystore."
        ),
        Rule(
            type = "Google API Key",
            severity = "HIGH",
            regex = Regex("""AIza[0-9A-Za-z\-_]{35}"""),
            recommendation = "Restrict key by package name and SHA-1 or move to Secrets Gradle Plugin / Firebase App Check."
        ),
        Rule(
            type = "AWS Access Key ID",
            severity = "CRITICAL",
            regex = Regex("""AKIA[0-9A-Z]{16}"""),
            recommendation = "Rotate AWS IAM credentials and inject via CI/CD secrets."
        ),
        Rule(
            type = "Private Key Material",
            severity = "CRITICAL",
            regex = Regex("""-----BEGIN (?:RSA |EC |DSA |OPENSSH )?PRIVATE KEY-----"""),
            recommendation = "Remove private keys from source control and rewrite repository history if committed."
        ),
        Rule(
            type = "Hardcoded Signing Password",
            severity = "HIGH",
            regex = Regex("""(?i)(storePassword|keyPassword)\s*=\s*["']([^"'$]{4,})["']"""),
            recommendation = "Read signing passwords from environment variables (System.getenv) in CI workflows."
        ),
        Rule(
            type = "Generic Hardcoded Secret",
            severity = "MEDIUM",
            regex = Regex("""(?i)(api_key|secret_key|client_secret|access_token)\s*[:=]\s*["']([A-Za-z0-9\-._/+]{16,})["']"""),
            recommendation = "Move credential out of source code into BuildConfig secrets or encrypted runtime storage."
        )
    )

    private val scannableExtensions = setOf(
        "kt", "java", "kts", "gradle", "xml", "json", "properties", "yml", "yaml", "env", "txt", "cfg"
    )

    private val skipDirs = setOf(".git", "build", ".gradle", "captures", "node_modules")

    fun scanProject(projectRoot: File): List<SecretFinding> {
        val findings = mutableListOf<SecretFinding>()
        val rootPath = projectRoot.absolutePath

        projectRoot.walkTopDown()
            .onEnter { dir -> dir.name !in skipDirs }
            .filter { file ->
                file.isFile &&
                    file.length() < 512_000L && // Low-RAM guard: skip huge binary/generated blobs
                    (file.extension.lowercase() in scannableExtensions || file.name.startsWith(".env")) &&
                    file.name != "google-services.json" // Client Firebase config is expected
            }
            .forEach { file ->
                val relPath = file.absolutePath.removePrefix(rootPath).trimStart('/')
                try {
                    file.useLines { lines ->
                        lines.forEachIndexed { idx, line ->
                            if (line.length > 4000) return@forEachIndexed
                            for (rule in rules) {
                                val match = rule.regex.find(line) ?: continue
                                // Skip obvious example placeholders or androiddebugkey default password
                                val matchedVal = match.value
                                if (matchedVal.contains("MY_", ignoreCase = true) ||
                                    matchedVal.contains("YOUR_", ignoreCase = true) ||
                                    matchedVal.contains("REPLACE_", ignoreCase = true) ||
                                    (rule.type == "Hardcoded Signing Password" && matchedVal.contains("\"android\""))
                                ) {
                                    continue
                                }
                                val masked = if (matchedVal.length > 10) {
                                    matchedVal.take(4) + "••••••••" + matchedVal.takeLast(3)
                                } else {
                                    "••••••••"
                                }
                                findings.add(
                                    SecretFinding(
                                        type = rule.type,
                                        severity = rule.severity,
                                        filePath = relPath,
                                        lineNumber = idx + 1,
                                        maskedPreview = masked,
                                        recommendation = rule.recommendation
                                    )
                                )
                                if (findings.size >= 150) return@forEach
                            }
                        }
                    }
                } catch (_: Exception) {
                    // Ignore unreadable file safely
                }
            }

        return findings
    }
}
