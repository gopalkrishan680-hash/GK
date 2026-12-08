package com.gk.drawai

import com.gk.drawai.model.Cue
import com.gk.drawai.model.Scene
import com.gk.drawai.timing.Envelope
import com.gk.drawai.timing.WordTimer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class WordTimerTest {
    /** Voice from [a, b) ms segments, silence elsewhere; 10 ms frames. */
    private fun env(totalMs: Int, vararg voiced: IntRange) =
        Envelope(10, FloatArray(totalMs / 10) { i -> if (voiced.any { (i * 10) in it }) -18f else -60f })

    @Test
    fun findsWordTimeSkippingPauses() {
        // "Pollution badh raha hai, [long pause] lekin AQI 400 ke paar hai."
        // voice 0–2000 ms, pause 2000–4000, voice 4000–6000
        val text = "Pollution badh raha hai, lekin AQI 400 ke paar hai."
        val cue = Cue(0, 6000, text)
        val scene = Scene(text = text, startMs = 0, endMs = 6000)
        val withVoice = WordTimer(env(6000, 0 until 2000, 4000 until 6000))
        val t = withVoice.phraseStart(scene, listOf(cue), "AQI")
        println("AQI with envelope: $t ms")
        // "lekin AQI…" is said after the pause: letters → about 4000 + 0.2*2000 = ~4400
        assertTrue("$t", t in 4200..4800)
        // without the envelope it is only letter-proportional (inside the pause)
        val plain = WordTimer(null).phraseStart(scene, listOf(cue), "AQI")
        println("AQI letters only: $plain ms")
        assertTrue(abs(plain - 3300) < 600)
        // number text, title-cased keyword and a text that is not in the line
        assertTrue(withVoice.phraseStart(scene, listOf(cue), "400") > t)
        assertTrue(withVoice.phraseStart(scene, listOf(cue), "Pollution Badh") < 300)
        assertEquals(300L, withVoice.phraseStart(scene, listOf(cue), "Like & Subscribe"))
    }

    @Test
    fun usesTheSentenceThatIsSpokenInTheScene() {
        // scene 2 is the second clause of a sentence split into two visuals
        val cue = Cue(1000, 9000, "Gaadiyon ka dhuan, construction sites ki dhool aur factories ka dhuan.")
        val s1 = Scene(text = "Gaadiyon ka dhuan,", startMs = 1000, endMs = 3600)
        val s2 = Scene(text = "construction sites ki dhool aur factories ka dhuan.", startMs = 3600, endMs = 9000)
        val wt = WordTimer(null)
        val a = wt.phraseStart(s2, listOf(cue), "Construction Sites")
        val b = wt.phraseStart(s2, listOf(cue), "Factories")
        // "dhuan" appears twice in the sentence: in scene 2 it must be the second one
        val c = wt.phraseStart(s2, listOf(cue), "dhuan")
        println("construction $a, factories $b, dhuan $c")
        assertTrue(a in 3600..4400)
        assertTrue(b in 6000..8000)
        assertTrue(c > b)
        assertTrue(wt.phraseStart(s1, listOf(cue), "dhuan") < 3600)
    }

    @Test
    fun spokenShareFollowsVoice() {
        val wt = WordTimer(env(6000, 0 until 2000, 4000 until 6000))
        assertEquals(0.5f, wt.spokenShare(0, 6000, 3000), 0.02f) // during the pause: half said
        assertEquals(0.5f, wt.spokenShare(0, 6000, 2100), 0.03f)
        assertEquals(1f, wt.spokenShare(0, 6000, 6000), 0.01f)
    }
}
