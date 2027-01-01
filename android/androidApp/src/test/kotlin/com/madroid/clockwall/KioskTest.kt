package com.madroid.clockwall

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.madroid.clockwall.data.DisplayMode
import com.madroid.clockwall.data.WallSettings
import com.madroid.clockwall.kiosk.Kiosk
import com.madroid.clockwall.kiosk.KioskAdminReceiver
import com.madroid.clockwall.kiosk.KioskExitActions
import com.madroid.clockwall.kiosk.KioskExitChoices
import com.madroid.clockwall.kiosk.KioskStore
import com.madroid.clockwall.kiosk.Pin
import com.madroid.clockwall.kiosk.PinCheck
import com.madroid.clockwall.kiosk.PinChooserDialog
import com.madroid.clockwall.kiosk.PinKeeper
import com.madroid.clockwall.kiosk.PinPrompt
import com.madroid.clockwall.kiosk.PinRecord
import com.madroid.clockwall.kiosk.cornerHold
import com.madroid.clockwall.model.Layout
import com.madroid.clockwall.model.Location
import com.madroid.clockwall.system.HomeApp
import com.madroid.clockwall.system.SystemStatus
import com.madroid.clockwall.ui.settings.Section
import com.madroid.clockwall.ui.settings.SettingsCallbacks
import com.madroid.clockwall.ui.settings.SettingsScreen
import com.madroid.clockwall.ui.setup.SetupCallbacks
import com.madroid.clockwall.ui.setup.SetupScreen
import com.madroid.clockwall.ui.setup.SetupState
import com.madroid.clockwall.ui.wall.tap
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class PinTest {
    private fun hex(s: String) = s.replace(" ", "").chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    @Test fun pbkdf2MatchesTheRfc7914Vectors() {
        assertArrayEquals(
            hex("55 ac 04 6e 56 e3 08 9f ec 16 91 c2 25 44 b6 05 f9 41 85 21 6d de 04 65 e6 8b 9d 57 c2 0d ac bc" +
                "49 ca 9c cc f1 79 b6 45 99 16 64 b3 9d 77 ef 31 7c 71 b8 45 b1 e3 0b d5 09 11 20 41 d3 a1 97 83"),
            Pin.pbkdf2("passwd".toByteArray(), "salt".toByteArray(), 1, 64),
        )
        assertArrayEquals(
            hex("4d dc d8 f6 0b 98 be 21 83 0c ee 5e f2 27 01 f9 64 1a 44 18 d0 4c 04 14 ae ff 08 87 6b 34 ab 56" +
                "a1 d4 25 a1 22 58 33 54 9a db 84 1b 51 c9 b3 17 6a 27 2b de bb a1 d0 78 47 8f 62 b3 97 f3 3c 8d"),
            Pin.pbkdf2("Password".toByteArray(), "NaCl".toByteArray(), 80_000, 64),
        )
    }

    @Test fun pbkdf2MatchesTheJdk() {
        val r = java.util.Random(7)
        repeat(20) {
            val pin = (1..(4 + r.nextInt(5))).map { '0' + r.nextInt(10) }.joinToString("")
            val salt = ByteArray(16).also(r::nextBytes)
            val it = 1 + r.nextInt(3000)
            val jdk = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pin.toCharArray(), salt, it, 256)).encoded
            assertArrayEquals(jdk, Pin.pbkdf2(pin.toByteArray(), salt, it, 32))
        }
    }

    @Test fun recordsCheckAndRoundTrip() {
        val rec = Pin.create("2468", SecureRandom(), iterations = 1000)
        assertTrue(Pin.matches(rec, "2468"))
        assertFalse(Pin.matches(rec, "2469"))
        assertFalse(Pin.matches(rec, "24680"))
        val back = PinRecord.decode(rec.encode())!!
        assertTrue(Pin.matches(back, "2468"))
        assertEquals(4, back.length)
        assertFalse("the encoded record must not hold the digits", rec.encode().contains("2468"))
        assertEquals("PinRecord(length=4)", rec.toString())
        // Two records for the same PIN differ (salted).
        assertFalse(rec.encode() == Pin.create("2468", SecureRandom(), iterations = 1000).encode())
        listOf(null, "", "2:1:4:00:00", "1:x:4:00:00", "1:10:3:00:00", "1:10:4:0g:00", "1:10:4:00:", "1:10:4:00").forEach {
            assertNull(it, PinRecord.decode(it))
        }
    }

    @Test fun onlyFourToEightDigits() {
        listOf("1234", "12345678", "0000").forEach { assertTrue(it, Pin.isValid(it)) }
        listOf("", "123", "123456789", "12a4", "12 4", "١٢٣٤").forEach { assertFalse(it, Pin.isValid(it)) }
    }

    @Test fun waitsDoubleAfterFiveWrongTries() {
        assertEquals(listOf(0L, 0, 0, 0, 0, 30_000, 60_000, 120_000, 240_000), (0..8).map(Pin::waitAfter))
        assertEquals(30_000L shl 10, Pin.waitAfter(50))
    }
}

