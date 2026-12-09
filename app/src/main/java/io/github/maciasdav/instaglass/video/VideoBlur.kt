package io.github.maciasdav.instaglass.video

import android.graphics.Rect
import android.graphics.RectF
import android.view.SurfaceControl
import android.view.SurfaceView
import android.view.View
import io.github.maciasdav.instaglass.core.GlassLog
import io.github.maciasdav.instaglass.core.safe
import io.github.maciasdav.instaglass.settings.GlassParams
import java.lang.reflect.Method
import java.util.WeakHashMap
import kotlin.math.roundToInt

/**
 * Glass over Instagram's videos.
 *
 * Videos play in SurfaceViews: the system compositor paints them on a
 * separate layer below the window, and the app only leaves a transparent
 * hole. The [CapsuleDrawable] capture sees that hole, not the video, so the
 * video would look sharp under the capsule.
 *
 * For every SurfaceView under the capsule, a child compositor layer is
 * created with the capsule's shape and a background blur: the compositor
 * blurs the video below it, and the capsule's tint and rim are painted on
 * top as usual. There is no lens over videos: the compositor can only blur.
 *
 * It uses hidden SurfaceControl methods (setEffectLayer,
 * setBackgroundBlurRadius, setCornerRadius). If they're missing, it turns
 * itself off and the video shows sharp.
 */
