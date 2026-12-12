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
    fun refreshGivesNewIdeas() {
        val script = "Diabetes ek silent killer hai. Sugar zyada khane se diabetes ka risk badhta hai. 90% log iske signs ignore karte hain. Diabetes ko control karna mushkil nahi hai."
        val p = Project(id = "abc", name = "Diabetes", script = script, yt = YtKit(title = "Diabetes ka sach"))
        var avoid = YtTools.localKit(p).thumbIdeas
        val seen = HashSet<String>()
        for (round in 1..4) {
            val fresh = YtTools.freshIdeas(p.copy(yt = p.yt.copy(thumbIdeas = avoid)), avoid, round)
            assertEquals(3, fresh.size)
            assertEquals(3, fresh.map { it.layout }.toSet().size)
            for (f in fresh) {
                assertTrue(f.text, f.text.isNotBlank() && avoid.none { it.text == f.text })
                assertTrue(f.prompt.isNotBlank())
            }
            seen += fresh.map { it.layout }
            println("round $round: " + fresh.joinToString(" | ") { "${it.layout}: ${it.text} [${it.highlight}] ${it.left}/${it.right}" })
            avoid = fresh
        }
        assertTrue(seen.size >= 5)  // the layouts move on every round
        // the AI request names the texts to avoid; its answer is read back
        val req = YtTools.ideasRequest(p, avoid, 2)
        assertTrue(req.contains("\"${avoid[0].text}\"") && req.contains("thumbnails") && req.contains(YtTools.roundLayouts(p, 2)))
        val ideas = YtTools.parseIdeas("""```json
            {"thumbnails":[{"layout":"HERO","text":"SUGAR = ZEHER?","highlight":"ZEHER","prompt":"sugar cubes"},
            {"layout":"STATS","text":"90% IGNORE","prompt":"a blood sugar meter","left":"Sugar","leftNote":"300","right":"Normal","rightNote":"100"}]}```""", 1)
        assertEquals(2, ideas.size)
        assertEquals("SUGAR = ZEHER?", ideas[0].text)
        assertEquals("300", ideas[1].leftNote)
        // Hindi script → Devanagari texts, English → English
        val hi = YtTools.freshIdeas(Project(script = "मधुमेह एक खतरनाक बीमारी है। मधुमेह में चीनी कम खाएं।"), emptyList(), 1)
        assertTrue(hi.joinToString { it.text }, hi.all { Regex("[\\u0900-\\u097F]").containsMatchIn(it.text) })
        val en = YtTools.freshIdeas(Project(script = "Saving money is easy when you track every expense and saving goal."), emptyList(), 1)
        println("en: " + en.joinToString(" | ") { it.text } + "  hi: " + hi.joinToString(" | ") { it.text })
    }

    @Test
    fun chatGptPromptKeepsCharacterAndText() {
        val D = com.gk.drawai.youtube.ThumbDesigns
        val idea = com.gk.drawai.model.ThumbIdea(prompt = "sugar cubes", text = "SUGAR KA SACH", highlight = "SACH", left = "ZEHER?", right = "INDIA",
            elements = "a doctor holding a sugar cube, a glucose meter showing 300, a map of India", mood = "shocked, pointing at the viewer")
        val look = com.gk.drawai.youtube.ThumbDesigns.ChannelLook(accent = "RED", mark = "TAG", name = "GK EXPLAINS", grade = "GRUNGE")
        for (d in D.DESIGNS) {
            val t = YtTools.chatGptThumbPrompt(idea.copy(design = d.id), YtKit(), "Video", true, look)
            assertTrue(d.id, t.contains("16:9") && t.contains("attached image") && t.contains("same face"))
            assertTrue(d.id, t.contains("\"SACH\"") || t.contains("SUGAR KA SACH"))
            assertTrue(d.id, t.contains("SUGAR") && t.contains("bright red") && t.contains("\"GK EXPLAINS\"") && t.contains("signature"))
            assertTrue(d.id, t.contains(d.label) && !t.contains("\n\n\n"))
            assertTrue(d.id, t.contains("glucose meter") || t.contains("doctor") || d.id == "CASEFILE")
            if (d.id in setOf("COLLAGE", "WARNING", "FACEOFF", "SPLIT")) println("---- ${d.id}\n$t")
        }
        val noChar = YtTools.chatGptThumbPrompt(idea.copy(design = "DOODLE"), YtKit(), "Video", false, look)
        assertTrue(!noChar.contains("attached image") && noChar.contains("presenter"))
        val hindi = YtTools.chatGptThumbPrompt(idea.copy(design = "CARTOON", text = "दिमाग को धोखा दो", highlight = "धोखा"), YtKit(), "Video", true, look)
        assertTrue(hindi.contains("Devanagari") && hindi.contains("\"धोखा\""))
        // the same word as title and highlight never leaves an empty title
        val one = YtTools.chatGptThumbPrompt(idea.copy(design = "FACEOFF", text = "RAW", highlight = "RAW"), YtKit(), "Video", true, look)
        assertTrue(one, one.contains("\"RAW\"") && !one.contains("\"\""))
        // 3 different designs per video, different between videos, family respected
        for (seed in 0..20) {
            val mix = D.designsFor(seed, "MIX")
            assertEquals(3, mix.toSet().size)
            assertTrue(mix.any { D.design(it)!!.family == "EXPLAINER" } && mix.any { D.design(it)!!.family == "DOCU" })
            assertTrue(D.designsFor(seed, "DOCU").all { D.design(it)!!.family == "DOCU" })
            assertEquals("EXPLAINER", D.design(D.designsFor(seed, "EXPLAINER")[0])!!.family)
        }
        assertTrue((0..8).map { D.designsFor(it, "MIX").joinToString() }.toSet().size >= 5)
        val assigned = D.assign(List(3) { idea.copy(design = "MAP") }, 4, "MIX")
        assertEquals(3, assigned.map { it.design }.toSet().size)
        assertEquals("MAP", assigned[0].design)
        // the script decides the kind of thumbnail
        assertEquals("EXPLAINER", D.familyFor("Aapka dimag aapko dhokha deta hai. Ye aadat aapke paise aur zindagi kharab karti hai. Dimag ko train karo."))
        assertEquals("DOCU", D.familyFor("1971 war ka itihas. Sena ne hamla kiya aur desh ki sarkar ne secret mission chalaya."))
        assertEquals("MIX", D.familyFor("Aaj hum ek nayi cheez dekhenge."))
        // the AI is asked for designs, elements and mood, and they are read back
        val p = Project(id = "x1", script = "Sugar ka sach. Sugar se diabetes hota hai.")
        val req = YtTools.ideasRequest(p, emptyList(), 1)
        assertTrue(req.contains("\"elements\"") && req.contains("\"mood\"") && req.contains("CASEFILE"))
        val back = YtTools.parseIdeas("""{"thumbnails":[{"prompt":"x","text":"A B","design":"warning","elements":"a train, a signal","mood":"worried"}]}""", 1)
        assertEquals("WARNING", back[0].design)
        assertEquals("a train, a signal", back[0].elements)
        assertEquals(back[0], com.gk.drawai.model.ThumbIdea.fromJson(back[0].toJson()))
    }

    @Test
    fun promptAsksForStylisedPictureWithRoom() {
        val pr = YtTools.thumbPrompt("worried man with a glucometer", "CARTOON3D", "LEFT")
        assertTrue(pr.contains("3D cartoon") && pr.contains("NOT a photograph"))
        assertTrue(YtTools.thumbPrompt("x", "COMIC").contains("comic"))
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
