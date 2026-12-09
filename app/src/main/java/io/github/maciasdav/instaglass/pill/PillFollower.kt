package io.github.maciasdav.instaglass.pill

import android.os.SystemClock
import android.view.View
import io.github.maciasdav.instaglass.core.GlassLog

/**
 * Keeps the pill over the tab Instagram marks as active.
 *
 * It only reacts when Instagram *changes* tabs. If the pill moved on its own
 * (released after a drag, or on a tap on another tab), Instagram catches up
 * a moment later; the pill must not be sent back in that gap, or it bounces.
 * If Instagram never switches (the tab opens another screen), the pill goes
 * back after [SETTLE_TIMEOUT_MS].
 */
internal class PillFollower(
    /** View to redraw so the timeout gets checked even if nothing else changes. */
    private val view: View,
    private val motion: PillControl,
    /** The tab Instagram marks as active right now. */
    private val selected: () -> Int?,
    private val nameOf: (Int) -> String,
) {
    private var lastSelected: Int? = null
    private var mismatchSince = 0L

    /** Call on every frame. True if it sent the pill to another tab. */
    fun update(): Boolean {
        if (motion.isDragging) return false
        val index = selected() ?: return false
        if (index != lastSelected) {
            lastSelected = index
            mismatchSince = 0L
            if (index == motion.index) return false
            GlassLog.i("pill -> ${nameOf(index)}")
            motion.animateTo(index)
            return true
        }
        if (index == motion.index) {
            mismatchSince = 0L
            return false
        }
        val now = SystemClock.uptimeMillis()
        if (mismatchSince == 0L) {
            mismatchSince = now
            view.postDelayed({ view.invalidate() }, SETTLE_TIMEOUT_MS + 32)
            return false
        }
        if (now - mismatchSince < SETTLE_TIMEOUT_MS) return false
        mismatchSince = 0L
        GlassLog.i("Instagram did not switch to ${nameOf(motion.index)}: the pill goes back to ${nameOf(index)}")
        motion.animateTo(index)
        return true
    }

    private companion object {
        /** Generous: the first time a tab opens, Instagram can block for ~650 ms. */
        const val SETTLE_TIMEOUT_MS = 1500L
    }
}
