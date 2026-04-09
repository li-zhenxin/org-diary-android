package com.tacmon.orgdiary

import kotlinx.datetime.LocalDate

class DiaryRepository(
    private val localStore: LocalDiaryStore,
    private val remoteService: GiteeContentService,
    private val orgFileManager: OrgFileManager = OrgFileManager()
) {
    fun loadSettings(): RepoSettings = localStore.readSettings()

    fun saveSettings(settings: RepoSettings) {
        localStore.saveSettings(settings)
    }

    fun loadLocalContent(): String = localStore.readDiaryContent()

    fun loadRecentEntries(): List<DiaryEntry> = orgFileManager.getRecentEntries(loadLocalContent())

    fun loadTodoItems(): List<TodoItem> = orgFileManager.getTodoItems(loadLocalContent())

    suspend fun sync(settings: RepoSettings): String {
        validateSettings(settings)
        val remoteFile = remoteService.downloadFile(settings)
        val content = remoteFile?.content.orEmpty()
        localStore.saveDiaryContent(content)
        return content
    }

    suspend fun addEntry(
        settings: RepoSettings,
        entryType: EntryType,
        content: String,
        scheduledDate: LocalDate?,
        deadlineDate: LocalDate?
    ): String {
        validateSettings(settings)
        val remoteFile = remoteService.downloadFile(settings)
        val baseContent = remoteFile?.content ?: localStore.readDiaryContent()

        val updatedContent = when (entryType) {
            EntryType.JOURNAL -> orgFileManager.addEntry(baseContent, content)
            EntryType.TODO -> orgFileManager.addTodoEntry(baseContent, content, scheduledDate, deadlineDate)
        }

        remoteService.upsertFile(
            settings = settings,
            content = updatedContent,
            currentSha = remoteFile?.sha,
            message = if (entryType == EntryType.TODO) "添加 TODO 条目" else "添加日记条目"
        )
        localStore.saveDiaryContent(updatedContent)
        return updatedContent
    }

    fun close() {
        remoteService.close()
    }

    private fun validateSettings(settings: RepoSettings) {
        require(settings.repoUrl.isNotBlank()) { "请先填写仓库地址" }
        require(settings.token.isNotBlank()) { "请先填写 Gitee 令牌" }
        require(settings.filePath.isNotBlank()) { "请先填写 Org 文件路径" }
    }
}

fun createDiaryController(rootDirectory: String, remoteService: GiteeContentService): DiaryController {
    val repository = DiaryRepository(
        localStore = LocalDiaryStore(rootDirectory),
        remoteService = remoteService
    )
    return DiaryController(repository)
}
