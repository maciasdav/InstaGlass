package io.github.maciasdav.instaglass.pill

import android.graphics.Rect
import android.graphics.RectF
import android.view.View
import io.github.maciasdav.instaglass.settings.GlassParams
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Where the pill can be: the tab centers along the bar and its extent across
 * it, in untransformed bar coordinates. Immutable; rebuilt when the layout
 * changes.
 */
internal class PillGeometry(
    /** Center of each tab along the tabs' axis (X, or Y on the side rail). */
    private val centers: FloatArray,
    /** Size of each tab along that axis. */
    private val sizes: FloatArray,
    /** The resting pill across the bar: from and to. */
    private val acrossStart: Float,
    private val acrossEnd: Float,
    /** Inset between the pill and its tab's sides. */
    private val insetAlong: Float,
    /** How much it grows across the bar while travelling. */
    private val liftPx: Float,
    val vertical: Boolean,
    val density: Float,
) {
    val count: Int get() = centers.size

    /** Distance between neighbouring tabs. */
    val stepPx: Float get() = if (count < 2) 0f else abs(centers[1] - centers[0])

    /** Uniform growth while travelling (same ratio on both axes). */
    val liftFactor: Float
        get() {
            val across = acrossEnd - acrossStart
            return if (across <= 0f) 1f else (across + liftPx) / across
        }

    /** Pill center at position [pos] (in tab steps), clamped to the ends. */
    fun centerAt(pos: Double): Float {
        if (count == 1) return centers[0]
        val p = pos.coerceIn(0.0, (count - 1).toDouble())
        val a = floor(p).toInt().coerceAtMost(count - 2)
        val f = (p - a).toFloat()
        return centers[a] + (centers[a + 1] - centers[a]) * f
    }

    /** Offset along the bar from tab 0, where the view is laid out. */
    fun offsetAt(pos: Double): Float = centerAt(pos) - centers[0]

    /** The resting pill over tab 0. False if it doesn't fit. */
    fun restRect(out: Rect): Boolean {
        if (count == 0) return false
        val along = sizes[0] - 2 * insetAlong
        if (along <= 0f || acrossEnd <= acrossStart) return false
        val a0 = (centers[0] - along / 2).roundToInt()
        val a1 = (centers[0] + along / 2).roundToInt()
        val c0 = acrossStart.roundToInt()
        val c1 = acrossEnd.roundToInt()
        if (vertical) out.set(c0, a0, c1, a1) else out.set(a0, c0, a1, c1)
        return true
    }

    fun sameAs(other: PillGeometry?): Boolean =
        other != null && other.vertical == vertical && other.acrossStart == acrossStart &&
            other.acrossEnd == acrossEnd && other.insetAlong == insetAlong && other.liftPx == liftPx &&
            other.centers.contentEquals(centers) && other.sizes.contentEquals(sizes)

    companion object {
        /**
         * Bottom bar: the pill takes its tab minus the side insets and the
         * capsule minus the top and bottom ones. Side rail: the column minus
         * the side insets.
         */
        fun of(bar: View, tabs: List<View>, vertical: Boolean, capsule: RectF): PillGeometry {
            val density = bar.resources.displayMetrics.density
            fun dp(v: Float) = v * density
            val centers = FloatArray(tabs.size) { i ->
                val t = tabs[i]
                if (vertical) t.top + t.height / 2f else t.left + t.width / 2f
            }
            val sizes = FloatArray(tabs.size) { i -> (if (vertical) tabs[i].height else tabs[i].width).toFloat() }
            return if (vertical) {
                val inset = dp(GlassParams.RAIL_PILL_INSET_H_DP)
                PillGeometry(
                    centers, sizes, inset, bar.width - inset,
                    insetAlong = dp(GlassParams.PILL_INSET_V_DP), liftPx = dp(GlassParams.PILL_LIFT_DP),
                    vertical = true, density = density,
                )
            } else {
                val inset = dp(GlassParams.PILL_INSET_V_DP)
                PillGeometry(
                    centers, sizes, capsule.top + inset, capsule.bottom - inset,
                    insetAlong = dp(GlassParams.PILL_INSET_H_DP), liftPx = dp(GlassParams.PILL_LIFT_DP),
                    vertical = false, density = density,
                )
            }
        }
    }
}
