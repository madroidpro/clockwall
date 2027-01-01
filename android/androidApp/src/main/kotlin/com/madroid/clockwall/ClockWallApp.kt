package com.madroid.clockwall

import android.app.Application
import android.content.Intent
import com.madroid.clockwall.kiosk.RelockReceiver
import com.madroid.clockwall.sync.SyncWorker
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class ClockWallApp : Application() {
    lateinit var graph: AppGraph
        private set

    private val scope = MainScope()
    private var relock: Job? = null

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
        SyncWorker.schedule(this)
    }

    /**
     * Opens the wall again in an ordinary task. Used when the home entry is switched off while Home had
     * opened ClockWall: Android then closes that home task, and the wall should stay on screen.
     */
    fun reopenSoon() {
        scope.launch {
            delay(800)
            startActivity(Intent(this@ClockWallApp, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    /** The on-time half of "lock again after 10 minutes" (see Kiosk.scheduleRelock). Null cancels it. */
    fun relockAt(at: Long?) {
        relock?.cancel()
        relock = at?.let {
            scope.launch {
                delay((it - System.currentTimeMillis()).coerceAtLeast(0) + 500)
                RelockReceiver.relockIfDue(this@ClockWallApp)
            }
        }
    }
}
