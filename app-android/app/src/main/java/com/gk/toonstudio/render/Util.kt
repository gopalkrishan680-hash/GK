package com.gk.toonstudio.render

import android.graphics.Color
import android.graphics.Path
import android.graphics.RectF
import androidx.core.graphics.PathParser
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

object Col {
    private val cache = HashMap<String, Int>()
    fun parse(s: String?, fallback: Int = Color.MAGENTA): Int {
        if (s.isNullOrBlank()) return fallback
        return cache.getOrPut(s) {
            try { Color.parseColor(s.trim()) } catch (e: Exception) { fallback }
        }
    }
    fun mix(a: Int, b: Int, t: Float): Int {
        val u = t.coerceIn(0f, 1f)
        return Color.argb(
            (Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * u).toInt(),
            (Color.red(a) + (Color.red(b) - Color.red(a)) * u).toInt(),
            (Color.green(a) + (Color.green(b) - Color.green(a)) * u).toInt(),
            (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * u).toInt(),
        )
    }
    fun darken(c: Int, t: Float) = mix(c, Color.rgb(25, 12, 30), t)
    fun lighten(c: Int, t: Float) = mix(c, Color.WHITE, t)
    fun alpha(c: Int, a: Float) = Color.argb((255 * a.coerceIn(0f, 1f)).toInt(), Color.red(c), Color.green(c), Color.blue(c))
    /** Kisi color ki roshni 0..1 */
    fun luma(c: Int) = (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)) / 255f
}

object Paths {
    private val cache = HashMap<String, Path?>()
    /** SVG path data ko Android Path mein badalta hai. Galat data par null. */
    fun parse(d: String): Path? = cache.getOrPut(d) {
        if (d.isBlank()) null else try { PathParser.createPathFromPathData(d.trim()) } catch (e: Throwable) { null }
    }
    fun bounds(p: Path): RectF = RectF().also { p.computeBounds(it, true) }
}

object Ease {
    fun clamp01(x: Float) = x.coerceIn(0f, 1f)
    fun outCubic(x: Float) = 1f - (1f - clamp01(x)).pow(3)
    fun inOutSine(x: Float) = (-(kotlin.math.cos(PI * clamp01(x)) - 1) / 2).toFloat()
    /** Pop-in ke liye halka sa overshoot. */
    fun outBack(x: Float): Float {
        val c1 = 1.70158f; val c3 = c1 + 1
        val t = clamp01(x) - 1
        return 1 + c3 * t * t * t + c1 * t * t
    }
    fun outElastic(x: Float): Float {
        val t = clamp01(x)
        if (t == 0f || t == 1f) return t
        return (2.0.pow(-10.0 * t) * sin((t * 10 - 0.75) * (2 * PI / 3)) + 1).toFloat()
    }
    fun smooth(a: Float, b: Float, t: Float) = a + (b - a) * inOutSine(t)
    fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
    /** 0 -> 1 -> 0 hump, x 0..1 */
    fun hump(x: Float) = if (x <= 0f || x >= 1f) 0f else sin(PI * x).toFloat()
    fun decay(x: Float, k: Float = 6f) = if (x < 0) 0f else exp(-k * x)
    fun minmax(v: Float, a: Float, b: Float) = max(a, min(b, v))
}

/** Seed se tay hone wala random, taaki har render ek jaisa bane. */
class Rng(seed: Long) {
    private var s = seed xor 0x5DEECE66DL
    fun next(): Float {
        s = (s * 6364136223846793005L + 1442695040888963407L)
        return ((s ushr 33) and 0xFFFFFF).toFloat() / 0xFFFFFF.toFloat()
    }
    fun range(a: Float, b: Float) = a + (b - a) * next()
}

fun hash01(vararg xs: Int): Float {
    var h = 2166136261L.toInt()
    for (x in xs) { h = (h xor x) * 16777619 }
    h = h xor (h ushr 13); h *= 0x5bd1e995; h = h xor (h ushr 15)
    return ((h ushr 8) and 0xFFFF) / 65535f
}