internal class VideoBlur(
    private val bar: View,
    /** The capsule as it looks now, in window coordinates; false if it isn't visible. */
    private val capsuleInWindow: (RectF) -> Boolean,
) {

    private class Layer(val parent: SurfaceControl, val child: SurfaceControl) {
        val crop = Rect()
        var visible = false
    }

    private val layers = WeakHashMap<SurfaceView, Layer>()
    private val density = bar.resources.displayMetrics.density

    private val capsuleWindow = RectF()
    private val crop = Rect()
    private val loc = IntArray(2)

    /** It turns off after the first failure: the video just shows sharp again. */
    private var failed = false

    /** Places the blur layers under the capsule. Called on every OnPreDraw. */
    fun update() {
        if (failed || !Hidden.available || GlassParams.VIDEO_BLUR_RADIUS_DP <= 0f) return
        try {
            updateLayers()
        } catch (t: Throwable) {
            failed = true
            GlassLog.w("video blur failed; turning it off", t)
            release()
        }
    }

    private fun updateLayers() {
        // Videos that are gone: release their layers.
        val alive = Registry.surfaces()
        if (alive.isEmpty() && layers.isEmpty()) return
        layers.keys.filter { it !in alive }.forEach { sv -> layers.remove(sv)?.let(::release) }

        val root = bar.rootSurfaceControl ?: return
        if (!locateCapsule()) {
            hideAll(root)
            return
        }
        val radius = capsuleWindow.height() / 2f
        val blur = (GlassParams.VIDEO_BLUR_RADIUS_DP * density).roundToInt()

        // The transaction is only created if something changes (almost never with a still video).
        var pending: SurfaceControl.Transaction? = null
        fun t() = pending ?: SurfaceControl.Transaction().also { pending = it }
        for (sv in alive) {
            val parent = sv.surfaceControl?.takeIf {
                it.isValid && sv.isShown && sv.rootSurfaceControl === root
            }
            var layer = layers[sv]
            if (parent == null) {
                if (layer != null && layer.visible) {
                    t().setVisibility(layer.child, false)
                    layer.visible = false
                }
                continue
            }
            if (layer == null || layer.parent !== parent) {
                layer?.let { release(it) }
                layer = Layer(parent, Hidden.createEffectLayer(parent))
                layers[sv] = layer
            }

            // The capsule in the video surface's coordinates. If the video is
            // scaled (full-screen Reels), the child layer inherits that scale:
            // undo it.
            sv.getLocationInWindow(loc)
            val (sx, sy) = scaleOf(sv)
            crop.set(
                ((capsuleWindow.left - loc[0]) / sx).roundToInt(), ((capsuleWindow.top - loc[1]) / sy).roundToInt(),
                ((capsuleWindow.right - loc[0]) / sx).roundToInt(), ((capsuleWindow.bottom - loc[1]) / sy).roundToInt(),
            )
            val overlaps = crop.intersects(0, 0, sv.width, sv.height)
            if (!overlaps) {
                if (layer.visible) {
                    t().setVisibility(layer.child, false)
                    layer.visible = false
                }
                continue
            }
            if (!layer.visible || crop != layer.crop) {
                t().setCrop(layer.child, crop)
                t().setLayer(layer.child, 1)
                Hidden.setCornerRadius(t(), layer.child, radius / sy)
                Hidden.setBackgroundBlurRadius(t(), layer.child, blur)
                t().setVisibility(layer.child, true)
                layer.crop.set(crop)
                layer.visible = true
            }
        }
        pending?.let(root::applyTransactionOnDraw)
    }

    /** Combined scale of [view] and its ancestors. */
    private fun scaleOf(view: View): Pair<Float, Float> {
        var sx = 1f
        var sy = 1f
        var v: Any? = view
        while (v is View) {
            sx *= v.scaleX
            sy *= v.scaleY
            v = v.parent
        }
        return sx to sy
    }

    /** Removes every layer (on bar teardown). */
    fun release() {
        layers.values.forEach(::release)
        layers.clear()
    }

    private fun release(layer: Layer) {
        safe("releasing blur layer") {
            SurfaceControl.Transaction().reparent(layer.child, null).apply()
            layer.child.release()
        }
    }

    private fun hideAll(root: android.view.AttachedSurfaceControl) {
        val visible = layers.values.filter { it.visible }
        if (visible.isEmpty()) return
        val t = SurfaceControl.Transaction()
        visible.forEach {
            t.setVisibility(it.child, false)
            it.visible = false
        }
        root.applyTransactionOnDraw(t)
    }

    private fun locateCapsule(): Boolean = bar.isShown && capsuleInWindow(capsuleWindow) && !capsuleWindow.isEmpty

    /** The app's live SurfaceViews; kept up to date by the hooks in [Hooks]. */
    object Registry {
        private val attached = WeakHashMap<SurfaceView, Unit>()

        fun attached(sv: SurfaceView) {
            attached[sv] = Unit
        }

        fun detached(sv: SurfaceView) {
            attached.remove(sv)
        }

        fun surfaces(): List<SurfaceView> = attached.keys.toList()
    }

    /** Reflective access to the compositor's hidden methods. */
    private object Hidden {
        private val setEffectLayer: Method? = find(SurfaceControl.Builder::class.java, "setEffectLayer")
        private val setBlur: Method? = find(
            SurfaceControl.Transaction::class.java, "setBackgroundBlurRadius",
            SurfaceControl::class.java, Int::class.javaPrimitiveType!!,
        )
        private val setCorner: Method? = find(
            SurfaceControl.Transaction::class.java, "setCornerRadius",
            SurfaceControl::class.java, Float::class.javaPrimitiveType!!,
        )

        val available = (setEffectLayer != null && setBlur != null && setCorner != null).also {
            GlassLog.i("video blur: ${if (it) "available" else "NOT available (a hidden method is missing)"}")
        }

        fun createEffectLayer(parent: SurfaceControl): SurfaceControl {
            val builder = SurfaceControl.Builder().setName("instaglass-video-blur").setParent(parent)
            setEffectLayer!!.invoke(builder)
            return builder.build()
        }

        fun setBackgroundBlurRadius(t: SurfaceControl.Transaction, sc: SurfaceControl, radius: Int) {
            setBlur!!.invoke(t, sc, radius)
        }

        fun setCornerRadius(t: SurfaceControl.Transaction, sc: SurfaceControl, radius: Float) {
            setCorner!!.invoke(t, sc, radius)
        }

        private fun find(cls: Class<*>, name: String, vararg params: Class<*>): Method? = try {
            cls.getDeclaredMethod(name, *params).apply { isAccessible = true }
        } catch (t: Throwable) {
            GlassLog.w("hidden method $name not accessible: ${t.javaClass.simpleName}")
            null
        }
    }
}
