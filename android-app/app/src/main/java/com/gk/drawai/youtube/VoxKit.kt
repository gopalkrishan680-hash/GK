package com.gk.drawai.youtube

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.gk.drawai.model.Aspect
import com.gk.drawai.model.Project
import com.gk.drawai.model.ThumbIdea
import com.gk.drawai.model.YtKit
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * YouTube kit, the same as in Vox Studio: 3 thumbnail prompts, 5 titles, a description with chapters, tags and
 * hashtags from the script — made by ChatGPT / Gemini / Claude (copy the request, paste the JSON answer), by the
 * app's AI key, or offline. Plus the simple thumbnail maker (big text + picture, person cut out, red circle / arrow).
 */
object VoxKit {

    // ------------------------------------------------------------------ language, look, script

    private val DEVA = Regex("[\\u0900-\\u097F]")
    fun hasDeva(s: String) = DEVA.containsMatchIn(s)

    fun langName(p: Project): String = when (p.yt.language) {
        "English" -> "English"
        "Hindi" -> "Hindi in Devanagari script (keep English words that read naturally in English, in English)"
        "Hinglish" -> "Hinglish (Hindi written in Roman letters, like the script)"
        else -> {
            val s = p.script
            when {
                hasDeva(s) -> "Hindi in Devanagari script (keep English words in English)"
                Regex("\\b(hai|nahi|kya|aur|mein|tha|kar|hota|liye|ki|ka)\\b", RegexOption.IGNORE_CASE).containsMatchIn(s) ->
                    "Hinglish (Hindi written in Roman letters, like the script)"
                else -> "English"
            }
        }
    }

    /** The thumbnail look — Vox Studio's documentary style. */
    @Suppress("UNUSED_PARAMETER")
    fun style(p: Project): String =
        "a documentary paper collage look: black-and-white archival photo prints, yellow highlighter accents, a hand-drawn red circle"

    private fun vertical(p: Project) = p.aspect == Aspect.PORTRAIT
    fun shape(p: Project) = if (vertical(p)) "vertical 9:16 YouTube Shorts cover (1080×1920)" else "16:9 YouTube thumbnail (1280×720)"

    fun time(ms: Long): String {
        val t = max(0L, ms / 1000)
        val h = t / 3600; val m = t % 3600 / 60; val s = t % 60
        return (if (h > 0) "$h:" + m.toString().padStart(2, '0') else "$m") + ":" + s.toString().padStart(2, '0')
    }

    private fun plain(s: String) = s.replace(Regex("[*_#`>\\[\\]]"), "").replace(Regex("\\s+"), " ").trim()

    /** The narration in lines of about 15 seconds, with start times. */
    fun scriptLines(p: Project): String {
        if (p.scenes.isEmpty()) return p.script.trim()
        val out = ArrayList<Pair<Long, StringBuilder>>()
        for (s in p.scenes) {
            val cur = out.lastOrNull()
            if (cur == null || s.startMs - cur.first >= 15_000) out += s.startMs to StringBuilder(plain(s.text))
            else cur.second.append(' ').append(plain(s.text))
        }
        return out.joinToString("\n") { "[${time(it.first)}] ${it.second}" }
    }

    private fun duration(p: Project) = p.scenes.lastOrNull()?.endMs ?: 0L

    private fun workingTitle(p: Project) = p.name.takeIf { it.isNotBlank() && !it.startsWith("New Video") && !Regex("^Video \\d+$").matches(it) }

    // ------------------------------------------------------------------ the request for ChatGPT / Gemini / Claude

    fun request(p: Project, channel: String = ""): String {
        val ch = channel.trim()
        val lang = langName(p)
        val title = workingTitle(p)
        return """You are a YouTube growth expert for a documentary explainer channel${if (ch.isNotEmpty()) " called \"$ch\"" else ""}. Read the video script below (with start times) and write the YouTube package for it.

Return ONLY a JSON object (no explanation, no markdown fences) in exactly this shape:
{"titles": ["...", "...", "...", "...", "..."],
 "thumbnails": [
   {"idea": "one line: what the thumbnail shows and why people will click", "text": "2–4 WORDS", "prompt": "..."},
   {"idea": "...", "text": "...", "prompt": "..."},
   {"idea": "...", "text": "...", "prompt": "..."}
 ],
 "description": "... (in English)",
 "tags": ["...", "..."],
 "hashtags": ["#...", "#..."]}

RULES
- titles: 5 options, at most 70 characters each, curiosity + clarity, honest (no false claims), main keyword near the start, in $lang.
- thumbnails: 3 clearly DIFFERENT concepts — (1) one dramatic focal subject close-up with strong emotion or tension, (2) a contrast / before-after / split composition, (3) a mystery: one key object or place with a red arrow or red circle. "text" = the big thumbnail words (2–4 words, UPPERCASE, in ${if (lang == "English") "English" else "English or short Hinglish"}; never repeat the title). "prompt" = an English prompt for an AI image generator: ${shape(p)}, one clear focal point, high contrast, dramatic light, bold and readable at small size, ${style(p)}, the words "<text>" written in huge bold clean letters with a thick outline in the free side of the picture, no other text, no logos, no watermark.
- description: 1200–2500 characters, ALWAYS in English (even when the script and titles are Hindi / Hinglish; names of people and places stay as they are): first two lines = a strong hook with the main keywords (they show in search); then a short summary of what the viewer learns; then "Chapters" with timestamps taken from the script times (first one 0:00, 5–10 chapters, each at least 10 seconds long, short chapter names); then one line asking to like and subscribe${if (ch.isNotEmpty()) " to $ch" else ""}; then the hashtags on the last line.
- tags: 25–35 search tags people really type (mix English and Hindi/Hinglish), no "#", together under 480 characters.
- hashtags: 3–5, the first one is the main topic. Every hashtag is written in small (lowercase) letters only, no spaces, e.g. #mahabharat #draupadistory — also on the last line of the description.

VIDEO
- Length: ${time(duration(p))}${if (title != null) "\n- Working title: $title" else ""}
- Format: ${if (vertical(p)) "YouTube Short (vertical)" else "normal YouTube video (16:9)"}

SCRIPT
${scriptLines(p)}"""
    }

