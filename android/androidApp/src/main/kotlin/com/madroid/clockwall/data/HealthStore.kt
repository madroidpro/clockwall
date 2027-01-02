package com.madroid.clockwall.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.madroid.clockwall.health.DayRule
import com.madroid.clockwall.health.Food
import com.madroid.clockwall.health.Health
import com.madroid.clockwall.health.Mark
import com.madroid.clockwall.health.Medicine
import com.madroid.clockwall.health.Tick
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
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** The medicine list and the doses ticked off. Health data: kept on this tablet only, never in backups or logs. */
data class HealthData(val medicines: List<Medicine> = emptyList(), val ticks: Map<String, Tick> = emptyMap())

interface HealthStore {
    val data: Flow<HealthData>
    suspend fun saveMedicine(m: Medicine)
    suspend fun removeMedicine(id: String)
    /** Ticks a dose ([mark] null clears it). A taken dose uses up its amount from the medicine's supply. */
    suspend fun tick(key: String, mark: Mark?, now: Long)
}

private val Context.healthStore: DataStore<Preferences> by preferencesDataStore(name = "health")

class DataStoreHealthStore(private val context: Context) : HealthStore {
    private object K {
        val medicines = stringPreferencesKey("medicines")
        val ticks = stringPreferencesKey("ticks")
    }

    override val data: Flow<HealthData> = context.healthStore.data.map { p ->
        HealthData(p[K.medicines]?.let(HealthJson::parseMedicines) ?: emptyList(), p[K.ticks]?.let(HealthJson::parseTicks) ?: emptyMap())
    }

    override suspend fun saveMedicine(m: Medicine) {
        context.healthStore.edit { p ->
            val list = p[K.medicines]?.let(HealthJson::parseMedicines) ?: emptyList()
            p[K.medicines] = HealthJson.formatMedicines(if (list.any { it.id == m.id }) list.map { if (it.id == m.id) m else it } else list + m)
        }
    }

    override suspend fun removeMedicine(id: String) {
        context.healthStore.edit { p ->
            val list = p[K.medicines]?.let(HealthJson::parseMedicines) ?: emptyList()
            p[K.medicines] = HealthJson.formatMedicines(list.filterNot { it.id == id })
            val ticks = p[K.ticks]?.let(HealthJson::parseTicks) ?: emptyMap()
            p[K.ticks] = HealthJson.formatTicks(ticks.filterKeys { !it.startsWith("med|$id|") })
        }
    }

    override suspend fun tick(key: String, mark: Mark?, now: Long) {
        context.healthStore.edit { p ->
            val ticks = Health.prune(p[K.ticks]?.let(HealthJson::parseTicks) ?: emptyMap(), now).toMutableMap()
            val meds = p[K.medicines]?.let(HealthJson::parseMedicines) ?: emptyList()
            val (next, changed) = HealthJson.applyTick(meds, ticks, key, mark, now)
            p[K.ticks] = HealthJson.formatTicks(next)
            if (changed != meds) p[K.medicines] = HealthJson.formatMedicines(changed)
        }
    }
}

/** For tests and previews. */
class InMemoryHealthStore(start: HealthData = HealthData()) : HealthStore {
    private val state = MutableStateFlow(start)
    override val data: Flow<HealthData> = state
    override suspend fun saveMedicine(m: Medicine) = state.update { d ->
        d.copy(medicines = if (d.medicines.any { it.id == m.id }) d.medicines.map { if (it.id == m.id) m else it } else d.medicines + m)
    }
    override suspend fun removeMedicine(id: String) = state.update { d -> d.copy(medicines = d.medicines.filterNot { it.id == id }) }
    override suspend fun tick(key: String, mark: Mark?, now: Long) = state.update { d ->
        val (t, m) = HealthJson.applyTick(d.medicines, d.ticks, key, mark, now); d.copy(medicines = m, ticks = t)
    }
    suspend fun current() = state.first()
}

object HealthJson {
    private val ID = Regex("[A-Za-z0-9]{1,32}")

