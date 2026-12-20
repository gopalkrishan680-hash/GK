package com.gk.toonstudio.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.gk.toonstudio.model.CharacterSpec
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Ek frame par ek character ki poori haalat. */
data class Pose(
    val x: Float,
    val groundY: Float,
    /** pixels per body unit */
    val scale: Float,
    val t: Float,
    val emotion: String = "neutral",
    /** 0..1 munh kitna khula (awaaz se) */
    val talk: Float = 0f,
    val lookX: Float = 0f,
    val lookY: Float = 0f,
    val blink: Float = 0f,
    val action: String = "idle",
    /** action shuru hue kitne second */
    val actionT: Float = 0f,
    /** -1 = target baayein, +1 = daayein */
    val targetDir: Float = 1f,
    val prop: String? = null,
    val alpha: Float = 1f,
    val popIn: Float = 1f,
    val speaking: Boolean = false,
    val seed: Int = 0,
)

object Emotions {
    val all = listOf(
        "neutral", "happy", "excited", "laughing", "sad", "crying", "angry", "scared", "shocked",
        "confused", "smug", "tired", "love", "disgusted", "proud", "worried", "sick", "dizzy",
    )
}

object Actions {
    val all = listOf(
        "talk", "idle", "wave", "point", "hands_up", "cheer", "jump", "shake", "cross_arms", "hips",
        "think", "facepalm", "shrug", "flex", "dance", "scared", "run", "hold", "bow", "clap", "faint",
    )
}

class CharacterRig {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val tmp = Path()
    private val fallbackBody = Path().apply { addOval(RectF(12f, 14f, 88f, 92f), Path.Direction.CW) }

    fun bodyPath(spec: CharacterSpec): Path = Paths.parse(spec.body) ?: fallbackBody

    /** Character ki screen par lambai (pixel) diye gaye scale par. */
    fun heightUnits(spec: CharacterSpec) = spec.limbs.legY + spec.limbs.legLength

    /** Sar ke upar ka point (canvas pixels), label / effects lagane ke liye. */
    fun headTop(spec: CharacterSpec, p: Pose): Pair<Float, Float> {
        val b = Paths.bounds(bodyPath(spec))
        val s = p.scale * spec.scale
        val footY = heightUnits(spec)
        return Pair(p.x + (b.centerX() - 50f) * s, p.groundY - (footY - b.top) * s)
    }

