package com.madroid.clockwall.kiosk

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.madroid.clockwall.ClockWallApp
import com.madroid.clockwall.MainActivity
import com.madroid.clockwall.data.DisplayMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Ends "Leave kiosk for 10 minutes", and after a restart or an update makes sure kiosk comes back.
 * Not exported: only our own alarm and the system's boot broadcast reach it.
 * A device owner may open its activity from the background, so the wall returns even from another app.
 */
class RelockReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in listOf(ACTION, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED)) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try { relockIfDue(context) } finally { pending.finish() }
        }
    }

    companion object {
        const val ACTION = "com.madroid.clockwall.action.RELOCK"

        /** If kiosk is chosen and its pause is over, opens the wall, which locks as it comes to the front. */
        suspend fun relockIfDue(context: Context) {
            val app = context.applicationContext as? ClockWallApp ?: return
            val settings = app.graph.settings.settings.first()
            val kiosk = Kiosk(app)
            if (settings.displayMode != DisplayMode.KIOSK || !settings.setupDone || !kiosk.isDeviceOwner) return
            val until = app.graph.kiosk.pausedUntil.first()
            if (System.currentTimeMillis() < until) {
                kiosk.scheduleRelock(until)
            } else {
                app.startActivity(
                    Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                )
            }
        }
    }
}
