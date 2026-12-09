package com.gk.voicetwin.dsp

import kotlin.math.sqrt

/** OpenVoice input features: |STFT| with n_fft=1024, hop=256, Hann, reflect padding, center=False. */
object OvSpectrogram {
    const val N_FFT = 1024
    const val HOP = 256
    const val BINS = N_FFT / 2 + 1
    private val fft = Fft(N_FFT)
    private val win = hannPeriodic(N_FFT)

    /** Returns frame-major [T][513] magnitudes and T. */
    @Synchronized
    fun compute(x: FloatArray): Pair<FloatArray, Int> {
        val pad = (N_FFT - HOP) / 2
        val n = x.size + 2 * pad
        fun at(i: Int): Float {
            var j = i - pad
            if (j < 0) j = -j
            if (j >= x.size) j = 2 * (x.size - 1) - j
            return x[j.coerceIn(0, x.size - 1)]
        }
        val t = (n - N_FFT) / HOP + 1
        val out = FloatArray(t * BINS)
        val re = DoubleArray(N_FFT); val im = DoubleArray(N_FFT)
        for (f in 0 until t) {
            val o = f * HOP
            for (i in 0 until N_FFT) { re[i] = at(o + i) * win[i]; im[i] = 0.0 }
            fft.forward(re, im)
            for (k in 0 until BINS) out[f * BINS + k] = sqrt(re[k] * re[k] + im[k] * im[k] + 1e-6).toFloat()
        }
        return out to t
    }
}