    fun draw(c: Canvas, spec: CharacterSpec, p: Pose) {
        if (spec.invisible || p.alpha <= 0.01f || p.popIn <= 0.01f) return
        val body = bodyPath(spec)
        val bounds = Paths.bounds(body)
        val baseFill = Col.parse(spec.fill, Color.rgb(240, 160, 190))
        val line = Col.parse(spec.outline, Col.darken(baseFill, 0.55f))
        val limbCol = Col.parse(spec.limbs.color, Color.rgb(43, 34, 51))
        val s = p.scale * spec.scale
        val footY = heightUnits(spec)
        val t = p.t
        val at = p.actionT
        val ph = p.seed * 1.37f

        // ---- body motion: saans, bounce, jump, shake
        val breathe = sin(t * 2.4f + ph) * 0.018f
        var lift = 0f
        var shakeX = 0f
        var tilt = sin(t * 1.1f + ph) * 1.6f
        var squash = 1f + breathe
        if (p.speaking) { lift += p.talk * 2.2f; squash += p.talk * 0.03f; tilt += sin(t * 5f) * 1.2f }
        when (p.action) {
            "jump", "cheer" -> {
                val k = ((at % 0.75f) / 0.75f)
                if (at < 2.25f) { lift += Ease.hump(k) * 22f; squash += if (k < 0.12f || k > 0.9f) -0.08f else 0.05f }
            }
            "shake", "scared" -> shakeX = sin(t * 55f) * (if (p.action == "shake") 2.4f else 1.2f) * Ease.decay(at, 0.6f).coerceAtLeast(0.25f)
            "dance" -> { tilt += sin(t * 7f) * 9f; lift += abs(sin(t * 7f)) * 6f }
            "run" -> { lift += abs(sin(t * 14f)) * 4f; tilt += 6f * p.targetDir }
            "bow" -> tilt += Ease.hump((at / 1.4f).coerceAtMost(1f)) * 24f
            "faint" -> tilt += Ease.outCubic(at / 0.6f) * 80f * p.targetDir
            "facepalm" -> tilt += 4f
        }
        if (p.emotion == "dizzy") tilt += sin(t * 3f) * 8f

        c.save()
        val pop = Ease.outBack(p.popIn)
        c.translate(p.x, p.groundY)
        // zameen par parchhai
        fill.color = Col.alpha(Color.BLACK, 0.14f * p.alpha * (1f - (lift / 40f).coerceIn(0f, 0.6f)))
        val sw = (bounds.width() * 0.42f) * s * pop
        c.drawOval(-sw, -4f * s * 0.5f, sw, 4f * s * 0.5f, fill)

        c.scale(pop, pop)
        c.translate(shakeX * s, -lift * s)
        c.rotate(tilt, 0f, -footY * s * 0.35f)
        c.scale(s * (2f - squash), s * squash)
        c.translate(-50f, -footY)

        val layerAlpha = p.alpha < 0.99f
        if (layerAlpha) c.saveLayerAlpha(-200f, -200f, 300f, 300f, (p.alpha * 255).toInt())

        drawLegs(c, spec, p, limbCol)
        // body
        fill.color = baseFill
        c.drawPath(body, fill)
        // shading: neeche-daayein taraf gehra hissa
        c.save()
        c.clipPath(body)
        fill.color = Col.alpha(Col.darken(baseFill, 0.35f), 0.35f)
        c.drawOval(bounds.left + bounds.width() * 0.25f, bounds.top + bounds.height() * 0.45f,
            bounds.right + bounds.width() * 0.35f, bounds.bottom + bounds.height() * 0.4f, fill)
        fill.color = Col.alpha(Color.WHITE, 0.18f)
        c.drawOval(bounds.left - bounds.width() * 0.1f, bounds.top - bounds.height() * 0.1f,
            bounds.left + bounds.width() * 0.55f, bounds.top + bounds.height() * 0.45f, fill)
        c.restore()
        for (d in spec.details) {
            val dp = Paths.parse(d.path) ?: continue
            if (d.fill != null) { fill.color = Col.parse(d.fill, line); c.drawPath(dp, fill) }
            if (d.fill == null || d.stroke != null) {
                stroke.color = Col.parse(d.stroke, Col.alpha(line, 0.75f))
                stroke.strokeWidth = d.width
                c.drawPath(dp, stroke)
            }
        }
        stroke.color = line; stroke.strokeWidth = 2.6f
        c.drawPath(body, stroke)

        if (spec.accessory == "headband") drawHeadband(c, spec, body, bounds)
        drawFace(c, spec, p, limbCol)
        drawAccessory(c, spec, bounds)
        drawArms(c, spec, p, limbCol)
        if (layerAlpha) c.restore()
        c.restore()
    }

    // ------------------------------------------------------------------ legs
    private fun drawLegs(c: Canvas, spec: CharacterSpec, p: Pose, col: Int) {
        val l = spec.limbs
        stroke.color = col; stroke.strokeWidth = 2.6f
        fill.color = col
        val t = p.t
        for (side in listOf(-1, 1)) {
            val hx = if (side < 0) l.legLX else l.legRX
            var ang = 0f
            var bend = 0f
            when (p.action) {
                "run" -> ang = sin(t * 14f + if (side < 0) 0f else PI.toFloat()) * 28f
                "dance" -> ang = sin(t * 7f + side) * 14f
                "jump", "cheer" -> { val k = (p.actionT % 0.75f) / 0.75f; if (p.actionT < 2.25f) bend = Ease.hump(k) * 0.35f }
            }
            val len = l.legLength * (1f - bend)
            val rad = Math.toRadians(ang.toDouble())
            val fx = hx + (sin(rad) * len).toFloat() + side * bend * 6f
            val fy = l.legY + (cos(rad) * len).toFloat()
            c.drawLine(hx, l.legY - 2f, fx, fy, stroke)
            // joota
            c.save()
            c.translate(fx, fy)
            c.drawOval(-3.2f + side * 2.2f, -2.4f, 3.2f + side * 2.2f, 1.6f, fill)
            c.restore()
        }
    }

