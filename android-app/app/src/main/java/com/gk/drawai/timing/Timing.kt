package com.gk.drawai.timing

import com.gk.drawai.model.Cue
import com.gk.drawai.model.Project
import com.gk.drawai.model.Scene

object Timing {
    private val TS = Regex("""(\d+):(\d{1,2}):(\d{1,2})[,.](\d{1,3})""")

    private fun ts(m: MatchResult): Long {
        val (h, mi, s, frac) = m.destructured
        val ms = frac.padEnd(3, '0').take(3).toLong()
        return ((h.toLong() * 60 + mi.toLong()) * 60 + s.toLong()) * 1000 + ms
    }

    /** SRT (ya VTT) text ko cues mein badlo. */
    fun parseSrt(text: String): List<Cue> {
        val cues = ArrayList<Cue>()
        val lines = text.replace("\r", "").replace("﻿", "").split("\n")
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            if (line.contains("-->")) {
                val times = TS.findAll(line).toList()
                if (times.size >= 2) {
                    val start = ts(times[0])
                    val end = ts(times[1])
                    val sb = StringBuilder()
                    i++
                    while (i < lines.size && lines[i].isNotBlank()) {
                        if (sb.isNotEmpty()) sb.append(' ')
                        sb.append(lines[i].replace(Regex("<[^>]+>"), "").trim())
                        i++
                    }
                    if (sb.isNotBlank()) cues.add(Cue(start, end, sb.toString()))
                    continue
                }
            }
            i++
        }
        return cues.sortedBy { it.startMs }
    }

    /** Script ko sentences mein todo (Hindi "।" bhi). */
    fun splitSentences(script: String): List<String> {
        val out = ArrayList<String>()
        script.replace("\r", "").split("\n").forEach { para ->
            val sb = StringBuilder()
            for (ch in para) {
                sb.append(ch)
                if (ch == '.' || ch == '!' || ch == '?' || ch == '।' || ch == '|') {
                    val s = sb.toString().trim()
                    if (s.length > 1) out.add(s)
                    sb.clear()
                }
            }
            val rest = sb.toString().trim()
            if (rest.isNotEmpty()) out.add(rest)
        }
        return out.filter { it.any(Char::isLetterOrDigit) }
    }

    /**
     * Bina SRT ke: har sentence ko voiceover ki lambai mein uske akshar (characters)
     * ke hisaab se time do. Beech ke chhote pause bhi count hote hain.
     */
    fun estimateCues(sentences: List<String>, totalMs: Long): List<Cue> {
        if (sentences.isEmpty()) return emptyList()
        val weights = sentences.map { it.length.coerceAtLeast(8).toDouble() + 6.0 }
        val total = if (totalMs > 0) totalMs.toDouble() else weights.sum() * 65.0
        val sum = weights.sum()
        var t = 0.0
        return sentences.mapIndexed { i, s ->
            val d = total * weights[i] / sum
            val c = Cue(t.toLong(), (t + d).toLong(), s)
            t += d
            c
        }
    }

    /** Cues ko jod kar scenes banao, har scene lagbhag secondsPerImage ka. */
    private val CLAUSE_SPLIT = Regex(
        "(?<=[,;:،])\\s+|\\s+(?=(?:and|or|but|then|aur|ya|lekin|phir|और|या|लेकिन|फिर)\\s)",
        RegexOption.IGNORE_CASE
    )

    /** Splits a long or list-like line into clauses, timed by their share of letters. */
    fun splitCue(c: Cue, maxMs: Long): List<Cue> {
        val dur = c.endMs - c.startMs
        var parts = c.text.split(CLAUSE_SPLIT).map { it.trim() }.filter { it.isNotEmpty() }
        // tiny clauses (1–2 words, like "aur bachche") join the NEXT one ("aur bachche aur buzurg …");
        // only a tiny last clause joins the one before
        val merged = ArrayList<String>()
        var carry = ""
        for (part in parts) {
            val cur = if (carry.isEmpty()) part else "$carry $part"
            if (cur.split(' ').size < 3) carry = cur else { merged.add(cur); carry = "" }
        }
        if (carry.isNotEmpty()) { if (merged.isEmpty()) merged.add(carry) else merged[merged.lastIndex] = merged.last() + " " + carry }
        parts = merged
        val isList = parts.size >= 3
        if (parts.size < 2 || (dur <= maxMs * 1.15 && !isList) || dur < 3000) return listOf(c)
        val weights = parts.map { p -> p.count { it.isLetterOrDigit() }.coerceAtLeast(1).toFloat() }
        val total = weights.sum()
        val out = ArrayList<Cue>()
        var t = c.startMs.toFloat()
        parts.forEachIndexed { i, p ->
            val end = if (i == parts.lastIndex) c.endMs.toFloat() else t + dur * weights[i] / total
            out.add(Cue(t.toLong(), end.toLong(), p))
            t = end
        }
        return out
    }

    /**
     * One visual per sentence (the way explainer videos change pictures):
     * long lines and lists are split into clauses, very short lines join the next one.
     * @param secondsPerImage the longest a visual should stay alone before the line is split.
     */
    fun groupIntoScenes(cues: List<Cue>, secondsPerImage: Int, totalMs: Long): List<Scene> {
        if (cues.isEmpty()) return emptyList()
        val maxMs = secondsPerImage.coerceAtLeast(2) * 1000L
        val minMs = 1800L
        val pieces = cues.flatMap { splitCue(it, maxMs) }
        val groups = ArrayList<MutableList<Cue>>()
        var cur = ArrayList<Cue>()
        for (c in pieces) {
            cur.add(c)
            if (c.endMs - cur.first().startMs >= minMs) { groups.add(cur); cur = ArrayList() }
        }
        if (cur.isNotEmpty()) {
            if (groups.isNotEmpty() && cur.last().endMs - cur.first().startMs < minMs) groups.last().addAll(cur) else groups.add(cur)
        }
        val end = maxOf(totalMs, cues.last().endMs)
        return groups.mapIndexed { i, g ->
            val start = if (i == 0) 0L else g.first().startMs
            val stop = if (i == groups.lastIndex) end else groups[i + 1].first().startMs
            Scene(text = g.joinToString(" ") { it.text }, startMs = start, endMs = stop)
        }
    }

    /**
     * Project ke liye cues + scenes taiyaar karo.
     * Priority: SRT / AI timing → offline auto-sync (envelope diya ho to) → andaza.
     */
    fun build(project: Project, envelope: Envelope? = null): Project {
        val (cues, mode) = when {
            project.hasSrt && project.cues.isNotEmpty() -> project.cues to project.syncMode.ifBlank { "srt" }
            envelope != null -> {
                val sentences = splitSentences(project.script)
                val starts = OfflineAligner.align(envelope, sentences)
                cuesFromStarts(sentences, starts, maxOf(project.audioDurationMs, envelope.durationMs)) to "auto"
            }
            else -> estimateCues(splitSentences(project.script), project.audioDurationMs) to "estimate"
        }
        val scenes = groupIntoScenes(cues, project.secondsPerImage, project.audioDurationMs)
        return project.copy(cues = cues, scenes = scenes, syncMode = mode)
    }

    /** AI sync ke baad sentence start times se cues. */
    fun cuesFromStarts(sentences: List<String>, startsMs: List<Long>, totalMs: Long): List<Cue> {
        val fixed = ArrayList<Long>()
        var last = 0L
        startsMs.forEach { s -> val v = maxOf(s, last); fixed.add(v); last = v }
        return sentences.mapIndexed { i, s ->
            val st = fixed[i]
            val en = if (i < sentences.lastIndex) fixed[i + 1] else maxOf(totalMs, st + 1500)
            Cue(st, maxOf(en, st + 200), s)
        }
    }

    fun cueAt(cues: List<Cue>, t: Long): Cue? {
        var lo = 0
        var hi = cues.lastIndex
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val c = cues[mid]
            when {
                t < c.startMs -> hi = mid - 1
                t >= c.endMs -> lo = mid + 1
                else -> return c
            }
        }
        return null
    }

    fun sceneIndexAt(scenes: List<Scene>, t: Long): Int {
        if (scenes.isEmpty()) return -1
        var lo = 0
        var hi = scenes.lastIndex
        var ans = 0
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (scenes[mid].startMs <= t) { ans = mid; lo = mid + 1 } else hi = mid - 1
        }
        return ans
    }
}