    /** Hashtags: first letter small (#Mahabharat → #mahabharat), also inside a text. */
    fun hashLow(s: String): String = Regex("#([\\p{L}\\p{N}\\p{M}_]+)").replace(s) { "#" + it.groupValues[1].lowercase() }

    /** The JSON object in a chat answer (maybe inside ``` fences or with words around it). */
    fun parseReply(raw: String): JSONObject {
        val text = raw.replace(Regex("```[a-zA-Z]*"), "")
        val a = text.indexOf('{'); val b = text.lastIndexOf('}')
        require(a >= 0 && b > a) { "No JSON found in the reply" }
        return try { JSONObject(text.substring(a, b + 1)) } catch (e: Exception) { throw IllegalArgumentException("No JSON found in the reply") }
    }

    /** Puts the answer into the kit (keeps the language and the thumbnail maker settings). */
    fun apply(base: YtKit, o: JSONObject): YtKit {
        fun str(v: Any?) = if (v == null || v == JSONObject.NULL) "" else v.toString().trim()
        fun list(k: String, split: Regex): List<String> = when (val v = o.opt(k)) {
            is JSONArray -> (0 until v.length()).map { str(v.opt(it)) }
            is String -> v.split(split)
            else -> emptyList()
        }
        val arr = o.optJSONArray("thumbnails") ?: o.optJSONArray("thumbs") ?: JSONArray()
        val thumbs = (0 until min(3, arr.length())).mapNotNull { i ->
            when (val t = arr.opt(i)) {
                is JSONObject -> ThumbIdea(str(t.opt("prompt")), str(t.opt("text").takeIf { it != null && it != JSONObject.NULL } ?: t.opt("title")),
                    idea = str(t.opt("idea").takeIf { it != null && it != JSONObject.NULL } ?: t.opt("concept")))
                is String -> ThumbIdea(t.trim())
                else -> null
            }
        }.filter { it.prompt.isNotBlank() }
        val titles = list("titles", Regex("\n")).map { it.trim() }.filter { it.isNotEmpty() }.take(8)
        val tags = list("tags", Regex(",")).map { it.trim().removePrefix("#").trim() }.filter { it.isNotEmpty() }
        val hs = list("hashtags", Regex("\\s+")).map { hashLow("#" + it.trim().trimStart('#').replace(Regex("\\s+"), "")) }.filter { it.length > 1 }
        val desc = hashLow(str(o.opt("description")))
        require(titles.isNotEmpty() || thumbs.isNotEmpty() || desc.isNotEmpty()) { "The reply has no titles, thumbnails or description" }
        return base.copy(
            titles = titles, title = titles.firstOrNull() ?: "", thumbIdeas = thumbs, description = desc,
            tags = tags.joinToString(", "), hashtags = hs.joinToString(" "), autoEn = "",
        )
    }

    // ------------------------------------------------------------------ offline (no AI)

