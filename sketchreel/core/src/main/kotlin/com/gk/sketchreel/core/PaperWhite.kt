package com.gk.sketchreel.core

/** AI images often come on cream or light grey paper; shift that to true white so no box shows around the drawing. */
object PaperWhite {
    fun apply(px: IntArray, w: Int, h: Int) {
        val hist = Array(3) { IntArray(256) }
        var n = 0
        fun add(i: Int) { for (c in 0..2) hist[c][px[i] shr (16 - 8 * c) and 255]++; n++ }
        for (x in 0 until w) { add(x); add((h - 1) * w + x) }
        for (y in 0 until h) { add(y * w); add(y * w + w - 1) }
        val paper = IntArray(3) { c ->
            var acc = 0; var v = 0
            while (v < 255) { acc += hist[c][v]; if (acc * 2 >= n) break; v++ }
            v
        }
        if (paper.any { it < 215 } || paper.all { it >= 254 }) return
        val lut = Array(3) { c -> IntArray(256) { minOf(255, (it * 255 + paper[c] / 2) / paper[c]) } }
        for (i in px.indices) {
            val p = px[i]
            px[i] = (255 shl 24) or (lut[0][p shr 16 and 255] shl 16) or (lut[1][p shr 8 and 255] shl 8) or lut[2][p and 255]
        }
    }
}
