package dev.plainhome.launcher.logic

import java.time.LocalDate

enum class TaskProviderKind {
    TASKS_ORG_API,
    OPEN_TASKS,
}

data class TaskProviderSpec(
    val authority: String,
    val readPermission: String,
    val label: String,
    val kind: TaskProviderKind,
)

/**
 * First installed provider wins. Tasks.org's documented API is preferred over its
 * older OpenTasks-compatible provider so the same tasks are not read twice.
 * jtx Board is intentionally absent: its provider rejects callers that are not a sync adapter.
 */
val TASK_PROVIDERS = listOf(
    TaskProviderSpec(
        authority = "org.tasks.api",
        readPermission = "org.tasks.permission.READ_TASKS",
        label = "Tasks.org",
        kind = TaskProviderKind.TASKS_ORG_API,
    ),
    TaskProviderSpec(
        authority = "org.tasks.opentasks",
        readPermission = "org.tasks.permission.READ_TASKS",
        label = "Tasks.org",
        kind = TaskProviderKind.OPEN_TASKS,
    ),
    TaskProviderSpec(
        authority = "foundation.e.tasks",
        readPermission = "foundation.e.permission.READ_TASKS",
        label = "/e/ Tasks",
        kind = TaskProviderKind.OPEN_TASKS,
    ),
    TaskProviderSpec(
        authority = "org.dmfs.tasks",
        readPermission = "org.dmfs.permission.READ_TASKS",
        label = "OpenTasks",
        kind = TaskProviderKind.OPEN_TASKS,
    ),
)

const val MAX_TASKS = 1000
const val TASK_PAGE = 200

/**
 * Tasks.org treats `due_before` and `due_after` as exclusive. The window is one day
 * wider than today on each side so an exclusive bound still includes the whole local day.
 * Rows are classified locally; yesterday and tomorrow are not shown as today.
 */
fun tasksOrgWindowQuery(day: LocalDate, offset: Int, limit: Int): String {
    val after = day.minusDays(1)
    val before = day.plusDays(2)
    return "content://org.tasks.api/v0/tasks" +
        "?due_after=$after&due_before=$before&completed=0&sort=due&limit=$limit&offset=$offset"
}

fun tasksOrgOverdueQuery(offset: Int, limit: Int): String =
    "content://org.tasks.api/v0/tasks?overdue=1&completed=0&sort=due&limit=$limit&offset=$offset"

const val OPEN_TASKS_SELECTION =
    "(status IS NULL OR status < 2) AND due > 0 AND (_deleted IS NULL OR _deleted = 0)"

const val OPEN_TASKS_SELECTION_WITHOUT_DELETED =
    "(status IS NULL OR status < 2) AND due > 0"
