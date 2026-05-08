package com.tacmon.orgdiary

import kotlinx.serialization.Serializable

@Serializable
data class RepoSettings(
    val repoUrl: String = "",
    val branch: String = "",
    val filePath: String = "main.org",
    val token: String = ""
)

enum class EntryType(val label: String) {
    JOURNAL("日记"),
    TODO("TODO")
}

enum class AppTab(val label: String) {
    EDIT("添加"),
    DIARY("日记"),
    AGENDA("待办")
}

enum class DatePickerTarget(val title: String) {
    SCHEDULED("计划时间"),
    DEADLINE("截止时间")
}

enum class TodoPriority(val label: String, val cookie: String) {
    URGENT("紧急", "[#A]"),
    NORMAL("一般", "[#B]");

    companion object {
        fun fromCookie(cookie: String?): TodoPriority {
            return entries.firstOrNull { it.cookie.equals(cookie, ignoreCase = true) } ?: NORMAL
        }
    }
}

data class DiaryEntry(
    val deleteKey: String,
    val date: String,
    val time: String,
    val content: String,
    val isTodo: Boolean = false
)

data class TodoItem(
    val deleteKey: String,
    val date: String,
    val time: String,
    val content: String,
    val status: String,
    val priority: TodoPriority,
    val scheduled: String?,
    val deadline: String?,
    val sortKey: Long,
    val urgencyText: String
)

sealed class DeleteTarget {
    data class Diary(
        val deleteKey: String,
        val date: String,
        val summary: String
    ) : DeleteTarget()

    data class Todo(
        val deleteKey: String,
        val summary: String
    ) : DeleteTarget()
}

data class AppState(
    val settings: RepoSettings = RepoSettings(),
    val showSettings: Boolean = false,
    val currentTab: AppTab = AppTab.EDIT,
    val entryType: EntryType = EntryType.JOURNAL,
    val todoPriority: TodoPriority = TodoPriority.NORMAL,
    val draftContent: String = "",
    val scheduledInput: String = "",
    val deadlineInput: String = "",
    val activeDatePicker: DatePickerTarget? = null,
    val pendingDelete: DeleteTarget? = null,
    val orgContent: String = "",
    val entries: List<DiaryEntry> = emptyList(),
    val todos: List<TodoItem> = emptyList(),
    val status: String = "准备中...",
    val isBusy: Boolean = false
)
