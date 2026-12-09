package io.github.maciasdav.instaglass.bar

import android.graphics.Matrix
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.os.Trace
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import io.github.maciasdav.instaglass.core.Debug
import io.github.maciasdav.instaglass.core.GlassLog
import io.github.maciasdav.instaglass.core.Ig
import io.github.maciasdav.instaglass.core.safe
import io.github.maciasdav.instaglass.glass.CapsuleDrawable
import io.github.maciasdav.instaglass.glass.Theme
import io.github.maciasdav.instaglass.pill.PillFollower
import io.github.maciasdav.instaglass.pill.PillHost
import io.github.maciasdav.instaglass.settings.GlassParams
import io.github.maciasdav.instaglass.settings.Settings
import io.github.maciasdav.instaglass.video.VideoBlur
import java.util.WeakHashMap

/**
 * Instagram's bottom tab bar (`tab_bar`) turned into a floating glass
 * capsule with a selection pill.
 *
 * Everything added to a bar lives here and is updated in a single
 * OnPreDraw, in this order: mode → theme → layout → capsule and transform →
 * pill → Reels → backdrop capture → video blur.
 */
internal class TabBar private constructor(
    private val bar: ViewGroup,
    private val wrapper: FrameLayout,
    private val named: List<Pair<String, View>>,
) {
    private val tabs = named.map { it.second }
    private val renderThread = GlassParams.RENDER_THREAD

    private val layout: BarLayout = when {
        !GlassParams.FLOATING_BAR -> PlainLayout(tabs)
        BarLayout.isNativeFloating(bar, tabs.first()) -> NativeFloatingLayout(bar, tabs, wrapper)
        else -> ClassicLayout(bar, tabs, wrapper)
    }
    private val drawsCapsule = layout !is PlainLayout

    private var themeColor = Theme.backgroundColor(bar)
    private val transform = BarTransform(bar, vertical = false, renderThread = renderThread)
    private val capsule = CapsuleDrawable(bar, ::backdropSources, { themeColor }, transform, layout::capsule)
    private val pill = PillHost(bar, tabs, vertical = false, selectedIndex() ?: 0, renderThread, layout::capsule)
    private val follower = PillFollower(bar, pill.motion, ::selectedIndex) { named[it].first }
    private val videoBlur = if (drawsCapsule) VideoBlur(bar, ::capsuleInWindow) else null
    private val tabBackgrounds = TabBackgrounds(tabs)
    private var dragLayer: DragLayer? = null

    private val originalBackground = bar.background
    private var windowObserver: ViewTreeObserver? = null
    private var cancelledFrames = 0
    private var settingsVersion = Settings.version
    private val capsuleRect = RectF()
    private val matrix = Matrix()
    private val loc = IntArray(2)

    /** Scroll accumulated in the current direction, to decide between shrinking and expanding. */
    private var scrollAccum = 0
    private val scrollListener = ScrollBus.Listener { view, dy -> onContentScroll(view, dy) }

    private val preDraw = ViewTreeObserver.OnPreDrawListener {
        var draw = true
        Trace.beginSection("InstaGlass:frame")
        safe("bar frame") { draw = onPreDraw() }
        Trace.endSection()
        draw
    }

    private val attachListener = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = Unit

        override fun onViewDetachedFromWindow(v: View) {
            safe("tearing down bar") { uninstall("bar detached from window") }
        }
    }

    private fun install() {
        installed[bar] = this
        layout.enforce()
        if (drawsCapsule) bar.background = capsule
        tabBackgrounds.hide()
        pill.attach()
        pill.view.color = pillColor()
        if (GlassParams.PILL_DRAG) {
            dragLayer = DragLayer(bar.context, bar, tabs, pill.motion, transform, capsule = layout::capsule).also {
                wrapper.addView(it, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            }
        }
        if (drawsCapsule && GlassParams.COMPACT_ON_SCROLL) ScrollBus.add(scrollListener)
        windowObserver = bar.viewTreeObserver.also { it.addOnPreDrawListener(preDraw) }
        bar.addOnAttachStateChangeListener(attachListener)
        GlassLog.i(
            "bar installed: ${layout.name}, ${bar.width}x${bar.height}, ${tabs.size} tabs " +
                "(${BarLayout.tabHeight(tabs.first())}px), theme #${Integer.toHexString(themeColor)} " +
                "(night=${Theme.isNight(bar)}), RenderThread=${pill.motion.usesRenderThread}, drag=${dragLayer != null}",
        )
    }

    private fun uninstall(reason: String) {
        if (installed[bar] !== this) return
        installed.remove(bar)
        windowObserver?.takeIf { it.isAlive }?.removeOnPreDrawListener(preDraw)
        bar.removeOnAttachStateChangeListener(attachListener)
        ScrollBus.remove(scrollListener)
        pill.detach()
        transform.reset()
        videoBlur?.release()
        tabBackgrounds.restore()
        layout.restore()
        if (bar.background === capsule) bar.background = originalBackground
        // This may run inside the container's dispatchDetachedFromWindow:
        // removing a child now breaks the loop it's running. Do it later.
        dragLayer?.let { drag ->
            Handler(Looper.getMainLooper()).post {
                safe("removing drag layer") { (drag.parent as? ViewGroup)?.removeView(drag) }
            }
        }
        dragLayer = null
        GlassLog.i("bar torn down: $reason")
        WindowWatcher.requestScan(bar.rootView)
    }

    /** False cancels this frame: the layout changed and must be measured before drawing. */
    private fun onPreDraw(): Boolean {
        when {
            !WindowWatcher.enabled -> {
                uninstall("module disabled")
                return false
            }
            layout.stale -> {
                uninstall("Instagram switched bars")
                return false
            }
            !fits(bar, installed = true) -> {
                uninstall("the bar is no longer horizontal (tablet or wide window)")
                return false
            }
        }

        // Theme (Instagram can change it without recreating the bar) and new settings.
        val color = Theme.backgroundColor(bar)
        if (color != themeColor || settingsVersion != Settings.version) {
            themeColor = color
            settingsVersion = Settings.version
            capsule.invalidateSelf()
        }
        pill.view.color = pillColor()
        // Instagram puts its background back when the theme changes.
        if (drawsCapsule && bar.background !== capsule) bar.background = capsule
        tabBackgrounds.hide()

        layout.prepare(named.getOrNull(pill.motion.index)?.first)
        if (layout.enforce() && cancelledFrames < MAX_CANCELLED_FRAMES) {
            cancelledFrames++
            return false
        }
        cancelledFrames = 0

        if (layout.capsule(capsuleRect)) transform.setFrame(capsuleRect, layout.baseOffsetY())
        pill.refresh()
        if (follower.update()) {
            // A new tab always shows the full-size bar.
            transform.setCompact(false)
            scrollAccum = 0
        }
        Trace.beginSection("InstaGlass:afterLayout")
        safe("per-frame layout") { layout.afterLayout(currentTab(), capsuleTopInWindow()) }
        Trace.endSection()
        if (drawsCapsule) {
            capsule.updateBackdrop()
            Trace.beginSection("InstaGlass:videoBlur")
            videoBlur?.update()
            Trace.endSection()
        }
        return true
    }

    private fun pillColor() = Theme.pillFill(themeColor, GlassParams.TINT_ALPHA, GlassParams.TINT_ALPHA_LIGHT)

    private val sources = ArrayList<View>(4)

    /** What's behind the bar: the siblings before it. Reused list. */
    private fun backdropSources(): List<View> {
        sources.clear()
        val index = wrapper.indexOfChild(bar)
        for (i in 0 until index) {
            val child = wrapper.getChildAt(i) ?: continue
            if (child.visibility == View.VISIBLE && child.width > 0 && child !is DragLayer) sources += child
        }
        return sources
    }

    /** The untransformed capsule's top edge, in window coordinates. */
    private fun capsuleTopInWindow(): Float {
        val parent = bar.parent as? View ?: return 0f
        parent.getLocationInWindow(loc)
        return loc[1] + bar.top + capsuleRect.top
    }

    /** The capsule as it looks right now, in window coordinates. */
    private fun capsuleInWindow(out: RectF): Boolean {
        if (!layout.capsule(out)) return false
        transform.matrix(matrix)
        matrix.mapRect(out)
        val parent = bar.parent as? View ?: return false
        parent.getLocationInWindow(loc)
        out.offset((loc[0] + bar.left).toFloat(), (loc[1] + bar.top).toFloat())
        return true
    }

    /** Shrink when scrolling down and expand when scrolling up; only lists behind the bar count. */
    private fun onContentScroll(view: View, dy: Int) {
        if (!bar.isShown || currentTab() in GlassParams.NO_COMPACT_TABS || !isBehindBar(view)) return
        if ((dy > 0) != (scrollAccum > 0)) scrollAccum = 0
        scrollAccum += dy
        val density = bar.resources.displayMetrics.density
        if (scrollAccum > GlassParams.COMPACT_TRIGGER_DP * density) {
            transform.setCompact(true)
        } else if (scrollAccum < -GlassParams.EXPAND_TRIGGER_DP * density) {
            transform.setCompact(false)
        }
    }

    private fun isBehindBar(view: View): Boolean {
        var v: Any? = view
        while (v is View) {
            if (v === bar) return false
            if (v.parent === wrapper) return wrapper.indexOfChild(v) < wrapper.indexOfChild(bar)
            v = v.parent
        }
        return false
    }

    private fun currentTab(): String? = selectedIndex()?.let { named[it].first }

    private fun selectedIndex(): Int? = tabs.indexOfFirst(Ig::isSelected).takeIf { it >= 0 }

    companion object {
        private const val MAX_CANCELLED_FRAMES = 3

        /** From this window width on, Instagram swaps the bottom bar for the side rail. */
        private const val WIDE_WINDOW_DP = 600

        private val installed = WeakHashMap<View, TabBar>()

        fun isInstalled(bar: View) = installed.containsKey(bar)

        /**
         * The bar becomes a capsule if Instagram shows it horizontally (phone).
         * Hidden in a wide window = tablet side rail; hidden on a phone
         * (comments, sheets...) it's kept as it is.
         */
        fun fits(bar: View, installed: Boolean): Boolean {
            if (Debug.forceTablet) return false
            if (!bar.isShown) {
                val wide = bar.resources.configuration.screenWidthDp >= WIDE_WINDOW_DP
                return installed && !wide
            }
            val w = bar.width
            val h = bar.height
            return w > 0 && h > 0 && w >= h * 2
        }

        /** Installs the glass on [bar] if possible. True if it did. */
        fun install(bar: ViewGroup): Boolean {
            if (isInstalled(bar) || !fits(bar, installed = false)) return false
            val wrapper = bar.parent as? FrameLayout
            if (wrapper == null) {
                GlassLog.w("tab_bar is not in a FrameLayout (${bar.parent?.javaClass?.name}); not installing")
                return false
            }
            val named = Ig.TAB_NAMES.mapNotNull { name ->
                Ig.find(bar, name)?.takeIf { it.parent === bar }?.let { name to it }
            }
            if (named.isEmpty()) {
                GlassLog.w("tab_bar has no recognizable tabs")
                return false
            }
            if (named.first().second.height == 0) return false
            TabBar(bar, wrapper, named).install()
            return true
        }
    }
}
