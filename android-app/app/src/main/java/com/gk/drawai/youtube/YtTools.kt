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
