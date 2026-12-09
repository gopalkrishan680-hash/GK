package com.gk.voicetwin.dsp

import kotlin.math.abs
import kotlin.math.exp

/** Adds background music under the voice with automatic "ducking" (music dips while you speak). */
object MusicMixer {
    fun mix(voice: FloatArray, music: FloatArray, sr: Int, musicDb: Double, duckDb: Double, introSec: Double = 0.0): FloatArray {
        if (music.isEmpty()) return voice.copyOf()
        val intro = (introSec * sr).toInt()
        val n = voice.size + intro
        val m = FloatArray(n) { music[it % music.size] }           // loop music to length
        Dynamics.normalize(m, sr, -20.0, -3.0)
        val base = Dynamics.dbToLin(musicDb).toFloat()
        val duck = Dynamics.dbToLin(-abs(duckDb)).toFloat()
        val att = exp(-1.0 / (0.05 * sr)).toFloat(); val rel = exp(-1.0 / (0.6 * sr)).toFloat()
        var env = 0f; var g = 1f
        val out = FloatArray(n)
        val fade = minOf(n / 4, sr * 2)
        for (i in 0 until n) {
            val v = if (i >= intro) voice[i - intro] else 0f
            env = maxOf(abs(v), env * 0.9995f)
            val target = if (env > 0.02f) duck else 1f
            g = if (target < g) att * g + (1 - att) * target else rel * g + (1 - rel) * target
            var fm = 1f
            if (i < fade) fm = i.toFloat() / fade
            if (i > n - fade) fm = minOf(fm, (n - i).toFloat() / fade)
            out[i] = v + m[i] * base * g * fm
        }
        Dynamics.limit(out, sr, -1.0)
        return out
    }
}
