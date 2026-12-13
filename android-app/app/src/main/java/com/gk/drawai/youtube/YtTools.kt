package com.gk.drawai.youtube

import com.gk.drawai.model.Cue
import com.gk.drawai.model.Project

/** Subtitles for YouTube (.srt). The rest of the YouTube kit is in [VoxKit]. */
object YtTools {

    /** Subtitles in .srt format (upload to YouTube for captions). */
    fun srt(p: Project): String {
        val cues: List<Cue> = p.cues.ifEmpty { p.scenes.map { Cue(it.startMs, it.endMs, it.text) } }
        fun t(ms: Long) = "%02d:%02d:%02d,%03d".format(ms / 3_600_000, (ms / 60_000) % 60, (ms / 1000) % 60, ms % 1000)
        return cues.mapIndexed { i, c -> "${i + 1}\n${t(c.startMs)} --> ${t(c.endMs)}\n${c.text}\n" }.joinToString("\n")
    }
}
