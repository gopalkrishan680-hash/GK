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
        append("  \"hashtags\": [5 hashtags starting with #],\n")
        append("  \"thumbnails\": [3 different thumbnail ideas, each {\"prompt\": \"an English image prompt for a 16:9 YouTube thumbnail: one clear subject, big expressive face or striking object, bold colours, high contrast, simple background, NO text or letters in the image\", \"text\": \"2-4 punchy words to write big on the thumbnail, in the kit language\"}]\n")
        append("}\n")
        if (chapters.isNotBlank()) append("\nThe app adds these chapters to the description by itself, do not repeat them:\n").append(chapters).append("\n")
        val name = p.name.takeIf { !it.startsWith("Video ") && !it.startsWith("New Video") }
        if (name != null) append("\nWorking title: ").append(name).append("\n")
        append("\nScript:\n").append(p.script.trim().take(9000))
    }

    /** Reads an AI answer (JSON, maybe inside ``` fences or with extra words) into the kit. */
    fun parseKit(base: YtKit, raw: String, chapters: String): YtKit {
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
        val ideas = o.optJSONArray("thumbnails")?.let { arr ->
            (0 until arr.length()).mapNotNull { i ->
                val it = arr.opt(i)
                when (it) {
                    is org.json.JSONObject -> it.optString("prompt").trim().takeIf { s -> s.isNotEmpty() }?.let { pr -> com.gk.drawai.model.ThumbIdea(pr, it.optString("text").trim()) }
                    is String -> it.trim().takeIf { s -> s.isNotEmpty() }?.let { pr -> com.gk.drawai.model.ThumbIdea(pr) }
                    else -> null
                }
            }
        }?.take(3) ?: emptyList()
        val hashtags = list("hashtags").joinToString(" ") { if (it.startsWith("#")) it.replace(" ", "") else "#" + it.replace(" ", "") }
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
        )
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
            hashtags = words.take(5).joinToString(" ") { "#$it" },
            thumbText = p.yt.thumbText.ifBlank { shortTitle(title, 40) },
        )
    }

    /** 1280x720 YouTube thumbnail: scene image + big outlined text on a dark gradient. */
    fun thumbnail(background: Bitmap?, text: String, color: Int): Bitmap {
        val w = 1280
        val h = 720
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.rgb(30, 30, 40))
        if (background != null) {
            val s = max(w / background.width.toFloat(), h / background.height.toFloat())
            val m = android.graphics.Matrix().apply {
                postScale(s, s); postTranslate((w - background.width * s) / 2f, (h - background.height * s) / 2f)
            }
            c.drawBitmap(background, m, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        // Dark gradient at the bottom so the text pops
        val g = Paint().apply {
            shader = LinearGradient(0f, h * 0.35f, 0f, h.toFloat(), Color.TRANSPARENT, Color.argb(215, 0, 0, 0), Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), g)
        val t = text.trim().uppercase()
        if (t.isEmpty()) return out

        // Biggest text size that fits in 3 lines
        val fill = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD; this.color = color }
        val maxW = (w * 0.9f).toInt()
        var size = 150f
        var layout: StaticLayout
        while (true) {
            fill.textSize = size
            layout = StaticLayout.Builder.obtain(t, 0, t.length, fill, maxW).setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(0f, 0.92f).build()
            if ((layout.lineCount <= 3 && layout.height <= h * 0.55f) || size <= 48f) break
            size -= 8f
        }
        val stroke = TextPaint(fill).apply {
            style = Paint.Style.STROKE; strokeWidth = size / 7f; strokeJoin = Paint.Join.ROUND; this.color = Color.BLACK
        }
        val strokeLayout = StaticLayout.Builder.obtain(t, 0, t.length, stroke, maxW).setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 0.92f).build()
        c.save()
        c.translate((w - maxW) / 2f, h - layout.height - h * 0.06f)
        strokeLayout.draw(c)
        layout.draw(c)
        c.restore()
        return out
    }
}
