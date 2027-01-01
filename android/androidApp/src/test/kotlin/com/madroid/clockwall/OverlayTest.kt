package com.madroid.clockwall

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.madroid.clockwall.model.Layout
import com.madroid.clockwall.ui.wall.WallCallbacks
import com.madroid.clockwall.ui.wall.WallScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w1366dp-h768dp-land-mdpi")
class OverlayTest {
    @get:Rule val compose = createComposeRule()
    private val ticked = mutableListOf<String>()

    private fun show() {
        compose.setContent {
            WallScreen(Demo.state(Demo.at(12, 30), Layout.A), null, false, object : WallCallbacks {
                override fun openSettings() {}
                override fun syncNow() {}
                override fun toggleTodo(key: String) { ticked += key }
            }, showBackground = false)
        }
        compose.mainClock.advanceTimeBy(500)
    }

    @Test fun weekOpensFromTheBandAndClosesByItself() {
        show()
        compose.onNodeWithText("See week").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Goes back to the photo wall by itself after 30 seconds.").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(31_000)
        assertEquals(0, compose.onAllNodesWithTextCount("Goes back to the photo wall by itself after 30 seconds."))
    }

    @Test fun tickingInTheListReachesTheAppButNotTheWall() {
        show()
        compose.onNodeWithText("To-do · 4 left").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Call the plumber").performClick()
        compose.mainClock.advanceTimeBy(500)
        assertEquals(listOf("call the plumber"), ticked)
        compose.onNodeWithText("4 left · tick things off as you go").performClick()   // plain text on the sheet
        compose.mainClock.advanceTimeBy(500)
        // A tap that leaked through the sheet would reach the wall and bring up its Settings button.
        assertEquals("taps on the list stay on the list", 0, compose.onAllNodesWithTextCount("Settings"))
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTextCount(text: String) =
        onAllNodes(androidx.compose.ui.test.hasText(text)).fetchSemanticsNodes().size
}
