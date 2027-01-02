package com.madroid.clockwall

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.geometry.Offset
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.madroid.clockwall.model.Layout
import com.madroid.clockwall.ui.WallState
import com.madroid.clockwall.ui.wall.Tags
import com.madroid.clockwall.ui.wall.WallCallbacks
import com.madroid.clockwall.ui.wall.WallScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A left-to-right swipe on the wall opens this month's calendar, unless it's turned off in Settings. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-land-mdpi")
class SwipeTest {
    @get:Rule val compose = createComposeRule()

    private val noCallbacks = object : WallCallbacks {
        override fun openSettings() {}
        override fun syncNow() {}
        override fun toggleTodo(key: String) {}
    }

    private fun wall(layout: Layout = Layout.A, swipe: Boolean = true) {
        val s: WallState = Demo.state(Demo.at(12, 30), layout).let { it.copy(settings = it.settings.copy(swipeCalendar = swipe)) }
        compose.setContent { WallScreen(s, null, false, noCallbacks) }
        compose.waitForIdle()
    }

    @Test fun swipingRightOpensTheMonth() {
        var layout by androidx.compose.runtime.mutableStateOf(Layout.A)
        compose.setContent {
            val s = Demo.state(Demo.at(12, 30), layout)
            androidx.compose.runtime.key(layout) { WallScreen(s, null, false, noCallbacks) }
        }
        for (l in Layout.entries) {
            layout = l
            compose.waitForIdle()
            compose.onNodeWithText("March 2026").assertDoesNotExist()
            compose.onNodeWithTag(Tags.WALL).performTouchInput { swipeRight() }
            compose.waitForIdle()
            compose.onNodeWithText("March 2026").assertExists()
            compose.onNodeWithText("Goes back to the photo wall by itself after 2 minutes.").assertExists()
        }
    }

    @Test fun otherSwipesDoNothing() {
        wall()
        compose.onNodeWithTag(Tags.WALL).performTouchInput { swipeLeft() }
        compose.onNodeWithTag(Tags.WALL).performTouchInput { swipeDown() }
        // Too short: under 15% of the screen
        compose.onNodeWithTag(Tags.WALL).performTouchInput { swipe(Offset(centerX, centerY), Offset(centerX + width * 0.1f, centerY)) }
        // Mostly up the screen
        compose.onNodeWithTag(Tags.WALL).performTouchInput { swipe(Offset(centerX, bottom - 10f), Offset(centerX + width * 0.2f, top + 10f)) }
        compose.waitForIdle()
        compose.onNodeWithText("March 2026").assertDoesNotExist()
    }

    @Test fun turnedOffInSettings() {
        wall(swipe = false)
        compose.onNodeWithTag(Tags.WALL).performTouchInput { swipeRight() }
        compose.waitForIdle()
        compose.onNodeWithText("March 2026").assertDoesNotExist()
    }

    @Test fun tapsStillWork() {
        wall()
        compose.onNodeWithTag(Tags.WALL).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Settings").assertExists()
        compose.onNodeWithText("March 2026").assertDoesNotExist()
    }
}
