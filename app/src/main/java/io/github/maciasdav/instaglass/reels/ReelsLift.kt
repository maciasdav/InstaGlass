package io.github.maciasdav.instaglass.reels

import android.view.View
import android.view.ViewGroup
import io.github.maciasdav.instaglass.core.Ig
import io.github.maciasdav.instaglass.settings.GlassParams
import java.util.WeakHashMap
import kotlin.math.roundToInt

/**
 * Full-screen Reels: the video goes all the way down, but its UI (buttons,
 * caption, playback bar) is anchored to the page's bottom edge and would
 * end up under the capsule. It's lifted until it sits above, on every
 * loaded page (the current one and its neighbours).
 *
 * It's lifted with the container's scrollY (which moves its touch area too),
 * not translationY: when Litho animates part of that UI it computes each
 * view's position by adding up its parents' getY(), would see the
 * translation and "correct" it on the child, which would end up lowered and
 * clipped. scrollY doesn't enter that calculation.
 */
internal class ReelsLift(private val bar: View) {

    private var pager: View? = null
    private val loc = IntArray(2)

    /** Views whose scroll or scale was changed. */
    private val touched = WeakHashMap<View, Unit>()

    /** Enlarged videos: applied height → Instagram's original height. */
    private val filledVideos = WeakHashMap<View, Pair<Int, Int>>()

    private val liftIds by lazy {
        mapOf(
            // Button column + caption: their shared container is lifted.
            Ig.id(bar, "clips_ufi_component") to 1,
            // Playback bar: the Litho container holding it is lifted (it also
            // draws the row below: create, templates...).
            Ig.id(bar, "scrubber") to 2,
        ).filterKeys { it != 0 }
    }
    private val videoContainerId by lazy { Ig.id(bar, "clips_video_container") }
    private val gradientId by lazy { Ig.id(bar, "clips_bottom_legibility_gradient_component") }

    /**
     * Call on every frame while Reels is the active tab. [capsuleTop]: the
     * capsule's top edge in window coordinates.
     */
    fun update(capsuleTop: Float) {
        val pager = pager?.takeIf { it.isAttachedToWindow }
            ?: Ig.find(bar.rootView, "clips_viewer_view_pager")?.also { pager = it }
        if (pager == null || !pager.isAttachedToWindow) {
            this.pager = null
            // Another screen on top (a hashtag, a profile...): leave everything as it was.
            reset()
            return
        }
        // How far the page reaches into the capsule's area (without the bar's transformations).
        pager.getLocationInWindow(loc)
        val pageBottom = loc[1] + pager.height
        val lift = (pageBottom - capsuleTop + GlassParams.REELS_UI_GAP_DP * bar.resources.displayMetrics.density)
            .coerceAtLeast(0f)

        val targets = ArrayList<View>()
        val videos = ArrayList<View>()
        val gradients = ArrayList<View>()
        collect(pager, targets, videos, gradients)
        // If a target is inside another, lifting both would lift it twice.
        targets.removeAll { t -> targets.any { o -> o !== t && Ig.isAncestor(o, t) } }

        // Whatever was touched before and isn't a target anymore (Instagram recycles views) goes back.
        touched.keys.filter { it !in targets && it !in gradients }.forEach(::restore)

        val scroll = lift.roundToInt()
        LithoVisibleArea.clear()
        for (view in targets) {
            touched[view] = Unit
            if (view.scrollY != scroll) view.scrollY = scroll
            lithoViewOf(view)?.let { LithoVisibleArea.set(it, scroll) }
        }
        gradients.forEach {
            touched[it] = Unit
            stretchGradient(it, lift)
        }
        if (GlassParams.REELS_FILL_VIDEO) videos.forEach(::fillPage)
    }

    /** Undoes everything. */
    fun reset() {
        LithoVisibleArea.clear()
        if (touched.isEmpty()) return
        touched.keys.toList().forEach(::restore)
    }

    private fun restore(view: View) {
        touched.remove(view)
        if (view.scrollY != 0) view.scrollY = 0
        if (view.scaleY != 1f) view.scaleY = 1f
    }

    private fun lithoViewOf(view: View): View? {
        var p = view.parent
        while (p is View) {
            if (p.javaClass.name == LITHO_VIEW) return p
            p = p.parent
        }
        return null
    }

    /**
     * The gradient that darkens the bottom of the video so the text is
     * readable: lifted with the text it would float above the capsule. It
     * stays at the bottom and stretches [lift] px upwards instead.
     */
    private fun stretchGradient(view: View, lift: Float) {
        val h = view.height
        if (h <= 0) return
        val scale = (h + lift) / h
        if (view.translationY != 0f) view.translationY = 0f
        if (view.pivotY != h.toFloat()) view.pivotY = h.toFloat()
        if (view.scaleY != scale) view.scaleY = scale
    }

    /**
     * Instagram gives the video container the video's height at screen width
     * and centers it. If it's a bit shorter than the page, it's enlarged
     * (page height, proportional width) and the sides fall off-screen. Done
     * through layout: the compositor paints the video surface and ignores
     * drawing scales.
     */
    private fun fillPage(video: View) {
        val page = video.parent as? View ?: return
        val lp = video.layoutParams ?: return
        if (page.width <= 0 || page.height <= 0) return
        val applied = filledVideos[video]
        val original = if (applied != null && lp.height == applied.first) applied.second else lp.height
        if (original <= 0) return
        val scale = page.height.toFloat() / original
        if (scale <= 1.001f || scale > GlassParams.REELS_FILL_MAX_SCALE) return
        val width = (page.width * scale).roundToInt()
        if (lp.width != width || lp.height != page.height) {
            lp.width = width
            lp.height = page.height
            video.layoutParams = lp
            filledVideos[video] = page.height to original
        }
    }

    private fun collect(view: View, out: MutableList<View>, videos: MutableList<View>, gradients: MutableList<View>) {
        if (videoContainerId != 0 && view.id == videoContainerId) {
            videos += view
            return
        }
        if (gradientId != 0 && view.id == gradientId) {
            gradients += view
            return
        }
        val up = liftIds[view.id]
        if (up != null) {
            var target: View = view
            repeat(up) { (target.parent as? View)?.let { target = it } }
            if (target !in out) out += target
            return
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) view.getChildAt(i)?.let { collect(it, out, videos, gradients) }
        }
    }

    private companion object {
        const val LITHO_VIEW = "com.facebook.litho.LithoView"
    }
}
