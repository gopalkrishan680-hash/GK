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
        assertTrue(p.scenes.size in 7..12)
        assertEquals(0L, p.scenes.first().startMs)
        assertEquals(60_000L, p.scenes.last().endMs)
        for (i in 1 until p.scenes.size) assertEquals(p.scenes[i - 1].endMs, p.scenes[i].startMs)
        assertEquals(3, Timing.sceneIndexAt(p.scenes, p.scenes[3].startMs + 10))
    }
}
