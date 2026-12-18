package dev.plainhome.launcher.data

import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
import dev.plainhome.launcher.LOG_TAG
import dev.plainhome.launcher.logic.MAX_TASKS
import dev.plainhome.launcher.logic.OPEN_TASKS_SELECTION
import dev.plainhome.launcher.logic.OPEN_TASKS_SELECTION_WITHOUT_DELETED
import dev.plainhome.launcher.logic.TASK_PAGE
import dev.plainhome.launcher.logic.TASK_PROVIDERS
import dev.plainhome.launcher.logic.TaskProviderKind
import dev.plainhome.launcher.logic.TaskProviderSpec
import dev.plainhome.launcher.logic.classifyDue
import dev.plainhome.launcher.logic.compareTasks
import dev.plainhome.launcher.logic.dueDate
import dev.plainhome.launcher.logic.tasksOrgOverdueQuery
import dev.plainhome.launcher.logic.tasksOrgWindowQuery
import dev.plainhome.launcher.model.AllDayRule
import dev.plainhome.launcher.model.DueBucket
import dev.plainhome.launcher.model.TaskLoad
import dev.plainhome.launcher.model.TaskRow
import java.time.LocalDate
import java.time.ZoneId

class TaskReader(private val context: Context) {
    fun load(day: LocalDate, zone: ZoneId): TaskLoad {
        val packageManager = context.packageManager
        val provider = TASK_PROVIDERS.firstOrNull { spec ->
            packageManager.resolveContentProvider(spec.authority, 0) != null
        } ?: return TaskLoad.Unavailable

        val granted = ContextCompat.checkSelfPermission(
            context,
            provider.readPermission,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            return TaskLoad.NeedsPermission(provider.label, provider.readPermission)
        }

        return try {
            when (provider.kind) {
                TaskProviderKind.TASKS_ORG_API -> readTasksOrg(provider, day, zone)
                TaskProviderKind.OPEN_TASKS -> readOpenTasks(provider, day, zone)
            }
        } catch (error: SecurityException) {
            Log.w(LOG_TAG, "Task permission denied for ${provider.authority}", error)
            TaskLoad.NeedsPermission(provider.label, provider.readPermission)
        } catch (error: IllegalArgumentException) {
            if (provider.kind == TaskProviderKind.TASKS_ORG_API) {
                val fallback = TASK_PROVIDERS.firstOrNull { spec ->
                    spec.kind == TaskProviderKind.OPEN_TASKS &&
                        spec.readPermission == provider.readPermission &&
                        packageManager.resolveContentProvider(spec.authority, 0) != null
                }
                if (fallback != null) {
                    return try {
                        Log.w(LOG_TAG, "Tasks.org API rejected the query; using ${fallback.authority}", error)
                        readOpenTasks(fallback, day, zone)
                    } catch (fallbackError: Exception) {
                        Log.e(LOG_TAG, "OpenTasks fallback failed", fallbackError)
                        TaskLoad.Failed(provider.label)
                    }
                }
            }
            Log.e(LOG_TAG, "Task query rejected by ${provider.authority}", error)
            TaskLoad.Failed(provider.label)
        } catch (error: Exception) {
            Log.e(LOG_TAG, "Task query failed for ${provider.authority}", error)
            TaskLoad.Failed(provider.label)
        }
    }

    private fun readTasksOrg(provider: TaskProviderSpec, day: LocalDate, zone: ZoneId): TaskLoad {
        val owner = ownerPackage(provider.authority)
        val lists = runCatching { tasksOrgListNames() }
            .onFailure { error -> Log.w(LOG_TAG, "Tasks.org lists were not readable", error) }
            .getOrDefault(emptyMap())
        val todayPage = pageTasksOrg(
            uriFor = { offset, limit -> tasksOrgWindowQuery(day, offset, limit) },
            lists = lists,
            day = day,
            zone = zone,
            rule = AllDayRule.LOCAL_MIDNIGHT,
            keep = DueBucket.TODAY,
            owner = owner,
            viewUri = { id -> "content://org.tasks.api/v0/tasks/$id" },
        )
        val overduePage = pageTasksOrg(
            uriFor = { offset, limit -> tasksOrgOverdueQuery(offset, limit) },
            lists = lists,
            day = day,
            zone = zone,
            rule = AllDayRule.LOCAL_MIDNIGHT,
            keep = DueBucket.OVERDUE,
            owner = owner,
            viewUri = { id -> "content://org.tasks.api/v0/tasks/$id" },
        )
        val todayIds = todayPage.rows.map { it.id }.toSet()
        val today = todayPage.rows.distinctBy { it.id }.sortedWith(::compareTasks)
        val overdue = overduePage.rows
            .filter { it.id !in todayIds }
            .distinctBy { it.id }
            .sortedWith(::compareTasks)
        Log.i(LOG_TAG, "Tasks.org today=${today.size} overdue=${overdue.size}")
        return TaskLoad.Ready(
            sourceLabel = provider.label,
            watchUri = "content://org.tasks.api/v0/tasks",
            today = today,
            overdue = overdue,
            truncated = todayPage.truncated || overduePage.truncated,
        )
    }

