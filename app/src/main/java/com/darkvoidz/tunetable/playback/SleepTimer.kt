package com.darkvoidz.tunetable.playback

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.exp
import kotlin.math.roundToInt

/** How playback ends when the sleep timer runs out. */
enum class SleepTimerEnding {
    /** The volume falls over the last [SleepTimer.FADE_OUT_DURATION_MS]. */
    FADE,

    /**
     * The record winds down like a turntable switched off: speed and pitch
     * fall together over [SleepTimer.SPIN_DOWN_MS]. See [SleepTimer.spinDownRate].
     */
    SPIN,

    /** Pauses on the dot, with nothing before it. */
    STOP,
}

/**
 * Sleep timer. Holds a deadline; [PlaybackService] watches it and pauses
 * playback once it passes.
 *
 * A deadline rather than a countdown: nothing has to tick for the timer to
 * stay accurate, so it survives the player UI being dismissed, and any
 * observer can work out how long is left for itself. elapsedRealtime, not
 * wall clock, so changing the system time can't cut a timer short.
 */
object SleepTimer {

    /** Deadline on [SystemClock.elapsedRealtime], or null when no timer is set. */
    val deadline = MutableStateFlow<Long?>(null)

    /** The preset that was chosen, so the picker can tick it. Null when off. */
    val minutes = MutableStateFlow<Int?>(null)

    /**
     * Pause when the current track ends instead of after a fixed wait.
     *
     * Deliberately not expressed as a deadline of "duration minus position":
     * seeking, crossfade and a queue that reorders itself would all leave that
     * number wrong, whereas the track ending is an event the player reports.
     */
    val afterTrack = MutableStateFlow(false)

    /**
     * How this timer will end. The spin-down belongs to Turntable mode: with
     * it off, a timer set to spin down fades out instead, as before 2.0, and
     * spins down again once Turntable mode is back on.
     */
    fun ending(): SleepTimerEnding {
        val chosen = com.darkvoidz.tunetable.data.settings.AppSettings.sleepTimerEnding.value
        return if (chosen == SleepTimerEnding.SPIN && !com.darkvoidz.tunetable.data.settings.AppSettings.turntableOn.value) {
            SleepTimerEnding.FADE
        } else {
            chosen
        }
    }

    /** The endings to offer: the spin-down only in Turntable mode. */
    fun endingsOffered(): List<SleepTimerEnding> =
        if (com.darkvoidz.tunetable.data.settings.AppSettings.turntableOn.value) {
            SleepTimerEnding.entries
        } else {
            SleepTimerEnding.entries - SleepTimerEnding.SPIN
        }

    /** Durations offered in the picker. */
    val PRESETS = listOf(15, 30, 45, 60)

    /** The custom picker moves in steps this size, from one step up to [MAX_MINUTES]. */
    const val STEP_MINUTES = 5

    /** Longest custom duration: twelve hours. */
    const val MAX_MINUTES = 720

    /** The custom duration a slider at [fraction] (0..1) of its travel stands for. */
    fun minutesAt(fraction: Float): Int {
        val raw = STEP_MINUTES + fraction.coerceIn(0f, 1f) * (MAX_MINUTES - STEP_MINUTES)
        return (raw / STEP_MINUTES).roundToInt() * STEP_MINUTES
    }

    /** Where [minutes] sits along the custom slider, the inverse of [minutesAt]. */
    fun fractionOf(minutes: Int): Float =
        (minutes - STEP_MINUTES).toFloat() / (MAX_MINUTES - STEP_MINUTES)

    /** Whether any kind of timer is currently armed. */
    val isRunning: Boolean get() = deadline.value != null || afterTrack.value

    fun start(minutes: Int) {
        afterTrack.value = false
        this.minutes.value = minutes
        deadline.value = SystemClock.elapsedRealtime() + minutes * 60_000L
    }

    /** Pause once the track playing right now finishes. */
    fun startAfterTrack() {
        minutes.value = null
        deadline.value = null
        afterTrack.value = true
    }

    fun cancel() {
        minutes.value = null
        deadline.value = null
        afterTrack.value = false
    }

    /** How long is left, or null when no timer is running. */
    fun remainingMs(): Long? =
        deadline.value?.let { (it - SystemClock.elapsedRealtime()).coerceAtLeast(0L) }

    /** Duration of the volume fade-out before playback stops (30 seconds). */
    const val FADE_OUT_DURATION_MS = 30_000L

    /**
     * Volume multiplier (0.0f..1.0f) for [remainingMs] milliseconds before deadline.
     * When fade is active and under [fadeDurationMs], volume decreases linearly to 0.
     */
    fun calculateFadeVolume(
        remainingMs: Long,
        fadeDurationMs: Long = FADE_OUT_DURATION_MS,
        fadeOutEnabled: Boolean = true,
    ): Float {
        if (!fadeOutEnabled || remainingMs >= fadeDurationMs) return 1f
        if (remainingMs <= 0L || fadeDurationMs <= 0L) return 0f
        return (remainingMs.toFloat() / fadeDurationMs.toFloat()).coerceIn(0f, 1f)
    }

    /** How long the spin-down takes, from full speed to the pause. */
    const val SPIN_DOWN_MS = 4_000L

    /**
     * Where the spin-down ends up: a quarter of the speed, two octaves down.
     * Slower than this and the audio path stops being able to follow (the
     * platform's own floor for pitch is a quarter), and by then the volume has
     * all but gone anyway.
     */
    const val SPIN_DOWN_FLOOR = 0.25f

    /** How sharply the platter loses speed: a coasting body slows fastest at first. */
    private const val SPIN_DOWN_DECAY = 3.2

    /** The part of the spin-down, from the end, that the volume falls over. */
    private const val SPIN_DOWN_TAIL = 0.3f

    /**
     * Speed (and pitch) multiplier at [progress] (0..1) through the spin-down.
     *
     * A platter switched off coasts: friction takes away a share of what is
     * left, so the speed falls off exponentially rather than in a straight
     * line. 1 at the start, close to [SPIN_DOWN_FLOOR] at the end.
     */
    fun spinDownRate(progress: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        return SPIN_DOWN_FLOOR + (1f - SPIN_DOWN_FLOOR) * exp(-SPIN_DOWN_DECAY * p).toFloat()
    }

    /**
     * Volume multiplier at [progress] through the spin-down. Full until the
     * last [SPIN_DOWN_TAIL] of it, then down to silence, so the pause lands on
     * nothing rather than cutting off a low growl.
     */
    fun spinDownGain(progress: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        val start = 1f - SPIN_DOWN_TAIL
        if (p <= start) return 1f
        val t = (p - start) / SPIN_DOWN_TAIL
        // Eased, so the drop is heard as the record dying away rather than a fader.
        return (1f - t) * (1f - t)
    }
}
