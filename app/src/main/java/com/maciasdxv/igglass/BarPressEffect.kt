package com.maciasdxv.igglass

import android.view.Choreographer
import android.view.View
import kotlin.math.abs
import kotlin.math.sign

/**
 * La reacción de la barra al dedo, como en iOS 26:
 *  - al presionar, la barra crece un poco y se aclara bajo el dedo;
 *  - mientras el dedo se mueve, la barra lo sigue con resistencia de goma:
 *    cuanto más se aleja, más se desplaza y se estira, sin llegar a soltarse;
 *  - al soltar, todo vuelve a su sitio con un pequeño rebote.
 *
 * También lleva el encogido por scroll ([setCompact]): la barra se reduce
 * hacia abajo, manteniendo fijo su borde inferior.
 *
 * Se aplica con escala y traslación de la propia vista de la barra, así que
 * cápsula, iconos y píldora se mueven juntos. Solo se tocan esas propiedades
 * mientras hay algo que animar; en reposo quedan como las dejó Instagram.
 */
internal class BarPressEffect(
    private val bar: View,
    /** Barra lateral: el eje largo (más desplazamiento y estiramiento) es Y en vez de X. */
    private val vertical: Boolean = false,
) {

    private val density = bar.resources.displayMetrics.density
    private fun dp(value: Float) = value * density

    /** 0 en reposo, 1 presionada. Lo lee la cápsula para el brillo. */
    var amount = 0f
        private set

    /** Dónde está el dedo, en coordenadas de la barra. */
    var touchX = 0f
        private set
    var touchY = 0f
        private set

    private val press = Spring(PRESS_STIFFNESS, PRESS_DAMPING)
    private val shiftX = Spring(SHIFT_STIFFNESS, SHIFT_DAMPING)
    private val shiftY = Spring(SHIFT_STIFFNESS, SHIFT_DAMPING)
    private val compact = Spring(COMPACT_STIFFNESS, COMPACT_DAMPING)

    /** Si la barra está encogida (o yendo hacia ello). */
    val isCompact: Boolean
        get() = compact.target == 1.0

    /** Valores de Instagram al empezar, para sumarles el efecto y devolverlos al acabar. */
    private var baseTx = 0f
    private var baseTy = 0f
    private var baseSx = 1f
    private var baseSy = 1f

    private var active = false
    private var running = false
    private var lastFrameNanos = -1L
    private val frameCallback = Choreographer.FrameCallback { now -> safe("frame presión") { onFrame(now) } }

    /**
     * Recibe la vuelta lanzada en el RenderThread al soltar (null si se
     * interrumpe), para que la capa de la píldora la siga en su hilo.
     */
    var onRenderThreadRelease: ((BarReleaseAnim?) -> Unit)? = null

    /** Animaciones de la vuelta en el RenderThread aún en curso. */
    private val rtAnimators = ArrayList<android.animation.Animator>()

    fun down(x: Float, y: Float) {
        cancelRenderThreadRelease()
        activate()
        // Tocar la barra encogida la devuelve a su tamaño.
        compact.target = 0.0
        touchX = x
        touchY = y
        press.target = 1.0
        shiftX.target = 0.0
        shiftY.target = 0.0
        start()
    }

    /**
     * [x],[y]: el dedo en coordenadas de la barra. [dx],[dy]: cuánto se ha
     * movido desde que tocó, en px de pantalla.
     */
    fun move(x: Float, y: Float, dx: Float, dy: Float) {
        if (!active) return
        touchX = x
        touchY = y
        shiftX.target = rubberBand(dx, maxShiftX()).toDouble()
        shiftY.target = rubberBand(dy, maxShiftY()).toDouble()
        start()
    }

    /** Los parámetros PRESS_*_X son del eje de las pestañas; en vertical van a Y. */
    private fun maxShiftX() = dp(if (vertical) GlassParams.PRESS_MAX_SHIFT_Y_DP else GlassParams.PRESS_MAX_SHIFT_X_DP)
    private fun maxShiftY() = dp(if (vertical) GlassParams.PRESS_MAX_SHIFT_X_DP else GlassParams.PRESS_MAX_SHIFT_Y_DP)

    fun setCompact(value: Boolean) {
        val target = if (value) 1.0 else 0.0
        if (compact.target == target) return
        if (value) activate()
        compact.target = target
        start()
    }

    /** Guarda los valores de Instagram la primera vez que el efecto toma la barra. */
    private fun activate() {
        if (active) return
        baseTx = bar.translationX
        baseTy = bar.translationY
        baseSx = bar.scaleX
        baseSy = bar.scaleY
        active = true
    }

    fun up() {
        if (releaseOnRenderThread()) return
        press.target = 0.0
        shiftX.target = 0.0
        shiftY.target = 0.0
        start()
    }

    /**
     * Al soltar, Instagram suele cambiar de pestaña y bloquear su hilo principal
     * (la primera vez, hasta ~650 ms). Los resortes de aquí se congelarían con la
     * barra agrandada (o a medio desencoger) y luego darían un brinco. En su lugar, la vuelta a reposo se lanza en el
     * RenderThread con la misma curva de resorte: sigue aunque Instagram esté
     * bloqueado. False si no se puede (y entonces se usan los resortes).
     */
    private fun releaseOnRenderThread(): Boolean {
        if (!active || !GlassParams.PRESS_RELEASE_RENDER_THREAD || !RenderThreadAnim.available) return false
        // Solo si la barra vuelve a su tamaño completo (tocarla la desencoge).
        if (compact.target != 0.0) return false
        if (!bar.isAttachedToWindow) return false
        // Si viene encogida, escala y altura van con la misma curva: así el
        // borde inferior se queda en su sitio durante toda la vuelta.
        val expanding = compact.value != 0.0
        val scaleCurve = if (expanding) COMPACT_CURVE else SCALE_CURVE
        val shiftCurve = if (expanding) COMPACT_CURVE else SHIFT_CURVE
        return try {
            val from = floatArrayOf(bar.scaleX, bar.scaleY, bar.translationX, bar.translationY)
            val to = floatArrayOf(baseSx, baseSy, baseTx, baseTy)
            stop()
            press.reset()
            shiftX.reset()
            shiftY.reset()
            compact.reset()
            active = false
            amount = 0f
            rtAnimators += RenderThreadAnim.start(bar, RenderThreadAnim.SCALE_X!!, to[0], scaleCurve)
            rtAnimators += RenderThreadAnim.start(bar, RenderThreadAnim.SCALE_Y!!, to[1], scaleCurve)
            rtAnimators += RenderThreadAnim.start(bar, RenderThreadAnim.TRANSLATION_X!!, to[2], shiftCurve)
            rtAnimators += RenderThreadAnim.start(bar, RenderThreadAnim.TRANSLATION_Y!!, to[3], shiftCurve)
            onRenderThreadRelease?.invoke(
                BarReleaseAnim(from, to, bar.pivotX, bar.pivotY, scaleCurve, shiftCurve),
            )
            // El brillo vive en el fondo de la barra: apagarlo en el próximo frame.
            bar.invalidate()
            true
        } catch (t: Throwable) {
            GlassLog.w("la vuelta en RenderThread falló; uso los resortes", t)
            cancelRenderThreadRelease()
            false
        }
    }

    /** Un dedo nuevo antes de que acabe la vuelta: pararla y seguir desde aquí. */
    private fun cancelRenderThreadRelease() {
        if (rtAnimators.isEmpty()) return
        rtAnimators.forEach { safe("cancelar vuelta RT") { it.cancel() } }
        rtAnimators.clear()
        onRenderThreadRelease?.invoke(null)
    }

    fun stop() {
        if (running) Choreographer.getInstance().removeFrameCallback(frameCallback)
        running = false
    }

    private fun start() {
        if (running) return
        running = true
        lastFrameNanos = -1L
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    private fun onFrame(now: Long) {
        if (!running) return
        val dt = if (lastFrameNanos < 0) 0.0 else (now - lastFrameNanos) / 1e9
        lastFrameNanos = now
        press.step(dt)
        shiftX.step(dt)
        shiftY.step(dt)
        compact.step(dt)
        if (!active) {
            running = false
            return
        }
        apply()
        val settled = press.settled && shiftX.settled && shiftY.settled && compact.settled
        if (settled && press.target == 0.0 && compact.target == 0.0) {
            // Devolver la barra exactamente como estaba.
            active = false
            amount = 0f
            bar.translationX = baseTx
            bar.translationY = baseTy
            bar.scaleX = baseSx
            bar.scaleY = baseSy
            bar.invalidate()
            running = false
            return
        }
        if (settled) {
            running = false
            return
        }
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    private fun apply() {
        amount = press.value.toFloat().coerceIn(0f, 1.2f)
        val sx = shiftX.value.toFloat()
        val sy = shiftY.value.toFloat()
        val maxX = maxShiftX()
        val maxY = maxShiftY()
        // Crece al presionar y se estira en el eje hacia el que tira el dedo.
        val grow = GlassParams.PRESS_SCALE * press.value.toFloat()
        val stretchX = (if (vertical) GlassParams.PRESS_STRETCH_Y else GlassParams.PRESS_STRETCH) * (abs(sx) / maxX)
        val stretchY = (if (vertical) GlassParams.PRESS_STRETCH else GlassParams.PRESS_STRETCH_Y) * (abs(sy) / maxY)
        // Al estirarse en el eje largo, el corto se estrecha un poco (y viceversa, menos).
        val thinX = if (vertical) 0.25f else 0.5f
        val thinY = if (vertical) 0.5f else 0.25f
        // Encogida: escala menor y el borde inferior en su sitio (+ una pequeña caída).
        val c = compact.value.toFloat()
        val shrink = 1f - (1f - GlassParams.COMPACT_SCALE) * c
        val keepBottom = bar.height * (1f - shrink) / 2f + dp(GlassParams.COMPACT_DROP_DP) * c
        bar.translationX = baseTx + sx
        bar.translationY = baseTy + sy + keepBottom
        bar.scaleX = baseSx * shrink * (1f + grow + stretchX - stretchY * thinX)
        bar.scaleY = baseSy * shrink * (1f + grow + stretchY - stretchX * thinY)
        // El brillo bajo el dedo vive en el fondo de la barra.
        bar.invalidate()
    }

    /** Resorte 1D con el mismo integrador que la píldora (subpasos de 1/240 s). */
    private class Spring(private val stiffness: Double, private val damping: Double) {
        var value = 0.0
        var velocity = 0.0
        var target = 0.0

        val settled: Boolean
            get() = abs(value - target) < 0.001 && abs(velocity) < 0.01

        fun reset() {
            value = 0.0
            velocity = 0.0
            target = 0.0
        }

        fun step(dt: Double) {
            var t = dt
            while (t > 0) {
                val h = if (t > 1 / 240.0) 1 / 240.0 else t
                velocity += (-stiffness * (value - target) - damping * velocity) * h
                value += velocity * h
                t -= h
            }
            if (settled) {
                value = target
                velocity = 0.0
            }
        }
    }

    private companion object {
        /** Presión: rápida y apenas sin rebote. */
        const val PRESS_STIFFNESS = 500.0
        const val PRESS_DAMPING = 36.0

        /** Desplazamiento: más blando, con rebote al soltar. */
        const val SHIFT_STIFFNESS = 260.0
        const val SHIFT_DAMPING = 18.0

        /** Encogido: suave, sin rebote apreciable. */
        const val COMPACT_STIFFNESS = 220.0
        const val COMPACT_DAMPING = 28.0

        /** Las mismas curvas de presión y desplazamiento, para la vuelta en el RenderThread. */
        val SCALE_CURVE by lazy { SpringCurve(PRESS_STIFFNESS, PRESS_DAMPING) }
        val SHIFT_CURVE by lazy { SpringCurve(SHIFT_STIFFNESS, SHIFT_DAMPING) }
        val COMPACT_CURVE by lazy { SpringCurve(COMPACT_STIFFNESS, COMPACT_DAMPING) }

        /**
         * Resistencia de goma (la de iOS): crece casi lineal al principio y se
         * acerca a [max] sin llegar nunca, por lejos que vaya el dedo.
         */
        fun rubberBand(distance: Float, max: Float): Float {
            if (max <= 0f) return 0f
            val x = abs(distance) / max
            return sign(distance) * max * (1f - 1f / (x * 0.55f + 1f))
        }
    }
}
