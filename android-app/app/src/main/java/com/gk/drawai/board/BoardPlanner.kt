package com.gk.drawai.board

import com.gk.drawai.model.BoardMode
import com.gk.drawai.model.BoardTransition
import com.gk.drawai.model.Project
import com.gk.drawai.model.TextAnim
import com.gk.drawai.model.VisualAnim
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

/** Rectangle in board space, 0..1 on both axes. */
data class NRect(val x: Float, val y: Float, val w: Float, val h: Float) {
    val cx get() = x + w / 2
    val cy get() = y + h / 2
    val right get() = x + w
    val bottom get() = y + h

    fun overlaps(o: NRect, gap: Float) =
        x < o.right + gap && o.x < right + gap && y < o.bottom + gap && o.y < bottom + gap

    companion object {
        val FULL = NRect(0f, 0f, 1f, 1f)
        fun lerp(a: NRect, b: NRect, t: Float) = NRect(
            a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.w + (b.w - a.w) * t, a.h + (b.h - a.h) * t
        )
    }
}

/** On-screen text that belongs to a visual. */
data class TextItem(
    /** What is shown (may be translated). */
    val text: String,
    val rect: NRect,
    val anim: TextAnim,     // never AUTO here
    val color: Int,
    val font: Int,          // index into the text painter's fonts
    val rotation: Float,
    val underline: Boolean,
    /** Draw on a paper "sticker" (full-screen images) instead of straight on the board. */
    val sticker: Boolean,
    /** The words as spoken in the script: used to time the text with the voice. */
    val source: String = text,
    /** Marker mark on a key point: 0 none, 1 circle around the text, 2 arrow to the visual, 3 box. */
    val emphasis: Int = 0,
)

/** One visual on a board. */
data class BoardItem(
    val scene: Int,
    val rect: NRect,
    val rotation: Float,
    val anim: VisualAnim,       // never AUTO here
    val slideFrom: Int,         // 0 left, 1 top, 2 right, 3 bottom
    /** For MORPH: index (in this board's items) of the visual it turns into this one; -1 = previous board's last visual. */
    val morphFrom: Int = -2,
    val text: TextItem? = null,
)

data class BoardSpec(
    val index: Int,
    val first: Int,
    val last: Int,
    val items: List<BoardItem>,
    val transition: BoardTransition, // how this board comes in (never AUTO)
    /** Camera frame for each item (board space, board aspect). */
    val focus: List<NRect>,
)

/**
 * Plans the boards like a whiteboard-animation tool:
 *  - how many visuals each board gets (follows the script: new paragraph → new board,
 *    long talk → new board, otherwise a random 1..max), so boards differ,
 *  - where each visual goes: free placement with varied sizes, slight tilt, never overlapping,
 *    in a varied reading flow — every board looks different,
 *  - entrance animation per visual and the transition between boards.
 * Everything comes from the project seed, so preview and export are identical,
 * and "Shuffle layouts" gives a completely new set.
 */
object BoardPlanner {

    fun plan(p: Project, boardAspect: Float): List<BoardSpec> {
        if (p.scenes.isEmpty()) return emptyList()
        val sources = TextPicker.plan(p)
        val texts = Array(sources.size) { i -> sources[i]?.let { TextPicker.display(p, i, it) } }
        val strong = TextPicker.strong(p)
        val chalk = p.boardTheme.dark
        return planShown(p, boardAspect, texts).map { b ->
            b.copy(items = b.items.map { item ->
                val t = item.text ?: return@map item
                val r = Random(p.layoutSeed * 7 + item.scene * 131L)
                val emphasis = when {
                    !p.emphasis || !strong.getOrElse(item.scene) { false } -> 0
                    p.boardMode == BoardMode.SINGLE -> if (r.nextBoolean()) 1 else 3
                    else -> listOf(1, 2, 2, 3)[r.nextInt(4)]
                }
                item.copy(text = t.copy(
                    source = sources[item.scene] ?: t.text,
                    emphasis = emphasis,
                    color = if (chalk) chalkOf(t.color) else t.color,
                    // a box or circle replaces the underline, so the mark stays clean
                    underline = t.underline && emphasis == 0,
                ))
            })
        }
    }

