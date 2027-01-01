package com.madroid.clockwall.tools

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.provider.Settings
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

private val Context.timerStore: DataStore<Preferences> by preferencesDataStore(name = "timer")

/** The timer in its own small store, apart from the settings. */
class DataStoreTimerMemory(private val context: Context) : TimerMemory {
    private object K {
        val boot = intPreferencesKey("boot")
        val total = longPreferencesKey("total")
        val endsAt = longPreferencesKey("endsAt")
        val pausedLeft = longPreferencesKey("pausedLeft")
        val upSince = longPreferencesKey("upSince")
        val lastCustom = longPreferencesKey("lastCustom")
    }

    override suspend fun load(): SavedTimer? {
        val p = context.timerStore.data.first()
        val boot = p[K.boot] ?: return null
        return SavedTimer(boot, p[K.total] ?: 0, p[K.endsAt], p[K.pausedLeft], p[K.upSince], p[K.lastCustom] ?: SavedTimer.DEFAULT_CUSTOM_MS)
    }

    override suspend fun save(t: SavedTimer) {
        context.timerStore.edit { p ->
            p[K.boot] = t.boot
            p[K.total] = t.totalMs
            p[K.lastCustom] = t.lastCustomMs
            fun put(k: Preferences.Key<Long>, v: Long?) { if (v == null) p.remove(k) else p[k] = v }
            put(K.endsAt, t.endsAt)
            put(K.pausedLeft, t.pausedLeft)
            put(K.upSince, t.upSince)
        }
    }
}

/** Counts restarts of the tablet (Android 7 and later), so a timer saved before a reboot is dropped. */
fun bootCount(context: Context): Int = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)

/**
 * A soft two-note chime, made in code so the app carries no sound file: a high note, then a lower one,
 * each a sine with a touch of its octave, a short fade-in and a bell-like fade-out.
 */
object ChimeSound {
    const val RATE = 22_050

    fun pcm(rate: Int = RATE): ShortArray {
        val notes = listOf(0.0 to 1318.51, 0.28 to 1046.50)   // E6, then C6
        val length = 1.6
        val out = ShortArray((length * rate).toInt())
        for (i in out.indices) {
            val t = i.toDouble() / rate
            var v = 0.0
            for ((start, f) in notes) {
                val u = t - start
                if (u < 0) continue
                val attack = min(1.0, u / 0.006)
                val decay = exp(-u * 3.2)
                v += attack * decay * (sin(2 * PI * f * u) + 0.18 * sin(4 * PI * f * u))
            }
            // Fade the very end so there's no click when the sound stops.
            val tail = min(1.0, (length - t) / 0.05)
            out[i] = (v * tail * 0.36 * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }
}

/**
 * Plays [ChimeSound] as an alarm, so it follows the tablet's alarm volume: a muted media volume
 * doesn't silence a kitchen timer.
 */
class AudioChime : Chime {
    private var track: AudioTrack? = null

    private fun track(): AudioTrack? = track ?: runCatching {
        val pcm = ChimeSound.pcm()
        AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(ChimeSound.RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(pcm.size * 2)
            .build()
            .also { it.write(pcm, 0, pcm.size) }
    }.getOrNull().also { track = it }

    override fun play() {
        val t = track() ?: return
        runCatching {
            if (t.playState == AudioTrack.PLAYSTATE_PLAYING) t.stop()
            t.reloadStaticData()
            t.play()
        }
    }

    override fun stop() {
        val t = track ?: return
        runCatching { if (t.playState == AudioTrack.PLAYSTATE_PLAYING) t.stop() }
    }
}
