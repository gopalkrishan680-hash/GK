package com.gk.drawai

import com.gk.drawai.board.TextPicker
import com.gk.drawai.board.TextPlan
import com.gk.drawai.model.BoardMode
import com.gk.drawai.model.Cue
import com.gk.drawai.model.Project
import com.gk.drawai.model.Scene
import com.gk.drawai.model.TextLang
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TextPlanTest {
    private val script = "Delhi mein pollution bahut badh gaya hai. AQI 400 ke paar hai. Bachchon ko saans lene mein dikkat hoti hai. Sarkar ne naya plan banaya hai."

    private fun project(): Project {
        val lines = script.split(Regex("(?<=[.।])\\s+")).filter { it.isNotBlank() }
        val scenes = lines.mapIndexed { i, t -> Scene(text = t, startMs = i * 4000L, endMs = (i + 1) * 4000L) }
        return Project(script = script, scenes = scenes, cues = scenes.map { Cue(it.startMs, it.endMs, it.text) }, boardMode = BoardMode.FREE)
    }

    private val reply = """Sure! Here is the plan:
```json
{"texts": [
  {"say": "AQI 400 ke paar", "en": "AQI Above 400", "hi": "AQI 400 के पार", "hinglish": "AQI 400 Ke Paar"},
  {"say": "pollution bahut badh", "en": "Pollution Rising", "hi": "बढ़ता प्रदूषण", "hinglish": "Badhta Pollution"},
  {"say": "saans lene mein dikkat", "en": "Hard To Breathe", "hi": "सांस में दिक्कत", "hinglish": "Saans Mein Dikkat"}
]}
```"""

    @Test
    fun requestHasScriptAndShape() {
        val r = TextPlan.request(project())
        assertTrue(r.contains("\"hinglish\""))
        assertTrue(r.contains("AQI 400 ke paar hai"))
    }

    @Test
    fun parsesReplyAndPlacesTexts() {
        val items = TextPlan.parse(reply)
        assertEquals(3, items.size)
        val p = project().copy(textPlan = items)
        val m = TextPlan.match(p)
        assertEquals(1, m[0])   // "pollution bahut badh" is in scene 1
        assertEquals(0, m[1])
        assertEquals(2, m[2])
        assertEquals(-1, m[3])
        val src = TextPicker.plan(p)
        assertNull(src[3])     // with a plan, no automatic guesses
        assertEquals("Badhta Pollution", TextPicker.display(p.copy(textLang = TextLang.SAME), 0, src[0]!!)) // script is Hinglish
        assertEquals("Pollution Rising", TextPicker.display(p.copy(textLang = TextLang.ENGLISH), 0, src[0]!!))
        assertEquals("बढ़ता प्रदूषण", TextPicker.display(p.copy(textLang = TextLang.HINDI), 0, src[0]!!))
        assertTrue(TextPicker.untranslated(p.copy(textLang = TextLang.HINDI)).isEmpty())
        assertTrue(TextPicker.strong(p)[1])
    }

    @Test
    fun typedTextWinsOverPlan() {
        val p0 = project().copy(textPlan = TextPlan.parse(reply))
        val p = p0.copy(scenes = p0.scenes.mapIndexed { i, s -> if (i == 0) s.copy(onText = "Mera Text") else s })
        assertEquals("Mera Text", TextPicker.display(p, 0, TextPicker.plan(p)[0]!!))
    }

    @Test
    fun planSurvivesSaving() {
        val p = project().copy(textPlan = TextPlan.parse(reply))
        val back = Project.fromJson(JSONObject(p.toJson().toString()))
        assertEquals(p.textPlan, back.textPlan)
    }

    @Test
    fun plainArrayAndPartialWordsWork() {
        val items = TextPlan.parse("""[{"say": "Sarkar ne plan", "english": "New Plan", "hindi": "नया प्लान", "hinglish": "Naya Plan"}]""")
        val p = project().copy(textPlan = items)
        assertEquals(0, TextPlan.match(p)[3])
    }
}

class TextCompleteTest {
    @org.junit.Test
    fun autoTextsAreWholePhrases() {
        assertEquals("17 Saal Ka Rahul", TextPicker.candidate("Ye kahani hai 17 saal ka Rahul ki jo Delhi mein rehta hai.", emptyMap())?.text)
        assertEquals("Price Of Oil", TextPicker.candidate("The price of oil went up again last year in India.", emptyMap())?.text)
        assertEquals("Delhi Ki Zehreeli Hawa Aur", TextPicker.shorten("Delhi Ki Zehreeli Hawa Aur Bachchon Ka", 27))
    }
}
