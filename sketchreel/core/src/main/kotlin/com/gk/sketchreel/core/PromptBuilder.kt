package com.gk.sketchreel.core

enum class SceneKind { SKETCH, CINEMATIC }

data class PromptScene(val text: String, val kind: SceneKind)

object PromptBuilder {
    private const val SKETCH_STYLE =
        "Hand-drawn Indian comic book illustration, crisp confident black ink outlines around every object, " +
            "fine hatching in the shadows, flat vibrant colours (saffron, royal blue, crimson, gold) on the main " +
            "characters, pale light watercolour for the background, isolated on a PURE WHITE background, the edges " +
            "of the drawing fade softly into white, clear separate figures with white space between them"
    private const val CINEMATIC_STYLE =
        "Photorealistic epic cinematic film still, dramatic natural light, volumetric haze, shallow depth of " +
            "field, highly detailed faces and costumes, moody colour grading"

    private fun ratio(vertical: Boolean) = if (vertical) "vertical 9:16 portrait" else "horizontal 16:9 landscape"

    fun suffix(kind: SceneKind, vertical: Boolean): String {
        val style = if (kind == SceneKind.SKETCH) SKETCH_STYLE else CINEMATIC_STYLE
        return "Style: $style. Format: ${ratio(vertical)}. No text, no letters, no captions, no watermark, no border."
    }

    /** Works on its own: paste into Gemini / ChatGPT / any image tool. */
    fun simple(scene: PromptScene, characters: String, vertical: Boolean): String = buildString {
        append("Create one image that shows this moment of the story: \"").append(scene.text.trim()).append("\"\n")
        if (characters.isNotBlank()) append("Characters (keep them identical in every image): ").append(characters.trim()).append("\n")
        append(suffix(scene.kind, vertical))
    }

    /** One message for any chat AI. Its reply goes back into the app through [parseReply]. */
    fun master(scenes: List<PromptScene>, characters: String, vertical: Boolean): String = buildString {
        append("You are a storyboard artist. Below is a voiceover script already split into ${scenes.size} scenes. ")
        append("Write one detailed English image prompt for every scene.\n\nRules:\n")
        append("- Describe only what is visible: who, pose, expression, clothes with colours, place, objects, camera angle.\n")
        append("- Fix each character's age, face, hair and clothes once and repeat the same words in every scene they appear in.\n")
        append("- SKETCH scenes: 1 to 3 clear groups of figures or objects with white space between them.\n")
        append("- CINEMATIC scenes: one strong dramatic movie shot.\n")
        append("- Do not describe the art style or the aspect ratio. No text inside the image.\n")
        append("- Reply with only the prompts, in exactly this format, one per scene:\n[[1]] prompt\n[[2]] prompt\n")
        if (characters.isNotBlank()) append("\nCharacters:\n").append(characters.trim()).append("\n")
        append("\nScenes:\n")
        scenes.forEachIndexed { i, s -> append("[[${i + 1}]] (${s.kind.name}) ${s.text.trim()}\n") }
    }

    /** Scene index (from 0) to full prompt, style included. Unknown numbers are ignored. */
    fun parseReply(reply: String, scenes: List<PromptScene>, vertical: Boolean): Map<Int, String> {
        val marks = Regex("""\[\[\s*(\d+)\s*]]""").findAll(reply).toList()
        val out = sortedMapOf<Int, String>()
        marks.forEachIndexed { i, m ->
            val index = (m.groupValues[1].toIntOrNull() ?: return@forEachIndexed) - 1
            val end = marks.getOrNull(i + 1)?.range?.first ?: reply.length
            val body = reply.substring(m.range.last + 1, end).trim().trim('*', '`', ':', '-', ' ', '\n')
            if (index in scenes.indices && body.isNotEmpty()) {
                out[index] = body + "\n" + suffix(scenes[index].kind, vertical)
            }
        }
        return out
    }
}
