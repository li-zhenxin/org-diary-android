package com.tacmon.orgdiary

import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath

class LocalDiaryStore(
    rootDirectory: String,
    private val fileSystem: FileSystem = FileSystem.SYSTEM,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }
) {
    private val baseDirectory: Path = (rootDirectory.toPath() / "org-diary")
    private val settingsPath: Path = baseDirectory / "settings.json"
    private val cachePath: Path = baseDirectory / "diary-cache.org"

    fun readSettings(): RepoSettings {
        ensureBaseDirectory()
        if (!fileSystem.exists(settingsPath)) return RepoSettings()

        return runCatching {
            fileSystem.read(settingsPath) {
                migrateSettings(json.decodeFromString<RepoSettings>(readUtf8()))
            }
        }.getOrDefault(RepoSettings())
    }

    fun saveSettings(settings: RepoSettings) {
        ensureBaseDirectory()
        fileSystem.write(settingsPath) {
            writeUtf8(json.encodeToString(settings))
        }
    }

    fun readDiaryContent(): String {
        ensureBaseDirectory()
        if (!fileSystem.exists(cachePath)) return ""
        return fileSystem.read(cachePath) { readUtf8() }
    }

    fun saveDiaryContent(content: String) {
        ensureBaseDirectory()
        fileSystem.write(cachePath) {
            writeUtf8(content)
        }
    }

    private fun ensureBaseDirectory() {
        fileSystem.createDirectories(baseDirectory)
    }

    private fun migrateSettings(settings: RepoSettings): RepoSettings {
        return if (settings.repoUrl.trim().trimEnd('/') == LegacyDefaultRepoUrl) {
            settings.copy(repoUrl = "")
        } else {
            settings
        }
    }

    private companion object {
        const val LegacyDefaultRepoUrl = "https://gitee.com/tacmon/my-diary"
    }
}
