package io.github.maciasdav.instaglass.reels

import android.graphics.Point
import android.graphics.Rect
import android.view.View
import io.github.maciasdav.instaglass.core.Hooks
import java.util.WeakHashMap

/**
 * Litho mounts and unmounts each UI element based on its layout position
 * within the visible part of its LithoView (incremental mount). In Reels the
 * UI is drawn higher than its layout position (see [ReelsLift]), so when
 * slowly swiping between reels Litho removed elements that were still
 * visible, or was late adding the ones coming in.
 *
 * For registered LithoViews, the visible area View.getGlobalVisibleRect
 * returns is extended downwards by as much as their UI was lifted, without
 * going past the view's own edge: that way Litho mounts everything visible.
 */
internal object LithoVisibleArea {

    private val extra = WeakHashMap<View, Int>()
    private val loc = IntArray(2)

    fun set(lithoView: View, px: Int) {
        if (px > 0) Hooks.ensureVisibleRectHook()
        if (px > 0) extra[lithoView] = px else extra.remove(lithoView)
    }

    fun clear() = extra.clear()

    fun afterGetGlobalVisibleRect(view: View, rect: Rect, offset: Point?, visible: Boolean) {
        if (!visible || extra.isEmpty()) return
        val px = extra[view] ?: return
        val top = offset?.y ?: run {
            view.getLocationInWindow(loc)
            loc[1]
        }
        val bottom = top + view.height
        if (rect.bottom < bottom) rect.bottom = minOf(rect.bottom + px, bottom)
    }
}
