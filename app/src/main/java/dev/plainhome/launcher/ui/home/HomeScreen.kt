package dev.plainhome.launcher.ui.home

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.plainhome.launcher.R
import dev.plainhome.launcher.logic.mapApps
import dev.plainhome.launcher.model.AppListEntry
import dev.plainhome.launcher.model.AppRow
import dev.plainhome.launcher.model.AppSections
import dev.plainhome.launcher.model.CalendarLoad
import dev.plainhome.launcher.model.HomeUiState
import dev.plainhome.launcher.model.MeetingRow
import dev.plainhome.launcher.model.TaskLoad
import dev.plainhome.launcher.model.TaskRow
import dev.plainhome.launcher.model.WhenLabel
import dev.plainhome.launcher.ui.theme.PlainHomeTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val TwoPaneMinWidth = 600.dp

data class HomeActions(
    val onQuery: (String) -> Unit,
    val onOpenApp: (AppRow) -> Unit,
    val onPin: (String) -> Unit,
    val onUnpin: (String) -> Unit,
    val onMove: (String, Int) -> Unit,
    val onAllowCalendar: () -> Unit,
    val onAllowTasks: (String) -> Unit,
    val onOpenSettings: () -> Unit,
    val onOpenMeeting: (MeetingRow) -> Unit,
    val onOpenTask: (TaskRow) -> Unit,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(state: HomeUiState, actions: HomeActions) {
    val sections = remember(state.apps, state.favoriteKeys, state.query) {
        mapApps(state.apps, state.favoriteKeys, state.query)
    }
    val focusManager = LocalFocusManager.current
    val phoneList = rememberLazyListState()
    val appsList = rememberLazyListState()
    val agendaList = rememberLazyListState()
    BackHandler {
        if (state.query.isNotEmpty()) actions.onQuery("")
    }
    LaunchedEffect(state.homeToken) {
        if (state.homeToken == 0L) return@LaunchedEffect
        focusManager.clearFocus()
        phoneList.scrollToItem(0)
        appsList.scrollToItem(0)
        agendaList.scrollToItem(0)
    }

    val insets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(insets)
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth()
                .widthIn(max = 1200.dp),
        ) {
            if (maxWidth >= TwoPaneMinWidth) {
                TabletHome(state, sections, actions, appsList, agendaList)
            } else {
                PhoneHome(state, sections, actions, phoneList)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhoneHome(
    state: HomeUiState,
    sections: AppSections,
    actions: HomeActions,
    listState: LazyListState,
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    ) {
        item(key = "date") { DateHeader(state) }
        stickyHeader(key = "search") { SearchField(state.query, actions.onQuery) }
        favoritesBlock(sections, actions)
        if (!sections.searching) {
            agendaBlock(state, actions)
        }
        allAppsBlock(state, sections, actions)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TabletHome(
    state: HomeUiState,
    sections: AppSections,
    actions: HomeActions,
    appsList: LazyListState,
    agendaList: LazyListState,
) {
    Row(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = appsList,
            modifier = Modifier
                .weight(1.15f)
                .fillMaxHeight()
                .padding(start = 28.dp, end = 20.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
        ) {
            stickyHeader(key = "search") { SearchField(state.query, actions.onQuery) }
            favoritesBlock(sections, actions)
            allAppsBlock(state, sections, actions)
        }
        Box(
            modifier = Modifier
                .padding(vertical = 20.dp)
                .width(1.dp)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.outline),
        )
        LazyColumn(
            state = agendaList,
            modifier = Modifier
                .weight(0.9f)
                .fillMaxHeight()
                .padding(start = 24.dp, end = 28.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
        ) {
            item(key = "date") { DateHeader(state) }
            agendaBlock(state, actions)
        }
    }
}

@Composable
private fun DateHeader(state: HomeUiState) {
    val zone = state.zoneId
    val timeFormatter = remember(zone) { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }
    val dateFormatter = remember(zone) { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL) }
    Column(
        modifier = Modifier
            .padding(top = 8.dp, bottom = 8.dp)
            .semantics { heading() },
    ) {
        Text(
            text = state.now.toLocalTime().format(timeFormatter),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = state.now.toLocalDate().format(dateFormatter),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit) {
    val focusManager = LocalFocusManager.current
    TextField(
        value = query,
        onValueChange = onQuery,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(bottom = 8.dp),
        placeholder = { Text(stringResource(R.string.search_hint)) },
        singleLine = true,
        textStyle = MaterialTheme.typography.titleMedium,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        trailingIcon = if (query.isEmpty()) {
            null
        } else {
            {
                TextButton(onClick = { onQuery("") }) {
                    Text(stringResource(R.string.clear_search))
                }
            }
        },
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
            focusedIndicatorColor = MaterialTheme.colorScheme.primary,
            unfocusedIndicatorColor = MaterialTheme.colorScheme.outline,
            cursorColor = MaterialTheme.colorScheme.primary,
        ),
    )
}

private fun LazyListScope.favoritesBlock(sections: AppSections, actions: HomeActions) {
    if (sections.searching) return
    item(key = "favorites-heading") { SectionLabel(stringResource(R.string.section_favorites)) }
    if (sections.favorites.isEmpty()) {
        item(key = "favorites-empty") { QuietText(stringResource(R.string.favorites_empty)) }
        return
    }
    val last = sections.favorites.lastIndex
    sections.favorites.forEachIndexed { index, row ->
        item(key = "fav-${row.component}") {
            AppLine(
                row = row,
                onOpen = { actions.onOpenApp(row) },
                pinText = stringResource(R.string.unpin),
                pinDescription = stringResource(R.string.cd_unpin, row.label),
                onPin = { actions.onUnpin(row.component) },
                onMoveUp = if (index > 0) {
                    { actions.onMove(row.component, -1) }
                } else {
                    null
                },
                onMoveDown = if (index < last) {
                    { actions.onMove(row.component, 1) }
                } else {
                    null
                },
            )
        }
    }
}

private fun LazyListScope.allAppsBlock(
    state: HomeUiState,
    sections: AppSections,
    actions: HomeActions,
) {
    item(key = "apps-heading") {
        SectionLabel(
            stringResource(
                if (sections.searching) R.string.section_results else R.string.section_apps,
            ),
        )
    }
    when {
        !state.appsReady && state.apps.isEmpty() -> {
            item(key = "apps-loading") { QuietText(stringResource(R.string.loading)) }
        }
        sections.emptyBecauseNoApps -> {
            item(key = "apps-none") { QuietText(stringResource(R.string.no_apps)) }
        }
        sections.emptyBecauseNoMatches -> {
            item(key = "apps-nomatch") { QuietText(stringResource(R.string.no_matches)) }
        }
        sections.everyAppPinned -> {
            item(key = "apps-all-pinned") { QuietText(stringResource(R.string.every_app_pinned)) }
        }
    }
    sections.entries.forEach { entry ->
        when (entry) {
            is AppListEntry.Letter -> item(key = "letter-${entry.letter}") {
                Text(
                    text = entry.letter,
                    modifier = Modifier.padding(top = 16.dp, bottom = 2.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            is AppListEntry.App -> item(key = "app-${entry.row.component}") {
                val pinned = entry.row.pinned
                AppLine(
                    row = entry.row,
                    onOpen = { actions.onOpenApp(entry.row) },
                    pinText = stringResource(if (pinned) R.string.unpin else R.string.pin),
                    pinDescription = stringResource(
                        if (pinned) R.string.cd_unpin else R.string.cd_pin,
                        entry.row.label,
                    ),
                    onPin = {
                        if (pinned) actions.onUnpin(entry.row.component) else actions.onPin(entry.row.component)
                    },
                    onMoveUp = null,
                    onMoveDown = null,
                )
            }
        }
    }
}

private fun LazyListScope.agendaBlock(state: HomeUiState, actions: HomeActions) {
    item(key = "meetings-heading") { SectionLabel(stringResource(R.string.section_meetings)) }
    when (val calendar = state.agenda.calendar) {
        CalendarLoad.Loading -> item(key = "meetings-loading") {
            QuietText(stringResource(R.string.loading))
        }
        CalendarLoad.Denied -> item(key = "meetings-denied") {
            Notice(
                title = stringResource(R.string.calendar_denied_title),
                body = stringResource(R.string.calendar_denied_body),
                primary = stringResource(R.string.allow_calendar),
                onPrimary = actions.onAllowCalendar,
                secondary = stringResource(R.string.open_settings),
                onSecondary = actions.onOpenSettings,
            )
        }
        CalendarLoad.Failed -> item(key = "meetings-failed") {
            QuietText(stringResource(R.string.calendar_failed))
        }
        is CalendarLoad.Ready -> {
            if (calendar.meetings.isEmpty()) {
                item(key = "meetings-empty") { QuietText(stringResource(R.string.nothing_scheduled)) }
            } else {
                calendar.meetings.forEach { meeting ->
                    item(key = "meeting-${meeting.eventId}-${meeting.beginMillis}") {
                        MeetingLine(meeting, state.zoneId) { actions.onOpenMeeting(meeting) }
                    }
                }
            }
        }
    }

    item(key = "tasks-heading") {
        SectionLabel(taskHeading(state.agenda.tasks))
    }
    when (val tasks = state.agenda.tasks) {
        TaskLoad.Loading -> item(key = "tasks-loading") {
            QuietText(stringResource(R.string.loading))
        }
        TaskLoad.Unavailable -> item(key = "tasks-missing") {
            Notice(
                title = stringResource(R.string.tasks_unavailable_title),
                body = stringResource(R.string.tasks_unavailable_body),
                primary = null,
                onPrimary = null,
                secondary = null,
                onSecondary = null,
            )
        }
        is TaskLoad.NeedsPermission -> item(key = "tasks-permission") {
            Notice(
                title = stringResource(R.string.tasks_permission_title),
                body = stringResource(R.string.tasks_permission_body, tasks.sourceLabel),
                primary = stringResource(R.string.allow_tasks),
                onPrimary = { actions.onAllowTasks(tasks.permission) },
                secondary = stringResource(R.string.open_settings),
                onSecondary = actions.onOpenSettings,
            )
        }
        is TaskLoad.Failed -> item(key = "tasks-failed") {
            QuietText(stringResource(R.string.tasks_failed, tasks.sourceLabel))
        }
        is TaskLoad.Ready -> {
            if (tasks.today.isEmpty()) {
                item(key = "tasks-empty") { QuietText(stringResource(R.string.no_tasks_today)) }
            } else {
                tasks.today.forEach { task ->
                    item(key = "task-${task.id}") {
                        TaskLine(task, state.zoneId, overdue = false) { actions.onOpenTask(task) }
                    }
                }
            }
            if (tasks.overdue.isNotEmpty()) {
                item(key = "overdue-heading") { SectionLabel(stringResource(R.string.section_overdue)) }
                tasks.overdue.forEach { task ->
                    item(key = "overdue-${task.id}") {
                        TaskLine(task, state.zoneId, overdue = true) { actions.onOpenTask(task) }
                    }
                }
            }
            if (tasks.truncated) {
                item(key = "tasks-truncated") { QuietText(stringResource(R.string.tasks_truncated)) }
            }
        }
    }
}

@Composable
private fun taskHeading(tasks: TaskLoad): String = when (tasks) {
    is TaskLoad.Ready -> stringResource(R.string.tasks_from, tasks.sourceLabel)
    is TaskLoad.NeedsPermission -> stringResource(R.string.tasks_from, tasks.sourceLabel)
    is TaskLoad.Failed -> stringResource(R.string.tasks_from, tasks.sourceLabel)
    TaskLoad.Loading, TaskLoad.Unavailable -> stringResource(R.string.section_tasks)
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        modifier = Modifier
            .padding(top = 22.dp, bottom = 6.dp)
            .semantics { heading() },
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun QuietText(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(vertical = 6.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Notice(
    title: String,
    body: String,
    primary: String?,
    onPrimary: (() -> Unit)?,
    secondary: String?,
    onSecondary: (() -> Unit)?,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.medium)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (primary != null && onPrimary != null) {
            FilledTonalButton(onClick = onPrimary) { Text(primary) }
        }
        if (secondary != null && onSecondary != null) {
            TextButton(onClick = onSecondary) { Text(secondary) }
        }
    }
}

@Composable
private fun AppLine(
    row: AppRow,
    onOpen: () -> Unit,
    pinText: String,
    pinDescription: String,
    onPin: () -> Unit,
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?,
) {
    val openLabel = stringResource(R.string.cd_open_app, row.label)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(onClickLabel = openLabel, role = Role.Button, onClick = onOpen)
                .padding(vertical = 10.dp),
        ) {
            Text(
                text = row.label,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (row.showPackage) {
                Text(
                    text = row.packageName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onMoveUp != null) {
            MoveButton(stringResource(R.string.move_up), stringResource(R.string.cd_move_up, row.label), onMoveUp)
        }
        if (onMoveDown != null) {
            MoveButton(stringResource(R.string.move_down), stringResource(R.string.cd_move_down, row.label), onMoveDown)
        }
        TextButton(
            onClick = onPin,
            modifier = Modifier.semantics { contentDescription = pinDescription },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
        ) {
            Text(pinText)
        }
    }
}

@Composable
private fun MoveButton(label: String, description: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.semantics { contentDescription = description },
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
    ) {
        Text(label)
    }
}

@Composable
private fun MeetingLine(meeting: MeetingRow, zoneId: String, onOpen: () -> Unit) {
    val title = meeting.title.ifBlank { stringResource(R.string.untitled) }
    val whenText = when (val label = meeting.label) {
        WhenLabel.AllDay -> stringResource(R.string.all_day)
        WhenLabel.Continues -> stringResource(R.string.continues)
        is WhenLabel.Timed -> {
            val start = shortTime(label.startMillis, zoneId)
            val end = label.endMillis
            if (end == null) start else stringResource(R.string.time_range, start, shortTime(end, zoneId))
        }
    }
    AgendaLine(
        eyebrow = whenText,
        title = title,
        detail = meeting.calendarName,
        openLabel = stringResource(R.string.cd_open_event, title),
        onOpen = onOpen,
    )
}

@Composable
private fun TaskLine(task: TaskRow, zoneId: String, overdue: Boolean, onOpen: () -> Unit) {
    val title = task.title.ifBlank { stringResource(R.string.untitled) }
    val dateFormatter = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
    val whenText = when {
        overdue && task.allDay -> task.dueDate.format(dateFormatter)
        overdue -> stringResource(
            R.string.dated_time,
            task.dueDate.format(dateFormatter),
            shortTime(task.dueMillis, zoneId),
        )
        task.allDay -> stringResource(R.string.all_day)
        else -> shortTime(task.dueMillis, zoneId)
    }
    AgendaLine(
        eyebrow = whenText,
        title = title,
        detail = task.listName.orEmpty(),
        openLabel = stringResource(R.string.cd_open_event, title),
        onOpen = onOpen,
    )
}

@Composable
private fun AgendaLine(
    eyebrow: String,
    title: String,
    detail: String,
    openLabel: String,
    onOpen: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClickLabel = openLabel, role = Role.Button, onClick = onOpen)
            .padding(vertical = 10.dp),
    ) {
        Text(
            text = eyebrow,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (detail.isNotBlank()) {
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun shortTime(millis: Long, zoneId: String): String {
    val formatter = remember(zoneId) { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }
    return Instant.ofEpochMilli(millis).atZone(ZoneId.of(zoneId)).toLocalTime().format(formatter)
}

@Preview(name = "Phone", widthDp = 390, heightDp = 844)
@Preview(name = "Phone dark", widthDp = 390, heightDp = 844, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Tablet", widthDp = 1100, heightDp = 800)
@Composable
private fun HomePreview() {
    PlainHomeTheme {
        HomeScreen(previewState(), previewActions())
    }
}

@Composable
private fun previewActions() = HomeActions(
    onQuery = {},
    onOpenApp = {},
    onPin = {},
    onUnpin = {},
    onMove = { _, _ -> },
    onAllowCalendar = {},
    onAllowTasks = {},
    onOpenSettings = {},
    onOpenMeeting = {},
    onOpenTask = {},
)

private fun previewState(): HomeUiState {
    val zone = ZoneId.of("Europe/Madrid")
    val now = ZonedDateTime.of(2026, 12, 18, 9, 30, 0, 0, zone)
    val firefox = dev.plainhome.launcher.model.AppEntry(
        component = "org.mozilla.firefox/.App",
        label = "Firefox",
        packageName = "org.mozilla.firefox",
        activityName = ".App",
    )
    val settings = dev.plainhome.launcher.model.AppEntry(
        component = "com.android.settings/.Settings",
        label = "Settings",
        packageName = "com.android.settings",
        activityName = ".Settings",
    )
    val phone = dev.plainhome.launcher.model.AppEntry(
        component = "com.android.dialer/.DialtactsActivity",
        label = "Phone",
        packageName = "com.android.dialer",
        activityName = ".DialtactsActivity",
    )
    val standUpStart = now.withHour(9).withMinute(0).toInstant().toEpochMilli()
    val standUpEnd = now.withHour(9).withMinute(30).toInstant().toEpochMilli()
    return HomeUiState(
        nowEpochMillis = now.toInstant().toEpochMilli(),
        zoneId = zone.id,
        apps = listOf(firefox, settings, phone),
        favoriteKeys = listOf(firefox.component),
        appsReady = true,
        agenda = dev.plainhome.launcher.model.AgendaState(
            calendar = CalendarLoad.Ready(
                listOf(
                    MeetingRow(
                        eventId = 1,
                        title = "Standup",
                        beginMillis = standUpStart,
                        endMillis = standUpEnd,
                        allDay = false,
                        calendarName = "Work",
                        label = WhenLabel.Timed(standUpStart, standUpEnd),
                    ),
                ),
            ),
            tasks = TaskLoad.Ready(
                sourceLabel = "Tasks.org",
                watchUri = "content://org.tasks.api/v0/tasks",
                today = listOf(
                    TaskRow(
                        id = 7,
                        title = "Write notes",
                        dueMillis = now.withHour(16).toInstant().toEpochMilli(),
                        allDay = false,
                        dueDate = LocalDate.of(2026, 12, 18),
                        bucket = dev.plainhome.launcher.model.DueBucket.TODAY,
                        listName = "Personal",
                        viewUri = "content://org.tasks.api/v0/tasks/7",
                        ownerPackage = "org.tasks",
                    ),
                ),
                overdue = emptyList(),
                truncated = false,
            ),
        ),
    )
}
