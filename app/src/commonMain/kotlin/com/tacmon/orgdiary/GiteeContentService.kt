package com.tacmon.orgdiary

import io.ktor.client.HttpClient
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLBuilder
import io.ktor.http.URLProtocol
import io.ktor.http.appendPathSegments
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

class GiteeContentService(private val client: HttpClient) {
    suspend fun downloadFile(settings: RepoSettings): RemoteFile? {
        val address = parseRepoAddress(settings.repoUrl)
        val branch = resolveBranch(settings, address)
        return downloadFile(settings, address, branch)
    }

    private suspend fun downloadFile(settings: RepoSettings, address: RepoAddress, branch: String): RemoteFile? {
        val response = client.get(buildContentsUrl(address, settings.filePath)) {
            url {
                parameters.append("access_token", settings.token)
                parameters.append("ref", branch)
            }
        }

        if (response.status == HttpStatusCode.NotFound) return null
        if (response.status.value !in 200..299) {
            throw IllegalStateException(readErrorMessage(response))
        }

        val bodyText = response.bodyAsText()
        val payload = parseRemoteFilePayload(bodyText, settings.filePath) ?: return null
        return RemoteFile(
            sha = payload.sha,
            content = payload.content.decodeBase64()
        )
    }

    suspend fun testConnection(settings: RepoSettings): RemoteFile? {
        val address = parseRepoAddress(settings.repoUrl)
        val branch = resolveBranch(settings, address)
        return downloadFile(settings, address, branch)
    }

    @OptIn(ExperimentalEncodingApi::class)
    suspend fun upsertFile(settings: RepoSettings, content: String, currentSha: String?, message: String) {
        val address = parseRepoAddress(settings.repoUrl)
        val branch = resolveBranch(settings, address)
        val url = buildContentsUrl(address, settings.filePath)
        val encodedContent = Base64.Default.encode(content.encodeToByteArray())

        val response = if (currentSha == null) {
            client.post(url) {
                contentType(ContentType.Application.Json)
                setBody(
                    CreateFileRequest(
                        accessToken = settings.token,
                        content = encodedContent,
                        message = message,
                        branch = branch
                    )
                )
            }
        } else {
            client.put(url) {
                contentType(ContentType.Application.Json)
                setBody(
                    UpdateFileRequest(
                        accessToken = settings.token,
                        content = encodedContent,
                        sha = currentSha,
                        message = message,
                        branch = branch
                    )
                )
            }
        }

        if (response.status.value !in 200..299) {
            throw IllegalStateException(readErrorMessage(response))
        }
    }

    fun close() {
        client.close()
    }

    private suspend fun resolveBranch(settings: RepoSettings, address: RepoAddress): String {
        val repository = fetchRepository(settings, address)
        val defaultBranch = repository.defaultBranch.trim()
        val requestedBranch = settings.branch.trim()

        if (requestedBranch.isBlank()) {
            return defaultBranch.ifBlank {
                throw IllegalStateException("无法确定仓库默认分支，请在仓库设置中填写分支名，例如 master")
            }
        }

        if (requestedBranch == defaultBranch || branchExists(settings, address, requestedBranch)) {
            return requestedBranch
        }

        return defaultBranch.ifBlank {
            throw IllegalStateException("无法确定仓库默认分支，请在仓库设置中填写分支名，例如 master")
        }
    }

    private suspend fun fetchRepository(settings: RepoSettings, address: RepoAddress): RepositoryResponse {
        val response = client.get(buildRepositoryUrl(address)) {
            url {
                parameters.append("access_token", settings.token)
            }
        }

        return when {
            response.status.value in 200..299 -> {
                runCatching {
                    DiaryJson.decodeFromString(RepositoryResponse.serializer(), response.bodyAsText())
                }.getOrElse {
                    throw IllegalStateException("Gitee 仓库响应格式异常，请检查仓库地址")
                }
            }
            response.status == HttpStatusCode.Unauthorized || response.status == HttpStatusCode.Forbidden -> {
                throw IllegalStateException("Gitee 令牌无效，或没有访问该仓库的权限")
            }
            response.status == HttpStatusCode.NotFound -> {
                throw IllegalStateException("未找到仓库，或当前令牌没有访问权限：${address.owner}/${address.repo}")
            }
            else -> throw IllegalStateException(readErrorMessage(response))
        }
    }