    /** Chalk colours for a dark board. */
    private fun chalkOf(c: Int): Int = when (c) {
        INKS[0] -> 0xFFF4F1E8.toInt()          // black ink → white chalk
        INKS[1] -> 0xFFFF9A8B.toInt()          // red → pink chalk
        INKS[2] -> 0xFF9AD3FF.toInt()          // blue → light blue
        INKS[3] -> 0xFFA8E6A1.toInt()          // green
        INKS[4] -> 0xFFFFD27A.toInt()          // orange → yellow chalk
        else -> 0xFFD9B8FF.toInt()             // purple → lilac
    }

    private fun planShown(p: Project, boardAspect: Float, texts: Array<String?>): List<BoardSpec> {
        if (p.boardMode == BoardMode.SINGLE) return singlePlan(p, texts)
        val rnd = Random(p.layoutSeed)
        val groups = group(p, rnd)
        return groups.mapIndexed { bi, range ->
            val items = layout(p, range, boardAspect, Random(p.layoutSeed * 31 + bi * 7919L), bi, texts)
            val transition = when {
                bi == 0 -> BoardTransition.CUT
                items.first().anim == VisualAnim.MORPH -> BoardTransition.MORPH
                p.boardTransition == BoardTransition.AUTO ->
                    listOf(BoardTransition.SLIDE, BoardTransition.FADE, BoardTransition.ZOOM, BoardTransition.SLIDE)[rnd.nextInt(4)]
                p.boardTransition == BoardTransition.MORPH -> BoardTransition.FADE // no morph visual: fall back
                else -> p.boardTransition
            }
            BoardSpec(bi, range.first, range.last, items, transition, items.map { focusFor(it.text?.let { t -> union(it.rect, t.rect) } ?: it.rect, boardAspect, items.size, p.showCaptions) })
        }
    }

    private fun singlePlan(p: Project, texts: Array<String?>): List<BoardSpec> {
        val rnd = Random(p.layoutSeed)
        // balance mode: a bigger text sticker for a bigger text share (0.16 high at the classic size)
        val sh = textShare(p)?.let { (0.08f + it * 0.32f).coerceIn(0.1f, 0.28f) } ?: 0.16f
        val spots = listOf(NRect(0.1f, 0.05f, 0.8f, sh), NRect(0.04f, 0.05f, 0.56f, sh), NRect(0.4f, 0.05f, 0.56f, sh))
        return p.scenes.indices.map { i ->
            val t = when (p.boardTransition) {
                BoardTransition.AUTO -> if (i == 0) BoardTransition.CUT else listOf(BoardTransition.SLIDE, BoardTransition.FADE, BoardTransition.ZOOM)[rnd.nextInt(3)]
                BoardTransition.MORPH -> BoardTransition.FADE
                else -> if (i == 0) BoardTransition.CUT else p.boardTransition
            }
            val anim = when (val a = p.scenes[i].anim) { VisualAnim.AUTO, VisualAnim.MORPH -> VisualAnim.DRAW; else -> a }
            val text = texts.getOrNull(i)?.let { textItem(p, i, it, spots[rnd.nextInt(spots.size)], rnd, sticker = true) }
            BoardSpec(i, i, i, listOf(BoardItem(i, NRect.FULL, 0f, anim, 0, text = text)), t, listOf(NRect.FULL))
        }
    }

    // ---------------- grouping ----------------

    private fun norm(s: String) = s.trim().lowercase().replace(Regex("\\s+"), " ")

    /** First sentence of every script paragraph (new paragraph = new board). */
    private fun paragraphStarts(script: String): Set<String> =
        script.replace("\r", "").split("\n").map { it.trim() }.filter { it.isNotEmpty() }
            .mapNotNull { para -> com.gk.drawai.timing.Timing.splitSentences(para).firstOrNull()?.let(::norm) }
            .toSet()

    private fun pickTarget(rnd: Random, max: Int): Int {
        val weights = floatArrayOf(0.5f, 1.1f, 1.4f, 1.2f, 0.8f, 0.5f).take(max)
        var r = rnd.nextFloat() * weights.sum()
        weights.forEachIndexed { i, w -> r -= w; if (r <= 0) return i + 1 }
        return max
    }

