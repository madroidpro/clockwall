package com.madroid.clockwall

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.madroid.clockwall.data.DisplayMode
import com.madroid.clockwall.data.WallSettings
import com.madroid.clockwall.meals.Slot
import com.madroid.clockwall.model.Layout
import com.madroid.clockwall.model.Location
import com.madroid.clockwall.tools.SavedTimer
import com.madroid.clockwall.tools.TimerActions
import com.madroid.clockwall.tools.TimerState
import com.madroid.clockwall.ui.WallState
import com.madroid.clockwall.ui.meals.MealTags
import com.madroid.clockwall.ui.overlays.Overlay
import com.madroid.clockwall.ui.settings.Section
import com.madroid.clockwall.ui.settings.SettingsCallbacks
import com.madroid.clockwall.ui.settings.SettingsScreen
import com.madroid.clockwall.ui.theme.Palette
import com.madroid.clockwall.ui.theme.Palettes
import com.madroid.clockwall.ui.theme.ProvidePageColors
import com.madroid.clockwall.ui.theme.pagePalette
import com.madroid.clockwall.ui.tools.TimerUi
import com.madroid.clockwall.ui.wall.TimerPanel
import com.madroid.clockwall.ui.wall.WallCallbacks
import com.madroid.clockwall.ui.wall.WallScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Which look the pages get for each Appearance choice. */
class AppearanceTest {
    private fun at(appearance: String, hour: Int, preview: Boolean = false, systemDark: Boolean = false) =
        pagePalette(appearance, hour, nightFrom = 22, nightTo = 6, previewNight = preview, systemDark = systemDark)

    @Test fun lightByDayDarkAtNight() {
        assertSame(Palettes.Light, at("auto", 12))
        assertSame(Palettes.Light, at("auto", 6))
        assertSame(Palettes.Light, at("auto", 21))
        assertSame(Palettes.Dark, at("auto", 22))
        assertSame(Palettes.Dark, at("auto", 3))
        assertSame(Palettes.Dark, at("auto", 12, preview = true))   // "Preview night" shows the night look too
    }

    @Test fun theOtherChoices() {
        assertSame(Palettes.Light, at("light", 23))
        assertSame(Palettes.Dark, at("dark", 12))
        assertSame(Palettes.Dark, at("system", 12, systemDark = true))
        assertSame(Palettes.Light, at("system", 23, systemDark = false))
        assertSame(Palettes.Light, at("something else", 12))
    }

    @Test fun autoIsTheDefault() = assertEquals("auto", WallSettings().appearance)
}

/** The made-up household in the light look: the pages, Settings and setup. The wall itself stays dark. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w1280dp-h800dp-land-mdpi")
class LightScreens {
    @get:Rule val compose = createComposeRule()

    private val changes = mutableListOf<WallSettings>()

    private val wallCallbacks = object : WallCallbacks {
        override fun openSettings() {}
        override fun syncNow() {}
        override fun toggleTodo(key: String) {}
    }

    private fun state(hour: Int = 12, minute: Int = 30) = Demo.state(
        Demo.at(hour, minute), Layout.A, people = true, health = Demo.healthData(), extraEvents = listOf(Demo.PILL_EVENT), meals = Demo.mealData(),
        settings = WallSettings(layout = Layout.A, location = Location(12.9716, 77.5946, "Bengaluru")),
    )

    private fun content(p: Palette = Palettes.Light, body: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.setContent { ProvidePageColors(p, body) }
        compose.mainClock.advanceTimeBy(3_000)
    }

    private fun wall(s: WallState, overlay: Overlay? = null, p: Palette = Palettes.Light, timer: TimerPanel? = null) = content(p) {
        WallScreen(s, null, false, wallCallbacks, initialOverlay = overlay, initialTimerPanel = timer,
            timer = TimerUi(TimerState.Idle, SavedTimer.DEFAULT_CUSTOM_MS, NoTimer, elapsed = { 0L }, wallNow = { s.now }))
    }

    private fun shoot(name: String) = compose.onRoot().captureRoboImage("build/outputs/roborazzi/light/$name.png")

    private fun settings(section: Section) = content {
        SettingsScreen(state(), false, object : SettingsCallbacks {
            override fun back() {}
            override fun update(change: (WallSettings) -> WallSettings) { changes += change(state().settings) }
            override fun setCalendarUrl(url: String?) {}
            override fun syncNow() {}
            override fun previewNight() {}
            override fun pickPhotoFolder() {}
            override fun openLicenses() {}
            override fun scanQr() {}
            override fun chooseMode(to: DisplayMode) {}
            override fun openHomeSettings() {}
            override fun openScreenSaverSettings() {}
            override fun leaveKiosk() {}
            override fun changePin() {}
            override fun lockNow() {}
        }, initial = section)
    }

    @Test fun settingsAppearance() {
        settings(Section.CLOCK)
        shoot("settings-clock")
        compose.onNodeWithText("Light by day, dark at night").assertExists()
        compose.onNodeWithTag("appearance-dark").performClick()
        compose.mainClock.advanceTimeBy(300)
        assertEquals("dark", changes.last().appearance)
    }

    @Test fun settingsMeals() { settings(Section.MEALS); shoot("settings-meals") }
    @Test fun settingsCalendar() { settings(Section.CALENDAR); shoot("settings-calendar") }

    @Test fun week() { wall(state(), Overlay.WEEK); shoot("week") }
    @Test fun month() { wall(state(), Overlay.MONTH); shoot("month") }
    @Test fun weather() { wall(state(), Overlay.WEATHER); shoot("weather") }
    @Test fun todo() { wall(state(), Overlay.TODO); shoot("todo") }
    @Test fun healthToday() { wall(state(13, 5), Overlay.HEALTH); shoot("health-today") }

    @Test fun medicineWizard() {
        wall(state(9, 0), Overlay.HEALTH)
        compose.onNodeWithTag("health-tab-All medicines").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Add a medicine").performClick()
        compose.mainClock.advanceTimeBy(500)
        shoot("health-add")
    }

    @Test fun mealWeek() { wall(state(17, 40), Overlay.MEALS); shoot("meals-week") }

    @Test fun mealPlate() {
        wall(state(17, 40), Overlay.MEALS)
        compose.onNodeWithTag(MealTags.cell(6, Slot.LUNCH), useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(300)
        shoot("meals-plate")
    }

    @Test fun timerPicker() { wall(state(), timer = TimerPanel.PICKER); shoot("timer-picker") }

    /** The wall keeps its sky and dark glass whatever the pages look like. */
    @Test fun theWallStaysDark() {
        var look by mutableStateOf(Palettes.Light)
        val s = state()
        compose.mainClock.autoAdvance = false
        compose.setContent { ProvidePageColors(look) { WallScreen(s, null, false, wallCallbacks) } }
        compose.mainClock.advanceTimeBy(3_000)
        val light = compose.onRoot().captureToImage().toPixelMap()
        shoot("wall-under-light")
        look = Palettes.Dark
        compose.mainClock.advanceTimeBy(300)
        val dark = compose.onRoot().captureToImage().toPixelMap()
        var differ = 0
        for (y in 0 until light.height step 4) for (x in 0 until light.width step 4) if (light[x, y] != dark[x, y]) differ++
        assertEquals(0, differ)
    }
}

private object NoTimer : TimerActions {
    override fun start(durationMs: Long) {}
    override fun startCustom(durationMs: Long) {}
    override fun pause() {}
    override fun resume() {}
    override fun plusMinute() {}
    override fun cancel() {}
    override fun dismiss() {}
}
