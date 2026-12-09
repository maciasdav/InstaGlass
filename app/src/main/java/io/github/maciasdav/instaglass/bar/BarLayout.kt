package io.github.maciasdav.instaglass.bar

import android.graphics.RectF
import android.view.View
import android.view.ViewGroup
import android.view.ViewStub
import android.widget.FrameLayout
import io.github.maciasdav.instaglass.core.GlassLog
import io.github.maciasdav.instaglass.core.Ig
import io.github.maciasdav.instaglass.reels.ReelsLift
import io.github.maciasdav.instaglass.settings.GlassParams
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * How the bar is arranged to float. It depends on which bar Instagram uses:
 *  - [NativeFloatingLayout]: its own floating bar (452+, switched on from its
 *    servers). The content already goes underneath and the bar never moves:
 *    its layout is left alone.
 *  - [ClassicLayout]: the usual opaque bar. The margins Instagram uses to
 *    push the content up have to go.
 */
internal interface BarLayout {

    val name: String

    /** Instagram switched bars: tear down and install again. */
    val stale: Boolean

    /** The capsule in untransformed bar coordinates. False if it doesn't fit yet. */
    fun capsule(out: RectF): Boolean

    /** Vertical offset applied by [BarTransform] (the bottom margin setting). */
    fun baseOffsetY(): Float

    /** Brings the layout to what the mode needs. True if something changed: skip the frame. */
    fun enforce(): Boolean

    /**
     * Per-frame work once the layout is ready. [capsuleTop]: the capsule's
     * top edge in window coordinates.
     */
    fun afterLayout(tab: String?, capsuleTop: Float) = Unit

    /**
     * The pill is heading to [tab] (before Instagram switches: the tap
     * reaches it a frame later). To prepare whatever that tab needs.
     */
    fun prepare(tab: String?) = Unit

    /** Puts back whatever was changed. */
    fun restore()

    companion object {
        /** The bar is at least this much taller than its tabs: Instagram's floating bar. */
        const val NATIVE_GAP_DP = 16f

        fun barHeight(bar: View): Int = bar.layoutParams?.height?.takeIf { it > 0 } ?: bar.height

        fun tabHeight(tab: View): Int = tab.layoutParams?.height?.takeIf { it > 0 } ?: tab.height

        fun isNativeFloating(bar: View, tab: View): Boolean {
            val gap = barHeight(bar) - tabHeight(tab)
            return gap >= NATIVE_GAP_DP * bar.resources.displayMetrics.density
        }
    }
}

/**
 * Instagram's floating bar: a tall bar with the tabs at the top and the gap
 * it floats in below; the feed already reaches the edge. The capsule is
 * centered on the tabs. Only the bar's padding changes: on the sides, to
 * keep the capsule off the screen edges, and at the top if the capsule
 * (taller than the tabs) wouldn't fit.
 *
 * Reels is the exception: there Instagram pushes the content up with a
 * margin and the video stops above its bar. That margin is kept at 0 with
 * [LayoutGuard] (before it's applied, no jumps) and the reel UI is lifted
 * above the capsule ([ReelsLift]).
 */
