package com.gk.studio3d.model

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Camera motions for a 3D photo. [loops] = motion returns to its start, so t uses i/N instead of i/(N-1). */
enum class MotionPreset(val label: String, val loops: Boolean) {
    ZOOM_IN("3D Zoom In", false),
    ZOOM_OUT("3D Zoom Out", false),
    DOLLY("Dolly (aage)", false),
    HORIZONTAL("Left-Right", true),
    VERTICAL("Up-Down", true),
    CIRCLE("Circle", true),
    ORBIT("Orbit", true),
    KEN_BURNS("Ken Burns 2D", false),
    STATIC("Static", false),
}

/** Everything the parallax shader needs for one frame. */
data class FrameParams(
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val zoom: Float = 1f,
    val dolly: Float = 0f,
    val focus: Float = 0f,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f,
    val vignette: Float = 0f,
    val showDepth: Boolean = false,
)

object Camera {
    private fun ease(t: Float) = (0.5 - 0.5 * cos(PI * t.coerceIn(0f, 1f))).toFloat()

    /**
     * @param t progress through the clip, 0..1
     * @param intensity 0..1 slider (how strong the 3D effect is)
     * @param focus 0..1 depth that stays still (0 = background still)
     */
    fun compute(preset: MotionPreset, intensity: Float, focus: Float, vignette: Float, t: Float): FrameParams {
        val a = 0.10f * intensity.coerceIn(0f, 1f)
        val e = ease(t)
        val w = (2 * PI * t).toFloat()
        var offX = 0f
        var offY = 0f
        var extraZoom = 1f
        var dolly = 0f
        var cx = 0.5f
        when (preset) {
            MotionPreset.ZOOM_IN -> { extraZoom = 1f + 0.10f * e; dolly = 4f * a * e }
            MotionPreset.ZOOM_OUT -> { val r = 1f - e; extraZoom = 1f + 0.10f * r; dolly = 4f * a * r }
            MotionPreset.DOLLY -> { extraZoom = 1f + 0.04f * e; dolly = 7f * a * e; offY = -0.3f * a * e }
            MotionPreset.HORIZONTAL -> offX = a * sin(w)
            MotionPreset.VERTICAL -> offY = a * sin(w)
            MotionPreset.CIRCLE -> { offX = a * cos(w); offY = a * sin(w) }
            MotionPreset.ORBIT -> { offX = a * sin(w); offY = 0.25f * a * cos(w); dolly = 1.5f * a * (0.5f - 0.5f * cos(w)) }
            MotionPreset.KEN_BURNS -> { extraZoom = 1.05f + 0.15f * e; cx = 0.47f + 0.06f * e }
            MotionPreset.STATIC -> {}
        }
        // Over-scan so the parallax shift never shows the image border.
        val f = focus.coerceIn(0f, 1f)
        val kMax = max(f, 1f - f)
        val maxShift = max(abs(offX), abs(offY)).coerceAtLeast(if (preset.loops || preset == MotionPreset.DOLLY) a else 0f)
        val base = 1f / (1f - 2f * maxShift * kMax).coerceAtLeast(0.5f)
        // With dolly the far layers (k = -focus) scale down, compensate for that too.
        val dollyComp = 1f / (1f - dolly * f).coerceAtLeast(0.5f)
        return FrameParams(
            offsetX = offX, offsetY = offY,
            zoom = base * extraZoom * dollyComp,
            dolly = dolly, focus = f,
            centerX = cx, centerY = 0.5f,
            vignette = vignette,
        )
    }

    fun progress(preset: MotionPreset, frame: Int, totalFrames: Int): Float =
        if (totalFrames <= 1) 0f
        else if (preset.loops) frame.toFloat() / totalFrames
        else frame.toFloat() / (totalFrames - 1)
}

/** One-tap styles ("templates") applied to the whole project. */
data class StyleTemplate(
    val name: String,
    val desc: String,
    val aspect: Aspect?,
    /** null = cycle through several presets, one per photo. */
    val preset: MotionPreset?,
    val intensity: Float,
    val vignette: Float,
    val durationMs: Long,
    val fade: Boolean,
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val grayscale: Boolean = false,
)

val MIX_CYCLE = listOf(MotionPreset.ZOOM_IN, MotionPreset.HORIZONTAL, MotionPreset.DOLLY, MotionPreset.CIRCLE, MotionPreset.ZOOM_OUT, MotionPreset.ORBIT)

val TEMPLATES = listOf(
    StyleTemplate("Shorts Cinematic", "9:16, dolly 3D, halka vignette, 4s", Aspect.PORTRAIT, MotionPreset.DOLLY, 0.6f, 0.35f, 4000, true, contrast = 0.1f),
    StyleTemplate("Mix Motion", "Har photo ka alag 3D motion, 5s", null, null, 0.5f, 0.2f, 5000, true),
    StyleTemplate("YouTube Smooth", "16:9, orbit, 6s, soft", Aspect.LANDSCAPE, MotionPreset.ORBIT, 0.4f, 0.15f, 6000, true),
    StyleTemplate("Dramatic", "Strong 3D zoom, dark edges, high contrast", null, MotionPreset.ZOOM_IN, 0.85f, 0.55f, 5000, true, brightness = -0.05f, contrast = 0.2f, saturation = 10f),
    StyleTemplate("Story / History", "Black & white, Ken Burns + 3D, slow", null, MotionPreset.ZOOM_IN, 0.4f, 0.5f, 6000, true, grayscale = true, contrast = 0.1f),
    StyleTemplate("Fast Social", "3s circle motion, punchy colors", null, MotionPreset.CIRCLE, 0.6f, 0f, 3000, false, saturation = 20f, contrast = 0.1f),
    StyleTemplate("Calm Ken Burns", "Classic 2D zoom-pan, 6s", null, MotionPreset.KEN_BURNS, 0.5f, 0.2f, 6000, true),
)
