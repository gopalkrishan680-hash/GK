package com.gk.voicetwin.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** In-place iterative radix-2 complex FFT of a fixed power-of-two size. */
class Fft(val n: Int) {
    private val cosT = DoubleArray(n / 2) { cos(-2.0 * PI * it / n) }
    private val sinT = DoubleArray(n / 2) { sin(-2.0 * PI * it / n) }
    private val rev = IntArray(n)

    init {
        require(n > 1 && (n and (n - 1)) == 0) { "FFT size must be a power of two" }
        var bits = 0
        while ((1 shl bits) < n) bits++
        for (i in 0 until n) {
            var r = 0
            var x = i
            repeat(bits) { r = (r shl 1) or (x and 1); x = x shr 1 }
            rev[i] = r
        }
    }

    fun forward(re: DoubleArray, im: DoubleArray) = transform(re, im, false)

    /** Inverse transform, scaled by 1/n. */
    fun inverse(re: DoubleArray, im: DoubleArray) {
        transform(re, im, true)
        val s = 1.0 / n
        for (i in 0 until n) { re[i] *= s; im[i] *= s }
    }

    private fun transform(re: DoubleArray, im: DoubleArray, inv: Boolean) {
        for (i in 0 until n) {
            val j = rev[i]
            if (j > i) {
                var t = re[i]; re[i] = re[j]; re[j] = t
                t = im[i]; im[i] = im[j]; im[j] = t
            }
        }
        var size = 2
        while (size <= n) {
            val half = size / 2
            val step = n / size
            var start = 0
            while (start < n) {
                var k = 0
                for (j in start until start + half) {
                    val wr = cosT[k]
                    val wi = if (inv) -sinT[k] else sinT[k]
                    val l = j + half
                    val tr = re[l] * wr - im[l] * wi
                    val ti = re[l] * wi + im[l] * wr
                    re[l] = re[j] - tr; im[l] = im[j] - ti
                    re[j] += tr; im[j] += ti
                    k += step
                }
                start += size
            }
            size *= 2
        }
    }
}

/** Periodic Hann window (same as torch.hann_window). */
fun hannPeriodic(n: Int): DoubleArray = DoubleArray(n) { 0.5 - 0.5 * cos(2.0 * PI * it / n) }
