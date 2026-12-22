package com.gk.sketchreel.core

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

object ScriptSplitter {
    /** Used only until the real voiceover length is known. */
    const val DEFAULT_CHARS_PER_SEC = 11.0

    /** Spoken weight of a text: letters and digits only (vowel signs are not letters). */
    fun weight(text: String): Int = text.count { it.isLetterOrDigit() }

    fun estimateSeconds(text: String) = weight(text) / DEFAULT_CHARS_PER_SEC

    fun sentences(script: String): List<String> =
        Regex("""[^।॥.!?…\n]+(?:[।॥!?…]+|\.(?!\d)|\.(?=\d)[^।॥!?…\n]*?(?:[।॥!?…]+|\.(?!\d))|(?=\n)|$)["”’')]*""")
            .findAll(script.replace("\r", ""))
            .map { it.value.trim() }
            .filter { weight(it) > 0 }
            .toList()

    /** Splits the script into scenes of about [targetSec] seconds each, never losing any words. */
    fun split(script: String, totalSec: Double?, targetSec: Double = 8.5): List<String> {
        val whole = sentences(script)
        if (whole.isEmpty()) return emptyList()
        val totalWeight = whole.sumOf { weight(it) }
        val total = totalSec ?: (totalWeight / DEFAULT_CHARS_PER_SEC)
        val count = max(1, (total / targetSec).roundToInt())
        val target = totalWeight.toDouble() / count
        val parts = whole.flatMap { breakLong(it, target * 1.5) }

        val out = mutableListOf<String>()
        val current = mutableListOf<String>()
        var w = 0
        for (p in parts) {
            val pw = weight(p)
            if (current.isNotEmpty() && abs(w + pw - target) > abs(w - target)) {
                out += current.joinToString(" "); current.clear(); w = 0
            }
            current += p; w += pw
        }
        if (current.isNotEmpty()) {
            val tail = current.joinToString(" ")
            if (out.isNotEmpty() && w < target * 0.35) out[out.lastIndex] += " $tail" else out += tail
        }
        return out
    }

    private fun breakLong(sentence: String, maxWeight: Double): List<String> {
        val w = weight(sentence)
        if (w <= maxWeight) return listOf(sentence)
        val pieces = ceil(w / maxWeight).toInt()
        val words = sentence.split(Regex("""\s+"""))
        val goal = w.toDouble() / pieces
        val out = mutableListOf<String>()
        var cur = mutableListOf<String>()
        var acc = 0
        for ((i, word) in words.withIndex()) {
            cur += word; acc += weight(word)
            val comma = word.endsWith(",") || word.endsWith("—") || word.endsWith(";")
            if (i < words.lastIndex && out.size < pieces - 1 && (acc >= goal || (comma && acc >= goal * 0.7))) {
                out += cur.joinToString(" "); cur = mutableListOf(); acc = 0
            }
        }
        if (cur.isNotEmpty()) out += cur.joinToString(" ")
        return out
    }
}
