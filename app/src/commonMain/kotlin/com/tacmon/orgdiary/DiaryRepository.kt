package com.tacmon.orgdiary

import kotlinx.datetime.LocalDateTime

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

    suspend fun testConnection(settings: RepoSettings): String {
        validateSettings(settings)
        val remoteFile = remoteService.testConnection(settings)
        val filePath = settings.filePath.trim().trim('/').ifBlank { "main.org" }

        if (remoteFile == null) {
            return "仓库连接成功，但未找到 $filePath；请检查文件路径，或插入第一条记录创建该文件"
        }

        val byteCount = remoteFile.content.encodeToByteArray().size
        val lineCount = if (remoteFile.content.isBlank()) 0 else remoteFile.content.lineSequence().count()
        return "连接成功：已读取 $filePath，$lineCount 行，$byteCount 字节"
    }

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
        todoPriority: TodoPriority,
        scheduledDate: LocalDateTime?,
        deadlineDate: LocalDateTime?
    ): String {
        validateSettings(settings)
        val remoteFile = remoteService.downloadFile(settings)
        val baseContent = remoteFile?.content ?: localStore.readDiaryContent()

        val updatedContent = when (entryType) {
            EntryType.JOURNAL -> orgFileManager.addEntry(baseContent, content)
            EntryType.TODO -> orgFileManager.addTodoEntry(
                orgContent = baseContent,
                content = content,
                priority = todoPriority,
                scheduledDate = scheduledDate,
                deadlineDate = deadlineDate
            )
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

    suspend fun deleteDiaryGroup(settings: RepoSettings, deleteKey: String): String {
        return deleteEntry(
            settings = settings,
            notFoundMessage = "未找到要删除的日记，请先同步后重试",
            commitMessage = "删除日记条目"
        ) { content ->
            orgFileManager.deleteDiaryGroup(content, deleteKey)
        }
    }

    suspend fun deleteTodoItem(settings: RepoSettings, deleteKey: String): String {
        return deleteEntry(
            settings = settings,
            notFoundMessage = "未找到要删除的 TODO，请先同步后重试",
            commitMessage = "删除 TODO 条目"
        ) { content ->
            orgFileManager.deleteTodoItem(content, deleteKey)
        }
    }

    fun close() {
        remoteService.close()
    }

    private suspend fun deleteEntry(
        settings: RepoSettings,
        notFoundMessage: String,
        commitMessage: String,
        transform: (String) -> String
    ): String {
        validateSettings(settings)
        val remoteFile = remoteService.downloadFile(settings)
        val baseContent = remoteFile?.content ?: localStore.readDiaryContent()
        val updatedContent = transform(baseContent)

        require(updatedContent != baseContent) { notFoundMessage }

        remoteService.upsertFile(
            settings = settings,
            content = updatedContent,
            currentSha = remoteFile?.sha,
            message = commitMessage
        )
        localStore.saveDiaryContent(updatedContent)
        return updatedContent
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