    private fun readOpenTasks(provider: TaskProviderSpec, day: LocalDate, zone: ZoneId): TaskLoad {
        val owner = ownerPackage(provider.authority)
        val lists = runCatching { openTasksListNames(provider.authority) }
            .onFailure { error -> Log.w(LOG_TAG, "Task list names were not readable", error) }
            .getOrDefault(emptyMap())
        val page = try {
            queryOpenTasks(provider, OPEN_TASKS_SELECTION, includeDeletedColumn = true, lists, day, zone, owner)
        } catch (error: IllegalArgumentException) {
            Log.w(LOG_TAG, "Retrying ${provider.authority} without _deleted", error)
            queryOpenTasks(
                provider,
                OPEN_TASKS_SELECTION_WITHOUT_DELETED,
                includeDeletedColumn = false,
                lists,
                day,
                zone,
                owner,
            )
        }
        val today = page.rows.filter { it.bucket == DueBucket.TODAY }.distinctBy { it.id }.sortedWith(::compareTasks)
        val overdue = page.rows.filter { it.bucket == DueBucket.OVERDUE }.distinctBy { it.id }.sortedWith(::compareTasks)
        Log.i(LOG_TAG, "${provider.authority} today=${today.size} overdue=${overdue.size}")
        return TaskLoad.Ready(
            sourceLabel = provider.label,
            watchUri = "content://${provider.authority}/tasks",
            today = today,
            overdue = overdue,
            truncated = page.truncated,
        )
    }

    private fun queryOpenTasks(
        provider: TaskProviderSpec,
        selection: String,
        includeDeletedColumn: Boolean,
        lists: Map<Long, String>,
        day: LocalDate,
        zone: ZoneId,
        owner: String,
    ): Page {
        val projection = if (includeDeletedColumn) OPEN_PROJECTION_WITH_DELETED else OPEN_PROJECTION
        val uri = Uri.parse("content://${provider.authority}/tasks")
        val cursor = context.contentResolver.query(uri, projection, selection, null, "due ASC")
            ?: error("Task query returned no cursor")
        val rows = mutableListOf<TaskRow>()
        var truncated = false
        cursor.use { result ->
            if (result.count > MAX_TASKS) truncated = true
            val idColumn = result.getColumnIndexOrThrow("_id")
            val titleColumn = result.getColumnIndexOrThrow("title")
            val dueColumn = result.getColumnIndexOrThrow("due")
            val allDayColumn = result.getColumnIndexOrThrow("is_allday")
            val listColumn = result.getColumnIndexOrThrow("list_id")
            val statusColumn = result.getColumnIndex("status")
            val deletedColumn = if (includeDeletedColumn) result.getColumnIndex("_deleted") else -1
            var kept = 0
            while (result.moveToNext()) {
                if (kept >= MAX_TASKS) {
                    truncated = true
                    break
                }
                kept++
                if (deletedColumn >= 0 && !result.isNull(deletedColumn) && result.getInt(deletedColumn) != 0) {
                    continue
                }
                if (statusColumn >= 0 && !result.isNull(statusColumn) && result.getInt(statusColumn) >= 2) {
                    continue
                }
                val due = if (result.isNull(dueColumn)) 0L else result.getLong(dueColumn)
                val allDay = !result.isNull(allDayColumn) && result.getInt(allDayColumn) == 1
                val bucket = classifyDue(due, allDay, AllDayRule.UTC_DATE, day, zone)
                if (bucket != DueBucket.TODAY && bucket != DueBucket.OVERDUE) continue
                val listId = if (result.isNull(listColumn)) 0L else result.getLong(listColumn)
                val id = result.getLong(idColumn)
                rows += TaskRow(
                    id = id,
                    title = result.getString(titleColumn).orEmpty(),
                    dueMillis = due,
                    allDay = allDay,
                    dueDate = dueDate(due, allDay, AllDayRule.UTC_DATE, zone),
                    bucket = bucket,
                    listName = lists[listId],
                    viewUri = "content://${provider.authority}/tasks/$id",
                    ownerPackage = owner,
                )
            }
        }
        return Page(rows, truncated)
    }

