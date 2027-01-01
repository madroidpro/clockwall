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
) {
    /** Events in the calendar file, as the web version counts them for Settings. */
    val fileEvents: Int get() = ics?.split("BEGIN:VEVENT")?.size?.minus(1) ?: 0
}

/** Reads the cached downloads into a [WallData] and re-reads them after each sync. */
class WallDataSource(private val cache: DataCache, private val place: () -> String) {
    private val _data = MutableStateFlow(WallData())
    val data: StateFlow<WallData> = _data

    suspend fun reload() {
        val cal = cache.read(WallRepository.CALENDAR)
        val wx = cache.read(WallRepository.WEATHER)
        val air = cache.read(WallRepository.AIR)
        _data.value = WallData(
            ics = cal?.text,
            calendarUpdated = cal?.savedAt,
            weather = wx?.let { f -> Forecast.parse(f.text)?.let { WeatherData(it, f.savedAt, place()) } },
            air = air?.let { AirData.parse(it.text) },
            airUpdated = air?.savedAt,
        )
    }
}