    fun group(p: Project, rnd: Random): List<IntRange> {
        val scenes = p.scenes
        val maxPer = p.maxPerBoard.coerceIn(1, 6)
        val paras = paragraphStarts(p.script)
        val paraCount = p.script.replace("\r", "").split("\n").count { it.isNotBlank() }
        val useParas = paraCount in 2 until scenes.size // paragraphs only help if there are several
        val out = ArrayList<IntRange>()
        var start = 0
        var target = pickTarget(rnd, maxPer)
        for (i in 1 until scenes.size) {
            val count = i - start
            val dur = scenes[i].startMs - scenes[start].startMs
            val s = scenes[i]
            val isPara = useParas && paras.any { norm(s.text).startsWith(it) }
            val breakNow = when (s.boardBreak) {
                1 -> true
                -1 -> count >= 8 // hard safety limit
                else -> count >= maxPer || count >= target || dur >= 30_000 || (isPara && count >= 1)
            }
            if (breakNow) {
                out.add(start until i)
                start = i
                target = pickTarget(rnd, maxPer)
            }
        }
        out.add(start until scenes.size)
        return out
    }

    // ---------------- layout ----------------

    private enum class Flow { ROWS, COLUMNS, CLOCKWISE, DIAGONAL, CENTER_OUT, ZIGZAG }

    fun layout(p: Project, range: IntRange, aspect: Float, rnd: Random, boardIndex: Int, texts: Array<String?> = arrayOfNulls(p.scenes.size)): List<BoardItem> {
        val n = range.count()
        val top = 0.05f
        val bottom = if (p.showCaptions) 0.80f else 0.95f
        val left = 0.04f
        val right = 0.96f
        val regionW = right - left
        val regionH = bottom - top

        // Sizes (as squares in pixel space): one "hero" sometimes, the rest varied
        val textCount = range.count { texts.getOrNull(it) != null }
        val share = textShare(p)
        val coverage = when (n) { 1 -> 0.62f; 2 -> 0.60f; 3 -> 0.58f; else -> 0.55f } * (0.9f + rnd.nextFloat() * 0.2f) *
            (if (share != null) 1f else 1f - 0.15f * textCount / (n + textCount).toFloat())
        val regionAreaPx = regionW * aspect * regionH // in units of H^2
        val weights = FloatArray(n) { 0.75f + rnd.nextFloat() * 0.5f }
        if (n >= 3 && rnd.nextFloat() < 0.5f) weights[rnd.nextInt(n)] *= 1.7f
        val wsum = weights.sum()
        // balance mode: a visual with a text gives the text its share of the space (60:40 → the visual keeps 60 %)
        if (share != null) range.forEachIndexed { k, si -> if (texts.getOrNull(si) != null) weights[k] *= 1f - share }

        var rects: List<NRect>? = null
        var shrink = 1f
        while (rects == null) {
            val sizes = weights.mapIndexed { k, w ->
                val side = sqrt(regionAreaPx * coverage * w / wsum) * shrink   // in units of H
                var maxSide = min(regionH * 0.95f, regionW * aspect * 0.95f)
                // balance mode: a visual with a text also gives up its share when it is as big as the board
                if (share != null && texts.getOrNull(range.first + k) != null) maxSide *= sqrt(1f - share)
                min(side, maxSide)
            }
            rects = place(sizes, aspect, left, top, right, bottom, rnd)
            shrink *= 0.9f
            if (shrink < 0.3f && rects == null) rects = sizes.mapIndexed { i, s -> fallbackRect(i, n, s, aspect, left, top, regionW, regionH) }
        }

        // Order the spots in a reading flow (varies per board) and give them to scenes in order
        val flow = Flow.entries[rnd.nextInt(Flow.entries.size)]
        val ordered = sortByFlow(rects, flow, rnd)

        val items = ArrayList<BoardItem>()
        range.forEachIndexed { k, si ->
            val scene = p.scenes[si]
            val anim = when (scene.anim) {
                VisualAnim.AUTO -> {
                    // Now and then a new board starts by morphing the last visual into the first one
                    val morphChance = when (p.boardTransition) { BoardTransition.MORPH -> 1f; BoardTransition.AUTO -> 0.12f; else -> 0f }
                    if (k == 0 && boardIndex > 0 && rnd.nextFloat() < morphChance) VisualAnim.MORPH else autoAnim(rnd, k, scene.durationMs)
                }
                VisualAnim.MORPH -> VisualAnim.MORPH
                else -> scene.anim
            }
            val morphFrom = if (anim == VisualAnim.MORPH) (if (k == 0) (if (boardIndex == 0) -2 else -1) else k - 1) else -2
            val finalAnim = if (anim == VisualAnim.MORPH && morphFrom == -2) VisualAnim.DRAW else anim
            val rot = if (rnd.nextFloat() < 0.45f) (rnd.nextFloat() - 0.5f) * 10f else 0f
            // Slide in from the nearest board edge
            val r = ordered[k]
            val dists = floatArrayOf(r.cx, r.cy, 1 - r.cx, 1 - r.cy)
            val from = dists.indices.minBy { dists[it] }
            items.add(BoardItem(si, r, if (n == 1) rot / 2 else rot, finalAnim, from, morphFrom))
        }
        // Texts go into free space next to their visual
        val taken = ArrayList<NRect>(ordered)
        return items.map { item ->
            val t = texts.getOrNull(item.scene) ?: return@map item
            val area = share?.let { s -> item.rect.w * item.rect.h * s / (1f - s) }
            // balance mode: when the big text box finds no room, it still gets the classic size, never dropped
            val box = placeText(t, item.rect, taken, aspect, left, top, right, bottom, rnd, area)
                ?: (if (area != null) placeText(t, item.rect, taken, aspect, left, top, right, bottom, rnd) else null)
                ?: return@map item
            taken.add(box)
            item.copy(text = textItem(p, item.scene, t, box, rnd, sticker = false))
        }.let { fillRegion(it, left, top, right, bottom) }
    }

