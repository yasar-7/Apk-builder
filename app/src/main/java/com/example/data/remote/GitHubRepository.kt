package com.example.data.remote

import android.content.Context
import android.util.Base64
import com.example.engine.ImportResult
import com.example.engine.ProjectImporter
import com.example.security.SecureTokenStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/**
 * Real GitHub REST API v3 client using OkHttp.
 * Tokens are read dynamically from hardware-backed SecureTokenStore and never logged.
 */
class GitHubRepository(
    private val context: Context,
    val tokenStore: SecureTokenStore
) {
    private val baseUrl = "https://api.github.com"
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private fun buildRequest(url: String, tokenOverride: String? = null): Request.Builder {
        val token = tokenOverride ?: tokenStore.getToken()
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "SonicAIApkBuilder/1.0")
        if (!token.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $token")
        }
        return builder
    }

    suspend fun verifyAndSaveToken(
        token: String,
        expiresNote: String = ""
    ): Result<GitHubUser> = withContext(Dispatchers.IO) {
        try {
            val cleaned = token.trim()
                .removePrefix("Bearer ")
                .removePrefix("bearer ")
                .removePrefix("token ")
                .replace("\n", "")
                .replace("\r", "")
                .trim()
            if (cleaned.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Token cannot be empty. Paste your GitHub Personal Access Token."))

            val req = buildRequest("$baseUrl/user", tokenOverride = cleaned).get().build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    val msg = friendlyError(res.code, parseErrorMessage(body, res.code))
                    return@withContext Result.failure(IllegalStateException(msg))
                }
                val json = JSONObject(body)
                val login = json.optString("login")
                val name = json.optString("name", login)
                val scopes = res.header("X-OAuth-Scopes")
                    ?.takeIf { it.isNotBlank() }
                    ?: "Fine-grained token (header omitted by GitHub)"
                val remaining = res.header("X-RateLimit-Remaining")?.toIntOrNull() ?: -1
                val limit = res.header("X-RateLimit-Limit")?.toIntOrNull() ?: -1
                val reset = res.header("X-RateLimit-Reset")?.toLongOrNull() ?: 0L

                tokenStore.saveToken(cleaned, username = login, scopes = scopes, expiresAtNote = expiresNote)
                tokenStore.updateSessionInfo(login, scopes, remaining, limit, reset)

                Result.success(
                    GitHubUser(
                        login = login,
                        name = name,
                        scopes = scopes,
                        rateRemaining = remaining,
                        rateLimit = limit,
                        rateResetEpoch = reset
                    )
                )
            }
        } catch (e: java.net.UnknownHostException) {
            Result.failure(IllegalStateException("No internet connection. Check Wi-Fi/mobile data, or export the Build-Ready ZIP offline."))
        } catch (e: java.net.SocketTimeoutException) {
            Result.failure(IllegalStateException("GitHub timed out. Please retry in a few seconds."))
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.message ?: "Unable to connect to GitHub."))
        }
    }

    suspend fun createRepository(
        repoName: String,
        isPrivate: Boolean,
        description: String = "Created by Sonic AI APK Builder for automated cloud APK builds"
    ): Result<GitHubRepo> = withContext(Dispatchers.IO) {
        try {
            val safeName = repoName.replace(Regex("""[^A-Za-z0-9._-]"""), "-").trim('-', '.').ifBlank { "sonic-android-build" }.take(90)
            val payload = JSONObject().apply {
                put("name", safeName)
                put("description", description)
                put("private", isPrivate)
                put("auto_init", true) // Ensures default branch exists for Git Trees API
            }
            val req = buildRequest("$baseUrl/user/repos")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException(friendlyError(res.code, parseErrorMessage(body, res.code))))
                }
                val o = JSONObject(body)
                Result.success(
                    GitHubRepo(
                        id = o.optLong("id"),
                        name = o.optString("name"),
                        fullName = o.optString("full_name"),
                        owner = o.optJSONObject("owner")?.optString("login").orEmpty(),
                        isPrivate = o.optBoolean("private", isPrivate),
                        defaultBranch = o.optString("default_branch", "main"),
                        language = "Kotlin",
                        description = description,
                        updatedAt = o.optString("updated_at", "")
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Could not create repo: ${e.message}"))
        }
    }

    /**
     * Uploads an entire local Android project directory + workflow YAML in ONE atomic Git commit
     * via the GitHub Git Data API (blobs -> tree -> commit -> ref update).
     */
    suspend fun uploadProjectAsAtomicCommit(
        owner: String,
        repo: String,
        branch: String,
        projectRoot: File,
        workflowPath: String,
        workflowYaml: String,
        commitMessage: String,
        onFileProgress: (Int, Int) -> Unit = { _, _ -> }
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            // 1. Resolve current branch HEAD commit & base tree
            val refReq = buildRequest("$baseUrl/repos/$owner/$repo/git/ref/heads/$branch").get().build()
            val headCommitSha = client.newCall(refReq).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException(friendlyError(res.code, parseErrorMessage(body, res.code))))
                }
                JSONObject(body).getJSONObject("object").getString("sha")
            }

            // 2. Gather project files safely (skip build caches & huge blobs)
            val skipDirs = setOf(".git", "build", ".gradle", ".idea", "node_modules")
            val files = projectRoot.walkTopDown()
                .onEnter { it.name !in skipDirs }
                .filter { it.isFile && it.length() < 8_000_000L } // 8 MB per file limit
                .take(400)
                .toList()

            val treeEntries = JSONArray()
            val total = files.size + 1
            var uploaded = 0

            for (file in files) {
                val relPath = file.absolutePath.removePrefix(projectRoot.absolutePath).trimStart('/').replace('\\', '/')
                if (relPath == workflowPath.trimStart('/')) continue // Replaced by generated workflow below
                val blobSha = createBlob(owner, repo, file.readBytes())
                    .getOrElse { return@withContext Result.failure(it) }
                treeEntries.put(JSONObject().apply {
                    put("path", relPath)
                    put("mode", if (relPath == "gradlew") "100755" else "100644")
                    put("type", "blob")
                    put("sha", blobSha)
                })
                uploaded++
                onFileProgress(uploaded, total)
            }

            // Add generated workflow YAML with 100644 mode
            val wfBlobSha = createBlob(owner, repo, workflowYaml.toByteArray(Charsets.UTF_8))
                .getOrElse { return@withContext Result.failure(it) }
            treeEntries.put(JSONObject().apply {
                put("path", workflowPath.trimStart('/'))
                put("mode", "100644")
                put("type", "blob")
                put("sha", wfBlobSha)
            })
            onFileProgress(total, total)

            // 3. Create Git tree
            val treePayload = JSONObject().apply {
                put("tree", treeEntries)
            }
            val treeReq = buildRequest("$baseUrl/repos/$owner/$repo/git/trees")
                .post(treePayload.toString().toRequestBody(jsonMedia))
                .build()
            val newTreeSha = client.newCall(treeReq).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException(friendlyError(res.code, parseErrorMessage(body, res.code))))
                }
                JSONObject(body).getString("sha")
            }

            // 4. Create commit pointing to the new tree
            val commitPayload = JSONObject().apply {
                put("message", commitMessage)
                put("tree", newTreeSha)
                put("parents", JSONArray().put(headCommitSha))
            }
            val commitReq = buildRequest("$baseUrl/repos/$owner/$repo/git/commits")
                .post(commitPayload.toString().toRequestBody(jsonMedia))
                .build()
            val newCommitSha = client.newCall(commitReq).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException(friendlyError(res.code, parseErrorMessage(body, res.code))))
                }
                JSONObject(body).getString("sha")
            }

            // 5. Fast-forward branch ref
            val updateRefPayload = JSONObject().apply {
                put("sha", newCommitSha)
                put("force", false)
            }
            val updateRefReq = buildRequest("$baseUrl/repos/$owner/$repo/git/refs/heads/$branch")
                .patch(updateRefPayload.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(updateRefReq).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException(friendlyError(res.code, parseErrorMessage(body, res.code))))
                }
            }

            Result.success(newCommitSha)
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Upload failed: ${e.message}"))
        }
    }

    private fun createBlob(owner: String, repo: String, bytes: ByteArray): Result<String> {
        val payload = JSONObject().apply {
            put("content", Base64.encodeToString(bytes, Base64.NO_WRAP))
            put("encoding", "base64")
        }
        val req = buildRequest("$baseUrl/repos/$owner/$repo/git/blobs")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()
        return client.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                Result.failure(IllegalStateException(friendlyError(res.code, parseErrorMessage(body, res.code))))
            } else {
                Result.success(JSONObject(body).getString("sha"))
            }
        }
    }

    private fun friendlyError(code: Int, raw: String): String = when (code) {
        401 -> "Invalid or expired GitHub token (401). Generate a fresh token with 'repo' + 'workflow' scopes."
        403 -> "Permission denied (403): $raw. Ensure your token has Contents (Read/Write), Actions (Read/Write), and Workflows (Read/Write) permissions."
        404 -> "Not found (404): $raw. Check token repository access or branch name."
        422 -> "GitHub rejected the request (422): $raw."
        else -> "GitHub error ($code): $raw"
    }

    suspend fun refreshSession(): Result<GitHubUser> = withContext(Dispatchers.IO) {
        val token = tokenStore.getToken()
            ?: return@withContext Result.failure(IllegalStateException("GitHub is not connected."))
        verifyAndSaveToken(token, tokenStore.getMetadata().expiresAtNote)
    }

    suspend fun listRepositories(): Result<List<GitHubRepo>> = withContext(Dispatchers.IO) {
        try {
            val req = buildRequest("$baseUrl/user/repos?per_page=100&sort=updated&affiliation=owner,collaborator").get().build()
            client.newCall(req).execute().use { res ->
                updateRateHeaders(res.header("X-RateLimit-Remaining"), res.header("X-RateLimit-Limit"), res.header("X-RateLimit-Reset"))
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) return@withContext Result.failure(IllegalStateException("Failed to fetch repos (${res.code}): ${parseErrorMessage(body, res.code)}"))
                val arr = JSONArray(body)
                val repos = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    GitHubRepo(
                        id = o.optLong("id"),
                        name = o.optString("name"),
                        fullName = o.optString("full_name"),
                        owner = o.optJSONObject("owner")?.optString("login").orEmpty(),
                        isPrivate = o.optBoolean("private", false),
                        defaultBranch = o.optString("default_branch", "main"),
                        language = o.optString("language", "Unknown").ifBlank { "Unknown" },
                        description = o.optString("description", "").takeUnless { it == "null" }.orEmpty(),
                        updatedAt = o.optString("updated_at", "")
                    )
                }
                Result.success(repos)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun listWorkflows(owner: String, repo: String): Result<List<GitHubWorkflow>> = withContext(Dispatchers.IO) {
        try {
            val req = buildRequest("$baseUrl/repos/$owner/$repo/actions/workflows").get().build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) return@withContext Result.failure(IllegalStateException("Workflows fetch failed (${res.code}): ${parseErrorMessage(body, res.code)}"))
                val arr = JSONObject(body).optJSONArray("workflows") ?: JSONArray()
                val items = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    GitHubWorkflow(
                        id = o.optLong("id"),
                        name = o.optString("name"),
                        path = o.optString("path"),
                        state = o.optString("state")
                    )
                }
                Result.success(items)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getFileContent(owner: String, repo: String, path: String, branch: String): Result<GitHubFileContent> =
        withContext(Dispatchers.IO) {
            try {
                val url = "$baseUrl/repos/$owner/$repo/contents/${path.trimStart('/')}?ref=$branch"
                val req = buildRequest(url).get().build()
                client.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful) return@withContext Result.failure(IllegalStateException("File read failed (${res.code}): ${parseErrorMessage(body, res.code)}"))
                    val o = JSONObject(body)
                    val encoded = o.optString("content").replace("\n", "")
                    val decoded = String(Base64.decode(encoded, Base64.DEFAULT), Charsets.UTF_8)
                    Result.success(GitHubFileContent(o.optString("path"), o.optString("sha"), decoded))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun putFileContent(
        owner: String,
        repo: String,
        path: String,
        content: String,
        commitMessage: String,
        branch: String,
        existingSha: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val encoded = Base64.encodeToString(content.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            val payload = JSONObject().apply {
                put("message", commitMessage)
                put("content", encoded)
                put("branch", branch)
                if (!existingSha.isNullOrBlank()) put("sha", existingSha)
            }
            val url = "$baseUrl/repos/$owner/$repo/contents/${path.trimStart('/')}"
            val req = buildRequest(url).put(payload.toString().toRequestBody(jsonMedia)).build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) return@withContext Result.failure(IllegalStateException("Commit failed (${res.code}): ${parseErrorMessage(body, res.code)}"))
                val sha = JSONObject(body).optJSONObject("commit")?.optString("sha").orEmpty()
                Result.success(sha)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun dispatchWorkflow(
        owner: String,
        repo: String,
        workflowIdOrFile: String,
        branch: String,
        inputs: Map<String, String> = emptyMap()
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("ref", branch)
                if (inputs.isNotEmpty()) {
                    put("inputs", JSONObject(inputs))
                }
            }
            val url = "$baseUrl/repos/$owner/$repo/actions/workflows/$workflowIdOrFile/dispatches"
            val req = buildRequest(url).post(payload.toString().toRequestBody(jsonMedia)).build()
            client.newCall(req).execute().use { res ->
                if (res.isSuccessful) Result.success(Unit)
                else Result.failure(IllegalStateException("Dispatch failed (${res.code}): ${parseErrorMessage(res.body?.string().orEmpty(), res.code)}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun listWorkflowRuns(owner: String, repo: String): Result<List<GitHubWorkflowRun>> =
        withContext(Dispatchers.IO) {
            try {
                val req = buildRequest("$baseUrl/repos/$owner/$repo/actions/runs?per_page=20").get().build()
                client.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful) return@withContext Result.failure(IllegalStateException("Runs fetch failed (${res.code}): ${parseErrorMessage(body, res.code)}"))
                    val arr = JSONObject(body).optJSONArray("workflow_runs") ?: JSONArray()
                    val runs = (0 until arr.length()).map { i ->
                        val o = arr.getJSONObject(i)
                        GitHubWorkflowRun(
                            id = o.optLong("id"),
                            name = o.optString("name"),
                            headBranch = o.optString("head_branch"),
                            headSha = o.optString("head_sha").take(7),
                            status = o.optString("status"),
                            conclusion = o.optString("conclusion").takeUnless { it == "null" }.orEmpty(),
                            htmlUrl = o.optString("html_url"),
                            createdAt = o.optString("created_at"),
                            updatedAt = o.optString("updated_at"),
                            runNumber = o.optInt("run_number")
                        )
                    }
                    Result.success(runs)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun getRunJobs(owner: String, repo: String, runId: Long): Result<List<GitHubJob>> =
        withContext(Dispatchers.IO) {
            try {
                val req = buildRequest("$baseUrl/repos/$owner/$repo/actions/runs/$runId/jobs").get().build()
                client.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful) return@withContext Result.failure(IllegalStateException("Jobs fetch failed (${res.code})"))
                    val arr = JSONObject(body).optJSONArray("jobs") ?: JSONArray()
                    val jobs = (0 until arr.length()).map { i ->
                        val o = arr.getJSONObject(i)
                        val stepsArr = o.optJSONArray("steps") ?: JSONArray()
                        val steps = (0 until stepsArr.length()).map { j ->
                            val s = stepsArr.getJSONObject(j)
                            GitHubJobStep(
                                name = s.optString("name"),
                                status = s.optString("status"),
                                conclusion = s.optString("conclusion").takeUnless { it == "null" }.orEmpty()
                            )
                        }
                        GitHubJob(
                            id = o.optLong("id"),
                            name = o.optString("name"),
                            status = o.optString("status"),
                            conclusion = o.optString("conclusion").takeUnless { it == "null" }.orEmpty(),
                            steps = steps
                        )
                    }
                    Result.success(jobs)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun cancelRun(owner: String, repo: String, runId: Long): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val req = buildRequest("$baseUrl/repos/$owner/$repo/actions/runs/$runId/cancel")
                    .post("{}".toRequestBody(jsonMedia)).build()
                client.newCall(req).execute().use { res ->
                    if (res.isSuccessful) Result.success(Unit)
                    else Result.failure(IllegalStateException("Cancel failed (${res.code})"))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun rerunWorkflow(owner: String, repo: String, runId: Long): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val req = buildRequest("$baseUrl/repos/$owner/$repo/actions/runs/$runId/rerun")
                    .post("{}".toRequestBody(jsonMedia)).build()
                client.newCall(req).execute().use { res ->
                    if (res.isSuccessful) Result.success(Unit)
                    else Result.failure(IllegalStateException("Rerun failed (${res.code})"))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun downloadSanitizedRunLogs(owner: String, repo: String, runId: Long): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val req = buildRequest("$baseUrl/repos/$owner/$repo/actions/runs/$runId/logs").get().build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@withContext Result.failure(IllegalStateException("Logs download failed (${res.code})"))
                    val stream = res.body?.byteStream()
                        ?: return@withContext Result.failure(IllegalStateException("Empty logs response."))
                    val sb = StringBuilder()
                    var totalChars = 0
                    val maxChars = 40_000 // Low-RAM guard
                    ZipInputStream(stream).use { zis ->
                        var entry = zis.nextEntry
                        while (entry != null && totalChars < maxChars) {
                            if (!entry.isDirectory && entry.name.endsWith(".txt")) {
                                sb.appendLine("=== ${entry.name} ===")
                                val baos = ByteArrayOutputStream()
                                val buf = ByteArray(4096)
                                var r: Int
                                while (zis.read(buf).also { r = it } != -1 && baos.size() < 20_000) {
                                    baos.write(buf, 0, r)
                                }
                                val chunk = baos.toString("UTF-8")
                                sb.appendLine(chunk.takeLast(8_000))
                                totalChars += chunk.length.coerceAtMost(8_000)
                            }
                            zis.closeEntry()
                            entry = zis.nextEntry
                        }
                    }
                    Result.success(tokenStore.sanitizeLogs(sb.toString()))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun listArtifacts(owner: String, repo: String, runId: Long): Result<List<GitHubArtifact>> =
        withContext(Dispatchers.IO) {
            try {
                val req = buildRequest("$baseUrl/repos/$owner/$repo/actions/runs/$runId/artifacts").get().build()
                client.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful) return@withContext Result.failure(IllegalStateException("Artifacts fetch failed (${res.code})"))
                    val arr = JSONObject(body).optJSONArray("artifacts") ?: JSONArray()
                    val items = (0 until arr.length()).map { i ->
                        val o = arr.getJSONObject(i)
                        GitHubArtifact(
                            id = o.optLong("id"),
                            name = o.optString("name"),
                            sizeBytes = o.optLong("size_in_bytes"),
                            expired = o.optBoolean("expired", false),
                            createdAt = o.optString("created_at")
                        )
                    }
                    Result.success(items)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun downloadArtifactApk(
        owner: String,
        repo: String,
        artifactId: Long,
        artifactName: String,
        destDir: File
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val req = buildRequest("$baseUrl/repos/$owner/$repo/actions/artifacts/$artifactId/zip").get().build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@withContext Result.failure(IllegalStateException("Artifact download failed (${res.code})"))
                val body = res.body?.byteStream()
                    ?: return@withContext Result.failure(IllegalStateException("Empty artifact stream."))
                destDir.mkdirs()
                val canonicalBase = destDir.canonicalPath + File.separator
                var extractedApk: File? = null
                val buf = ByteArray(8192)
                ZipInputStream(body).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory && (entry.name.endsWith(".apk") || entry.name.endsWith(".aab"))) {
                            val safeName = "${artifactName}_${entry.name.substringAfterLast('/')}".replace(Regex("""[^A-Za-z0-9._-]"""), "_")
                            val outFile = File(destDir, safeName)
                            if (!outFile.canonicalPath.startsWith(canonicalBase)) {
                                throw SecurityException("Blocked unsafe artifact filename.")
                            }
                            FileOutputStream(outFile).use { fos ->
                                var r: Int
                                while (zis.read(buf).also { r = it } != -1) fos.write(buf, 0, r)
                            }
                            extractedApk = outFile
                            break
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
                val apk = extractedApk
                if (apk != null) Result.success(apk)
                else Result.failure(IllegalStateException("No APK/AAB file found inside artifact archive."))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun importRepoAsWorkspace(owner: String, repo: String, branch: String): Result<ImportResult> =
        withContext(Dispatchers.IO) {
            try {
                val req = buildRequest("$baseUrl/repos/$owner/$repo/zipball/$branch").get().build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@withContext Result.failure(IllegalStateException("Repo download failed (${res.code}): ${parseErrorMessage(res.body?.string().orEmpty(), res.code)}"))
                    val stream = res.body?.byteStream()
                        ?: return@withContext Result.failure(IllegalStateException("Empty zipball stream."))
                    val imported = ProjectImporter.importZipStream(context, stream, "$owner/$repo ($branch)")
                    Result.success(imported)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun updateRateHeaders(rem: String?, lim: String?, reset: String?) {
        val meta = tokenStore.getMetadata()
        tokenStore.updateSessionInfo(
            username = meta.username,
            scopes = meta.scopes,
            rateRemaining = rem?.toIntOrNull() ?: -1,
            rateLimit = lim?.toIntOrNull() ?: -1,
            rateResetEpoch = reset?.toLongOrNull() ?: 0L
        )
    }

    private fun parseErrorMessage(body: String, code: Int): String = try {
        JSONObject(body).optString("message").ifBlank { "HTTP $code" }
    } catch (_: Exception) {
        "HTTP $code"
    }
}
