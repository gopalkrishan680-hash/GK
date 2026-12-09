package com.gk.voicetwin.dsp

/**
 * A voice "flavour" applied on top of your cloned voice.
 * pitch: semitones (+ = higher / thinner, - = lower / thicker)
 * speed: 1.0 = unchanged
 * bass / presence / treble: EQ in dB (thick vs. thin, clarity, brightness)
 * punch: 0..1 compression (energy, loudness consistency)
 * volumeDb: final loudness offset
 * variation: 0..1 expressiveness of the AI conversion (model noise scale)
 */
data class VoiceStyle(
    val id: String,
    val name: String,
    val description: String,
    val pitch: Double = 0.0,
    val speed: Double = 1.0,
    val bassDb: Double = 0.0,
    val presenceDb: Double = 0.0,
    val trebleDb: Double = 0.0,
    val punch: Double = 0.3,
    val volumeDb: Double = 0.0,
    val variation: Double = 0.3,
) {
    fun apply(x: FloatArray, sr: Int): FloatArray {
        val y = TimeStretch.pitchAndSpeed(x, sr, pitch, speed)
        if (bassDb != 0.0) Biquad.lowShelf(sr, 220.0, bassDb).processInPlace(y)
        if (presenceDb != 0.0) Biquad.peaking(sr, 3000.0, 0.9, presenceDb).processInPlace(y)
        if (trebleDb != 0.0) Biquad.highShelf(sr, minOf(6500.0, sr * 0.4), trebleDb).processInPlace(y)
        Dynamics.compress(y, sr, punch)
        Dynamics.normalize(y, sr, targetDb = -18.0 + volumeDb, ceilingDb = -1.0)
        return y
    }

    companion object {
        val NATURAL = VoiceStyle("natural", "Natural", "Your cleaned voice, unchanged")
        val PRESETS = listOf(
            NATURAL,
            VoiceStyle("energy", "High Energy", "Brighter, faster, punchy - for hooks & intros",
                pitch = 1.0, speed = 1.06, bassDb = -1.0, presenceDb = 4.0, trebleDb = 2.5, punch = 0.75, volumeDb = 2.0, variation = 0.5),
            VoiceStyle("calm", "Calm", "Slower, warm and relaxed - for stories & explainers",
                pitch = -0.5, speed = 0.93, bassDb = 2.0, presenceDb = -2.0, trebleDb = -3.0, punch = 0.25, volumeDb = -2.0, variation = 0.2),
            VoiceStyle("deep", "Deep & Thick", "Heavier, bassy, movie-trailer voice",
                pitch = -2.5, bassDb = 5.0, presenceDb = -1.0, trebleDb = -3.0, punch = 0.45),
            VoiceStyle("thin", "Thin & Bright", "Lighter, sharper, younger sound",
                pitch = 2.5, bassDb = -6.0, presenceDb = 3.0, trebleDb = 3.0, punch = 0.35),
            VoiceStyle("high", "Higher Pitch", "Same tone, pitch raised by 3 semitones", pitch = 3.0),
            VoiceStyle("low", "Lower Pitch", "Same tone, pitch lowered by 3 semitones", pitch = -3.0),
            VoiceStyle("loud", "Loud & Punchy", "Maximum loudness, radio style",
                presenceDb = 2.0, trebleDb = 1.0, punch = 0.85, volumeDb = 4.0),
            VoiceStyle("soft", "Soft & Quiet", "Gentle, close-mic, low volume",
                speed = 0.97, presenceDb = -1.5, trebleDb = -2.0, punch = 0.15, volumeDb = -8.0, variation = 0.2),
        )

        fun byId(id: String?): VoiceStyle = PRESETS.firstOrNull { it.id == id } ?: NATURAL
    }
}
