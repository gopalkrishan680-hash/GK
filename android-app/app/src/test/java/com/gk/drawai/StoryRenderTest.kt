package com.gk.drawai

import android.graphics.Bitmap
import android.graphics.Canvas
import com.gk.drawai.data.ProjectStore
import com.gk.drawai.draw.FrameComposer
import com.gk.drawai.draw.SceneAsset
import com.gk.drawai.model.BoardMode
import com.gk.drawai.model.Cue
import com.gk.drawai.model.Project
import com.gk.drawai.timing.Timing
import com.gk.drawai.timing.Envelope
import com.gk.drawai.model.BoardTheme
import com.gk.drawai.audio.ArraySource
import com.gk.drawai.audio.AudioMixer
import com.gk.drawai.audio.MusicSynth
import com.gk.drawai.audio.SynthSource
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * Renders a whole explainer video (an AQI story with the pauses of a real voiceover) to JPEG frames,
 * so it can be muxed with the voiceover and watched. Needs -DtestStory=<images dir> -DtestOut=<dir>.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StoryRenderTest {
    /** 10 ms loudness of a 16-bit WAV, like the app's offline analysis. */
    private fun envelopeOf(pcm: FloatArray): Envelope {
        val frame = 441
        val n = pcm.size / 2 / frame
        return Envelope(10, FloatArray(n) { f ->
            var s = 0.0
            for (k in 0 until frame) { val i = (f * frame + k) * 2; val v = (pcm[i] + pcm[i + 1]) / 2; s += v * v }
            (10 * kotlin.math.log10(s / frame + 1e-10)).toFloat()
        })
    }

    internal fun story(dir: File, theme: BoardTheme): Pair<Project, ProjectStore> {
        val imgs = dir.listFiles { f -> f.name.endsWith(".jpg") }!!.sortedBy { it.name }
        val cues = listOf(
            Cue(300, 5000, "Delhi ki hawa aaj itni zehreeli ho gayi hai ki saans lena mushkil hai."),
            Cue(5500, 9400, "AQI 400 ke paar chala gaya hai."),
            Cue(9900, 12200, "Yeh khatre ka signal hai."),
            Cue(12700, 21900, "Schools band ho rahe hain, hospitals mein bheed badh rahi hai, aur bachche aur buzurg sabse zyada pareshaan hain."),
            Cue(22400, 34500, "Iske peeche gaadiyon ka dhuan, construction sites ki dhool, factories ka dhuan aur parali jalana sabse bade kaaran hain."),
            Cue(35000, 42500, "Lekin hum sab milkar ise badal sakte hain."),
            Cue(43100, 51100, "Public transport use karein, ped lagayein aur kachra na jalayein."),
            Cue(51500, 58900, "Government ko bhi sakht kadam uthane honge."),
            Cue(59400, 66400, "Saaf hawa hamara haq hai, aur ise bachana hamari zimmedari hai."),
        )
        var p = Project(
            name = "Delhi Ki Zehreeli Hawa", script = cues.joinToString(" ") { it.text }, cues = cues,
            audioDurationMs = 69_400, boardMode = BoardMode.FREE, layoutSeed = 2024, hd1080 = false,
        )
        p = p.copy(scenes = Timing.groupIntoScenes(cues, p.secondsPerImage, p.audioDurationMs))
        val store = ProjectStore(RuntimeEnvironment.getApplication())
        // pick a picture for each scene by its words (like a user would)
        fun pick(t: String): Int = when {
            Regex("(?i)school|hospital|bachche|buzurg").containsMatchIn(t) -> 1
            Regex("(?i)gaadi|construction|factor|parali").containsMatchIn(t) -> 2
            Regex("(?i)transport|ped|kachra").containsMatchIn(t) -> 4
            Regex("(?i)government|kadam").containsMatchIn(t) -> 5
            Regex("(?i)saaf|haq|zimmedari").containsMatchIn(t) -> 6
            Regex("(?i)milkar|badal").containsMatchIn(t) -> 3
            else -> 0
        }
        p = p.copy(scenes = p.scenes.mapIndexed { i, s ->
            val name = "story_$i.jpg"
            imgs[pick(s.text) % imgs.size].copyTo(store.file(p, name), overwrite = true)
            s.copy(imageFile = name)
        })
        return p.copy(boardTheme = theme) to store
    }

    @Test
    fun themeStills() {
        val dir = File(System.getProperty("testStory") ?: return)
        val out = File(System.getProperty("testOut")!!, "stills").apply { mkdirs() }
        for (theme in BoardTheme.entries) {
            val (p, store) = story(dir, theme)
            val comp = FrameComposer(p, 1280, 720)
            val frame = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
            val cache = HashMap<Int, SceneAsset>()
            // walk through time so boards and marks build up like in the video
            for (t in 0L..30_000L step 100) {
                comp.render(Canvas(frame), t) { i -> cache.getOrPut(i) { comp.loadAsset(store, i) } }
                if (t in listOf(1200L, 8600L, 21000L, 30000L)) FileOutputStream(File(out, "${theme.name.lowercase()}_$t.jpg")).use { frame.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            }
        }
    }

    @Test
    fun rendersStory() {
        val dir = File(System.getProperty("testStory") ?: return)
        val out = File(System.getProperty("testOut")!!, "story_frames").apply { deleteRecursively(); mkdirs() }
        val theme = System.getProperty("testTheme")?.let { BoardTheme.valueOf(it) } ?: BoardTheme.PAPER
        val (p, store) = story(dir, theme)
        val voice = System.getProperty("testVoice")?.let { AudioFxTest().readWav(File(it)) }
        val env = voice?.let { envelopeOf(it) }
        p.scenes.forEachIndexed { i, s -> println("scene $i ${s.startMs}-${s.endMs}: ${s.text}") }
        val comp = FrameComposer(p, 1280, 720, env)
        if (voice != null) {
            val events = comp.soundEvents()
            events.forEach { println("sound ${it.kind} at ${it.atMs} ms ${if (it.durMs > 0) "for ${it.durMs} ms" else ""}") }
            AudioMixer.mix(
                File(System.getProperty("testOut")!!, "story_mix.wav"), p.videoDurationMs, ArraySource(voice),
                SynthSource(MusicSynth(p.music, p.layoutSeed)), AudioMixer.voicedFrames(env!!), events,
                AudioMixer.Settings(p.musicVolume, p.duck, p.sfxVolume, p.whooshVolume),
            )
        }
        comp.boards.forEach { b -> println("board ${b.index} ${b.transition}: " + b.items.joinToString { "s${it.scene}:${it.anim}${it.text?.let { t -> "[${t.text}/${t.anim}]" } ?: ""}" }) }
        val cache = HashMap<Int, SceneAsset>()
        val frame = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
        val c = Canvas(frame)
        val fps = 30
        val total = (p.videoDurationMs * fps / 1000).toInt()
        for (f in 0 until total) {
            val t = f * 1000L / fps
            comp.render(c, t) { i ->
                cache.getOrPut(i) {
                    val first = comp.boardFirstScene(i)
                    cache.keys.filter { it < first }.forEach { cache.remove(it) }
                    comp.loadAsset(store, i)
                }
            }
            FileOutputStream(File(out, "f_%05d.jpg".format(f))).use { frame.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        }
        assertTrue(total > 2000)
    }
}
