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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
            when (state.currentTab) {
                AppTab.EDIT -> EditScreen(state, padding, controller)
                AppTab.DIARY -> DiaryScreen(state, padding, controller)
                AppTab.AGENDA -> AgendaScreen(state, padding, controller)
            }
        }
    }
}

@Composable
private fun EditScreen(state: AppState, padding: PaddingValues, controller: DiaryController) {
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

        if (state.showSettings) {
            SettingsCard(state, controller)
        }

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

        OutlinedTextField(
            value = state.draftContent,
            onValueChange = controller::updateDraftContent,
            label = { Text(if (state.entryType == EntryType.TODO) "任务内容" else "条目内容") },
            modifier = Modifier.fillMaxWidth().height(180.dp),
            minLines = 6
        )

        if (state.entryType == EntryType.TODO) {
            OutlinedTextField(
                value = state.scheduledInput,
                onValueChange = controller::updateScheduledInput,
                label = { Text("计划时间（yyyy-MM-dd，可选）") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )

            OutlinedTextField(
                value = state.deadlineInput,
                onValueChange = controller::updateDeadlineInput,
                label = { Text("截止时间（yyyy-MM-dd，可选）") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = controller::sync,
                modifier = Modifier.weight(1f),
                enabled = !state.isBusy && state.settings.token.isNotBlank()
            ) {
                Text("同步仓库")
            }

            Button(
                onClick = controller::insertEntry,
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
private fun SettingsCard(state: AppState, controller: DiaryController) {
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

            OutlinedTextField(
                value = state.settings.repoUrl,
                onValueChange = controller::updateRepoUrl,
                label = { Text("Gitee 仓库地址") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            OutlinedTextField(
                value = state.settings.branch,
                onValueChange = controller::updateBranch,
                label = { Text("分支（留空使用默认分支）") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            OutlinedTextField(
                value = state.settings.filePath,
                onValueChange = controller::updateFilePath,
                label = { Text("Org 文件路径") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            OutlinedTextField(
                value = state.settings.token,
                onValueChange = controller::updateToken,
                label = { Text("Gitee 私人令牌") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                visualTransformation = PasswordVisualTransformation()
            )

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
            subtitle = "本地缓存中的最近条目，共 ${state.entries.size} 项",
            onRefresh = controller::refreshLocalCache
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
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                entry.time,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (entry.isTodo) {
                                Text(
                                    "TODO",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.Bold
                                )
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
            subtitle = "按紧急程度排序，共 ${state.todos.size} 项",
            onRefresh = controller::refreshLocalCache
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
                val backgroundColor = if (todo.deadline != null) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.secondaryContainer
                }
                val urgencyColor = when {
                    todo.deadline != null && todo.sortKey <= 0 -> MaterialTheme.colorScheme.error
                    todo.deadline != null && todo.sortKey <= 3 -> Color(0xFFB26A00)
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
                        Text(
                            "归档日期: ${todo.date}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScreenHeader(title: String, subtitle: String, onRefresh: () -> Unit) {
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
        TextButton(onClick = onRefresh) {
            Text("刷新")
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