    /** The new ticks, and the medicines with their supply moved by the change (taken uses one dose up; untaken gives it back). */
    fun applyTick(meds: List<Medicine>, ticks: Map<String, Tick>, key: String, mark: Mark?, now: Long): Pair<Map<String, Tick>, List<Medicine>> {
        val was = ticks[key]?.mark
        val next = ticks.toMutableMap()
        if (mark == null) next.remove(key) else next[key] = Tick(mark, now)
        val id = key.split("|").takeIf { it.size == 4 && it[0] == "med" }?.get(1)
        val delta = (if (was == Mark.TAKEN) 1 else 0) - (if (mark == Mark.TAKEN) 1 else 0)
        val changed = if (id == null || delta == 0) meds else meds.map { m ->
            if (m.id != id || m.supply == null) m else m.copy(supply = maxOf(0.0, m.supply!! + delta * (Health.amount(m.dose) ?: 1.0)))
        }
        return next to changed
    }

    fun formatMedicines(list: List<Medicine>): String = JsonArray(list.map { m ->
        JsonObject(buildMap {
            put("id", JsonPrimitive(m.id)); put("name", JsonPrimitive(m.name)); put("dose", JsonPrimitive(m.dose)); put("who", JsonPrimitive(m.who))
            put("times", JsonArray(m.times.map { JsonPrimitive(it) })); put("food", JsonPrimitive(m.food.key)); put("rule", JsonPrimitive(m.rule.key))
            put("weekdays", JsonArray(m.weekdays.sorted().map { JsonPrimitive(it) })); put("start", JsonPrimitive(m.start.toString()))
            m.end?.let { put("end", JsonPrimitive(it.toString())) }
            if (m.note.isNotEmpty()) put("note", JsonPrimitive(m.note))
            m.supply?.let { put("supply", JsonPrimitive(it)) }
            put("warn", JsonPrimitive(m.warnDays))
        })
    }).toString()

    fun parseMedicines(s: String): List<Medicine> = runCatching {
        Json.parseToJsonElement(s).jsonArray.mapNotNull { e ->
            runCatching {
                val o = e.jsonObject
                fun str(k: String) = o[k]?.jsonPrimitive?.contentOrNull
                val id = str("id")?.takeIf { ID.matches(it) } ?: return@runCatching null
                val name = str("name")?.trim()?.takeIf { it.isNotEmpty() } ?: return@runCatching null
                val times = o["times"]?.jsonArray?.mapNotNull { it.jsonPrimitive.intOrNull?.takeIf { m -> m in 0 until 24 * 60 } }.orEmpty()
                if (times.isEmpty()) return@runCatching null
                Medicine(
                    id, name.take(60), str("dose").orEmpty().take(30), str("who").orEmpty().take(30), times.distinct().sorted(),
                    Food.of(str("food")), DayRule.of(str("rule")),
                    o["weekdays"]?.jsonArray?.mapNotNull { it.jsonPrimitive.intOrNull?.takeIf { d -> d in 0..6 } }.orEmpty().toSet(),
                    LocalDate.parse(str("start")!!), str("end")?.let { LocalDate.parse(it) }, str("note").orEmpty().take(80),
                    o["supply"]?.jsonPrimitive?.doubleOrNull?.takeIf { it >= 0 }, o["warn"]?.jsonPrimitive?.intOrNull?.coerceIn(0, 60) ?: 3,
                )
            }.getOrNull()
        }.distinctBy { it.id }
    }.getOrDefault(emptyList())

    fun formatTicks(t: Map<String, Tick>): String = JsonObject(t.mapValues { (_, v) ->
        JsonArray(listOf(JsonPrimitive(v.mark.key), JsonPrimitive(v.at)))
    }).toString()

    fun parseTicks(s: String): Map<String, Tick> = runCatching {
        Json.parseToJsonElement(s).jsonObject.mapNotNull { (k, v) ->
            val a = (v as? JsonArray) ?: return@mapNotNull null
            val mark = Mark.of(a.getOrNull(0)?.jsonPrimitive?.contentOrNull) ?: return@mapNotNull null
            val at = a.getOrNull(1)?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
            k to Tick(mark, at)
        }.toMap()
    }.getOrDefault(emptyMap())
}
