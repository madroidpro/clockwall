package com.madroid.clockwall

import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.madroid.clockwall.saver.ClockWallDream
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric

/** The screen saver's lifecycle copes with Android's callbacks in either order (a touch can detach it first). */
@RunWith(AndroidJUnit4::class)
class DreamTest {
    private fun dream() = Robolectric.buildService(ClockWallDream::class.java).create().get()

    @Test fun detachedBeforeStoppedDoesNotCrash() {
        val d = dream()
        d.onDreamingStarted()
        assertEquals(Lifecycle.State.RESUMED, d.lifecycle.currentState)
        d.onDetachedFromWindow()
        d.onDreamingStopped()
        d.onDestroy()
        assertEquals(Lifecycle.State.DESTROYED, d.lifecycle.currentState)
    }

    @Test fun stoppedThenDetached() {
        val d = dream()
        d.onDreamingStarted()
        d.onDreamingStopped()
        assertEquals(Lifecycle.State.CREATED, d.lifecycle.currentState)
        d.onDetachedFromWindow()
        assertEquals(Lifecycle.State.DESTROYED, d.lifecycle.currentState)
    }
}
