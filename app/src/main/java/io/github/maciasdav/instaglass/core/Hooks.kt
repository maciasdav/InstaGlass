package io.github.maciasdav.instaglass.core

import android.app.Activity
import android.graphics.Point
import android.graphics.Rect
import android.os.Bundle
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedHelpers
import io.github.maciasdav.instaglass.bar.LayoutGuard
import io.github.maciasdav.instaglass.bar.ScrollBus
import io.github.maciasdav.instaglass.bar.WindowWatcher
import io.github.maciasdav.instaglass.reels.LithoVisibleArea
import io.github.maciasdav.instaglass.settings.ModulePrefs
import io.github.maciasdav.instaglass.video.VideoBlur

/**
 * The module's hooks. They all target system classes (Activity, View,
 * ViewGroup, SurfaceView), never Instagram's obfuscated classes.
 *
 * Every call to a hooked method goes through the LSPosed bridge, which costs
 * something even when the hook does nothing. The hottest methods (measuring
 * and laying out views, getGlobalVisibleRect) are only hooked the first time
 * they are needed: [ensureLayoutHooks] and [ensureVisibleRectHook].
 */
internal object Hooks {

    /** True inside Instagram (the settings app has no LSPosed). */
    private var active = false
    private var layoutHooked = false
    private var visibleRectHooked = false

    /** The essential ones, when the module loads. */
    fun installBase() {
        active = true
        safe("Activity hooks") { hookActivity() }
        safe("scroll hook") { hookScroll() }
        safe("SurfaceView hooks") { hookSurfaceViews() }
    }

    /** For [LayoutGuard]: with the classic bar, or with the floating one when going to Reels. */
    fun ensureLayoutHooks() {
        if (!active || layoutHooked) return
        layoutHooked = true
        safe("layout hooks") {
            XposedHelpers.findAndHookMethod(
                View::class.java, "setLayoutParams", ViewGroup.LayoutParams::class.java,
                before { param ->
                    LayoutGuard.beforeSetLayoutParams(param.thisObject as View, param.args[0] as? ViewGroup.LayoutParams)
                },
            )
            val int = Int::class.javaPrimitiveType
            XposedHelpers.findAndHookMethod(
                ViewGroup::class.java, "measureChildWithMargins", View::class.java, int, int, int, int,
                before { param -> (param.args[0] as? View)?.let(LayoutGuard::beforeMeasureChild) },
            )
            GlassLog.i("layout hooks installed")
        }
    }

    /** For [LithoVisibleArea]: the first time the Reels UI is lifted. */
    fun ensureVisibleRectHook() {
        if (!active || visibleRectHooked) return
        visibleRectHooked = true
        safe("getGlobalVisibleRect hook") {
            XposedHelpers.findAndHookMethod(
                View::class.java, "getGlobalVisibleRect", Rect::class.java, Point::class.java,
                after { param ->
                    val rect = param.args[0] as? Rect ?: return@after
                    LithoVisibleArea.afterGetGlobalVisibleRect(
                        param.thisObject as View, rect, param.args[1] as? Point, param.result == true,
                    )
                },
            )
            GlassLog.i("visible area hook installed")
        }
    }

    private fun hookActivity() {
        XposedHelpers.findAndHookMethod(Activity::class.java, "onCreate", Bundle::class.java, after { param ->
            val activity = param.thisObject as Activity
            GlassLog.i("onCreate: ${activity.javaClass.name}")
            // From the start, so the bar is set up before its first frame.
            WindowWatcher.watch(activity)
        })
        XposedHelpers.findAndHookMethod(Activity::class.java, "onResume", after { param ->
            val activity = param.thisObject as Activity
            // Coming back to Instagram from the app applies the new settings.
            safe("reloading settings") { ModulePrefs.reloadIfChanged() }
            WindowWatcher.refreshEnabled()
            val decor = activity.window?.decorView ?: return@after
            WindowWatcher.requestScan(decor)
            if (Debug.dump) decor.postDelayed({ safe("view dump") { ViewDumper.dump(activity) } }, DUMP_DELAY_MS)
        })
    }

    /** See [ScrollBus]. */
    private fun hookScroll() {
        val int = Int::class.javaPrimitiveType
        XposedHelpers.findAndHookMethod(
            View::class.java, "onScrollChanged", int, int, int, int,
            before { param ->
                ScrollBus.onScrollChanged(param.thisObject as View, param.args[1] as Int, param.args[3] as Int)
            },
        )
    }

    /** Keeps track of SurfaceViews (videos) for [VideoBlur]. */
    private fun hookSurfaceViews() {
        XposedHelpers.findAndHookMethod(SurfaceView::class.java, "onAttachedToWindow", after { param ->
            VideoBlur.Registry.attached(param.thisObject as SurfaceView)
        })
        XposedHelpers.findAndHookMethod(SurfaceView::class.java, "onDetachedFromWindow", before { param ->
            VideoBlur.Registry.detached(param.thisObject as SurfaceView)
        })
    }

    private const val DUMP_DELAY_MS = 2000L

    /** Hook that runs after the method; any failure stays in the log. */
    private fun after(block: (XC_MethodHook.MethodHookParam) -> Unit) = object : XC_MethodHook() {
        override fun afterHookedMethod(param: MethodHookParam) {
            safe("hook ${param.method.name}") { block(param) }
        }
    }

    private fun before(block: (XC_MethodHook.MethodHookParam) -> Unit) = object : XC_MethodHook() {
        override fun beforeHookedMethod(param: MethodHookParam) {
            safe("hook ${param.method.name}") { block(param) }
        }
    }
}
