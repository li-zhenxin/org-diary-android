package com.tacmon.orgdiary

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.datetime.LocalDateTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrgDiaryApp(controller: DiaryController) {
    val state by controller.state.collectAsState()

    DisposableEffect(controller) {
        onDispose { controller.close() }
    }

    MaterialTheme {
        Scaffold(
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            topBar = {
                TopAppBar(
                    title = { Text("Org 日记") },
                    actions = {
                        TextButton(onClick = controller::toggleSettings) {
                            Text(if (state.showSettings) "收起设置" else "设置")
                        }
                    }
                )
            },
            bottomBar = {
                NavigationBar {
                    AppTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = state.currentTab == tab,
                            onClick = { controller.setCurrentTab(tab) },
                            icon = { Text(tab.label.take(1)) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        ) { padding ->
            if (state.showSettings) {
                SettingsScreen(state, padding, controller)
            } else {
                when (state.currentTab) {
                    AppTab.EDIT -> EditScreen(state, padding, controller)
                    AppTab.DIARY -> DiaryScreen(state, padding, controller)
                    AppTab.AGENDA -> AgendaScreen(state, padding, controller)
                }
            }
        }

        state.activeDatePicker?.let { target ->
            OrgDatePickerDialog(
                target = target,
                currentValue = when (target) {
                    DatePickerTarget.SCHEDULED -> state.scheduledInput
                    DatePickerTarget.DEADLINE -> state.deadlineInput
                },
                onConfirm = { controller.applyDateSelection(target, it) },
                onClear = { controller.clearDateSelection(target) },
                onDismiss = controller::closeDatePicker
            )
        }

        state.pendingDelete?.let { target ->
            DeleteConfirmDialog(
                target = target,
                isBusy = state.isBusy,
                onConfirm = controller::confirmDelete,
                onDismiss = controller::dismissDeleteDialog
            )
        }
    }
}

@Composable
private fun EditScreen(
    state: AppState,
    padding: PaddingValues,
    controller: DiaryController
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(4.dp))
        StatusCard(state.status, state.isBusy)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EntryType.values().forEach { type ->
                Button(
                    onClick = { controller.setEntryType(type) },
                    modifier = Modifier.weight(1f),
                    colors = if (state.entryType == type) {
                        ButtonDefaults.buttonColors()
                    } else {
                        ButtonDefaults.outlinedButtonColors()
                    }
                ) {
                    Text(type.label)
                }
            }
        }

        PlatformTextInput(
            value = state.draftContent,
            onValueChange = controller::updateDraftContent,
            label = if (state.entryType == EntryType.TODO) "任务内容" else "条目内容",
            modifier = Modifier.fillMaxWidth().height(180.dp),
            singleLine = false,
            inputType = PlatformInputType.Text
        )

        if (state.entryType == EntryType.TODO) {
            TodoPrioritySelector(
                selected = state.todoPriority,
                onSelected = controller::setTodoPriority
            )

            DateSelectRow(
                title = "计划时间",
                value = state.scheduledInput,
                placeholder = "选择计划时间（可选）",
                onSelect = { controller.openDatePicker(DatePickerTarget.SCHEDULED) },
                onClear = { controller.clearDateSelection(DatePickerTarget.SCHEDULED) }
            )

            DateSelectRow(
                title = "截止时间",
                value = state.deadlineInput,
                placeholder = "选择截止时间（可选）",
                onSelect = { controller.openDatePicker(DatePickerTarget.DEADLINE) },
                onClear = { controller.clearDateSelection(DatePickerTarget.DEADLINE) }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    dismissPlatformKeyboard()
                    controller.sync()
                },
                modifier = Modifier.weight(1f),
                enabled = !state.isBusy && state.settings.token.isNotBlank()
            ) {
                Text("同步仓库")
            }

            Button(
                onClick = {
                    dismissPlatformKeyboard()
                    controller.insertEntry()
                },
                modifier = Modifier.weight(1f),
                enabled = !state.isBusy && state.draftContent.isNotBlank() && state.settings.token.isNotBlank()
            ) {
                Text("插入条目")
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun DeleteConfirmDialog(
    target: DeleteTarget,
    isBusy: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val title = when (target) {
        is DeleteTarget.Diary -> "删除日记"
        is DeleteTarget.Todo -> "删除 TODO"
    }
    val message = when (target) {
        is DeleteTarget.Diary -> "将删除 ${target.date} 的日记内容，并同步写回仓库。\n\n${target.summary}"
        is DeleteTarget.Todo -> "将删除这个 TODO，并同步写回仓库。\n\n${target.summary}"
    }

    AlertDialog(
        onDismissRequest = {
            if (!isBusy) onDismiss()
        },
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text("确认删除")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isBusy
            ) {
                Text("取消")
            }
        }
    )
}

@Composable
private fun TodoPrioritySelector(
    selected: TodoPriority,
    onSelected: (TodoPriority) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "紧急程度",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TodoPriority.entries.forEach { priority ->
                Button(
                    onClick = {
                        dismissPlatformKeyboard()
                        onSelected(priority)
                    },
                    modifier = Modifier.weight(1f),
                    colors = if (selected == priority) {
                        ButtonDefaults.buttonColors()
                    } else {
                        ButtonDefaults.outlinedButtonColors()
                    }
                ) {
                    Text(priority.label)
                }
            }
        }
    }
}

