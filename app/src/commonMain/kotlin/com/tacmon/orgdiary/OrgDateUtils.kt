package com.tacmon.orgdiary

import kotlinx.datetime.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

private val appTimeZone: TimeZone
    get() = TimeZone.currentSystemDefault()

fun nowDateTime(): LocalDateTime = Clock.System.now().toLocalDateTime(appTimeZone)

fun today(): LocalDate = nowDateTime().date

fun LocalDate.toOrgDateString(): String {
    val weekday = when (dayOfWeek) {
        DayOfWeek.MONDAY -> "周一"
        DayOfWeek.TUESDAY -> "周二"
        DayOfWeek.WEDNESDAY -> "周三"
        DayOfWeek.THURSDAY -> "周四"
        DayOfWeek.FRIDAY -> "周五"
        DayOfWeek.SATURDAY -> "周六"
        DayOfWeek.SUNDAY -> "周日"
    }
    return "${year}-${monthNumber.pad2()}-${dayOfMonth.pad2()} $weekday"
}

fun LocalDateTime.toOrgTimestampString(): String {
    return "${date.toOrgDateString()} ${hour.pad2()}:${minute.pad2()}"
}

fun LocalDateTime.toOrgPlanningTimestampString(): String {
    return "${date.toOrgDateString()} ${hour.pad2()}:00"
}

fun parseInputDate(raw: String): LocalDate? {
    val trimmed = raw.trim()
    val match = Regex("""^(\d{4})-(\d{2})-(\d{2})$""").matchEntire(trimmed) ?: return null
    val (year, month, day) = match.destructured
    return runCatching {
        LocalDate(year.toInt(), month.toInt(), day.toInt())
    }.getOrNull()
}

fun parseInputDateTime(raw: String): LocalDateTime? {
    val trimmed = raw.trim()
    parseInputDate(trimmed)?.let {
        return LocalDateTime(it.year, it.monthNumber, it.dayOfMonth, 0, 0)
    }

    val match = Regex("""^(\d{4})-(\d{2})-(\d{2})\s+(\d{1,2})(?::(\d{2}))?$""")
        .matchEntire(trimmed)
        ?: return null
    val (year, month, day, hour, minute) = match.destructured
    return runCatching {
        val parsedMinute = minute.ifBlank { "00" }.toInt()
        if (parsedMinute !in 0..59) return null
        LocalDateTime(year.toInt(), month.toInt(), day.toInt(), hour.toInt(), parsedMinute)
    }.getOrNull()
}

fun parseOrgDate(raw: String?): LocalDate? {
    if (raw.isNullOrBlank()) return null
    val dateOnly = raw.trim().substringBefore(' ')
    return parseInputDate(dateOnly)
}

fun daysUntil(targetDate: LocalDate): Long {
    var diff = 0L
    var cursor = today()
    if (cursor == targetDate) return 0L
    return if (cursor < targetDate) {
        while (cursor < targetDate) {
            cursor = cursor.plusDays(1)
            diff++
        }
        diff
    } else {
        while (cursor > targetDate) {
            cursor = cursor.minus(DatePeriod(days = 1))
            diff--
        }
        diff
    }
}

private fun LocalDate.plusDays(days: Int): LocalDate = plus(DatePeriod(days = days))

private fun Int.pad2(): String = toString().padStart(2, '0')