@RunWith(AndroidJUnit4::class)
class KioskStoreTest {
    @Test fun lockoutCountsDoublesResetsAndIgnoresClockChanges() = runBlocking {
        var now = 1_000_000_000_000L
        val store = KioskStore(ApplicationProvider.getApplicationContext(), now = { now })
        store.setPin("1357")
        assertEquals(PinCheck.Ok, store.check("1357"))
        (4 downTo 1).forEach { left -> assertEquals(PinCheck.Wrong(left, 0), store.check("0000")) }
        assertEquals(PinCheck.Wrong(0, 30_000), store.check("0000"))
        // Even the right PIN isn't checked while waiting.
        assertEquals(PinCheck.Wait(30_000), store.check("1357"))
        now += 10_000
        assertEquals(20_000L, store.waitRemaining())
        now += 20_000
        assertEquals(PinCheck.Wrong(0, 60_000), store.check("0000"))
        // Turning the clock back a day doesn't make the wait longer than it should be.
        now -= 86_400_000
        assertEquals(60_000L, store.waitRemaining())
        now += 86_400_000 + 60_000
        assertEquals(PinCheck.Ok, store.check("1357"))
        (4 downTo 1).forEach { left -> assertEquals(PinCheck.Wrong(left, 0), store.check("9999")) }
        // A new PIN starts a fresh count, and the old one stops working.
        store.setPin("24682468")
        assertEquals(PinCheck.Wrong(4, 0), store.check("1357"))
        assertEquals(PinCheck.Ok, store.check("24682468"))
    }
}

@RunWith(AndroidJUnit4::class)
class KioskControllerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val admin = ComponentName(context, KioskAdminReceiver::class.java)

    @Test fun homeAliasIsOffUntilChosen() {
        assertFalse(HomeApp.isEnabled(context))
        HomeApp.setEnabled(context, true)
        assertTrue(HomeApp.isEnabled(context))
        HomeApp.setEnabled(context, false)
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, context.packageManager.getComponentEnabledSetting(HomeApp.component(context)))
    }

    @Test fun withoutDeviceOwnerNothingHappens() {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val kiosk = Kiosk(activity)
        assertFalse(kiosk.isDeviceOwner)
        assertFalse(kiosk.lock(activity))
        assertFalse(HomeApp.isEnabled(context))
    }

    @Test fun lockPutsThePoliciesInForceAndReleaseUndoesThem() {
        val dpm = context.getSystemService(DevicePolicyManager::class.java)
        shadowOf(dpm).setDeviceOwner(admin)
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val kiosk = Kiosk(activity)
        assertTrue(kiosk.isDeviceOwner)
        assertTrue(kiosk.lock(activity))
        assertTrue(dpm.isLockTaskPermitted(context.packageName))
        assertTrue(HomeApp.isEnabled(context))
        assertEquals(listOf(context.packageName), dpm.getLockTaskPackages(admin).toList())
        val home = context.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
        assertEquals(context.packageName, home?.activityInfo?.packageName)
        assertTrue(dpm.systemUpdatePolicy != null)

        kiosk.release(activity)
        assertTrue(dpm.getLockTaskPackages(admin).isEmpty())
        assertNull(dpm.systemUpdatePolicy)
    }
}

// ---------- the gesture and the PIN pad ----------

