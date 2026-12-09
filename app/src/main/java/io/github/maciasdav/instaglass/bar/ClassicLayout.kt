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
import kotlin.math.roundToInt

/**
 * Instagram's classic bar: opaque, stuck to the bottom. Instagram pushes the
 * feed up with a bottom margin equal to the bar's height, and the whole
 * container with a margin equal to the system navigation bar. To make the
 * bar float, those margins go to 0 (the content reaches the bottom), the bar
 * takes the capsule's height and is raised by the system bar's height.
 *
 * Instagram sets its margins again when the tab changes: [LayoutGuard]
 * rewrites them before they're applied.
 */
internal class ClassicLayout(
    private val bar: ViewGroup,
    private val tabs: List<View>,
    private val wrapper: FrameLayout,
) : BarLayout {

    override val name = "classic bar"

    private val density = bar.resources.displayMetrics.density
    private fun dp(v: Float) = v * density

    private val shadow = Ig.find(wrapper, "tab_bar_shadow")?.takeIf { it.parent === wrapper }
    private val coordinator = findAncestor("layout_container_center_right_coordinator_layout")

    /** The bar's original height: the margin Instagram pushes the content up with. */
    private val barSpace = BarLayout.barHeight(bar)
    private val tabHeight = BarLayout.tabHeight(tabs.first())

    /** System navigation bar height that Instagram reserves with a margin. */
    private var navInset = (coordinator?.layoutParams as? ViewGroup.MarginLayoutParams)?.bottomMargin ?: 0

    /** Views kept clear of the bar with a margin equal to its height. */
    private val spaced = (0 until wrapper.indexOfChild(bar)).mapNotNull { wrapper.getChildAt(it) }.filter { child ->
        val lp = child.layoutParams as? ViewGroup.MarginLayoutParams
        // ViewStubs take no space: fixing them would only cost frames.
        child !== shadow && child !is ViewStub && lp != null && lp.bottomMargin == barSpace
    }

    private val reels = ReelsLift(bar)
    private val above = AboveCapsule(bar)

    override var stale = false
        private set

    private var registered = false

    private fun capsuleHeight() = dp(GlassParams.CAPSULE_HEIGHT_DP).roundToInt()
    private fun bottomGap() = dp(GlassParams.CAPSULE_MARGIN_BOTTOM_DP).roundToInt().coerceAtLeast(0)

    override fun capsule(out: RectF): Boolean {
        if (bar.width <= 0 || bar.height <= 0) return false
        val margin = dp(GlassParams.CAPSULE_MARGIN_H_DP)
        out.set(margin, 0f, bar.width - margin, bar.height.toFloat())
        return out.width() > 0f
    }

    override fun baseOffsetY() = 0f

    override fun enforce(): Boolean {
        if (!registered) register()
        var changed = false
        fun fix(view: View?, want: Int) {
            val lp = view?.layoutParams as? ViewGroup.MarginLayoutParams ?: return
            if (lp.bottomMargin == want) return
            GlassLog.i("fixing: ${Ig.nameOf(view)} mar.bottom ${lp.bottomMargin} -> $want")
            lp.bottomMargin = want
            view.layoutParams = lp
            changed = true
        }
        // Instagram puts the system bar's height on the container: use it as the reference.
        (coordinator?.layoutParams as? ViewGroup.MarginLayoutParams)?.bottomMargin
            ?.takeIf { it > 0 && it != navInset }?.let { navInset = it }
        fix(coordinator, 0)
        fix(bar, navInset + bottomGap())
        spaced.forEach { fix(it, 0) }
        bar.layoutParams?.let { lp ->
            if (lp.height != capsuleHeight()) {
                lp.height = capsuleHeight()
                bar.layoutParams = lp
                changed = true
            }
        }
        if (shadow != null && shadow.visibility == View.VISIBLE) {
            shadow.visibility = View.INVISIBLE
            changed = true
        }
        // The tabs keep their height: the same padding at the top and bottom
        // centers them in the capsule whatever the bar's gravity is.
        val side = dp(GlassParams.CAPSULE_MARGIN_H_DP + GlassParams.CAPSULE_PADDING_H_DP).roundToInt()
        val vertical = ((capsuleHeight() - tabHeight) / 2).coerceAtLeast(0)
        if (bar.paddingLeft != side || bar.paddingRight != side ||
            bar.paddingTop != vertical || bar.paddingBottom != vertical
        ) {
            bar.setPadding(side, vertical, side, vertical)
            changed = true
        }
        return changed
    }

    private fun register() {
        registered = true
        coordinator?.let {
            LayoutGuard.register(it, LayoutGuard.Rule({ 0 }, onIncomingMargin = { incoming ->
                if (incoming > 0) navInset = incoming
            }))
        }
        LayoutGuard.register(bar, LayoutGuard.Rule(
            bottomMargin = { navInset + bottomGap() },
            height = ::capsuleHeight,
            onIncomingHeight = { incoming ->
                if (incoming - tabHeight >= BarLayout.NATIVE_GAP_DP * density && !stale) {
                    GlassLog.i("Instagram switched to its floating bar")
                    stale = true
                }
            },
        ))
        spaced.forEach { LayoutGuard.register(it, LayoutGuard.Rule({ 0 })) }
    }

    override fun afterLayout(tab: String?, capsuleTop: Float) {
        if (GlassParams.REELS_LIFT_UI && tab == "clips_tab") reels.update(capsuleTop) else reels.reset()
        above.update(tab, capsuleTop)
    }

    override fun restore() {
        registered = false
        coordinator?.let(LayoutGuard::unregister)
        LayoutGuard.unregister(bar)
        spaced.forEach(LayoutGuard::unregister)
        fun restore(view: View?, want: Int) {
            val lp = view?.layoutParams as? ViewGroup.MarginLayoutParams ?: return
            if (lp.bottomMargin == want) return
            lp.bottomMargin = want
            view.layoutParams = lp
        }
        restore(coordinator, navInset)
        restore(bar, 0)
        spaced.forEach { restore(it, barSpace) }
        bar.layoutParams?.let { lp ->
            if (barSpace > 0 && lp.height != barSpace) {
                lp.height = barSpace
                bar.layoutParams = lp
            }
        }
        bar.setPadding(0, 0, 0, 0)
        shadow?.visibility = View.VISIBLE
        reels.reset()
        above.reset()
    }

    private fun findAncestor(name: String): View? {
        val id = Ig.id(bar, name).takeIf { it != 0 } ?: return null
        var parent = bar.parent
        while (parent is View) {
            if (parent.id == id) return parent
            parent = parent.parent
        }
        return null
    }

}
