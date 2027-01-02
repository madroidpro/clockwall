package com.madroid.clockwall.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.madroid.clockwall.model.CountdownMode
import com.madroid.clockwall.model.Layout
import com.madroid.clockwall.model.Location
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

/** How the built-in scenes behave: one scene that follows the sun, or rotate through them. */
enum class SceneMode(val key: String) { SUN("sun"), ROTATE("rotate") }

/** How ClockWall runs on the tablet. Home screen and Kiosk arrive in phase 4. */
enum class DisplayMode(val key: String) { APP("app"), HOME("home"), KIOSK("kiosk") }

/** Morning 8 am, afternoon 1 pm, evening 8 pm, night 9:30 pm. */
val DEFAULT_SLOTS = listOf(8 * 60, 13 * 60, 20 * 60, 21 * 60 + 30)

val APPEARANCES = listOf("auto", "system", "light", "dark")

/** The meal plan's meals until Settings changes them: Snacks is off. */
val DEFAULT_MEAL_SLOTS = setOf(com.madroid.clockwall.meals.Slot.BREAKFAST, com.madroid.clockwall.meals.Slot.LUNCH, com.madroid.clockwall.meals.Slot.DINNER)

/** Every setting, with the web version's defaults. */
data class WallSettings(
    val layout: Layout = Layout.A,
    val h24: Boolean = false,
    val showEvents: Boolean = true,
    val showWeather: Boolean = true,
    val showRain: Boolean = true,
    val showAq: Boolean = true,
    val showTodos: Boolean = true,
    val showBattery: Boolean = true,
    val countdownMode: CountdownMode = CountdownMode.MARK,
    val sceneMode: SceneMode = SceneMode.SUN,
    /** "daily", or a scene number: 0, 1, 3, 4 or 5. */
    val scenePick: String = "daily",
    val intervalMs: Long = 120_000,
    val nightOn: Boolean = true,
    val nightFrom: Int = 22,
    val nightTo: Int = 6,
    val location: Location? = null,
    /** The photo folder the user picked, as a Storage Access Framework tree URI. */
    val photoFolder: String? = null,
    val keepScreenOn: Boolean = true,
    val displayMode: DisplayMode = DisplayMode.APP,
    /** To-do ticks: lower-cased item text to the time it was ticked. Kept on this tablet only. */
    val ticks: Map<String, Long> = emptyMap(),
    /** First-run setup has been finished (or skipped through). */
    val setupDone: Boolean = false,
    /** A colour per person: each has their own calendar (its secret link is in [SecretStore]). */
    val people: List<PersonEntry> = emptyList(),
    /** "Alex: haircut" in the family calendar shows as Alex's. */
    val matchNames: Boolean = true,
    /** Android only: a left-to-right swipe on the wall opens the month calendar. */
    val swipeCalendar: Boolean = true,
    /** Healthcare (Android only): the next or due dose on the wall, the reminder card at dose time, and its chime. */
    val healthOnWall: Boolean = true,
    val healthReminder: Boolean = true,
    val healthChime: Boolean = true,
    /** Shows "Sam · 1 pm dose" on the wall instead of the medicine, for visitors. */
    val healthHideNames: Boolean = false,
    /** Calendar events whose title starts with 💊 become doses. */
    val healthFromCalendar: Boolean = true,
    /** The quick-pick times for Morning, Afternoon, Evening and Night, in minutes after midnight. */
    val healthSlots: List<Int> = DEFAULT_SLOTS,
    /** Meal plan (Android only): the next meal on the wall, which meals the plan has, Monday first, 🍽 events, Kiosk edits. */
    val mealsOnWall: Boolean = true,
    val mealSlots: Set<com.madroid.clockwall.meals.Slot> = DEFAULT_MEAL_SLOTS,
    val mealsMondayFirst: Boolean = true,
    val mealsFromCalendar: Boolean = true,
    val mealsKioskEdit: Boolean = true,
    /** Food balance: the dish list ("" follows the location), the groups on the plan, and Fill the gaps leaning. */
    val mealCuisine: String = "",
    /** How Settings and the pages look: "auto" (light by day, dark in the night hours), "system", "light" or "dark". */
    val appearance: String = "auto",
    val mealGroups: Boolean = true,
    val mealLean: Boolean = true,
) {
    companion object {
        val INTERVALS = listOf(15_000L, 30_000L, 60_000L, 120_000L, 300_000L, 600_000L, 1_800_000L, 3_600_000L)
        val SCENE_PICKS = listOf("daily", "0", "1", "3", "4", "5")
    }
}

