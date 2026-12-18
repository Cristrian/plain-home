package dev.plainhome.launcher.ui.home

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.plainhome.launcher.data.CalendarReader
import dev.plainhome.launcher.data.FavoritesStore
import dev.plainhome.launcher.data.InstalledApps
import dev.plainhome.launcher.data.TaskReader
import dev.plainhome.launcher.logic.moveFavorite
import dev.plainhome.launcher.logic.pinFavorite
import dev.plainhome.launcher.logic.unpinFavorite
import dev.plainhome.launcher.LOG_TAG
import dev.plainhome.launcher.model.AgendaState
import dev.plainhome.launcher.model.CalendarLoad
import dev.plainhome.launcher.model.HomeUiState
import dev.plainhome.launcher.model.TaskLoad
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val favorites = FavoritesStore(app)
    private val installedApps = InstalledApps(app)
    private val calendarReader = CalendarReader(app)
    private val taskReader = TaskReader(app)

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    private val agendaRequests = Channel<Unit>(Channel.CONFLATED)
    private var appsJob: Job? = null
    private var shownDay: LocalDate? = null
    private var calendarObserver: ContentObserver? = null
    private var taskObserver: ContentObserver? = null
    private var watchedTaskUri: Uri? = null

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            reloadApps()
            refreshAgenda()
        }
    }

    private val timeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            publishClock(ZonedDateTime.now(), refreshIfDayChanged = true)
            refreshAgenda()
        }
    }

    init {
        viewModelScope.launch {
            favorites.keys.collect { keys ->
                _state.update { it.copy(favoriteKeys = keys) }
            }
        }
        viewModelScope.launch {
            while (isActive) {
                agendaRequests.receive()
                loadAgenda()
            }
        }
        viewModelScope.launch {
            while (isActive) {
                val now = ZonedDateTime.now()
                val nextMinute = now.truncatedTo(ChronoUnit.MINUTES).plusMinutes(1).plus(Duration.ofMillis(250))
                val wait = Duration.between(now, nextMinute).toMillis().coerceAtLeast(250)
                delay(wait)
                publishClock(ZonedDateTime.now(), refreshIfDayChanged = true)
            }
        }
        registerReceivers()
        reloadApps()
        refreshAgenda()
    }

    fun setQuery(value: String) {
        _state.update { it.copy(query = value) }
    }

    fun pin(component: String) {
        viewModelScope.launch { favorites.update { pinFavorite(it, component) } }
    }

    fun unpin(component: String) {
        viewModelScope.launch { favorites.update { unpinFavorite(it, component) } }
    }

    fun move(component: String, delta: Int) {
        viewModelScope.launch { favorites.update { moveFavorite(it, component, delta) } }
    }

    fun onHomePressed() {
        _state.update { it.copy(query = "", homeToken = it.homeToken + 1) }
    }

    fun onForeground() {
        publishClock(ZonedDateTime.now(), refreshIfDayChanged = false)
        reloadApps()
        refreshAgenda()
    }

    fun refreshAgenda() {
        agendaRequests.trySend(Unit)
    }

    private fun reloadApps() {
        appsJob?.cancel()
        appsJob = viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) { installedApps.load() }
            _state.update { it.copy(apps = loaded, appsReady = true) }
            if (loaded.isNotEmpty()) {
                val valid = loaded.map { it.component }.toSet()
                favorites.update { keys -> keys.filter { it in valid } }
            }
        }
    }

    private suspend fun loadAgenda() {
        try {
            val now = ZonedDateTime.now()
            val day = now.toLocalDate()
            shownDay = day
            val calendar = withContext(Dispatchers.IO) { calendarReader.load(day, now.zone) }
            val tasks = withContext(Dispatchers.IO) { taskReader.load(day, now.zone) }
            _state.update {
                it.copy(
                    nowEpochMillis = now.toInstant().toEpochMilli(),
                    zoneId = now.zone.id,
                    agenda = AgendaState(calendar, tasks),
                )
            }
            watchCalendar(calendar is CalendarLoad.Ready)
            watchTasks((tasks as? TaskLoad.Ready)?.watchUri)
            if (ZonedDateTime.now().toLocalDate() != day) refreshAgenda()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            android.util.Log.e(LOG_TAG, "Agenda refresh failed", error)
        }
    }

    private fun publishClock(now: ZonedDateTime, refreshIfDayChanged: Boolean) {
        val day = now.toLocalDate()
        val changed = shownDay != null && shownDay != day
        shownDay = day
        _state.update {
            it.copy(nowEpochMillis = now.toInstant().toEpochMilli(), zoneId = now.zone.id)
        }
        if (refreshIfDayChanged && changed) refreshAgenda()
    }

    private fun watchCalendar(enabled: Boolean) {
        val resolver = getApplication<Application>().contentResolver
        if (!enabled) {
            calendarObserver?.let { resolver.unregisterContentObserver(it) }
            calendarObserver = null
            return
        }
        if (calendarObserver != null) return
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = refreshAgenda()
        }
        resolver.registerContentObserver(android.provider.CalendarContract.Events.CONTENT_URI, true, observer)
        resolver.registerContentObserver(android.provider.CalendarContract.Calendars.CONTENT_URI, true, observer)
        calendarObserver = observer
    }

    private fun watchTasks(uri: String?) {
        val resolver = getApplication<Application>().contentResolver
        val parsed = uri?.let(Uri::parse)
        if (parsed == watchedTaskUri) return
        taskObserver?.let { resolver.unregisterContentObserver(it) }
        taskObserver = null
        watchedTaskUri = null
        if (parsed == null) return
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = refreshAgenda()
        }
        resolver.registerContentObserver(parsed, true, observer)
        taskObserver = observer
        watchedTaskUri = parsed
    }

    private fun registerReceivers() {
        val app = getApplication<Application>()
        val packages = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        val time = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            app.registerReceiver(packageReceiver, packages, Context.RECEIVER_EXPORTED)
            app.registerReceiver(timeReceiver, time, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            app.registerReceiver(packageReceiver, packages)
            @Suppress("UnspecifiedRegisterReceiverFlag")
            app.registerReceiver(timeReceiver, time)
        }
    }

    override fun onCleared() {
        val app = getApplication<Application>()
        unregisterQuietly(packageReceiver)
        unregisterQuietly(timeReceiver)
        calendarObserver?.let { app.contentResolver.unregisterContentObserver(it) }
        taskObserver?.let { app.contentResolver.unregisterContentObserver(it) }
        super.onCleared()
    }

    private fun unregisterQuietly(receiver: BroadcastReceiver) {
        try {
            getApplication<Application>().unregisterReceiver(receiver)
        } catch (_: IllegalArgumentException) {
            // The receiver was never registered, or Android already dropped it.
        }
    }
}