    // ------------------------------------------------------------------ arms
    /** (shoulder angle, elbow angle) degrees. 0 = neeche, 90 = bahar, 180 = upar. */
    private fun armAngles(p: Pose, side: Int): Pair<Float, Float> {
        val t = p.t; val at = p.actionT
        val sway = sin(t * 1.8f + side + p.seed) * 5f
        val right = side > 0
        val towardTarget = (p.targetDir > 0) == right
        val gesture = if (p.speaking) sin(t * 4.2f + if (right) 0f else 2f) else 0f
        return when (p.action) {
            "wave" -> if (right) Pair(150f, sin(at * 12f) * 35f) else Pair(18f + sway, 12f)
            "point" -> if (towardTarget) Pair(95f + sin(t * 3f) * 4f, -8f) else Pair(15f + sway, 10f)
            "hands_up" -> Pair(158f + sin(t * 9f + side) * 8f, 8f)
            "cheer" -> Pair(150f + sin(t * 12f + side) * 12f, 15f)
            "cross_arms" -> Pair(28f, -128f)
            "hips" -> Pair(48f, -115f)
            "think" -> if (right) Pair(30f, -150f) else Pair(32f, -118f)
            "facepalm" -> if (right) Pair(25f, -165f) else Pair(15f + sway, 10f)
            "shrug" -> Pair(62f, 88f + sin(at * 6f) * 6f)
            "flex" -> Pair(92f, 82f + sin(t * 6f) * 8f)
            "dance" -> Pair(110f + sin(t * 7f + side * 1.5f) * 45f, 30f + sin(t * 7f) * 20f)
            "scared" -> Pair(55f, -150f + sin(t * 40f) * 4f)
            "run" -> Pair(30f + sin(t * 14f + if (right) PI.toFloat() else 0f) * 35f, 60f)
            "hold" -> if (right) Pair(55f, 55f) else Pair(18f + sway, 12f)
            "bow" -> Pair(10f, -40f)
            "clap" -> Pair(42f, -125f + Ease.hump((t * 4f) % 1f) * 25f)
            "faint" -> Pair(120f, 20f)
            else -> {
                if (p.prop != null && right) Pair(55f, 55f)
                else if (p.speaking) Pair(25f + gesture * 22f + (if (right) 6f else 0f), 18f + gesture * 25f)
                else Pair(15f + sway, 10f + sway)
            }
        }
    }

    private fun drawArms(c: Canvas, spec: CharacterSpec, p: Pose, col: Int) {
        val l = spec.limbs
        val upper = l.armLength * 0.5f
        val lower = l.armLength * 0.5f
        stroke.color = col; stroke.strokeWidth = 2.6f
        fill.color = col
        for (side in listOf(-1, 1)) {
            val (sa, ea) = armAngles(p, side)
            val sx = if (side < 0) l.armLX else l.armRX
            val sy = l.armY
            val a1 = Math.toRadians(sa.toDouble())
            val ex = sx + side * (sin(a1) * upper).toFloat()
            val ey = sy + (cos(a1) * upper).toFloat()
            val a2 = Math.toRadians((sa + ea).toDouble())
            val hx = ex + side * (sin(a2) * lower).toFloat()
            val hy = ey + (cos(a2) * lower).toFloat()
            tmp.reset(); tmp.moveTo(sx, sy); tmp.lineTo(ex, ey); tmp.lineTo(hx, hy)
            c.drawPath(tmp, stroke)
            c.drawCircle(hx, hy, 2.7f, fill)
            if (side > 0 && p.prop != null) {
                text.textSize = 22f
                c.drawText(p.prop, hx + 2f, hy + 7f, text)
            }
        }
    }

