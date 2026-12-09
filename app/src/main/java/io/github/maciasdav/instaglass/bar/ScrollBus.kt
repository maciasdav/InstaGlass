package io.github.maciasdav.instaglass.bar

import android.view.View

/**
 * Hands out the vertical scrolls of Instagram's lists. The
 * View.onScrollChanged hook goes through here: RecyclerView calls it on
 * every scroll with the delta in (t − oldt).
 */
internal object ScrollBus {

    fun interface Listener {
        /** [view] scrolled by [dy] px (positive = the content moves up). */
        fun onScroll(view: View, dy: Int)
    }

    private val listeners = ArrayList<Listener>(2)

    fun add(listener: Listener) {
        if (listener !in listeners) listeners += listener
    }

    fun remove(listener: Listener) {
        listeners -= listener
    }

    fun onScrollChanged(view: View, t: Int, oldt: Int) {
        if (listeners.isEmpty()) return
        val dy = t - oldt
        if (dy == 0) return
        for (i in listeners.indices.reversed()) listeners[i].onScroll(view, dy)
    }
}
