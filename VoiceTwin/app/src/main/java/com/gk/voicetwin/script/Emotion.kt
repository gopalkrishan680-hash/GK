package com.gk.voicetwin.script

/**
 * How an emotion is performed. Speed is applied while speaking (TTS); pitch and melody are shaped on the acted
 * voice before conversion (so the AI re-synthesises it cleanly); tone and energy are applied to your converted voice. [intensity] (0..1.5) scales every change.
 */
enum class Emotion(
    val label: String,
    val emoji: String,
    val speed: Double,
    val pitch: Double,
    val bassDb: Double,
    val presenceDb: Double,
    val trebleDb: Double,
    val volumeDb: Double,
    val punch: Double,
    val pauseAfter: Double,
    /** Intonation width: >1 = more melodic (pitch moves more), <1 = flatter. */
    val melody: Double = 1.0,
    val whisper: Boolean = false,
) {
    NEUTRAL("Neutral", "😐", 1.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.3, 0.35, 1.0),
    HAPPY("Happy", "😊", 1.05, 1.0, 0.0, 2.0, 1.5, 1.0, 0.5, 0.3, 1.25),
    EXCITED("Excited", "🤩", 1.1, 2.0, -0.5, 3.0, 2.0, 2.5, 0.7, 0.25, 1.4),
    SURPRISED("Surprised", "😲", 1.03, 2.5, 0.0, 2.0, 1.0, 2.0, 0.5, 0.45, 1.4),
    CURIOUS("Curious", "🤔", 0.98, 1.0, 0.0, 1.0, 0.5, 0.0, 0.35, 0.45, 1.2),
    CALM("Calm", "😌", 0.93, -0.5, 0.5, -1.0, -1.0, -2.0, 0.2, 0.5, 0.85),
    SAD("Sad", "😢", 0.9, -1.5, 0.5, -2.0, -2.0, -3.0, 0.15, 0.6, 0.75),
    ANGRY("Angry", "😠", 1.07, 0.5, 0.5, 4.0, 2.0, 3.5, 0.9, 0.25, 1.3),
    SERIOUS("Serious", "🧐", 0.96, -0.5, 0.5, 1.5, 0.5, 0.0, 0.5, 0.45, 0.95),
    SUSPENSE("Suspense", "🕵️", 0.93, -0.5, 0.5, 1.5, 0.5, -2.0, 0.35, 0.6, 1.15),
    WHISPER("Whisper", "🤫", 0.95, 0.0, -2.0, 1.0, 0.0, -6.0, 0.2, 0.5, 0.9, whisper = true);

    val tag: String get() = name.lowercase()

    /** Tempo only follows intensity up to 1, so strong emotion never makes speech drag. */
    fun speedAt(intensity: Double) = 1.0 + (speed - 1.0) * intensity.coerceIn(0.0, 1.0)

    fun melodyAt(intensity: Double) = 1.0 + (melody - 1.0) * intensity

    companion object {
        fun fromTag(t: String): Emotion? = entries.firstOrNull { it.tag == t.trim().lowercase() }
            ?: when (t.trim().lowercase()) {
                "joy", "cheerful" -> HAPPY
                "energetic", "hype", "excitement" -> EXCITED
                "question" -> CURIOUS
                "relaxed", "soft" -> CALM
                "mystery", "dramatic" -> SUSPENSE
                "normal" -> NEUTRAL
                else -> null
            }
    }
}