@Composable
private fun DateSelectRow(
    title: String,
    value: String,
    placeholder: String,
    onSelect: () -> Unit,
    onClear: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = {
                    dismissPlatformKeyboard()
                    onSelect()
                },
                modifier = Modifier.weight(1f)
            ) {
                Text(value.ifBlank { placeholder })
            }
            TextButton(
                onClick = {
                    dismissPlatformKeyboard()
                    onClear()
                },
                enabled = value.isNotBlank()
            ) {
                Text("清除")
            }
        }
    }
}

@Composable
private fun OrgDatePickerDialog(
    target: DatePickerTarget,
    currentValue: String,
    onConfirm: (LocalDateTime) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val currentYear = today().year
    val initial = parseInputDateTime(currentValue) ?: nowDateTime()
    var month by remember(target, currentValue) { mutableStateOf(initial.monthNumber) }
    var day by remember(target, currentValue) { mutableStateOf(initial.dayOfMonth) }
    var hour by remember(target, currentValue) { mutableStateOf(initial.hour.coerceIn(0, 23)) }

    fun normalizeDay() {
        day = day.coerceIn(1, daysInMonth(currentYear, month))
    }

    val selectedDay = day.coerceIn(1, daysInMonth(currentYear, month))
    val selectedDateTime = runCatching {
        LocalDateTime(currentYear, month, selectedDay, hour, 0)
    }.getOrDefault(nowDateTime())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择${target.title}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "年份：$currentYear",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp
                )
                DateStepper(
                    label = "月",
                    value = month.toString().padStart(2, '0'),
                    onDecrease = {
                        month = if (month == 1) 12 else month - 1
                        normalizeDay()
                    },
                    onIncrease = {
                        month = if (month == 12) 1 else month + 1
                        normalizeDay()
                    }
                )
                DateStepper(
                    label = "日",
                    value = day.toString().padStart(2, '0'),
                    onDecrease = {
                        day = if (day == 1) daysInMonth(currentYear, month) else day - 1
                    },
                    onIncrease = {
                        day = if (day == daysInMonth(currentYear, month)) 1 else day + 1
                    }
                )
                DateStepper(
                    label = "时",
                    value = hour.toString().padStart(2, '0'),
                    onDecrease = {
                        hour = if (hour == 0) 23 else hour - 1
                    },
                    onIncrease = {
                        hour = if (hour == 23) 0 else hour + 1
                    }
                )
                Text(
                    text = "当前选择：${selectedDateTime.toDisplayDateTime()}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(selectedDateTime) }) {
                Text("确定")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onClear) {
                    Text("清除")
                }
                TextButton(onClick = onDismiss) {
                    Text("取消")
                }
            }
        }
    )
}

@Composable
private fun DateStepper(
    label: String,
    value: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
        OutlinedButton(onClick = onDecrease) {
            Text("-")
        }
        Text(value, modifier = Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        OutlinedButton(onClick = onIncrease) {
            Text("+")
        }
    }
}

