package io.github.maciasdav.instaglass.bar

import android.app.Activity
import android.os.Trace
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import io.github.maciasdav.instaglass.core.Debug
import io.github.maciasdav.instaglass.core.Ig
import io.github.maciasdav.instaglass.core.safe
import io.github.maciasdav.instaglass.settings.GlassParams
import java.lang.ref.WeakReference
import java.util.WeakHashMap

/**
 * Watches every Instagram window from the moment its Activity is created and
 * installs the glass as soon as a tab bar shows up: before the first frame
 * it would be visible in, so you never see the original bar and then a jump.
 *
 * It only searches after a layout change (a bar can't appear without a
 * layout pass), and the search is a findViewById by resource name.
 */
internal object WindowWatcher {

    /** Updated on every onResume from `debug.igglass.off`. */
    @Volatile
    var enabled = true
        private set

    private val watchers = WeakHashMap<View, Watcher>()

    /** From this window width on, Instagram uses the side rail. */
    private const val WIDE_WINDOW_DP = 600

    fun watch(activity: Activity) {
        val decor = activity.window?.decorView ?: return
        if (watchers.containsKey(decor)) return
        watchers[decor] = Watcher(decor)
    }

    fun refreshEnabled() {
        enabled = !Debug.isOff
    }

    /** Search for bars again on the next frame (after tearing one down). */
    fun requestScan(root: View) {
        watchers[root]?.let {
            it.dirty = true
            root.invalidate()
        }
    }

    private class Watcher(private val decor: View) {
        var dirty = true

        private val layoutListener = ViewTreeObserver.OnGlobalLayoutListener { dirty = true }

        private val preDraw = ViewTreeObserver.OnPreDrawListener {
            var draw = true
            if (dirty && enabled) {
                dirty = false
                safe("looking for bars") { draw = !scan() }
            }
            draw
        }

        init {
            val vto = decor.viewTreeObserver
            vto.addOnGlobalLayoutListener(layoutListener)
            vto.addOnPreDrawListener(preDraw)
            decor.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = Unit

                override fun onViewDetachedFromWindow(v: View) {
                    safe("stopping watch") {
                        watchers.remove(decor)
                        v.viewTreeObserver.removeOnGlobalLayoutListener(layoutListener)
                        v.viewTreeObserver.removeOnPreDrawListener(preDraw)
                    }
                    v.removeOnAttachStateChangeListener(this)
                }
            })
        }

        /** The bar already found: while it stays attached there's no need to search. */
        private var bar: WeakReference<ViewGroup>? = null

        /** True if it installed something and the frame must wait for the new layout. */
        fun scan(): Boolean {
            Trace.beginSection("InstaGlass:scan")
            try {
                // The side rail only exists in wide windows.
                if (GlassParams.RAIL_GLASS && decor.resources.configuration.screenWidthDp >= WIDE_WINDOW_DP) {
                    (Ig.find(decor, "ls_nav_bar") as? ViewGroup)?.let(RailGlass::attach)
                }
                val known = bar?.get()?.takeIf { it.isAttachedToWindow }
                if (known != null && TabBar.isInstalled(known)) return false
                val found = known ?: (Ig.find(decor, "tab_bar") as? ViewGroup)?.also { bar = WeakReference(it) }
                return found != null && TabBar.install(found)
            } finally {
                Trace.endSection()
            }
        }
    }
}