/** A person on the wall: [id] is letters and digits, [color] a place in People.COLORS. */
data class PersonEntry(val id: String, val name: String, val color: Int)

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** Settings in DataStore (Preferences). Values out of range fall back to the defaults, as in the web version. */
class SettingsStore(private val context: Context) {
    private object K {
        val layout = stringPreferencesKey("layout")
        val h24 = booleanPreferencesKey("h24")
        val showEvents = booleanPreferencesKey("showEvents")
        val showWeather = booleanPreferencesKey("showWeather")
        val showRain = booleanPreferencesKey("showRain")
        val showAq = booleanPreferencesKey("showAq")
        val showTodos = booleanPreferencesKey("showTodos")
        val showBattery = booleanPreferencesKey("showBattery")
        val cdMode = stringPreferencesKey("cdMode")
        val sceneMode = stringPreferencesKey("sceneMode")
        val scenePick = stringPreferencesKey("scenePick")
        val interval = stringPreferencesKey("interval")
        val nightOn = booleanPreferencesKey("nightOn")
        val nFrom = intPreferencesKey("nFrom")
        val nTo = intPreferencesKey("nTo")
        val location = stringPreferencesKey("location")
        val photoFolder = stringPreferencesKey("photoFolder")
        val keepScreenOn = booleanPreferencesKey("keepScreenOn")
        val displayMode = stringPreferencesKey("displayMode")
        val ticks = stringPreferencesKey("todoTicks")
        val setupDone = booleanPreferencesKey("setupDone")
        val people = stringPreferencesKey("people")
        val matchNames = booleanPreferencesKey("matchNames")
        val swipeCalendar = booleanPreferencesKey("swipeCalendar")
        val healthOnWall = booleanPreferencesKey("healthOnWall")
        val healthReminder = booleanPreferencesKey("healthReminder")
        val healthChime = booleanPreferencesKey("healthChime")
        val healthHideNames = booleanPreferencesKey("healthHideNames")
        val healthFromCalendar = booleanPreferencesKey("healthFromCalendar")
        val healthSlots = stringPreferencesKey("healthSlots")
        val mealsOnWall = booleanPreferencesKey("mealsOnWall")
        val mealSlots = stringPreferencesKey("mealSlots")
        val mealsMondayFirst = booleanPreferencesKey("mealsMondayFirst")
        val mealsFromCalendar = booleanPreferencesKey("mealsFromCalendar")
        val mealsKioskEdit = booleanPreferencesKey("mealsKioskEdit")
        val mealCuisine = stringPreferencesKey("mealCuisine")
        val appearance = stringPreferencesKey("appearance")
        val mealGroups = booleanPreferencesKey("mealGroups")
        val mealLean = booleanPreferencesKey("mealLean")
    }

    val settings: Flow<WallSettings> = context.settingsStore.data.map { readFrom(it) }

