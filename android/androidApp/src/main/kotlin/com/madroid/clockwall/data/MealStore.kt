package com.madroid.clockwall.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.madroid.clockwall.meals.Dish
import com.madroid.clockwall.meals.Entry
import com.madroid.clockwall.meals.FoodGroup
import com.madroid.clockwall.meals.Kind
import com.madroid.clockwall.meals.Meal
import com.madroid.clockwall.meals.Meals
import com.madroid.clockwall.meals.Slot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The meal plan and the dishes known. Kept on this tablet only, never in backups or logs. */
data class MealData(val entries: List<Entry> = emptyList(), val dishes: List<Dish> = emptyList())

interface MealStore {
    val data: Flow<MealData>
    /** Sets a slot: [meal] null clears it. A date sets that day; a weekday sets it every week (and clears the day). */
    suspend fun set(slot: Slot, meal: Meal?, date: LocalDate?, weekday: Int?, today: LocalDate)
    /** Adds several day meals at once (Copy last week, Fill the gaps). */
    suspend fun addAll(entries: List<Entry>, today: LocalDate)
    /** Adds, renames, hides or sets the food groups of a dish. [old] is the name it had. */
    suspend fun saveDish(old: String?, dish: Dish)
}

/** The plan after a change, shared by both stores so they behave the same. */
object MealEdit {
    fun set(d: MealData, slot: Slot, meal: Meal?, date: LocalDate?, weekday: Int?, today: LocalDate): MealData {
        var e = d.entries.filterNot { it.slot == slot && ((date != null && it.date == date) || (weekday != null && it.weekday == weekday && it.date == null)) }
        if (meal != null) e = e + Entry(slot, meal.copy(fromCalendar = false, repeats = false), if (weekday != null) null else date, weekday)
        // A day turned off its repeat: an empty day entry would hide nothing, so no marker is kept.
        return d.copy(entries = Meals.prune(e, today), dishes = remember(d.dishes, meal))
    }

    fun addAll(d: MealData, add: List<Entry>, today: LocalDate): MealData {
        val keys = add.map { it.slot to it.date }.toSet()
        val e = d.entries.filterNot { it.date != null && (it.slot to it.date) in keys } + add
        return d.copy(entries = Meals.prune(e, today), dishes = add.fold(d.dishes) { acc, x -> remember(acc, x.meal) })
    }

    fun saveDish(d: MealData, old: String?, dish: Dish): MealData {
        val name = dish.name.trim().take(60)
        if (name.isEmpty()) return d
        val was = old?.trim()?.lowercase()
        val dishes = d.dishes.filterNot { it.name.lowercase() == was || it.name.lowercase() == name.lowercase() } + dish.copy(name = name, uses = 0)
        // A renamed dish is renamed on every plate it's on.
        val entries = if (was == null || was == name.lowercase()) d.entries else d.entries.map { e ->
            val items = e.meal.items
            if (e.meal.kind != Kind.DISH || items.none { it.lowercase() == was }) e
            else e.copy(meal = e.meal.copy(dish = items.joinToString(", ") { if (it.lowercase() == was) name else it }, emoji = if (items.size == 1) dish.emoji else e.meal.emoji))
        }
        return d.copy(entries = entries, dishes = dishes)
    }

    /** Each item on a new plate becomes a known dish (a hidden one comes back). */
    private fun remember(dishes: List<Dish>, meal: Meal?): List<Dish> {
        if (meal == null || meal.kind != Kind.DISH) return dishes
        var out = dishes
        for (item in meal.items) {
            val had = out.firstOrNull { it.name.equals(item, true) }
            out = if (had == null) out + Dish(item.replaceFirstChar { it.uppercase() }, Meals.emojiFor(item))
            else out.map { if (it === had) it.copy(hidden = false) else it }
        }
        return out
    }
}

private val Context.mealStore: DataStore<Preferences> by preferencesDataStore(name = "meals")

class DataStoreMealStore(private val context: Context) : MealStore {
    private val key = stringPreferencesKey("plan")
    override val data: Flow<MealData> = context.mealStore.data.map { p -> p[key]?.let(MealJson::parse) ?: MealData() }
    private suspend fun change(f: (MealData) -> MealData) {
        context.mealStore.edit { p -> p[key] = MealJson.format(f(p[key]?.let(MealJson::parse) ?: MealData())) }
    }
    override suspend fun set(slot: Slot, meal: Meal?, date: LocalDate?, weekday: Int?, today: LocalDate) = change { MealEdit.set(it, slot, meal, date, weekday, today) }
    override suspend fun addAll(entries: List<Entry>, today: LocalDate) = change { MealEdit.addAll(it, entries, today) }
    override suspend fun saveDish(old: String?, dish: Dish) = change { MealEdit.saveDish(it, old, dish) }
}

