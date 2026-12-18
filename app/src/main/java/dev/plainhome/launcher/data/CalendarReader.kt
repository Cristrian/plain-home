package dev.plainhome.launcher.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.util.Log
import androidx.core.content.ContextCompat
import dev.plainhome.launcher.LOG_TAG
import dev.plainhome.launcher.logic.meetingVisible
import dev.plainhome.launcher.logic.overlapsLocalDay
import dev.plainhome.launcher.logic.prepareMeetings
import dev.plainhome.launcher.logic.whenLabel
import dev.plainhome.launcher.model.CalendarLoad
import dev.plainhome.launcher.model.MeetingRow
import java.time.LocalDate
import java.time.ZoneId

class CalendarReader(private val context: Context) {
    fun load(day: LocalDate, zone: ZoneId): CalendarLoad {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return CalendarLoad.Denied
        return try {
            val visible = loadVisibleCalendarIds()
            CalendarLoad.Ready(loadInstances(day, zone, visible))
        } catch (error: SecurityException) {
            Log.w(LOG_TAG, "Calendar permission denied", error)
            CalendarLoad.Denied
        } catch (error: Exception) {
            Log.e(LOG_TAG, "Calendar query failed", error)
            CalendarLoad.Failed
        }
    }

    /**
     * @return null when the visible-calendar list could not be read, so events are not dropped.
     * An empty set means every calendar is hidden.
     */
    private fun loadVisibleCalendarIds(): Set<Long>? {
        return try {
            val ids = mutableSetOf<Long>()
            val cursor = context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                arrayOf(CalendarContract.Calendars._ID),
                "${CalendarContract.Calendars.VISIBLE}=1",
                null,
                null,
            ) ?: return null
            cursor.use { rows ->
                val idColumn = rows.getColumnIndexOrThrow(CalendarContract.Calendars._ID)
                while (rows.moveToNext()) ids += rows.getLong(idColumn)
            }
            ids
        } catch (error: Exception) {
            Log.w(LOG_TAG, "Couldn't list visible calendars", error)
            null
        }
    }

    private fun loadInstances(
        day: LocalDate,
        zone: ZoneId,
        visible: Set<Long>?,
    ): List<MeetingRow> {
        val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().apply {
            android.content.ContentUris.appendId(this, start)
            android.content.ContentUris.appendId(this, end)
        }.build()
        val cursor = context.contentResolver.query(uri, PROJECTION, null, null, null)
            ?: error("Calendar instances query returned no cursor")
        val rows = mutableListOf<MeetingRow>()
        cursor.use { result ->
            val eventId = result.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_ID)
            val title = result.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)
            val begin = result.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
            val finish = result.getColumnIndexOrThrow(CalendarContract.Instances.END)
            val allDay = result.getColumnIndexOrThrow(CalendarContract.Instances.ALL_DAY)
            val calendarId = result.getColumnIndexOrThrow(CalendarContract.Instances.CALENDAR_ID)
            val calendarName = result.getColumnIndexOrThrow(CalendarContract.Instances.CALENDAR_DISPLAY_NAME)
            val status = result.getColumnIndexOrThrow(CalendarContract.Instances.STATUS)
            val selfStatus = result.getColumnIndexOrThrow(CalendarContract.Instances.SELF_ATTENDEE_STATUS)
            while (result.moveToNext()) {
                val beginMillis = result.getLong(begin)
                val endMillis = result.getLong(finish)
                val allDayEvent = result.getInt(allDay) == 1
                val calendar = result.getLong(calendarId)
                val visibleCalendar = visible == null || calendar in visible
                val show = meetingVisible(
                    canceled = result.getInt(status) == CalendarContract.Events.STATUS_CANCELED,
                    declined = result.getInt(selfStatus) == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED,
                    calendarAllowed = visibleCalendar,
                    overlaps = overlapsLocalDay(beginMillis, endMillis, allDayEvent, day, zone),
                )
                if (!show) continue
                rows += MeetingRow(
                    eventId = result.getLong(eventId),
                    title = result.getString(title).orEmpty(),
                    beginMillis = beginMillis,
                    endMillis = endMillis,
                    allDay = allDayEvent,
                    calendarName = result.getString(calendarName).orEmpty(),
                    label = whenLabel(beginMillis, endMillis, allDayEvent, day, zone),
                )
            }
        }
        val meetings = prepareMeetings(rows)
        Log.i(LOG_TAG, "Meetings today: ${meetings.size}")
        return meetings
    }

    private companion object {
        val PROJECTION = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.CALENDAR_ID,
            CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
            CalendarContract.Instances.STATUS,
            CalendarContract.Instances.SELF_ATTENDEE_STATUS,
        )
    }
}
