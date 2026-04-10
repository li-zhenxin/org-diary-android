package com.tacmon.orgdiary

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class DiaryController(
    private val repository: DiaryRepository,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
) {
    private val _state = MutableStateFlow(AppState())
    val state: StateFlow<AppState> = _state.asStateFlow()

    init {
        scope.launch {
            val settings = withContext(Dispatchers.Default) { repository.loadSettings() }
            val content = withContext(Dispatchers.Default) { repository.loadLocalContent() }
            _state.update {
                it.copy(
                    settings = settings,
                    status = initialStatus(settings, content),
                    entries = OrgFileManager().getRecentEntries(content),
                    todos = OrgFileManager().getTodoItems(content)
                )
            }
        }
    }

    fun setCurrentTab(tab: AppTab) {
        _state.update { it.copy(currentTab = tab) }
    }

    fun toggleSettings() {
        _state.update { it.copy(showSettings = !it.showSettings) }
    }

    fun setEntryType(entryType: EntryType) {
        _state.update { current ->
            current.copy(
                entryType = entryType,
                scheduledInput = if (entryType == EntryType.JOURNAL) "" else current.scheduledInput,
                deadlineInput = if (entryType == EntryType.JOURNAL) "" else current.deadlineInput
            )
        }
    }

    fun updateDraftContent(value: String) {
        _state.update { it.copy(draftContent = value) }
    }

    fun updateScheduledInput(value: String) {
        _state.update { it.copy(scheduledInput = value) }
    }

    fun updateDeadlineInput(value: String) {
        _state.update { it.copy(deadlineInput = value) }
    }

    fun updateRepoUrl(value: String) = updateSettings { copy(repoUrl = value) }

    fun updateBranch(value: String) = updateSettings { copy(branch = value) }

    fun updateFilePath(value: String) = updateSettings { copy(filePath = value) }

    fun updateToken(value: String) = updateSettings { copy(token = value) }

    fun sync() {
        runBusyTask("同步中...") {
            val content = repository.sync(state.value.settings)
            updateContentState(content, "同步成功")
        }
    }

    fun refreshLocalCache() {
        runBusyTask("读取本地缓存...") {
            val content = repository.loadLocalContent()
            updateContentState(content, "本地缓存已刷新")
        }
    }

    fun insertEntry() {
        val current = state.value
        val scheduledDate = runCatching {
            parseOptionalDate(current.scheduledInput, "计划时间")
        }.getOrElse {
            _state.update { state -> state.copy(status = it.message ?: "计划时间格式不正确") }
            return
        }
        val deadlineDate = runCatching {
            parseOptionalDate(current.deadlineInput, "截止时间")
        }.getOrElse {
            _state.update { state -> state.copy(status = it.message ?: "截止时间格式不正确") }
            return
        }

        runBusyTask("同步并插入中...") {
            val content = repository.addEntry(
                settings = current.settings,
                entryType = current.entryType,
                content = current.draftContent.trim(),
                scheduledDate = scheduledDate,
                deadlineDate = deadlineDate
            )
            _state.update {
                it.copy(
                    draftContent = "",
                    scheduledInput = "",
                    deadlineInput = "",
                    status = "插入成功"
                )
            }
            updateContentState(content, "插入成功")
        }
    }

    fun close() {
        repository.close()
        scope.cancel()
    }

    private fun updateSettings(transform: RepoSettings.() -> RepoSettings) {
        val updatedSettings = state.value.settings.transform()
        _state.update { it.copy(settings = updatedSettings) }
        scope.launch {
            withContext(Dispatchers.Default) {
                repository.saveSettings(updatedSettings)
            }
        }
    }

    private fun runBusyTask(busyMessage: String, block: suspend () -> Unit) {
        if (state.value.isBusy) return
        _state.update { it.copy(isBusy = true, status = busyMessage) }

        scope.launch {
            runCatching {
                block()
            }.onFailure { error ->
                _state.update {
                    it.copy(status = error.message ?: "操作失败")
                }
            }
            _state.update { it.copy(isBusy = false) }
        }
    }

    private fun updateContentState(content: String, status: String) {
        val parser = OrgFileManager()
        _state.update {
            it.copy(
                entries = parser.getRecentEntries(content),
                todos = parser.getTodoItems(content),
                status = status
            )
        }
    }

    private fun parseOptionalDate(raw: String, label: String): LocalDate? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        return parseInputDate(trimmed)
            ?: throw IllegalArgumentException("${label}格式不正确，请使用 yyyy-MM-dd")
    }

    private fun initialStatus(settings: RepoSettings, content: String): String {
        return when {
            settings.token.isBlank() -> "请先填写 Gitee 令牌"
            content.isBlank() -> "本地缓存为空，请先同步仓库"
            else -> "就绪"
        }
    }
}