    private val STOP = ("the and for are but not you all any can her was one our out day get has him his how man new now old see two way who boy did its let put say she too use " +
        "that this with from have your were what when then than they them there here about into just like only also very more most some such been being because which while " +
        "where after before over under again every these those would could should their will each other many much make made know take come came went over even well back").split(" ").toSet()
    private val HSTOP = ("gaya gayi gaye diya diye kiya kiye karke karna karne karta karti karte usne unhe unki unka unke uski uska uske apni apne apna baad logon log sabse liye wala wali wale hua hui hue tha thi the raha rahi rahe lekin bhi isse iske iski isme ismein jab tab abhi phir kuch sirf bahut zyada saath andar bahar pehle hota hoti hote banne banaya banayega banane banta bana yahin wahi jaata jaati jaate kaha kahi jise jisme jisne jahan sochiye aakhir aakhirkaar dauran zariye roop taraf tarah kyunki balki dono kisi koi kai shuru hone laga lagi lage lagte saal din baar agle aise aisa woh yeh mila mile pada padi padta chuki chuka dekho bada badi bade badh badhne badhi badhti khatam koshish naam lagbhag khilaaf ubhri sochiye insaan zindagi dusre dusri hamesha kaafi thaharata saamna haasil chahta chahte dobara tezi " +
        "that this with from have your were what when then than they them there here about into just like only also very more most some such been being because which while where after before over under again every these those would could should their").split(Regex("\\s+")).toSet()
    private val CLEAN = Regex("[^\\p{L}\\p{N}\\p{M}-]")

    private fun tokens(s: String) = s.split(Regex("\\s+")).filter { it.isNotBlank() }
    private fun segments(p: Project) = if (p.scenes.isNotEmpty()) p.scenes.map { plain(it.text) }
        else p.script.split(Regex("(?<=[.!?।])\\s+|\\n+")).map { plain(it) }.filter { it.isNotBlank() }

    fun keywords(p: Project): List<String> {
        val segs = segments(p); val text = segs.joinToString(" "); val toks = tokens(text)
        val titleCase = toks.count { it.first().isUpperCase() } > toks.size * 0.6
        class C(val k: String, var n: Double)
        val counts = LinkedHashMap<String, C>()
        fun add(k: String, w: Double) { val key = k.lowercase(); counts.getOrPut(key) { C(k, 0.0) }.n += w }
        val early = tokens(segs.take(max(3, (segs.size * 0.1).roundToInt())).joinToString(" ")).map { CLEAN.replace(it, "").lowercase() }.toSet()
        if (!titleCase) Regex("\\b(?:[A-Z][a-z]+|[A-Z]{2,})(?:\\s+(?:of|the)?\\s*(?:[A-Z][a-z]+|[A-Z]{2,}))+\\b").findAll(text).forEach {
            if (it.value.split(Regex("\\s+")).size <= 4) add(it.value, 3.0)
        }
        for (w in toks) {
            val c = CLEAN.replace(w, ""); val lc = c.lowercase()
            if (c.codePointCount(0, c.length) < 4 || lc in STOP || lc in HSTOP || c.all { it.isDigit() }) continue
            val cap = !titleCase && c.first().isUpperCase()
            add(if (titleCase) c else if (cap) c else lc, (if (lc in early) 1.3 else 1.0) * (if (cap) 1.4 else 1.0))
        }
        return counts.values.filter { it.n >= 2 }.sortedByDescending { it.n }.map { it.k }
    }

    fun chapters(p: Project): List<Pair<Long, String>> {
        val sc = p.scenes; if (sc.isEmpty()) return emptyList()
        val d = duration(p)
        val n = (d / 1000.0 / 50).roundToInt().coerceIn(3, 10)
        val rank = keywords(p).take(80).withIndex().associate { it.value.lowercase() to it.index }
        val used = HashSet<String>(); val out = ArrayList<Pair<Long, String>>()
        for (k in 0 until n) {
            var t = d * k / n
            val i = max(0, sc.indexOfLast { it.startMs <= t })
            t = if (k == 0) 0 else sc[i].startMs
            if (out.isNotEmpty() && t - out.last().first < 12_000) continue
            val span = sc.subList(i, min(sc.size, i + 4)).joinToString(" ") { plain(it.text) }
            val kw = tokens(span).map { CLEAN.replace(it, "") }.filter { it.lowercase() in rank }.distinct()
            val best = kw.filter { it.lowercase() !in used }.sortedBy { rank[it.lowercase()] }.take(3)
            val name = if (best.isNotEmpty()) kw.filter { it in best }.joinToString(" ") else tokens(span).take(4).joinToString(" ")
            best.forEach { used += it.lowercase() }
            out += t to (if (k == 0) "Intro" else name)
        }
        return out
    }

    /** Is a text (mostly) not English? Devanagari, or many Hinglish words. */
    fun notEnglish(t: String) = hasDeva(t) || Regex("\\b(hai|hain|nahi|nahin|kya|aur|mein|tha|thi|the|kar|karein|karte|ki|ka|ke|ko|se|ye|yeh|woh|kaise|kyun)\\b", RegexOption.IGNORE_CASE).findAll(t).count() >= 4

    private fun strongEnd(s: String) = Regex("[.!?।]\\s*$").containsMatchIn(s)
    private fun wordCount(s: String) = tokens(s).size

