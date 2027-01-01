package com.madroid.clockwall.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** Battery level and power state. */
data class BatteryState(val percent: Int, val pluggedIn: Boolean, val charging: Boolean) {
    /** The badge's words, as the web version: "Charging", "Plugged in" or "On battery". */
    val stateText: String get() = if (charging) "Charging" else if (pluggedIn) "Plugged in" else "On battery"
}

/**
 * The battery badge updates the moment the level or charging state changes: ACTION_BATTERY_CHANGED
 * is a sticky broadcast, so the current state arrives straight away too. No polling.
 */
class BatteryMonitor(private val context: Context) {
    val state: Flow<BatteryState?> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) { trySend(read(intent)) }
        }
        val sticky = ContextCompat.registerReceiver(
            context, receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        trySend(sticky?.let(::read))
        awaitClose { context.unregisterReceiver(receiver) }
    }.distinctUntilChanged()

    companion object {
        fun read(i: Intent): BatteryState? {
            val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level < 0 || scale <= 0) return null
            if (!i.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true)) return null   // no battery at all
            val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            // Some drivers keep reporting "charging" for a moment after the cable comes out, so it needs power too.
            val charging = plugged && status == BatteryManager.BATTERY_STATUS_CHARGING
            return BatteryState((level * 100f / scale).toInt().coerceIn(0, 100), plugged, charging)
        }
    }
}
