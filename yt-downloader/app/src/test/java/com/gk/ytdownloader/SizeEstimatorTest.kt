package com.gk.ytdownloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SizeEstimatorTest {

    private fun v(ext: String, h: Int, bytes: Long, codec: String = "avc1", fps: Int = 30) =
        Fmt(ext, codec, "none", h, fps, 0, 0, bytes)

    private fun a(ext: String, abr: Int, bytes: Long) =
        Fmt(ext, "none", "mp4a", 0, 0, abr, abr, bytes)

    private val formats = listOf(
        v("mp4", 1080, 80_000_000, "avc1"),
        v("webm", 1080, 60_000_000, "vp9"),
        v("mp4", 720, 40_000_000, "avc1"),
        v("mp4", 720, 35_000_000, "av01"),
        v("mp4", 480, 20_000_000),
        a("m4a", 128, 5_000_000),
        a("webm", 160, 6_000_000),
        Fmt("mp4", "avc1", "mp4a", 360, 30, 0, 0, 15_000_000), // muxed
    )

    @Test
    fun picksMp4VideoPlusM4aAudio() {
        val est = SizeEstimator.estimate(formats, 600)
        assertEquals(85_000_000L, est[Quality.BEST]!!.bytes)
        assertEquals(1080, est[Quality.BEST]!!.height)
        // av01 is preferred over avc1 at the same height, like yt-dlp.
        assertEquals(40_000_000L, est[Quality.P720]!!.bytes)
        assertEquals(25_000_000L, est[Quality.P480]!!.bytes)
    }

    @Test
    fun mp3EstimateFromDuration() {
        val est = SizeEstimator.estimate(formats, 600)
        assertEquals(600L * 245 * 1000 / 8, est[Quality.MP3]!!.bytes)
    }

    @Test
    fun fallsBackToBitrateWhenSizeUnknown() {
        val f = listOf(
            Fmt("mp4", "avc1", "none", 720, 30, 1000, 0, 0),
            Fmt("m4a", "none", "mp4a", 0, 0, 128, 128, 0),
        )
        val est = SizeEstimator.estimate(f, 100)
        assertEquals(100L * 1000 * 1000 / 8 + 100L * 128 * 1000 / 8, est[Quality.P720]!!.bytes)
    }

    @Test
    fun noFormatsMeansUnknown() {
        assertNull(SizeEstimator.estimate(emptyList(), 100)[Quality.BEST]!!.bytes)
    }
}
