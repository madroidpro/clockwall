package com.madroid.clockwall

import android.app.Application
import com.madroid.clockwall.sync.SyncWorker

class ClockWallApp : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
        SyncWorker.schedule(this)
    }
}
