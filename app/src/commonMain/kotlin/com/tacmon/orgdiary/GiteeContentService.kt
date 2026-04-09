package com.tacmon.orgdiary

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLBuilder
import io.ktor.http.URLProtocol
import io.ktor.http.appendPathSegments
import io.ktor.http.content.MultiPartFormDataContent
import io.ktor.http.contentType
import io.ktor.http.formData
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

class GiteeContentService(private val client: HttpClient) {
    suspend fun downloadFile(settings: RepoSettings): RemoteFile? {
        val address = parseRepoAddress(settings.repoUrl)
        val response = client.get(buildContentsUrl(address, settings.filePath)) {
            url {
                parameters.append("access_token", settings.token)
                settings.branch.takeIf { it.isNotBlank() }?.let { parameters.append("ref", it) }
            }
        }

        if (response.status == HttpStatusCode.NotFound) return null
        if (response.status.value !in 200..299) {
            throw IllegalStateException(readErrorMessage(response))
        }

        val payload = response.body<RemoteContentResponse>()
        return RemoteFile(
            sha = payload.sha,
            content = payload.content.decodeBase64()
        )
    }

    suspend fun upsertFile(settings: RepoSettings, content: String, currentSha: String?, message: String) {
        val address = parseRepoAddress(settings.repoUrl)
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
                        branch = settings.branch.takeIf { it.isNotBlank() }
                    )
                )
            }
        } else {
            client.put(url) {
                setBody(
                    MultiPartFormDataContent(
                        formData {
                            append("access_token", settings.token)
                            append("content", encodedContent)
                            append("sha", currentSha)
                            append("message", message)
                            settings.branch.takeIf { it.isNotBlank() }?.let { append("branch", it) }
                        }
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

    private suspend fun readErrorMessage(response: io.ktor.client.statement.HttpResponse): String {
        val bodyText = response.bodyAsText()
        val parsedMessage = runCatching {
            Json { ignoreUnknownKeys = true }
                .decodeFromString(ApiError.serializer(), bodyText)
                .message
        }.getOrNull()
        return parsedMessage?.takeIf { it.isNotBlank() }
            ?: "Gitee 请求失败: ${response.status.value}"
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

internal fun Json.Companion.diaryJson(): Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

internal fun io.ktor.client.HttpClientConfig<*>.configureDiaryHttpClient() {
    expectSuccess = false
    install(ContentNegotiation) {
        json(Json.diaryJson())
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
private data class ApiError(
    val message: String? = null
)

@OptIn(ExperimentalEncodingApi::class)
private fun String.decodeBase64(): String {
    if (isBlank()) return ""
    return Base64.Default.decode(replace("\n", "")).decodeToString()
}
