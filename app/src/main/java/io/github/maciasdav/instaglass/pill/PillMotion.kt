package io.github.maciasdav.instaglass.pill

import android.animation.ValueAnimator
import android.graphics.Rect
import android.os.SystemClock
import android.view.Choreographer
import android.view.View
import io.github.maciasdav.instaglass.core.GlassLog
import io.github.maciasdav.instaglass.core.safe
import io.github.maciasdav.instaglass.motion.Plan
import io.github.maciasdav.instaglass.motion.Prop
import io.github.maciasdav.instaglass.motion.PropertyPlayer
import io.github.maciasdav.instaglass.motion.Spring
import io.github.maciasdav.instaglass.motion.Track
import io.github.maciasdav.instaglass.settings.GlassParams
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min

/** Commands to the pill. Main thread. */
internal interface PillControl {
    /** The tab it is heading to (or sitting on). */
    val index: Int
    val isDragging: Boolean
    /** The animation runs on the RenderThread: it doesn't freeze if Instagram blocks its thread. */
    val usesRenderThread: Boolean
    fun animateTo(next: Int)
    fun startDrag()
    /** The finger is at [position] tab steps. */
    fun dragTo(position: Float)
    /** The finger lifted: settle on [next]. */
    fun release(next: Int)
}

/**
 * The pill's motion. Positions are in "tab steps" (0 = the first tab).
 * Three quantities, each with its own spring:
 *  - position: travels to [index] (~0.4 s, almost no bounce);
 *  - lift: grows on departure and settles on landing, with a little bounce;
 *    a bit more damped across the bar than along it;
 *  - stretch: the faster it goes, the longer it gets, and slightly flatter
 *    ([GlassParams.PILL_SQUASH]).
 *
 * Without a finger, every command simulates the whole trip at once
 * ([Track.bake]) and hands it to the RenderThread. With a finger on it, it's
 * simulated frame by frame on the main thread (which isn't blocked then).
 */