    // ------------------------------------------------------------------ face
    private fun drawFace(c: Canvas, spec: CharacterSpec, p: Pose, dark: Int) {
        val f = spec.face
        val e = p.emotion
        c.save()
        c.translate(f.x, f.y)
        c.scale(f.size, f.size)
        val eyeDX = 11f
        val eyeY = -6f
        var rx = 7.6f; var ry = 8.6f
        when (f.eyeStyle) {
            "round" -> { rx = 8.2f; ry = 8.6f }
            "oval" -> { rx = 6.6f; ry = 9.2f }
            "sleepy" -> { rx = 7.6f; ry = 7.6f }
            "sharp" -> { rx = 7.8f; ry = 7.4f }
        }
        if (e == "shocked" || e == "scared") { rx *= 1.15f; ry *= 1.2f }
        if (e == "excited") { rx *= 1.08f; ry *= 1.1f }

        // aankhon ki lid: blink + emotion
        var lid = 0f
        lid = when (e) {
            "tired", "sick" -> 0.5f
            "smug" -> 0.42f
            "angry" -> 0.28f
            "disgusted" -> 0.38f
            else -> if (f.eyeStyle == "sleepy") 0.22f else 0f
        }
        if (f.eyeStyle == "sharp" && e == "neutral") lid = 0.18f
        lid = (lid + p.blink * (1f - lid)).coerceIn(0f, 1f)

        val closedArc = e == "laughing" || e == "proud" || (e == "happy" && p.talk > 0.6f && false)
        val lookX = p.lookX * 2.8f
        val lookY = p.lookY * 2.2f + (if (e == "sad" || e == "crying") 2f else 0f)

        if (f.blush || e == "love" || e == "proud") {
            fill.color = Col.alpha(Color.rgb(255, 110, 130), if (e == "love") 0.55f else 0.35f)
            c.drawOval(-eyeDX - 11f, 3f, -eyeDX - 1f, 8f, fill)
            c.drawOval(eyeDX + 1f, 3f, eyeDX + 11f, 8f, fill)
        }

        for (side in listOf(-1, 1)) {
            val cx = side * eyeDX
            if (closedArc) {
                stroke.color = dark; stroke.strokeWidth = 2.6f
                tmp.reset()
                if (e == "proud") { tmp.moveTo(cx - 6f, eyeY - 1f); tmp.quadTo(cx, eyeY + 5f, cx + 6f, eyeY - 1f) }
                else { tmp.moveTo(cx - 6f, eyeY + 2f); tmp.quadTo(cx, eyeY - 6f, cx + 6f, eyeY + 2f) }
                c.drawPath(tmp, stroke)
                continue
            }
            if (e == "dizzy") {
                stroke.color = dark; stroke.strokeWidth = 1.6f
                fill.color = Color.WHITE
                c.drawOval(cx - rx, eyeY - ry, cx + rx, eyeY + ry, fill)
                c.drawOval(cx - rx, eyeY - ry, cx + rx, eyeY + ry, stroke)
                tmp.reset()
                var a = p.t * 6f * side
                var r = 0.5f
                tmp.moveTo(cx, eyeY)
                while (r < 5.5f) { a += 0.5f; r += 0.28f; tmp.lineTo(cx + cos(a) * r, eyeY + sin(a) * r) }
                c.drawPath(tmp, stroke)
                continue
            }
            // safedi
            fill.color = Color.WHITE
            c.drawOval(cx - rx, eyeY - ry, cx + rx, eyeY + ry, fill)
            // putli
            val pr = when (e) { "shocked", "scared" -> 2.6f; "excited", "love" -> 4.4f; else -> 3.9f }
            val px = cx + lookX + (if (e == "confused") side * 0.8f else 0f)
            val py = eyeY + lookY
            if (e == "love") {
                fill.color = Color.rgb(232, 50, 80)
                drawHeart(c, px, py + 0.5f, 5.2f)
            } else {
                fill.color = Color.rgb(28, 22, 34)
                c.drawCircle(px, py, pr, fill)
                fill.color = Color.WHITE
                c.drawCircle(px + pr * 0.35f, py - pr * 0.4f, pr * 0.32f, fill)
                if (e == "excited") c.drawCircle(px - pr * 0.4f, py + pr * 0.35f, pr * 0.18f, fill)
            }
            // palak (lid) - upar se girta hua hissa
            if (lid > 0.01f) {
                c.save()
                tmp.reset(); tmp.addOval(RectF(cx - rx, eyeY - ry, cx + rx, eyeY + ry), Path.Direction.CW)
                c.clipPath(tmp)
                fill.color = Col.parse(spec.fill)
                val slant = if (e == "angry" || f.eyeStyle == "sharp") side * -3.5f else 0f
                tmp.reset()
                val ly = eyeY - ry + 2 * ry * lid
                tmp.moveTo(cx - rx - 1, eyeY - ry - 1); tmp.lineTo(cx + rx + 1, eyeY - ry - 1)
                tmp.lineTo(cx + rx + 1, ly - slant); tmp.lineTo(cx - rx - 1, ly + slant); tmp.close()
                c.drawPath(tmp, fill)
                stroke.color = dark; stroke.strokeWidth = 1.6f
                c.drawLine(cx - rx - 1, ly + slant, cx + rx + 1, ly - slant, stroke)
                c.restore()
            }
            stroke.color = dark; stroke.strokeWidth = 1.7f
            c.drawOval(cx - rx, eyeY - ry, cx + rx, eyeY + ry, stroke)
        }

        // aansu
        if (e == "crying") {
            fill.color = Col.alpha(Color.rgb(110, 190, 255), 0.85f)
            for (side in listOf(-1, 1)) {
                val k = ((p.t * 1.4f + side * 0.3f) % 1f)
                c.drawOval(side * eyeDX - 2f, eyeY + ry + k * 14f, side * eyeDX + 2f, eyeY + ry + 5f + k * 14f, fill)
            }
        }

        if (spec.face.brows) drawBrows(c, e, eyeDX, eyeY - ry - 4f, dark, p)
        drawMouth(c, e, p, dark, Col.parse(spec.fill))
        c.restore()
    }

