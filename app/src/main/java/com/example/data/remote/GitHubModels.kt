package com.example.data.remote

data class GitHubUser(
    val login: String,
    val name: String,
    val scopes: String,
    val rateRemaining: Int,
    val rateLimit: Int,
    val rateResetEpoch: Long
)

data class GitHubRepo(
    val id: Long,
    val name: String,
    val fullName: String,
    val owner: String,
    val isPrivate: Boolean,
    val defaultBranch: String,
    val language: String,
    val description: String,
    val updatedAt: String
)

data class GitHubWorkflow(
    val id: Long,
    val name: String,
    val path: String,
    val state: String
)

data class GitHubFileContent(
    val path: String,
    val sha: String,
    val content: String
)

data class GitHubWorkflowRun(
    val id: Long,
    val name: String,
    val headBranch: String,
    val headSha: String,
    val status: String,
    val conclusion: String,
    val htmlUrl: String,
    val createdAt: String,
    val updatedAt: String,
    val runNumber: Int
)

data class GitHubJobStep(
    val name: String,
    val status: String,
    val conclusion: String
)

data class GitHubJob(
    val id: Long,
    val name: String,
    val status: String,
    val conclusion: String,
    val steps: List<GitHubJobStep>
)

data class GitHubArtifact(
    val id: Long,
    val name: String,
    val sizeBytes: Long,
    val expired: Boolean,
    val createdAt: String
)
