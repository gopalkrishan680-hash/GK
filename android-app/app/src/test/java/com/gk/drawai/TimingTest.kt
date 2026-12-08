package com.gk.drawai

import com.gk.drawai.model.Project
import com.gk.drawai.timing.Timing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TimingTest {
    @Test
    fun parsesSrt() {
        val srt = "1\n00:00:00,000 --> 00:00:02,500\nEk gaon mein ek ladka tha.\n\n2\n00:00:02,500 --> 00:00:05,000\nUska naam Rohan tha।\n"
        val cues = Timing.parseSrt(srt)
        assertEquals(2, cues.size)
        assertEquals(2500L, cues[1].startMs)
        assertEquals("Uska naam Rohan tha।", cues[1].text)
    }

    @Test
    fun splitsHindiSentences() {
        val s = Timing.splitSentences("राम स्कूल गया। वहाँ उसने पढ़ाई की! फिर घर आया?\nNew line here")
        assertEquals(4, s.size)
    }

    @Test
    fun scenesAreContiguousAndCoverAudio() {
        val script = (1..20).joinToString(" ") { "Ye line number $it hai." }
        val p = Timing.build(Project(script = script, audioDurationMs = 60_000, secondsPerImage = 6))
        assertTrue("one visual per sentence: ${p.scenes.size}", p.scenes.size in 18..20)
        assertEquals(0L, p.scenes.first().startMs)
        assertEquals(60_000L, p.scenes.last().endMs)
        for (i in 1 until p.scenes.size) assertEquals(p.scenes[i - 1].endMs, p.scenes[i].startMs)
        assertEquals(3, Timing.sceneIndexAt(p.scenes, p.scenes[3].startMs + 10))
    }

    @Test
    fun oneVisualPerSentenceAndListsSplit() {
        val cues = listOf(
            com.gk.drawai.model.Cue(0, 3500, "Delhi ki hawa bahut kharab ho gayi hai."),
            com.gk.drawai.model.Cue(3500, 4600, "Kyun?"),
            com.gk.drawai.model.Cue(4600, 12600, "Iske peeche gaadiyan ka dhuan, construction sites ki dhool, factories ka dhuan aur parali jalana hai."),
            com.gk.drawai.model.Cue(12600, 16000, "Hum sab mil kar ise badal sakte hain."),
        )
        val scenes = Timing.groupIntoScenes(cues, 4, 16000)
        scenes.forEach { println("${it.startMs}-${it.endMs}: ${it.text}") }
        // "Kyun?" is too short alone → joins the next; the list becomes several visuals
        assertTrue(scenes.size >= 5)
        assertTrue(scenes.any { it.text.startsWith("Kyun?") })
        assertTrue(scenes.any { it.text.contains("parali") && !it.text.contains("gaadiyan") })
        assertEquals(0L, scenes.first().startMs)
        assertEquals(16000L, scenes.last().endMs)
        for (k in 1 until scenes.size) assertEquals(scenes[k - 1].endMs, scenes[k].startMs)
        assertTrue(scenes.all { it.durationMs >= 1500 })
    }
}
