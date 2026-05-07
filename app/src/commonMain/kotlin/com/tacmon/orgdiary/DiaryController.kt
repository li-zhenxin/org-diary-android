package com.tacmon.orgdiary

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDateTime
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
            val parser = OrgFileManager()
            _state.update {
                it.copy(
                    settings = settings,
                    showSettings = settingsIncomplete(settings),
                    status = initialStatus(settings, content),
                    orgContent = content,
                    entries = parser.getRecentEntries(content),
                    todos = parser.getTodoItems(content)
                )
            }
        }
    }

    fun setCurrentTab(tab: AppTab) {
        _state.update { it.copy(currentTab = tab) }
        if (tab != AppTab.EDIT && canSyncRepository(state.value)) {
            sync()
        }
    }

    fun toggleSettings() {
        _state.update { it.copy(showSettings = !it.showSettings) }
    }

    fun setEntryType(entryType: EntryType) {
        _state.update { current ->
            current.copy(
                entryType = entryType,
                todoPriority = if (entryType == EntryType.JOURNAL) TodoPriority.NORMAL else current.todoPriority,
                scheduledInput = if (entryType == EntryType.JOURNAL) "" else current.scheduledInput,
                deadlineInput = if (entryType == EntryType.JOURNAL) "" else current.deadlineInput
            )
        }
    }

    fun setTodoPriority(priority: TodoPriority) {
        _state.update { it.copy(todoPriority = priority) }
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

    fun openDatePicker(target: DatePickerTarget) {
        dismissPlatformKeyboard()
        _state.update { it.copy(activeDatePicker = target) }
    }

    fun applyDateSelection(target: DatePickerTarget, dateTime: LocalDateTime) {
        val value = dateTime.toInputDateTimeString()
        _state.update {
            when (target) {
                DatePickerTarget.SCHEDULED -> it.copy(scheduledInput = value, activeDatePicker = null)
                DatePickerTarget.DEADLINE -> it.copy(deadlineInput = value, activeDatePicker = null)
            }
        }
    }

    fun clearDateSelection(target: DatePickerTarget) {
        _state.update {
            when (target) {
                DatePickerTarget.SCHEDULED -> it.copy(scheduledInput = "", activeDatePicker = null)
                DatePickerTarget.DEADLINE -> it.copy(deadlineInput = "", activeDatePicker = null)
            }
        }
    }

    fun closeDatePicker() {
        _state.update { it.copy(activeDatePicker = null) }
    }

    fun requestDeleteDiary(entry: DiaryEntry) {
        _state.update {
            it.copy(
                pendingDelete = DeleteTarget.Diary(
                    deleteKey = entry.deleteKey,
                    date = entry.date,
                    summary = entry.content.lineSequence().firstOrNull().orEmpty().ifBlank { entry.date }
                )
            )
        }
    }

    fun requestDeleteTodo(todo: TodoItem) {
        _state.update {
            it.copy(
                pendingDelete = DeleteTarget.Todo(
                    deleteKey = todo.deleteKey,
                    summary = todo.content.lineSequence().firstOrNull().orEmpty().ifBlank { todo.content }
                )
            )
        }
    }

    fun dismissDeleteDialog() {
        _state.update { it.copy(pendingDelete = null) }
    }

    fun confirmDelete() {
        val current = state.value
        val target = current.pendingDelete ?: return

        runBusyTask("删除中...") {
            val content = when (target) {
                is DeleteTarget.Diary -> repository.deleteDiaryGroup(current.settings, target.deleteKey)
                is DeleteTarget.Todo -> repository.deleteTodoItem(current.settings, target.deleteKey)
            }
            _state.update { it.copy(pendingDelete = null) }
            updateContentState(content, "删除成功")
        }
    }

    fun updateRepoUrl(value: String) = updateSettings { copy(repoUrl = value) }

    fun updateBranch(value: String) = updateSettings { copy(branch = value) }

    fun updateFilePath(value: String) = updateSettings { copy(filePath = value) }

    fun updateToken(value: String) = updateSettings { copy(token = value) }

    fun testConnection() {
        runBusyTask("测试连接中...") {
            val message = repository.testConnection(state.value.settings)
            _state.update { it.copy(status = message) }
        }
    }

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
        val scheduledTime = runCatching {
            parseOptionalDateTime(current.scheduledInput, "计划时间")
        }.getOrElse {
            _state.update { state -> state.copy(status = it.message ?: "计划时间格式不正确") }
            return
        }
        val deadlineTime = runCatching {
            parseOptionalDateTime(current.deadlineInput, "截止时间")
        }.getOrElse {
            _state.update { state -> state.copy(status = it.message ?: "截止时间格式不正确") }
            return
        }

        runBusyTask("同步并插入中...") {
            val content = repository.addEntry(
                settings = current.settings,
                entryType = current.entryType,
                content = current.draftContent.trim(),
                todoPriority = current.todoPriority,
                scheduledDate = scheduledTime,
                deadlineDate = deadlineTime
            )
            _state.update {
                it.copy(
                    draftContent = "",
                    todoPriority = TodoPriority.NORMAL,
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
        val entries = parser.getRecentEntries(content)
        val todos = parser.getTodoItems(content)
        val countedStatus = if (content.isNotBlank() && entries.isEmpty() && todos.isEmpty()) {
            "$status：已读取文件，但没有解析出条目"
        } else {
            "$status：日记 ${entries.size} 天，待办 ${todos.size} 项"
        }
        _state.update {
            it.copy(
                orgContent = content,
                entries = entries,
                todos = todos,
                status = countedStatus
            )
        }
    }

    private fun parseOptionalDateTime(raw: String, label: String): LocalDateTime? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        return parseInputDateTime(trimmed)
            ?: throw IllegalArgumentException("${label}格式不正确，请重新选择月、日和小时")
    }

    private fun initialStatus(settings: RepoSettings, content: String): String {
        return when {
            settings.repoUrl.isBlank() -> "请先填写 Gitee 仓库地址"
            settings.token.isBlank() -> "请先填写 Gitee 令牌"
            settings.filePath.isBlank() -> "请先填写 Org 文件路径"
            content.isBlank() -> "本地缓存为空，请先同步仓库"
            else -> "就绪"
        }
    }

    private fun settingsIncomplete(settings: RepoSettings): Boolean {
        return settings.repoUrl.isBlank() || settings.token.isBlank() || settings.filePath.isBlank()
    }

    private fun canSyncRepository(state: AppState): Boolean {
        return !state.isBusy &&
            state.settings.repoUrl.isNotBlank() &&
            state.settings.filePath.isNotBlank() &&
            state.settings.token.isNotBlank()
    }
}

private fun LocalDateTime.toInputDateTimeString(): String {
    return "${year}-${monthNumber.toString().padStart(2, '0')}-${dayOfMonth.toString().padStart(2, '0')} ${hour.toString().padStart(2, '0')}:00"
}
