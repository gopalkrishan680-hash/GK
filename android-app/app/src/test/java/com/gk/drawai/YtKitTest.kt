package com.gk.drawai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.gk.drawai.model.Project
import com.gk.drawai.model.Scene
import com.gk.drawai.model.YtKit
import com.gk.drawai.youtube.VoxKit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** The YouTube kit as in Vox Studio. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class YtKitTest {

    private val lines = listOf(
        "Diabetes ek silent killer hai.", "Bharat mein Diabetes ke 10 crore se zyada patient hain.",
        "Sugar aur Insulin ka rishta samajhna zaroori hai.", "Insulin ke bina Sugar khoon mein badhti rehti hai.",
        "Diabetes ke signs ko log ignore karte hain.", "Thakaan, pyaas aur baar baar peshab Diabetes ke signs hain.",
        "Sugar control karne ke liye walk aur khana dono zaroori hain.", "Insulin aur dawai doctor ki salah se hi lein.",
        "Diabetes ko control karna mushkil nahi hai.", "Aaj se hi Sugar check karna shuru karein.",
    )

    private fun project(yt: YtKit = YtKit()) = Project(
        id = "p1", name = "New Video", script = lines.joinToString(" "), yt = yt,
        scenes = lines.mapIndexed { i, t -> Scene(text = t, startMs = i * 25_000L, endMs = (i + 1) * 25_000L) },
    )

    @Test
    fun requestHasTheRulesAndTheScript() {
        val r = VoxKit.request(project())
        assertTrue(r.contains("Return ONLY a JSON object"))
        assertTrue(r.contains("\"thumbnails\""))
        assertTrue(r.contains("3 clearly DIFFERENT concepts"))
        assertTrue(r.contains("Hinglish (Hindi written in Roman letters"))   // auto: the script is Hinglish
        assertTrue(r.contains("[0:00] Diabetes ek silent killer hai."))
        assertTrue(r.contains("- Length: 4:10"))
        assertTrue(r.contains("16:9 YouTube thumbnail (1280×720)"))
        assertTrue(r.contains("documentary paper collage look: black-and-white archival photo prints, yellow highlighter accents, a hand-drawn red circle"))
        assertTrue(VoxKit.request(project(YtKit(language = "English"))).contains("in English."))
        assertTrue(VoxKit.request(project(YtKit(language = "Hindi"))).contains("Devanagari"))
        println(r)
    }

    @Test
    fun readsTheChatAnswer() {
        val answer = """
            Sure! Here is your kit:
            ```json
            {"titles": ["Diabetes Ka Sach", "Sugar Kaise Control Karein", "3", "4", "5"],
             "thumbnails": [
               {"idea": "Worried man with a glucometer", "text": "SUGAR ALERT", "prompt": "worried man holding a glucometer"},
               {"idea": "Sweets vs salad", "text": "STOP!", "prompt": "plate of sweets with a red cross"},
               "doctor pointing at a chart"],
             "description": "Hook line\nChapters\n0:00 Intro\n#Diabetes #HealthTips",
             "tags": ["#diabetes", "sugar control"],
             "hashtags": ["#Diabetes", "Health Tips"]}
            ```
        """.trimIndent()
        val k = VoxKit.apply(YtKit(language = "Hindi", thumbSide = "left"), VoxKit.parseReply(answer))
        assertEquals(5, k.titles.size)
        assertEquals("Diabetes Ka Sach", k.title)
        assertEquals(3, k.thumbIdeas.size)
        assertEquals("Worried man with a glucometer", k.thumbIdeas[0].idea)
        assertEquals("SUGAR ALERT", k.thumbIdeas[0].text)
        assertEquals("doctor pointing at a chart", k.thumbIdeas[2].prompt)
        assertEquals("diabetes, sugar control", k.tags)
        assertEquals("#diabetes #healthtips", k.hashtags)
        assertTrue(k.description.endsWith("#diabetes #healthtips"))
        assertEquals("Hindi", k.language)          // settings stay
        assertEquals("left", k.thumbSide)
        val bad = runCatching { VoxKit.parseReply("sorry, I can't") }
        assertTrue(bad.isFailure && bad.exceptionOrNull()!!.message!!.contains("No JSON"))
        assertTrue(runCatching { VoxKit.apply(YtKit(), VoxKit.parseReply("{\"x\": 1}")) }.isFailure)
        // saved and read back
        assertEquals(k, YtKit.fromJson(k.toJson()))
    }

    @Test
    fun quickKitOffline() {
        val p = project()
        val k = VoxKit.quick(p)
        println(k.titles.joinToString("\n")); println(k.description); println(k.tags); println(k.thumbIdeas.joinToString("\n") { "${it.idea} | ${it.text}" })
        assertEquals(5, k.titles.size)
        assertTrue(k.title.contains("Diabetes"))
        assertEquals(3, k.thumbIdeas.size)
        assertTrue(k.thumbIdeas.all { it.prompt.contains("1280×720") && it.prompt.contains("no watermark") })
        assertTrue(k.description.contains("Chapters\n0:00 Intro"))
        assertTrue(k.tags.length <= 480 && k.tags.contains("diabetes"))
        assertTrue(k.hashtags.startsWith("#") && k.hashtags == k.hashtags.lowercase())
        val ch = VoxKit.chapters(p)
        assertEquals("Intro", ch[0].second)
        assertTrue(ch.size in 3..10)
        assertTrue(ch.zipWithNext().all { (a, b) -> b.first - a.first >= 12_000 })
        // offline cannot translate a Hinglish script: the description says so in English
        assertTrue(VoxKit.notEnglish(lines.joinToString(" ")))
        assertTrue(!VoxKit.notEnglish("The full story of diabetes, explained step by step."))
    }

    @Test
    fun aiSafePrompt() {
        val (t, changes) = VoxKit.safePrompt("A close-up portrait of Narendra Modi with blood on the floor, Nazi flags behind, dead bodies, logo")
        println("$t\n$changes")
        assertTrue(!t.contains("Modi", true) && t.contains("politician"))
        assertTrue(!t.contains("blood", true) && !t.contains("nazi", true) && !t.contains("dead bodies"))
        assertTrue(t.contains("silhouette"))
        assertTrue(changes.contains("real person → anonymous figure") && changes.contains("no blood or injuries"))
        assertEquals("a calm river at sunset", VoxKit.safePrompt("a calm river at sunset").first)
        assertEquals("#mahabharat and #draupadi", VoxKit.hashLow("#Mahabharat and #Draupadi"))
    }

    @Test
    fun thumbnailMaker() {
        val p = project()
        assertEquals("Diabetes ek silent killer hai?", VoxKit.hookText(p))
        assertEquals("Diabetes Ka Sach", VoxKit.hookText(p.copy(yt = YtKit(titles = listOf("Diabetes Ka Sach | Full Story")))))
        // a doodle-like picture: a person shape on white
        val pic = File(System.getProperty("testDir") ?: "", "p2.png").takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }
            ?: Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888).also { b ->
                val c = Canvas(b); c.drawColor(Color.WHITE)
                val pt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2255CC.toInt() }
                c.drawCircle(400f, 180f, 80f, pt); c.drawRect(300f, 270f, 500f, 600f, pt)
            }
        val cut = com.gk.drawai.draw.Cutout.process(pic).takeIf { it.cut }?.bitmap
        assertTrue("the person is cut out", cut != null)
        run {
            val w = cut!!.width; val h = cut.height; var n = 0; var x0 = w; var x1 = 0; var y0 = h; var y1 = 0
            for (y in 0 until h step 2) for (x in 0 until w step 2) if (cut.getPixel(x, y) ushr 24 > 128) { n++; x0 = minOf(x0, x); x1 = maxOf(x1, x); y0 = minOf(y0, y); y1 = maxOf(y1, y) }
            println("cut ${w}x$h pic ${pic.width}x${pic.height} solid=${n * 4} box=$x0,$y0-$x1,$y1")
        }
        val box = VoxKit.subjectBox(cut!!)!!
        assertTrue(box.right > box.left && box.bottom > box.top && box.headY < 0.5f)
        val combos = listOf(
            Triple("right", "yellow", "circle"), Triple("left", "red", "arrow"), Triple("right", "accent", "both"), Triple("left", "yellow", "none"),
        )
        val out = combos.map { (side, col, extra) ->
            VoxKit.drawThumbnail(pic, cut, "Diabetes ka sach jo koi nahi batata", "", side == "right", col, extra).also {
                assertEquals(1280, it.width); assertEquals(720, it.height)
            }
        } + VoxKit.drawThumbnail(pic, null, "दिमाग को धोखा दो", "धोखा", true, "red", "both") +
            VoxKit.drawThumbnail(null, null, "SUGAR ALERT", "", true, "yellow", "circle")
        // the highlight word (last word by default) is yellow: there are yellow pixels on the text side
        val t0 = out[0]
        var yellow = 0
        for (x in 0 until 640 step 3) for (y in 0 until 720 step 3) { val c = t0.getPixel(x, y); if (Color.red(c) > 230 && Color.green(c) > 190 && Color.blue(c) < 60) yellow++ }
        assertTrue("yellow highlight word", yellow > 200)
        val dir = System.getProperty("testOut") ?: return
        val sheet = Bitmap.createBitmap(1280, 360 * 3, Bitmap.Config.ARGB_8888)
        val c = Canvas(sheet)
        out.forEachIndexed { i, b -> c.drawBitmap(Bitmap.createScaledBitmap(b, 640, 360, true), (i % 2) * 640f, (i / 2) * 360f, null) }
        FileOutputStream(File(dir, "vox_thumbs.png")).use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