@Composable
private fun SettingsScreen(
    state: AppState,
    padding: PaddingValues,
    controller: DiaryController
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(4.dp))
        StatusCard(state.status, state.isBusy)
        SettingsCard(state, controller)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SettingsCard(
    state: AppState,
    controller: DiaryController
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("仓库设置", fontWeight = FontWeight.Bold)

            PlatformTextInput(
                value = state.settings.repoUrl,
                onValueChange = controller::updateRepoUrl,
                label = "Gitee 仓库地址",
                placeholder = "https://gitee.com/用户名/仓库名",
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                inputType = PlatformInputType.Uri
            )

            PlatformTextInput(
                value = state.settings.branch,
                onValueChange = controller::updateBranch,
                label = "分支（留空使用默认分支）",
                placeholder = "main 或 master",
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                inputType = PlatformInputType.Text
            )

            PlatformTextInput(
                value = state.settings.filePath,
                onValueChange = controller::updateFilePath,
                label = "Org 文件路径",
                placeholder = "main.org",
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                inputType = PlatformInputType.Uri
            )

            PlatformTextInput(
                value = state.settings.token,
                onValueChange = controller::updateToken,
                label = "Gitee 私人令牌",
                placeholder = "在 Gitee 生成的私人令牌",
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                inputType = PlatformInputType.Password
            )

            Button(
                onClick = {
                    dismissPlatformKeyboard()
                    controller.testConnection()
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isBusy &&
                    state.settings.repoUrl.isNotBlank() &&
                    state.settings.filePath.isNotBlank() &&
                    state.settings.token.isNotBlank()
            ) {
                Text("测试连接")
            }

            Text(
                text = "同步策略已改为 Gitee Contents API，Android 与 iOS 共用同一套远程读写逻辑。",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DiaryScreen(state: AppState, padding: PaddingValues, controller: DiaryController) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
    ) {
        ScreenHeader(
            title = "全部日记",
            subtitle = "仓库同步后的日记，共 ${state.entries.size} 天",
            actionLabel = "同步",
            actionEnabled = canSync(state),
            onAction = controller::sync
        )

        if (state.entries.isEmpty()) {
            EmptyState("暂无日记内容，请先同步仓库或添加条目。")
            return
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(state.entries) { entry ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                entry.time,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            TextButton(
                                onClick = { controller.requestDeleteDiary(entry) },
                                enabled = canSync(state)
                            ) {
                                Text("删除", color = MaterialTheme.colorScheme.error)
                            }
                        }
                        Text(entry.content, fontSize = 15.sp)
                        Text(
                            entry.date,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AgendaScreen(state: AppState, padding: PaddingValues, controller: DiaryController) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
    ) {
        ScreenHeader(
            title = "Agenda",
            subtitle = "共 ${state.todos.size} 项",
            actionLabel = "同步",
            actionEnabled = canSync(state),
            onAction = controller::sync
        )

        if (state.todos.isEmpty()) {
            EmptyState("暂未发现 TODO / IN-PROGRESS 条目。")
            return
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(state.todos) { todo ->
                val isPriorityUrgent = todo.priority == TodoPriority.URGENT
                val backgroundColor = if (isPriorityUrgent || todo.deadline != null || todo.sortKey <= 0) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.secondaryContainer
                }
                val urgencyColor = when {
                    isPriorityUrgent || todo.sortKey <= 0 -> MaterialTheme.colorScheme.error
                    todo.sortKey <= 3_000 -> Color(0xFFB26A00)
                    else -> MaterialTheme.colorScheme.primary
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = backgroundColor)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (todo.status == "IN-PROGRESS") {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.tertiary
                                    }
                                ) {
                                    Text(
                                        todo.status,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (isPriorityUrgent) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    }
                                ) {
                                    Text(
                                        todo.priority.label,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        color = if (isPriorityUrgent) {
                                            MaterialTheme.colorScheme.onError
                                        } else {
                                            MaterialTheme.colorScheme.onPrimary
                                        },
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Text(
                                todo.urgencyText,
                                color = urgencyColor,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }

                        Text(todo.content, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            "创建于 ${todo.time}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        todo.scheduled?.let {
                            Text("计划: $it", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                        }
                        todo.deadline?.let {
                            Text("截止: $it", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "归档日期: ${todo.date}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            TextButton(
                                onClick = { controller.requestDeleteTodo(todo) },
                                enabled = canSync(state)
                            ) {
                                Text("删除", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun canSync(state: AppState): Boolean {
    return !state.isBusy &&
        state.settings.repoUrl.isNotBlank() &&
        state.settings.filePath.isNotBlank() &&
        state.settings.token.isNotBlank()
}

private fun daysInMonth(year: Int, month: Int): Int {
    return when (month) {
        1, 3, 5, 7, 8, 10, 12 -> 31
        4, 6, 9, 11 -> 30
        2 -> if (isLeapYear(year)) 29 else 28
        else -> 30
    }
}

private fun isLeapYear(year: Int): Boolean {
    return year % 400 == 0 || (year % 4 == 0 && year % 100 != 0)
}

private fun LocalDateTime.toDisplayDateTime(): String {
    return "${year}-${monthNumber.toString().padStart(2, '0')}-${dayOfMonth.toString().padStart(2, '0')} ${hour.toString().padStart(2, '0')}:00"
}

@Composable
private fun ScreenHeader(
    title: String,
    subtitle: String,
    actionLabel: String,
    actionEnabled: Boolean,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(
                subtitle,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TextButton(
            onClick = {
                dismissPlatformKeyboard()
                onAction()
            },
            enabled = actionEnabled
        ) {
            Text(actionLabel)
        }
    }
}

@Composable
private fun StatusCard(status: String, isBusy: Boolean) {
    val backgroundColor = if (isBusy) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(backgroundColor, RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text(status)
    }
}

@Composable
private fun EmptyState(message: String) {
    Box(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
