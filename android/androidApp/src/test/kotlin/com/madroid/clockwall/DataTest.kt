package com.madroid.clockwall

import android.content.Intent
import android.os.BatteryManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.madroid.clockwall.data.FileCache
import com.madroid.clockwall.data.SettingsStore
import com.madroid.clockwall.system.BatteryMonitor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.nio.file.Files

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class DataTest {
    @Test fun cacheKeepsTextAndDownloadTime() = runBlocking {
        val dir = Files.createTempDirectory("cache").toFile()
        val cache = FileCache(dir)
        assertNull(cache.read("calendar.ics"))
        cache.write("calendar.ics", "BEGIN:VCALENDAR\nÄ ✓\nEND:VCALENDAR", 1_772_000_000_000)
        val got = cache.read("calendar.ics")!!
        assertEquals("BEGIN:VCALENDAR\nÄ ✓\nEND:VCALENDAR", got.text)
        assertEquals(1_772_000_000_000, got.savedAt)
        cache.write("calendar.ics", "second", 1_772_000_060_000)
        assertEquals("second", cache.read("calendar.ics")!!.text)
        assertEquals(listOf("calendar.ics"), dir.list()!!.toList())   // no temporary file left behind
        dir.deleteRecursively(); Unit
    }

    @Test fun batteryWords() {
        fun intent(level: Int, status: Int, plugged: Int) = Intent(Intent.ACTION_BATTERY_CHANGED)
            .putExtra(BatteryManager.EXTRA_LEVEL, level).putExtra(BatteryManager.EXTRA_SCALE, 100)
            .putExtra(BatteryManager.EXTRA_STATUS, status).putExtra(BatteryManager.EXTRA_PLUGGED, plugged)
        assertEquals("Charging", BatteryMonitor.read(intent(40, BatteryManager.BATTERY_STATUS_CHARGING, BatteryManager.BATTERY_PLUGGED_AC))!!.stateText)
        assertEquals("Plugged in", BatteryMonitor.read(intent(100, BatteryManager.BATTERY_STATUS_FULL, BatteryManager.BATTERY_PLUGGED_AC))!!.stateText)
        val away = BatteryMonitor.read(intent(17, BatteryManager.BATTERY_STATUS_DISCHARGING, 0))!!
        assertEquals("On battery", away.stateText)
        assertEquals(17, away.percent)
        assertEquals("On battery", BatteryMonitor.read(intent(50, BatteryManager.BATTERY_STATUS_CHARGING, 0))!!.stateText)
        assertNull(BatteryMonitor.read(Intent(Intent.ACTION_BATTERY_CHANGED)))
    }

    @Test fun locationIsTypedAsLatLonPlace() {
        val loc = SettingsStore.parseLocation(" 12.9716 , 77.5946 , Bengaluru ")!!
        assertEquals(12.9716, loc.latitude, 0.0)
        assertEquals(77.5946, loc.longitude, 0.0)
        assertEquals("Bengaluru", loc.place)
        assertNull(SettingsStore.parseLocation("95, 10, Nowhere"))
        assertNull(SettingsStore.parseLocation("Bengaluru"))
        assertEquals(loc, SettingsStore.parseLocation(SettingsStore.formatLocation(loc)))
    }

}
