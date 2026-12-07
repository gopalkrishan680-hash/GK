package com.gk.drawai.board

import com.gk.drawai.model.Project
import kotlin.random.Random

/**
 * Chooses what text to put on screen, "where it is needed":
 * numbers and amounts ("5 tips", "₹500", "100%"), quoted words, WORDS IN CAPS and very short lines
 * always get on screen; other lines sometimes get their main key word. Works for English, Hindi and Hinglish.
 */
object TextPicker {

    private val STOP = setOf(
        // English
        "the", "and", "for", "that", "this", "with", "from", "have", "has", "had", "are", "was", "were", "will", "would",
        "there", "their", "they", "them", "then", "than", "what", "when", "where", "which", "while", "your", "you",
        "about", "into", "just", "also", "very", "some", "more", "most", "such", "only", "over", "like", "because",
        "been", "being", "does", "did", "can", "could", "should", "each", "every", "other", "after", "before", "these",
        "those", "here", "how", "why", "who", "our", "out", "all", "any", "but", "not", "his", "her", "she", "him",
        // Hinglish
        "hai", "hain", "tha", "thi", "the", "aur", "ka", "ki", "ke", "ko", "se", "mein", "main", "par", "pe", "bhi",
        "yeh", "ye", "woh", "wo", "ek", "kya", "kaise", "kyun", "kyon", "jab", "tab", "hota", "hoti", "hote", "raha",
        "rahi", "rahe", "karta", "karti", "karte", "kiya", "gaya", "gayi", "liye", "apne", "apna", "apni", "unke",
        "uske", "iske", "inke", "humne", "hum", "aap", "tum", "nahi", "sirf", "bahut", "kuch", "sab", "agar", "toh", "to",
        // Hindi
        "है", "हैं", "था", "थी", "थे", "और", "का", "की", "के", "को", "से", "में", "पर", "भी", "यह", "वह", "ये", "वो",
        "एक", "क्या", "कैसे", "जब", "तब", "होता", "होती", "होते", "रहा", "रही", "रहे", "करता", "करती", "करते",
        "किया", "गया", "गई", "लिए", "अपने", "अपना", "अपनी", "हम", "आप", "तुम", "नहीं", "सिर्फ", "बहुत", "कुछ", "सब",
    )

    /** Money and units: "₹500", "100%", "5 lakh" (no extra word after them). */
    private val AMOUNT = Regex(
        "(?:[₹$€£]\\s?\\d[\\d,.]*(?:\\s?(?:k|K|lakh|crore|million|billion|करोड़|लाख)\\b)?)|(?:\\d[\\d,.]*\\s?(?:%|lakh|crore|million|billion|करोड़|लाख))"
    )
    /** Counts: "5 tips", "100 saal". */
    private val NUMBER = Regex(
        "(?:[₹$€£]\\s?)?\\d[\\d,.:]*(?:\\s?(?:%|k\\b|K\\b|lakh|crore|million|billion|करोड़|लाख))?(?:\\s+[\\p{L}\\p{M}]{2,})?"
    )
    private val QUOTED = Regex("[\"“‘']([^\"”’']{2,32})[\"”’']")
    private val CAPS = Regex("\\b[A-Z][A-Z0-9]{2,}(?:\\s+[A-Z][A-Z0-9]{1,})*\\b")
    private val WORD = Regex("[\\p{L}\\p{M}\\p{N}]+")

    class Pick(val text: String, val strong: Boolean)

    private fun clean(t: String) = t.trim().trimEnd('.', '।', ',', '!', '?', ':', ';').trim()

    private fun titleCase(t: String) =
        if (t.any { it in 'a'..'z' }) t.split(" ").joinToString(" ") { w -> w.replaceFirstChar { c -> c.uppercaseChar() } } else t

    fun candidate(text: String, wordCount: Map<String, Int>): Pick? {
        val t = text.trim()
        if (t.isEmpty()) return null
        QUOTED.find(t)?.let { return Pick(clean(it.groupValues[1]), true) }
        AMOUNT.find(t)?.let { return Pick(clean(it.value), true) }
        NUMBER.find(t)?.let { m ->
            val v = clean(m.value)
            // skip lone tiny numbers like "1" unless they carry a unit/word
            if (v.length >= 2 || v.contains(' ')) {
                val words = v.split(' ')
                val last = words.last().lowercase()
                return Pick(if (words.size > 1 && last in STOP) words.dropLast(1).joinToString(" ") else v, true)
            }
        }
        CAPS.find(t)?.let { return Pick(clean(it.value), true) }
        val words = WORD.findAll(t).map { it.value }.toList()
        if (words.size in 1..4 && t.length <= 30) return Pick(titleCase(clean(t)), true)
        // key word: long, not a stop word, rare in the script (= specific to this line)
        val scored = words.withIndex().filter { (_, w) -> w.lowercase() !in STOP && w.length >= 4 }
            .map { (i, w) -> Triple(i, w, w.length * 1f + 6f / (wordCount[w.lowercase()] ?: 1)) }
        val best = scored.maxByOrNull { it.third } ?: return null
        val next = words.getOrNull(best.first + 1)
        val phrase = if (next != null && next.lowercase() !in STOP && next.length >= 3 && best.second.length + next.length <= 20)
            "${best.second} $next" else best.second
        return Pick(titleCase(phrase), false)
    }

    /** Text for every scene (null = no text), deterministic for the project's layout seed. */
    fun plan(p: Project): Array<String?> {
        val counts = WORD.findAll(p.script.ifBlank { p.scenes.joinToString(" ") { it.text } }.lowercase())
            .map { it.value }.groupingBy { it }.eachCount()
        val rnd = Random(p.layoutSeed * 13 + 101)
        val chance = when (p.textAmount) { 0 -> 0f; 2 -> 0.75f; else -> 0.35f }
        var sinceLast = 9
        return Array(p.scenes.size) { i ->
            val s = p.scenes[i]
            val manual = s.onText
            val out: String? = when {
                manual != null -> manual.trim().ifEmpty { null }
                !p.autoText -> null
                else -> {
                    val c = candidate(s.text, counts)
                    val r = rnd.nextFloat()
                    when {
                        c == null -> null
                        c.strong && (p.textAmount > 0 || sinceLast >= 2) -> c.text
                        !c.strong && r < chance && sinceLast >= (if (p.textAmount == 2) 0 else 1) -> c.text
                        i == 0 && p.textAmount > 0 -> c.text // open the video with a title-like word
                        else -> null
                    }
                }
            }
            sinceLast = if (out != null) 0 else sinceLast + 1
            out?.take(40)
        }
    }
}
