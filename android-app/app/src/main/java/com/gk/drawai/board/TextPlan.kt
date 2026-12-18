package com.gk.drawai.board

import com.gk.drawai.model.Project
import com.gk.drawai.model.Scene
import com.gk.drawai.model.TextPlanItem
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * Text plan made by ChatGPT / Gemini / Claude: copy [request], paste it into a chat, paste the answer back
 * ([parse]). The answer says which words of the script get a text on screen and gives each text in English,
 * Hindi and Hinglish, so switching the language needs no AI key and no waiting.
 */
object TextPlan {

    private val WORD = Regex("[\\p{L}\\p{M}\\p{N}]+")

    /** Words of the script, lower case, without punctuation. */
    fun words(t: String): List<String> = WORD.findAll(t.lowercase()).map { it.value }.toList()

    private fun scriptText(p: Project) = p.script.trim().ifBlank { p.scenes.joinToString("\n") { it.text } }

    /** About how many texts to ask for: follows the script length and the "how much text" setting. */
    fun wanted(p: Project): Int {
        val n = words(scriptText(p)).size
        val per = when (p.textAmount) { 0 -> 60f; 2 -> 20f; else -> 35f }
        var k = (n / per).roundToInt().coerceAtLeast(3)
        if (p.scenes.isNotEmpty()) k = k.coerceAtMost(p.scenes.size)
        return k
    }

    fun request(p: Project): String {
        val k = wanted(p)
        return """You are an editor of on-screen text for Indian YouTube explainer videos (whiteboard / doodle style). The narrator reads the script below; while they speak, short texts pop up on screen next to the drawings.

Pick about $k moments in the script that deserve a text on screen: numbers, amounts, dates, names of people and places, key facts, the main idea of a part, a strong question or a surprising word. Spread them through the whole script (start, middle and end). At most one text per sentence.

Return ONLY a JSON object (no explanation, no markdown fences) in exactly this shape:
{"texts": [
  {"say": "exact words copied from the script", "en": "English text", "hi": "हिंदी टेक्स्ट", "hinglish": "Hinglish Text"},
  ...
]}

RULES
- "say": 2 to 6 words copied EXACTLY, letter for letter, from the script (same script and spelling, Devanagari stays Devanagari, Roman stays Roman) — the words being spoken when the text appears. Keep the order of the script.
- "en", "hi", "hinglish": the SAME on-screen text in three languages, 2 to 6 words, at most 36 characters. It is a short headline, not a full sentence — but it must be COMPLETE and read naturally on its own, with all the joining words (ka / ki / ke / se / mein, of / in / for). Never a fragment, never a list of pieces split by commas, never a word cut off.
  Bad: "Rahul, 17" · "Delhi Ki" · "Pollution, Increase" · "Price 500"
  Good: en "17-Year-Old Rahul", hi "17 साल का राहुल", hinglish "17 Saal Ka Rahul" · en "Delhi's Toxic Air", hi "दिल्ली की ज़हरीली हवा", hinglish "Delhi Ki Zehreeli Hawa"
- The three versions must say the same thing; each must be correct and natural in its own language (grammar, gender).
- "en" = English. "hi" = Hindi in Devanagari (common English words like AI, GDP, Internet may stay in English letters). "hinglish" = Hindi written in Roman/English letters as Indians type it, with simple common spellings (e.g. "Sabse Bada Sawaal").
- Use Title Case for "en" and "hinglish". Keep numbers as digits (₹500, 1947, 40%). No quotes, no full stop, no emojis, no hashtags.

SCRIPT
${scriptText(p)}"""
    }

    /** The texts in a chat answer (a JSON object with "texts", or just the array; fences and words around it are fine). */
    fun parse(raw: String): List<TextPlanItem> {
        val text = raw.replace(Regex("```[a-zA-Z]*"), "")
        val o = text.indexOf('{')
        val a = text.indexOf('[')
        val arr: JSONArray = try {
            if (a >= 0 && (o < 0 || a < o)) JSONArray(text.substring(a, text.lastIndexOf(']') + 1))
            else {
                val obj = JSONObject(text.substring(o, text.lastIndexOf('}') + 1))
                obj.optJSONArray("texts") ?: obj.optJSONArray("items") ?: obj.keys().asSequence().mapNotNull { obj.optJSONArray(it) }.firstOrNull()
                ?: throw IllegalArgumentException()
            }
        } catch (e: Exception) {
            throw IllegalArgumentException("No text plan found in the reply — copy the whole answer from the chat")
        }
        fun JSONObject.pick(vararg keys: String) = keys.firstNotNullOfOrNull { k -> optString(k, "").trim().takeIf { it.isNotEmpty() } } ?: ""
        val out = (0 until arr.length()).mapNotNull { i ->
            val j = arr.optJSONObject(i) ?: return@mapNotNull null
            val item = TextPlanItem(
                say = j.pick("say", "line", "words", "spoken", "anchor"),
                en = clean(j.pick("en", "english", "English")),
                hi = clean(j.pick("hi", "hindi", "Hindi")),
                hinglish = clean(j.pick("hinglish", "hing", "Hinglish")),
            )
            item.takeIf { it.say.isNotBlank() && (it.en.isNotBlank() || it.hi.isNotBlank() || it.hinglish.isNotBlank()) }
        }
        require(out.isNotEmpty()) { "The reply has no texts in it" }
        return out
    }

    private fun clean(t: String) = t.trim().trim('"', '“', '”', '\'').trimEnd('.', '।').trim().let { TextPicker.shorten(it) }

    // ------------------------------------------------------------------ which scene each text belongs to

    @Volatile private var cache: Triple<List<Scene>, List<TextPlanItem>, IntArray>? = null

    /** For every scene the index of its text in [Project.textPlan], or -1. Each text goes to one scene. */
    fun match(p: Project): IntArray {
        cache?.let { (s, t, r) -> if (s === p.scenes && t === p.textPlan) return r }
        val r = compute(p.scenes, p.textPlan)
        cache = Triple(p.scenes, p.textPlan, r)
        return r
    }

    private fun compute(scenes: List<Scene>, plan: List<TextPlanItem>): IntArray {
        val out = IntArray(scenes.size) { -1 }
        if (plan.isEmpty() || scenes.isEmpty()) return out
        val sw = scenes.map { words(it.text) }
        val joined = sw.map { " " + it.joinToString(" ") + " " }
        var from = 0
        plan.forEachIndexed { k, item ->
            val say = words(item.say)
            if (say.isEmpty()) return@forEachIndexed
            val key = " " + say.joinToString(" ") + " "
            fun score(i: Int): Float {
                if (joined[i].contains(key)) return 2f
                val set = sw[i].toHashSet()
                val hit = say.count { it in set }
                return if (hit >= minOf(2, say.size)) hit.toFloat() / say.size else 0f
            }
            // first a free scene after the last match, then any free scene; exact words win over a partial match
            val order = (from until scenes.size) + (0 until from)
            var best = -1
            var bestScore = 0.49f
            for (i in order) {
                if (out[i] >= 0) continue
                val s = score(i)
                if (s > bestScore) { best = i; bestScore = s }
                if (s >= 2f) break
            }
            if (best >= 0) { out[best] = k; from = best + 1 }
        }
        return out
    }

    /** How many texts of the plan found their place in the scenes. */
    fun placed(p: Project): Int = match(p).count { it >= 0 }
}
