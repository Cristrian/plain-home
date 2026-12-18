package dev.plainhome.launcher.logic

import dev.plainhome.launcher.model.AllDayRule
import dev.plainhome.launcher.model.DueBucket
import dev.plainhome.launcher.model.MeetingRow
import dev.plainhome.launcher.model.WhenLabel
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgendaTimeTest {
    private val madrid = ZoneId.of("Europe/Madrid")
    private val losAngeles = ZoneId.of("America/Los_Angeles")
    private val day = LocalDate.of(2026, 12, 18)

    @Test
    fun timedTaskEarlierTodayStaysToday() {
        val due = ZonedDateTime.of(2026, 12, 18, 8, 0, 0, 0, madrid).toInstant().toEpochMilli()
        assertEquals(DueBucket.TODAY, classifyDue(due, false, AllDayRule.LOCAL_MIDNIGHT, day, madrid))
    }

    @Test
    fun tasksOrgAllDayUsesLocalMidnight() {
        val due = day.atStartOfDay(madrid).toInstant().toEpochMilli()
        assertEquals(DueBucket.TODAY, classifyDue(due, true, AllDayRule.LOCAL_MIDNIGHT, day, madrid))
        val yesterday = day.minusDays(1).atStartOfDay(madrid).toInstant().toEpochMilli()
        assertEquals(DueBucket.OVERDUE, classifyDue(yesterday, true, AllDayRule.LOCAL_MIDNIGHT, day, madrid))
    }

    @Test
    fun openTasksAllDayUsesUtcDateComparedWithTheLocalDay() {
        val due = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        assertEquals(LocalDate.of(2026, 12, 17), java.time.Instant.ofEpochMilli(due).atZone(losAngeles).toLocalDate())
        assertEquals(LocalDate.of(2026, 12, 18), dueDate(due, true, AllDayRule.UTC_DATE, losAngeles))
        assertEquals(DueBucket.TODAY, classifyDue(due, true, AllDayRule.UTC_DATE, day, losAngeles))
        assertEquals(
            DueBucket.LATER,
            classifyDue(due, true, AllDayRule.UTC_DATE, LocalDate.of(2026, 12, 17), losAngeles),
        )
    }

    @Test
    fun missingDueDateIsUnscheduled() {
        assertEquals(DueBucket.UNSCHEDULED, classifyDue(0, true, AllDayRule.UTC_DATE, day, madrid))
    }

    @Test
    fun timedOverlapUsesAHalfOpenLocalDay() {
        val start = day.atStartOfDay(madrid).toInstant().toEpochMilli()
        val end = day.plusDays(1).atStartOfDay(madrid).toInstant().toEpochMilli()
        assertFalse(overlapsLocalDay(start - 3_600_000, start, false, day, madrid))
        assertFalse(overlapsLocalDay(end, end + 3_600_000, false, day, madrid))
        assertTrue(overlapsLocalDay(start + 3_600_000, start + 7_200_000, false, day, madrid))
        assertTrue(overlapsLocalDay(start - 3_600_000, start + 3_600_000, false, day, madrid))
    }

    @Test
    fun allDayOverlapUsesUtcDatesAndTreatsAMissingEndAsOneDay() {
        val begin = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val next = day.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val throughTwentieth = LocalDate.of(2026, 12, 21).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        assertTrue(overlapsLocalDay(begin, next, true, day, madrid))
        assertFalse(overlapsLocalDay(begin, next, true, day.plusDays(1), madrid))
        assertTrue(overlapsLocalDay(begin, throughTwentieth, true, LocalDate.of(2026, 12, 20), madrid))
        assertFalse(overlapsLocalDay(begin, throughTwentieth, true, LocalDate.of(2026, 12, 21), madrid))
        assertTrue(overlapsLocalDay(begin, begin, true, day, madrid))
    }

    @Test
    fun whenLabelDescribesAllDayContinuingAndTimedEvents() {
        val begin = ZonedDateTime.of(2026, 12, 17, 22, 0, 0, 0, madrid).toInstant().toEpochMilli()
        val end = ZonedDateTime.of(2026, 12, 18, 2, 0, 0, 0, madrid).toInstant().toEpochMilli()
        assertEquals(WhenLabel.Continues, whenLabel(begin, end, false, day, madrid))

        val start = ZonedDateTime.of(2026, 12, 18, 9, 0, 0, 0, madrid).toInstant().toEpochMilli()
        val finish = ZonedDateTime.of(2026, 12, 18, 9, 30, 0, 0, madrid).toInstant().toEpochMilli()
        assertEquals(WhenLabel.Timed(start, finish), whenLabel(start, finish, false, day, madrid))
        assertEquals(WhenLabel.AllDay, whenLabel(start, finish, true, day, madrid))
    }

    @Test
    fun meetingsDropDeclinedCancelledHiddenAndNonOverlapping() {
        assertFalse(meetingVisible(canceled = true, declined = false, calendarAllowed = true, overlaps = true))
        assertFalse(meetingVisible(canceled = false, declined = true, calendarAllowed = true, overlaps = true))
        assertFalse(meetingVisible(canceled = false, declined = false, calendarAllowed = false, overlaps = true))
        assertFalse(meetingVisible(canceled = false, declined = false, calendarAllowed = true, overlaps = false))
        assertTrue(meetingVisible(canceled = false, declined = false, calendarAllowed = true, overlaps = true))
    }

    @Test
    fun meetingsSortAllDayFirstAndDropDuplicateInstances() {
        val allDay = meeting(id = 1, begin = 50, allDay = true, title = "Holiday")
        val later = meeting(id = 2, begin = 20, allDay = false, title = "Later")
        val earlier = meeting(id = 3, begin = 10, allDay = false, title = "Earlier")
        val duplicate = earlier.copy(title = "Earlier copy")
        val prepared = prepareMeetings(listOf(later, allDay, earlier, duplicate))
        assertEquals(listOf("Holiday", "Earlier", "Later"), prepared.map { it.title })
    }

    private fun meeting(id: Long, begin: Long, allDay: Boolean, title: String) = MeetingRow(
        eventId = id,
        title = title,
        beginMillis = begin,
        endMillis = begin + 1,
        allDay = allDay,
        calendarName = "",
        label = WhenLabel.AllDay,
    )
}
