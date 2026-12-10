package com.gk.voicetwin.script

/**
 * Small fixes that make the Hindi actor pronounce Devanagari the way people actually speak it.
 *  - Urdu nukta letters क़ ख़ ग़ are spoken like क ख ग by most Hindi speakers (the TTS made ख़ sound like "ह").
 *  - A one-letter word such as "न" loses its vowel in the TTS ("न धुआँ" → "नधुआँ"), so it gets an explicit "ा".
 *  - "…" becomes a comma-like breath instead of a long, odd pause inside the sentence.
 */
object HindiText {
    private val nukta = mapOf(
        "क़" to "क", "ख़" to "ख", "ग़" to "ग",
        "क़" to "क", "ख़" to "ख", "ग़" to "ग",
    )
    private val lonely = Regex("""(?<![\p{L}\p{M}])([कनमतसव])(?![\p{L}\p{M}])""")

    fun normalize(text: String): String {
        var t = text
        for ((a, b) in nukta) t = t.replace(a, b)
        t = lonely.replace(t) { m ->
            when (m.groupValues[1]) { "न" -> "ना"; else -> m.value }
        }
        t = t.replace("…", ", ").replace(Regex("""\.{3,}"""), ", ")
        return t.replace(Regex("""\s+,"""), ",").replace(Regex(""",\s*$"""), "").trim()
    }
}
