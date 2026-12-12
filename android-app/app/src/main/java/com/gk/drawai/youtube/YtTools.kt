package com.gk.drawai.youtube

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.gk.drawai.model.Cue
import com.gk.drawai.model.Project
import com.gk.drawai.model.YtKit
import kotlin.math.max
import kotlin.math.min

/** Offline YouTube helpers: chapters, subtitles, thumbnail, simple metadata. */
object YtTools {

    fun stamp(ms: Long): String {
        val s = ms / 1000
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s / 60) % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
    }

    private fun shortTitle(text: String, max: Int = 48): String {
        val t = text.trim().replace(Regex("\\s+"), " ").trimEnd('.', '।', '!', '?', ',')
        if (t.length <= max) return t
        val cut = t.take(max)
        val sp = cut.lastIndexOf(' ')
        return (if (sp > max / 2) cut.take(sp) else cut) + "…"
    }

    /**
     * YouTube chapters: first one at 0:00, each at least 10 s, about 10 chapters max.
     * Each chapter is named after what is said at its start.
     */
    fun chapters(p: Project): String {
        val scenes = p.scenes
        if (scenes.isEmpty()) return ""
        val total = p.totalDurationMs
        val minLen = max(10_000L, total / 10)
        val out = ArrayList<Pair<Long, String>>()
        var i = 0
        while (i < scenes.size) {
            val start = if (out.isEmpty()) 0L else scenes[i].startMs
            out.add(start to shortTitle(scenes[i].text))
            var j = i + 1
            while (j < scenes.size && scenes[j].startMs - start < minLen) j++
            i = j
        }
        // Last chapter too short → merge into the previous one
        if (out.size > 1 && total - out.last().first < 10_000) out.removeAt(out.lastIndex)
        if (out.size < 3) return "" // YouTube needs at least 3 chapters
        return out.joinToString("\n") { "${stamp(it.first)} ${it.second}" }
    }

    /** Subtitles in .srt format (upload to YouTube for captions). */
    fun srt(p: Project): String {
        val cues: List<Cue> = p.cues.ifEmpty { p.scenes.map { Cue(it.startMs, it.endMs, it.text) } }
        fun t(ms: Long) = "%02d:%02d:%02d,%03d".format(ms / 3_600_000, (ms / 60_000) % 60, (ms / 1000) % 60, ms % 1000)
        return cues.mapIndexed { i, c -> "${i + 1}\n${t(c.startMs)} --> ${t(c.endMs)}\n${c.text}\n" }.joinToString("\n")
    }

    /** How the AI is told which language to write in. */
    fun languageRule(lang: String): String = when (lang) {
        "English" -> "Write everything in English (translate the meaning of the script, do not copy its language)."
        "Hindi" -> "Write everything in Hindi in Devanagari script."
        "Hinglish" -> "Write everything in Hinglish: Hindi words in Latin letters mixed with common English words, like Indian YouTubers write."
        else -> "Write everything in the same language and the same script as the video script (Hindi in Devanagari stays Devanagari, Hinglish in Latin letters stays Hinglish, English stays English)."
    }

    /** One thumbnail idea, as the AI should answer it (shared by the kit request and the "new ideas" request). */
    private val THUMB_SPEC: String get() = "{" +
        "\"layout\": one of " + ThumbComposer.LAYOUTS.joinToString(", ") { "\"${it.first}\" (${it.third})" } + ", " +
        "\"text\": \"2-4 punchy words, in the kit language, like top YouTubers write (a shocking fact, a number, a question or a warning; never just the title)\", " +
        "\"highlight\": \"the 1-2 most powerful words of that text\", " +
        "\"left\": \"VERSUS: left label like NOOB, DAY 1, OFF, BEFORE / STATS: first card label like Views\", " +
        "\"right\": \"VERSUS: right label like PRO, DAY 30, ON, AFTER / STATS: second card label like Revenue\", " +
        "\"leftNote\": \"short number for the left card like 27 Views or 90 kg (empty if none)\", " +
        "\"rightNote\": \"short number for the right card like 60K Views or 70 kg (empty if none)\", " +
        "\"prompt\": \"in English: the topic picture shown in the cards - one clear striking subject or scene about the video (no people needed, no text)\"}"

    /**
     * The full request for an AI chat (ChatGPT / Gemini / Claude, or the app's own key):
     * 5 titles, description, tags, hashtags and 3 thumbnail ideas, answered as JSON.
     */
    fun kitRequest(p: Project, chapters: String): String = buildString {
        append("You are a YouTube growth expert. Make the upload kit for my video from its script below.\n")
        append(languageRule(p.yt.language)).append("\n")
        append("Reply ONLY with one JSON object, no other text, in exactly this shape:\n")
        append("{\n")
        append("  \"titles\": [5 catchy but honest titles, each under 70 characters, curiosity + main keyword early],\n")
        append("  \"description\": \"a hook line, then 2-3 short paragraphs about what the viewer learns (use the main keywords naturally), then a line asking to like and subscribe\",\n")
        append("  \"tags\": [15 search tags people really type, mixing broad and specific, total under 450 characters],\n")
        append("  \"hashtags\": [5 hashtags in lowercase starting with #],\n")
        append("  \"thumbnails\": [3 thumbnail ideas, each with a DIFFERENT layout, each ").append(THUMB_SPEC).append("]\n")
        append("}\n")
        // a different set of layouts for every video, so the channel never looks the same twice
        val suggest = varied(List(3) { com.gk.drawai.model.ThumbIdea("", layout = "") }, p.id.hashCode()).joinToString(", ") { it.layout }
        append("For this video use these 3 layouts, one per idea: ").append(suggest).append(" (swap one only if it really does not fit the topic).\n")
        if (chapters.isNotBlank()) append("\nThe app adds these chapters to the description by itself, do not repeat them:\n").append(chapters).append("\n")
        val name = p.name.takeIf { !it.startsWith("Video ") && !it.startsWith("New Video") }
        if (name != null) append("\nWorking title: ").append(name).append("\n")
        append("\nScript:\n").append(p.script.trim().take(9000))
    }

    private fun ideasFrom(arr: org.json.JSONArray?, seed: Int): List<com.gk.drawai.model.ThumbIdea> =
        arr?.let { arr ->
        (0 until arr.length()).mapNotNull { i ->
            val it = arr.opt(i)
            when (it) {
                is org.json.JSONObject -> it.optString("prompt").trim().takeIf { s -> s.isNotEmpty() }?.let { pr ->
                    com.gk.drawai.model.ThumbIdea(
                        pr, it.optString("text").trim(), highlight = it.optString("highlight").trim(),
                        layout = it.optString("layout").trim().uppercase(java.util.Locale.ROOT),
                        left = it.optString("left").trim(), right = it.optString("right").trim(),
                        leftNote = it.optString("leftNote").trim(), rightNote = it.optString("rightNote").trim(),
                    )
                }
                is String -> it.trim().takeIf { s -> s.isNotEmpty() }?.let { pr -> com.gk.drawai.model.ThumbIdea(pr) }
                else -> null
            }
        }
    }?.take(3)?.let { varied(it, seed) } ?: emptyList()

    /**
     * Request for 3 FRESH thumbnail ideas (the 🔄 button): other words, another angle and another set of
     * layouts than [avoid]. [round] changes the layouts every time.
     */
    fun ideasRequest(p: Project, avoid: List<com.gk.drawai.model.ThumbIdea>, round: Int): String = buildString {
        append("You are a YouTube thumbnail expert. Give me 3 NEW thumbnail ideas for my video from its script below.\n")
        append(languageRule(p.yt.language)).append("\n")
        append("Reply ONLY with one JSON object, no other text, in exactly this shape:\n")
        append("{ \"thumbnails\": [3 ideas, each with a DIFFERENT layout, each ").append(THUMB_SPEC).append("] }\n")
        append("For these 3 ideas use these layouts, one per idea: ").append(roundLayouts(p, round)).append(".\n")
        val old = avoid.map { it.text }.filter { it.isNotBlank() }
        if (old.isNotEmpty()) append("I did NOT like these texts, so do not repeat them or their words: ")
            .append(old.joinToString(" | ") { "\"$it\"" }).append(".\n")
        append("Try a different angle this time — ").append(ANGLES[Math.floorMod(round, ANGLES.size)])
            .append(" — and a different topic picture than before").append(avoid.firstOrNull()?.prompt?.takeIf { it.isNotBlank() }?.let { " (before: ${it.take(120)})" } ?: "").append(".\n")
        append("\nScript:\n").append(p.script.trim().take(9000))
    }

    private val ANGLES = listOf(
        "a shocking fact or warning", "a big number or a result", "a question the viewer must click to answer",
        "a myth vs truth twist", "a secret or something nobody tells you", "a mistake people make",
    )

    /** The 3 layouts for refresh round [round]: round 0 is the video's own set, later rounds move on. */
    fun roundLayouts(p: Project, round: Int): String =
        varied(List(3) { com.gk.drawai.model.ThumbIdea("", layout = "") }, p.id.hashCode() + round * 3).joinToString(", ") { it.layout }

    /** Reads the answer to [ideasRequest]. */
    fun parseIdeas(raw: String, seed: Int): List<com.gk.drawai.model.ThumbIdea> {
        val text = raw.replace("```json", "").replace("```", "")
        val a = text.indexOf('{')
        val b = text.lastIndexOf('}')
        require(a >= 0 && b > a) { "No JSON in the answer" }
        val ideas = ideasFrom(org.json.JSONObject(text.substring(a, b + 1)).optJSONArray("thumbnails"), seed)
        require(ideas.isNotEmpty()) { "The answer has no thumbnail ideas" }
        return ideas
    }

    /**
     * Offline 🔄: 3 new thumbnail ideas from the script's key words with fresh hook texts, another set of
     * layouts and another scene as the topic picture, never repeating a text from [avoid].
     */
    fun freshIdeas(p: Project, avoid: List<com.gk.drawai.model.ThumbIdea>, round: Int): List<com.gk.drawai.model.ThumbIdea> {
        val rnd = kotlin.random.Random(p.id.hashCode() * 31 + round)
        val script = p.script
        val lang = when {
            p.yt.language == "English" -> "en"
            p.yt.language == "Hindi" -> "hi"
            p.yt.language == "Hinglish" -> "hn"
            Regex("[\\u0900-\\u097F]").containsMatchIn(script) -> "hi"
            Regex("\\b(hai|hain|ka|ki|ke|aur|nahi|kya|ko|se)\\b", RegexOption.IGNORE_CASE).findAll(script).count() >= 3 -> "hn"
            else -> "en"
        }
        val stop = setOf("this", "that", "with", "from", "have", "your", "about", "will", "they", "them", "there", "their", "what", "when",
            "which", "were", "been", "into", "more", "very", "also", "just", "like", "aur", "lekin", "kyunki", "agar", "jaise", "hota",
            "hoti", "hote", "karte", "karta", "karna", "raha", "rahe", "wala", "wali", "unke", "inke", "apne", "apni", "sabse", "kuch",
            "bahut", "bhi", "yeh", "woh", "hain", "nahi", "है", "हैं", "और", "में", "की", "के", "का", "को", "से", "यह", "वह", "भी", "नहीं",
            "लेकिन", "क्योंकि", "अपने", "बहुत", "कुछ", "होता", "होती", "करते", "करना", "रहा", "रहे", "वाले", "जाता", "जाती",
            // the hook words themselves are never the topic
            "sach", "raaz", "khatra", "khatarnak", "galat", "sahi", "jhooth", "truth", "secret", "danger", "dangerous", "myth", "fact",
            "wrong", "right", "सच", "राज़", "खतरा", "खतरनाक", "गलत", "सही", "असली")
        val counts = Regex("[\\p{L}\\p{M}]{4,}").findAll((p.yt.title + " " + p.yt.title + " " + script).lowercase())
            .map { it.value }.filter { it !in stop }.groupingBy { it }.eachCount()
        // the main topic words: the most used, title words first (only the top 3 make good thumbnail words)
        val titleWords = Regex("[\\p{L}\\p{M}]{4,}").findAll(p.yt.title.ifBlank { p.name }.lowercase()).map { it.value }.toSet()
        val keys = counts.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.key in titleWords && it.value > 1 }.thenByDescending { it.value })
            .map { it.key }.take(3).ifEmpty { listOf("video") }
        val num = Regex("\\d+[%xX]?").find(script)?.value
        val used = avoid.flatMap { listOf(it.text.uppercase(java.util.Locale.ROOT)) }.toMutableSet()
        fun up(t: String) = t.uppercase(java.util.Locale.ROOT)
        val hooks: List<(String) -> Pair<String, String>> = when (lang) {
            "hi" -> listOf({ k -> "$k का सच" to "सच" }, { k -> "$k से बचो!" to "बचो" }, { k -> "99% लोग गलत" to "गलत" },
                { k -> "$k का राज़" to "राज़" }, { k -> "$k = खतरा?" to "खतरा" }, { k -> "ये गलती मत करो" to "गलती" }, { k -> "$k का असली सच" to "असली" })
            "hn" -> listOf({ k -> "$k KA SACH" to "SACH" }, { k -> "$k SE BACHO!" to "BACHO" }, { k -> "99% LOG GALAT" to "GALAT" },
                { k -> "$k KA RAAZ" to "RAAZ" }, { k -> "$k = KHATRA?" to "KHATRA" }, { k -> "YE GALTI MAT KARO" to "GALTI" },
                { k -> "$k SACH YA JHOOTH?" to "JHOOTH" }, { k -> "KOI NAHI BATATA" to "NAHI" })
            else -> listOf({ k -> "TRUTH ABOUT $k" to "TRUTH" }, { k -> "STOP $k!" to "STOP" }, { k -> "99% GET THIS WRONG" to "WRONG" },
                { k -> "$k SECRET" to "SECRET" }, { k -> "$k = DANGER?" to "DANGER" }, { k -> "DON'T IGNORE THIS" to "IGNORE" },
                { k -> "$k: MYTH OR FACT?" to "MYTH" }, { k -> "NOBODY TELLS YOU" to "NOBODY" })
        }
        val pairs = when (lang) { "hi" -> listOf("गलत" to "सही", "पहले" to "बाद में", "मिथक" to "सच"); "hn" -> listOf("GALAT" to "SAHI", "PEHLE" to "BAAD MEIN", "MYTH" to "SACH")
            else -> listOf("WRONG" to "RIGHT", "BEFORE" to "AFTER", "MYTH" to "FACT") }
        val scenes = p.scenes.mapNotNull { it.text.takeIf { t -> t.isNotBlank() } }.ifEmpty { listOf(p.yt.title.ifBlank { keys.first() }) }
        val layouts = roundLayouts(p, round).split(", ")
        val order = hooks.indices.shuffled(rnd)
        var h = 0
        return layouts.mapIndexed { i, layout ->
            val key = up(if (i == 0 || layout == "BIGWORD") keys[Math.floorMod(round, min(2, keys.size))] else keys[Math.floorMod(round + i, keys.size)])
            var text: String; var hl: String
            var tries = 0
            do {
                val (t, x) = hooks[order[h++ % order.size]](key); text = up(t); hl = up(x); tries++
            } while (text in used && tries < hooks.size * 2)
            if (layout == "BIGWORD") { text = key; hl = "" }
            used += text
            val (l, r) = pairs[Math.floorMod(round + i, pairs.size)]
            com.gk.drawai.model.ThumbIdea(
                scenes[Math.floorMod(round * 3 + i, scenes.size)], text, highlight = hl, layout = layout,
                left = if (layout == "VERSUS") l else if (layout == "STATS") (if (lang == "en") "Before" else "Pehle") else "",
                right = if (layout == "VERSUS") r else if (layout == "STATS") (if (lang == "en") "After" else "Baad") else "",
                leftNote = if (layout == "STATS") (num ?: "1X") else "", rightNote = if (layout == "STATS") "10X" else "",
            )
        }
    }

    /** Reads an AI answer (JSON, maybe inside ``` fences or with extra words) into the kit. */
    fun parseKit(base: YtKit, raw: String, chapters: String, seed: Int = 0): YtKit {
        val text = raw.replace("```json", "").replace("```", "")
        val a = text.indexOf('{')
        val b = text.lastIndexOf('}')
        require(a >= 0 && b > a) { "No JSON found — copy the whole answer, from { to }" }
        val o = org.json.JSONObject(text.substring(a, b + 1))
        fun list(k: String): List<String> {
            val arr = o.optJSONArray(k)
            if (arr != null) return (0 until arr.length()).map { arr.optString(it).trim() }.filter { it.isNotEmpty() }
            val str = o.optString(k)
            return if (str.isBlank()) emptyList() else str.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }
        }
        val titles = list("titles").ifEmpty { listOfNotNull(o.optString("title").takeIf { it.isNotBlank() }) }
        require(titles.isNotEmpty() || o.has("description")) { "The answer has no titles or description" }
        val desc = o.optString("description").trim()
        val ideas = ideasFrom(o.optJSONArray("thumbnails"), seed)
        val hashtags = hashtags(list("hashtags"))
        return base.copy(
            titles = titles.ifEmpty { base.titles },
            title = titles.firstOrNull() ?: base.title,
            description = when {
                desc.isBlank() -> base.description
                chapters.isBlank() || desc.contains(chapters.lineSequence().first()) -> desc
                else -> "$desc\n\nChapters:\n$chapters"
            },
            tags = list("tags").joinToString(", ").ifBlank { base.tags },
            hashtags = hashtags.ifBlank { base.hashtags },
            thumbIdeas = ideas.ifEmpty { base.thumbIdeas },
            thumbPick = if (ideas.isEmpty()) base.thumbPick else -1,
            thumbText = ideas.firstOrNull()?.text?.takeIf { it.isNotBlank() } ?: base.thumbText.ifBlank { titles.firstOrNull()?.take(40) ?: "" },
            thumbHighlight = ideas.firstOrNull()?.highlight ?: base.thumbHighlight,
        )
    }

    /**
     * Every idea gets a known layout and no two ideas share one. Missing ones are filled from a
     * rotation that starts at a different place for every video, so the channel does not look the same each time.
     */
    fun varied(ideas: List<com.gk.drawai.model.ThumbIdea>, seed: Int): List<com.gk.drawai.model.ThumbIdea> {
        val keys = ThumbComposer.LAYOUTS.map { it.first }
        val start = Math.floorMod(seed, keys.size)
        // 5 and 6 share no factor, so this visits every layout once, in a different order per video
        val pool = keys.indices.map { keys[(start + it * 5) % keys.size] }
        val used = HashSet<String>()
        return ideas.map { idea ->
            val layout = if (idea.layout in keys && idea.layout !in used) idea.layout else pool.first { it !in used }
            used += layout
            idea.copy(layout = layout)
        }
    }

    /** "#Health Tips", "diabetes" → "#healthtips #diabetes" (all small letters, no spaces, no doubles). */
    fun hashtags(items: List<String>): String = items.asSequence()
        .flatMap { it.split(' ').filter { w -> w.isNotBlank() }.let { ws -> if (it.trim().startsWith("#") && ws.count { w -> w.startsWith("#") } > 1) ws else listOf(it) } }
        .map { "#" + it.trim().trimStart('#').replace(Regex("\\s+"), "").lowercase(java.util.Locale.ROOT) }
        .filter { it.length > 1 }.distinct().joinToString(" ")

    /** Picture styles for the thumbnail ideas: label → style words for the image AI. */
    val THUMB_STYLES: List<Triple<String, String, String>> = listOf(
        Triple("CARTOON3D", "3D cartoon", "3D cartoon illustration like an animated movie, stylised characters with big expressive eyes and exaggerated emotions, glossy materials, soft cinematic lighting"),
        Triple("DOODLE", "Doodle", "bold hand-drawn doodle illustration, thick clean black outlines, bright flat colours, playful explainer-video look"),
        Triple("FLAT", "Flat art", "modern flat vector illustration, bold geometric shapes, smooth colourful gradients, clean graphic look"),
        Triple("COMIC", "Comic", "comic book pop-art illustration, bold ink outlines, halftone dots, dramatic speed lines, punchy colours"),
    )

    private fun colourName(c: Int): String {
        val r = Color.red(c); val g = Color.green(c); val b = Color.blue(c)
        return when {
            r > 200 && g > 200 && b > 200 -> "white"
            r > 200 && g > 150 && b < 90 -> "golden yellow"
            r > 200 && g < 110 && b < 110 -> "bright red"
            r > 200 && g < 110 && b > 100 -> "hot pink"
            g > 180 && b > 180 && r < 100 -> "electric cyan"
            g > 180 && r < 160 && b < 120 -> "neon green"
            else -> "golden yellow"
        }
    }

    /**
     * A complete prompt for ChatGPT (or Gemini) image making: the whole thumbnail — layout, the exact words,
     * the cards and numbers — with the user's character taken from the picture attached in the same message.
     */
    fun chatGptThumbPrompt(idea: com.gk.drawai.model.ThumbIdea, yt: YtKit, videoTitle: String, withCharacter: Boolean): String {
        val accent = colourName(yt.thumbColor)
        val text = idea.text.ifBlank { videoTitle }.trim()
        val hl = idea.highlight.trim()
        val who = if (withCharacter) "my character from the attached image" else "a charismatic presenter character"
        val keep = if (withCharacter) "Use the attached image ONLY as the reference for my character: keep exactly the same face, hair, beard, skin tone, " +
            "glasses, outfit and art style, so viewers recognise the same person in every video. Do not copy the background of the attached image. " else ""
        val topic = idea.prompt.trim().trimEnd('.')
        fun note(n: String, up: Boolean) = if (n.isBlank()) "" else " with a small dark rounded badge showing \"$n\" and a ${if (up) "green up" else "red down"} arrow icon"
        val layout = when (idea.layout) {
            "VERSUS" -> "Comparison layout. Left side: the label \"${idea.left.ifBlank { "BEFORE" }}\" in bold glowing red letters above a tilted rounded card showing the bad/before version of: $topic, slightly greyed out${note(idea.leftNote, false)}. " +
                "Right side: the label \"${idea.right.ifBlank { "AFTER" }}\" in bold glowing $accent letters above a tilted rounded card showing the good/after version, bright and vivid${note(idea.rightNote, true)}. " +
                "Centre: $who, waist-up, pointing up with the index finger, confident. " + (if (text.isNotBlank()) "Top: the title \"$text\" in huge bold glowing $accent 3D letters" + (if (hl.isNotBlank()) ", the word(s) \"$hl\" in dark letters on a $accent box." else ".") else "")
            "SIDE" -> "Left 55%: the words \"$text\" stacked in 2-3 lines of huge heavy white letters with a thick black outline" +
                (if (hl.isNotBlank()) ", the word(s) \"$hl\" in dark letters on a slightly tilted $accent box" else "") +
                ". Right side: $who, waist-up, pointing towards the words, with a $accent rim light. Bottom: glowing $accent audio-equaliser bars. Small hint of the topic ($topic) in the background."
            "SCREEN" -> "Left: $who, waist-up, pointing at the screen with an excited face. Right: a big modern monitor/screen with a thin dark bezel showing: $topic. " +
                "Top right: the title \"$text\"" + (if (hl.isNotBlank()) " with \"$hl\" in glowing $accent 3D letters and the other words in white" else " in glowing $accent 3D letters") + ". A thin $accent glow line under the screen."
            "STATS" -> "Top: the title \"$text\" in huge bold glowing $accent 3D letters" + (if (hl.isNotBlank()) ", the word(s) \"$hl\" the brightest" else "") + ". Left: a tilted rounded picture card showing: $topic. Centre: $who, waist-up, pointing at the result cards. " +
                "Right: two dark dashboard cards, the first labelled \"${idea.left.ifBlank { "Views" }}\" with the big number \"${idea.leftNote.ifBlank { "10X" }}\", " +
                "the second labelled \"${idea.right.ifBlank { "Result" }}\" with the big number \"${idea.rightNote.ifBlank { "100%" }}\", each with a small green up-arrow icon. A thin white curved arrow from the character to the cards."
            "BIGWORD" -> "Top: the single huge word \"$text\" in shiny 3D metallic $accent letters with depth, glow and a few sparkles, filling the width. " +
                "Below it, overlapping the bottom of the letters: $who, waist-up, calm and confident. Subtle hint of the topic ($topic) in the dark background."
            else -> "Top: the title \"$text\" in huge bold glowing $accent 3D letters across the full width" + (if (hl.isNotBlank()) ", the word(s) \"$hl\" the brightest" else "") + ". " +
                "Centre: $who, waist-up, pointing up with the index finger, facing the viewer. Left and right: two slightly tilted rounded picture cards with glowing borders showing: $topic" +
                (if (idea.leftNote.isNotBlank()) ". Left card has a small dark rounded badge \"${idea.leftNote}\" with a red down arrow" else "") +
                (if (idea.rightNote.isNotBlank()) ". Right card has a small dark rounded badge \"${idea.rightNote}\" with a green up arrow" else "") + "."
        }
        val style = THUMB_STYLES.firstOrNull { it.first == yt.thumbStyle }?.third ?: ""
        return buildString {
            append("Create a YouTube thumbnail image, landscape 16:9 (1280x720).\n\n")
            append(keep)
            append("\n\nLayout: ").append(layout).append("\n\n")
            append("Look: dark cinematic background with soft blurred bokeh lights and a $accent glow behind the character, high contrast, vivid saturated colours, ")
            append("sharp details, polished professional creator style like top tech/education YouTube channels. ")
            if (!withCharacter && style.isNotBlank()) append("Art style: $style. ")
            append("Everything big and readable on a small phone screen.\n\n")
            append("Text rules: write ONLY the words given in quotes above, spelled exactly like that, nothing else — no extra words, no logos, no watermark.")
            if (text.any { it in '\u0900'..'\u097F' }) append(" The words are in Hindi (Devanagari) — render every letter and matra correctly.")
        }.replace(Regex("\n{3,}"), "\n\n").trim()
    }

    /** Image prompt for the topic picture of a thumbnail idea (shown in cards and as the blurred background). */
    fun thumbPrompt(idea: String, style: String, @Suppress("UNUSED_PARAMETER") pos: String = ""): String {
        val look = THUMB_STYLES.firstOrNull { it.first == style }?.third ?: THUMB_STYLES.first().third
        return "${idea.trim().trimEnd('.')}. Style: $look. " +
            "One big clear striking subject in the centre, dramatic composition, vibrant saturated colours, strong contrast, glowing rim light, " +
            "rich colourful background. Stylised illustration, NOT a photograph, no realistic human faces. " +
            "Absolutely no text, letters, numbers, logos or watermarks in the picture."
    }

    /** Simple metadata without AI (used when no AI key works). */
    fun localKit(p: Project): YtKit {
        val first = p.script.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: p.name
        val title = shortTitle(p.name.takeIf { !it.startsWith("Video ") && !it.startsWith("New Video") } ?: first, 65)
        val words = Regex("[\\p{L}\\p{M}]{4,}").findAll(p.script.lowercase()).map { it.value }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }.take(15)
        val ch = chapters(p)
        val desc = buildString {
            append(shortTitle(p.script.replace("\n", " "), 300)).append("\n\n")
            if (ch.isNotEmpty()) append("Chapters:\n").append(ch).append("\n\n")
            append("👍 Like, share and subscribe for more videos!")
        }
        return p.yt.copy(
            titles = listOf(title),
            title = p.yt.title.ifBlank { title },
            description = desc,
            tags = words.joinToString(", "),
            hashtags = hashtags(words.take(5)),
            thumbText = p.yt.thumbText.ifBlank { shortTitle(title, 40) },
            // offline thumbnail ideas: the title's words in three different layouts
            thumbIdeas = p.yt.thumbIdeas.ifEmpty {
                val words = title.split(Regex("\\s+")).filter { it.isNotBlank() }
                val short = words.take(4).joinToString(" ")
                varied(List(3) { com.gk.drawai.model.ThumbIdea(p.scenes.firstOrNull()?.text ?: title, short, layout = "") }, p.id.hashCode())
                    .map { if (it.layout == "BIGWORD") it.copy(text = words.maxByOrNull { w -> w.length } ?: short) else it }
            },
        )
    }

    private fun heavy(): Typeface =
        if (android.os.Build.VERSION.SDK_INT >= 28) Typeface.create(Typeface.SANS_SERIF, 900, false) else Typeface.DEFAULT_BOLD

    private fun clean(w: String) = w.trim { !it.isLetterOrDigit() }.uppercase(java.util.Locale.ROOT)

    /**
     * 1280x720 YouTube thumbnail in today's style: the picture, a shade on the text side, and a few big
     * words stacked in lines (each line as big as it fits). Highlight words sit on a tilted colour box,
     * the others are white with a thick black outline and a drop shadow.
     * @param pos LEFT / RIGHT / BOTTOM — where the text goes (the picture keeps that side free).
     */
    fun thumbnail(background: Bitmap?, text: String, color: Int, highlight: String = "", pos: String = "LEFT"): Bitmap {
        val w = 1280
        val h = 720
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        if (background != null) {
            c.drawColor(Color.rgb(30, 30, 40))
            val s = max(w / background.width.toFloat(), h / background.height.toFloat())
            val m = android.graphics.Matrix().apply {
                postScale(s, s); postTranslate((w - background.width * s) / 2f, (h - background.height * s) / 2f)
            }
            c.drawBitmap(background, m, Paint(Paint.FILTER_BITMAP_FLAG))
        } else {
            c.drawPaint(Paint().apply { shader = android.graphics.RadialGradient(w * 0.7f, h * 0.45f, w * 0.8f, Color.rgb(60, 40, 120), Color.rgb(15, 12, 30), Shader.TileMode.CLAMP) })
        }
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.map { it.uppercase(java.util.Locale.ROOT) }
        if (words.isEmpty()) return out

        // Shade the text side so the words pop on any picture
        val shade = Paint()
        shade.shader = when (pos) {
            "RIGHT" -> LinearGradient(w.toFloat(), 0f, w * 0.38f, 0f, Color.argb(190, 0, 0, 0), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            "BOTTOM" -> LinearGradient(0f, h.toFloat(), 0f, h * 0.38f, Color.argb(205, 0, 0, 0), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            else -> LinearGradient(0f, 0f, w * 0.62f, 0f, Color.argb(190, 0, 0, 0), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), shade)

        val box = when (pos) {
            "RIGHT" -> android.graphics.RectF(w * 0.43f, h * 0.08f, w * 0.955f, h * 0.92f)
            "BOTTOM" -> android.graphics.RectF(w * 0.05f, h * 0.5f, w * 0.95f, h * 0.95f)
            else -> android.graphics.RectF(w * 0.045f, h * 0.08f, w * 0.575f, h * 0.92f)
        }
        stackText(c, words, highlight, color, box, pos, h * (if (pos == "BOTTOM") 0.24f else 0.27f))
        return out
    }

    /**
     * Big words stacked in lines inside [box] (each line as big as fits, up to [maxSize]):
     * highlight words on a tilted [color] box, the rest in [textColor] with a thick outline and shadow.
     * @param pos LEFT / RIGHT / BOTTOM (= centred) alignment.
     */
    fun stackText(c: Canvas, words: List<String>, highlight: String, color: Int, box: android.graphics.RectF, pos: String, maxSize: Float,
                  textColor: Int = Color.WHITE) {
        if (words.isEmpty()) return
        // Which words get the colour box
        val wanted = highlight.split(Regex("[\\s,]+")).map(::clean).filter { it.isNotEmpty() }.toSet()
        val hl = BooleanArray(words.size) { clean(words[it]) in wanted }
        if (hl.none { it } && words.size > 1) {
            val k = words.indexOfFirst { w0 -> w0.any(Char::isDigit) }.takeIf { it >= 0 } ?: words.indices.maxBy { clean(words[it]).length }
            hl[k] = true
        }

        val face = heavy()
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = 100f }
        val pad = 0.16f // colour box padding (× text size) on each side
        fun widthAt100(a: Int, b: Int): Float {
            var x = 0f
            for (k in a until b) {
                x += tp.measureText(words[k]) + if (hl[k]) 2 * pad * 100f else 0f
                if (k < b - 1) x += 0.26f * 100f
            }
            return x
        }

        // Best way to stack the words in 1-4 lines: every line as big as fits, all lines together fit the box
        var best: List<Pair<Int, Int>> = listOf(0 to words.size)
        var bestSizes = floatArrayOf(0f)
        var bestScore = -1f
        val n = words.size
        fun consider(lines: List<Pair<Int, Int>>) {
            val sizes = FloatArray(lines.size) { li -> min(maxSize, box.width() / widthAt100(lines[li].first, lines[li].second) * 100f) }
            val total = sizes.sum() * 1.12f
            if (total > box.height()) { val k = box.height() / total; for (i in sizes.indices) sizes[i] *= k }
            val minS = sizes.min()
            // a tiny word ("KA", "KI", "IS") alone on a line looks broken: keep it with a neighbour
            val lonely = lines.count { (x, y) -> y - x == 1 && clean(words[x]).length <= 3 && !hl[x] }
            val score = minS * 0.6f + sizes.average().toFloat() * 0.4f - lonely * 40f - (if (lines.size == 1 && n > 2) 15f else 0f)
            if (score > bestScore) { bestScore = score; best = lines; bestSizes = sizes }
        }
        for (lines in 1..min(4, n)) {
            // all ways to cut n words into [lines] groups (n is small)
            fun cut(start: Int, left: Int, acc: List<Pair<Int, Int>>) {
                if (left == 1) { consider(acc + (start to n)); return }
                for (e in start + 1..n - left + 1) cut(e, left - 1, acc + (start to e))
            }
            cut(0, lines, emptyList())
        }

        // Draw, block centred vertically in the box
        val totalH = bestSizes.sum() * 1.12f
        var y = box.top + (box.height() - totalH) / 2f
        val fill = TextPaint(tp).apply { this.color = textColor }
        val stroke = TextPaint(tp).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; this.color = Color.BLACK }
        val shadow = TextPaint(tp).apply { this.color = Color.argb(150, 0, 0, 0) }
        val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        val boxShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.argb(130, 0, 0, 0) }
        val lum = 0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)
        val onBox = TextPaint(tp).apply { this.color = if (lum > 140) Color.rgb(15, 15, 20) else Color.WHITE }
        best.forEachIndexed { li, (a, b) ->
            val size = bestSizes[li]
            for (p in listOf(fill, stroke, shadow, onBox)) p.textSize = size
            stroke.strokeWidth = size * 0.13f
            val lineW = widthAt100(a, b) * size / 100f
            var x = when (pos) {
                "RIGHT" -> box.right - lineW
                "BOTTOM" -> box.centerX() - lineW / 2
                else -> box.left
            }
            val baseline = y + size * 0.93f
            for (k in a until b) {
                val ww = fill.measureText(words[k])
                if (hl[k]) {
                    val r = android.graphics.RectF(x, y + size * 0.02f, x + ww + 2 * pad * size, y + size * 1.08f)
                    c.save()
                    c.rotate(if (li % 2 == 0) -2.5f else 2f, r.centerX(), r.centerY())
                    c.drawRoundRect(android.graphics.RectF(r.left + size * 0.05f, r.top + size * 0.07f, r.right + size * 0.05f, r.bottom + size * 0.07f), size * 0.12f, size * 0.12f, boxShadow)
                    c.drawRoundRect(r, size * 0.12f, size * 0.12f, boxPaint)
                    c.drawText(words[k], x + pad * size, baseline, onBox)
                    c.restore()
                    x += ww + 2 * pad * size
                } else {
                    c.drawText(words[k], x + size * 0.05f, baseline + size * 0.06f, shadow)
                    c.drawText(words[k], x, baseline, stroke)
                    c.drawText(words[k], x, baseline, fill)
                    x += ww
                }
                x += 0.26f * size
            }
            y += size * 1.12f
        }
    }
}
