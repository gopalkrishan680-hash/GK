package com.gk.drawai.timing

import com.gk.drawai.model.Cue
import com.gk.drawai.model.Scene
import kotlin.math.max
import kotlin.math.min

/**
 * Finds WHEN a part of a line is spoken.
 * Speech time inside a line is spread over its letters (like the offline sync does for sentences),
 * but only over the moments where the voice is actually heard: pauses inside the line
 * (commas, breaths) are skipped using the voiceover's loudness envelope.
 */
class WordTimer(private val env: Envelope?) {

    private fun weight(c: Char): Float = when {
        c.isLetterOrDigit() -> 1f
        Character.getType(c) == Character.NON_SPACING_MARK.toInt() ||
            Character.getType(c) == Character.COMBINING_SPACING_MARK.toInt() -> 0.6f
        c.isWhitespace() -> 0.25f
        else -> 0f
    }

    private fun letterShare(text: String, index: Int): Float {
        var before = 0f
        var total = 0f
        text.forEachIndexed { i, c -> val w = weight(c); total += w; if (i < index) before += w }
        return if (total <= 0f) 0f else before / total
    }

    /** Voiced frames between [a, b) ms as a cumulative array (null if no envelope). */
    private fun voiced(a: Long, b: Long): IntArray? {
        val e = env ?: return null
        val f0 = (a / e.frameMs).toInt().coerceIn(0, e.db.size)
        val f1 = (b / e.frameMs).toInt().coerceIn(f0, e.db.size)
        if (f1 - f0 < 10) return null
        val win = e.db.copyOfRange(f0, f1).sortedArray()
        val floor = win[(win.size * 0.1f).toInt()]
        val loud = win[(win.size * 0.9f).toInt()]
        if (loud - floor < 6f) return null
        val thr = floor + 0.35f * (loud - floor)
        val cum = IntArray(f1 - f0 + 1)
        for (i in f0 until f1) cum[i - f0 + 1] = cum[i - f0] + if (e.db[i] > thr) 1 else 0
        return cum
    }

    /** Time (ms) when the letter at [index] of [text], spoken between [startMs] and [endMs], is said. */
    fun timeAt(startMs: Long, endMs: Long, text: String, index: Int): Long {
        val share = letterShare(text, index)
        val cum = voiced(startMs, endMs) ?: return startMs + (share * (endMs - startMs)).toLong()
        val total = cum.last()
        if (total == 0) return startMs + (share * (endMs - startMs)).toLong()
        val target = share * total
        var k = 0
        while (k < cum.lastIndex && cum[k + 1] <= target) k++
        return startMs + k.toLong() * env!!.frameMs
    }

    /** Share of the line's letters already spoken at [t] (0..1) — the inverse of [timeAt]. */
    fun spokenShare(startMs: Long, endMs: Long, t: Long): Float {
        if (endMs <= startMs) return 1f
        val linear = ((t - startMs).toFloat() / (endMs - startMs)).coerceIn(0f, 1f)
        val cum = voiced(startMs, endMs) ?: return linear
        val total = cum.last()
        if (total == 0) return linear
        val k = ((t - startMs) / env!!.frameMs).toInt().coerceIn(0, cum.lastIndex)
        return cum[k] / total.toFloat()
    }

    /**
     * When the on-screen [phrase] of [scene] is spoken: looks for it in the sentence(s) spoken during
     * the scene; falls back to just after the scene starts when the words are not in the line
     * (for example a text the user typed).
     */
    fun phraseStart(scene: Scene, cues: List<Cue>, phrase: String): Long {
        val fallback = scene.startMs + min(300L, scene.durationMs / 6)
        val words = phrase.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return fallback
        val lines = cues.filter { it.endMs > scene.startMs + 50 && it.startMs < scene.endMs - 50 }
            .ifEmpty { listOf(Cue(scene.startMs, scene.endMs, scene.text)) }
        // try the whole phrase first, then its first and longest words
        val keys = listOf(phrase.lowercase()) + listOf(words.first(), words.maxBy { it.length }).filter { it.length >= 2 }
        for (key in keys) {
            for (c in lines) {
                val low = c.text.lowercase()
                var from = 0
                while (true) {
                    val i = low.indexOf(key, from)
                    if (i < 0) break
                    val t = timeAt(c.startMs, c.endMs, c.text, i)
                    if (t >= scene.startMs - 300 && t < scene.endMs) return max(scene.startMs, t - 120)
                    from = i + 1
                }
            }
        }
        return fallback
    }
}