private class FakeKeeper(private val pin: String = "2580", var wait: Long = 0) : PinKeeper {
    val tried = mutableListOf<String>()
    override val pinLength: Flow<Int?> = flowOf(pin.length)
    override suspend fun setPin(pin: String) {}
    override suspend fun check(pin: String): PinCheck {
        tried += pin
        if (wait > 0) return PinCheck.Wait(wait)
        return if (pin == this.pin) PinCheck.Ok else PinCheck.Wrong(3, 0)
    }
    override suspend fun waitRemaining() = wait
}

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w1280dp-h800dp-land-mdpi")
class KioskBehaviourTest {
    @get:Rule val compose = createComposeRule()

    private var holds = 0
    private var taps = 0

    private fun wall() {
        compose.setContent {
            Box(Modifier.fillMaxSize().cornerHold(true) { holds++ }) {
                Box(Modifier.fillMaxSize().tap { taps++ })
            }
        }
    }

    private fun press(at: Offset, ms: Long) {
        compose.onRoot().performTouchInput { down(at) }
        compose.mainClock.advanceTimeBy(ms)
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
    }

    @Test fun holdingTheCornerFiveSecondsOpensThePinAndIsNotATap() {
        wall()
        press(Offset(20f, 20f), 5_200)
        assertEquals(1, holds)
        assertEquals(0, taps)
    }

    @Test fun shorterHoldsAndOtherPlacesAreOrdinaryTaps() {
        wall()
        press(Offset(20f, 20f), 3_000)
        press(Offset(640f, 400f), 6_000)
        press(Offset(300f, 20f), 6_000)
        assertEquals(0, holds)
        assertEquals(3, taps)
    }

    private fun type(digits: String) = digits.forEach { compose.onNodeWithContentDescription(it.toString()).performClick() }

    @Test fun theRightPinIsCheckedOnTheLastDigit() {
        val keeper = FakeKeeper()
        var ok = 0
        compose.setContent { PinPrompt(keeper, 4, onOk = { ok++ }, onCancel = {}) }
        type("258")
        compose.waitForIdle()
        assertTrue(keeper.tried.isEmpty())
        type("0")
        compose.waitForIdle()
        assertEquals(listOf("2580"), keeper.tried)
        assertEquals(1, ok)
    }

    @Test fun aWrongPinSaysSoAndClears() {
        val keeper = FakeKeeper()
        var ok = 0
        compose.setContent { PinPrompt(keeper, 4, onOk = { ok++ }, onCancel = {}) }
        type("1111")
        compose.waitForIdle()
        compose.onNodeWithText("Wrong PIN. 3 more tries before a wait.").assertExists()
        type("2580")
        compose.waitForIdle()
        assertEquals(1, ok)
    }

    @Test fun whileWaitingTheKeysDoNothing() {
        val keeper = FakeKeeper(wait = 30_000)
        compose.setContent { PinPrompt(keeper, 4, onOk = {}, onCancel = {}) }
        compose.waitForIdle()
        compose.onNodeWithText("Try again in", substring = true).assertExists()
        type("2580")
        compose.waitForIdle()
        assertTrue(keeper.tried.isEmpty())
    }

    @Test fun choosingAPinNeedsItTwice() {
        var chosen: String? = null
        compose.setContent { PinChooserDialog(onChosen = { chosen = it }, onCancel = {}) }
        type("13579")
        compose.onNodeWithText("OK").performClick()
        type("13578")
        compose.waitForIdle()
        compose.onNodeWithText("Those didn't match. Choose the PIN again.").assertExists()
        assertNull(chosen)
        type("1357")
        compose.onNodeWithText("OK").performClick()
        type("1357")
        compose.waitForIdle()
        assertEquals("1357", chosen)
    }
}