    private suspend fun branchExists(settings: RepoSettings, address: RepoAddress, branch: String): Boolean {
        val response = client.get(buildBranchUrl(address, branch)) {
            url {
                parameters.append("access_token", settings.token)
            }
        }

        return when {
            response.status.value in 200..299 -> true
            response.status == HttpStatusCode.NotFound -> false
            response.status == HttpStatusCode.Unauthorized || response.status == HttpStatusCode.Forbidden -> {
                throw IllegalStateException("Gitee 令牌无效，或没有访问该仓库的权限")
            }
            else -> throw IllegalStateException(readErrorMessage(response))
        }
    }

    private suspend fun readErrorMessage(response: io.ktor.client.statement.HttpResponse): String {
        val bodyText = response.bodyAsText()
        val parsedMessage = runCatching {
            DiaryJson.decodeFromString(ApiError.serializer(), bodyText)
                .message
        }.getOrNull()
        val message = parsedMessage?.takeIf { it.isNotBlank() }
            ?: "Gitee 请求失败: ${response.status.value}"
        return if (message.contains("分支") || message.contains("branch", ignoreCase = true)) {
            "$message；请在仓库设置中清空分支，或填写真实分支名，例如 master"
        } else {
            message
        }
    }

    private fun parseRemoteFilePayload(bodyText: String, filePath: String): RemoteContentResponse? {
        val trimmed = bodyText.trim()
        if (trimmed == "[]") return null
        if (trimmed.startsWith("[")) {
            val cleanPath = filePath.trim().trim('/').ifBlank { "main.org" }
            throw IllegalStateException("$cleanPath 指向的是目录，不是 Org 文件")
        }

        return runCatching {
            DiaryJson.decodeFromString(RemoteContentResponse.serializer(), bodyText)
        }.getOrElse {
            throw IllegalStateException("Gitee 文件内容响应格式异常，请检查文件路径或分支")
        }
    }

    private fun parseRepoAddress(repoUrl: String): RepoAddress {
        val normalized = repoUrl.trim().removeSuffix("/")
        val match = Regex("""^(?:https?://gitee\.com/)?([^/\s]+)/([^/\s]+?)(?:\.git)?$""").matchEntire(normalized)
            ?: throw IllegalArgumentException("仓库地址格式不正确，请使用 `https://gitee.com/owner/repo`")
        return RepoAddress(
            owner = match.groupValues[1],
            repo = match.groupValues[2]
        )
    }

    private fun buildRepositoryUrl(address: RepoAddress): String {
        return URLBuilder().apply {
            protocol = URLProtocol.HTTPS
            host = "gitee.com"
            appendPathSegments("api", "v5", "repos", address.owner, address.repo)
        }.buildString()
    }

    private fun buildBranchUrl(address: RepoAddress, branch: String): String {
        return URLBuilder().apply {
            protocol = URLProtocol.HTTPS
            host = "gitee.com"
            appendPathSegments("api", "v5", "repos", address.owner, address.repo, "branches", branch)
        }.buildString()
    }

    private fun buildContentsUrl(address: RepoAddress, filePath: String): String {
        val cleanPath = filePath.trim().trim('/').ifBlank { "main.org" }
        val segments = listOf("api", "v5", "repos", address.owner, address.repo, "contents") +
            cleanPath.split('/').filter { it.isNotBlank() }

        return URLBuilder().apply {
            protocol = URLProtocol.HTTPS
            host = "gitee.com"
            appendPathSegments(segments)
        }.buildString()
    }
}

data class RemoteFile(
    val sha: String?,
    val content: String
)

data class RepoAddress(
    val owner: String,
    val repo: String
)

private val DiaryJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

internal fun io.ktor.client.HttpClientConfig<*>.configureDiaryHttpClient() {
    expectSuccess = false
    install(ContentNegotiation) {
        json(DiaryJson)
    }
}

@Serializable
private data class RemoteContentResponse(
    val content: String = "",
    val sha: String? = null
)

@Serializable
private data class CreateFileRequest(
    @SerialName("access_token") val accessToken: String,
    val content: String,
    val message: String,
    val branch: String? = null
)

@Serializable
private data class UpdateFileRequest(
    @SerialName("access_token") val accessToken: String,
    val content: String,
    val sha: String,
    val message: String,
    val branch: String? = null
)

@Serializable
private data class ApiError(
    val message: String? = null
)

@Serializable
private data class RepositoryResponse(
    @SerialName("default_branch") val defaultBranch: String = ""
)

@OptIn(ExperimentalEncodingApi::class)
private fun String.decodeBase64(): String {
    if (isBlank()) return ""
    return Base64.Default.decode(replace("\n", "")).decodeToString()
}
