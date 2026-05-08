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
        priority: TodoPriority,
        scheduledDate: LocalDateTime?,
        deadlineDate: LocalDateTime?,
        timestamp: LocalDateTime = nowDateTime()
    ): String {
        val lines = normalizeContent(orgContent)
        val insertIndex = ensureDateSection(lines, timestamp.date.toOrgDateString())
        val bodyLines = splitBodyLines(content)
        val title = bodyLines.firstOrNull()?.trim().orEmpty()
        val detailLines = bodyLines.drop(1)

        lines.add(insertIndex, "**** <${timestamp.toOrgTimestampString()}>")
        lines.add(insertIndex + 1, "***** TODO ${priority.cookie} $title")

        var offset = 2
        val planningParts = buildList {
            scheduledDate?.let { add("SCHEDULED: <${it.toOrgPlanningTimestampString()}>") }
            deadlineDate?.let { add("DEADLINE: <${it.toOrgPlanningTimestampString()}>") }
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
        val dailyEntries = linkedMapOf<String, MutableList<ParsedEntry>>()

        parseEntries(orgContent)
            .filter { it.status !in ActiveTodoStatuses }
            .forEach { entry ->
                val date = entry.diaryDeleteKey()
                dailyEntries.getOrPut(date) { mutableListOf() }.add(entry)
            }

        return dailyEntries.entries
            .reversed()
            .map { (date, entries) ->
                DiaryEntry(
                    deleteKey = date,
                    date = date,
                    time = if (entries.size == 1) "1 条记录" else "${entries.size} 条记录",
                    content = entries.joinToString("\n\n") { it.toDailyDiaryText() },
                    isTodo = false
                )
            }
            .take(limit)
    }

    fun getTodoItems(orgContent: String): List<TodoItem> {
        val farFutureDate = LocalDate(9999, 12, 31)

        return parseEntries(orgContent)
            .asSequence()
            .filter { it.status == "TODO" || it.status == "IN-PROGRESS" }
            .map {
                val urgency = buildWeightedUrgency(it.deadline, it.scheduled, it.status)
                val sortKey = urgency.first + priorityBoost(it.priority)
                TodoItem(
                    deleteKey = it.deleteKey(),
                    date = it.date,
                    time = it.time,
                    content = it.content,
                    status = it.status ?: "TODO",
                    priority = it.priority,
                    scheduled = it.scheduled,
                    deadline = it.deadline,
                    sortKey = sortKey,
                    urgencyText = "${it.priority.label}，${urgency.second}"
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

    fun deleteDiaryGroup(orgContent: String, deleteKey: String): String {
        val lines = normalizeContent(orgContent)
        val ranges = parseEntries(orgContent)
            .filter { it.status !in ActiveTodoStatuses && it.diaryDeleteKey() == deleteKey }
            .mapNotNull { it.diaryDeleteRange() }

        if (ranges.isEmpty()) return orgContent

        removeLineRanges(lines, ranges)
        removeEmptyTimestampHeadings(lines)
        removeEmptyDateSections(lines)
        return lines.joinToString("\n")
    }

    fun deleteTodoItem(orgContent: String, deleteKey: String): String {
        val lines = normalizeContent(orgContent)
        val target = parseEntries(orgContent)
            .firstOrNull { it.status in ActiveTodoStatuses && it.deleteKey() == deleteKey }
            ?: return orgContent

        removeLineRanges(lines, listOf(LineRange(target.startLine, target.endLineExclusive)))
        removeEmptyTimestampHeadings(lines)
        removeEmptyDateSections(lines)
        return lines.joinToString("\n")
    }

    private fun buildWeightedUrgency(
        deadline: String?,
        scheduled: String?,
        status: String?
    ): Pair<Long, String> {
        val deadlineDate = parseOrgDate(deadline)
        val scheduledDate = parseOrgDate(scheduled)
        val deadlineDiff = deadlineDate?.let { daysUntil(it) }
        val scheduledDiff = scheduledDate?.let { daysUntil(it) }

        val deadlineScore = (deadlineDiff ?: MissingDeadlinePenaltyDays)
            .coerceIn(MinWeightedDays, MaxWeightedDays) * DeadlineWeight
        val scheduledScore = (scheduledDiff ?: MissingScheduledPenaltyDays)
            .coerceIn(MinWeightedDays, MaxWeightedDays) * ScheduledWeight
        val statusScore = if (status == "IN-PROGRESS") InProgressBoost else 0L
        val totalScore = deadlineScore + scheduledScore + statusScore

        val parts = buildList {
            deadlineDiff?.let { add(describeDeadline(it)) }
            scheduledDiff?.let { add(describeScheduled(it)) }
            if (status == "IN-PROGRESS") add("进行中优先")
            if (isEmpty()) add("无时间约束")
        }

        return totalScore to "紧急度 $totalScore：${parts.joinToString("，")}"
    }

    private fun describeDeadline(diff: Long): String {
        return when {
            diff < 0 -> "已逾期 ${-diff} 天"
            diff == 0L -> "今天截止"
            diff == 1L -> "明天截止"
            else -> "$diff 天后截止"
        }
    }

    private fun describeScheduled(diff: Long): String {
        return when {
            diff < 0 -> "计划时间已过 ${-diff} 天"
            diff == 0L -> "今天计划执行"
            diff == 1L -> "明天计划执行"
            else -> "$diff 天后计划执行"
        }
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
        val headingRegex = Regex("^(\\*+)\\s+(.*)$")
        val headingStack = mutableListOf<HeadingContext>()
        var index = 0

        while (index < lines.size) {
            val line = lines[index]

            val headingMatch = headingRegex.find(line)
            if (headingMatch != null) {
                val stars = headingMatch.groupValues[1].length
                while (headingStack.isNotEmpty() && headingStack.last().stars >= stars) {
                    headingStack.removeAt(headingStack.lastIndex)
                }

                val parent = headingStack.lastOrNull()
                val heading = parseHeadingText(headingMatch.groupValues[2].trim())
                val timestamp = timestampOf(line)
                val timestampDate = dateFromTimestamp(timestamp)
                val looseDate = timestampDate ?: dateFromLooseText(heading.text)
                val date = looseDate ?: parent?.date.orEmpty()
                val hasTime = timestamp?.containsTime() == true
                val time = when {
                    hasTime -> timestamp.orEmpty()
                    heading.status in ActiveTodoStatuses -> parent?.time.orEmpty()
                    else -> ""
                }

                var scheduled: String? = null
                var deadline: String? = null
                val contentLines = mutableListOf<String>()
                val titleWithoutTimestamp = heading.text
                    .replace(OrgTimestampRegex, "")
                    .trim()
                var nextIndex = index + 1
                var inDrawer = false

                while (nextIndex < lines.size) {
                    val bodyLine = lines[nextIndex]
                    if (bodyLine.startsWith("*")) break

                    if (bodyLine.trim() == ":PROPERTIES:") {
                        inDrawer = true
                        nextIndex++
                        continue
                    }
                    if (inDrawer) {
                        if (bodyLine.trim() == ":END:") {
                            inDrawer = false
                        }
                        nextIndex++
                        continue
                    }

                    if (bodyLine.contains("SCHEDULED:") || bodyLine.contains("DEADLINE:")) {
                        scheduled = Regex("SCHEDULED:\\s*[<\\[](.+?)[>\\]]").find(bodyLine)?.groupValues?.getOrNull(1) ?: scheduled
                        deadline = Regex("DEADLINE:\\s*[<\\[](.+?)[>\\]]").find(bodyLine)?.groupValues?.getOrNull(1) ?: deadline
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

                val isDateSection = heading.status == null &&
                    looseDate != null &&
                    !hasTime &&
                    looksLikeDateSection(titleWithoutTimestamp, looseDate)
                val isVisibleEntry = when {
                    heading.status in ActiveTodoStatuses -> true
                    isDateSection -> bodyContent.isNotBlank()
                    hasTime -> content.isNotBlank()
                    date.isNotBlank() && stars > 1 -> content.isNotBlank()
                    else -> false
                }

                if (isVisibleEntry) {
                    entries.add(
                        ParsedEntry(
                            stars = stars,
                            startLine = index,
                            endLineExclusive = nextIndex,
                            date = date,
                            time = time,
                            content = content,
                            status = heading.status,
                            priority = heading.priority,
                            scheduled = scheduled,
                            deadline = deadline
                        )
                    )
                }

                headingStack.add(
                    HeadingContext(
                        stars = stars,
                        date = date,
                        time = time.ifBlank {
                            if (hasTime) timestamp.orEmpty() else parent?.time.orEmpty()
                        }
                    )
                )
                index = nextIndex
                continue
            }

            index++
        }

        return entries
    }

    private fun removeLineRanges(lines: MutableList<String>, ranges: List<LineRange>) {
        ranges
            .filter { it.start >= 0 && it.endExclusive <= lines.size && it.start < it.endExclusive }
            .sortedByDescending { it.start }
            .forEach { range ->
                for (index in range.endExclusive - 1 downTo range.start) {
                    lines.removeAt(index)
                }
            }
    }

    private fun removeEmptyTimestampHeadings(lines: MutableList<String>) {
        var index = 0
        while (index < lines.size) {
            val line = lines[index]
            val stars = headingStars(line)
            if (stars != null && stars > 1 && isTimestampOnlyHeading(line)) {
                val end = headingBlockEnd(lines, index, stars)
                val hasContent = (index + 1 until end).any { lines[it].isNotBlank() }
                if (!hasContent) {
                    removeLineRanges(lines, listOf(LineRange(index, end)))
                    continue
                }
            }
            index++
        }
    }

    private fun removeEmptyDateSections(lines: MutableList<String>) {
        var index = 0
        while (index < lines.size) {
            if (DateSectionRegex.matches(lines[index])) {
                val end = headingBlockEnd(lines, index, 1)
                val hasContent = (index + 1 until end).any { lines[it].isNotBlank() }
                if (!hasContent) {
                    removeLineRanges(lines, listOf(LineRange(index, end)))
                    continue
                }
            }
            index++
        }
    }

    private fun headingBlockEnd(lines: List<String>, start: Int, stars: Int): Int {
        for (index in start + 1 until lines.size) {
            val nextStars = headingStars(lines[index])
            if (nextStars != null && nextStars <= stars) return index
        }
        return lines.size
    }

    private fun headingStars(line: String): Int? {
        return Regex("^(\\*+)\\s+").find(line)?.groupValues?.getOrNull(1)?.length
    }

    private fun isTimestampOnlyHeading(line: String): Boolean {
        val match = Regex("^\\*+\\s+<(.+)>\\s*$").matchEntire(line.trim()) ?: return false
        return DateTextRegex.containsMatchIn(match.groupValues[1])
    }

    private fun timestampOf(line: String): String? {
        return OrgTimestampRegex.findAll(line)
            .map { it.groupValues[1] }
            .firstOrNull { DateTextRegex.containsMatchIn(it) }
    }

    private fun ParsedEntry.diaryDeleteKey(): String {
        return date.ifBlank { "未归档日期" }
    }

    private fun ParsedEntry.diaryDeleteRange(): LineRange? {
        return if (stars == 1) {
            LineRange(startLine + 1, endLineExclusive).takeIf { it.start < it.endExclusive }
        } else {
            LineRange(startLine, endLineExclusive)
        }
    }

    private fun ParsedEntry.deleteKey(): String {
        return listOf(
            date,
            time,
            status.orEmpty(),
            priority.cookie,
            scheduled.orEmpty(),
            deadline.orEmpty(),
            content
        ).joinToString(DeleteKeySeparator)
    }

    private fun ParsedEntry.toDailyDiaryText(): String {
        val timeText = time.toClockText()
        return if (timeText.isBlank()) {
            content
        } else {
            "$timeText\n$content"
        }
    }

    private fun String.toClockText(): String {
        return Regex("""\b\d{1,2}:\d{2}\b""").find(this)?.value.orEmpty()
    }

    private fun parseHeadingText(text: String): ParsedHeading {
        val parts = text.trim().split(Regex("\\s+"), limit = 2)
        val candidate = parts.firstOrNull().orEmpty()
        return if (candidate in KnownTodoStatuses) {
            val rawText = parts.getOrNull(1).orEmpty().trimStart()
            val priorityMatch = PriorityRegex.find(rawText)
            val priority = TodoPriority.fromCookie(priorityMatch?.value)
            val cleanText = priorityMatch?.let {
                rawText.removeRange(it.range).trimStart()
            } ?: rawText
            ParsedHeading(
                status = candidate,
                priority = priority,
                text = cleanText
            )
        } else {
            ParsedHeading(status = null, priority = TodoPriority.NORMAL, text = text)
        }
    }

    private fun priorityBoost(priority: TodoPriority): Long {
        if (priority != TodoPriority.URGENT) return 0L
        return UrgentWeightedBoost
    }

    private fun dateFromTimestamp(timestamp: String?): String? {
        if (timestamp.isNullOrBlank()) return null
        return dateFromTextPrefix(timestamp)
    }

    private fun dateFromLooseText(text: String): String? {
        return dateFromTextPrefix(text)
    }

    private fun dateFromTextPrefix(text: String): String? {
        val match = Regex("""\b(\d{4}-\d{2}-\d{2})\b""").find(text) ?: return null
        val date = match.groupValues[1]
        val tail = text.substring(match.range.last + 1).trimStart()
        val weekday = tail.split(Regex("\\s+"))
            .firstOrNull()
            ?.trim(',', '，', ')', '）', ']', '】', '>')
            ?.takeIf { it.looksLikeWeekday() }
        return if (weekday == null) date else "$date $weekday"
    }

    private fun String.looksLikeWeekday(): Boolean {
        val normalized = lowercase()
        return startsWith("周") ||
            startsWith("星期") ||
            normalized in setOf("mon", "monday", "tue", "tues", "tuesday", "wed", "wednesday") ||
            normalized in setOf("thu", "thur", "thurs", "thursday", "fri", "friday") ||
            normalized in setOf("sat", "saturday", "sun", "sunday")
    }

    private fun String.containsTime(): Boolean {
        return Regex("""\b\d{1,2}:\d{2}\b""").containsMatchIn(this)
    }

    private fun looksLikeDateSection(title: String, date: String): Boolean {
        if (title.isBlank()) return true
        val normalizedTitle = title.trim()
        val normalizedDate = date.trim()
        if (normalizedTitle == normalizedDate) return true
        if (!normalizedTitle.startsWith(normalizedDate.substringBefore(' '))) return false
        val remainder = normalizedTitle.removePrefix(normalizedDate.substringBefore(' ')).trim()
        return remainder.isBlank() || remainder.length <= 4
    }

    private data class ParsedHeading(
        val status: String?,
        val priority: TodoPriority,
        val text: String
    )

    private data class HeadingContext(
        val stars: Int,
        val date: String,
        val time: String
    )

    private data class ParsedEntry(
        val stars: Int,
        val startLine: Int,
        val endLineExclusive: Int,
        val date: String,
        val time: String,
        val content: String,
        val status: String?,
        val priority: TodoPriority,
        val scheduled: String?,
        val deadline: String?
    )

    private data class LineRange(
        val start: Int,
        val endExclusive: Int
    )

    private companion object {
        val OrgTimestampRegex = Regex("[<\\[](.+?)[>\\]]")
        val DateTextRegex = Regex("""\b\d{4}-\d{2}-\d{2}\b""")
        val PriorityRegex = Regex("""^\[#([A-Za-z])\]""")
        val DateSectionRegex = Regex("""^\*\s+<\d{4}-\d{2}-\d{2}.+>\s*$""")
        const val DeleteKeySeparator = "\u001F"
        val ActiveTodoStatuses = setOf("TODO", "IN-PROGRESS")
        val KnownTodoStatuses = ActiveTodoStatuses + setOf("DONE", "NEXT", "WAITING", "CANCELLED", "CANCELED")
        const val DeadlineWeight = 70L
        const val ScheduledWeight = 30L
        const val MissingDeadlinePenaltyDays = 90L
        const val MissingScheduledPenaltyDays = 30L
        const val MinWeightedDays = -30L
        const val MaxWeightedDays = 180L
        const val InProgressBoost = -500L
        const val UrgentWeightedBoost = -3_000L
    }
}
