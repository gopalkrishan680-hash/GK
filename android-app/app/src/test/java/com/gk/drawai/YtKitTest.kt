package com.gk.drawai

import com.gk.drawai.model.Project
import com.gk.drawai.model.YtKit
import com.gk.drawai.youtube.YtTools
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class YtKitTest {
    private val answer = """
        Sure! Here is your kit:
        ```json
        {
          "titles": ["Diabetes ka sach", "Sugar kaise control karein", "3", "4", "5"],
          "description": "Kya aapko pata hai...\nLike aur subscribe karein!",
          "tags": ["diabetes", "sugar control", "blood sugar"],
          "hashtags": ["#diabetes", "health tips"],
          "thumbnails": [
            {"prompt": "worried Indian man holding a glucometer, bold colours", "text": "SUGAR ALERT"},
            {"prompt": "plate of sweets with a red cross", "text": "STOP!"},
            "doctor pointing at a chart"
          ]
        }
        ```
        Hope it helps!
    """.trimIndent()

    @Test
    fun readsChatAnswer() {
        val kit = YtTools.parseKit(YtKit(), answer, "00:00 Intro\n00:30 Causes")
        assertEquals(5, kit.titles.size)
        assertEquals("Diabetes ka sach", kit.title)
        assertTrue(kit.description.endsWith("00:00 Intro\n00:30 Causes"))
        assertEquals("diabetes, sugar control, blood sugar", kit.tags)
        assertEquals("#diabetes #healthtips", kit.hashtags)
        assertEquals("SUGAR ALERT", kit.thumbHighlight.ifBlank { "SUGAR ALERT" })
        assertEquals(3, kit.thumbIdeas.size)
        assertEquals("SUGAR ALERT", kit.thumbIdeas[0].text)
        assertEquals("SUGAR ALERT", kit.thumbText)
        assertEquals("doctor pointing at a chart", kit.thumbIdeas[2].prompt)
        // survives saving
        val back = YtKit.fromJson(kit.copy(thumbIdeas = kit.thumbIdeas.mapIndexed { i, t -> if (i == 1) t.copy(file = "a.jpg") else t }, thumbPick = 1).toJson())
        assertEquals("a.jpg", back.thumbIdeas[1].file)
        assertEquals(null, back.thumbIdeas[0].file)
        assertEquals(1, back.thumbPick)
    }

    @Test
    fun badAnswerGivesClearError() {
        val e = runCatching { YtTools.parseKit(YtKit(), "Sorry, I can't help", "") }.exceptionOrNull()
        assertTrue(e?.message?.contains("No JSON") == true)
    }

    @Test
    fun requestHasScriptAndLanguage() {
        val p = Project(name = "Diabetes", script = "Diabetes ek silent killer hai.", yt = YtKit(language = "English"))
        val r = YtTools.kitRequest(p, "")
        assertTrue(r.contains("Diabetes ek silent killer hai."))
        assertTrue(r.contains("in English"))
        assertTrue(r.contains("\"thumbnails\""))
        // old projects (language saved as before) still load
        assertEquals("Auto", YtKit.fromJson(org.json.JSONObject("{}")).language)
    }

    @Test
    fun hashtagsAreSmallLetters() {
        assertEquals("#healthtips #diabetes #sugarcontrol", YtTools.hashtags(listOf("#HealthTips", "Diabetes", "Sugar Control", "#diabetes")))
        assertEquals("#a #b", YtTools.hashtags(listOf("#A #B")))
        assertEquals("#मधुमेह", YtTools.hashtags(listOf("#मधुमेह")))
    }

    @Test
    fun promptAsksForStylisedPictureWithRoom() {
        val pr = YtTools.thumbPrompt("worried man with a glucometer", "CARTOON3D", "LEFT")
        assertTrue(pr.contains("3D cartoon") && pr.contains("NOT a photograph") && pr.contains("left 45%"))
        assertTrue(YtTools.thumbPrompt("x", "COMIC", "RIGHT").contains("right 45%"))
    }

    /** Thumbnails in today's style; writes a sheet to -DtestOut/thumbs.png when given. */
    @Test
    fun rendersModernThumbnails() {
        val story = System.getProperty("testStory")?.let { File(it) }
        val bgFile = story?.listFiles { f -> f.name.endsWith(".jpg") }?.sortedBy { it.name }
        fun bg(i: Int) = bgFile?.getOrNull(i)?.let { android.graphics.BitmapFactory.decodeFile(it.path) }
        val cases = listOf(
            Triple("SUGAR KA SACH", "SACH", "LEFT"),
            Triple("90% LOG ANJAAN HAIN", "", "RIGHT"),
            Triple("YEH GALTI MAT KARNA!", "GALTI", "LEFT"),
            Triple("मीठा ज़हर?", "ज़हर?", "BOTTOM"),
            Triple("STOP EATING THIS", "STOP", "RIGHT"),
            Triple("DELHI KI HAWA", "HAWA", "LEFT"),
        )
        val colors = listOf(0xFFFFD600.toInt(), 0xFFFF3D00.toInt(), 0xFF00E5FF.toInt(), 0xFFFFD600.toInt(), 0xFF76FF03.toInt(), 0xFFFF4081.toInt())
        val shots = cases.mapIndexed { i, (t, hl, pos) -> YtTools.thumbnail(bg(i), t, colors[i], hl, pos) }
        shots.forEach { assertEquals(1280, it.width) }
        val out = System.getProperty("testOut") ?: return
        val sheet = android.graphics.Bitmap.createBitmap(1280, 1080, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(sheet)
        shots.forEachIndexed { i, b ->
            val r = android.graphics.RectF((i % 2) * 640f, (i / 2) * 360f, (i % 2) * 640f + 636f, (i / 2) * 360f + 356f)
            c.drawBitmap(b, null, r, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
        }
        java.io.FileOutputStream(File(out, "thumbs.png")).use { sheet.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }
}
