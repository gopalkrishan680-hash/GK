package com.gk.voicetwin.script

import java.util.Locale

/** A spoken sentence placed on the final timeline (seconds). */
data class TimedLine(val text: String, val start: Double, val end: Double)

/** Builds YouTube-ready .srt subtitles from the exact sentence timings of the generated voiceover. */
object Subtitles {
    fun srt(lines: List<TimedLine>, maxChars: Int = 42): String {
        val cues = ArrayList<TimedLine>()
        for (l in lines) {
            val words = l.text.split(Regex("\\s+")).filter { it.isNotBlank() }
            // group words into cues of at most 2 lines x maxChars
            val groups = ArrayList<String>()
            var cur = StringBuilder()
            for (w in words) {
                if (cur.isNotEmpty() && cur.length + 1 + w.length > maxChars * 2) { groups.add(cur.toString()); cur = StringBuilder() }
                if (cur.isNotEmpty()) cur.append(' ')
                cur.append(w)
            }
            if (cur.isNotEmpty()) groups.add(cur.toString())
            val total = groups.sumOf { it.length }.coerceAtLeast(1)
            var t = l.start
            for (g in groups) {
                val d = (l.end - l.start) * g.length / total
                cues.add(TimedLine(wrap(g, maxChars), t, t + d)); t += d
            }
        }
        return buildString {
            cues.forEachIndexed { i, c ->
                append(i + 1).append('\n')
                append(ts(c.start)).append(" --> ").append(ts(c.end)).append('\n')
                append(c.text).append("\n\n")
            }
        }
    }

    private fun wrap(s: String, max: Int): String {
        if (s.length <= max) return s
        val mid = s.length / 2
        var cut = s.lastIndexOf(' ', mid).takeIf { it > 0 } ?: s.indexOf(' ', mid)
        if (cut <= 0) cut = mid
        return s.substring(0, cut).trim() + "\n" + s.substring(cut).trim()
    }

    private fun ts(sec: Double): String {
        val ms = (sec * 1000).toLong().coerceAtLeast(0)
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", ms / 3600000, ms / 60000 % 60, ms / 1000 % 60, ms % 1000)
    }
}
