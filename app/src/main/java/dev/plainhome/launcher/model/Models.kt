package dev.plainhome.launcher.model

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

data class AppEntry(
    val component: String,
    val label: String,
    val packageName: String,
    val activityName: String,
)

data class AppRow(
    val component: String,
    val label: String,
    val packageName: String,
    val activityName: String,
    val showPackage: Boolean,
    val pinned: Boolean,
)

sealed interface AppListEntry {
    data class Letter(val letter: String) : AppListEntry

    data class App(val row: AppRow) : AppListEntry
}

data class AppSections(
    val searching: Boolean,
    val favorites: List<AppRow>,
    val entries: List<AppListEntry>,
    val emptyBecauseNoApps: Boolean,
    val emptyBecauseNoMatches: Boolean,
    val everyAppPinned: Boolean,
)

enum class DueBucket {
    UNSCHEDULED,
    OVERDUE,
    TODAY,
    LATER,
}

/**
 * How an all-day due instant maps onto a calendar date.
 * Tasks.org stores all-day dates as local midnight. OpenTasks stores an iCalendar
 * DATE as UTC midnight.
 */
enum class AllDayRule {
    LOCAL_MIDNIGHT,
    UTC_DATE,
}

data class TaskRow(
    val id: Long,
    val title: String,
    val dueMillis: Long,
    val allDay: Boolean,
    val dueDate: java.time.LocalDate,
    val bucket: DueBucket,
    val listName: String?,
    val viewUri: String,
    val ownerPackage: String,
)

sealed interface WhenLabel {
    data object AllDay : WhenLabel

    data object Continues : WhenLabel

    data class Timed(val startMillis: Long, val endMillis: Long?) : WhenLabel
}

data class MeetingRow(
    val eventId: Long,
    val title: String,
    val beginMillis: Long,
    val endMillis: Long,
    val allDay: Boolean,
    val calendarName: String,
    val label: WhenLabel,
)

sealed interface CalendarLoad {
    data object Loading : CalendarLoad

    data object Denied : CalendarLoad

    data object Failed : CalendarLoad

    data class Ready(val meetings: List<MeetingRow>) : CalendarLoad
}

sealed interface TaskLoad {
    data object Loading : TaskLoad

    data object Unavailable : TaskLoad

    data class NeedsPermission(
        val sourceLabel: String,
        val permission: String,
    ) : TaskLoad

    data class Failed(val sourceLabel: String) : TaskLoad

    data class Ready(
        val sourceLabel: String,
        val watchUri: String,
        val today: List<TaskRow>,
        val overdue: List<TaskRow>,
        val truncated: Boolean,
    ) : TaskLoad
}

data class AgendaState(
    val calendar: CalendarLoad = CalendarLoad.Loading,
    val tasks: TaskLoad = TaskLoad.Loading,
)

data class HomeUiState(
    val nowEpochMillis: Long = System.currentTimeMillis(),
    val zoneId: String = ZoneId.systemDefault().id,
    val query: String = "",
    val apps: List<AppEntry> = emptyList(),
    val favoriteKeys: List<String> = emptyList(),
    val appsReady: Boolean = false,
    val agenda: AgendaState = AgendaState(),
    val homeToken: Long = 0,
) {
    val now: ZonedDateTime
        get() = Instant.ofEpochMilli(nowEpochMillis).atZone(ZoneId.of(zoneId))
}
