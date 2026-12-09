package com.gk.voicetwin.script

/**
 * How an emotion is performed. Speed is applied while speaking (TTS); the rest is applied to your
 * converted voice. [intensity] (0..1.5) scales every change.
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
    val whisper: Boolean = false,
) {
    NEUTRAL("Neutral", "😐", 1.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.3, 0.35),
    HAPPY("Happy", "😊", 1.05, 0.8, 0.0, 2.0, 1.5, 1.0, 0.5, 0.3),
    EXCITED("Excited", "🤩", 1.12, 1.5, -0.5, 3.5, 2.5, 3.0, 0.75, 0.25),
    SURPRISED("Surprised", "😲", 1.04, 2.0, 0.0, 2.0, 1.0, 2.0, 0.5, 0.45),
    CURIOUS("Curious", "🤔", 0.98, 1.0, 0.0, 1.0, 0.5, 0.0, 0.35, 0.45),
    CALM("Calm", "😌", 0.9, -0.5, 1.5, -1.5, -2.0, -2.0, 0.2, 0.55),
    SAD("Sad", "😢", 0.85, -1.5, 1.0, -2.5, -3.5, -4.0, 0.15, 0.7),
    ANGRY("Angry", "😠", 1.08, 0.5, 1.0, 4.0, 2.0, 4.0, 0.9, 0.25),
    SERIOUS("Serious", "🧐", 0.95, -1.0, 2.0, 1.0, 0.0, 0.0, 0.5, 0.5),
    SUSPENSE("Suspense", "🕵️", 0.85, -1.0, 2.0, 0.0, -2.0, -3.0, 0.3, 0.9),
    WHISPER("Whisper", "🤫", 0.92, 0.0, -2.0, 1.0, 0.0, -6.0, 0.2, 0.5, whisper = true);

    val tag: String get() = name.lowercase()

    fun speedAt(intensity: Double) = 1.0 + (speed - 1.0) * intensity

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
