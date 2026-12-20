package com.gk.toonstudio.render

import com.gk.toonstudio.model.CharacterSpec
import com.gk.toonstudio.model.Lang
import com.gk.toonstudio.model.Plan

/** Ek line ki awaaz: lambai + munh hilane ke liye volume envelope. */
class VoiceClip(val duration: Float, val envelope: FloatArray, val envRate: Int = 60) {
    fun level(t: Float): Float {
        if (envelope.isEmpty() || t < 0f || t > duration) return 0f
        val i = (t * envRate).toInt().coerceIn(0, envelope.size - 1)
        return envelope[i]
    }
}

data class RenderSettings(
    val width: Int = 1280,
    val height: Int = 720,
    val fps: Int = 30,
    val captionsOn: Boolean = true,
    val captionLang: Lang = Lang.HINGLISH,
    val onScreenOn: Boolean = true,
    val onScreenLang: Lang = Lang.ENGLISH,
    val titleCard: Boolean = true,
    val outro: Boolean = true,
    val channelName: String = "",
    val watermark: Boolean = true,
) {
    val portrait get() = height > width
}

class LineSlot(val scene: Int, val index: Int, val start: Float, val end: Float, val clip: VoiceClip?) {
    val dur get() = end - start
}

class SceneSlot(
    val index: Int,
    val start: Float,
    /** card khatam hone ka samay (card nahi to = start) */
    val bodyStart: Float,
    val end: Float,
    val lines: List<LineSlot>,
)

class Timeline(
    val plan: Plan,
    val chars: Map<String, CharacterSpec>,
    val titleEnd: Float,
    val scenes: List<SceneSlot>,
    val outroStart: Float,
    val total: Float,
) {
    fun sceneAt(t: Float): SceneSlot? = scenes.lastOrNull { t >= it.start } ?: scenes.firstOrNull()

    companion object {
        const val TITLE_DUR = 2.8f
        const val CARD_DUR = 1.5f
        const val GAP = 0.28f
        const val SCENE_TAIL = 0.5f
        const val OUTRO_DUR = 3.6f

        /** Bina awaaz ke line kitni der chalegi (andaza). */
        fun estimate(text: String): Float {
            val words = text.trim().split(Regex("\\s+")).count { it.isNotBlank() }
            return (words / 2.6f).coerceAtLeast(1.0f)
        }

        fun build(
            plan: Plan,
            chars: Map<String, CharacterSpec>,
            clips: Map<String, VoiceClip>,
            st: RenderSettings,
        ): Timeline {
            var t = 0f
            val titleEnd = if (st.titleCard) TITLE_DUR else 0f
            t = titleEnd
            val scenes = ArrayList<SceneSlot>()
            plan.scenes.forEachIndexed { si, sc ->
                val sStart = t
                if (sc.card != null && !sc.card.isBlank()) t += CARD_DUR
                val bodyStart = t
                t += 0.35f
                val slots = ArrayList<LineSlot>()
                sc.lines.forEachIndexed { li, ln ->
                    val clip = clips[lineKey(si, li)]
                    val d = clip?.duration ?: estimate(ln.say)
                    slots.add(LineSlot(si, li, t, t + d, clip))
                    t += d + GAP
                }
                if (sc.lines.isEmpty()) t += 2.5f
                t += SCENE_TAIL
                scenes.add(SceneSlot(si, sStart, bodyStart, t, slots))
            }
            val outroStart = t
            if (st.outro) t += OUTRO_DUR
            return Timeline(plan, chars, titleEnd, scenes, outroStart, t)
        }

        fun lineKey(scene: Int, line: Int) = "s${scene}_l$line"
    }
}
