package com.gk.drawai.board

import com.gk.drawai.model.Project
import com.gk.drawai.model.TextLang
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

    /** Shortens [t] to at most [max] letters at a word boundary (never cuts a word in half). */
    fun shorten(t: String, max: Int = MAX): String {
        val s = t.trim()
        if (s.length <= max) return s
        val cut = s.substring(0, max + 1).lastIndexOf(' ')
        return (if (cut >= max / 2) s.substring(0, cut) else s.substring(0, max)).trimEnd(',', '-', ':', ' ')
    }

    /** Longest on-screen text (letters). */
    const val MAX = 48

    /** Small words that join a phrase: "17 saal KA Rahul", "price OF oil", "दिल्ली की हवा". */
    private val JOIN = setOf(
        "ka", "ki", "ke", "se", "mein", "me", "ko", "aur", "of", "in", "and", "to", "for", "the", "a",
        "का", "की", "के", "से", "में", "को", "और",
    )

    /** Joining words a phrase is extended over: "17 saal KA Rahul", "price OF oil", "दिल्ली की हवा". */
    private val LINK = setOf("ka", "ki", "ke", "of", "का", "की", "के")

    /**
     * Makes a picked phrase whole: when the next words of the line are a joining word and a word
     * ("17 Saal" + "ka Rahul"), they are added, so the text never reads like a cut-off fragment.
     */
    private fun complete(phrase: String, line: String): String {
        val lw = WORD.findAll(line).map { it.value }.toList()
        val pw = WORD.findAll(phrase).map { it.value }.toList()
        if (pw.isEmpty() || lw.isEmpty()) return phrase
        val at = (0..lw.size - pw.size).firstOrNull { i -> pw.indices.all { k -> lw[i + k].equals(pw[k], true) } } ?: return phrase
        var end = at + pw.size
        var out = phrase
        while (end + 1 < lw.size && lw[end].lowercase() in LINK && lw[end + 1].lowercase() !in STOP && lw[end + 1].lowercase() !in JOIN) {
            val more = "$out ${lw[end]} ${lw[end + 1]}"
            if (more.length > 28 || WORD.findAll(more).count() > 5) break
            out = more
            end += 2
        }
        // a phrase must not end on a joining word ("Delhi Ki")
        val words = out.split(' ')
        return if (words.size > 1 && words.last().lowercase() in JOIN) words.dropLast(1).joinToString(" ") else out
    }

    private fun clean(t: String) = t.trim().trimEnd('.', '।', ',', '!', '?', ':', ';').trim()

    private fun titleCase(t: String) =
        if (t.any { it in 'a'..'z' }) t.split(" ").joinToString(" ") { w -> w.replaceFirstChar { c -> c.uppercaseChar() } } else t

    fun candidate(text: String, wordCount: Map<String, Int>): Pick? {
        val t = text.trim()
        if (t.isEmpty()) return null
        QUOTED.find(t)?.let { return Pick(clean(it.groupValues[1]), true) }
        AMOUNT.find(t)?.let { return Pick(complete(clean(it.value), t), true) }
        NUMBER.find(t)?.let { m ->
            val v = clean(m.value)
            // skip lone tiny numbers like "1" unless they carry a unit/word
            if (v.length >= 2 || v.contains(' ')) {
                val words = v.split(' ')
                val last = words.last().lowercase()
                return Pick(titleCase(complete(if (words.size > 1 && last in STOP) words.dropLast(1).joinToString(" ") else v, t)), true)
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
        return Pick(titleCase(complete(phrase, t)), false)
    }

    /** Text for every scene (null = no text), deterministic for the project's layout seed. */
    fun plan(p: Project): Array<String?> {
        val counts = WORD.findAll(p.script.ifBlank { p.scenes.joinToString(" ") { it.text } }.lowercase())
            .map { it.value }.groupingBy { it }.eachCount()
        val rnd = Random(p.layoutSeed * 13 + 101)
        val chance = when (p.textAmount) { 0 -> 0f; 2 -> 0.75f; else -> 0.35f }
        var sinceLast = 9
        val planned = if (p.textPlan.isNotEmpty()) TextPlan.match(p) else null
        return Array(p.scenes.size) { i ->
            val s = p.scenes[i]
            val manual = s.onText
            val out: String? = when {
                manual != null -> manual.trim().ifEmpty { null }
                !p.autoText -> null
                // with a text plan only its texts are shown; the source is the spoken words (for the timing)
                planned != null -> planned[i].takeIf { it >= 0 }?.let { p.textPlan[it].say.trim().ifEmpty { null } }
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
            if (planned != null && manual == null && out != null) out else out?.let { shorten(it) }
        }
    }

    /** The text-plan entry shown on [scene], or null (no plan, typed text, or no text there). */
    fun planItem(p: Project, scene: Int): com.gk.drawai.model.TextPlanItem? {
        if (p.textPlan.isEmpty() || !p.autoText || p.scenes.getOrNull(scene)?.onText != null) return null
        return TextPlan.match(p).getOrNull(scene)?.takeIf { it >= 0 }?.let { p.textPlan.getOrNull(it) }
    }

    /** The language texts are shown in: the chosen one, or the script's own for "Same as script". */
    fun shownLang(p: Project): TextLang = if (p.textLang == TextLang.SAME) scriptLang(p) else p.textLang

    /** Scenes whose on-screen text is a key point (number, amount, quote, CAPS, short line, or typed by you). */
    fun strong(p: Project): BooleanArray {
        val counts = WORD.findAll(p.script.ifBlank { p.scenes.joinToString(" ") { it.text } }.lowercase())
            .map { it.value }.groupingBy { it }.eachCount()
        val texts = plan(p)
        return BooleanArray(p.scenes.size) { i ->
            val t = texts[i] ?: return@BooleanArray false
            if (p.scenes[i].onText != null || planItem(p, i) != null) true
            else candidate(p.scenes[i].text, counts)?.let { it.strong && shorten(it.text) == t } ?: false
        }
    }

    // ---------------- language ----------------

    private val HINGLISH_HINTS = setOf(
        "hai", "hain", "tha", "thi", "aur", "ka", "ki", "ke", "ko", "se", "mein", "nahi", "kya", "bhi", "yeh", "ye",
        "woh", "raha", "rahi", "rahe", "hota", "hoti", "karta", "karte", "apne", "humein", "aap", "kaise", "kyun", "liye",
    )

    private fun devanagari(t: String) = t.count { it in '\u0900'..'\u097F' }
    private fun latin(t: String) = t.count { it in 'a'..'z' || it in 'A'..'Z' }

    /** Language a text is written in (ENGLISH, HINDI or HINGLISH). */
    fun detect(text: String): TextLang {
        val d = devanagari(text)
        val l = latin(text)
        if (d > l) return TextLang.HINDI
        val words = WORD.findAll(text.lowercase()).map { it.value }.toList()
        if (words.isEmpty()) return TextLang.ENGLISH
        val hits = words.count { it in HINGLISH_HINTS }
        return if (hits >= 2 && hits * 12 >= words.size) TextLang.HINGLISH else TextLang.ENGLISH
    }

    /** Language of the whole script. */
    fun scriptLang(p: Project): TextLang = detect(p.script.ifBlank { p.scenes.joinToString(" ") { it.text } }.take(6000))

    fun key(lang: TextLang, source: String) = "${lang.name}|$source"

    /** True when [source] must be translated to be shown in [Project.textLang]. */
    fun needsTranslation(p: Project, source: String): Boolean {
        val target = p.textLang
        if (target == TextLang.SAME) return false
        val d = devanagari(source)
        val l = latin(source)
        if (d == 0 && l == 0) return false                       // "₹500", "100%", "2024"
        if (d == 0 && l <= 5 && Regex("^[^a-z]*$").matches(source)) return false  // acronyms: "AQI", "PM 2.5"
        return when (target) {
            TextLang.HINDI -> l > 0                                // any Roman letters: write in Devanagari
            else -> d > 0 || scriptLang(p) != target               // Hindi words, or the other Roman language
        }
    }

    /** What is shown for the text of [scene] whose spoken words are [source]. Typed texts are shown as typed. */
    fun display(p: Project, scene: Int, source: String): String {
        if (p.scenes.getOrNull(scene)?.onText != null) return source
        planItem(p, scene)?.let { return it.text(shownLang(p)).ifBlank { source }.let { shorten(it) } }
        if (!needsTranslation(p, source)) return source
        return p.textTr[key(p.textLang, source)]?.takeIf { it.isNotBlank() }?.let { shorten(it) } ?: source
    }

    /** Auto texts that still have no translation: scene index → source words. */
    fun untranslated(p: Project, all: Boolean = false): List<Pair<Int, String>> {
        val src = plan(p)
        return src.withIndex().mapNotNull { (i, t) ->
            if (t == null || p.scenes[i].onText != null || planItem(p, i) != null || !needsTranslation(p, t)) null
            else if (!all && p.textTr.containsKey(key(p.textLang, t))) null
            else i to t
        }
    }
}
