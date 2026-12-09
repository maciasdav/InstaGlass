package io.github.maciasdav.instaglass.motion

import android.animation.Animator
import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.os.SystemClock
import android.view.View
import android.view.animation.LinearInterpolator
import io.github.maciasdav.instaglass.core.GlassLog
import java.lang.reflect.Constructor
import java.lang.reflect.Method

/** The View properties that get animated. */
internal enum class Prop {
    TRANSLATION_X, TRANSLATION_Y, SCALE_X, SCALE_Y;

    fun get(v: View): Float = when (this) {
        TRANSLATION_X -> v.translationX
        TRANSLATION_Y -> v.translationY
        SCALE_X -> v.scaleX
        SCALE_Y -> v.scaleY
    }

    fun set(v: View, value: Float) {
        when (this) {
            TRANSLATION_X -> v.translationX = value
            TRANSLATION_Y -> v.translationY = value
            SCALE_X -> v.scaleX = value
            SCALE_Y -> v.scaleY = value
        }
    }

    /** Distance to the fake start value (see [RenderThread.start]). */
    val span: Float
        get() = if (this == TRANSLATION_X || this == TRANSLATION_Y) 4096f else 4f
}

/**
 * Plays [Track]s on a view's properties and always knows what value is on
 * screen.
 *
 * With the RenderThread, Android runs the animation on its drawing thread
 * (the same mechanism as the ripple): it keeps going even if Instagram
 * blocks the main thread. From the moment it starts, the View already
 * returns the final value, so the visible value comes from the track, not
 * from the view. Without the RenderThread, a plain ValueAnimator on the main
 * thread.
 *
 * Main thread only.
 */
internal class PropertyPlayer(private val view: View, private val renderThread: Boolean) {

    private class Running(val track: Track, val startMs: Long, val durationScale: Float, val animator: Animator) {
        fun elapsed(now: Long) = (now - startMs) / durationScale.toDouble()
        fun isActive(now: Long) = elapsed(now) < track.durationMs
    }

    private val running = arrayOfNulls<Running>(Prop.entries.size)

    /** Runs [prop] along [track] from now on. A previous animation of [prop] is cut. */
    fun play(prop: Prop, track: Track) {
        cancel(prop)
        val scale = ValueAnimator.getDurationScale()
        if (track.durationMs <= 0 || scale <= 0f || !view.isAttachedToWindow) {
            prop.set(view, track.end)
            return
        }
        val animator = (if (renderThread) RenderThread.start(view, prop, track) else null)
            ?: mainThread(prop, track)
        running[prop.ordinal] = Running(track, SystemClock.uptimeMillis(), scale, animator)
    }

    /** Sets [prop] to [value] right away, cutting its animation. */
    fun set(prop: Prop, value: Float) {
        cancel(prop)
        if (prop.get(view) != value) prop.set(view, value)
    }

    /** The value on screen right now. */
    fun value(prop: Prop, now: Long = SystemClock.uptimeMillis()): Float {
        val r = running[prop.ordinal] ?: return prop.get(view)
        return if (r.isActive(now)) r.track.at(r.elapsed(now)) else r.track.end
    }

    fun isAnimating(now: Long = SystemClock.uptimeMillis()): Boolean =
        running.any { it != null && it.isActive(now) }

    /** Cuts [prop]'s animation, leaving it where it is on screen now. */
    fun cancel(prop: Prop) {
        val r = running[prop.ordinal] ?: return
        val now = SystemClock.uptimeMillis()
        val current = if (r.isActive(now)) r.track.at(r.elapsed(now)) else r.track.end
        running[prop.ordinal] = null
        try {
            r.animator.cancel()
        } catch (t: Throwable) {
            GlassLog.w("could not cancel an animation", t)
        }
        prop.set(view, current)
    }

    fun cancelAll() = Prop.entries.forEach(::cancel)

    private fun mainThread(prop: Prop, track: Track): Animator =
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = track.durationMs
            interpolator = LinearInterpolator()
            addUpdateListener { prop.set(view, track.at(it.animatedFraction.toDouble() * track.durationMs)) }
            start()
        }

    /**
     * android.view.RenderNodeAnimator (hidden, via reflection). Animates a
     * property of a view's RenderNode from a start value to an end value
     * along an interpolator, which Android turns into a lookup table for the
     * RenderThread.
     */
    object RenderThread {
        private val cls: Class<*>? = try {
            Class.forName("android.view.RenderNodeAnimator")
        } catch (t: Throwable) {
            null
        }

        private val ctor: Constructor<*>? = try {
            cls?.getDeclaredConstructor(Int::class.javaPrimitiveType, Float::class.javaPrimitiveType)
                ?.apply { isAccessible = true }
        } catch (t: Throwable) {
            null
        }

        private val setTarget: Method? = method("setTarget", View::class.java)
        private val setStartValue: Method? = method("setStartValue", Float::class.javaPrimitiveType!!)

        private val codes: List<Int?> = Prop.entries.map { prop ->
            try {
                cls?.getField(prop.name)?.getInt(null)
            } catch (t: Throwable) {
                null
            }
        }

        val available: Boolean =
            (ctor != null && setTarget != null && setStartValue != null && codes.none { it == null }).also {
                GlassLog.i("RenderThread animation: ${if (it) "available" else "NOT available"}")
            }

        /**
         * The animation goes from a start value to an end value, linear in the
         * interpolator's output. A track can start and end on the same value
         * (the pill grows and comes back), so a fake start is set [Prop.span]
         * below the end, and the interpolator returns where the track falls
         * between that point and the end.
         */
        fun start(view: View, prop: Prop, track: Track): Animator? {
            if (!available) return null
            return try {
                val end = track.end
                val span = prop.span
                val from = end - span
                val animator = ctor!!.newInstance(codes[prop.ordinal], end) as Animator
                setStartValue!!.invoke(animator, from)
                animator.duration = track.durationMs
                val total = track.durationMs.toDouble()
                animator.interpolator = TimeInterpolator { f -> (track.at(f * total) - from) / span }
                setTarget!!.invoke(animator, view)
                animator.start()
                animator
            } catch (t: Throwable) {
                GlassLog.w("RenderThread animation failed; using the main thread", t)
                null
            }
        }

        private fun method(name: String, vararg params: Class<*>): Method? = try {
            cls?.getMethod(name, *params)?.apply { isAccessible = true }
        } catch (t: Throwable) {
            null
        }
    }
}
