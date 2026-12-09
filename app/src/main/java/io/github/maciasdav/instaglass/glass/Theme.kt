package io.github.maciasdav.instaglass.glass

import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.View

/**
 * Instagram's theme (light or dark), to pick the capsule's veil and the
 * pill's fill.
 *
 * It looks at the window background, which Instagram paints with the theme
 * color. The bar's background won't do: with Instagram's floating bar it
 * isn't a plain color (issue #5: the capsule came out dark in light theme).
 */
internal object Theme {

    /** Instagram's background color right now. */
    fun backgroundColor(view: View): Int {
        (view.rootView?.background as? ColorDrawable)?.color
            ?.takeIf { Color.alpha(it) == 255 }
            ?.let { return it }
        return if (isNight(view)) Color.BLACK else Color.WHITE
    }

    fun isNight(view: View): Boolean =
        view.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    fun isDark(color: Int): Boolean = Color.luminance(color) <= 0.5f

    /** Pill fill: white on a dark background, black on a light one. */
    fun pillFill(themeColor: Int, darkAlpha: Float, lightAlpha: Float): Int {
        val light = !isDark(themeColor)
        val base = if (light) Color.BLACK else Color.WHITE
        val alpha = ((if (light) lightAlpha else darkAlpha) * 255).toInt().coerceIn(0, 255)
        return Color.argb(alpha, Color.red(base), Color.green(base), Color.blue(base))
    }
}
