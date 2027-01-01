package com.madroid.clockwall.data

import com.madroid.clockwall.air.AirData
import com.madroid.clockwall.repo.DataCache
import com.madroid.clockwall.repo.WallRepository
import com.madroid.clockwall.weather.Forecast
import com.madroid.clockwall.weather.WeatherData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The downloaded data the wall shows, as last read from the cache. */
data class WallData(
    val ics: String? = null,
    val calendarUpdated: Long? = null,
    val weather: WeatherData? = null,
    val air: AirData? = null,
    val airUpdated: Long? = null,
    /** Each person's calendar by their id, and when it was downloaded. */
    val personIcs: Map<String, String> = emptyMap(),
    val personUpdated: Map<String, Long> = emptyMap(),
) {
    /** Events in the calendar files, as the web version counts them for Settings. */
    val fileEvents: Int get() = (listOfNotNull(ics) + personIcs.values).sumOf { it.split("BEGIN:VEVENT").size - 1 }
}

/** Reads the cached downloads into a [WallData] and re-reads them after each sync. */
class WallDataSource(
    private val cache: DataCache,
    private val place: () -> String,
    private val personIds: suspend () -> List<String> = { emptyList() },
) {
    private val _data = MutableStateFlow(WallData())
    val data: StateFlow<WallData> = _data

    suspend fun reload() {
        val cal = cache.read(WallRepository.CALENDAR)
        val wx = cache.read(WallRepository.WEATHER)
        val air = cache.read(WallRepository.AIR)
        val ppl = personIds().mapNotNull { id -> cache.read(WallRepository.personFile(id))?.let { id to it } }
        _data.value = WallData(
            personIcs = ppl.associate { it.first to it.second.text },
            personUpdated = ppl.associate { it.first to it.second.savedAt },
            ics = cal?.text,
            calendarUpdated = cal?.savedAt,
            weather = wx?.let { f -> Forecast.parse(f.text)?.let { WeatherData(it, f.savedAt, place()) } },
            air = air?.let { AirData.parse(it.text) },
            airUpdated = air?.savedAt,
        )
    }
}