internal class PillMotion(
    private val view: View,
    initialIndex: Int,
    renderThread: Boolean,
) : PillControl {

    private val player = PropertyPlayer(view, renderThread)
    override val usesRenderThread = renderThread && PropertyPlayer.RenderThread.available

    override var index = initialIndex
        private set

    override var isDragging = false
        private set

    var geometry: PillGeometry? = null
        private set

    private val travel = Spring.ios(TRAVEL_RESPONSE, TRAVEL_DAMPING).apply { reset(initialIndex.toDouble()) }
    private val liftAlong = Spring.ios(LIFT_RESPONSE, LIFT_DAMPING_ALONG)
    private val liftAcross = Spring.ios(LIFT_RESPONSE, LIFT_DAMPING_ACROSS)
    private var stretch = 0.0
    private var fingerTarget = 0.0

    /** The running animation when no finger holds it. */
    private var plan: Plan? = null

    private val restRect = Rect()

    // ---- Commands ----

    override fun animateTo(next: Int) {
        if (next == index && !isDragging) return
        if (!animationsEnabled()) {
            snapTo(next)
            return
        }
        // Before changing [index]: at rest, the current position is the previous tab.
        loadCurrent()
        index = next
        travel.target = next.toDouble()
        lift(true)
        GlassLog.trace("pill -> $next from ${"%.2f".format(travel.value)}")
        play()
    }

    override fun startDrag() {
        loadCurrent()
        cancelPlan()
        isDragging = true
        fingerTarget = travel.value
        travel.velocity = 0.0
        lift(animationsEnabled())
        startLive()
    }

    override fun dragTo(position: Float) {
        if (isDragging) fingerTarget = position.toDouble()
    }

    override fun release(next: Int) {
        if (!isDragging) return
        isDragging = false
        stopLive()
        index = next
        if (!animationsEnabled()) {
            snapTo(next)
            return
        }
        travel.target = next.toDouble()
        play()
    }

    /** Puts the pill on [target], at rest. */
    fun snapTo(target: Int) {
        stopLive()
        cancelPlan()
        isDragging = false
        index = target
        rest()
        applyLive()
    }

    /** It's moving (or a finger holds it). */
    fun isMoving(now: Long = SystemClock.uptimeMillis()) = isDragging || plan?.isActive(now) == true

    /** When the bar is torn down. */
    fun stop() {
        stopLive()
        cancelPlan()
    }

    /**
     * The bar's layout changed (tabs, capsule or settings): lay the view out
     * again and, if it was moving, redo the rest of the trip with the new
     * geometry from where it is.
     */
    fun updateGeometry(next: PillGeometry) {
        if (next.sameAs(geometry)) return
        geometry = next
        if (next.restRect(restRect)) {
            view.layout(restRect.left, restRect.top, restRect.right, restRect.bottom)
            view.pivotX = restRect.width() / 2f
            view.pivotY = restRect.height() / 2f
        }
        index = index.coerceIn(0, (next.count - 1).coerceAtLeast(0))
        when {
            isDragging -> applyLive()
            plan?.isActive() == true -> {
                loadCurrent()
                travel.target = index.toDouble()
                play()
            }
            else -> {
                rest()
                applyLive()
            }
        }
    }

    // ---- Simulation ----

    /** Loads what is on screen right now into the springs. */
    private fun loadCurrent() {
        if (isDragging) return
        val p = plan
        val now = SystemClock.uptimeMillis()
        if (p == null || !p.isActive(now)) {
            rest()
            return
        }
        travel.value = p.at(S_POS, now)
        travel.velocity = p.at(S_POS_V, now)
        liftAlong.value = p.at(S_LIFT_A, now)
        liftAlong.velocity = p.at(S_LIFT_A_V, now)
        liftAcross.value = p.at(S_LIFT_C, now)
        liftAcross.velocity = p.at(S_LIFT_C_V, now)
        stretch = p.at(S_STRETCH, now)
        lift(p.at(S_LIFT_TARGET, now) > 0.5)
    }

    /** At rest on [index]. */
    private fun rest() {
        travel.reset(index.toDouble())
        liftAlong.reset(0.0)
        liftAcross.reset(0.0)
        stretch = 0.0
    }

    private fun lift(up: Boolean) {
        val target = if (up) 1.0 else 0.0
        liftAlong.target = target
        liftAcross.target = target
    }

    /** Advances [dt] seconds. False once nothing is moving anymore. */
    private fun step(dt: Double): Boolean {
        if (isDragging) {
            // Under the finger: follow it with a short lag, no spring.
            val before = travel.value
            travel.value += (fingerTarget - travel.value) * (1 - exp(-dt / FINGER_LAG))
            travel.target = travel.value
            travel.velocity = if (dt > 0) (travel.value - before) / dt else 0.0
        } else {
            travel.step(dt)
            // Land when it's almost there.
            if (abs(travel.target - travel.value) < LAND_DISTANCE) lift(false)
        }
        liftAlong.step(dt)
        liftAcross.step(dt)

        // Stretch from the speed (in dp/s), smoothed so it doesn't jitter.
        val g = geometry
        val speedDp = if (g == null) 0.0 else abs(travel.velocity) * g.stepPx / g.density
        val wanted = min(speedDp * STRETCH_PER_DP_S, MAX_STRETCH)
        stretch += (wanted - stretch) * (1 - exp(-dt / STRETCH_SMOOTHING))

        val settled = !isDragging && travel.isAtRest && liftAlong.isAtRest && liftAcross.isAtRest &&
            liftAlong.target == 0.0 && stretch < 0.0005
        if (settled) {
            travel.reset(travel.target)
            stretch = 0.0
        }
        return !settled
    }

    /** The view properties for the current state: offset and scales. */
    private fun props(out: FloatArray, offset: Int) {
        val g = geometry
        if (g == null) {
            out[offset] = 0f
            out[offset + 1] = 1f
            out[offset + 2] = 1f
            return
        }
        val k = g.liftFactor - 1f
        out[offset] = g.offsetAt(travel.value)
        out[offset + 1] = ((1 + k * liftAlong.value) * (1 + stretch)).toFloat()
        out[offset + 2] = ((1 + k * liftAcross.value) * (1 - GlassParams.PILL_SQUASH * stretch)).toFloat()
    }

    private fun alongProp() = if (geometry?.vertical == true) Prop.TRANSLATION_Y else Prop.TRANSLATION_X
    private fun scaleAlong() = if (geometry?.vertical == true) Prop.SCALE_Y else Prop.SCALE_X
    private fun scaleAcross() = if (geometry?.vertical == true) Prop.SCALE_X else Prop.SCALE_Y

    /** Simulates the whole trip from the current state and hands it to the view. */
    private fun play() {
        if (geometry == null) {
            rest()
            applyLive()
            return
        }
        val tracks = Track.bake(
            STATE_SIZE + 3,
            sample = { out ->
                out[S_POS] = travel.value.toFloat()
                out[S_POS_V] = travel.velocity.toFloat()
                out[S_LIFT_A] = liftAlong.value.toFloat()
                out[S_LIFT_A_V] = liftAlong.velocity.toFloat()
                out[S_LIFT_C] = liftAcross.value.toFloat()
                out[S_LIFT_C_V] = liftAcross.velocity.toFloat()
                out[S_STRETCH] = stretch.toFloat()
                out[S_LIFT_TARGET] = liftAlong.target.toFloat()
                props(out, STATE_SIZE)
            },
            step = ::step,
        )
        plan = Plan(tracks.copyOfRange(0, STATE_SIZE))
        player.play(alongProp(), tracks[STATE_SIZE])
        player.play(scaleAlong(), tracks[STATE_SIZE + 1])
        player.play(scaleAcross(), tracks[STATE_SIZE + 2])
        // The view now holds the final values: leave the springs the same.
        rest()
    }

    private fun cancelPlan() {
        plan = null
        player.cancelAll()
    }

    private val buffer = FloatArray(3)

    /** Puts the springs' state on the view, without animation. */
    private fun applyLive() {
        props(buffer, 0)
        player.set(alongProp(), buffer[0])
        player.set(scaleAlong(), buffer[1])
        player.set(scaleAcross(), buffer[2])
        // The cross axis never moves.
        player.set(if (alongProp() == Prop.TRANSLATION_X) Prop.TRANSLATION_Y else Prop.TRANSLATION_X, 0f)
    }

    // ---- Finger loop (main thread) ----

    private var live = false
    private var lastFrameNanos = -1L
    private val frame = Choreographer.FrameCallback { now -> safe("pill frame") { onFrame(now) } }

    private fun startLive() {
        if (live) return
        live = true
        lastFrameNanos = -1L
        Choreographer.getInstance().postFrameCallback(frame)
    }

    private fun stopLive() {
        if (!live) return
        live = false
        Choreographer.getInstance().removeFrameCallback(frame)
    }

    private fun onFrame(now: Long) {
        if (!live) return
        val dt = if (lastFrameNanos < 0) 0.0 else min((now - lastFrameNanos) / 1e9, MAX_FRAME)
        lastFrameNanos = now
        step(dt)
        applyLive()
        Choreographer.getInstance().postFrameCallback(frame)
    }

    private fun animationsEnabled() = ValueAnimator.areAnimatorsEnabled()

    private companion object {
        const val TRAVEL_RESPONSE = 0.4
        const val TRAVEL_DAMPING = 0.85
        const val LIFT_RESPONSE = 0.3
        const val LIFT_DAMPING_ALONG = 0.55
        const val LIFT_DAMPING_ACROSS = 0.7

        /** At this distance from the target (in tabs) the pill starts landing. */
        const val LAND_DISTANCE = 0.12

        /** Lag when following the finger, in seconds. */
        const val FINGER_LAG = 0.04

        /** Stretch per dp/s of speed, its maximum (12 %) and its smoothing. */
        const val STRETCH_PER_DP_S = 0.00006
        const val MAX_STRETCH = 0.12
        const val STRETCH_SMOOTHING = 0.06

        /** A very long frame (app paused) must not fling the pill. */
        const val MAX_FRAME = 0.1

        // State variables saved in the plan.
        const val S_POS = 0
        const val S_POS_V = 1
        const val S_LIFT_A = 2
        const val S_LIFT_A_V = 3
        const val S_LIFT_C = 4
        const val S_LIFT_C_V = 5
        const val S_STRETCH = 6
        const val S_LIFT_TARGET = 7
        const val STATE_SIZE = 8
    }
}
