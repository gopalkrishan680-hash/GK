package com.gk.voicetwin.dsp

import com.gk.voicetwin.audio.AudioData
import kotlin.math.abs

data class QualityReport(
    val score: Int,
    val durationSec: Double,
    val speechSec: Double,
    val snrDb: Double,
    val peakDb: Double,
    val clippingPct: Double,
    val tips: List<String>,
) {
    val label: String get() = when {
        score >= 85 -> "Excellent"
        score >= 70 -> "Good"
        score >= 50 -> "Fair"
        else -> "Poor"
    }
}

object QualityAnalyzer {
    fun analyze(a: AudioData): QualityReport {
        val x = a.samples
        val sr = a.sampleRate
        val v = Vad.analyze(x, sr)
        val speechSec = v.speech.count { it } * 0.02
        val snr = v.speechDb - v.noiseFloorDb
        val peak = Dynamics.linToDb(Dynamics.peak(x))
        val clipped = x.count { abs(it) > 0.985f }
        val clipPct = if (x.isEmpty()) 0.0 else 100.0 * clipped / x.size
        var score = 100
        val tips = ArrayList<String>()
        when {
            speechSec < 10 -> { score -= 40; tips += "Too short: record at least 30 seconds of speech (1-2 minutes is ideal)." }
            speechSec < 30 -> { score -= 15; tips += "Add more speech: 1-2 minutes gives a much more accurate voice." }
        }
        when {
            snr < 15 -> { score -= 30; tips += "Lots of background noise. Record in a quiet room, away from fans/AC." }
            snr < 25 -> { score -= 12; tips += "Some background noise. Cleaning will help; a quieter room is better." }
        }
        if (clipPct > 0.05) { score -= 20; tips += "Audio is distorted (too loud). Keep the phone ~15 cm away and speak normally." }
        if (v.speechDb < -38) { score -= 10; tips += "Voice is very quiet. Move closer to the microphone." }
        if (tips.isEmpty()) tips += "Great sample! Clear speech with low noise."
        tips += "Tip: speak naturally with varied sentences - questions, excitement, normal talk."
        return QualityReport(score.coerceIn(0, 100), a.durationSec, speechSec, snr, peak, clipPct, tips)
    }
}