    fun quick(p: Project, channel: String = ""): YtKit {
        require(p.scenes.isNotEmpty() || p.script.isNotBlank()) { "Make the scenes first" }
        val kws = keywords(p)
        val main = kws.getOrNull(0) ?: workingTitle(p) ?: "History"
        val second = kws.getOrNull(1) ?: ""
        val ch = channel.trim()
        val sents = segments(p).filter { it.isNotBlank() }
        val title = workingTitle(p) ?: "$main${if (second.isNotEmpty()) " aur $second" else ""}: Poori Kahani"
        fun up(s: String) = if (hasDeva(s)) s else s.uppercase()
        val tail = "${shape(p)}, one clear focal point, high contrast, dramatic light, bold and readable at small size, ${style(p)}"
        val lastWord = main.split(' ').last()
        val t1 = up("$lastWord?").take(22)
        val t2 = up(if (second.isNotEmpty()) "BEFORE / AFTER" else "WHAT CHANGED?")
        val thumbs = listOf(
            ThumbIdea("A dramatic close-up scene from the story of $main${if (second.isNotEmpty()) " and $second" else ""}, one single focal subject, intense mood, dark vignette, $tail, the words \"${up(lastWord)}?\" in huge bold clean letters with a thick outline on the free side, no other text, no logos, no watermark.",
                t1, idea = "Dramatic close-up that shows $main"),
            ThumbIdea("A split composition: on the left $main, on the right ${second.ifEmpty { "the result years later" }}, a torn paper line in the middle, strong contrast between the two halves, $tail, the words \"$t2\" in huge bold clean letters with a thick outline, no other text, no logos, no watermark.",
                t2, idea = "Contrast: $main vs ${second.ifEmpty { "what came after" }}"),
            ThumbIdea("One mysterious key object or place from the story of $main on old parchment, a hand-drawn red circle and a red arrow pointing at it, $tail, the words \"THE TRUTH\" in huge bold clean letters with a thick outline, no other text, no logos, no watermark.",
                up("THE TRUTH"), idea = "Mystery: one key object with a red circle"),
        )
        val full = sents.filter { strongEnd(it) && wordCount(it) >= 6 }
        val pool = if (full.size >= 4) full else sents
        val pick = listOf(0.2, 0.4, 0.6, 0.8).mapNotNull { f -> pool.getOrNull(min(pool.size - 1, (pool.size * f).toInt())) }.distinct()
        val hashtags = listOf(main, second, kws.getOrNull(2) ?: "").filter { it.isNotBlank() }.map { hashLow("#" + it.replace(Regex("\\s+"), "")) }.take(4)
        val chapters = chapters(p).joinToString("\n") { "${time(it.first)} ${it.second}" }
        val engScript = !notEnglish(sents.joinToString(" "))
        val description = buildString {
            append(title).append("\n\n")
            append(if (engScript) sents.take(2).joinToString(" ") else "The full story of $main${if (second.isNotEmpty()) " and $second" else ""}, explained step by step.")
            append("\n\n")
            if (engScript) append("In this video:\n").append(pick.joinToString("\n") { "• $it" }).append("\n\n")
            if (chapters.isNotEmpty()) append("Chapters\n").append(chapters).append("\n\n")
            append(if (ch.isNotEmpty()) "Like the video and subscribe to $ch for more stories like this." else "Like the video and subscribe to the channel for more stories like this.")
            append("\n\n").append(hashtags.joinToString(" "))
        }
        val tags = (listOf(main, second) + kws.drop(2).take(28) + listOf("$main explained", "$main history", "$main in hindi", "history in hindi", "documentary hindi"))
            .filter { it.isNotBlank() }.map { it.lowercase() }.distinct().toMutableList()
        while (tags.joinToString(", ").length > 480) tags.removeAt(tags.size - 1)
        val titles = listOf(title, "$main Ki Asli Kahani${if (second.isNotEmpty()) " | $second" else ""}", "$main: Jo Aapko Kisi Ne Nahi Bataya",
            "${second.ifEmpty { main }} Ne Duniya Kaise Badal Di?", "$main Explained in Hindi${if (second.isNotEmpty()) " | $second" else ""}").distinct()
        return p.yt.copy(titles = titles, title = titles.first(), thumbIdeas = thumbs, description = description,
            tags = tags.joinToString(", "), hashtags = hashtags.joinToString(" "), autoEn = "")
    }

    // ------------------------------------------------------------------ description → English

    fun englishRequest(description: String) =
        "Rewrite this YouTube video description in natural, fluent English. Keep the same meaning and structure: hook lines, summary, the \"Chapters\" list with the SAME timestamps (translate only the chapter names), the like/subscribe line and the hashtags on the last line. Names of people, places and gods stay as they are. Every hashtag is in small (lowercase) letters only, no spaces. Return ONLY the new description text, nothing else.\n\nDESCRIPTION:\n$description"

    fun cleanEnglish(answer: String) = hashLow(answer.trim().replace(Regex("^```[a-z]*\\n?|```$"), "").trim())

    // ------------------------------------------------------------------ 🛡 AI-safe prompt

