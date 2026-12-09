package io.github.maciasdav.instaglass.pill

import android.graphics.RectF
import android.view.View
import android.view.ViewGroup
import io.github.maciasdav.instaglass.settings.Settings

/**
 * The pill mounted on a bar: the view in the overlay and its motion, with
 * the geometry kept up to date. Used by the bottom bar, the side rail and
 * the app preview.
 */
internal class PillHost(
    private val bar: ViewGroup,
    private val tabs: List<View>,
    private val vertical: Boolean,
    initialIndex: Int,
    renderThread: Boolean,
    /** The capsule in bar coordinates; false if there is none yet. */
    private val capsule: (RectF) -> Boolean,
) {
    val view = PillView(bar.context)
    val motion = PillMotion(view, initialIndex, renderThread)
    private val capsuleRect = RectF()

    /** What the geometry depends on; if it doesn't change, it isn't rebuilt (no garbage per frame). */
    private var signature = IntArray(0)
    private var scratch = IntArray(0)

    fun attach() {
        bar.overlay.add(view)
        refresh()
    }

    fun detach() {
        motion.stop()
        bar.overlay.remove(view)
    }

    /** Call on every OnPreDraw: rebuilds the geometry if something changed. */
    fun refresh() {
        if (tabs.isEmpty() || bar.width == 0) return
        if (!vertical && !capsule(capsuleRect)) return
        val size = 6 + tabs.size * 4
        if (scratch.size != size) scratch = IntArray(size)
        val s = scratch
        s[0] = bar.width
        s[1] = bar.height
        s[2] = capsuleRect.top.toRawBits()
        s[3] = capsuleRect.bottom.toRawBits()
        s[4] = Settings.version
        s[5] = if (vertical) 1 else 0
        tabs.forEachIndexed { i, t ->
            s[6 + i * 4] = t.left
            s[7 + i * 4] = t.top
            s[8 + i * 4] = t.width
            s[9 + i * 4] = t.height
        }
        if (s.contentEquals(signature) && motion.geometry != null) return
        scratch = signature
        signature = s
        motion.updateGeometry(PillGeometry.of(bar, tabs, vertical, capsuleRect))
    }
}
