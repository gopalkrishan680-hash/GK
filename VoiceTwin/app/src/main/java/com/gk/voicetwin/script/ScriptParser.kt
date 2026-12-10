package com.gk.voicetwin.script

/** One spoken sentence with its emotion and the silence that follows it. */
data class Segment(
    val text: String,
    val emotion: Emotion,
    val pauseAfter: Double,
    val paragraphEnd: Boolean = false,
)

/**
 * Script format (all optional):
 *   [excited] Wow, this is amazing!      ← emotion for the text after the tag (carries on until the next tag)
 *   [pause 1.5]                           ← extra silence in seconds ([pause] = 0.8 s)
 *   blank line                            ← paragraph break (longer pause)
 */
object ScriptParser {
    private val tagRe = Regex("""\[([^\]]+)]""")
    private val sentenceRe = Regex("""[^.!?।…]+(?:[.!?।…]+["'”’)]*|$)""")

    fun parse(script: String, intensity: Double = 1.0): List<Segment> {
        val out = ArrayList<Segment>()
        var emo = Emotion.NEUTRAL
        val lines = script.replace("\r", "").split("\n")
        for (line in lines) {
            if (line.isBlank()) {
                if (out.isNotEmpty() && !out.last().paragraphEnd)
                    out[out.size - 1] = out.last().let { it.copy(paragraphEnd = true, pauseAfter = it.pauseAfter + 0.45) }
                continue
            }
            var pos = 0
            for (m in tagRe.findAll(line)) {
                addText(line.substring(pos, m.range.first), emo, intensity, out)
                val t = m.groupValues[1].trim()
                val lower = t.lowercase()
                if (lower.startsWith("pause")) {
                    val sec = lower.removePrefix("pause").trim().removeSuffix("s").trim().toDoubleOrNull() ?: 0.8
                    if (out.isNotEmpty()) out[out.size - 1] = out.last().let { it.copy(pauseAfter = it.pauseAfter + sec.coerceIn(0.0, 10.0)) }
                } else {
                    Emotion.fromTag(t)?.let { emo = it }
                }
                pos = m.range.last + 1
            }
            addText(line.substring(pos), emo, intensity, out)
        }
        return out
    }

    private fun addText(text: String, emo: Emotion, intensity: Double, out: MutableList<Segment>) {
        for (m in sentenceRe.findAll(text)) {
            val s = m.value.trim()
            if (s.none { it.isLetterOrDigit() }) continue
            // Very long sentences are split at commas so the TTS keeps a natural rhythm.
            val parts = if (s.length > 220) s.split(Regex("(?<=[,;:])\\s+")) else listOf(s)
            parts.forEachIndexed { i, p ->
                val pause = if (i == parts.lastIndex) emo.pauseAfter * (0.6 + 0.4 * intensity.coerceIn(0.0, 1.0)) else 0.15
                out.add(Segment(p.trim(), emo, pause))
            }
        }
    }

    /** Writes segments back as a tagged script (one sentence per line). */
    fun serialize(segments: List<Segment>): String = buildString {
        var last: Emotion? = null
        segments.forEach { s ->
            if (s.emotion != last) append("[${s.emotion.tag}] ")
            append(s.text)
            val extra = s.pauseAfter - s.emotion.pauseAfter - (if (s.paragraphEnd) 0.45 else 0.0)
            if (extra > 0.3) append(" [pause %.1f]".format(java.util.Locale.US, extra))
            append(if (s.paragraphEnd) "\n\n" else "\n")
            last = s.emotion
        }
    }.trimEnd() + "\n"

    /** Removes emotion tags but keeps [pause] tags. */
    fun stripTagsKeepPauses(script: String): String =
        script.replace(Regex("""\[(?!\s*pause)[^\]]+]"""), "").lines().joinToString("\n") { it.trim() }

    fun stripTags(script: String): String = script.replace(tagRe, "").replace(Regex("[ \t]+"), " ")
        .lines().joinToString("\n") { it.trim() }
}