    /** Drawing is the heart of the video: long lines are always drawn, short ones sometimes pop/slide/fade. */
    private fun autoAnim(rnd: Random, k: Int, durMs: Long): VisualAnim {
        val r = rnd.nextFloat()
        if (k == 0 || durMs >= 3500 || r < 0.55f) return VisualAnim.DRAW
        return when {
            r < 0.62f -> VisualAnim.DRAW
            r < 0.76f -> VisualAnim.POP
            r < 0.88f -> VisualAnim.SLIDE
            else -> VisualAnim.FADE
        }
    }

    /** Random non-overlapping placement, biggest first, preferring spread-out spots. */
    private fun place(sizes: List<Float>, aspect: Float, left: Float, top: Float, right: Float, bottom: Float, rnd: Random): List<NRect>? {
        val order = sizes.indices.sortedByDescending { sizes[it] }
        val placed = arrayOfNulls<NRect>(sizes.size)
        val gap = 0.025f
        for (i in order) {
            val w = sizes[i] / aspect
            val h = sizes[i]
            if (w > right - left || h > bottom - top) return null
            var best: NRect? = null
            var bestScore = -1f
            repeat(260) {
                val x = left + rnd.nextFloat() * (right - left - w)
                val y = top + rnd.nextFloat() * (bottom - top - h)
                val c = NRect(x, y, w, h)
                if (placed.any { it != null && it.overlaps(c, gap) }) return@repeat
                var minD = 2f
                placed.forEach { o -> if (o != null) minD = min(minD, dist(o, c, aspect)) }
                // spread out, but keep some randomness so layouts differ
                val edge = min(min(c.x - left, right - c.right), min(c.y - top, bottom - c.bottom))
                val score = minD + rnd.nextFloat() * 0.35f + edge * 0.3f
                if (score > bestScore) { bestScore = score; best = c }
            }
            placed[i] = best ?: return null
        }
        return placed.map { it!! }
    }

    private fun dist(a: NRect, b: NRect, aspect: Float): Float {
        val dx = (a.cx - b.cx) * aspect
        val dy = a.cy - b.cy
        return sqrt(dx * dx + dy * dy)
    }

    private fun fallbackRect(i: Int, n: Int, side: Float, aspect: Float, left: Float, top: Float, rw: Float, rh: Float): NRect {
        val cols = kotlin.math.ceil(sqrt(n.toDouble())).toInt()
        val rows = (n + cols - 1) / cols
        val cw = rw / cols
        val ch = rh / rows
        val w = min(side / aspect, cw * 0.9f)
        val h = min(side, ch * 0.9f)
        val c = i % cols
        val r = i / cols
        return NRect(left + c * cw + (cw - w) / 2, top + r * ch + (ch - h) / 2, w, h)
    }

