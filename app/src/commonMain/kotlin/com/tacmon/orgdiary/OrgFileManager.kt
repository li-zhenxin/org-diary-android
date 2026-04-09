package com.tacmon.orgdiary

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

class OrgFileManager {
    fun addEntry(
        orgContent: String,
        content: String,
        timestamp: LocalDateTime = nowDateTime()
    ): String {
        val lines = normalizeContent(orgContent)
        val insertIndex = ensureDateSection(lines, timestamp.date.toOrgDateString())
        val bodyLines = splitBodyLines(content)

        lines.add(insertIndex, "**** <${timestamp.toOrgTimestampString()}>")
        bodyLines.forEachIndexed { index, line ->
            lines.add(insertIndex + 1 + index, line)
        }
        lines.add(insertIndex + 1 + bodyLines.size, "")
        return lines.joinToString("\n")
    }

    fun addTodoEntry(
        orgContent: String,
        content: String,
        scheduledDate: LocalDate?,
        deadlineDate: LocalDate?,
        timestamp: LocalDateTime = nowDateTime()
    ): String {
        val lines = normalizeContent(orgContent)
        val insertIndex = ensureDateSection(lines, timestamp.date.toOrgDateString())
        val bodyLines = splitBodyLines(content)
        val title = bodyLines.firstOrNull()?.trim().orEmpty()
        val detailLines = bodyLines.drop(1)

        lines.add(insertIndex, "**** <${timestamp.toOrgTimestampString()}>")
        lines.add(insertIndex + 1, "***** TODO $title")

        var offset = 2
        val planningParts = buildList {
            scheduledDate?.let { add("SCHEDULED: <${it.toOrgDateString()}>") }
            deadlineDate?.let { add("DEADLINE: <${it.toOrgDateString()}>") }
        }

        if (planningParts.isNotEmpty()) {
            lines.add(insertIndex + offset, planningParts.joinToString(" "))
            offset++
        }

        detailLines.forEach { line ->
            lines.add(insertIndex + offset, line)
            offset++
        }

        lines.add(insertIndex + offset, "")
        return lines.joinToString("\n")
    }

    fun getRecentEntries(orgContent: String, limit: Int = Int.MAX_VALUE): List<DiaryEntry> {
        return parseEntries(orgContent)
            .map {
                DiaryEntry(
                    date = it.date,
                    time = it.time,
                    content = it.content,
                    isTodo = it.status == "TODO" || it.status == "IN-PROGRESS"
                )
            }
            .reversed()
            .take(limit)
    }

    fun getTodoItems(orgContent: String): List<TodoItem> {
        val farFutureDate = LocalDate(9999, 12, 31)

        return parseEntries(orgContent)
            .asSequence()
            .filter { it.status == "TODO" || it.status == "IN-PROGRESS" }
            .map {
                val urgency = buildUrgencyText(it.deadline, it.scheduled)
                TodoItem(
                    date = it.date,
                    time = it.time,
                    content = it.content,
                    status = it.status ?: "TODO",
                    scheduled = it.scheduled,
                    deadline = it.deadline,
                    sortKey = urgency.first,
                    urgencyText = urgency.second
                )
            }
            .sortedWith(
                compareBy<TodoItem> { it.sortKey }
                    .thenBy { parseOrgDate(it.deadline) ?: farFutureDate }
                    .thenBy { parseOrgDate(it.scheduled) ?: farFutureDate }
                    .thenByDescending { it.time }
            )
            .toList()
    }

    private fun buildUrgencyText(deadline: String?, scheduled: String?): Pair<Long, String> {
        parseOrgDate(deadline)?.let {
            val diff = daysUntil(it)
            val text = when {
                diff < 0 -> "已逾期 ${-diff} 天"
                diff == 0L -> "今天截止"
                diff == 1L -> "明天截止"
                else -> "$diff 天后截止"
            }
            return diff to text
        }

        parseOrgDate(scheduled)?.let {
            val diff = daysUntil(it)
            val text = when {
                diff < 0 -> "计划时间已过 ${-diff} 天"
                diff == 0L -> "今天计划执行"
                diff == 1L -> "明天计划执行"
                else -> "$diff 天后计划执行"
            }
            return (10_000L + diff) to text
        }

        return Long.MAX_VALUE to "无截止时间"
    }

