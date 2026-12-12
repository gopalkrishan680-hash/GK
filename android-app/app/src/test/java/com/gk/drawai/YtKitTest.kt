package com.gk.drawai

import com.gk.drawai.model.Project
import com.gk.drawai.model.YtKit
import com.gk.drawai.youtube.YtTools
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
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
}
