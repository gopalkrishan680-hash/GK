package com.gk.sketchreel.core

/** Pace of one drawn scene, measured from the reference video. All values in seconds. */
object RevealTiming {
    const val FADE = 0.5
    const val EDGE = 0.012f

    data class State(val line: Float, val color: Float)

    /** Progress runs slightly past 0..1 so the soft edge is fully off at the start and fully done at the end. */
    fun at(t: Double, duration: Double): State {
        val lineEnd = minOf(1.7, duration * 0.24)
        val colorStart = lineEnd + minOf(0.45, duration * 0.05)
        val colorEnd = maxOf(colorStart + 0.1, duration - minOf(0.8, duration * 0.10))
        return State(span(t, 0.0, lineEnd), span(t, colorStart, colorEnd))
    }

    private fun span(t: Double, a: Double, b: Double): Float {
        val p = ((t - a) / (b - a)).coerceIn(0.0, 1.0).toFloat()
        return -EDGE + p * (1f + 2 * EDGE)
    }
}
