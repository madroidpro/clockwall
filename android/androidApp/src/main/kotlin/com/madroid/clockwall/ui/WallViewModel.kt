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
    private var calKey: List<Any?>? = null
    private var calValue = CalendarData.EMPTY

    private fun calendarFor(data: WallData, settings: WallSettings, now: Long, clock: WallClock): CalendarData {
        val people = settings.people.map { data.personIcs[it.id] }
        val names = settings.people.map { it.name }
        val key = listOf(data.ics, people, names, settings.matchNames, now / (5 * MINUTE_MS))
        if (key != calKey) {
            calValue = if (data.ics == null && people.all { it == null }) CalendarData.EMPTY
            else runCatching { CalendarData.from(data.ics, people, names, settings.matchNames, now, clock) }.getOrNull() ?: CalendarData.EMPTY
            calKey = key
        }
        return calValue
    }

    private var srcValue: com.madroid.clockwall.events.CalendarSource? = null

    /** The whole calendar files, for the month view; the same object while nothing changes, so months stay remembered. */
    private fun sourceFor(data: WallData, settings: WallSettings): com.madroid.clockwall.events.CalendarSource? {
        val next = com.madroid.clockwall.events.CalendarSource(data.ics, settings.people.map { data.personIcs[it.id] }, settings.people.map { it.name }, settings.matchNames)
        if (next.isEmpty) return null
        if (next != srcValue) srcValue = next
        return srcValue
    }

    private data class Inputs(
        val settings: WallSettings, val data: WallData, val hasUrl: Boolean, val personLinks: Set<String>,
        val health: com.madroid.clockwall.data.HealthData,
        val meals: com.madroid.clockwall.data.MealData,
    )

    private val inputs = combine(graph.settings.settings, graph.data.data, graph.secrets.hasCalendarUrl, graph.secrets.personUrlIds, combine(graph.health.data, graph.meals.data) { h, m -> h to m }) { s, d, u, p, (h, m) ->
        Inputs(s, d, u, p, h, m)
    }

    /** Healthcare's reminder: up at dose time and after "remind me in 10 minutes", until it's closed or all ticked. */
    private val healthAlert = MutableStateFlow(false)
    private val last = combine(graph.lastSync, healthAlert) { l, a -> l to a }

    val state: StateFlow<WallState?> = combine(inputs, graph.battery.state, ticker, preview, last) { inp, batt, now, prev, (last, alert) ->
        val zone = TimeZoneContext.System.currentTimeZone()   // follows the tablet if its time zone changes
        val cal = calendarFor(inp.data, inp.settings, now, WallClock(zone))
        WallStateFactory.build(now, zone, inp.settings, inp.data, cal, batt, prev, inp.hasUrl, last, inp.personLinks, inp.health, alert, inp.meals)
            .copy(source = sourceFor(inp.data, inp.settings))
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch {
            graph.reload()
            while (true) {
                graph.syncQuietly(force = false)
                delay(5 * MINUTE_MS)
            }
        }
        // Healthcare: at each dose time, put the reminder up and chime once (both can be turned off in Settings).
        viewModelScope.launch {
            var seen = System.currentTimeMillis()      // doses before the app started don't ring now
            state.collect { st ->
                if (st == null) return@collect
                val fresh = st.health.due.filter { it.dose.time > seen && it.dose.time <= st.now }
                val snoozed = snoozeUntil?.let { st.now >= it && st.health.due.isNotEmpty() } == true
                if (fresh.isNotEmpty() || snoozed) {
                    seen = maxOf(seen, fresh.maxOfOrNull { it.dose.time } ?: seen)
                    snoozeUntil = null
                    if (st.settings.healthReminder) {
                        healthAlert.value = true
                        if (st.settings.healthChime) graph.healthChime.play()
                    }
                }
                if (healthAlert.value && st.health.due.isEmpty()) healthAlert.value = false
            }
        }
        // Forget ticks for to-do items that were removed from the calendar, once the calendar has loaded.
        viewModelScope.launch {
            state.collect { st ->
                if (st != null && st.todo.ticksChanged) graph.settings.update { it.copy(ticks = st.todo.ticks) }
            }
        }
    }

    private var snoozeUntil: Long? = null

    fun tickDose(key: String, mark: com.madroid.clockwall.health.Mark?) = viewModelScope.launch {
        graph.health.tick(key, mark, System.currentTimeMillis())
    }

    fun saveMedicine(m: com.madroid.clockwall.health.Medicine) = viewModelScope.launch { graph.health.saveMedicine(m) }

    fun removeMedicine(id: String) = viewModelScope.launch { graph.health.removeMedicine(id) }

    /** Closes the reminder; with [snooze], it comes back in 10 minutes if a dose is still due. */
    // ---------- Meal plan ----------
    private fun today() = WallClock(TimeZoneContext.System.currentTimeZone()).parts(System.currentTimeMillis()).date

    /** Sets (or with [meal] null clears) one meal: for [date], or every week on [weekday]. */
    fun setMeal(slot: com.madroid.clockwall.meals.Slot, meal: com.madroid.clockwall.meals.Meal?, date: kotlinx.datetime.LocalDate?, weekday: Int?) =
        viewModelScope.launch { graph.meals.set(slot, meal, date, weekday, today()) }

    fun addMeals(entries: List<com.madroid.clockwall.meals.Entry>) = viewModelScope.launch { graph.meals.addAll(entries, today()) }

    fun saveDish(old: String?, dish: com.madroid.clockwall.meals.Dish) = viewModelScope.launch { graph.meals.saveDish(old, dish) }

    fun closeHealthAlert(snooze: Boolean) {
        healthAlert.value = false
        snoozeUntil = if (snooze) System.currentTimeMillis() + 10 * MINUTE_MS else null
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
        if (p.people.isNotEmpty()) {
            // The code's people replace the saved ones; someone already here by name keeps their id and colour.
            val before = graph.settings.settings.first().people
            val kept = com.madroid.clockwall.data.SettingsStore.peopleFromSetup(before, p.people.map { it.name }, ::newPersonId)
            kept.forEachIndexed { i, e -> graph.secrets.setPersonUrl(e.id, p.people[i].calendarUrl) }
            graph.settings.update { it.copy(people = kept) }
            for (gone in before.filter { b -> kept.none { it.id == b.id } }) graph.forgetPerson(gone.id)
        }
        graph.syncQuietly(force = true)
    }

    /** Adds or changes a person. [url] null keeps their link as it is; "" removes it. */
    fun savePerson(id: String?, name: String, color: Int, url: String?) = viewModelScope.launch {
        val pid = id ?: newPersonId()
        graph.settings.update { s ->
            val entry = com.madroid.clockwall.data.PersonEntry(pid, name.trim().take(com.madroid.clockwall.setup.SetupPayload.MAX_NAME), color)
            val list = if (s.people.any { it.id == pid }) s.people.map { if (it.id == pid) entry else it } else s.people + entry
            s.copy(people = list.take(com.madroid.clockwall.people.People.MAX))
        }
        when {
            url == null -> {}
            url.isBlank() -> graph.forgetPerson(pid)       // unlinked: drop the link and the downloaded copy
            else -> graph.secrets.setPersonUrl(pid, url)
        }
        graph.syncQuietly(force = url != null && url.isNotBlank())
        graph.reload()
    }

    fun removePerson(id: String) = viewModelScope.launch {
        graph.settings.update { s -> s.copy(people = s.people.filterNot { it.id == id }) }
        graph.forgetPerson(id)
        graph.reload()
    }

    private fun newPersonId(): String {
        val chars = "abcdefghijklmnopqrstuvwxyz0123456789"
        val r = java.security.SecureRandom()
        return (1..12).map { chars[r.nextInt(chars.length)] }.joinToString("")
    }

    fun finishSetup() = viewModelScope.launch { graph.settings.update { it.copy(setupDone = true) } }

    /** Night mode for 10 seconds, to try it out. */
    fun previewNight() = viewModelScope.launch {
        preview.value = true
        delay(10_000)
        preview.value = false
    }
}