    private fun drawBrows(c: Canvas, e: String, dx: Float, y: Float, dark: Int, p: Pose) {
        stroke.color = dark; stroke.strokeWidth = 3.2f
        val talkLift = if (p.speaking) p.talk * 1.2f else 0f
        for (side in listOf(-1, 1)) {
            val cx = side * dx
            // inner = chehre ke beech ki taraf, outer = bahar
            var inner = 0f; var outer = 0f; var lift = -talkLift
            when (e) {
                "angry" -> { inner = 4.2f; outer = -2.5f }
                "sad", "crying", "worried", "sick" -> { inner = -3.5f; outer = 1.5f }
                "scared" -> { inner = -3f; outer = 0.5f; lift -= 3f }
                "shocked" -> lift -= 4.5f
                "excited", "happy", "love", "laughing" -> lift -= 1.6f
                "confused" -> if (side > 0) lift -= 4f else { inner = 1f; outer = 1f }
                "smug" -> if (side > 0) lift -= 3f else { inner = 1.5f; outer = 0.5f }
                "disgusted" -> { inner = 2.5f; outer = 0f }
                "tired" -> { inner = -1f; outer = 2f; lift += 1f }
            }
            val ix = cx - side * 6f; val ox = cx + side * 6f
            tmp.reset()
            tmp.moveTo(ix, y + inner + lift)
            tmp.quadTo(cx, y - 1.6f + (inner + outer) / 2 + lift, ox, y + outer + lift)
            c.drawPath(tmp, stroke)
        }
    }

