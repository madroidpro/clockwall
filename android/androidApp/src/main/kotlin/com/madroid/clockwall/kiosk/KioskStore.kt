package com.madroid.clockwall.kiosk

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** What the PIN pad is told after a try. */
sealed interface PinCheck {
    data object Ok : PinCheck
    /** Wrong. [waitMs] is 0 while there are free tries left. */
    data class Wrong(val triesLeft: Int, val waitMs: Long) : PinCheck
    /** Still waiting after earlier wrong tries; the PIN wasn't checked. */
    data class Wait(val waitMs: Long) : PinCheck
}

/** The kiosk PIN and its lockout. An interface so the PIN pad can be tested without DataStore. */
interface PinKeeper {
    /** The saved PIN's length, or null when no PIN is set. */
    val pinLength: Flow<Int?>
    suspend fun setPin(pin: String)
    suspend fun check(pin: String): PinCheck
    /** How long until the next try is allowed, 0 if now. */
    suspend fun waitRemaining(): Long
}

private val Context.kioskStore: DataStore<Preferences> by preferencesDataStore(name = "kiosk")

/**
 * The PIN hash, the count of wrong tries and the lockout end, plus whether kiosk policies are in force.
 * Kept apart from the ordinary settings so nothing else ever reads or writes them.
 */
class KioskStore(private val context: Context, private val now: () -> Long = System::currentTimeMillis) : PinKeeper {
    private object K {
        val pin = stringPreferencesKey("pin")
        val failures = intPreferencesKey("failures")
        val lockedUntil = longPreferencesKey("lockedUntil")
        val applied = booleanPreferencesKey("applied")
        val pausedUntil = longPreferencesKey("pausedUntil")
    }

    private val data get() = context.kioskStore.data

    override val pinLength: Flow<Int?> = data.map { PinRecord.decode(it[K.pin])?.length }

    /** Kiosk policies (lock task, persistent home, status bar…) were put in force and not yet undone. */
    val applied: Flow<Boolean> = data.map { it[K.applied] ?: false }
    suspend fun setApplied(on: Boolean) { context.kioskStore.edit { it[K.applied] = on } }

    /** While "Leave kiosk for 10 minutes" runs: when it ends, else 0. */
    val pausedUntil: Flow<Long> = data.map { it[K.pausedUntil] ?: 0L }
    suspend fun setPausedUntil(t: Long) { context.kioskStore.edit { it[K.pausedUntil] = t } }

    override suspend fun setPin(pin: String) {
        val record = withContext(Dispatchers.Default) { Pin.create(pin) }
        context.kioskStore.edit {
            it[K.pin] = record.encode()
            it[K.failures] = 0
            it.remove(K.lockedUntil)
        }
    }

    override suspend fun waitRemaining(): Long {
        val p = data.first()
        return remaining(p[K.lockedUntil] ?: 0L, p[K.failures] ?: 0)
    }

    /** A lockout can't outlast its own length, so turning the clock back doesn't stretch it. */
    private fun remaining(lockedUntil: Long, failures: Int): Long {
        val left = lockedUntil - now()
        return left.coerceIn(0L, Pin.waitAfter(failures))
    }

    override suspend fun check(pin: String): PinCheck {
        val p = data.first()
        val failures = p[K.failures] ?: 0
        val wait = remaining(p[K.lockedUntil] ?: 0L, failures)
        if (wait > 0) return PinCheck.Wait(wait)
        val record = PinRecord.decode(p[K.pin]) ?: return PinCheck.Wrong(0, 0)
        val ok = withContext(Dispatchers.Default) { Pin.matches(record, pin) }
        if (ok) {
            context.kioskStore.edit { it[K.failures] = 0; it.remove(K.lockedUntil) }
            return PinCheck.Ok
        }
        val f = failures + 1
        val waitMs = Pin.waitAfter(f)
        context.kioskStore.edit {
            it[K.failures] = f
            if (waitMs > 0) it[K.lockedUntil] = now() + waitMs
        }
        return PinCheck.Wrong((Pin.FREE_TRIES - f).coerceAtLeast(0), waitMs)
    }
}
