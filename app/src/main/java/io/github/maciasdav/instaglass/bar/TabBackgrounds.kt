package io.github.maciasdav.instaglass.bar

import android.graphics.drawable.Drawable
import android.view.View
import io.github.maciasdav.instaglass.core.GlassLog
import io.github.maciasdav.instaglass.core.Ig

/**
 * Instagram 456+ paints its own background behind the selected tab. With the
 * pill on top there would be two indicators: it's removed while the glass is
 * on, and put back as it was when it's torn down.
 */
internal class TabBackgrounds(private val tabs: List<View>) {
    private val saved = HashMap<View, Drawable>()

    /** Call on every frame: Instagram puts it back when the tab changes. */
    fun hide() {
        for (tab in tabs) {
            val bg = tab.background ?: continue
            if (tab !in saved) GlassLog.i("removing the background of ${Ig.nameOf(tab)} (${bg.javaClass.simpleName})")
            saved[tab] = bg
            tab.background = null
        }
    }

    fun restore() {
        for ((tab, bg) in saved) if (tab.background == null) tab.background = bg
        saved.clear()
    }
}
