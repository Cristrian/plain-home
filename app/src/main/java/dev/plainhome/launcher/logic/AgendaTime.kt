package dev.plainhome.launcher.logic

import dev.plainhome.launcher.model.AllDayRule
import dev.plainhome.launcher.model.DueBucket
import dev.plainhome.launcher.model.MeetingRow
import dev.plainhome.launcher.model.TaskRow
import dev.plainhome.launcher.model.WhenLabel
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

fun dueDate(
    dueMillis: Long,
    allDay: Boolean,
    rule: AllDayRule,
    zone: ZoneId,
): LocalDate {
    val dateZone = if (allDay && rule == AllDayRule.UTC_DATE) ZoneOffset.UTC else zone
    return Instant.ofEpochMilli(dueMillis).atZone(dateZone).toLocalDate()
}

fun classifyDue(
    dueMillis: Long,
    allDay: Boolean,
    rule: AllDayRule,
    today: LocalDate,
    zone: ZoneId,
): DueBucket {
    if (dueMillis <= 0L) return DueBucket.UNSCHEDULED
    val date = dueDate(dueMillis, allDay, rule, zone)
    return when {
        date < today -> DueBucket.OVERDUE
        date == today -> DueBucket.TODAY
        else -> DueBucket.LATER
    }
}

/**
 * Timed events use a half-open local day. All-day events use UTC calendar dates,
 * which is how CalendarContract.Instances stores them.
 * An all-day end equal to its start is treated as a one-day event.
 */
fun overlapsLocalDay(
    beginMillis: Long,
    endMillis: Long,
    allDay: Boolean,
    day: LocalDate,
    zone: ZoneId,
): Boolean {
    if (allDay) {
        val startDate = Instant.ofEpochMilli(beginMillis).atZone(ZoneOffset.UTC).toLocalDate()
        var endDate = Instant.ofEpochMilli(endMillis).atZone(ZoneOffset.UTC).toLocalDate()
        if (endDate <= startDate) endDate = startDate.plusDays(1)
        return !day.isBefore(startDate) && day.isBefore(endDate)
    }
    if (endMillis <= beginMillis) return false
    val dayStart = day.atStartOfDay(zone).toInstant().toEpochMilli()
    val dayEnd = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    return beginMillis < dayEnd && endMillis > dayStart
}

fun meetingVisible(
    canceled: Boolean,
    declined: Boolean,
    calendarAllowed: Boolean,
    overlaps: Boolean,
): Boolean = !canceled && !declined && calendarAllowed && overlaps

fun whenLabel(
    beginMillis: Long,
    endMillis: Long,
    allDay: Boolean,
    day: LocalDate,
    zone: ZoneId,
): WhenLabel {
    if (allDay) return WhenLabel.AllDay
    val startDay = Instant.ofEpochMilli(beginMillis).atZone(zone).toLocalDate()
    if (startDay < day) return WhenLabel.Continues
    val end = Instant.ofEpochMilli(endMillis).atZone(zone)
    val endsSameDay = endMillis > beginMillis &&
        end.toLocalDate() == day &&
        end.toLocalTime() != LocalTime.MIDNIGHT
    return WhenLabel.Timed(beginMillis, if (endsSameDay) endMillis else null)
}

fun compareMeetings(left: MeetingRow, right: MeetingRow): Int {
    val byKind = allDayRank(left.allDay) - allDayRank(right.allDay)
    if (byKind != 0) return byKind
    val byBegin = left.beginMillis.compareTo(right.beginMillis)
    if (byBegin != 0) return byBegin
    return left.title.compareTo(right.title, ignoreCase = true)
}

fun prepareMeetings(rows: List<MeetingRow>): List<MeetingRow> =
    rows.distinctBy { it.eventId to it.beginMillis }.sortedWith(::compareMeetings)

fun compareTasks(left: TaskRow, right: TaskRow): Int {
    val byDate = left.dueDate.compareTo(right.dueDate)
    if (byDate != 0) return byDate
    val byKind = allDayRank(left.allDay) - allDayRank(right.allDay)
    if (byKind != 0) return byKind
    val byDue = left.dueMillis.compareTo(right.dueMillis)
    if (byDue != 0) return byDue
    return left.title.compareTo(right.title, ignoreCase = true)
}

private fun allDayRank(allDay: Boolean): Int = if (allDay) 0 else 1
