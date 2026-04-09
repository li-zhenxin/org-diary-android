package com.tacmon.orgdiary

import kotlinx.serialization.Serializable

@Serializable
data class RepoSettings(
    val repoUrl: String = "https://gitee.com/tacmon/my-diary",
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

data class DiaryEntry(
    val date: String,
    val time: String,
    val content: String,
    val isTodo: Boolean = false
)

data class TodoItem(
    val date: String,
    val time: String,
    val content: String,
    val status: String,
    val scheduled: String?,
    val deadline: String?,
    val sortKey: Long,
    val urgencyText: String
)

data class AppState(
    val settings: RepoSettings = RepoSettings(),
    val showSettings: Boolean = false,
    val currentTab: AppTab = AppTab.EDIT,
    val entryType: EntryType = EntryType.JOURNAL,
    val draftContent: String = "",
    val scheduledInput: String = "",
    val deadlineInput: String = "",
    val entries: List<DiaryEntry> = emptyList(),
    val todos: List<TodoItem> = emptyList(),
    val status: String = "准备中...",
    val isBusy: Boolean = false
)
