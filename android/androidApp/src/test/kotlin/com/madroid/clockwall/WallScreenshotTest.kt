package com.madroid.clockwall

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.madroid.clockwall.model.Layout
import com.madroid.clockwall.ui.WallState
import com.madroid.clockwall.ui.overlays.Overlay
import com.madroid.clockwall.ui.settings.Section
import com.madroid.clockwall.ui.settings.SettingsCallbacks
import com.madroid.clockwall.ui.settings.SettingsScreen
import com.madroid.clockwall.data.WallSettings
import com.madroid.clockwall.ui.wall.WallCallbacks
import com.madroid.clockwall.ui.wall.WallScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Every layout at dawn, noon, sunset and night, plus the overlays and Settings.
 * Images go to androidApp/build/outputs/roborazzi/<ratio>/.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class WallScreenshots(private val ratio: String) {
    @get:Rule val compose = createComposeRule()

    private val noCallbacks = object : WallCallbacks {
        override fun openSettings() {}
        override fun syncNow() {}
        override fun toggleTodo(key: String) {}
    }

    private fun shoot(name: String, s: WallState, overlay: Overlay? = null) {
        compose.mainClock.autoAdvance = false
        compose.setContent { WallScreen(s, null, false, noCallbacks, initialOverlay = overlay) }
        compose.mainClock.advanceTimeBy(3_000)   // past the scene's 2-second fade in
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$ratio/$name.png")
    }


    private fun layoutAt(layout: Layout, time: Demo.Time) =
        shoot("${layout.letter.uppercase()}-${time.name.lowercase()}", Demo.state(Demo.at(time.hour, time.minute), layout))

    @Test fun aDawn() = layoutAt(Layout.A, Demo.Time.DAWN)
    @Test fun aNoon() = layoutAt(Layout.A, Demo.Time.NOON)
    @Test fun aSunset() = layoutAt(Layout.A, Demo.Time.SUNSET)
    @Test fun aNight() = layoutAt(Layout.A, Demo.Time.NIGHT)
    @Test fun bDawn() = layoutAt(Layout.B, Demo.Time.DAWN)
    @Test fun bNoon() = layoutAt(Layout.B, Demo.Time.NOON)
    @Test fun bSunset() = layoutAt(Layout.B, Demo.Time.SUNSET)
    @Test fun bNight() = layoutAt(Layout.B, Demo.Time.NIGHT)
    @Test fun cDawn() = layoutAt(Layout.C, Demo.Time.DAWN)
    @Test fun cNoon() = layoutAt(Layout.C, Demo.Time.NOON)
    @Test fun cSunset() = layoutAt(Layout.C, Demo.Time.SUNSET)
    @Test fun cNight() = layoutAt(Layout.C, Demo.Time.NIGHT)
    @Test fun dDawn() = layoutAt(Layout.D, Demo.Time.DAWN)
    @Test fun dNoon() = layoutAt(Layout.D, Demo.Time.NOON)
    @Test fun dSunset() = layoutAt(Layout.D, Demo.Time.SUNSET)
    @Test fun dNight() = layoutAt(Layout.D, Demo.Time.NIGHT)
    @Test fun eDawn() = layoutAt(Layout.E, Demo.Time.DAWN)
    @Test fun eNoon() = layoutAt(Layout.E, Demo.Time.NOON)
    @Test fun eSunset() = layoutAt(Layout.E, Demo.Time.SUNSET)
    @Test fun eNight() = layoutAt(Layout.E, Demo.Time.NIGHT)
    @Test fun fDawn() = layoutAt(Layout.F, Demo.Time.DAWN)
    @Test fun fNoon() = layoutAt(Layout.F, Demo.Time.NOON)
    @Test fun fSunset() = layoutAt(Layout.F, Demo.Time.SUNSET)
    @Test fun fNight() = layoutAt(Layout.F, Demo.Time.NIGHT)
    @Test fun gDawn() = layoutAt(Layout.G, Demo.Time.DAWN)
    @Test fun gNoon() = layoutAt(Layout.G, Demo.Time.NOON)
    @Test fun gSunset() = layoutAt(Layout.G, Demo.Time.SUNSET)
    @Test fun gNight() = layoutAt(Layout.G, Demo.Time.NIGHT)
    @Test fun hDawn() = layoutAt(Layout.H, Demo.Time.DAWN)
    @Test fun hNoon() = layoutAt(Layout.H, Demo.Time.NOON)
    @Test fun hSunset() = layoutAt(Layout.H, Demo.Time.SUNSET)
    @Test fun hNight() = layoutAt(Layout.H, Demo.Time.NIGHT)

    /** After 22:00 night dimming starts: the picture fades out and everything dims. */
    @Test fun nightDimmed() = shoot("A-night-dimmed", Demo.state(Demo.at(23, 15), Layout.A))

    @Test fun weekOverlay() = shoot("overlay-week", Demo.state(Demo.at(12, 30), Layout.A), Overlay.WEEK)
    @Test fun todoOverlay() = shoot("overlay-todo", Demo.state(Demo.at(12, 30), Layout.A), Overlay.TODO)
    @Test fun weatherOverlay() = shoot("overlay-weather", Demo.state(Demo.at(12, 30), Layout.A), Overlay.WEATHER)

    private fun settings(section: Section) {
        val s = Demo.state(Demo.at(12, 30), Layout.A)
        compose.setContent {
            SettingsScreen(s, false, object : SettingsCallbacks {
                override fun back() {}
                override fun update(change: (WallSettings) -> WallSettings) {}
                override fun setCalendarUrl(url: String?) {}
                override fun syncNow() {}
                override fun previewNight() {}
                override fun pickPhotoFolder() {}
                override fun openLicenses() {}
                override fun scanQr() {}
                override fun chooseMode(to: com.madroid.clockwall.data.DisplayMode) {}
                override fun openHomeSettings() {}
                override fun openScreenSaverSettings() {}
                override fun leaveKiosk() {}
                override fun changePin() {}
                override fun lockNow() {}
            }, initial = section)
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$ratio/settings-${section.name.lowercase()}.png")
    }

    @Test fun settingsMode() = settings(Section.MODE)
    @Test fun settingsLayout() = settings(Section.LAYOUT)
    @Test fun settingsClock() = settings(Section.CLOCK)
    @Test fun settingsCalendar() = settings(Section.CALENDAR)
    @Test fun settingsWeather() = settings(Section.WEATHER)
    @Test fun settingsPhotos() = settings(Section.PHOTOS)
}

/** 1366×768, the Surface the web version was drawn for. */
@Config(sdk = [35], qualifiers = "w1366dp-h768dp-land-mdpi")
class Screens16x9 : WallScreenshots("16x9")

/** 1280×800, a common Android tablet. */
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi")
class Screens16x10 : WallScreenshots("16x10")
