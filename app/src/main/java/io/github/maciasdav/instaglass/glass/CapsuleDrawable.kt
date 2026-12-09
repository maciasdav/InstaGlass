package io.github.maciasdav.instaglass.glass

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.view.View
import io.github.maciasdav.instaglass.bar.BarTransform
import io.github.maciasdav.instaglass.core.GlassLog
import io.github.maciasdav.instaglass.settings.GlassParams
import io.github.maciasdav.instaglass.settings.Settings
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * The glass capsule: the bar's background.
 *
 * It shows [backdrop]: what Instagram has behind the bar, at reduced
 * resolution and run through blur → saturation → lens.
 *
 * [backdrop] doesn't copy the content: it references the RenderNodes of the
 * views behind, the same ones Android already records to draw them. The
 * RenderThread draws them with whatever they hold in that frame, so the
 * glass follows the feed without re-recording anything on the main thread
 * (not even while Instagram is blocked). It's only re-recorded when the
 * capsule, the bar's transformation or the views behind change.
 */
internal class CapsuleDrawable(
    private val bar: View,
    /** The views behind the bar, bottom to top. */
    private val sources: () -> List<View>,
    /** Instagram's background color: picks the light or dark veil. */
    private val themeColor: () -> Int,
    /** The bar's transformation and the glow under the finger; null = none. */
    private val transform: BarTransform?,
    /** Places the capsule in bar coordinates; false if it doesn't fit. */
    private val shape: (RectF) -> Boolean,
) : Drawable() {

    private val density = bar.resources.displayMetrics.density
    private fun dp(value: Float) = value * density

    private val backdrop = RenderNode("instaglass-capsule")
    private val lensShader = RuntimeShader(Shaders.REFRACTION_DISPERSION)
    private val rim = GlassRim(density)
    private val tintPaint = Paint()
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val barMatrix = Matrix()
    private val barInverse = Matrix()

    private val capsule = RectF()
    private val localPath = Path()

    private var effectW = -1
    private var effectH = -1
    private var effectVersion = -1
    private var scale = GlassParams.CAPSULE_RESOLUTION_SCALE

    private var failed = false

    /** What was recorded last time: if it didn't change, the recording still works. */
    private val recordedRect = RectF()
    private val recordedMatrix = Matrix()
    private val recordedSources = ArrayList<View>()
    private var recordedColor = 0
    private var recordedVersion = -1

    /** The capsule in bar coordinates; false if it doesn't fit. */
    fun capsuleRect(out: RectF): Boolean = shape(out) && out.width() > 0f && out.height() > 0f

    /** Brings the recording of the content behind up to date. Call on every OnPreDraw. */
    fun updateBackdrop() {
        if (failed) return
        val views = sources()
        if (views.isEmpty()) return
        try {
            android.os.Trace.beginSection("InstaGlass:backdrop")
            record(views)
        } catch (t: Throwable) {
            failed = true
            GlassLog.w("the capsule failed to capture the backdrop; it stays opaque", t)
            invalidateSelf()
        } finally {
            android.os.Trace.endSection()
        }
    }

    private fun record(views: List<View>) {
        if (!capsuleRect(capsule)) return
        if (transform != null) transform.matrix(barMatrix) else barMatrix.set(bar.matrix)
        val color = themeColor()
        val version = Settings.version
        // With View.draw (no nodes) the recording is a copy: it must always be redone.
        // Android also drops recordings when it frees the window's resources
        // (when you switch to another app): redo it then too.
        if (ViewNodes.available && backdrop.hasDisplayList() && capsule == recordedRect && barMatrix == recordedMatrix && color == recordedColor &&
            version == recordedVersion && views == recordedSources
        ) {
            return
        }
        if (effectVersion != version) scale = GlassParams.CAPSULE_RESOLUTION_SCALE
        val w = ceil(capsule.width() * scale).toInt().coerceAtLeast(1)
        val h = ceil(capsule.height() * scale).toInt().coerceAtLeast(1)

        backdrop.setPosition(0, 0, w, h)
        val rec = backdrop.beginRecording(w, h)
        try {
            // Base: the theme color, in case the content doesn't cover everything.
            rec.drawColor(color)
            rec.scale(scale, scale)
            // Capsule → bar → the parent shared with the content.
            rec.translate(-capsule.left, -capsule.top)
            // Undo the bar's transformation (press, shrink) so the glass shows
            // what is really behind it.
            barMatrix.invert(barInverse)
            rec.concat(barInverse)
            rec.translate(-bar.left.toFloat(), -bar.top.toFloat())
            for (view in views) {
                val node = ViewNodes.of(view)
                if (node != null) {
                    // The node carries its own position and transformation.
                    rec.drawRenderNode(node)
                } else {
                    rec.save()
                    rec.translate(view.left + view.translationX, view.top + view.translationY)
                    view.draw(rec)
                    rec.restore()
                }
            }
        } finally {
            backdrop.endRecording()
        }
        recordedRect.set(capsule)
        recordedMatrix.set(barMatrix)
        recordedColor = color
        recordedVersion = version
        recordedSources.clear()
        recordedSources.addAll(views)
        if (w != effectW || h != effectH || effectVersion != version) {
            backdrop.setRenderEffect(effectFor(w, h))
            effectW = w
            effectH = h
            effectVersion = version
        }
    }

    /** Blur, then saturation, then lens. */
    private fun effectFor(w: Int, h: Int): RenderEffect {
        val blurPx = dp(GlassParams.CAPSULE_BLUR_DP) * scale
        var effect = if (blurPx > 0f) {
            RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
        } else {
            RenderEffect.createOffsetEffect(0f, 0f)
        }
        val saturation = ColorMatrix().apply { setSaturation(GlassParams.CAPSULE_SATURATION) }
        effect = RenderEffect.createChainEffect(
            RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(saturation)),
            effect,
        )
        val radius = minOf(w, h) / 2f
        lensShader.apply {
            setFloatUniform("size", w.toFloat(), h.toFloat())
            setFloatUniform("offset", 0f, 0f)
            setFloatUniform("cornerRadii", floatArrayOf(radius, radius, radius, radius))
            setFloatUniform("refractionHeight", dp(GlassParams.CAPSULE_LENS_HEIGHT_DP) * scale)
            setFloatUniform("refractionAmount", -dp(GlassParams.CAPSULE_LENS_AMOUNT_DP) * scale)
            setFloatUniform("depthEffect", 1f)
            setFloatUniform("chromaticAberration", if (GlassParams.CHROMATIC_ABERRATION) 1f else 0f)
        }
        return RenderEffect.createChainEffect(
            RenderEffect.createRuntimeShaderEffect(lensShader, "content"),
            effect,
        )
    }

    override fun draw(canvas: Canvas) {
        if (!capsuleRect(capsule)) return
        val w = capsule.width()
        val h = capsule.height()
        val radius = minOf(w, h) / 2f
        localPath.rewind()
        localPath.addRoundRect(0f, 0f, w, h, radius, radius, Path.Direction.CW)

        val color = themeColor()
        canvas.save()
        canvas.translate(capsule.left, capsule.top)
        canvas.clipPath(localPath)
        if (failed || !canvas.isHardwareAccelerated) {
            canvas.drawColor(color)
        } else {
            if (sources().isNotEmpty() && effectW > 0) {
                canvas.save()
                canvas.scale(1f / scale, 1f / scale)
                canvas.drawRenderNode(backdrop)
                canvas.restore()
            } else {
                // Nothing behind (side rail in its column): blurring a plain
                // color gives the same color.
                canvas.drawColor(color)
            }
            val dark = Theme.isDark(color)
            tintPaint.color = if (dark) 0xFF121212.toInt() else 0xFFFAFAFA.toInt()
            val tintAlpha = if (dark) GlassParams.CAPSULE_TINT_ALPHA else GlassParams.CAPSULE_TINT_ALPHA_LIGHT
            tintPaint.alpha = (tintAlpha * 255).roundToInt().coerceIn(0, 255)
            canvas.drawRect(0f, 0f, w, h, tintPaint)
            drawGlow(canvas)
            rim.drawEdge(canvas, localPath, GlassParams.CAPSULE_EDGE_ALPHA)
            rim.draw(canvas, localPath, w, h, radius, GlassParams.RIM_ALPHA)
        }
        canvas.restore()
    }

    /** Radial glow under the finger, proportional to the press. */
    private fun drawGlow(canvas: Canvas) {
        val t = transform ?: return
        val alpha = GlassParams.PRESS_GLOW_ALPHA * t.pressAmount()
        if (alpha <= 0.001f) return
        glowPaint.shader = RadialGradient(
            t.touchX - capsule.left, t.touchY - capsule.top, dp(GlassParams.PRESS_GLOW_RADIUS_DP),
            Color.argb((alpha * 255).roundToInt().coerceIn(0, 255), 255, 255, 255),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP,
        )
        canvas.drawPaint(glowPaint)
    }

    override fun setAlpha(alpha: Int) = Unit

    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/**
 * A view's RenderNode (View.mRenderNode, hidden). It's the one Android
 * records every frame to draw the view; it can be drawn somewhere else too.
 * If it can't be read, the capsule redraws the view with View.draw instead.
 */
internal object ViewNodes {
    private val nodeField = try {
        View::class.java.getDeclaredField("mRenderNode").apply { isAccessible = true }
    } catch (t: Throwable) {
        GlassLog.w("View.mRenderNode not accessible; the capsule redraws the content every frame", t)
        null
    }

    val available: Boolean get() = nodeField != null

    fun of(view: View): RenderNode? = try {
        nodeField?.get(view) as? RenderNode
    } catch (t: Throwable) {
        null
    }
}