    private fun drawMouth(c: Canvas, e: String, p: Pose, dark: Int, skin: Int) {
        val my = 8.5f
        val o = if (p.speaking) p.talk.coerceIn(0f, 1f) else 0f
        stroke.color = dark; stroke.strokeWidth = 2.4f
        val inside = Color.rgb(90, 20, 40)
        val tongue = Color.rgb(240, 110, 120)
        // khula munh (bolte waqt, ya shocked/laughing)
        val baseOpen = when (e) { "shocked" -> 0.75f; "laughing" -> 0.85f; "excited" -> 0.35f; "scared" -> 0.25f; else -> 0f }
        val open = maxOf(o, baseOpen)
        val w = when (e) { "shocked" -> 4.5f; "laughing", "excited", "happy" -> 8.5f; "sad", "crying" -> 6f; "angry" -> 7f; else -> 7f }
        if (open > 0.06f) {
            val h = 2f + open * 9f
            tmp.reset()
            if (e == "sad" || e == "crying" || e == "worried" || e == "scared") {
                // ulta D
                tmp.moveTo(-w, my + h * 0.7f); tmp.quadTo(0f, my - h * 0.8f, w, my + h * 0.7f)
                tmp.quadTo(0f, my + h * 0.9f, -w, my + h * 0.7f)
            } else if (e == "shocked") {
                tmp.addOval(RectF(-w * 0.8f, my - h * 0.4f, w * 0.8f, my + h * 0.8f), Path.Direction.CW)
            } else {
                // D shape
                tmp.moveTo(-w, my - 1f); tmp.quadTo(0f, my - 2.2f, w, my - 1f)
                tmp.quadTo(w * 0.9f, my + h, 0f, my + h); tmp.quadTo(-w * 0.9f, my + h, -w, my - 1f)
            }
            tmp.close()
            fill.color = inside; c.drawPath(tmp, fill)
            c.save(); c.clipPath(tmp)
            fill.color = tongue; c.drawOval(-w * 0.6f, my + h * 0.45f, w * 0.6f, my + h * 1.4f, fill)
            if (e == "angry" || e == "scared") { fill.color = Color.WHITE; c.drawRect(-w, my - 3f, w, my + 1.2f, fill) }
            else if (open > 0.35f) { fill.color = Color.WHITE; c.drawRect(-w * 0.7f, my - 3f, w * 0.7f, my - 0.2f, fill) }
            c.restore()
            c.drawPath(tmp, stroke)
            return
        }
        tmp.reset()
        when (e) {
            "happy", "love", "proud", "excited" -> { tmp.moveTo(-w, my - 1f); tmp.quadTo(0f, my + 6f, w, my - 1f) }
            "sad", "crying", "sick" -> { tmp.moveTo(-w * 0.8f, my + 3f); tmp.quadTo(0f, my - 3f, w * 0.8f, my + 3f) }
            "angry" -> {
                // daant peeste hue
                val r = RectF(-w * 0.8f, my - 2f, w * 0.8f, my + 3.5f)
                fill.color = Color.WHITE; c.drawRoundRect(r, 1.5f, 1.5f, fill)
                stroke.strokeWidth = 1.4f
                c.drawLine(r.left, r.centerY(), r.right, r.centerY(), stroke)
                var x = r.left + 2.5f
                while (x < r.right - 1f) { c.drawLine(x, r.top, x, r.bottom, stroke); x += 2.8f }
                stroke.strokeWidth = 2f; c.drawRoundRect(r, 1.5f, 1.5f, stroke)
                return
            }
            "worried", "scared" -> {
                tmp.moveTo(-w * 0.8f, my + 1f)
                var x = -w * 0.8f; var up = true
                while (x < w * 0.8f) { x += w * 0.4f; tmp.lineTo(x, my + if (up) -1f else 1.5f); up = !up }
            }
            "confused", "disgusted" -> {
                tmp.moveTo(-w * 0.7f, my + 1f); tmp.cubicTo(-w * 0.2f, my - 2.5f, w * 0.2f, my + 3.5f, w * 0.7f, my - 0.5f)
            }
            "smug" -> { tmp.moveTo(-w * 0.6f, my + 1f); tmp.quadTo(w * 0.2f, my + 3.5f, w * 0.85f, my - 2.5f) }
            "tired", "dizzy" -> { tmp.moveTo(-w * 0.5f, my + 1f); tmp.lineTo(w * 0.5f, my + 1f) }
            else -> { tmp.moveTo(-w * 0.75f, my); tmp.quadTo(0f, my + 3.5f, w * 0.75f, my) }
        }
        c.drawPath(tmp, stroke)
    }