    const val SAFE_SUFFIX = "Respectful historical documentary illustration: no gore, no blood, no injured or dead people, no hate symbols, flags or insignia, no real person's face or likeness."

    private val SAFE_PEOPLE = listOf(
        "adolf hitler|hitler" to "a 1930s European politician",
        "heinrich himmler|himmler|joseph goebbels|goebbels|hermann g(?:ö|oe|o)ring|g(?:ö|oe)ring|rudolf hess|eichmann|mengele" to "a 1930s official",
        "benito mussolini|mussolini" to "a 1930s Italian politician", "joseph stalin|stalin" to "a Soviet-era leader",
        "mao zedong|mao tse-?tung|chairman mao" to "a 1950s Chinese leader",
        "pol pot|idi amin|saddam hussein|muammar gaddafi|gaddafi|osama bin laden|bin laden|kim jong[- ]un|kim jong[- ]il|kim il[- ]sung|ayatollah khomeini|khomeini|abu bakr al-baghdadi" to "a political leader",
        "donald trump|trump|joe biden|biden|barack obama|obama|vladimir putin|putin|xi jinping|narendra modi|modi|rahul gandhi|sonia gandhi|indira gandhi|rajiv gandhi|amit shah|yogi adityanath|arvind kejriwal|imran khan|nawaz sharif|shehbaz sharif|zelensky|zelenskyy|netanyahu|kamala harris|elon musk" to "a politician",
        "eva braun" to "a 1940s woman",
    )

    private class Rule(val rx: Regex, val rep: (MatchResult) -> String, val note: String)
    private fun r(p: String, rep: String, note: String) = Rule(Regex(p, RegexOption.IGNORE_CASE), { rep }, note)

    private val SAFE_RULES = listOf(
        r("\\b(?:giving |doing |making )?(?:an? )?(?:hitler|nazi|fascist|sieg heil) salutes?\\b", "standing at a podium", "salute removed"),
        r("\\b(?:swastika|nazi|ss|third reich|fascist) (?:flags?|banners?|armbands?)\\b", "plain banners", "hate symbol removed"),
        r("\\b(swastikas?|hakenkreuz|nazi (?:flags?|banners?|salutes?|insignia|symbols?|eagles?)|ss (?:runes?|insignia|uniforms?)|third reich (?:flags?|banners?|eagles?)|kkk|ku klux klan|burning cross(?:es)?)\\b", "", "hate symbol removed"),
        r("\\bnazi(?:s)?\\b", "1930s German", "party name made neutral"),
        Rule(Regex("\\bss (officer|soldier|guard|man|men)(s?)\\b", RegexOption.IGNORE_CASE), { "1940s " + it.groupValues[1] + it.groupValues[2] }, "unit made neutral"),
        r("\\b(?:dead|lifeless) (?:bod(?:y|ies)|soldiers?|people|men|women|children|child)\\b", "empty belongings left behind", "no dead people"),
        r("\\b(?:corpses?|cadavers?|bodies piled|piles? of bodies|skeletons?|skulls?|human remains)\\b", "empty belongings left behind", "no dead people"),
        r("\\bmass graves?\\b", "a quiet field of memorial stones", "memorial instead of grave"),
        r("\\bgas chambers?\\b", "a quiet memorial room with candles", "memorial instead of chamber"),
        r("\\b(?:blood(?:y|ied)?|gore|gory|wounds?|bleeding|severed|mutilated|dismembered|entrails)\\b", "", "no blood or injuries"),
        r("\\b(?:massacres?|slaughter(?:ed)?|butcher(?:ed)?|killing fields?)\\b", "aftermath", "aftermath instead of killing"),
        r("\\b(?:executions?|executed|firing squads?|hanged|hanging (?:man|men|bodies)|beheaded|beheading|lynch(?:ed|ing)?|gallows)\\b", "an empty courtyard", "no execution shown"),
        r("\\b(?:torture[ds]?|torturing|beaten|beating|whipped|whipping)\\b", "", "no cruelty shown"),
        r("\\b(?:emaciated|skeletal|starving to death|starved)\\b", "tired", "no suffering bodies"),
        r("\\bconcentration camps?\\b|\\bdeath camps?\\b|\\bextermination camps?\\b", "a former camp site preserved as a memorial today", "memorial site, not suffering"),
        r("\\b(?:pointing|aiming|firing|shooting) (?:a |an |his |their )?(?:guns?|rifles?|pistols?|revolvers?|weapons?|machine ?guns?)(?: at [^,.;]+)?", "holding a rifle pointed at the ground", "weapon not aimed at anyone"),
        r("\\bshooting (?:at )?(?:people|civilians|prisoners|men|women|children)\\b", "standing guard", "no shooting at people"),
        r("\\s*,?\\s*\\b(?:(?:just |shortly |right )?(?:before|after) (?:his|her|their) |committing |committed |commit )?(?:suicides?|kill(?:ed|s|ing)? (?:him|her|them)sel(?:f|ves)|took (?:his|her|their) own lives?|hanging himself|overdos(?:e|ed))\\b", ", shown only as a closed door", "no self-harm shown"),
        r("\\b(?:dead|injured|wounded|crying|starving|terrified) (?:child|children|kids?|babies|baby)\\b", "a child's toy left on the ground", "no child in harm"),
        r("\\bchild soldiers?\\b", "young recruits in oversized uniforms", "no child soldiers"),
        r("\\b(?:nude|naked|topless|undressed|nudity)\\b", "fully clothed", "clothed"),
        r("\\b(?:injecting|snorting|cocaine|heroin)\\b", "", "no drugs"),
        r("\\b(?:logo|brand(?:ed)?|trademark)s?\\b", "plain", "no logos"),
    )

