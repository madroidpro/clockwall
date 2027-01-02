package com.madroid.clockwall

import com.madroid.clockwall.ui.theme.WallColors
import com.madroid.clockwall.ui.wall.batteryColor
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.madroid.clockwall.system.BatteryState
import com.madroid.clockwall.ui.wall.BatteryBadge
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The same thresholds as renderBattery() in clock-wall.html. */
class BatteryColourTest {
    @Test fun greenAbove75YellowAbove20RedAt20OrLess() {
        assertEquals(com.madroid.clockwall.ui.theme.Palettes.Dark.batteryHigh, batteryColor(100))
        assertEquals(com.madroid.clockwall.ui.theme.Palettes.Dark.batteryHigh, batteryColor(76))
        assertEquals(com.madroid.clockwall.ui.theme.Palettes.Dark.batteryMid, batteryColor(75))
        assertEquals(com.madroid.clockwall.ui.theme.Palettes.Dark.batteryMid, batteryColor(21))
        assertEquals(com.madroid.clockwall.ui.theme.Palettes.Dark.batteryLow, batteryColor(20))
        assertEquals(com.madroid.clockwall.ui.theme.Palettes.Dark.batteryLow, batteryColor(0))
    }
}

/** The badge at each level, plugged in and not. Image: androidApp/build/outputs/roborazzi/battery-levels.png */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi")
class BatteryBadgeScreens {
    @get:Rule val compose = createComposeRule()

    @Test fun levels() {
        compose.setContent {
            Column(Modifier.background(Color(0xFF1B2B38)).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                for (b in listOf(BatteryState(92, true, false), BatteryState(76, false, false), BatteryState(75, false, false, 290),
                    BatteryState(41, true, true), BatteryState(20, false, false), BatteryState(8, false, false, 41))) BatteryBadge(b)
            }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/battery-levels.png")
    }
}
