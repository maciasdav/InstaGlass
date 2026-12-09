package io.github.maciasdav.instaglass.bar

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.RectF
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import io.github.maciasdav.instaglass.core.GlassLog
import io.github.maciasdav.instaglass.core.Ig
import io.github.maciasdav.instaglass.core.safe
import io.github.maciasdav.instaglass.pill.PillControl
import io.github.maciasdav.instaglass.settings.GlassParams
import android.view.ViewConfiguration
import android.view.ViewGroup
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Invisible layer on top of the bar that lets you drag the pill.
 *
 * Every touch on the bar goes through here and is forwarded as is, so tap,
 * long press and double tap keep working like in Instagram. Only when the
 * finger slides horizontally past the system touch slop does the bar get a
 * CANCEL and the gesture starts moving the pill. On release, if the pill
 * ended on another tab, a tap on it is simulated: Instagram switches tabs
 * its normal way.
 *
 * On release, passing 30 % of the way to the next tab is enough to switch
 * to it. Past the first or last tab the pill resists: it only moves a third
 * of what the finger does.
 */
@SuppressLint("ViewConstructor")
internal class DragLayer(
    context: Context,
    private val bar: ViewGroup,
    private val tabs: List<View>,
    private val motion: PillControl,
    /** The whole bar's reaction to the finger (grow, glow, follow); null = none. */
    private val press: BarTransform?,
    /** Side rail: drags vertically and only responds over the tabs. */
    private val vertical: Boolean = false,
    /**
     * The capsule in bar coordinates. With Instagram's floating bar the bar is
     * taller than the capsule: outside of it the touch goes on its way.
     */
    private val capsule: ((RectF) -> Boolean)? = null,
) : View(context) {

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val hitRect = Rect()
    private val capsuleRect = RectF()
    private val inverse = Matrix()
    private val point = FloatArray(2)

    private var tracking = false
    private var dragging = false
    private var downX = 0f
    private var downY = 0f
    private var startIndex = 0
    private var lastHapticTab = 0

    /** Deferred tap on another tab, waiting to be delivered (see [deferTap]). */
    private var pendingTap: Runnable? = null

    /** Where the finger touched down along the tabs, in bar coordinates. */
    private var downAlongBar = 0f
    /** The pill jumped to the finger when the drag started (the finger started away from it). */
    private var grabbed = false
    /** Pill position (tab steps) when the finger was where it started. */
    private var anchor = 0f

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /**
     * No size of its own: it only takes what the container gives it exactly.
     * The side rail's column is wrap_content; with the default measure this
     * layer would ask for all the available width, the column would grow to
     * fill the screen and push Instagram's content out of view. FrameLayout
     * measures MATCH_PARENT children again with its final size.
     */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(exactOrZero(widthMeasureSpec), exactOrZero(heightMeasureSpec))
    }

    private fun exactOrZero(spec: Int): Int =
        if (MeasureSpec.getMode(spec) == MeasureSpec.EXACTLY) MeasureSpec.getSize(spec) else 0

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean = try {
        handle(event)
    } catch (t: Throwable) {
        GlassLog.w("pill drag failed", t)
        tracking = false
        dragging = false
        false
    }

    private fun handle(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!bar.isShown || !overBar(event)) return false
                // A new touch before the deferred one arrived: deliver it now, in order.
                flushPendingTap()
                tracking = true
                dragging = false
                downX = event.x
                downY = event.y
                toBar(event.x, event.y)
                downAlongBar = if (vertical) point[1] else point[0]
                press?.down(point[0], point[1])
                forward(event)
            }

            MotionEvent.ACTION_MOVE -> {
                if (!tracking) return false
                toBar(event.x, event.y)
                press?.move(point[0], point[1], event.x - downX, event.y - downY)
                if (!dragging) {
                    // along the tabs / across them
                    val along = along(event)
                    val across = if (vertical) event.x - downX else event.y - downY
                    if (abs(along) > slop && abs(along) > abs(across) && tabs.size > 1) {
                        beginDrag(event)
                    } else {
                        forward(event)
                    }
                }
                if (dragging) dragTo(along(event))
            }

            MotionEvent.ACTION_UP -> {
                if (!tracking) return false
                tracking = false
                press?.up()
                when {
                    dragging -> endDrag(along(event))
                    !deferTap(event) -> forward(event)
                }
            }

            MotionEvent.ACTION_CANCEL -> {
                if (!tracking) return false
                tracking = false
                press?.up()
                if (dragging) {
                    dragging = false
                    motion.release(startIndex)
                } else {
                    forward(event)
                }
            }

            else -> if (tracking && !dragging) forward(event)
        }
        return true
    }

    private fun beginDrag(event: MotionEvent) {
        dragging = true
        // The bar stops seeing the gesture: no button stays pressed.
        val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
        forward(cancel)
        cancel.recycle()
        // Don't let Instagram's container (swipe to camera/messages) steal it.
        parent?.requestDisallowInterceptTouchEvent(true)
        startIndex = motion.index
        // If the finger started away from the pill, the pill jumps to it and
        // follows from there (like iOS). If it started on it, it's dragged
        // from where it is.
        val finger = tabPosition(downAlongBar).coerceIn(0f, tabs.lastIndex.toFloat())
        grabbed = abs(finger - startIndex) > GRAB_DISTANCE
        anchor = if (grabbed) finger else startIndex.toFloat()
        lastHapticTab = anchor.roundToInt()
        motion.startDrag()
        if (grabbed) motion.dragTo(anchor)
    }

    /** Where the pill ends up, in tab steps, with resistance past the ends. */
    private fun dragPosition(rawDx: Float): Float {
        val step = tabStep()
        if (step <= 0f) return anchor
        val raw = anchor + rawDx * direction() / step
        val last = tabs.lastIndex.toFloat()
        return when {
            raw < 0f -> raw * EDGE_RESISTANCE
            raw > last -> last + (raw - last) * EDGE_RESISTANCE
            else -> raw
        }
    }

    private fun dragTo(rawDx: Float) {
        val position = dragPosition(rawDx)
        motion.dragTo(position)

        val approximateTab = position.coerceIn(0f, tabs.lastIndex.toFloat()).roundToInt()
        if (approximateTab != lastHapticTab) {
            bar.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            lastHapticTab = approximateTab
        }
    }

    private fun endDrag(rawDx: Float) {
        dragging = false
        val newIndex = if (grabbed) {
            // Grabbed from afar: it stays on the tab closest to where it was released.
            dragPosition(rawDx).roundToInt()
        } else {
            val step = tabStep()
            val ratio = if (step > 0f) rawDx * direction() / step else 0f
            val shift = when {
                ratio > SWITCH_THRESHOLD -> maxOf(1, ratio.roundToInt())
                ratio < -SWITCH_THRESHOLD -> minOf(-1, ratio.roundToInt())
                else -> 0
            }
            startIndex + shift
        }.coerceIn(0, tabs.lastIndex)
        if (Ig.nameOf(tabs[newIndex]) in Ig.NO_PILL_TABS) {
            // "Create" opens another screen, it isn't a tab: the pill goes back now.
            motion.release(startIndex)
            scheduleTap(tabs[newIndex], 0L)
            return
        }
        motion.release(newIndex)
        if (newIndex == startIndex) return
        // Instagram may block while switching tabs: the pill and the bar finish
        // on the RenderThread, so the tap goes out as soon as the animation's
        // first frame is on screen.
        scheduleTap(tabs[newIndex], 0L)
    }

    /** Position in tab steps of a bar coordinate (along the tabs). */
    private fun tabPosition(along: Float): Float {
        val step = tabStep()
        if (step <= 0f || tabs.isEmpty()) return 0f
        val first = tabs[0]
        val center = if (vertical) first.top + first.height / 2f else first.left + first.width / 2f
        return (along - center) / step * direction()
    }

    /**
     * Short tap on another tab: the pill leaves right away and the tap
     * reaches Instagram once the animation has started (or
     * [GlassParams.TAB_SWITCH_DELAY_MS] later without the RenderThread). The
     * original gesture isn't delayed (a late UP could count as a long press):
     * the bar gets CANCEL now and a clean tap later. Returns false if the tap
     * should go straight through.
     */
    private fun deferTap(event: MotionEvent): Boolean {
        val delay = GlassParams.TAB_SWITCH_DELAY_MS
        // On the RenderThread it's enough to wait for the animation to be on screen.
        val offThread = motion.usesRenderThread
        if (!offThread && delay <= 0L) return false
        // If it already was a long press, Instagram handled it: touch nothing.
        if (event.eventTime - event.downTime >= ViewConfiguration.getLongPressTimeout()) return false
        toBar(event.x, event.y)
        val index = tabAt(point[0], point[1]) ?: return false
        if (index == motion.index) return false // same tab: double tap, scroll to top...
        if (Ig.nameOf(tabs[index]) in Ig.NO_PILL_TABS) return false

        val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
        forward(cancel)
        cancel.recycle()
        motion.animateTo(index)
        scheduleTap(tabs[index], if (offThread) 0L else delay)
        return true
    }

    /**
     * Delivers a tap to [tab] later. On the RenderThread and with [delay] 0,
     * as soon as the frame that starts the animation is on screen: if
     * Instagram blocks afterwards, the pill keeps moving on its own.
     */
    private fun scheduleTap(tab: View, delay: Long) {
        flushPendingTap()
        val tap = object : Runnable {
            override fun run() {
                // Already delivered (by flushPendingTap) or replaced by another tap.
                if (pendingTap !== this) return
                pendingTap = null
                safe("deferred tap") { if (bar.isShown) tapTab(tab) }
            }
        }
        pendingTap = tap
        if (delay <= 0L && motion.usesRenderThread) {
            bar.viewTreeObserver.registerFrameCommitCallback { post(tap) }
            bar.invalidate()
        } else {
            postDelayed(tap, delay)
        }
    }

    private fun flushPendingTap() {
        val tap = pendingTap ?: return
        removeCallbacks(tap)
        tap.run()
    }

    override fun onDetachedFromWindow() {
        pendingTap?.let(::removeCallbacks)
        pendingTap = null
        super.onDetachedFromWindow()
    }

    /** The tab under a point in bar coordinates. */
    private fun tabAt(x: Float, y: Float): Int? {
        val index = tabs.indexOfFirst { tab ->
            tab.visibility == VISIBLE &&
                x >= tab.left && x < tab.right && y >= tab.top && y < tab.bottom
        }
        return index.takeIf { it >= 0 }
    }

    /** A synthetic tap at the center of [tab], delivered to the bar. */
    private fun tapTab(tab: View) {
        val x = tab.left + tab.width / 2f
        val y = tab.top + tab.height / 2f
        val now = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, y, 0)
        val up = MotionEvent.obtain(now, now, MotionEvent.ACTION_UP, x, y, 0)
        bar.dispatchTouchEvent(down)
        bar.dispatchTouchEvent(up)
        down.recycle()
        up.recycle()
    }

    /**
     * Forwards [event] to the bar, in its coordinates. Same as ViewGroup:
     * subtract the position and undo the transformation (the bar may be
     * shifted or scaled by [press]).
     */
    private fun forward(event: MotionEvent) {
        val copy = MotionEvent.obtain(event)
        copy.offsetLocation((left - bar.left).toFloat(), (top - bar.top).toFloat())
        if (!bar.matrix.isIdentity) {
            bar.matrix.invert(inverse)
            copy.transform(inverse)
        }
        bar.dispatchTouchEvent(copy)
        copy.recycle()
    }

    /** Maps a point of this layer to bar coordinates; the result goes in [point]. */
    private fun toBar(x: Float, y: Float) {
        point[0] = x + left - bar.left
        point[1] = y + top - bar.top
        if (!bar.matrix.isIdentity) {
            bar.matrix.invert(inverse)
            inverse.mapPoints(point)
        }
    }

    private fun overBar(event: MotionEvent): Boolean {
        bar.getHitRect(hitRect)
        if (!hitRect.contains((event.x + left).toInt(), (event.y + top).toInt())) return false
        if (!vertical) {
            val shape = capsule ?: return true
            if (!shape(capsuleRect)) return true
            toBar(event.x, event.y)
            return capsuleRect.contains(point[0], point[1])
        }
        if (tabs.isEmpty()) return true
        // The side column is much taller than the tabs: only the capsule counts.
        toBar(event.x, event.y)
        return point[1] >= tabs.first().top - slop && point[1] <= tabs.last().bottom + slop
    }

    /** How far the finger moved since touching down, along the tabs' axis. */
    private fun along(event: MotionEvent): Float =
        if (vertical) event.y - downY else event.x - downX

    /** Distance between the centers of two neighbouring tabs. */
    private fun tabStep(): Float = when {
        tabs.size < 2 -> 0f
        vertical -> abs((tabs[1].top + tabs[1].height / 2f) - (tabs[0].top + tabs[0].height / 2f))
        else -> abs((tabs[1].left + tabs[1].width / 2f) - (tabs[0].left + tabs[0].width / 2f))
    }

    private fun direction() = if (!vertical && bar.layoutDirection == LAYOUT_DIRECTION_RTL) -1f else 1f

    private companion object {
        const val SWITCH_THRESHOLD = 0.3f
        const val EDGE_RESISTANCE = 0.33f
        /** More than half a tab away from the pill, the finger "grabs" it and it jumps there. */
        const val GRAB_DISTANCE = 0.5f
    }
}
