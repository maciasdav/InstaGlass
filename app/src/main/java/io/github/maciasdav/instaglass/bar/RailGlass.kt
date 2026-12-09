package io.github.maciasdav.instaglass.bar

import android.graphics.Color
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import io.github.maciasdav.instaglass.core.GlassLog
import io.github.maciasdav.instaglass.core.Ig
import io.github.maciasdav.instaglass.core.safe
import io.github.maciasdav.instaglass.glass.CapsuleDrawable
import io.github.maciasdav.instaglass.glass.Theme
import io.github.maciasdav.instaglass.pill.PillFollower
import io.github.maciasdav.instaglass.pill.PillHost
import io.github.maciasdav.instaglass.settings.GlassParams
import java.util.WeakHashMap

/**
 * Instagram's side rail on tablets and wide windows (`ls_nav_bar`): the same
 * tabs in a column. It keeps its column; it only gets a vertical glass
 * capsule as background and the pill on top, which travels along Y.
 */
internal class RailGlass private constructor(private val rail: ViewGroup, private val tabs: List<View>) {

    private val density = rail.resources.displayMetrics.density
    private fun dp(value: Float) = value * density

    private val renderThread = GlassParams.RENDER_THREAD
    private var themeColor = colorOf(rail)
    private val transform = BarTransform(rail, vertical = true, renderThread = renderThread)
    private val capsule = CapsuleDrawable(rail, { emptyList() }, { themeColor }, transform, ::capsuleShape)
    private val pill = PillHost(rail, tabs, vertical = true, selectedIndex() ?: 0, renderThread) { false }
    private val follower = PillFollower(rail, pill.motion, ::selectedIndex) { "${Ig.nameOf(tabs[it])} (lateral)" }
    private val tabBackgrounds = TabBackgrounds(tabs)
    private val wrapper = rail.parent as? FrameLayout
    private var dragLayer: DragLayer? = null
    private val originalBackground = rail.background
    private var windowObserver: ViewTreeObserver? = null
    private val capsuleRect = RectF()

    private val preDraw = ViewTreeObserver.OnPreDrawListener {
        safe("side rail frame") { onPreDraw() }
        true
    }

    private val attachListener = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = Unit

        override fun onViewDetachedFromWindow(v: View) {
            safe("tearing down side rail") { uninstall() }
        }
    }

    private fun install() {
        installed[rail] = Unit
        rail.background = capsule
        pill.attach()
        pill.view.color = pillColor()
        if (GlassParams.PILL_DRAG && wrapper != null) {
            dragLayer = DragLayer(rail.context, rail, tabs, pill.motion, transform, vertical = true).also {
                wrapper.addView(it, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            }
        }
        windowObserver = rail.viewTreeObserver.also { it.addOnPreDrawListener(preDraw) }
        rail.addOnAttachStateChangeListener(attachListener)
        GlassLog.i(
            "side rail installed (${rail.width}x${rail.height}, ${tabs.size} tabs: " +
                "${tabs.joinToString { Ig.nameOf(it) }}, theme #${Integer.toHexString(themeColor)})",
        )
    }

    private fun uninstall() {
        installed.remove(rail)
        windowObserver?.takeIf { it.isAlive }?.removeOnPreDrawListener(preDraw)
        rail.removeOnAttachStateChangeListener(attachListener)
        pill.detach()
        transform.reset()
        tabBackgrounds.restore()
        if (rail.background === capsule) rail.background = originalBackground
        dragLayer?.let { drag ->
            Handler(Looper.getMainLooper()).post {
                safe("removing side rail drag layer") { (drag.parent as? ViewGroup)?.removeView(drag) }
            }
        }
        dragLayer = null
    }

    private fun onPreDraw() {
        if (!rail.isShown) return
        if (rail.background !== capsule) {
            // Instagram puts its background back when the theme changes: take its color.
            colorOf(rail).let { if (it != themeColor) themeColor = it }
            rail.background = capsule
        }
        pill.view.color = pillColor()
        tabBackgrounds.hide()
        capsuleShape(capsuleRect)
        transform.setFrame(capsuleRect, 0f)
        pill.refresh()
        follower.update()
    }

    /** The capsule wraps the tabs, inset from the column's sides. */
    private fun capsuleShape(out: RectF): Boolean {
        val marginH = dp(GlassParams.RAIL_CAPSULE_MARGIN_H_DP)
        val padV = dp(GlassParams.RAIL_CAPSULE_PADDING_V_DP)
        out.set(
            marginH,
            (tabs.first().top - padV).coerceAtLeast(0f),
            rail.width - marginH,
            (tabs.last().bottom + padV).coerceAtMost(rail.height.toFloat()),
        )
        return out.width() > 0f && out.height() > 0f
    }

    private fun pillColor() = Theme.pillFill(themeColor, GlassParams.TINT_ALPHA, GlassParams.TINT_ALPHA_LIGHT)

    private fun selectedIndex(): Int? = tabs.indexOfFirst(Ig::isSelected).takeIf { it >= 0 }

    companion object {
        private val installed = WeakHashMap<View, Unit>()

        /** Installs the glass on [rail] if it doesn't have it yet. Safe to call on every layout. */
        fun attach(rail: ViewGroup) {
            if (!GlassParams.RAIL_GLASS || installed.containsKey(rail)) return
            if (!rail.isShown || rail.height == 0) return
            val tabs = (0 until rail.childCount).mapNotNull { rail.getChildAt(it) }
                .filter { it.visibility == View.VISIBLE }
            if (tabs.size < 2) return
            RailGlass(rail, tabs).install()
        }

        private fun colorOf(rail: View): Int =
            listOf(rail.background, (rail.parent as? View)?.background)
                .firstNotNullOfOrNull { (it as? ColorDrawable)?.color?.takeIf { c -> Color.alpha(c) == 255 } }
                ?: Theme.backgroundColor(rail)
    }
}