internal class NativeFloatingLayout(
    private val bar: ViewGroup,
    private val tabs: List<View>,
    wrapper: FrameLayout,
) : BarLayout {

    override val name = "Instagram floating bar"

    private val density = bar.resources.displayMetrics.density
    private fun dp(v: Float) = v * density

    private val originalPadding = intArrayOf(bar.paddingLeft, bar.paddingTop, bar.paddingRight, bar.paddingBottom)

    /** Where the tabs start with Instagram's padding (at install time). */
    private val originalTabTop = tabs.first().top

    /** The full-screen content behind the bar, with its original margin. */
    private val content: Map<View, Int> = (0 until wrapper.indexOfChild(bar)).mapNotNull { wrapper.getChildAt(it) }
        .filter { it !is ViewStub && it.layoutParams.let { lp -> lp is ViewGroup.MarginLayoutParams && lp.height == ViewGroup.LayoutParams.MATCH_PARENT } }
        .associateWith { (it.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin }

    private val reels = ReelsLift(bar)
    private val above = AboveCapsule(bar)
    private var guarding = false

    override var stale = false
        private set

    override fun capsule(out: RectF): Boolean {
        val tab = tabs.first()
        if (tab.height <= 0 || bar.width <= 0) return false
        val height = dp(GlassParams.CAPSULE_HEIGHT_DP)
        val top = (tab.top + tab.height / 2f - height / 2f).coerceAtLeast(0f)
        val margin = dp(GlassParams.CAPSULE_MARGIN_H_DP)
        out.set(margin, top, bar.width - margin, minOf(top + height, bar.height.toFloat()))
        return out.width() > 0f && out.height() > 0f
    }

    override fun baseOffsetY() = -dp(GlassParams.CAPSULE_MARGIN_BOTTOM_DP)

    override fun enforce(): Boolean {
        if (!stale && !BarLayout.isNativeFloating(bar, tabs.first())) {
            GlassLog.i("Instagram went back to the classic bar")
            stale = true
        }
        var changed = false
        val side = dp(GlassParams.CAPSULE_MARGIN_H_DP + GlassParams.CAPSULE_PADDING_H_DP).roundToInt()
        // The capsule sticks out of the tabs by the same amount at the top and bottom.
        val overhang = ceil((dp(GlassParams.CAPSULE_HEIGHT_DP) - BarLayout.tabHeight(tabs.first())) / 2f).toInt()
        val top = originalPadding[1] + (overhang - originalTabTop).coerceAtLeast(0)
        if (bar.paddingLeft != side || bar.paddingRight != side || bar.paddingTop != top) {
            bar.setPadding(side, top, side, originalPadding[3])
            changed = true
        }
        if (guarding && !GlassParams.REELS_LIFT_UI) {
            restoreContent()
            changed = true
        } else if (guarding) {
            for (view in content.keys) {
                val lp = view.layoutParams as? ViewGroup.MarginLayoutParams ?: continue
                if (lp.bottomMargin == 0) continue
                GlassLog.i("fixing: ${Ig.nameOf(view)} mar.bottom ${lp.bottomMargin} -> 0")
                lp.bottomMargin = 0
                view.layoutParams = lp
                changed = true
            }
        }
        return changed
    }

    /**
     * The Reels margin is guarded from the first time you go to Reels: the
     * layout hooks that takes cost something on every Instagram measure,
     * and on the other tabs the content already reaches the bottom.
     */
    override fun prepare(tab: String?) {
        if (guarding || tab != "clips_tab" || !GlassParams.REELS_LIFT_UI) return
        guarding = true
        content.keys.forEach { LayoutGuard.register(it, LayoutGuard.Rule({ 0 })) }
    }

    override fun afterLayout(tab: String?, capsuleTop: Float) {
        if (GlassParams.REELS_LIFT_UI && tab == "clips_tab") reels.update(capsuleTop) else reels.reset()
        above.update(tab, capsuleTop)
    }

    private fun restoreContent() {
        guarding = false
        for ((view, margin) in content) {
            LayoutGuard.unregister(view)
            val lp = view.layoutParams as? ViewGroup.MarginLayoutParams ?: continue
            if (lp.bottomMargin != margin) {
                lp.bottomMargin = margin
                view.layoutParams = lp
            }
        }
    }

    override fun restore() {
        bar.setPadding(originalPadding[0], originalPadding[1], originalPadding[2], originalPadding[3])
        restoreContent()
        reels.reset()
        above.reset()
    }
}

/**
 * "Floating bar" turned off in settings: the layout and background stay as
 * Instagram sets them; only the pill and dragging are added, over the tabs.
 */
internal class PlainLayout(private val tabs: List<View>) : BarLayout {
    override val name = "no capsule"
    override val stale = false

    override fun capsule(out: RectF): Boolean {
        val first = tabs.first()
        val last = tabs.last()
        if (first.height <= 0) return false
        out.set(first.left.toFloat(), first.top.toFloat(), last.right.toFloat(), first.bottom.toFloat())
        return true
    }

    override fun baseOffsetY() = 0f
    override fun enforce() = false
    override fun restore() = Unit
}
