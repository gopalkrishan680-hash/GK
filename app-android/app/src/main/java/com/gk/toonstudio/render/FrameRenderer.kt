package com.gk.toonstudio.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import com.gk.toonstudio.model.CharacterSpec
import com.gk.toonstudio.model.Chart
import com.gk.toonstudio.model.Lang
import com.gk.toonstudio.model.Line
import com.gk.toonstudio.model.OnScreen
import com.gk.toonstudio.model.Scene
import com.gk.toonstudio.model.Tri
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Timeline ke kisi bhi samay (t) ka poora frame banata hai.
 * Preview aur MP4 export dono isi ko use karte hain, isliye dono ek jaise dikhte hain.
 */
class FrameRenderer(val tl: Timeline, val st: RenderSettings) {
    private val rig = CharacterRig()
    private val w = st.width.toFloat()
    private val h = st.height.toFloat()
    private val portrait = st.portrait
    private val groundY = if (portrait) h * 0.66f else h * 0.80f
    private val unit = min(w, h)

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
    private val txtStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND
    }
    private val emoji = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val path = Path()

    // camera ki smooth chaal ke liye
    private data class Cam(val zoom: Float, val fx: Float, val fy: Float)

    fun draw(c: Canvas, t: Float) {
        c.save()
        c.clipRect(0f, 0f, w, h)
        when {
            t < tl.titleEnd -> drawTitle(c, t)
            t >= tl.outroStart && st.outro -> drawOutro(c, t - tl.outroStart)
            else -> {
                val slot = tl.sceneAt(t)
                if (slot != null) {
                    if (t < slot.bodyStart) drawCard(c, slot, t - slot.start)
                    else drawScene(c, slot, t)
                } else Backgrounds.draw(c, "pink_hills", w, h, groundY, t)
            }
        }
        drawTransition(c, t)
        if (st.watermark && st.channelName.isNotBlank()) {
            txt.textSize = unit * 0.03f; txt.color = Color.argb(150, 255, 255, 255)
            txt.textAlign = Paint.Align.RIGHT
            c.drawText(st.channelName, w - unit * 0.03f, unit * 0.05f, txt)
            txt.textAlign = Paint.Align.CENTER
        }
        c.restore()
    }

    // ------------------------------------------------------------ scene layout
    private class Actor(val spec: CharacterSpec, val x: Float, val appear: Float, val order: Int)

    private val layoutCache = HashMap<Int, List<Actor>>()

    private fun actorsFor(slot: SceneSlot): List<Actor> = layoutCache.getOrPut(slot.index) {
        val sc = tl.plan.scenes[slot.index]
        val ids = LinkedHashMap<String, Float>()
        for (id in sc.cast) if (tl.chars[id]?.invisible == false) ids[id] = slot.bodyStart
        slot.lines.forEach { ls ->
            val ln = sc.lines[ls.index]
            val sp = tl.chars[ln.who]
            if (sp != null && !sp.invisible && ln.who !in ids) ids[ln.who] = ls.start - 0.25f
        }
        val list = ids.keys.toList()
        val n = list.size
        val hasChart = sc.chart != null && !portrait
        val left = if (hasChart) w * 0.06f else w * 0.08f
        val right = if (hasChart) w * 0.48f else w * 0.92f
        list.mapIndexed { i, id ->
            val x = if (n == 1) (left + right) / 2 else left + (right - left) * (i + 0.5f) / n
            Actor(tl.chars[id]!!, x, ids[id]!!, i)
        }
    }

    private fun charScale(n: Int, hasChart: Boolean): Float {
        val targetH = if (portrait) w * 0.46f else h * 0.44f
        var s = targetH / 112f
        val span = (if (hasChart) w * 0.42f else w * 0.84f) / max(1, n)
        s = min(s, span / (if (portrait) 88f else 108f))
        return s
    }

    private fun currentLine(slot: SceneSlot, t: Float): LineSlot? {
        var cur: LineSlot? = null
        for (l in slot.lines) { if (t >= l.start) cur = l else break }
        return cur
    }

    private fun drawScene(c: Canvas, slot: SceneSlot, t: Float) {
        val sc = tl.plan.scenes[slot.index]
        val actors = actorsFor(slot)
        val hasChart = sc.chart != null
        val s = charScale(actors.size, hasChart && !portrait)
        val cur = currentLine(slot, t)
        val line: Line? = cur?.let { sc.lines[it.index] }
        val speaking = cur != null && t <= cur.end
        val speaker = actors.firstOrNull { it.spec.id == line?.who }

        // ---- camera
        val cam = cameraFor(slot, sc, actors, t, s)
        val drift = 1f + 0.015f * sin(t * 0.35f)
        c.save()
        // background thoda kam zoom hota hai (parallax)
        val bz = 1f + (cam.zoom - 1f) * 0.45f
        c.translate(w / 2, h / 2); c.scale(bz * drift, bz * drift); c.translate(-w / 2 - (cam.fx - w / 2) * 0.4f * (bz - 1f), -h / 2 - (cam.fy - h / 2) * 0.4f * (bz - 1f))
        Backgrounds.draw(c, sc.bg, w, h, groundY, t)
        c.restore()

        c.save()
        val z = cam.zoom * drift
        c.translate(w / 2, h / 2); c.scale(z, z); c.translate(-cam.fx, -cam.fy)

        // ---- characters
        val emo = currentEmotions(slot, sc, t)
        for (a in actors) {
            val since = t - a.appear
            if (since < 0f) continue
            val isSp = speaker === a && speaking
            val tgt = actors.firstOrNull { it.spec.id == line?.target }
            val lookAt = when {
                isSp && tgt != null -> tgt.x
                isSp -> a.x
                speaker != null -> speaker.x
                else -> a.x
            }
            val ldx = ((lookAt - a.x) / (w * 0.25f)).coerceIn(-1f, 1f)
            val action = if (isSp) line!!.action else "idle"
            val actT = if (cur != null) t - cur.start else 0f
            val blinkPh = (t + a.order * 1.7f) % (3.1f + a.order * 0.37f)
            val blink = if (blinkPh < 0.14f) Ease.hump(blinkPh / 0.14f) else 0f
            val talk = if (isSp) (cur?.clip?.level(t - cur.start) ?: fakeTalk(t)) else 0f
            val pose = Pose(
                x = a.x, groundY = groundY, scale = s, t = t,
                emotion = emo[a.spec.id] ?: "happy",
                talk = talk, lookX = ldx, lookY = 0f, blink = blink,
                action = action, actionT = actT,
                targetDir = if (tgt != null) (if (tgt.x >= a.x) 1f else -1f) else 1f,
                prop = if (isSp) line?.prop else null,
                popIn = (since / 0.45f).coerceIn(0f, 1f),
                speaking = isSp, seed = a.order + slot.index * 3,
            )
            rig.draw(c, a.spec, pose)
        }
        // ---- effects (speaker ke sar ke paas)
        if (line != null && cur != null && speaker != null && !line.fx.isNullOrBlank()) {
            val head = rig.headTop(speaker.spec, Pose(speaker.x, groundY, s, t))
            drawFx(c, line.fx!!, head.first, head.second, s, t - cur.start, t)
        }
        // ---- labels (character ke upar)
        if (st.onScreenOn) for ((i, os) in sc.onScreen.withIndex()) {
            if (os.style != "label") continue
            val a = actors.firstOrNull { it.spec.id == os.on } ?: continue
            val vis = osVisibility(slot, os, t) ?: continue
            val head = rig.headTop(a.spec, Pose(a.x, groundY, s, t))
            drawLabel(c, os, head.first, head.second - unit * 0.05f, vis, i)
        }
        c.restore()

        // ---- chart (screen space)
        if (hasChart) drawChart(c, slot, sc.chart!!, t)

        // ---- on-screen text
        if (st.onScreenOn) for ((i, os) in sc.onScreen.withIndex()) {
            if (os.style == "label") continue
            val vis = osVisibility(slot, os, t) ?: continue
            drawOnScreen(c, os, vis, i, Backgrounds.accent(sc.bg))
        }

        // ---- captions
        if (st.captionsOn && cur != null && t <= cur.end + Timeline.GAP * 0.9f && line != null) {
            val text = line.cap.get(st.captionLang).ifBlank { line.say }
            drawCaption(c, text, (t - cur.start) / max(0.1f, cur.dur), speaker?.spec ?: tl.chars[line.who])
        }
    }

    private fun fakeTalk(t: Float) = (0.5f + 0.5f * sin(t * 17f)) * (0.6f + 0.4f * sin(t * 5.3f))

    private fun currentEmotions(slot: SceneSlot, sc: Scene, t: Float): Map<String, String> {
        val m = HashMap<String, String>()
        for (ls in slot.lines) {
            if (ls.start > t) break
            val ln = sc.lines[ls.index]
            m[ln.who] = ln.emotion
            // reaction sirf us line ke dauran
            if (t <= ls.end + Timeline.GAP) for ((k, v) in ln.reactions) m[k] = v
        }
        return m
    }

    private val strong = setOf("shocked", "angry", "excited", "laughing", "crying", "scared", "love", "disgusted")

    private fun shotFor(sc: Scene, ls: LineSlot?, actors: List<Actor>): Boolean {
        if (ls == null || actors.size < 2 || sc.chart != null) return false
        val ln = sc.lines[ls.index]
        if (actors.none { it.spec.id == ln.who }) return false
        return when (ln.shot) {
            "close" -> true
            "wide" -> false
            else -> ln.emotion in strong || (ls.index % 4 == 2)
        }
    }

    private fun cameraFor(slot: SceneSlot, sc: Scene, actors: List<Actor>, t: Float, s: Float): Cam {
        val wide = Cam(1f, w / 2, h / 2)
        fun camOf(ls: LineSlot?): Cam {
            if (!shotFor(sc, ls, actors)) return wide
            val a = actors.first { it.spec.id == sc.lines[ls!!.index].who }
            val ch = rig.heightUnits(a.spec) * s * a.spec.scale
            val z = if (portrait) 1.35f else 1.55f
            // character ko frame ke beech mein rakho
            val fy = groundY - ch * 0.55f
            val fx = a.x.coerceIn(w / (2 * z), w - w / (2 * z))
            return Cam(z, fx, fy.coerceIn(h / (2 * z), h - h / (2 * z)))
        }
        val cur = currentLine(slot, t)
        val now = camOf(cur)
        if (cur == null) return now
        val prev = slot.lines.getOrNull(slot.lines.indexOf(cur) - 1)
        val before = camOf(prev)
        val k = Ease.inOutSine(((t - cur.start) / 0.4f).coerceIn(0f, 1f))
        return Cam(Ease.lerp(before.zoom, now.zoom, k), Ease.lerp(before.fx, now.fx, k), Ease.lerp(before.fy, now.fy, k))
    }

    /** null = abhi nahi dikhna; warna 0..1 (appear progress) + umar seconds */
    private fun osVisibility(slot: SceneSlot, os: OnScreen, t: Float): Pair<Float, Float>? {
        val startLine = slot.lines.getOrNull(os.atLine.coerceAtLeast(0)) ?: slot.lines.firstOrNull()
        val start = startLine?.start ?: slot.bodyStart
        val end = if (os.forLines != null) {
            slot.lines.getOrNull(os.atLine + os.forLines - 1)?.end ?: slot.end
        } else slot.end - 0.25f
        if (t < start || t > end) return null
        val age = t - start
        val out = ((end - t) / 0.25f).coerceIn(0f, 1f)
        return Pair(min((age / 0.45f).coerceIn(0f, 1f), out), age)
    }

    // ------------------------------------------------------------ text helpers
    private fun outlined(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, outline: Int, sw: Float) {
        txt.textSize = size; txtStroke.textSize = size
        txtStroke.strokeWidth = sw; txtStroke.color = outline
        txt.color = color
        c.drawText(s, x, y, txtStroke)
        c.drawText(s, x, y, txt)
    }

    /** Text ko max width ke andar lines mein todta hai. */
    private fun wrap(s: String, size: Float, maxW: Float): List<String> {
        txt.textSize = size
        val words = s.split(Regex("\\s+")).filter { it.isNotBlank() }
        val out = ArrayList<String>()
        var curLine = ""
        for (wd in words) {
            val cand = if (curLine.isEmpty()) wd else "$curLine $wd"
            if (txt.measureText(cand) > maxW && curLine.isNotEmpty()) { out.add(curLine); curLine = wd } else curLine = cand
        }
        if (curLine.isNotEmpty()) out.add(curLine)
        return out
    }

    // ------------------------------------------------------------ captions
    private fun drawCaption(c: Canvas, text: String, prog: Float, sp: CharacterSpec?) {
        val words = text.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return
        val per = if (portrait) 4 else 7
        val chunks = words.chunked(per).map { it.joinToString(" ") }
        val total = chunks.sumOf { it.length }.toFloat()
        var acc = 0f
        var chunk = chunks.last()
        for (ch in chunks) {
            acc += ch.length / total
            if (prog.coerceIn(0f, 1f) <= acc + 0.0001f) { chunk = ch; break }
        }
        val size = if (portrait) w * 0.068f else h * 0.058f
        val lines = wrap(chunk, size, w * 0.86f)
        val base = if (portrait) h * 0.80f else h * 0.93f
        val col = Color.WHITE
        val outline = Color.rgb(20, 14, 28)
        lines.forEachIndexed { i, ln ->
            val y = base - (lines.size - 1 - i) * size * 1.18f
            outlined(c, ln, w / 2, y, size, col, outline, size * 0.2f)
        }
        // bolne wale ka chhota naam-tag
        if (sp != null && !sp.invisible) {
            val nsz = size * 0.42f
            txt.textSize = nsz
            val tw = txt.measureText(sp.name) + nsz
            val y = base - lines.size * size * 1.18f + size * 0.1f
            fill.color = Col.parse(sp.fill)
            c.drawRoundRect(RectF(w / 2 - tw / 2, y - nsz * 1.1f, w / 2 + tw / 2, y + nsz * 0.4f), nsz, nsz, fill)
            txt.color = if (Col.luma(fill.color) > 0.6f) Color.rgb(30, 20, 40) else Color.WHITE
            c.drawText(sp.name, w / 2, y, txt)
        }
    }

    // ------------------------------------------------------------ on-screen
    private fun drawOnScreen(c: Canvas, os: OnScreen, vis: Pair<Float, Float>, i: Int, accent: Int) {
        val (k, age) = vis
        val main = os.text.get(st.onScreenLang)
        val sub = os.sub.get(st.onScreenLang)
        val pop = Ease.outBack(k)
        c.save()
        when (os.style) {
            "title" -> {
                val size = if (portrait) w * 0.085f else h * 0.085f
                val y = if (portrait) h * 0.14f else h * 0.16f
                c.translate(w / 2, y); c.scale(pop, pop)
                val lines = wrap((os.emoji?.let { "$it " } ?: "") + main, size, w * 0.85f)
                lines.forEachIndexed { li, ln -> outlined(c, ln, 0f, li * size * 1.1f, size, Color.WHITE, Col.darken(accent, 0.5f), size * 0.22f) }
                if (sub.isNotBlank()) outlined(c, sub, 0f, lines.size * size * 1.1f - size * 0.2f, size * 0.45f, Color.rgb(255, 240, 150), Color.rgb(30, 20, 40), size * 0.1f)
            }
            "banner" -> {
                val bh = if (portrait) w * 0.11f else h * 0.1f
                val y = if (portrait) h * 0.68f else h * 0.70f
                val slide = Ease.outCubic(k)
                c.translate(-w * (1f - slide), 0f)
                fill.color = Color.rgb(220, 40, 55)
                c.drawRect(0f, y, w * 0.26f, y + bh, fill)
                fill.color = Color.argb(235, 255, 255, 255)
                c.drawRect(w * 0.26f, y, w * 0.97f, y + bh, fill)
                txt.textAlign = Paint.Align.LEFT
                txt.color = Color.WHITE; txt.textSize = bh * 0.38f
                c.drawText(if (sub.isNotBlank()) sub else "BREAKING", w * 0.02f, y + bh * 0.64f, txt)
                txt.color = Color.rgb(20, 20, 40); txt.textSize = bh * 0.42f
                val fitted = ellipsize(main, w * 0.69f)
                c.drawText(fitted, w * 0.28f, y + bh * 0.66f, txt)
                txt.textAlign = Paint.Align.CENTER
            }
            "tip" -> {
                val size = if (portrait) w * 0.045f else h * 0.042f
                val lines = wrap(main, size, if (portrait) w * 0.7f else w * 0.3f)
                val bw = (if (portrait) w * 0.78f else w * 0.36f)
                val bh = size * 1.3f * (lines.size + 1) + size * 0.6f
                val x = if (portrait) w * 0.11f else w * 0.61f
                val y = if (portrait) h * 0.06f else h * 0.08f
                c.translate(x + bw / 2, y + bh / 2); c.scale(pop, pop); c.translate(-bw / 2, -bh / 2)
                fill.color = Color.argb(240, 255, 255, 255)
                c.drawRoundRect(RectF(0f, 0f, bw, bh), size, size, fill)
                stroke.color = accent; stroke.strokeWidth = size * 0.18f
                c.drawRoundRect(RectF(0f, 0f, bw, bh), size, size, stroke)
                emoji.textSize = size * 1.2f
                c.drawText(os.emoji ?: "💡", size * 1.1f, size * 1.6f, emoji)
                txt.textAlign = Paint.Align.LEFT
                txt.color = accent; txt.textSize = size * 0.9f
                c.drawText(if (sub.isNotBlank()) sub else "TIP", size * 2.1f, size * 1.5f, txt)
                txt.color = Color.rgb(30, 25, 45); txt.textSize = size
                lines.forEachIndexed { li, ln -> c.drawText(ln, size * 0.8f, size * 1.5f + (li + 1) * size * 1.3f, txt) }
                txt.textAlign = Paint.Align.CENTER
            }
            else -> { // stat
                val size = if (portrait) w * 0.13f else h * 0.13f
                val x = if (portrait) w * 0.5f else w * 0.17f
                val y = if (portrait) h * 0.13f else h * 0.2f
                c.translate(x, y); c.scale(pop, pop)
                c.rotate(-3f + sin(age * 2f) * 1.5f)
                // number gin-ti wala effect agar text number hai
                val shown = countUp(main, ((age - 0.1f) / 0.8f).coerceIn(0f, 1f))
                val lines = wrap((os.emoji?.let { "$it " } ?: "") + shown, size, if (portrait) w * 0.9f else w * 0.3f)
                lines.forEachIndexed { li, ln -> outlined(c, ln, 0f, li * size * 1.05f, size, Color.WHITE, Col.darken(accent, 0.45f), size * 0.16f) }
                if (sub.isNotBlank()) {
                    val ssz = size * 0.3f
                    wrap(sub, ssz, if (portrait) w * 0.8f else w * 0.3f).forEachIndexed { li, ln ->
                        outlined(c, ln, 0f, (lines.size - 1) * size * 1.05f + size * 0.45f + li * ssz * 1.15f, ssz, Color.WHITE, Color.rgb(30, 20, 40), ssz * 0.25f)
                    }
                }
            }
        }
        c.restore()
    }

    private fun ellipsize(s: String, maxW: Float): String {
        if (txt.measureText(s) <= maxW) return s
        var e = s
        while (e.length > 3 && txt.measureText("$e…") > maxW) e = e.dropLast(1)
        return "$e…"
    }

    private val numRe = Regex("^([^0-9]*)([0-9]+(?:\\.[0-9]+)?)(.*)$")
    private fun countUp(s: String, k: Float): String {
        val m = numRe.matchEntire(s.trim()) ?: return s
        val (pre, num, post) = m.destructured
        val v = num.toDoubleOrNull() ?: return s
        val dec = num.substringAfter('.', "").length
        val cur = v * Ease.outCubic(k)
        val str = if (dec == 0) cur.toLong().toString() else String.format(java.util.Locale.US, "%.${dec}f", cur)
        return pre + str + post
    }

    private fun drawLabel(c: Canvas, os: OnScreen, x: Float, y: Float, vis: Pair<Float, Float>, i: Int) {
        val text = os.text.get(st.onScreenLang)
        if (text.isBlank()) return
        val size = unit * 0.04f
        txt.textSize = size
        val tw = txt.measureText(text) + size * 1.2f
        c.save(); c.translate(x, y + sin(vis.second * 2.5f) * size * 0.15f); c.scale(Ease.outBack(vis.first), Ease.outBack(vis.first))
        fill.color = Color.WHITE
        c.drawRoundRect(RectF(-tw / 2, -size * 1.1f, tw / 2, size * 0.45f), size * 0.8f, size * 0.8f, fill)
        path.reset(); path.moveTo(-size * 0.4f, size * 0.4f); path.lineTo(size * 0.4f, size * 0.4f); path.lineTo(0f, size); path.close()
        c.drawPath(path, fill)
        txt.color = Color.rgb(40, 30, 60)
        c.drawText(text, 0f, 0f, txt)
        c.restore()
    }

    // ------------------------------------------------------------ chart
    private fun drawChart(c: Canvas, slot: SceneSlot, ch: Chart, t: Float) {
        val start = slot.lines.getOrNull(ch.atLine)?.start ?: slot.bodyStart
        if (t < start) return
        val age = t - start
        val appear = Ease.outBack((age / 0.5f).coerceIn(0f, 1f))
        val box = if (portrait) RectF(w * 0.06f, h * 0.05f, w * 0.94f, h * 0.36f)
        else RectF(w * 0.52f, h * 0.1f, w * 0.95f, h * 0.68f)
        c.save()
        c.translate(box.centerX(), box.centerY()); c.scale(appear, appear); c.translate(-box.centerX(), -box.centerY())
        fill.color = Color.argb(245, 255, 255, 255)
        c.drawRoundRect(box, unit * 0.03f, unit * 0.03f, fill)
        val pad = unit * 0.04f
        val title = ch.title.get(st.onScreenLang)
        txt.textAlign = Paint.Align.LEFT; txt.color = Color.rgb(40, 30, 60); txt.textSize = unit * 0.038f
        c.drawText(title.uppercase(), box.left + pad, box.top + pad * 1.3f, txt)
        txt.textAlign = Paint.Align.CENTER
        val area = RectF(box.left + pad * 1.4f, box.top + pad * 2.2f, box.right - pad, box.bottom - pad * 1.4f)
        val vals = ch.values.ifEmpty { listOf(0f) }
        val grow = Ease.outCubic(((age - 0.3f) / 1.8f).coerceIn(0f, 1f))
        val accent = Color.rgb(70, 190, 120)
        when (ch.type) {
            "bar" -> {
                val mx = vals.maxOrNull()?.takeIf { it > 0 } ?: 1f
                val n = vals.size
                val bw = area.width() / n * 0.6f
                vals.forEachIndexed { i, v ->
                    val cx = area.left + area.width() * (i + 0.5f) / n
                    val bh = area.height() * 0.85f * (v / mx) * Ease.outBack(((age - 0.3f - i * 0.15f) / 0.8f).coerceIn(0f, 1f))
                    fill.color = listOf(Color.rgb(240, 110, 140), Color.rgb(90, 170, 240), Color.rgb(250, 190, 70), Color.rgb(120, 200, 140), Color.rgb(170, 130, 230))[i % 5]
                    c.drawRoundRect(RectF(cx - bw / 2, area.bottom - bh, cx + bw / 2, area.bottom), bw * 0.15f, bw * 0.15f, fill)
                    txt.color = Color.rgb(40, 30, 60); txt.textSize = unit * 0.032f
                    c.drawText(fmt(v * grow) + ch.unit, cx, area.bottom - bh - unit * 0.012f, txt)
                    txt.textSize = unit * 0.028f
                    c.drawText(ch.labels.getOrElse(i) { "" }, cx, area.bottom + unit * 0.035f, txt)
                }
            }
            "meter" -> {
                val v = vals.first().coerceIn(0f, 100f)
                val cx = area.centerX(); val cy = area.bottom - area.height() * 0.1f
                val r = min(area.width() / 2, area.height() * 0.85f)
                stroke.strokeWidth = r * 0.18f; stroke.strokeCap = Paint.Cap.BUTT
                val cols = listOf(Color.rgb(120, 200, 120), Color.rgb(250, 200, 70), Color.rgb(240, 90, 90))
                for (i in 0 until 3) { stroke.color = cols[i]; c.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), 180f + i * 60f, 60f, false, stroke) }
                stroke.strokeCap = Paint.Cap.ROUND
                val a = Math.toRadians((180.0 + 180.0 * (v / 100f) * grow + sin(t * 8f) * 1.5f))
                stroke.color = Color.rgb(40, 30, 60); stroke.strokeWidth = r * 0.05f
                c.drawLine(cx, cy, cx + (cos(a) * r * 0.8f).toFloat(), cy + (sin(a) * r * 0.8f).toFloat(), stroke)
                fill.color = Color.rgb(40, 30, 60); c.drawCircle(cx, cy, r * 0.07f, fill)
                txt.color = Color.rgb(40, 30, 60); txt.textSize = unit * 0.06f
                c.drawText(fmt(v * grow) + ch.unit, cx, cy - r * 0.3f, txt)
            }
            "counter" -> {
                val v = vals.first() * grow
                txt.color = Color.rgb(230, 70, 100); txt.textSize = area.height() * 0.45f
                c.drawText(fmt(v) + ch.unit, area.centerX(), area.centerY() + area.height() * 0.15f, txt)
                txt.color = Color.rgb(90, 80, 110); txt.textSize = unit * 0.03f
                c.drawText(ch.labels.firstOrNull() ?: "", area.centerX(), area.bottom, txt)
            }
            else -> { // line
                stroke.color = Color.rgb(40, 30, 60); stroke.strokeWidth = unit * 0.005f
                c.drawLine(area.left, area.top, area.left, area.bottom, stroke)
                c.drawLine(area.left, area.bottom, area.right, area.bottom, stroke)
                val mx = (vals.maxOrNull() ?: 1f); val mn = min(0f, vals.minOrNull() ?: 0f)
                val rng = (mx - mn).takeIf { it > 0 } ?: 1f
                fun pt(i: Float): Pair<Float, Float> {
                    val n = max(1, vals.size - 1)
                    val i0 = i.toInt().coerceIn(0, vals.size - 1); val i1 = min(vals.size - 1, i0 + 1)
                    val f = i - i0
                    val v = vals[i0] + (vals[i1] - vals[i0]) * Ease.inOutSine(f)
                    return Pair(area.left + area.width() * (i / n), area.bottom - area.height() * 0.9f * ((v - mn) / rng))
                }
                val endI = (vals.size - 1) * grow
                path.reset()
                var i = 0f
                val (x0, y0) = pt(0f); path.moveTo(x0, y0)
                while (i <= endI) { val (x, y) = pt(i); path.lineTo(x, y); i += 0.05f }
                stroke.color = accent; stroke.strokeWidth = unit * 0.012f
                c.drawPath(path, stroke)
                val (rx, ry) = pt(endI)
                if (ch.rider != null) {
                    emoji.textSize = unit * 0.07f
                    c.drawText(ch.rider, rx, ry - unit * 0.01f + sin(t * 10f) * unit * 0.004f, emoji)
                } else { fill.color = accent; c.drawCircle(rx, ry, unit * 0.014f, fill) }
                txt.color = Color.rgb(90, 80, 110); txt.textSize = unit * 0.026f
                ch.labels.forEachIndexed { li, lb ->
                    val (lx, _) = pt(li.toFloat()); c.drawText(lb, lx, area.bottom + unit * 0.035f, txt)
                }
            }
        }
        c.restore()
    }

    private fun fmt(v: Float): String = if (abs(v - v.toInt()) < 0.05f || abs(v) >= 100) v.toInt().toString()
    else String.format(java.util.Locale.US, "%.1f", v)

    // ------------------------------------------------------------ effects
    private val emojiFx = mapOf(
        "hearts" to "❤️", "love" to "❤️", "anger" to "💢", "angry" to "💢", "sweat" to "💦", "zzz" to "💤", "sleep" to "💤",
        "question" to "❓", "exclaim" to "❗", "idea" to "💡", "fire" to "🔥", "stars" to "💫", "dizzy" to "💫",
        "music" to "🎵", "steam" to "💨", "skull" to "💀", "money" to "💰", "check" to "✅", "cross" to "❌", "warning" to "⚠️",
    )

    private fun drawFx(c: Canvas, fx: String, hx: Float, hy: Float, s: Float, age: Float, t: Float) {
        val r = Rng(fx.hashCode().toLong())
        when (fx) {
            "sparkle", "sparkles", "glow" -> {
                fill.color = Color.rgb(255, 240, 150)
                for (i in 0 until 8) {
                    val a = i * 0.785f + t * 0.6f
                    val d = s * (30f + 10f * sin(t * 3f + i))
                    val k = 0.5f + 0.5f * sin(t * 6f + i * 2f)
                    sparkle(c, hx + cos(a) * d, hy + s * 40f + sin(a) * d, s * 3.5f * k)
                }
            }
            "confetti" -> {
                for (i in 0 until 40) {
                    val x = r.next() * w; val sp = h * (0.25f + r.next() * 0.3f)
                    val y = -20f + ((age * sp + r.next() * h) % (h + 40f))
                    fill.color = listOf(Color.rgb(255, 90, 120), Color.rgb(90, 190, 255), Color.rgb(255, 210, 70), Color.rgb(120, 220, 140))[i % 4]
                    c.save(); c.translate(x + sin(age * 3f + i) * 15f, y); c.rotate(age * 200f + i * 30f)
                    c.drawRect(-6f, -3f, 6f, 3f, fill); c.restore()
                }
            }
            else -> {
                val e = emojiFx[fx] ?: fx.takeIf { it.codePointCount(0, it.length) <= 3 } ?: return
                emoji.textSize = s * 18f
                val rising = fx in setOf("hearts", "love", "zzz", "sleep", "music", "steam")
                if (rising) {
                    for (i in 0 until 3) {
                        val k = ((age * 0.7f + i / 3f) % 1f)
                        emoji.alpha = (255 * Ease.hump(k)).toInt()
                        c.drawText(e, hx + s * (14f + i * 8f) + sin(age * 3f + i) * s * 5f, hy - k * s * 40f, emoji)
                    }
                    emoji.alpha = 255
                } else {
                    val pop = Ease.outElastic((age / 0.6f).coerceIn(0f, 1f))
                    c.save(); c.translate(hx + s * 26f, hy + s * 4f)
                    val pulse = 1f + 0.08f * sin(t * 8f)
                    c.scale(pop * pulse, pop * pulse)
                    c.drawText(e, 0f, 0f, emoji); c.restore()
                }
            }
        }
    }

    private fun sparkle(c: Canvas, x: Float, y: Float, s: Float) {
        path.reset(); path.moveTo(x, y - s * 2.5f); path.quadTo(x, y, x + s * 2.5f, y); path.quadTo(x, y, x, y + s * 2.5f)
        path.quadTo(x, y, x - s * 2.5f, y); path.quadTo(x, y, x, y - s * 2.5f); path.close(); c.drawPath(path, fill)
    }

    // ------------------------------------------------------------ cards, title, outro
    private fun drawCard(c: Canvas, slot: SceneSlot, age: Float) {
        val sc = tl.plan.scenes[slot.index]
        val accent = Backgrounds.accent(sc.bg)
        Backgrounds.draw(c, sc.bg, w, h, groundY, age + slot.start)
        fill.color = Col.alpha(accent, 0.85f)
        c.drawRect(0f, 0f, w, h, fill)
        val text = sc.card?.get(st.onScreenLang) ?: return
        val size = if (portrait) w * 0.14f else h * 0.17f
        c.save(); c.translate(w / 2, h / 2)
        val k = Ease.outElastic((age / 0.7f).coerceIn(0f, 1f))
        c.scale(k, k); c.rotate(sin(age * 3f) * 2f)
        wrap(text, size, w * 0.85f).forEachIndexed { i, ln ->
            outlined(c, ln, 0f, size * 0.35f + i * size * 1.05f, size, Color.WHITE, Col.darken(accent, 0.5f), size * 0.14f)
        }
        c.restore()
        // ghoomte sitare
        fill.color = Color.argb(120, 255, 255, 255)
        for (i in 0 until 10) sparkle(c, w * hash01(i, 3), h * hash01(i, 7), unit * 0.008f * (1.2f + sin(age * 5f + i)))
    }

    private fun mainCast(): List<CharacterSpec> {
        val seen = LinkedHashMap<String, Int>()
        for (sc in tl.plan.scenes) for (ln in sc.lines) seen[ln.who] = (seen[ln.who] ?: 0) + 1
        return seen.entries.sortedByDescending { it.value }.mapNotNull { tl.chars[it.key] }.filter { !it.invisible }.take(if (portrait) 4 else 6)
    }

    private fun drawGroup(c: Canvas, t: Float, action: String, emotion: String) {
        val cast = mainCast()
        val n = cast.size
        if (n == 0) return
        val s = charScale(n, false) * 0.92f
        cast.forEachIndexed { i, sp ->
            val x = w * 0.08f + w * 0.84f * (i + 0.5f) / n
            rig.draw(c, sp, Pose(x, groundY, s, t, emotion = emotion, action = action, actionT = t + i * 0.2f,
                popIn = ((t - i * 0.12f) / 0.45f).coerceIn(0f, 1f), seed = i, blink = 0f, speaking = false))
        }
    }

    private fun drawTitle(c: Canvas, t: Float) {
        val sc = tl.plan.scenes.firstOrNull()
        Backgrounds.draw(c, sc?.bg ?: "pink_hills", w, h, groundY, t)
        drawGroup(c, t, "wave", "excited")
        val title = tl.plan.title.get(st.onScreenLang)
        val size = if (portrait) w * 0.095f else h * 0.1f
        val k = Ease.outElastic(((t - 0.2f) / 0.8f).coerceIn(0f, 1f))
        c.save(); c.translate(w / 2, if (portrait) h * 0.2f else h * 0.2f); c.scale(k, k)
        val accent = Backgrounds.accent(sc?.bg ?: "pink_hills")
        wrap(title, size, w * 0.88f).forEachIndexed { i, ln ->
            outlined(c, ln, 0f, i * size * 1.1f, size, Color.WHITE, Col.darken(accent, 0.5f), size * 0.2f)
        }
        c.restore()
    }

    private fun drawOutro(c: Canvas, age: Float) {
        val sc = tl.plan.scenes.lastOrNull()
        Backgrounds.draw(c, sc?.bg ?: "pink_hills", w, h, groundY, age + tl.outroStart)
        drawGroup(c, age, if (age < 1.6f) "cheer" else "wave", "happy")
        val size = if (portrait) w * 0.08f else h * 0.085f
        val k = Ease.outElastic((age / 0.8f).coerceIn(0f, 1f))
        c.save(); c.translate(w / 2, h * 0.2f); c.scale(k, k)
        outlined(c, "👍 Like  •  🔔 Subscribe", 0f, 0f, size, Color.WHITE, Color.rgb(200, 40, 70), size * 0.2f)
        if (st.channelName.isNotBlank()) outlined(c, st.channelName, 0f, size * 1.1f, size * 0.6f, Color.rgb(255, 240, 150), Color.rgb(40, 30, 60), size * 0.12f)
        c.restore()
    }

    // ------------------------------------------------------------ transitions
    private fun drawTransition(c: Canvas, t: Float) {
        val cuts = ArrayList<Pair<Float, Int>>()
        for (s in tl.scenes) if (s.index > 0 || st.titleCard) cuts.add(Pair(s.start, Backgrounds.accent(tl.plan.scenes[s.index].bg)))
        if (st.outro) cuts.add(Pair(tl.outroStart, Color.rgb(235, 100, 150)))
        val d = 0.22f
        for ((ct, col) in cuts) {
            val k = (t - (ct - d)) / (2 * d)
            if (k <= 0f || k >= 1f) continue
            // diagonal patti jo screen ko dhakti hai
            val x = Ease.inOutSine(k) * (w * 2.4f) - w * 1.2f
            fill.color = col
            path.reset()
            path.moveTo(x - w * 0.6f, -10f); path.lineTo(x + w * 0.6f, -10f)
            path.lineTo(x + w * 0.6f - h * 0.4f, h + 10f); path.lineTo(x - w * 0.6f - h * 0.4f, h + 10f); path.close()
            c.drawPath(path, fill)
            fill.color = Color.argb(140, 255, 255, 255)
            c.drawRect(x + w * 0.6f - h * 0.2f, -10f, x + w * 0.6f - h * 0.17f, h + 10f, fill)
        }
    }
}