/** For tests and previews. */
class InMemoryMealStore(start: MealData = MealData()) : MealStore {
    private val state = MutableStateFlow(start)
    override val data: Flow<MealData> = state
    override suspend fun set(slot: Slot, meal: Meal?, date: LocalDate?, weekday: Int?, today: LocalDate) = state.update { MealEdit.set(it, slot, meal, date, weekday, today) }
    override suspend fun addAll(entries: List<Entry>, today: LocalDate) = state.update { MealEdit.addAll(it, entries, today) }
    override suspend fun saveDish(old: String?, dish: Dish) = state.update { MealEdit.saveDish(it, old, dish) }
    suspend fun current() = state.first()
}

object MealJson {
    private fun meal(m: Meal) = JsonObject(buildMap {
        put("dish", JsonPrimitive(m.dish)); put("emoji", JsonPrimitive(m.emoji))
        if (m.kind != Kind.DISH) put("kind", JsonPrimitive(m.kind.key))
        if (m.out.isNotEmpty()) put("out", JsonArray(m.out.sorted().map { JsonPrimitive(it) }))
        if (m.note.isNotEmpty()) put("note", JsonPrimitive(m.note))
        if (m.leftoversOf.isNotEmpty()) put("of", JsonPrimitive(m.leftoversOf))
    })

    fun format(d: MealData): String = JsonObject(mapOf(
        "entries" to JsonArray(d.entries.map { e ->
            JsonObject(buildMap {
                put("slot", JsonPrimitive(e.slot.key)); put("meal", meal(e.meal))
                e.date?.let { put("date", JsonPrimitive(it.toString())) }
                e.weekday?.let { put("weekday", JsonPrimitive(it)) }
            })
        }),
        "dishes" to JsonArray(d.dishes.map { x ->
            JsonObject(buildMap {
                put("name", JsonPrimitive(x.name)); put("emoji", JsonPrimitive(x.emoji)); if (x.hidden) put("hidden", JsonPrimitive(true))
                x.groups?.let { g -> put("groups", JsonArray(g.sortedBy { it.ordinal }.map { JsonPrimitive(it.key) })) }
            })
        }),
    )).toString()

    private fun str(o: JsonObject, k: String, max: Int = 80) = o[k]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }?.take(max)

    /** Reads what [format] wrote; anything broken is skipped rather than failing the whole plan. */
    fun parse(s: String): MealData = runCatching {
        val root = Json.parseToJsonElement(s).jsonObject
        val entries = root["entries"]?.jsonArray.orEmpty().mapNotNull { el ->
            runCatching {
                val o = el.jsonObject
                val slot = Slot.of(str(o, "slot")) ?: return@runCatching null
                val m = o["meal"]!!.jsonObject
                val dish = str(m, "dish", 60) ?: ""
                val meal = Meal(
                    dish, str(m, "emoji", 8)?.ifEmpty { null } ?: Meals.emojiFor(dish), Kind.of(str(m, "kind")),
                    m["out"]?.jsonArray.orEmpty().mapNotNull { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }.toSet(),
                    str(m, "note") ?: "", str(m, "of", 60) ?: "",
                )
                val date = str(o, "date")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                val wd = o["weekday"]?.jsonPrimitive?.intOrNull?.takeIf { it in 0..6 }
                if (date == null && wd == null) null else Entry(slot, meal, date, wd)
            }.getOrNull()
        }
        val dishes = root["dishes"]?.jsonArray.orEmpty().mapNotNull { el ->
            runCatching {
                val o = el.jsonObject
                val n = str(o, "name", 60)?.trim().orEmpty()
                val groups = (o["groups"] as? JsonArray)?.mapNotNull { FoodGroup.of(runCatching { it.jsonPrimitive.contentOrNull }.getOrNull()) }?.toSet()
                if (n.isEmpty()) null else Dish(n, str(o, "emoji", 8)?.ifEmpty { null } ?: Meals.emojiFor(n), hidden = o["hidden"]?.jsonPrimitive?.booleanOrNull == true, groups = groups)
            }.getOrNull()
        }
        MealData(entries, dishes)
    }.getOrDefault(MealData())
}

/** The dish list in use: the one picked in Settings, else from the wall's location. */
val WallSettings.cuisine: com.madroid.clockwall.meals.Cuisine
    get() = com.madroid.clockwall.meals.Cuisine.of(mealCuisine) ?: com.madroid.clockwall.meals.Cuisine.fromLocation(location?.latitude, location?.longitude)
