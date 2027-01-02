package com.madroid.clockwall

import android.content.Context
import com.madroid.clockwall.data.FileCache
import com.madroid.clockwall.data.KeystoreSecretStore
import com.madroid.clockwall.data.SecretStore
import com.madroid.clockwall.data.SettingsStore
import com.madroid.clockwall.data.WallDataSource
import com.madroid.clockwall.repo.SyncReport
import com.madroid.clockwall.repo.WallRepository
import com.madroid.clockwall.repo.androidHttpClient
import com.madroid.clockwall.system.BatteryMonitor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import java.io.File

/** The app's long-lived objects, made once per process. */
class AppGraph(context: Context) {
    private val app = context.applicationContext
    val settings = SettingsStore(app)
    val secrets: SecretStore = KeystoreSecretStore(app)
    private val cache = FileCache(File(app.filesDir, "data"))
    private val logFile = File(app.filesDir, "sync-log.txt")
    @Volatile private var place = ""
    val data = WallDataSource(cache, { place }, { settings.settings.first().people.map { it.id } })
    val battery = BatteryMonitor(app)
    /** Healthcare: medicines and ticked doses, on this tablet only. */
    val health: com.madroid.clockwall.data.HealthStore = com.madroid.clockwall.data.DataStoreHealthStore(app)
    /** Healthcare's chime at dose time: the timer's sound, played once. */
    val meals: com.madroid.clockwall.data.MealStore = com.madroid.clockwall.data.DataStoreMealStore(app)
    val healthChime: com.madroid.clockwall.tools.Chime = com.madroid.clockwall.tools.AudioChime()
    /** The kiosk PIN and state, in their own store. */
    val kiosk = com.madroid.clockwall.kiosk.KioskStore(app)
    /** The kitchen timer: one for the whole app, so it keeps going on every screen and in the screen saver. */
    val timer = com.madroid.clockwall.tools.TimerController(
        scope = kotlinx.coroutines.MainScope(),
        memory = com.madroid.clockwall.tools.DataStoreTimerMemory(app),
        chime = com.madroid.clockwall.tools.AudioChime(),
        elapsed = android.os.SystemClock::elapsedRealtime,
        boot = { com.madroid.clockwall.tools.bootCount(app) },
    )

    private val repository = WallRepository(
        client = androidHttpClient(),
        cache = cache,
        now = { System.currentTimeMillis() },
        calendarUrl = { secrets.calendarUrl() },
        location = { settings.settings.first().location },
        people = { settings.settings.first().people.map { com.madroid.clockwall.repo.PersonCalendar(it.id, it.name, secrets.personUrl(it.id)) } },
    )

    /** Forgets a removed person's link and downloaded calendar. */
    suspend fun forgetPerson(id: String) {
        secrets.setPersonUrl(id, null)
        cache.delete(com.madroid.clockwall.repo.WallRepository.personFile(id))
    }

    private val _lastSync = MutableStateFlow<SyncRecord?>(readLog())
    /** The last sync that did something, as in the web version's update-log.txt. */
    val lastSync: StateFlow<SyncRecord?> = _lastSync

    /**
     * Downloads whatever is due (everything when [force]), then re-reads the cache.
     * The worker and the screen both come through here; the repository lets one sync run at a time.
     */
    suspend fun sync(force: Boolean = false): SyncReport {
        place = settings.settings.first().location?.place.orEmpty()
        val report = repository.sync(force)
        if (report.lines.isNotEmpty()) {
            val rec = SyncRecord(System.currentTimeMillis(), report.lines)
            _lastSync.value = rec
            try { logFile.writeText(rec.at.toString() + "\n" + rec.lines.joinToString("\n")) } catch (_: java.io.IOException) {}
        }
        data.reload()
        return report
    }

    /** [sync] for the screen's loops: a failed sync just waits for the next one, but cancellation still stops it. */
    suspend fun syncQuietly(force: Boolean = false) {
        try { sync(force) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) {}
    }

    suspend fun reload() {
        place = settings.settings.first().location?.place.orEmpty()
        data.reload()
    }

    private fun readLog(): SyncRecord? = runCatching {
        val lines = logFile.readLines()
        SyncRecord(lines.first().toLong(), lines.drop(1))
    }.getOrNull()
}

data class SyncRecord(val at: Long, val lines: List<String>)