    private fun normalizeContent(content: String): MutableList<String> {
        if (content.isBlank()) return mutableListOf()
        return content
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .split('\n')
            .toMutableList()
    }

    private fun splitBodyLines(content: String): List<String> {
        return content
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .trim()
            .split('\n')
            .map { it.trimEnd() }
            .filter { it.isNotBlank() }
            .ifEmpty { listOf("") }
    }

    private fun ensureDateSection(lines: MutableList<String>, dateHeader: String): Int {
        var insertIndex = -1
        val heading = "* <$dateHeader>"

        for (index in lines.indices) {
            if (lines[index] == heading) {
                insertIndex = index + 1
                for (nextIndex in index + 1 until lines.size) {
                    if (lines[nextIndex].startsWith("* <")) {
                        insertIndex = nextIndex
                        break
                    }
                    if (nextIndex == lines.lastIndex) {
                        insertIndex = lines.size
                    }
                }
                if (index == lines.lastIndex) {
                    insertIndex = lines.size
                }
                break
            }
        }

        if (insertIndex == -1) {
            insertIndex = lines.size
            if (lines.isNotEmpty() && lines.last().isNotBlank()) {
                lines.add("")
            }
            lines.add(heading)
            insertIndex = lines.size
        }

        return insertIndex
    }

    private fun parseEntries(orgContent: String): List<ParsedEntry> {
        if (orgContent.isBlank()) return emptyList()

        val entries = mutableListOf<ParsedEntry>()
        val lines = orgContent.replace("\r\n", "\n").replace("\r", "\n").split('\n')
        val headingRegex = Regex("^(\\*+)\\s+(?:(TODO|IN-PROGRESS)\\s+)?(.*)$")
        var currentDate = ""
        var currentTimestampHeadingTime = ""
        var index = 0

        while (index < lines.size) {
            val line = lines[index]

            if (line.startsWith("* <") && line.endsWith(">")) {
                currentDate = line.removePrefix("* <").removeSuffix(">")
                index++
                continue
            }

            if (line.startsWith("**** <")) {
                currentTimestampHeadingTime = timestampOf(line) ?: currentTimestampHeadingTime
            }

            val headingMatch = headingRegex.find(line)
            if (headingMatch != null) {
                val stars = headingMatch.groupValues[1].length
                val status = headingMatch.groupValues[2].ifBlank { null }
                val headingText = headingMatch.groupValues[3].trim()
                val time = timestampOf(line) ?: if (stars >= 5 && status != null) currentTimestampHeadingTime else ""

                var scheduled: String? = null
                var deadline: String? = null
                val contentLines = mutableListOf<String>()
                val titleWithoutTimestamp = headingText.replace(Regex("<[^>]+>"), "").trim()
                var nextIndex = index + 1

                while (nextIndex < lines.size) {
                    val bodyLine = lines[nextIndex]
                    if (bodyLine.startsWith("*")) break

                    if (bodyLine.contains("SCHEDULED:") || bodyLine.contains("DEADLINE:")) {
                        scheduled = Regex("SCHEDULED: <(.+?)>").find(bodyLine)?.groupValues?.getOrNull(1) ?: scheduled
                        deadline = Regex("DEADLINE: <(.+?)>").find(bodyLine)?.groupValues?.getOrNull(1) ?: deadline
                    } else if (bodyLine.isNotBlank()) {
                        contentLines.add(bodyLine.trim())
                    }
                    nextIndex++
                }

                val bodyContent = contentLines.joinToString("\n").trim()
                val content = when {
                    titleWithoutTimestamp.isNotBlank() && bodyContent.isNotBlank() -> "$titleWithoutTimestamp\n$bodyContent"
                    titleWithoutTimestamp.isNotBlank() -> titleWithoutTimestamp
                    else -> bodyContent
                }.trim()

                if (content.isNotBlank() || status != null) {
                    entries.add(
                        ParsedEntry(
                            date = currentDate,
                            time = time,
                            content = content,
                            status = status,
                            scheduled = scheduled,
                            deadline = deadline
                        )
                    )
                }

                index = nextIndex
                continue
            }

            index++
        }

        return entries
    }

    private fun timestampOf(line: String): String? {
        return Regex("<(.+?)>").find(line)?.groupValues?.getOrNull(1)
    }

    private data class ParsedEntry(
        val date: String,
        val time: String,
        val content: String,
        val status: String?,
        val scheduled: String?,
        val deadline: String?
    )
}