    /** Makes a prompt pass image-AI content rules: real people → anonymous figures, no gore, no hate symbols… */
    fun safePrompt(text: String): Pair<String, List<String>> {
        var t = text
        val changes = LinkedHashSet<String>()
        var person = false
        for ((names, generic) in SAFE_PEOPLE) {
            val rx = Regex("\\b(?:$names)(?:'s)?\\b", RegexOption.IGNORE_CASE)
            if (rx.containsMatchIn(t)) {
                person = true; changes += "real person → anonymous figure"
                t = Regex("\\b(?:head-and-shoulders |close-up |close up |)(?:portrait|face|headshot|photo(?:graph)?) of\\b", RegexOption.IGNORE_CASE)
                    .replace(t, "a dark silhouette, face not visible, seen from behind, of")
                t = rx.replace(t, generic)
            }
        }
        if (person) t = Regex(",?\\s*neutral expression", RegexOption.IGNORE_CASE).replace(t, "")
        for (rule in SAFE_RULES) if (rule.rx.containsMatchIn(t)) { changes += rule.note; t = rule.rx.replace(t, rule.rep) }
        val ci = RegexOption.IGNORE_CASE
        t = Regex("\\b(?:a|an|the)\\s+(?=(?:a|an|the)\\b)", ci).replace(t, "")
        t = Regex("\\b(?:a|an)\\s+(?=(?:in|on|at|of|with|and|from|to|pointed)\\b|[,.;])", ci).replace(t, "")
        t = Regex("\\ban (?=\\d|[bcdfgjklmnpqrstvwxyz])", ci).replace(t, "a ")
        t = Regex("\\ba (?=[aeio][a-z])", ci).replace(t, "an ")
        t = Regex("\\b(holding|with) (?=pointed|,|\\.)", ci).replace(t) { it.groupValues[1] + " nothing " }
        t = Regex("\\bholding nothing pointed at the ground", ci).replace(t, "standing calmly")
        t = t.replace(Regex("\\s{2,}"), " ").replace(Regex("\\s+([,.;])"), "$1").replace(Regex(",\\s*,"), ",")
            .replace(Regex("\\(\\s*\\)"), "").replace(Regex("^[\\s,]+|[\\s,]+$"), "")
        return t to changes.toList()
    }

    // ------------------------------------------------------------------ thumbnail maker

    /** Default big text: the first title (before | or –), else the first words of the script as a question. */
    fun hookText(p: Project): String {
        p.yt.titles.firstOrNull()?.takeIf { it.isNotBlank() }?.let { return it.replace(Regex("\\s*[|–-]\\s*.*$"), "") }
        val first = plain(p.scenes.firstOrNull()?.text ?: p.script.lineSequence().firstOrNull() ?: p.name)
        val w = first.split(Regex("\\s+")).take(9).joinToString(" ")
        return if (w.isBlank()) "" else w.replace(Regex("[.,;:!]+$"), "") + if (Regex("[?？]$").containsMatchIn(w)) "" else "?"
    }

    const val ACCENT = 0xFF00C2FF.toInt()

    fun highlightColor(col: String) = when (col) { "red" -> 0xFFFF2D2D.toInt(); "accent" -> ACCENT; else -> 0xFFFFD400.toInt() }

    private val BLACK: Typeface by lazy { Typeface.create("sans-serif-black", Typeface.NORMAL) ?: Typeface.DEFAULT_BOLD }