    suspend fun update(change: (WallSettings) -> WallSettings) {
        context.settingsStore.edit { p ->
            val cur = readFrom(p)
            val s = change(cur)
            p[K.layout] = s.layout.letter.toString()
            p[K.h24] = s.h24
            p[K.showEvents] = s.showEvents
            p[K.showWeather] = s.showWeather
            p[K.showRain] = s.showRain
            p[K.showAq] = s.showAq
            p[K.showTodos] = s.showTodos
            p[K.showBattery] = s.showBattery
            p[K.cdMode] = s.countdownMode.key
            p[K.sceneMode] = s.sceneMode.key
            p[K.scenePick] = s.scenePick
            p[K.interval] = s.intervalMs.toString()
            p[K.nightOn] = s.nightOn
            p[K.nFrom] = s.nightFrom
            p[K.nTo] = s.nightTo
            if (s.location != null) p[K.location] = formatLocation(s.location) else p.remove(K.location)
            if (s.photoFolder != null) p[K.photoFolder] = s.photoFolder else p.remove(K.photoFolder)
            p[K.keepScreenOn] = s.keepScreenOn
            p[K.displayMode] = s.displayMode.key
            p[K.ticks] = JsonObject(s.ticks.mapValues { JsonPrimitive(it.value) }).toString()
            p[K.setupDone] = s.setupDone
            p[K.people] = formatPeople(s.people)
            p[K.matchNames] = s.matchNames
            p[K.swipeCalendar] = s.swipeCalendar
            p[K.healthOnWall] = s.healthOnWall
            p[K.healthReminder] = s.healthReminder
            p[K.healthChime] = s.healthChime
            p[K.healthHideNames] = s.healthHideNames
            p[K.healthFromCalendar] = s.healthFromCalendar
            p[K.healthSlots] = s.healthSlots.joinToString(",")
            p[K.mealsOnWall] = s.mealsOnWall
            p[K.mealSlots] = s.mealSlots.joinToString(",") { it.key }
            p[K.mealsMondayFirst] = s.mealsMondayFirst
            p[K.mealsFromCalendar] = s.mealsFromCalendar
            p[K.mealsKioskEdit] = s.mealsKioskEdit
            p[K.mealCuisine] = s.mealCuisine
            p[K.appearance] = s.appearance
            p[K.mealGroups] = s.mealGroups
            p[K.mealLean] = s.mealLean
        }
    }

    private fun readFrom(p: Preferences): WallSettings {
        val d = WallSettings()
        return WallSettings(
            layout = Layout.fromLetter(p[K.layout]?.singleOrNull()),
            h24 = p[K.h24] ?: d.h24,
            showEvents = p[K.showEvents] ?: d.showEvents,
            showWeather = p[K.showWeather] ?: d.showWeather,
            showRain = p[K.showRain] ?: d.showRain,
            showAq = p[K.showAq] ?: d.showAq,
            showTodos = p[K.showTodos] ?: d.showTodos,
            showBattery = p[K.showBattery] ?: d.showBattery,
            countdownMode = CountdownMode.fromKey(p[K.cdMode]),
            sceneMode = SceneMode.entries.firstOrNull { it.key == p[K.sceneMode] } ?: d.sceneMode,
            scenePick = p[K.scenePick]?.takeIf { it in WallSettings.SCENE_PICKS } ?: d.scenePick,
            intervalMs = p[K.interval]?.toLongOrNull()?.takeIf { it in WallSettings.INTERVALS } ?: d.intervalMs,
            nightOn = p[K.nightOn] ?: d.nightOn,
            nightFrom = p[K.nFrom]?.takeIf { it in 0..23 } ?: d.nightFrom,
            nightTo = p[K.nTo]?.takeIf { it in 0..23 } ?: d.nightTo,
            location = p[K.location]?.let(::parseLocation),
            photoFolder = p[K.photoFolder],
            keepScreenOn = p[K.keepScreenOn] ?: d.keepScreenOn,
            displayMode = DisplayMode.entries.firstOrNull { it.key == p[K.displayMode] } ?: d.displayMode,
            ticks = p[K.ticks]?.let(::parseTicks) ?: emptyMap(),
            setupDone = p[K.setupDone] ?: false,
            people = p[K.people]?.let(::parsePeople) ?: emptyList(),
            matchNames = p[K.matchNames] ?: d.matchNames,
            swipeCalendar = p[K.swipeCalendar] ?: d.swipeCalendar,
            healthOnWall = p[K.healthOnWall] ?: d.healthOnWall,
            healthReminder = p[K.healthReminder] ?: d.healthReminder,
            healthChime = p[K.healthChime] ?: d.healthChime,
            healthHideNames = p[K.healthHideNames] ?: d.healthHideNames,
            healthFromCalendar = p[K.healthFromCalendar] ?: d.healthFromCalendar,
            healthSlots = p[K.healthSlots]?.let(::parseSlots) ?: d.healthSlots,
            mealsOnWall = p[K.mealsOnWall] ?: d.mealsOnWall,
            mealSlots = p[K.mealSlots]?.let(::parseMealSlots) ?: d.mealSlots,
            mealsMondayFirst = p[K.mealsMondayFirst] ?: d.mealsMondayFirst,
            mealsFromCalendar = p[K.mealsFromCalendar] ?: d.mealsFromCalendar,
            mealsKioskEdit = p[K.mealsKioskEdit] ?: d.mealsKioskEdit,
            mealCuisine = p[K.mealCuisine]?.takeIf { com.madroid.clockwall.meals.Cuisine.of(it) != null } ?: d.mealCuisine,
            mealGroups = p[K.mealGroups] ?: d.mealGroups,
            appearance = p[K.appearance]?.takeIf { it in APPEARANCES } ?: d.appearance,
            mealLean = p[K.mealLean] ?: d.mealLean,
        )
    }

