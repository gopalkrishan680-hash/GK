package com.gk.toonstudio

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.gk.toonstudio.data.CharacterLibrary
import com.gk.toonstudio.model.AppJson
import com.gk.toonstudio.model.Lang
import com.gk.toonstudio.model.Plan
import com.gk.toonstudio.render.CharacterRig
import com.gk.toonstudio.render.FrameRenderer
import com.gk.toonstudio.render.Pose
import com.gk.toonstudio.render.RenderSettings
import com.gk.toonstudio.render.Timeline
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Asli Android Canvas par frames bana kar PNG mein likhta hai (render-out/), taaki
 * phone ke bina bhi dekh sakein ki video kaisa dikhega.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class RenderPreviewTest {
    private val root = File(System.getProperty("user.dir")!!).let { if (File(it, "src").exists()) it else File(it, "app") }
    private val out = File(root.parentFile, "render-out").apply { mkdirs() }
    private val lib = CharacterLibrary(File(root, "src/main/assets/characters.json").readText(), File(out, "user_chars.json"))

    private fun save(bmp: Bitmap, name: String) =
        File(out, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

    @Test
    fun characterSheet() {
        val chars = lib.all().filter { !it.invisible }
        val emotions = listOf("neutral", "happy", "angry", "sad", "shocked", "love", "smug", "laughing")
        val cw = 220; val ch = 250
        val bmp = Bitmap.createBitmap(cw * emotions.size, ch * chars.size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); c.drawColor(Color.rgb(250, 228, 236))
        val rig = CharacterRig()
        chars.forEachIndexed { r, spec ->
            emotions.forEachIndexed { k, e ->
                val talk = if (k % 3 == 1) 0.7f else 0f
                rig.draw(c, spec, Pose(x = k * cw + cw / 2f, groundY = r * ch + ch - 18f, scale = 1.75f, t = 1.3f + k,
                    emotion = e, talk = talk, speaking = talk > 0f, action = listOf("idle", "wave", "point", "hips", "shrug", "hands_up", "think", "flex")[k]))
            }
        }
        save(bmp, "characters.png")
    }

    @Test
    fun demoFrames() {
        val json = File(root, "src/main/assets/demo_plan.json").readText()
        val plan = AppJson.decodeFromString(Plan.serializer(), json)
        for ((tag, st) in listOf(
            "land" to RenderSettings(width = 1280, height = 720, captionLang = Lang.HINGLISH, onScreenLang = Lang.ENGLISH, channelName = "GK Toons"),
            "port" to RenderSettings(width = 720, height = 1280, captionLang = Lang.HINDI, onScreenLang = Lang.HINDI),
        )) {
            // nakli "awaaz": har line ke liye syllable jaisi tone, taaki lip-sync aur mixing jaanch sakein
            val files = HashMap<String, File>()
            val clips = HashMap<String, com.gk.toonstudio.render.VoiceClip>()
            if (System.getProperty("frameStep") != null) plan.scenes.forEachIndexed { si, sc ->
                sc.lines.forEachIndexed { li, ln ->
                    val rate = 24000
                    val d = Timeline.estimate(ln.say)
                    val f0 = 140.0 + (ln.who.hashCode() and 0xff)
                    val data = ShortArray((d * rate).toInt()) { i ->
                        val tt = i.toDouble() / rate
                        val syl = kotlin.math.max(0.0, kotlin.math.sin(tt * 2 * Math.PI * 3.2))
                        (kotlin.math.sin(tt * 2 * Math.PI * f0) * syl * 9000).toInt().toShort()
                    }
                    val wf = File(out, "voice_${si}_$li.wav")
                    com.gk.toonstudio.audio.Wav.write(wf, com.gk.toonstudio.audio.Pcm(rate, data))
                    files[Timeline.lineKey(si, li)] = wf
                    clips[Timeline.lineKey(si, li)] = com.gk.toonstudio.audio.Wav.clip(wf)!!
                }
            }
            val tl = Timeline.build(plan, lib.map(), clips, st)
            if (files.isNotEmpty()) com.gk.toonstudio.audio.writeWavStreaming(File(out, "mix_$tag.wav"),
                com.gk.toonstudio.audio.Mixer.mix(tl, files, com.gk.toonstudio.audio.MixOptions()))
            val r = FrameRenderer(tl, st)
            val bmp = Bitmap.createBitmap(st.width, st.height, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val every = System.getProperty("frameStep")?.toFloatOrNull() ?: 0f
            val times = if (every > 0f) generateSequence(0f) { it + every }.takeWhile { it < tl.total }.toList()
            else listOf(1.5f) + tl.scenes.flatMap { s -> s.lines.map { (it.start + it.end) / 2 } } + listOf(tl.scenes[1].start + 0.7f, tl.outroStart + 2f)
            val dir = File(out, tag).apply { deleteRecursively(); mkdirs() }
            times.forEachIndexed { i, t ->
                c.drawColor(Color.BLACK)
                r.draw(c, t)
                File(dir, String.format("f%05d.png", i)).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            File(dir, "total.txt").writeText("${tl.total}")
        }
    }
}