// ---------- screenshots ----------

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class KioskScreens(private val ratio: String) {
    @get:Rule val compose = createComposeRule()
    private fun shot(name: String) = compose.onRoot().captureRoboImage("build/outputs/roborazzi/$ratio/kiosk-$name.png")

    @Test fun pinPad() {
        compose.setContent {
            Box(Modifier.fillMaxSize()) {
                com.madroid.clockwall.ui.wall.WallScreen(Demo.state(Demo.at(12, 30), Layout.A), null, false, NoWall)
                PinPrompt(FakeKeeper(), 4, onOk = {}, onCancel = {})
            }
        }
        listOf("2", "5").forEach { compose.onNodeWithContentDescription(it).performClick() }
        compose.waitForIdle()
        shot("pin")
    }

    @Test fun pinLockedOut() {
        compose.setContent { PinPrompt(FakeKeeper(wait = 95_000), 4, onOk = {}, onCancel = {}) }
        compose.waitForIdle()
        shot("pin-wait")
    }

    @Test fun exitChoices() {
        compose.setContent {
            Box(Modifier.fillMaxSize()) {
                com.madroid.clockwall.ui.wall.WallScreen(Demo.state(Demo.at(12, 30), Layout.A), null, false, NoWall)
                KioskExitChoices(NoExit)
            }
        }
        shot("exit")
    }

    @Test fun removeOwnerConfirm() {
        compose.setContent { KioskExitChoices(NoExit) }
        compose.onNodeWithText("Remove device owner").performClick()
        compose.waitForIdle()
        shot("exit-remove")
    }

    @Test fun choosePin() {
        compose.setContent { PinChooserDialog(onChosen = {}, onCancel = {}) }
        listOf("1", "3", "5", "7", "9").forEach { compose.onNodeWithContentDescription(it).performClick() }
        compose.waitForIdle()
        shot("choose-pin")
    }

    private fun mode(name: String, mode: DisplayMode, system: SystemStatus) {
        val base = Demo.state(Demo.at(12, 30), Layout.A)
        val s = base.copy(settings = base.settings.copy(displayMode = mode))
        compose.setContent { SettingsScreen(s, false, NoSettings, initial = Section.MODE, system = system) }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$ratio/settings-mode-$name.png")
    }

    @Test fun modeHomeNotYet() = mode("home-pick", DisplayMode.HOME, SystemStatus(isDefaultHome = false))
    @Test fun modeHomeDone() = mode("home-done", DisplayMode.HOME, SystemStatus(isDefaultHome = true))
    @Test fun modeOwner() = mode("owner", DisplayMode.APP, SystemStatus(isDeviceOwner = true))
    @Test fun modeKiosk() = mode("kiosk", DisplayMode.KIOSK, SystemStatus(isDeviceOwner = true, pinLength = 4))

    private fun setup(step: Int, mode: DisplayMode, system: SystemStatus, name: String) {
        compose.setContent {
            SetupScreen(SetupState(mode, true, Location(12.9716, 77.5946, "Bengaluru"), system), NoSetup, initialStep = step, scanner = { _, _ -> })
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$ratio/setup-$name.png")
    }

    @Test fun setupModeOwner() = setup(1, DisplayMode.KIOSK, SystemStatus(isDeviceOwner = true), "1-mode-owner")
    @Test fun setupPin() = setup(4, DisplayMode.KIOSK, SystemStatus(isDeviceOwner = true), "4-pin")
    @Test fun setupPinSet() = setup(4, DisplayMode.KIOSK, SystemStatus(isDeviceOwner = true, pinLength = 6), "4-pin-set")
    @Test fun setupDoneKiosk() = setup(5, DisplayMode.KIOSK, SystemStatus(isDeviceOwner = true, pinLength = 6), "5-done-kiosk")
    @Test fun setupDoneHome() = setup(4, DisplayMode.HOME, SystemStatus(), "4-done-home")

    private object NoWall : com.madroid.clockwall.ui.wall.WallCallbacks {
        override fun openSettings() {}
        override fun syncNow() {}
        override fun toggleTodo(key: String) {}
    }

    private object NoExit : KioskExitActions {
        override fun pause() {}
        override fun switchToApp() {}
        override fun removeDeviceOwner() {}
        override fun cancel() {}
    }

    private object NoSetup : SetupCallbacks {
        override fun setMode(mode: DisplayMode) {}
        override fun setCalendarUrl(url: String) {}
        override fun setLocation(location: Location) {}
        override fun setPin(pin: String) {}
        override fun finish() {}
    }

    private object NoSettings : SettingsCallbacks {
        override fun back() {}
        override fun update(change: (WallSettings) -> WallSettings) {}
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
    }
}

@Config(qualifiers = "w1280dp-h800dp-land-mdpi")
class Kiosk16x10 : KioskScreens("16x10")

@Config(qualifiers = "w1366dp-h768dp-land-mdpi")
class Kiosk16x9 : KioskScreens("16x9")

