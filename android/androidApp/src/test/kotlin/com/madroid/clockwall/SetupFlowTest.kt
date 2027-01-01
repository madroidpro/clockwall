package com.madroid.clockwall

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasSetTextAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.madroid.clockwall.data.DisplayMode
import com.madroid.clockwall.model.Location
import com.madroid.clockwall.setup.CameraAccess
import com.madroid.clockwall.setup.ScanPanel
import com.madroid.clockwall.setup.SetupPayload
import com.madroid.clockwall.ui.common.DesignScreen
import com.madroid.clockwall.ui.setup.ScanScreen
import com.madroid.clockwall.ui.setup.PersonScanScreen
import com.madroid.clockwall.ui.setup.SetupCallbacks
import com.madroid.clockwall.ui.setup.SetupScreen
import com.madroid.clockwall.ui.setup.SetupState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val FAKE = "https://calendar.google.com/calendar/ical/wall.test%40example.com/private-00000000000000000000000000000000/basic.ics"
private val GOOD = """{"v":1,"ical":"$FAKE","lat":12.9716,"lon":77.5946,"place":"Bengaluru"}"""

private class FakeAccess(override val granted: Boolean, override val refused: Boolean = false) : CameraAccess {
    var asked = 0
    override fun request() { asked++ }
}

/** Stands in for the camera: a dark picture that "sees" the given codes one after another. */
private fun fakeCamera(codes: List<String>): @Composable (Modifier, (String) -> Boolean) -> Unit = { m, onText ->
    Box(m.background(Brush.verticalGradient(listOf(Color(0xFF2B3A44), Color(0xFF11181D)))))
    LaunchedEffect(Unit) { for (c in codes) if (onText(c)) break }
}

private class Recorder : SetupCallbacks {
    val calls = mutableListOf<String>()
    override fun setMode(mode: DisplayMode) { calls += "mode $mode" }
    override fun setCalendarUrl(url: String) { calls += if (url == FAKE) "calendar" else "calendar other" }
    override fun setLocation(location: Location) { calls += "location ${location.place}" }
    override fun setPin(pin: String) { calls += "pin ${pin.length}" }
    override fun finish() { calls += "finish" }
}

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class SetupScreens(private val ratio: String) {
    @get:Rule val compose = createComposeRule()
    private fun shot(name: String) = compose.onRoot().captureRoboImage("build/outputs/roborazzi/$ratio/setup-$name.png")

    private val idleScanner: @Composable (Modifier, (SetupPayload) -> Unit) -> Unit =
        { m, f -> ScanPanel(f, m, FakeAccess(granted = true), fakeCamera(emptyList())) }

    private fun setup(step: Int, state: SetupState = SetupState(DisplayMode.APP, false, null),
                      scanner: @Composable (Modifier, (SetupPayload) -> Unit) -> Unit = idleScanner) {
        compose.setContent { SetupScreen(state, Recorder(), initialStep = step, scanner = scanner) }
        compose.waitForIdle()
    }

    @Test fun step1Mode() { setup(1); shot("1-mode") }
    @Test fun step2Scan() { setup(2); shot("2-scan") }
    @Test fun step2Found() {
        setup(2, scanner = { m, f -> ScanPanel(f, m, FakeAccess(granted = true), fakeCamera(listOf(GOOD))) })
        shot("2-found")
    }
    @Test fun step2NoCamera() {
        setup(2, scanner = { m, f -> ScanPanel(f, m, FakeAccess(granted = false, refused = true), fakeCamera(emptyList())) })
        shot("2-no-camera")
    }
    @Test fun step2Typing() {
        setup(2)
        compose.onNodeWithText("Type it in instead").performClick()
        compose.waitForIdle()
        shot("2-typing")
    }
    @Test fun step3Search() {
        setup(3)
        compose.onNode(hasSetTextAction()).performTextInput("ban")
        compose.waitForIdle()
        shot("3-search")
    }
    @Test fun step3Set() { setup(3, SetupState(DisplayMode.APP, true, Location(12.9716, 77.5946, "Bengaluru"))); shot("3-set") }
    @Test fun step4Done() { setup(4, SetupState(DisplayMode.APP, true, Location(12.9716, 77.5946, "Bengaluru"))); shot("4-done") }
    @Test fun scanForAPerson() {
        compose.setContent { PersonScanScreen("Alex", onLink = {}, onBack = {}, scanner = idleScanner) }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$ratio/settings-scan-person.png")
    }

    @Test fun scanFromSettings() {
        compose.setContent { ScanScreen(onPayload = {}, onBack = {}, scanner = idleScanner) }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$ratio/settings-scan.png")
    }
}

@Config(qualifiers = "w1280dp-h800dp-land-mdpi")
class Setup16x10 : SetupScreens("16x10")