    private fun sortByFlow(rects: List<NRect>, flow: Flow, rnd: Random): List<NRect> = when (flow) {
        Flow.ROWS -> rects.sortedBy { (it.cy * 3).toInt() * 10 + it.cx }
        Flow.COLUMNS -> rects.sortedBy { (it.cx * 3).toInt() * 10 + it.cy }
        Flow.DIAGONAL -> rects.sortedBy { it.cx + it.cy }
        Flow.CLOCKWISE -> {
            val start = rnd.nextFloat() * 6.28f
            rects.sortedBy { ((atan2(it.cy - 0.45f, it.cx - 0.5f) - start + 12.566f) % 6.283f) }
        }
        Flow.CENTER_OUT -> rects.sortedBy { abs(it.cx - 0.5f) + abs(it.cy - 0.45f) }
        Flow.ZIGZAG -> rects.sortedBy { r ->
            val row = (r.cy * 2.5f).toInt()
            row * 10 + if (row % 2 == 0) r.cx else 1 - r.cx
        }
    }

    // ---------------- text ----------------

    private val INKS = longArrayOf(0xFF222226, 0xFFD63031, 0xFF0984E3, 0xFF00A050, 0xFFE67E22, 0xFF6C3483, 0xFF222226)
        .map { it.toInt() }

    private fun textItem(p: Project, scene: Int, text: String, rect: NRect, rnd: Random, sticker: Boolean): TextItem {
        val own = p.scenes[scene].textAnim
        val anim = when {
            own != TextAnim.AUTO -> own
            p.textAnim != TextAnim.AUTO -> p.textAnim
            else -> {
                val pool = TextAnim.entries.filter { it != TextAnim.AUTO }
                pool[rnd.nextInt(pool.size)]
            }
        }
        return TextItem(
            text = text, rect = rect, anim = anim,
            color = INKS[rnd.nextInt(INKS.size)], font = rnd.nextInt(4),
            rotation = if (rnd.nextFloat() < 0.4f) (rnd.nextFloat() - 0.5f) * 6f else 0f,
            underline = anim != TextAnim.HIGHLIGHT && rnd.nextFloat() < 0.35f, sticker = sticker,
        )
    }

    /** Balance mode: the texts' share of the space (0.1..0.6), or null for the classic sizes. */
    fun textShare(p: Project): Float? = if (p.textBalance) p.textShare.coerceIn(10, 60) / 100f else null

    /**
     * Text box (board space) that covers about [area] of the board: one line when it fits, else two.
     * Letters never get huge on a short text, nor tiny on a long one.
     */
    fun textSizeFor(text: String, area: Float, aspect: Float, maxW: Float): Pair<Float, Float> {
        val chars = text.length.coerceAtLeast(3)
        fun box(lines: Int): Pair<Float, Float> {
            val perLine = kotlin.math.ceil(chars / lines.toFloat())
            val c = perLine * 0.5f / aspect            // width per unit of line height
            val line = sqrt(area / (c * 1.1f * lines)).coerceIn(0.07f, 0.24f)
            return (c * line + 0.03f) to line * 1.1f * lines
        }
        val one = box(1)
        val (w, h) = if (one.first <= maxW * 0.85f && chars <= 22) one else box(2)
        return if (w > maxW) maxW to h * maxW / w else w to h
    }

    /** Size of a text box (board space) for [text]: one line if it fits, else two. */
    fun textSize(text: String, aspect: Float, rnd: Random): Pair<Float, Float> {
        var h = 0.11f + rnd.nextFloat() * 0.04f
        var w = text.length * 0.43f * h / aspect + 0.03f
        if (w > 0.6f) { w = (w / 2f * 1.15f).coerceAtMost(0.62f); h *= 1.75f }
        return w.coerceIn(0.14f, 0.62f) to h
    }

