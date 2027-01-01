package com.madroid.clockwall.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.madroid.clockwall.ClockWallApp
import java.util.concurrent.TimeUnit

/**
 * Keeps the calendar, forecast and air quality fresh in the background: every 15 minutes (WorkManager's
 * minimum), and again after a restart, since WorkManager keeps periodic work across reboots.
 * Each run applies the same staleness rules as the Windows updater, so most runs download nothing.
 */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val graph = (applicationContext as ClockWallApp).graph
        return runCatching { graph.sync(force = false) }.fold({ Result.success() }, { Result.retry() })
    }

    companion object {
        private const val NAME = "clockwall-sync"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
