package io.github.maciasdav.instaglass.motion

import kotlin.math.floor

/**
 * An animation solved in advance: the values of something over time,
 * sampled at [HZ] from the start. It's simulated in one go (see [bake]), so
 * it can be handed to the RenderThread, which plays it without asking the
 * main thread, while we can still tell where it is at any moment without
 * reading it back from the view.
 */
internal class Track(private val samples: FloatArray) {

    /** Duration in ms (0 if nothing moves). */
    val durationMs: Long = ((samples.size - 1) * 1000L + HZ - 1) / HZ

    val start: Float get() = samples[0]
    val end: Float get() = samples[samples.size - 1]

    /** Value [ms] after the start; past the end, the final value. */
    fun at(ms: Double): Float {
        if (samples.size == 1) return samples[0]
        val pos = (ms * HZ / 1000.0).coerceIn(0.0, (samples.size - 1).toDouble())
        val i = floor(pos).toInt().coerceAtMost(samples.size - 2)
        val f = (pos - i).toFloat()
        return samples[i] + (samples[i + 1] - samples[i]) * f
    }

    /** Velocity [ms] after the start, in units per second. */
    fun velocityAt(ms: Double): Float {
        if (samples.size == 1 || ms >= durationMs) return 0f
        val h = 1000.0 / HZ
        return ((at(ms + h / 2) - at(ms - h / 2)) * HZ)
    }

    companion object {
        const val HZ = 240

        /** An animation lasts this long at most. */
        private const val MAX_SECONDS = 3.0

        /**
         * Simulates and records [count] quantities. [sample] writes the current
         * values into the array; [step] advances 1/[HZ] s and returns false
         * once nothing is moving anymore.
         */
        fun bake(count: Int, sample: (FloatArray) -> Unit, step: (Double) -> Boolean): Array<Track> {
            val rows = ArrayList<FloatArray>(256)
            fun record() = rows.add(FloatArray(count).also(sample))
            record()
            val dt = 1.0 / HZ
            var t = 0.0
            while (t < MAX_SECONDS) {
                val more = step(dt)
                t += dt
                record()
                if (!more) break
            }
            return Array(count) { k -> Track(FloatArray(rows.size) { rows[it][k] }) }
        }
    }
}
