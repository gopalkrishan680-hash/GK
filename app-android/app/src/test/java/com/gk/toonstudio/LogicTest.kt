package com.gk.toonstudio

import com.gk.toonstudio.audio.Pcm
import com.gk.toonstudio.audio.Wav
import com.gk.toonstudio.content.Formats
import com.gk.toonstudio.content.PlanParser
import com.gk.toonstudio.content.Prompts
import com.gk.toonstudio.content.Topics
import com.gk.toonstudio.data.CharacterLibrary
import com.gk.toonstudio.model.Lang
import com.gk.toonstudio.render.RenderSettings
import com.gk.toonstudio.render.Timeline
import com.gk.toonstudio.render.VoiceClip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.sin

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class LogicTest {
    private val root = File(System.getProperty("user.dir")!!).let { if (File(it, "src").exists()) it else File(it, "app") }
    private val lib = CharacterLibrary(File(root, "src/main/assets/characters.json").readText(), File.createTempFile("usr", ".json").apply { delete() })

    @Test fun topicsAreManyAndUnique() {
        assertTrue("topics: ${Topics.all.size}", Topics.all.size > 1500)
        assertEquals(Topics.all.size, Topics.all.map { it.id }.toSet().size)
    }

    @Test fun parsesFencedPlanAndChecks() {
        val raw = "Sure! Here is the plan:\n```json\n" + File(root, "src/main/assets/demo_plan.json").readText() + "\n```\nEnjoy"
        val plan = PlanParser.parse(raw)
        assertEquals(3, plan.scenes.size)
        assertTrue(PlanParser.check(plan, lib.map().keys).isEmpty())
        assertEquals("DAY 7", plan.scenes[1].card!!.get(Lang.ENGLISH))
    }

    @Test fun unknownCharacterIsReported() {
        val plan = PlanParser.parse("""{"scenes":[{"lines":[{"who":"samosa","say":"hi"}]}]}""")
        assertTrue(PlanParser.check(plan, lib.map().keys).any { "samosa" in it })
    }

    @Test fun promptMentionsCastAndBudget() {
        val p = Prompts.planPrompt("Quit Sugar for 30 Days", 240, false, Formats.all[1], "twist", "witty", "hinglish", lib.all(), "")
        assertTrue(p.contains("\"dimag\"") && p.contains("Quit Sugar") && p.contains("552 spoken words"))
        val cp = Prompts.characterPrompt("Samosa villain", lib.all())
        assertTrue(cp.contains("Samosa villain"))
        val json = com.gk.toonstudio.model.AppJson.encodeToString(com.gk.toonstudio.model.CharacterSpec.serializer(), lib.map()["boond"]!!)
        assertEquals("boond", PlanParser.parseCharacter("Here you go:\n```json\n$json\n```").id)
    }

    @Test fun libraryKeepsUserCharacters() {
        val f = File.createTempFile("libx", ".json"); f.delete()
        val l = CharacterLibrary(File(root, "src/main/assets/characters.json").readText(), f)
        val n = l.all().size
        l.save(l.all().first { it.id == "dil" }.copy(name = "Dil Bhai"))
        l.save(l.all().first { it.id == "boond" }.copy(id = "samosa", name = "Samosa"))
        assertEquals(n + 1, l.all().size)
        assertEquals("Dil Bhai", l.map()["dil"]!!.name)
    }

    @Test fun timelineUsesAudioDurations() {
        val plan = PlanParser.parse(File(root, "src/main/assets/demo_plan.json").readText())
        val st = RenderSettings()
        val est = Timeline.build(plan, lib.map(), emptyMap(), st)
        val withAudio = Timeline.build(plan, lib.map(), mapOf("s0_l0" to VoiceClip(10f, FloatArray(600))), st)
        assertTrue(withAudio.total > est.total)
        assertEquals(10f, withAudio.scenes[0].lines[0].dur, 0.001f)
    }

    @Test fun wavRoundTripAndEnvelope() {
        val rate = 24000
        val pcm = Pcm(rate, ShortArray(rate) { i -> if (i < rate / 2) (sin(i * 0.05) * 12000).toInt().toShort() else 0 })
        val f = File.createTempFile("tmp", ".wav"); Wav.write(f, pcm)
        val back = Wav.read(f)
        assertEquals(rate, back.rate); assertEquals(pcm.data.size, back.data.size)
        val env = Wav.envelope(back)
        assertTrue(env[10] > 0.5f); assertTrue(env[55] == 0f)
        assertEquals(44100, Wav.resample(back, 44100).rate)
    }
}

class TtsModelTest {
    @Test fun legacyDetection() {
        assertTrue(com.gk.toonstudio.tts.GeminiTts.isLegacy("gemini-2.5-flash-preview-tts"))
        assertTrue(com.gk.toonstudio.tts.GeminiTts.isLegacy("gemini-3.1-flash-tts-preview"))
        assertTrue(!com.gk.toonstudio.tts.GeminiTts.isLegacy("gemini-3.8-flash-tts"))
        assertTrue(!com.gk.toonstudio.tts.GeminiTts.isLegacy("gemini-4-flash-tts"))
    }

    @Test fun picksNewestFullModel() {
        val m = listOf("gemini-2.5-flash-preview-tts", "gemini-3.1-flash-tts-preview", "gemini-3.8-flash-lite-tts", "gemini-3.8-flash-tts")
        assertEquals("gemini-3.8-flash-tts", com.gk.toonstudio.tts.GeminiTts.pickLatest(m))
    }
}