@Config(qualifiers = "w1366dp-h768dp-land-mdpi")
class Setup16x9 : SetupScreens("16x9")

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w1280dp-h800dp-land-mdpi")
class SetupBehaviourTest {
    @get:Rule val compose = createComposeRule()

    private val alexLink = FAKE.replace("wall.test", "alex.test")
    private val samLink = FAKE.replace("wall.test", "sam.test")

    private fun scanForPerson(name: String, vararg codes: String): MutableList<String> {
        val links = mutableListOf<String>()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PersonScanScreen(name, onLink = { links += it }, onBack = {}, scanner = { m, f ->
                ScanPanel(f, m, FakeAccess(granted = true), fakeCamera(codes.toList()))
            })
        }
        compose.mainClock.advanceTimeBy(500)
        return links
    }

    @Test fun aPersonsCodeGivesTheirLink() {
        val both = """{"v":1,"people":[{"name":"Alex","ical":"$alexLink"},{"name":"Sam","ical":"$samLink"}]}"""
        assertEquals(listOf(samLink), scanForPerson("Sam", both))
        compose.onNodeWithText("Saved Sam's calendar").assertExists()
    }

    @Test fun aBareAddressCodeWorksForAPerson() {
        assertEquals(listOf(alexLink), scanForPerson("Alex", alexLink))
    }

    @Test fun aCodeForOtherPeopleIsExplainedAndScanningCanGoOn() {
        val both = """{"v":1,"people":[{"name":"Alex","ical":"$alexLink"},{"name":"Sam","ical":"$samLink"}]}"""
        val links = scanForPerson("Jamie", both)
        assertTrue(links.isEmpty())
        compose.onNodeWithText("That code has calendars for Alex, Sam, but not Jamie", substring = true).assertExists()
        compose.onNodeWithText("Scan again").assertExists()
    }

    @Test fun otherCodesAreTurnedAwayAndScanningGoesOn() {
        val got = mutableListOf<SetupPayload>()
        compose.setContent {
            DesignScreen { ScanPanel({ got += it }, access = FakeAccess(granted = true), camera = fakeCamera(listOf("https://example.com/menu"))) }
        }
        compose.waitForIdle()
        compose.onNodeWithText("That QR code is a link, but not a Google Calendar secret address").assertExists()
        assertTrue(got.isEmpty())
    }

    @Test fun aClockWallCodeIsSavedOnce() {
        val rec = Recorder()
        compose.setContent {
            SetupScreen(SetupState(DisplayMode.APP, false, null), rec, initialStep = 2, scanner = { m, f ->
                ScanPanel(f, m, FakeAccess(granted = true), fakeCamera(listOf("not json", GOOD, GOOD)))
            })
        }
        compose.waitForIdle()
        assertEquals(listOf("calendar", "location Bengaluru"), rec.calls)
        compose.onNodeWithText("Calendar saved, encrypted on this tablet").assertExists()
        compose.onNodeWithText("Next").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Where is this tablet?").assertExists()
    }

    @Test fun cameraIsAskedForOnlyWhenTheScannerShows() {
        val access = FakeAccess(granted = false)
        compose.setContent { DesignScreen { ScanPanel({}, access = access, camera = fakeCamera(emptyList())) } }
        compose.waitForIdle()
        assertEquals(1, access.asked)
        compose.onNodeWithText("Allow the camera").performClick()
        assertEquals(2, access.asked)
    }

    @Test fun findingACityAndFinishing() {
        val rec = Recorder()
        var state by mutableStateOf(SetupState(DisplayMode.APP, true, null))
        compose.setContent {
            SetupScreen(state, object : SetupCallbacks by rec {
                override fun setLocation(location: Location) { rec.setLocation(location); state = state.copy(location = location) }
            }, initialStep = 3)
        }
        compose.onNode(hasSetTextAction()).performTextInput("mysu")
        compose.waitForIdle()
        compose.onNodeWithText("Mysuru, India").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Next").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Start ClockWall").performClick()
        assertEquals(listOf("location Mysuru", "finish"), rec.calls)
    }

    @Test fun typedAddressIsCheckedBeforeSaving() {
        val rec = Recorder()
        compose.setContent { SetupScreen(SetupState(DisplayMode.APP, false, null), rec, initialStep = 2, scanner = { _, _ -> }) }
        compose.onNodeWithText("Type it in instead").performClick()
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).performTextInput("https://example.com/calendar.ics")
        compose.onNodeWithText("Save").performClick()
        compose.waitForIdle()
        assertTrue(rec.calls.isEmpty())
        compose.onNodeWithText("That isn't a Google Calendar secret address", substring = true).assertExists()
    }
}

