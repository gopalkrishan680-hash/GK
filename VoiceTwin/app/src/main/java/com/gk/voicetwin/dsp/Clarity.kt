package com.gk.voicetwin.dsp

import kotlin.math.sqrt

/**
 * "Air" restoration. The voice AI works at 22 kHz, so nothing above ~8–10 kHz survives and the voice sounds a bit
 * like a phone call. This regenerates that top octave from the 3–6.5 kHz band (harmonic exciter), adds it back
 * quietly and gives the presence region a small lift. Works on 44.1/48 kHz audio, in place.
 */
object Clarity {
    fun process(x: FloatArray, sr: Int, amount: Double = 1.0) {
        if (amount <= 0 || sr < 32000 || x.size < sr / 10) return
        val band = x.copyOf()
        Biquad.highPass(sr, 3000.0).processInPlace(band)
        Biquad.lowPass(sr, 6500.0).processInPlace(band)
        // even + odd harmonics -> energy at 6–13 kHz
        var bp = 0.0
        for (v in band) bp += v * v
        val bRms = sqrt(bp / band.size).coerceAtLeast(1e-9)
        val drive = (0.5 / bRms).toFloat().coerceAtMost(200f)
        for (i in band.indices) {
            val d = band[i] * drive
            band[i] = (kotlin.math.abs(d) * 0.6f + kotlin.math.tanh(d * 2f) * 0.4f)
        }
        Biquad.highPass(sr, 7000.0).processInPlace(band)
        Biquad.highPass(sr, 7000.0).processInPlace(band)
        Biquad.lowPass(sr, 14000.0).processInPlace(band)
        var xp = 0.0; var hp = 0.0
        for (i in x.indices) { xp += x[i] * x[i]; hp += band[i] * band[i] }
        if (hp <= 0) return
        // generated air sits ~26 dB under the voice; it follows the voice's own loudness envelope
        val g = (amount * Dynamics.dbToLin(-26.0) * sqrt(xp / hp)).toFloat()
        for (i in x.indices) x[i] += band[i] * g
        Biquad.peaking(sr, 3500.0, 0.8, 1.2 * amount).processInPlace(x)
    }
}
