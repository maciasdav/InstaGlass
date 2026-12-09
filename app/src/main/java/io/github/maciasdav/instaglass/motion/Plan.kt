package io.github.maciasdav.instaglass.motion

import android.animation.ValueAnimator
import android.os.SystemClock

/**
 * The full state of a simulation (each spring's value and velocity) over a
 * running animation. Views only get the resulting properties; this tells us
 * where to start from if a new command arrives halfway, with no jump and
 * keeping the velocity.
 */
internal class Plan(private val state: Array<Track>) {

    private val startMs = SystemClock.uptimeMillis()
    private val durationScale = ValueAnimator.getDurationScale().takeIf { it > 0f } ?: 1f
    private val durationMs = state.maxOf { it.durationMs }

    private fun elapsed(now: Long) = (now - startMs) / durationScale.toDouble()

    fun isActive(now: Long = SystemClock.uptimeMillis()) = elapsed(now) < durationMs

    /** State variable [index] at [now]. */
    fun at(index: Int, now: Long = SystemClock.uptimeMillis()): Double =
        state[index].at(elapsed(now)).toDouble()
}
