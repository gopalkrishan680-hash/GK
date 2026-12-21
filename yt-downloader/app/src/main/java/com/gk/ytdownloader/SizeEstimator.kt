package com.gk.ytdownloader

import com.yausername.youtubedl_android.mapper.VideoInfo

/** Plain copy of the format fields we need, so the logic can be unit-tested. */
data class Fmt(
    val ext: String?,
    val vcodec: String?,
    val acodec: String?,
    val height: Int,
    val fps: Int,
    val tbrKbps: Int,
    val abrKbps: Int,
    val bytes: Long,
)

data class SizeEstimate(val bytes: Long?, val height: Int?)

/**
 * Estimates the download size of each [Quality], following the same format
 * choices as the yt-dlp selectors in [Quality] (best video ≤ height, mp4 first,
 * plus best m4a audio). It is an estimate: YouTube does not always report exact sizes.
 */
object SizeEstimator {

    private const val MP3_KBPS = 245 // yt-dlp "--audio-quality 0" ≈ LAME V0

    fun fromInfo(info: VideoInfo): Map<Quality, SizeEstimate> {
        val fmts = info.formats.orEmpty().map {
            Fmt(it.ext, it.vcodec, it.acodec, it.height, it.fps, it.tbr, it.abr,
                if (it.fileSize > 0) it.fileSize else it.fileSizeApproximate)
        }
        return estimate(fmts, info.duration)
    }

    fun estimate(formats: List<Fmt>, durationSec: Int): Map<Quality, SizeEstimate> = mapOf(
        Quality.BEST to video(formats, durationSec, Int.MAX_VALUE),
        Quality.P720 to video(formats, durationSec, 720),
        Quality.P480 to video(formats, durationSec, 480),
        Quality.MP3 to SizeEstimate(
            if (durationSec > 0) durationSec.toLong() * MP3_KBPS * 1000 / 8 else null, null
        ),
    )

    private fun hasVideo(f: Fmt) = !f.vcodec.isNullOrEmpty() && f.vcodec != "none" && f.height > 0
    private fun hasAudio(f: Fmt) = !f.acodec.isNullOrEmpty() && f.acodec != "none"

    // yt-dlp's default codec preference: av01 > vp9 > h265 > h264.
    private fun codecRank(v: String?) = when {
        v == null -> 0
        v.startsWith("av01") -> 4
        v.startsWith("vp9") || v.startsWith("vp09") -> 3
        v.startsWith("hev") || v.startsWith("hvc") || v.startsWith("h265") -> 2
        else -> 1
    }

    private val videoOrder = compareBy<Fmt>({ it.height }, { it.fps }, { codecRank(it.vcodec) }, { it.tbrKbps })

    private fun size(f: Fmt, durationSec: Int): Long? = when {
        f.bytes > 0 -> f.bytes
        f.tbrKbps > 0 && durationSec > 0 -> durationSec.toLong() * f.tbrKbps * 1000 / 8
        else -> null
    }

    private fun video(formats: List<Fmt>, durationSec: Int, maxHeight: Int): SizeEstimate {
        val videos = formats.filter { hasVideo(it) && it.height <= maxHeight }
        val audioM4a = formats.filter { hasAudio(it) && !hasVideo(it) && it.ext == "m4a" }
            .maxWithOrNull(compareBy({ it.abrKbps }, { it.tbrKbps }))
        val audioAny = formats.filter { hasAudio(it) && !hasVideo(it) }
            .maxWithOrNull(compareBy({ it.abrKbps }, { it.tbrKbps }))

        // Same order of fallbacks as the "-f" selector in Quality.
        val mp4 = videos.filter { it.ext == "mp4" }.maxWithOrNull(videoOrder)
        val pick: Pair<Fmt, Fmt?> = when {
            mp4 != null && !hasAudio(mp4) && audioM4a != null -> mp4 to audioM4a
            mp4 != null && hasAudio(mp4) -> mp4 to null
            else -> {
                val any = videos.maxWithOrNull(videoOrder) ?: return SizeEstimate(null, null)
                any to (if (hasAudio(any)) null else audioAny)
            }
        }
        val v = size(pick.first, durationSec) ?: return SizeEstimate(null, pick.first.height)
        val a = pick.second?.let { size(it, durationSec) ?: return SizeEstimate(null, pick.first.height) } ?: 0
        return SizeEstimate(v + a, pick.first.height)
    }

    fun formatBytes(bytes: Long?): String = when {
        bytes == null -> "size pata nahi"
        bytes >= 1024L * 1024 * 1024 -> "%.2f GB".format(bytes / (1024.0 * 1024 * 1024))
        else -> "%.1f MB".format(bytes / (1024.0 * 1024))
    }
}