    private fun drawHeart(c: Canvas, x: Float, y: Float, r: Float) {
        tmp.reset()
        tmp.moveTo(x, y + r)
        tmp.cubicTo(x - r * 1.6f, y - r * 0.1f, x - r * 0.7f, y - r * 1.4f, x, y - r * 0.45f)
        tmp.cubicTo(x + r * 0.7f, y - r * 1.4f, x + r * 1.6f, y - r * 0.1f, x, y + r)
        c.drawPath(tmp, fill)
    }

    // ------------------------------------------------------------------ accessories
    private fun drawHeadband(c: Canvas, spec: CharacterSpec, body: Path, b: RectF) {
        val col = Col.parse(spec.accessoryColor, Color.rgb(242, 193, 78))
        val y = spec.face.y - 24f * spec.face.size
        c.save(); c.clipPath(body)
        fill.color = col
        tmp.reset(); tmp.moveTo(b.left - 5, y - 2); tmp.lineTo(b.right + 5, y - 6); tmp.lineTo(b.right + 5, y + 2); tmp.lineTo(b.left - 5, y + 6); tmp.close()
        c.drawPath(tmp, fill)
        c.restore()
        // gaanth
        fill.color = Col.darken(col, 0.15f)
        c.drawOval(b.left - 6f, y - 3f, b.left + 2f, y + 3f, fill)
        tmp.reset(); tmp.moveTo(b.left - 2f, y); tmp.lineTo(b.left - 10f, y + 9f); tmp.lineTo(b.left - 5f, y + 10f); tmp.close()
        c.drawPath(tmp, fill)
    }