    companion object {
        /** "12.9716, 77.5946, Bengaluru", the weather-location.txt format. */
        fun parseLocation(s: String): Location? {
            val parts = s.split(",").map { it.trim() }
            if (parts.size < 2) return null
            val lat = parts[0].toDoubleOrNull() ?: return null
            val lon = parts[1].toDoubleOrNull() ?: return null
            if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
            val place = parts.drop(2).joinToString(", ").replace(Regex("[\"\\\\]"), "").trim()
            return Location(lat, lon, place)
        }

        fun formatLocation(l: Location): String = "${l.latitude}, ${l.longitude}, ${l.place}"

        private val ID = Regex("[A-Za-z0-9]{1,32}")

        /** "breakfast,lunch,dinner" as slots; at least one, else the default three. */
        fun parseMealSlots(s: String): Set<com.madroid.clockwall.meals.Slot> =
            s.split(",").mapNotNull { com.madroid.clockwall.meals.Slot.of(it.trim()) }.toSet().ifEmpty { DEFAULT_MEAL_SLOTS }

        fun parseSlots(s: String): List<Int>? =
            s.split(",").mapNotNull { it.trim().toIntOrNull()?.takeIf { m -> m in 0 until 24 * 60 } }.takeIf { it.size == 4 }

        fun formatPeople(people: List<PersonEntry>): String = JsonArray(people.map {
            JsonObject(mapOf("id" to JsonPrimitive(it.id), "name" to JsonPrimitive(it.name), "color" to JsonPrimitive(it.color)))
        }).toString()

        /**
         * The people a setup code brings, in its order, replacing [before]. Someone already here (same name, any case)
         * keeps their id and colour; newcomers get the first colour nobody has.
         */
        fun peopleFromSetup(before: List<PersonEntry>, names: List<String>, newId: () -> String): List<PersonEntry> {
            val out = mutableListOf<PersonEntry>()
            for (n in names.take(com.madroid.clockwall.people.People.MAX)) {
                val old = before.firstOrNull { b -> b.name.equals(n, ignoreCase = true) && out.none { it.id == b.id } }
                val color = old?.color ?: run {
                    val used = out.map { it.color }.toSet() + before.filter { b -> names.any { it.equals(b.name, ignoreCase = true) } }.map { it.color }
                    com.madroid.clockwall.people.People.COLORS.indices.firstOrNull { it !in used } ?: 0
                }
                out += PersonEntry(old?.id ?: newId(), n, color)
            }
            return out
        }

        fun parsePeople(s: String): List<PersonEntry> = runCatching {
            Json.parseToJsonElement(s).jsonArray.mapNotNull { e ->
                val o = e.jsonObject
                val id = o["id"]?.jsonPrimitive?.contentOrNull?.takeIf { ID.matches(it) } ?: return@mapNotNull null
                val name = o["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                val color = o["color"]?.jsonPrimitive?.intOrNull?.takeIf { it in com.madroid.clockwall.people.People.COLORS.indices } ?: 0
                PersonEntry(id, name, color)
            }.distinctBy { it.id }.take(com.madroid.clockwall.people.People.MAX)
        }.getOrDefault(emptyList())

        private fun parseTicks(s: String): Map<String, Long> = runCatching {
            Json.parseToJsonElement(s).jsonObject.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.longOrNull?.let { k to it } }.toMap()
        }.getOrDefault(emptyMap())
    }
}
