package com.gk.sketchreel

import android.graphics.*
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gk.sketchreel.core.SceneKind
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sin

/** Whole pipeline on a device: WAV import, scene timing, drawing, video clip scene, MP4 export. */
@RunWith(AndroidJUnit4::class)
class RenderTest {
    private val store = Store(InstrumentationRegistry.getInstrumentation().targetContext)

    private fun wav(f: File, seconds: Int, pauses: List<ClosedFloatingPointRange<Double>>) {
        val rate = 16000; val n = rate * seconds
        val b = ByteBuffer.allocate(44 + n * 2).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + n * 2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
            .putInt(rate).putInt(rate * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(n * 2)
        repeat(n) { i -> val t = i / rate.toDouble(); b.putShort(if (pauses.any { t in it }) 0 else (sin(t * 2 * Math.PI * 220) * 9000).toInt().toShort()) }
        f.writeBytes(b.array())
    }

    private fun picture(f: File, color: Int) {
        val bmp = Bitmap.createBitmap(720, 1280, Bitmap.Config.ARGB_8888)
        Canvas(bmp).apply {
            drawColor(Color.WHITE)
            val fill = Paint().apply { this.color = color }
            val ink = Paint().apply { this.color = Color.BLACK; style = Paint.Style.STROKE; strokeWidth = 8f }
            for (r in listOf(RectF(80f, 100f, 640f, 560f), RectF(80f, 700f, 640f, 1180f))) { drawRect(r, fill); drawRect(r, ink) }
        }
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun close(expected: Int, actual: Int) = listOf(Color.red(expected) - Color.red(actual), Color.green(expected) - Color.green(actual), Color.blue(expected) - Color.blue(actual)).all { abs(it) < 40 }

    @Test fun exportsAPlayableVideo() {
        var p = Project(id = "test-render", title = "t", script = "Ek do teen char. Paanch chhe saat aath.", sceneSec = 5, hook = false)
        store.delete(p.id)
        val dir = store.dir(p.id)
        val source = File(dir, "v.audio")
        wav(source, 6, listOf(2.7..3.2))
        val voice = VoiceImport.decode(source, File(dir, "v.pcm"))
        assertTrue("duration ${voice.durationMs}", abs(voice.durationMs - 6000) < 60)
        assertEquals(1, voice.pauses.size)
        p = p.copy(voice = voice, sceneSec = 3).rebuilt()
        assertEquals(2, p.scenes.size)
        assertTrue("cut ${p.cuts}", p.cuts[1] in 2700..3250)

        picture(File(dir, "a.img"), Color.RED); picture(File(dir, "b.img"), Color.BLUE)
        p = p.withScene(0) { it.copy(media = listOf("a.img")) }.withScene(1) { it.copy(media = listOf("b.img")) }
        store.save(p)
        p = store.load(p.id)
        val out = File(dir, "one.mp4")
        VideoRenderer(p, dir, out, true, {}, { false }).render()
        check(out, 6000, listOf(100 to Color.WHITE, 2800 to Color.RED, 5800 to Color.BLUE))

        // Use that video as the clip of a movie-style scene.
        out.copyTo(File(dir, "clip.vid"), true)
        p = p.withScene(0) { it.copy(kind = SceneKind.CINEMATIC, media = listOf("clip.vid")) }
        val two = File(dir, "two.mp4")
        VideoRenderer(p, dir, two, true, {}, { false }).render()
        check(two, 6000, listOf(1450 to Color.RED, 5800 to Color.BLUE))

        val cancelled = File(dir, "no.mp4")
        assertTrue(runCatching { VideoRenderer(p, dir, cancelled, true, {}, { true }).render() }.isFailure)
        assertFalse(cancelled.exists())
    }

    @Test fun changingCharactersOrShapeUpdatesPrompts() {
        val p = Project(script = "Ek kahani hai. Bahut purani.", hook = false).rebuilt()
        val own = p.withScene(0) { it.copy(prompt = "My king\n" + com.gk.sketchreel.core.PromptBuilder.suffix(it.kind, true)) }
        val q = own.restyled(characters = "Raja: laal pagdi", vertical = false)
        assertTrue(q.scenes[0].prompt.startsWith("My king\n") && "16:9" in q.scenes[0].prompt)
        assertTrue("laal pagdi" in p.restyled(characters = "Raja: laal pagdi").scenes[0].prompt)
    }

    /** Colour in the middle of the upper box at the given times. */
    private fun check(f: File, ms: Int, colors: List<Pair<Int, Int>>) {
        val x = MediaExtractor().apply { setDataSource(f.path) }
        val formats = (0 until x.trackCount).map { x.getTrackFormat(it) }
        x.release()
        assertEquals(setOf("video/avc", "audio/mp4a-latm"), formats.map { it.getString(MediaFormat.KEY_MIME) }.toSet())
        for (t in formats) assertTrue("$t", abs(t.getLong(MediaFormat.KEY_DURATION) / 1000 - ms) < 200)
        val r = MediaMetadataRetriever().apply { setDataSource(f.path) }
        for ((at, want) in colors) {
            val b = r.getFrameAtTime(at * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)!!
            val got = b.getPixel(b.width / 2, b.height / 4)
            assertTrue("at $at want ${Integer.toHexString(want)} got ${Integer.toHexString(got)}", close(want, got))
        }
        r.release()
    }
}