    private fun drawAccessory(c: Canvas, spec: CharacterSpec, b: RectF) {
        val col = Col.parse(spec.accessoryColor, Color.rgb(58, 58, 58))
        val f = spec.face
        when (spec.accessory) {
            "glasses" -> {
                c.save(); c.translate(f.x, f.y); c.scale(f.size, f.size)
                stroke.color = col; stroke.strokeWidth = 2.2f
                fill.color = Col.alpha(Color.rgb(200, 230, 255), 0.18f)
                for (side in listOf(-1, 1)) {
                    c.drawCircle(side * 11f, -6f, 11f, fill)
                    c.drawCircle(side * 11f, -6f, 11f, stroke)
                }
                c.drawLine(-2.5f, -8f, 2.5f, -8f, stroke)
                c.restore()
            }
            "mustache" -> {
                c.save(); c.translate(f.x, f.y + 4f * f.size); c.scale(f.size, f.size)
                fill.color = col
                tmp.reset()
                tmp.moveTo(0f, 0f)
                tmp.cubicTo(-4f, -3f, -10f, -2f, -12f, 1f); tmp.cubicTo(-15f, 4f, -18f, 1f, -17f, -2f)
                tmp.cubicTo(-16f, 3f, -11f, 5f, -6f, 3f); tmp.cubicTo(-3f, 2f, -1f, 2f, 0f, 2f)
                tmp.cubicTo(1f, 2f, 3f, 2f, 6f, 3f); tmp.cubicTo(11f, 5f, 16f, 3f, 17f, -2f)
                tmp.cubicTo(18f, 1f, 15f, 4f, 12f, 1f); tmp.cubicTo(10f, -2f, 4f, -3f, 0f, 0f)
                tmp.close()
                c.drawPath(tmp, fill)
                c.restore()
            }
            "cap" -> {
                val cx = b.centerX(); val top = b.top + 2f
                fill.color = col
                c.drawArc(RectF(cx - 18f, top - 13f, cx + 18f, top + 13f), 180f, 180f, true, fill)
                fill.color = Col.darken(col, 0.2f)
                c.drawRoundRect(RectF(cx + 4f, top - 2f, cx + 30f, top + 2.5f), 2f, 2f, fill)
                fill.color = Col.lighten(col, 0.3f); c.drawCircle(cx, top - 13f, 2.2f, fill)
            }
            "crown" -> {
                val cx = b.centerX(); val top = b.top + 3f
                fill.color = Color.rgb(250, 200, 60)
                tmp.reset(); tmp.moveTo(cx - 14f, top); tmp.lineTo(cx - 16f, top - 16f); tmp.lineTo(cx - 7f, top - 8f)
                tmp.lineTo(cx, top - 19f); tmp.lineTo(cx + 7f, top - 8f); tmp.lineTo(cx + 16f, top - 16f); tmp.lineTo(cx + 14f, top); tmp.close()
                c.drawPath(tmp, fill)
                stroke.color = Color.rgb(190, 130, 20); stroke.strokeWidth = 1.5f; c.drawPath(tmp, stroke)
            }
            "bow" -> {
                val x = b.left + b.width() * 0.3f; val y = b.top + 6f
                fill.color = col
                tmp.reset(); tmp.moveTo(x, y); tmp.lineTo(x - 10f, y - 8f); tmp.lineTo(x - 10f, y + 6f); tmp.close()
                tmp.moveTo(x, y); tmp.lineTo(x + 10f, y - 8f); tmp.lineTo(x + 10f, y + 6f); tmp.close()
                c.drawPath(tmp, fill)
                fill.color = Col.darken(col, 0.2f); c.drawCircle(x, y, 3f, fill)
            }
            "tophat" -> {
                val cx = b.centerX(); val top = b.top + 3f
                fill.color = col
                c.drawRect(cx - 10f, top - 22f, cx + 10f, top, fill)
                c.drawRoundRect(RectF(cx - 17f, top - 3f, cx + 17f, top + 2f), 2f, 2f, fill)
                fill.color = Color.rgb(220, 60, 70); c.drawRect(cx - 10f, top - 7f, cx + 10f, top - 3f, fill)
            }
            "sunhat" -> {
                val cx = b.centerX(); val top = b.top + 4f
                fill.color = col
                c.drawOval(cx - 26f, top - 5f, cx + 26f, top + 4f, fill)
                c.drawArc(RectF(cx - 13f, top - 14f, cx + 13f, top + 10f), 180f, 180f, true, fill)
            }
            "sunglasses" -> {
                c.save(); c.translate(f.x, f.y); c.scale(f.size, f.size)
                fill.color = Color.rgb(30, 30, 40)
                c.drawRoundRect(RectF(-21f, -13f, -2f, 0f), 5f, 5f, fill)
                c.drawRoundRect(RectF(2f, -13f, 21f, 0f), 5f, 5f, fill)
                stroke.color = Color.rgb(30, 30, 40); stroke.strokeWidth = 2f; c.drawLine(-3f, -10f, 3f, -10f, stroke)
                c.restore()
            }
        }
    }
}
