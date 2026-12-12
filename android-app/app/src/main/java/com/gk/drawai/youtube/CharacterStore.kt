package com.gk.drawai.youtube

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import com.gk.drawai.draw.Cutout
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

/**
 * "My character": the channel's own face/mascot for thumbnails, one set for the whole app.
 * Every pose is kept cut out (transparent PNG), so it can stand in front of any background.
 */
class CharacterStore(context: Context) {
    val dir = File(context.filesDir, "character").apply { mkdirs() }

    /** Pose files, oldest first. */
    fun poses(): List<File> = dir.listFiles { f -> f.name.startsWith("pose_") && f.name.endsWith(".png") }
        ?.sortedBy { it.name } ?: emptyList()

    fun load(f: File, maxSide: Int = 900): Bitmap? = runCatching {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var sample = 1
        while (max(o.outWidth, o.outHeight) / (sample * 2) >= maxSide) sample *= 2
        BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()

    fun remove(f: File) { f.delete() }

    /**
     * Adds a pose. Pictures that already have transparency are kept; others get their plain
     * background (white, grey, green screen…) removed.
     * @return null if it worked, else why not.
     */
    fun add(src: Bitmap): String? {
        if (poses().size >= 8) return "8 poses at most — remove one first"
        val cut = if (hasTransparency(src)) src else {
            val r = Cutout.process(scaleDown(src, 1200))
            if (!r.cut) return "Could not separate the character from the background — use a picture with a plain background (white or one colour)"
            r.bitmap
        }
        val f = File(dir, "pose_${System.currentTimeMillis()}.png")
        FileOutputStream(f).use { trim(cut).compress(Bitmap.CompressFormat.PNG, 100, it) }
        return null
    }

    private fun scaleDown(b: Bitmap, maxSide: Int): Bitmap {
        val s = maxSide / max(b.width, b.height).toFloat()
        return if (s >= 1f) b else Bitmap.createScaledBitmap(b, (b.width * s).toInt(), (b.height * s).toInt(), true)
    }

    private fun hasTransparency(b: Bitmap): Boolean {
        if (!b.hasAlpha()) return false
        val step = max(1, min(b.width, b.height) / 60)
        var clear = 0
        var n = 0
        for (y in 0 until b.height step step) for (x in 0 until b.width step step) {
            n++; if (Color.alpha(b.getPixel(x, y)) < 20) clear++
        }
        return clear > n * 0.05f
    }

    /** Crops away empty transparent borders. */
    private fun trim(b: Bitmap): Bitmap {
        val w = b.width
        val h = b.height
        val px = IntArray(w * h)
        b.getPixels(px, 0, w, 0, 0, w, h)
        var x0 = w; var y0 = h; var x1 = -1; var y1 = -1
        for (y in 0 until h) for (x in 0 until w) if ((px[y * w + x] ushr 24) > 24) {
            if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y
        }
        if (x1 < x0) return b
        return Bitmap.createBitmap(b, x0, y0, x1 - x0 + 1, y1 - y0 + 1)
    }

    companion object {
        /** Poses asked from the AI (same character, new pose). */
        val POSES = listOf(
            "pointing up with the index finger, confident look",
            "pointing to the side with one hand, explaining",
            "shocked, both hands on the cheeks, mouth open",
            "thinking, hand on the chin, eyebrow raised",
            "big smile, thumbs up",
            "arms crossed, serious and confident",
        )

        /** Plain background that the cut-out removes cleanly (a white shirt would melt into white). */
        const val BACKDROP = "plain flat solid chroma-key green background (#00B140), no shadow on the background, nothing else in the picture"

        fun createPrompt(description: String, pose: String) =
            "Character for a YouTube channel thumbnail: ${description.trim().trimEnd('.')}. " +
                "Stylised semi-realistic digital painting, clean bold shading, crisp outlines, vivid colours, appealing and friendly. " +
                "Waist-up, facing the viewer, $pose. $BACKDROP. No text."

        fun posePrompt(pose: String) =
            "This picture shows my YouTube channel character. Draw the SAME character — same face, hair, beard, skin, outfit, " +
                "colours and art style — in a new pose: $pose. Waist-up, facing the viewer. $BACKDROP. No text."
    }
}
