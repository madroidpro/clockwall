package com.madroid.clockwall.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.madroid.clockwall.ClockWallApp
import com.madroid.clockwall.data.WallData
import com.madroid.clockwall.data.WallSettings
import com.madroid.clockwall.events.CalendarData
import com.madroid.clockwall.model.MINUTE_MS
import com.madroid.clockwall.model.WallClock
import com.madroid.clockwall.todo.Todo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZoneContext

/**
 * Combines the cached data, settings, battery and a minute ticker into one [WallState].
 * While the wall is on screen it also refreshes every 5 minutes itself, so it never waits on
 * WorkManager's timing; the staleness rules keep that to one download per source every 14 or 55 minutes.
 */
class WallViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = (app as ClockWallApp).graph

    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing.asStateFlow()
    private val preview = MutableStateFlow(false)

    /** Emits now, then at the start of every minute. */
    private val ticker = flow {
        while (true) {
            val now = System.currentTimeMillis()
            emit(now)
            delay(MINUTE_MS - now % MINUTE_MS + 50)
        }
    }

    // The calendar is expanded again when the file changes, or every 5 minutes as in the web version.
    private var calKey: Pair<String?, Long>? = null
    private var calValue = CalendarData.EMPTY

    private fun calendarFor(data: WallData, now: Long, clock: WallClock): CalendarData {
        val key = data.ics to now / (5 * MINUTE_MS)
        if (key != calKey) {
            calValue = data.ics?.let { runCatching { CalendarData.from(it, now, clock) }.getOrNull() } ?: CalendarData.EMPTY
            calKey = key
        }
        return calValue
    }

    private data class Inputs(val settings: WallSettings, val data: WallData, val hasUrl: Boolean)

    private val inputs = combine(graph.settings.settings, graph.data.data, graph.secrets.hasCalendarUrl) { s, d, u -> Inputs(s, d, u) }

    val state: StateFlow<WallState?> = combine(inputs, graph.battery.state, ticker, preview, graph.lastSync) { inp, batt, now, prev, last ->
        val zone = TimeZoneContext.System.currentTimeZone()   // follows the tablet if its time zone changes
        val cal = calendarFor(inp.data, now, WallClock(zone))
        WallStateFactory.build(now, zone, inp.settings, inp.data, cal, batt, prev, inp.hasUrl, last)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch {
            graph.reload()
            while (true) {
                graph.syncQuietly(force = false)
                delay(5 * MINUTE_MS)
            }
        }
        // Forget ticks for to-do items that were removed from the calendar, once the calendar has loaded.
        viewModelScope.launch {
            state.collect { st ->
                if (st != null && st.todo.ticksChanged) graph.settings.update { it.copy(ticks = st.todo.ticks) }
            }
        }
    }

    /** Update now / Sync: downloads everything straight away. */
    fun syncNow() {
        if (_syncing.value) return
        viewModelScope.launch {
            _syncing.value = true
            try { graph.syncQuietly(force = true) } finally { _syncing.value = false }
        }
    }

    fun toggleTodo(key: String) = viewModelScope.launch {
        graph.settings.update { it.copy(ticks = Todo.toggle(it.ticks, key, System.currentTimeMillis())) }
    }

    fun updateSettings(change: (WallSettings) -> WallSettings) = viewModelScope.launch {
        val before = graph.settings.settings.first()
        graph.settings.update(change)
        val after = graph.settings.settings.first()
        if (before.location != after.location) graph.syncQuietly(force = true)   // a new place needs a new forecast
    }

    /** Saves the secret iCal link (encrypted) and fetches the calendar with it. */
    fun setCalendarUrl(url: String?) = viewModelScope.launch {
        graph.secrets.setCalendarUrl(url)
        if (url.isNullOrBlank()) graph.reload() else graph.syncQuietly(force = true)
    }

    /** Saves what a setup QR code holds: the calendar link (encrypted), the location, or both. */
    fun applySetup(p: com.madroid.clockwall.setup.SetupPayload) = viewModelScope.launch {
        p.calendarUrl?.let { graph.secrets.setCalendarUrl(it) }
        p.location?.let { loc -> graph.settings.update { it.copy(location = loc) } }
        graph.syncQuietly(force = true)
    }

    fun finishSetup() = viewModelScope.launch { graph.settings.update { it.copy(setupDone = true) } }

    /** Night mode for 10 seconds, to try it out. */
    fun previewNight() = viewModelScope.launch {
        preview.value = true
        delay(10_000)
        preview.value = false
    }
}