    private fun placeText(
        text: String, near: NRect, taken: List<NRect>, aspect: Float,
        left: Float, top: Float, right: Float, bottom: Float, rnd: Random, area: Float? = null,
    ): NRect? {
        var (w, h) = if (area != null) textSizeFor(text, area, aspect, (right - left) * 0.9f) else textSize(text, aspect, rnd)
        // text never outgrows its picture
        val cap = near.h * (if (area != null) 0.9f else 0.42f)
        if (h > cap) { w *= cap / h; h = cap }
        repeat(if (area != null) 6 else 3) {
            // the box as it is, or narrower and taller (the text goes on two lines) when there is no room for it
            for ((bw, bh) in listOf(w to h, w * 0.55f to h * 1.8f)) {
                var best: NRect? = null
                var bestScore = -99f
                if (bw <= right - left && bh <= bottom - top) repeat(300) {
                    val c = NRect(left + rnd.nextFloat() * (right - left - bw), top + rnd.nextFloat() * (bottom - top - bh), bw, bh)
                    if (taken.any { it.overlaps(c, 0.012f) }) return@repeat
                    val score = -dist(c, near, aspect) + rnd.nextFloat() * 0.12f
                    if (score > bestScore) { bestScore = score; best = c }
                }
                if (best != null) return best
            }
            val k = if (area != null) 0.9f else 0.78f
            w *= k; h *= k
        }
        return null
    }

    /**
     * Scales the whole arrangement up (about its centre) so it uses the free board space,
     * then keeps it inside the region. Uniform scaling keeps every gap, so nothing starts to overlap.
     */
    private fun fillRegion(items: List<BoardItem>, left: Float, top: Float, right: Float, bottom: Float): List<BoardItem> {
        val rects = items.flatMap { listOfNotNull(it.rect, it.text?.rect) }
        if (rects.isEmpty()) return items
        val bx0 = rects.minOf { it.x }; val by0 = rects.minOf { it.y }
        val bx1 = rects.maxOf { it.right }; val by1 = rects.maxOf { it.bottom }
        val f = min(min((right - left) / (bx1 - bx0), (bottom - top) / (by1 - by0)), 1.45f) * 0.998f
        if (f <= 1.01f) return items
        val cx = (bx0 + bx1) / 2
        val cy = (by0 + by1) / 2
        val nw = (bx1 - bx0) * f
        val nh = (by1 - by0) * f
        // keep the new box inside the region
        val dx = ((cx - nw / 2).coerceIn(left, max(left, right - nw))) - (cx - nw / 2)
        val dy = ((cy - nh / 2).coerceIn(top, max(top, bottom - nh))) - (cy - nh / 2)
        fun t(r: NRect) = NRect(cx + (r.x - cx) * f + dx, cy + (r.y - cy) * f + dy, r.w * f, r.h * f)
        return items.map { it.copy(rect = t(it.rect), text = it.text?.let { tx -> tx.copy(rect = t(tx.rect)) }) }
    }

    fun union(a: NRect, b: NRect): NRect {
        val x = min(a.x, b.x)
        val y = min(a.y, b.y)
        return NRect(x, y, max(a.right, b.right) - x, max(a.bottom, b.bottom) - y)
    }

    // ---------------- camera ----------------

    /** Camera frame around a visual: some context around it, never closer than ~55% of the board. */
    fun focusFor(r: NRect, aspect: Float, itemsOnBoard: Int, captions: Boolean = false): NRect {
        val minW = if (itemsOnBoard == 1) 0.82f else 0.58f
        var w = max(r.w * 1.9f, minW)
        var h = w // same fraction keeps board aspect
        val needH = r.h * 1.9f
        if (needH > h) { h = needH; w = h }
        w = min(w, 1f); h = min(h, 1f)
        val x = (r.cx - w / 2).coerceIn(0f, 1f - w)
        // with captions the visual sits a bit higher on screen, clear of the subtitle bar
        val y = (r.cy - h * (if (captions) 0.42f else 0.5f)).coerceIn(0f, 1f - h)
        return NRect(x, y, w, h)
    }

    /** Rough number of different layouts the planner can make (for the UI). */
    fun combinationsHint(): String = "1,00,000+"

    /** Smoothstep easing. */
    fun ease(t: Float): Float { val x = t.coerceIn(0f, 1f); return x * x * (3 - 2 * x) }

    /** Ease-out with a small overshoot (for pop). */
    fun backOut(t: Float): Float { val x = t.coerceIn(0f, 1f) - 1f; val s = 1.9f; return 1f + x * x * ((s + 1) * x + s) }
}
