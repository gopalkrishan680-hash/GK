package com.gk.drawai

import com.gk.drawai.board.BoardPlanner
import com.gk.drawai.board.TextPicker
import com.gk.drawai.draw.FrameComposer
import com.gk.drawai.model.BoardMode
import com.gk.drawai.model.Cue
import com.gk.drawai.model.Project
import com.gk.drawai.model.Scene
import com.gk.drawai.model.TextLang
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TextLangTest {
    private val hindi = "दिल्ली में प्रदूषण बहुत बढ़ गया है। AQI 400 के पार है। बच्चों को सांस लेने में दिक्कत होती है।"
    private val hinglish = "Delhi mein pollution bahut badh gaya hai. AQI 400 ke paar hai. Bachchon ko saans lene mein dikkat hoti hai."
    private val english = "Pollution in Delhi has risen sharply. The AQI is above 400. Children find it hard to breathe."

    private fun project(script: String, lang: TextLang, tr: Map<String, String> = emptyMap()): Project {
        val lines = script.split(Regex("(?<=[.।])\\s+")).filter { it.isNotBlank() }
        val scenes = lines.mapIndexed { i, t -> Scene(text = t, startMs = i * 4000L, endMs = (i + 1) * 4000L) }
        return Project(
            script = script, scenes = scenes, cues = scenes.map { Cue(it.startMs, it.endMs, it.text) },
            boardMode = BoardMode.FREE, autoText = true, textAmount = 2, textLang = lang, textTr = tr,
        )
    }

    @Test
    fun detectsScriptLanguage() {
        assertEquals(TextLang.HINDI, TextPicker.detect(hindi))
        assertEquals(TextLang.HINGLISH, TextPicker.detect(hinglish))
        assertEquals(TextLang.ENGLISH, TextPicker.detect(english))
    }

    @Test
    fun onlyTranslatesWhatNeedsIt() {
        val h = project(hindi, TextLang.ENGLISH)
        assertTrue(TextPicker.needsTranslation(h, "प्रदूषण"))
        assertFalse(TextPicker.needsTranslation(h, "₹500"))
        assertFalse(TextPicker.needsTranslation(h, "AQI 400"))
        assertFalse(TextPicker.needsTranslation(h.copy(textLang = TextLang.SAME), "प्रदूषण"))
        assertFalse(TextPicker.needsTranslation(h.copy(textLang = TextLang.HINDI), "प्रदूषण"))
        assertTrue(TextPicker.needsTranslation(h.copy(textLang = TextLang.HINGLISH), "प्रदूषण"))
        val e = project(english, TextLang.ENGLISH)
        assertFalse(TextPicker.needsTranslation(e, "Pollution"))
        assertTrue(TextPicker.needsTranslation(e.copy(textLang = TextLang.HINDI), "Pollution"))
        assertTrue(TextPicker.needsTranslation(project(hinglish, TextLang.ENGLISH), "Saans Lene"))
        assertFalse(TextPicker.needsTranslation(project(hinglish, TextLang.HINGLISH), "Saans Lene"))
    }

    @Test
    fun translatedTextIsShownButTimedBySpokenWords() {
        val base = project(hindi, TextLang.ENGLISH)
        val src = TextPicker.plan(base)
        println("auto texts: ${src.toList()}")
        val todo = TextPicker.untranslated(base)
        assertTrue(todo.isNotEmpty())
        val tr = todo.associate { (_, t) -> TextPicker.key(TextLang.ENGLISH, t) to "EN:" + t.length }
        val p = base.copy(textTr = tr)
        assertTrue(TextPicker.untranslated(p).isEmpty())
        assertEquals(todo.size, TextPicker.untranslated(p, all = true).size)

        val items = BoardPlanner.plan(p, 16f / 9f).flatMap { it.items }.mapNotNull { it.text?.let { t -> it.scene to t } }
        assertTrue(items.isNotEmpty())
        for ((scene, t) in items) {
            assertEquals(src[scene], t.source)
            if (TextPicker.needsTranslation(p, t.source)) assertTrue(t.text, t.text.startsWith("EN:")) else assertEquals(t.source, t.text)
        }
        // the translated text appears exactly when its Hindi words are spoken, same as untranslated
        val c1 = FrameComposer(p, 640, 360)
        val c0 = FrameComposer(base.copy(textLang = TextLang.SAME), 640, 360)
        for ((scene, _) in items) assertEquals(c0.textStartOf(scene), c1.textStartOf(scene))

        // typed text is kept as typed
        val typed = p.copy(scenes = p.scenes.mapIndexed { i, s -> if (i == items[0].first) s.copy(onText = "मेरा टेक्स्ट") else s })
        assertEquals("मेरा टेक्स्ट", TextPicker.display(typed, items[0].first, "मेरा टेक्स्ट"))
        assertTrue(TextPicker.untranslated(typed).none { it.first == items[0].first })
    }

    @Test
    fun savedWithTheProject() {
        val p = project(hindi, TextLang.HINGLISH, mapOf("HINGLISH|प्रदूषण" to "Pradushan"))
        val back = Project.fromJson(JSONObject(p.toJson().toString()))
        assertEquals(TextLang.HINGLISH, back.textLang)
        assertEquals("Pradushan", back.textTr["HINGLISH|प्रदूषण"])
        val old = p.toJson().apply { remove("textLang"); remove("textTr") }
        assertEquals(TextLang.SAME, Project.fromJson(JSONObject(old.toString())).textLang)
    }
}
