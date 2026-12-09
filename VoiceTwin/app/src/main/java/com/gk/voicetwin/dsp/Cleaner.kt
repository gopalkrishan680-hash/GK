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
        if (o.removeHum) for (f in listOf(50.0, 60.0, 100.0, 120.0, 150.0))
            Biquad.peaking(sr, f, 12.0, -18.0).processInPlace(x)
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
}