    private fun pageTasksOrg(
        uriFor: (offset: Int, limit: Int) -> String,
        lists: Map<Long, String>,
        day: LocalDate,
        zone: ZoneId,
        rule: AllDayRule,
        keep: DueBucket,
        owner: String,
        viewUri: (Long) -> String,
    ): Page {
        val rows = mutableListOf<TaskRow>()
        var offset = 0
        var total = Int.MAX_VALUE
        var truncated = false
        while (offset < total && rows.size < MAX_TASKS) {
            val cursor = context.contentResolver.query(
                Uri.parse(uriFor(offset, TASK_PAGE)),
                TASKS_ORG_PROJECTION,
                null,
                null,
                null,
            ) ?: error("Tasks.org query returned no cursor")
            var pageCount = 0
            var stop = false
            cursor.use { result ->
                total = if (result.extras.containsKey(ContentResolver.EXTRA_TOTAL_COUNT)) {
                    result.extras.getInt(ContentResolver.EXTRA_TOTAL_COUNT)
                } else {
                    offset + result.count
                }
                val idColumn = result.getColumnIndexOrThrow("_id")
                val titleColumn = result.getColumnIndexOrThrow("title")
                val dueColumn = result.getColumnIndexOrThrow("due_date")
                val allDayColumn = result.getColumnIndexOrThrow("due_all_day")
                val listColumn = result.getColumnIndexOrThrow("list_id")
                while (result.moveToNext()) {
                    pageCount++
                    val due = result.getLong(dueColumn)
                    val allDay = result.getInt(allDayColumn) == 1
                    val bucket = classifyDue(due, allDay, rule, day, zone)
                    if (bucket == keep && due > 0L) {
                        val id = result.getLong(idColumn)
                        val listId = result.getLong(listColumn)
                        rows += TaskRow(
                            id = id,
                            title = result.getString(titleColumn).orEmpty(),
                            dueMillis = due,
                            allDay = allDay,
                            dueDate = dueDate(due, allDay, rule, zone),
                            bucket = bucket,
                            listName = lists[listId]?.takeIf { it.isNotBlank() },
                            viewUri = viewUri(id),
                            ownerPackage = owner,
                        )
                    }
                    if (rows.size >= MAX_TASKS) {
                        truncated = true
                        stop = true
                        break
                    }
                }
            }
            offset += pageCount
            if (pageCount == 0 || stop) break
        }
        if (offset < total) truncated = true
        return Page(rows, truncated)
    }

    private fun tasksOrgListNames(): Map<Long, String> = readNames(
        uri = Uri.parse("content://org.tasks.api/v0/lists?limit=500"),
        idColumn = "_id",
        nameColumn = "title",
    )

    private fun openTasksListNames(authority: String): Map<Long, String> = readNames(
        uri = Uri.parse("content://$authority/tasklists"),
        idColumn = "_id",
        nameColumn = "list_name",
    )

    private fun readNames(uri: Uri, idColumn: String, nameColumn: String): Map<Long, String> {
        val names = mutableMapOf<Long, String>()
        val cursor = context.contentResolver.query(uri, arrayOf(idColumn, nameColumn), null, null, null)
            ?: return names
        cursor.use { rows -> readNameRows(rows, idColumn, nameColumn, names) }
        return names
    }

    private fun readNameRows(
        rows: Cursor,
        idColumn: String,
        nameColumn: String,
        names: MutableMap<Long, String>,
    ) {
        val ids = rows.getColumnIndexOrThrow(idColumn)
        val titles = rows.getColumnIndexOrThrow(nameColumn)
        while (rows.moveToNext()) {
            val title = rows.getString(titles).orEmpty().trim()
            if (title.isNotEmpty()) names[rows.getLong(ids)] = title
        }
    }

    private fun ownerPackage(authority: String): String =
        context.packageManager.resolveContentProvider(authority, 0)?.packageName.orEmpty()

    private data class Page(val rows: List<TaskRow>, val truncated: Boolean)

    private companion object {
        val TASKS_ORG_PROJECTION = arrayOf("_id", "title", "due_date", "due_all_day", "list_id")
        val OPEN_PROJECTION = arrayOf("_id", "title", "due", "is_allday", "list_id", "status")
        val OPEN_PROJECTION_WITH_DELETED = OPEN_PROJECTION + "_deleted"
    }
}