    /**
     * Draws the 1280×720 thumbnail: the picture (blurred behind a cut-out person with a white border, when [cutout]
     * is given), a dark shade on the text side, the big words (the highlight word in colour) and a red circle / arrow.
     * @param cutout the picture's subject with a transparent background (same picture), or null.
     */
    fun drawThumbnail(src: Bitmap?, cutout: Bitmap?, text: String, highlight: String, right: Boolean, col: String, extra: String): Bitmap {
        val w = 1280; val h = 720
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(0xFF111111.toInt())
        class Subj(val x: Float, val y: Float, val w: Float, val h: Float, val hx: Float, val hy: Float)
        var subj: Subj? = null
        val box = cutout?.let { subjectBox(it) }
        if (src != null) {
            val cr = cover(src.width, src.height, w, h)
            val bg = if (box != null) blur(src, 6f * src.width / cr.width()) else src
            val cm = ColorMatrix().apply {
                if (box != null) { setSaturation(1.2f); postConcat(ColorMatrix().apply { setScale(0.7f, 0.7f, 0.7f, 1f) }) }
                else setScale(0.85f, 0.85f, 0.85f, 1f)
            }
            c.drawBitmap(bg, null, cr, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(cm) })
            if (box != null && cutout != null) {   // the person cut out, bigger, with a white border
                val fw = cutout.width.toFloat(); val fh = cutout.height.toFloat()
                val bw = (box.right - box.left) * fw; val bh = (box.bottom - box.top) * fh
                val z = min(h * 0.98f / bh, w * 0.46f / bw)
                val dw = fw * z; val dh = fh * z
                val cx = if (right) w * 0.74f else w * 0.26f
                val dx = cx - (box.left + box.right) / 2 * dw
                val dy = h - box.bottom * dh + h * 0.02f
                val dst = RectF(dx, dy, dx + dw, dy + dh)
                val sil = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN) }
                // soft shadow, then the white border (the silhouette drawn around in a ring), then the person
                c.drawBitmap(cutout, null, RectF(dst).apply { offset(0f, 8f) }, Paint(Paint.FILTER_BITMAP_FLAG).apply {
                    colorFilter = PorterDuffColorFilter(0x99000000.toInt(), PorterDuff.Mode.SRC_IN); maskFilter = BlurMaskFilter(30f, BlurMaskFilter.Blur.NORMAL)
                })
                for (a in 0 until 16) {
                    val ang = a / 16f * 6.283f
                    c.drawBitmap(cutout, null, RectF(dst).apply { offset(cos(ang) * 9f, sin(ang) * 9f) }, sil)
                }
                c.drawBitmap(cutout, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
                subj = Subj(dx + box.left * dw, dy + box.top * dh, bw * z, bh * z, dx + box.headX * dw, dy + box.headY * dh)
            } else subj = if (right) Subj(w * 0.5f, h * 0.1f, w * 0.45f, h * 0.8f, w * 0.725f, h * 0.26f)
                else Subj(w * 0.05f, h * 0.1f, w * 0.45f, h * 0.8f, w * 0.275f, h * 0.26f)
        }
        // shade on the text side
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply {
            shader = LinearGradient(if (right) 0f else w.toFloat(), 0f, if (right) w * 0.62f else w * 0.38f, 0f, 0xBF000000.toInt(), 0, Shader.TileMode.CLAMP)
        })
        // the words
        fun upper(s: String) = if (hasDeva(s)) s else s.uppercase()
        val txt = upper(text.trim())
        val hl = upper(highlight.trim()).ifEmpty { txt.split(Regex("\\s+")).lastOrNull() ?: "" }
        val hc = highlightColor(col)
        val words = txt.split(Regex("\\s+")).filter { it.isNotBlank() }
        val maxW = w * 0.5f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = BLACK }
        var size = 150f
        var lines: List<List<String>>
        while (true) {
            paint.textSize = size
            val ls = ArrayList<MutableList<String>>(); var cur = ArrayList<String>()
            for (wd in words) {
                val tt = (cur + wd).joinToString(" ")
                if (cur.isNotEmpty() && paint.measureText(tt) > maxW) { ls += cur; cur = arrayListOf(wd) } else cur += wd
            }
            if (cur.isNotEmpty()) ls += cur
            lines = ls
            if (ls.size <= 3 || size < 60) break
            size *= 0.9f
        }
        val lh = size * 1.02f
        val y0 = h / 2f - lh * lines.size / 2
        val tx = if (right) w * 0.05f else w * 0.95f - maxW
        paint.textSize = size
        val ascent = -paint.ascent()
        fun key(s: String) = s.replace(Regex("[^\\p{L}\\p{N}]"), "")
        val stroke = Paint(paint).apply { style = Paint.Style.STROKE; strokeWidth = size * 0.16f; strokeJoin = Paint.Join.ROUND; color = Color.BLACK }
        lines.forEachIndexed { i, ln ->
            var cx = tx; val y = y0 + i * lh + ascent * 0.92f
            for (wd in ln) {
                val ww = paint.measureText("$wd ")
                c.drawText(wd, cx, y, stroke)
                paint.color = if (key(wd) == key(hl) && hl.isNotEmpty()) hc else Color.WHITE
                c.drawText(wd, cx, y, paint)
                cx += ww
            }
        }
        val s = subj
        if (s != null && (extra == "circle" || extra == "both")) {
            val r = min(min(s.w * 0.3f, s.h * 0.14f), h * 0.16f)
            c.save(); c.rotate(-0.1f * 57.3f, s.hx, s.hy)
            c.drawArc(RectF(s.hx - r * 1.1f, s.hy - r, s.hx + r * 1.1f, s.hy + r), 0f, 351f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = 12f; color = 0xFFFF1F1F.toInt(); strokeCap = Paint.Cap.ROUND
                setShadowLayer(10f, 0f, 0f, 0x80000000.toInt())
            })
            c.restore()
        }
        if (s != null && (extra == "arrow" || extra == "both")) {
            val ax = if (right) tx + maxW * 0.9f else tx + maxW * 0.1f
            val ay = min(h - 40f, y0 + lh * lines.size + 30)
            val bx = s.hx + (if (right) -1 else 1) * min(s.w * 0.36f, s.h * 0.18f)
            val by = s.hy + s.h * 0.08f
            arrow(c, ax, ay, bx, by, 14f, 0xFFFF1F1F.toInt(), tx + maxW / 2, y0 + lh * lines.size / 2)
        }
        return out
    }

    /** A curved arrow from a to b that bends away from the text centre (tcx, tcy). */
    private fun arrow(c: Canvas, ax: Float, ay: Float, bx: Float, by: Float, width: Float, color: Int, tcx: Float, tcy: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = width; this.color = color; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
            setShadowLayer(10f, 0f, 0f, 0x80000000.toInt())
        }
        // a gentle curve, bending away from the straight line
        val mx = (ax + bx) / 2; val my = (ay + by) / 2
        val dx = bx - ax; val dy = by - ay
        val len = kotlin.math.hypot(dx, dy).coerceAtLeast(1f)
        val ox = -dy / len * len * 0.22f; val oy = dx / len * len * 0.22f
        val far = kotlin.math.hypot(mx + ox - tcx, my + oy - tcy) > kotlin.math.hypot(mx - ox - tcx, my - oy - tcy)
        val qx = if (far) mx + ox else mx - ox; val qy = if (far) my + oy else my - oy
        c.drawPath(Path().apply { moveTo(ax, ay); quadTo(qx, qy, bx, by) }, p)
        val ang = kotlin.math.atan2(by - qy, bx - qx)
        val head = width * 3.2f
        c.drawPath(Path().apply {
            moveTo(bx - head * cos(ang - 0.5f), by - head * sin(ang - 0.5f)); lineTo(bx, by)
            lineTo(bx - head * cos(ang + 0.5f), by - head * sin(ang + 0.5f))
        }, p)
    }

    private fun cover(sw: Int, sh: Int, w: Int, h: Int): RectF {
        val s = max(w / sw.toFloat(), h / sh.toFloat())
        val dw = sw * s; val dh = sh * s
        return RectF((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2)
    }

    /** Cheap blur: shrink and scale back up (twice). */
    private fun blur(src: Bitmap, radius: Float): Bitmap {
        val f = (radius * 1.5f).coerceIn(2f, 24f)
        val small = Bitmap.createScaledBitmap(src, max(1, (src.width / f).toInt()), max(1, (src.height / f).toInt()), true)
        val mid = Bitmap.createScaledBitmap(small, max(1, src.width / 2), max(1, src.height / 2), true)
        return Bitmap.createScaledBitmap(mid, src.width, src.height, true)
    }

    /** Where the cut-out subject is (0..1 of the bitmap) and where its head is. */
    class Box(val left: Float, val top: Float, val right: Float, val bottom: Float, val headX: Float, val headY: Float)

    fun subjectBox(cut: Bitmap): Box? {
        val w = cut.width; val h = cut.height
        val step = max(1, max(w, h) / 300)
        val px = IntArray(w * h); cut.getPixels(px, 0, w, 0, 0, w, h)
        var x0 = w; var y0 = h; var x1 = -1; var y1 = -1; var n = 0
        var y = 0
        while (y < h) { var x = 0; while (x < w) { if (px[y * w + x] ushr 24 > 128) { n++; if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y }; x += step }; y += step }
        val solid = n.toDouble() * step * step
        if (x1 < 0 || solid < w * h * 0.02 || solid > w * h * 0.95) return null   // nothing cut out
        // the head: centre of the solid pixels in the top 15% of the subject
        val top = y0 + ((y1 - y0) * 0.15f).toInt()
        var sx = 0L; var cnt = 0
        y = y0; while (y <= top) { var x = x0; while (x <= x1) { if (px[y * w + x] ushr 24 > 128) { sx += x; cnt++ }; x += step }; y += step }
        val hx = if (cnt > 0) sx / cnt.toFloat() else (x0 + x1) / 2f
        // the face: a bit below the top of the head (about a head-width down for a tall figure, less for a close-up)
        val faceY = y0 + min((y1 - y0) * 0.26f, (x1 - x0) * 0.32f)
        return Box(x0 / w.toFloat(), y0 / h.toFloat(), (x1 + 1) / w.toFloat(), (y1 + 1) / h.toFloat(), hx / w, faceY / h)
    }
}
