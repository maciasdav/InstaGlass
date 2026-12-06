package com.maciasdxv.igglass

import android.graphics.Point
import android.graphics.Rect
import android.view.View
import java.util.WeakHashMap

/**
 * Litho monta y desmonta cada elemento de la interfaz según su posición de
 * layout dentro de la parte visible de su LithoView (montaje incremental). En
 * Reels la interfaz se dibuja más arriba de su posición de layout (ver
 * TabBarGlass.liftReelsUi), así que al deslizar despacio entre reels Litho
 * quitaba elementos que todavía se veían, o tardaba en poner los que ya
 * entraban.
 *
 * Para las LithoView registradas, la zona visible que les devuelve
 * View.getGlobalVisibleRect se alarga hacia abajo lo que se subió su interfaz,
 * sin pasar del borde de la propia vista: así Litho monta todo lo que se ve.
 */
internal object LithoVisibleArea {

    private val extra = WeakHashMap<View, Int>()
    private val loc = IntArray(2)

    fun set(lithoView: View, px: Int) {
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
