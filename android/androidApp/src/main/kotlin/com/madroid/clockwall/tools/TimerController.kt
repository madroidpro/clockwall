package com.madroid.clockwall.tools

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Where the timer is. */
sealed interface TimerState {
    data object Idle : TimerState

    /** Running or paused. */
    data class Active(val countdown: Countdown) : TimerState

    /** Time's up: on screen until dismissed, chiming for its first [TimerController.RING_MS]. [since] is when it went off. */
    data class Up(val totalMs: Long, val since: Long) : TimerState {
        fun chiming(now: Long) = now - since < TimerController.RING_MS
    }
}

/** What the timer screens can ask for. */
interface TimerActions {
    fun start(durationMs: Long)
    /** Start with the + and − buttons' time, which is remembered for next time. */
    fun startCustom(durationMs: Long)
    fun pause()
    fun resume()
    fun plusMinute()
    fun cancel()
    fun dismiss()
}

/** The timer as saved, so it carries on after the app is closed or restarted (but not after a reboot). */
data class SavedTimer(
    val boot: Int,
    val totalMs: Long = 0,
    val endsAt: Long? = null,
    val pausedLeft: Long? = null,
    val upSince: Long? = null,
    val lastCustomMs: Long = DEFAULT_CUSTOM_MS,
) {
    companion object { const val DEFAULT_CUSTOM_MS = 12 * 60_000L + 30_000L }
}

interface TimerMemory {
    suspend fun load(): SavedTimer?
    suspend fun save(t: SavedTimer)
}

/** Plays the chime once; called every [TimerController.CHIME_EVERY_MS] while the timer is ringing. */
interface Chime {
    fun play()
    fun stop()
}

/**
 * The one kitchen timer, shared by the wall, Settings and the screen saver. It lives as long as the app's
 * process, so the chime still goes off while Settings or the screen saver is showing.
 *
 * [elapsed] is a clock that never jumps (time since boot); [boot] tells one boot from the next, because that
 * clock starts again from zero after a restart, and a timer saved before it would be meaningless.
 */
class TimerController(
    private val scope: CoroutineScope,
    private val memory: TimerMemory,
    private val chime: Chime,
    val elapsed: () -> Long,
    private val boot: () -> Int,
) : TimerActions {
    private val _state = MutableStateFlow<TimerState>(TimerState.Idle)
    val state: StateFlow<TimerState> = _state

    private val _lastCustom = MutableStateFlow(SavedTimer.DEFAULT_CUSTOM_MS)
    /** The last time set with the + and − buttons, offered again next time. */
    val lastCustom: StateFlow<Long> = _lastCustom

    private var job: Job? = null
    private val restored = Job()

    init {
        scope.launch {
            try { memory.load()?.let { restore(it) } } finally { restored.complete() }
            follow()
        }
    }

    private fun restore(t: SavedTimer) {
        _lastCustom.value = t.lastCustomMs
        if (t.boot != boot() || t.totalMs <= 0 || _state.value != TimerState.Idle) return
        val now = elapsed()
        _state.value = when {
            t.upSince != null -> TimerState.Up(t.totalMs, t.upSince)
            t.pausedLeft != null -> TimerState.Active(Countdown(t.totalMs, pausedLeft = t.pausedLeft))
            t.endsAt != null && t.endsAt <= now -> TimerState.Up(t.totalMs, t.endsAt)    // went off while the app was closed
            t.endsAt != null -> TimerState.Active(Countdown(t.totalMs, endsAt = t.endsAt))
            else -> TimerState.Idle
        }
    }

    override fun start(durationMs: Long) = set(TimerState.Active(Countdown.start(durationMs, elapsed())))

    override fun startCustom(durationMs: Long) {
        _lastCustom.value = durationMs
        start(durationMs)
    }

    override fun pause() = update { it.pause(elapsed()) }
    override fun resume() = update { it.resume(elapsed()) }
    override fun plusMinute() {
        when (val s = _state.value) {
            is TimerState.Active -> set(TimerState.Active(s.countdown.plusMinute(elapsed())))
            // "+1 min" on the Time's up screen: a fresh minute.
            is TimerState.Up -> set(TimerState.Active(Countdown.start(Countdown.MINUTE, elapsed())))
            TimerState.Idle -> {}
        }
    }
    override fun cancel() = set(TimerState.Idle)
    override fun dismiss() = set(TimerState.Idle)

    private fun update(change: (Countdown) -> Countdown) {
        val s = _state.value as? TimerState.Active ?: return
        set(TimerState.Active(change(s.countdown)))
    }

    private fun set(s: TimerState) {
        _state.value = s
        save()
        follow()
    }

    /** Waits for the timer to go off, then chimes every 2 seconds for a minute. */
    private fun follow() {
        job?.cancel()
        chime.stop()
        val s = _state.value
        job = scope.launch {
            restored.join()
            when (s) {
                is TimerState.Active -> if (!s.countdown.paused) {
                    delay(s.countdown.left(elapsed()))
                    if (_state.value == s) set(TimerState.Up(s.countdown.totalMs, s.countdown.endsAt!!))
                }
                is TimerState.Up -> {
                    while (isActive && s.chiming(elapsed())) {
                        chime.play()
                        delay(CHIME_EVERY_MS)
                    }
                    chime.stop()    // still on screen, now quiet, until someone dismisses it
                }
                TimerState.Idle -> {}
            }
        }
    }

    private fun save() {
        val s = _state.value
        val t = SavedTimer(
            boot = boot(),
            totalMs = when (s) { is TimerState.Active -> s.countdown.totalMs; is TimerState.Up -> s.totalMs; TimerState.Idle -> 0 },
            endsAt = (s as? TimerState.Active)?.countdown?.endsAt,
            pausedLeft = (s as? TimerState.Active)?.countdown?.pausedLeft,
            upSince = (s as? TimerState.Up)?.since,
            lastCustomMs = _lastCustom.value,
        )
        scope.launch { runCatching { memory.save(t) } }
    }

    companion object {
        const val RING_MS = 60_000L
        const val CHIME_EVERY_MS = 2_000L
    }
}
