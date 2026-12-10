package com.gk.voicetwin.dsp

import com.gk.voicetwin.audio.AudioData

data class CleanOptions(
    val noiseReduction: Float = 0.6f,   // 0..1
    val removeHum: Boolean = true,      // 50/60 Hz electrical hum
    val trimSilence: Boolean = true,
    val shortenPauses: Boolean = true,
    val normalize: Boolean = true,
)

/** Studio-style clean-up chain that runs fully on the phone. */
object Cleaner {
    fun clean(a: AudioData, o: CleanOptions, keepTiming: Boolean = false, progress: (Float) -> Unit = {}): AudioData {
        val sr = a.sampleRate
        var x = a.samples.copyOf()
        Dynamics.removeDc(x)
        Biquad.highPass(sr, 70.0).processInPlace(x)                  // rumble / handling noise
        // Notch hum only when it is really there, and very narrowly: 100-150 Hz is also where a male voice lives.
        if (o.removeHum) detectHum(x, sr)?.let { hz ->
            for (h in 1..3) Biquad.peaking(sr, hz * h, 30.0, -24.0).processInPlace(x)
        }
        progress(0.05f)
        x = NoiseReducer.process(x, sr, o.noiseReduction) { progress(0.05f + 0.8f * it) }
        Biquad.peaking(sr, 300.0, 1.0, -1.5).processInPlace(x)       // slight de-mud
        Biquad.peaking(sr, 4000.0, 1.0, 1.5).processInPlace(x)       // slight clarity
        if (!keepTiming) {
            if (o.trimSilence) x = Vad.trim(x, sr)
            if (o.shortenPauses) x = Vad.shortenPauses(x, sr)
        }
        if (o.normalize) Dynamics.normalize(x, sr, -18.0, -1.0)
        Dynamics.fadeEdges(x, sr)
        progress(1f)
        return AudioData(x, sr)
    }

    /** 50 or 60 if mains hum stands > 12 dB above its neighbours in the quiet parts, else null. */
    fun detectHum(x: FloatArray, sr: Int): Double? {
        val w = sr / 2
        if (x.size < 2 * w) return null
        val wins = (0 until x.size / w).map { it * w }
        val quiet = wins.sortedBy { o -> var e = 0.0; for (i in o until o + w) e += x[i] * x[i]; e }.take(maxOf(2, wins.size / 4))
        fun power(f: Double): Double = quiet.sumOf { o -> goertzel(x, o, w, sr, f) }
        for (hz in listOf(50.0, 60.0)) {
            val p = power(hz)
            val ref = (power(hz - 6) + power(hz + 6) + 1e-12) / 2
            if (p > ref * 16) return hz
        }
        return null
    }

    private fun goertzel(x: FloatArray, o: Int, n: Int, sr: Int, f: Double): Double {
        val c = 2 * kotlin.math.cos(2 * Math.PI * f / sr)
        var s1 = 0.0; var s2 = 0.0
        for (i in o until o + n) { val s0 = x[i] + c * s1 - s2; s2 = s1; s1 = s0 }
        return s1 * s1 + s2 * s2 - c * s1 * s2
    }
}
