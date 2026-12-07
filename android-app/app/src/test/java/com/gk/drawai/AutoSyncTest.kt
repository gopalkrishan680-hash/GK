package com.gk.drawai

import com.gk.drawai.timing.Envelope
import com.gk.drawai.timing.OfflineAligner
import com.gk.drawai.timing.Timing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.math.abs
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
class AutoSyncTest {

    private val script = """
        एक छोटे से गाँव में रोहन नाम का एक लड़का रहता था।
        वो हर सुबह जल्दी उठता था।
        उसकी माँ उसे बहुत प्यार करती थी, और रोज़ उसके लिए गरम पराठे बनाती थी।
        एक दिन स्कूल में नया टीचर आया।
        टीचर ने सबसे पूछा कि बड़े होकर तुम क्या बनना चाहते हो?
        रोहन ने कहा, मैं वैज्ञानिक बनूँगा!
        सब बच्चे हँसने लगे।
        पर रोहन ने हार नहीं मानी, और दिन रात मेहनत करता रहा।
        सालों बाद वही रोहन एक बड़ा वैज्ञानिक बना।
        Moral: kabhi haar mat mano.
    """.trimIndent()

    /** Nakli voiceover: har sentence ki speed alag (±25%), beech mein saans aur comma pauses. */
    private fun fakeVoice(sentences: List<String>, seed: Int, hard: Boolean = false): Pair<Envelope, List<Long>> {
        val r = Random(seed)
        val db = ArrayList<Float>()
        fun add(ms: Int, level: Float, jitter: Float) { repeat(ms / 10) { db.add(level + (r.nextFloat() - 0.5f) * jitter) } }
        add(700, -62f, 4f) // shuru ki khamoshi
        val starts = ArrayList<Long>()
        sentences.forEach { s ->
            starts.add(db.size * 10L)
            val speed = 0.75f + r.nextFloat() * 0.5f
            val total = (OfflineAligner.weight(s) * 62 * speed).toInt()
            var done = 0
            while (done < total) {
                val word = 180 + r.nextInt(260)
                add(word, -22f, 8f)        // bolna
                done += word
                if (done < total) {
                    // shabdon ke beech chhota gap, kabhi kabhi saans/comma wala lamba pause
                    val gap = if (hard && r.nextFloat() < 0.2f) 200 + r.nextInt(250) else if (r.nextFloat() < 0.12f) 140 + r.nextInt(120) else 20 + r.nextInt(40)
                    add(gap, -55f, 6f)
                }
            }
            add(if (hard) 220 + r.nextInt(300) else 320 + r.nextInt(450), -60f, 5f) // sentence ke baad pause
        }
        add(900, -62f, 4f)
        return Envelope(10, db.toFloatArray()) to starts
    }

    @Test
    fun alignsSentencesToPauses() = check(false, 200)

    @Test
    fun alignsHardCase() = check(true, 450)

    private fun check(hard: Boolean, limit: Long) {
        val sentences = Timing.splitSentences(script)
        assertEquals(10, sentences.size)
        var totalErr = 0L
        var worst = 0L
        var n = 0
        for (seed in 1..8) {
            val (env, truth) = fakeVoice(sentences, seed, hard)
            val got = OfflineAligner.align(env, sentences)
            assertEquals(sentences.size, got.size)
            for (i in sentences.indices) {
                val err = abs(got[i] - truth[i])
                totalErr += err; n++
                worst = maxOf(worst, err)
            }
        }
        val avg = totalErr / n
        println("auto-sync hard=$hard: avg error ${avg}ms, worst ${worst}ms")
        assertTrue("avg error $avg ms", avg < limit)
    }

    @Test
    fun handlesSingleSentenceAndSilence() {
        val env = Envelope(10, FloatArray(300) { if (it in 100..250) -20f else -60f })
        val got = OfflineAligner.align(env, listOf("Sirf ek line."))
        assertEquals(1, got.size)
        assertTrue(got[0] in 800L..1000L)
    }
}
