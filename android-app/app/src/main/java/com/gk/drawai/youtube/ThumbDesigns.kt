package com.gk.drawai.youtube

import com.gk.drawai.model.ThumbIdea
import org.json.JSONObject

/**
 * Thumbnail designs for ChatGPT image making, plus the user's own "channel look" — the few things that stay
 * the same in every thumbnail (accent colour, a signature mark, texture, letters, character style), so the
 * channel is recognisable at a glance while every video still gets a different design.
 *
 * The designs follow what works on big Indian explainer / documentary channels (presenter + story collage,
 * case-file evidence, warning sign, face-off, giant word, map, white doodle, split colour, cartoon metaphor),
 * written as general recipes — not copies of any channel.
 */
object ThumbDesigns {

    /** [family] DOCU = dark dramatic documentary look, EXPLAINER = light illustrated explainer look. */
    data class Design(val id: String, val label: String, val family: String, val forAi: String, val mood: String)

    val DESIGNS = listOf(
        Design("COLLAGE", "Story collage", "DOCU", "me big on one side + dramatic collage of the story's people/objects + giant title on a torn brush stripe",
            "a serious, intense stare into the camera"),
        Design("CASEFILE", "Case file", "DOCU", "me pointing at the viewer between a taped evidence photo with a label (left) and the place/object with a label (right), joined by a dashed arrow",
            "a confident smirk, pointing straight at the viewer"),
        Design("WARNING", "Warning sign", "DOCU", "hanging warning sign + warning triangle, me worried, the story's main subject, two-line title at the bottom",
            "worried, eyes closed, both hands on the head"),
        Design("FACEOFF", "Face-off", "DOCU", "me on the left vs the other side / main figure of the story big on the right, action scene between, title + letter-spaced subtitle at the top",
            "calm and confident, sitting, holding a pen"),
        Design("BIGWORD", "Giant word", "DOCU", "one giant textured word across the bottom overlapping me, history/story collage behind",
            "proud, giving a thumbs up"),
        Design("MAP", "Map + title", "DOCU", "the region/map of the story in deep colour with symbols, a stamped number/title on it, me pointing",
            "serious, pointing at the viewer with the index finger"),
        Design("DOODLE", "White doodle", "EXPLAINER", "white background, a 3-4 line bold black text stack with red key words, one big striking hand-drawn metaphor drawing",
            "surprised, looking at the drawing"),
        Design("SPLIT", "Split colour", "EXPLAINER", "background split red | blue, the two sides of the idea mirrored with symbolic shadows (hidden truth)",
            "suspicious side glance"),
        Design("CARTOON", "Cartoon scene", "EXPLAINER", "light background, bold title on top with a red key word, me as a lively cartoon doing a funny metaphor action about the idea",
            "mischievous grin, in action"),
    )

    fun design(id: String) = DESIGNS.firstOrNull { it.id == id }

    /** Three different designs for a video: [seed] changes them per video / per 🔄 round; [family] MIX, DOCU or EXPLAINER. */
    fun designsFor(seed: Int, family: String, count: Int = 3): List<String> {
        val docu = DESIGNS.filter { it.family == "DOCU" }.map { it.id }
        val expl = DESIGNS.filter { it.family == "EXPLAINER" }.map { it.id }
        fun rot(list: List<String>, step: Int) = list.indices.map { list[Math.floorMod(seed + it * step, list.size)] }.distinct()
        val d = rot(docu, 5)   // 5 and 6 share no factor: every design once, in another order per seed
        val x = rot(expl, 2)   // 2 and 3 share no factor
        val all = when (family) {
            "DOCU" -> d
            "EXPLAINER" -> x + d
            else -> listOf(d[0], x[0], d[1], x[1], d[2], d[3], x[2], d[4], d[5])
        }
        return all.distinct().take(count)
    }

    /**
     * Which kind of thumbnail suits the script: EXPLAINER (white / cartoon) for self-help, mind, money, study
     * and life-tips topics, DOCU (dark, dramatic) for news, history, crime, war, mystery, health warnings; MIX if unclear.
     */
    fun familyFor(script: String): String {
        val s = script.lowercase()
        fun score(words: List<String>) = words.sumOf { w -> Regex("(?<![\\p{L}])" + Regex.escape(w)).findAll(s).count() }
        val expl = score(listOf("brain", "mind", "habit", "money", "rich", "success", "motivation", "psychology", "study", "focus", "life", "career",
            "productiv", "discipline", "dimag", "aadat", "paisa", "paise", "ameer", "padhai", "naukri", "zindagi", "safalta", "dimaag",
            "दिमाग", "आदत", "पैसा", "पैसे", "अमीर", "पढ़ाई", "नौकरी", "ज़िंदगी", "जिंदगी", "सफलता"))
        val docu = score(listOf("war", "army", "attack", "accident", "crime", "murder", "history", "government", "country", "secret", "spy", "case",
            "disease", "death", "mystery", "police", "yuddh", "sena", "hamla", "hadsa", "itihas", "sarkar", "desh", "maut", "bimari", "rahasya",
            "युद्ध", "सेना", "हमला", "हादसा", "इतिहास", "सरकार", "देश", "मौत", "बीमारी", "रहस्य"))
        return when {
            expl >= 2 && expl > docu * 1.5 -> "EXPLAINER"
            docu >= 2 && docu > expl * 1.5 -> "DOCU"
            else -> "MIX"
        }
    }

    /** Gives every idea a design: keeps a valid, not-yet-used one, fills the rest from [designsFor]. */
    fun assign(ideas: List<ThumbIdea>, seed: Int, family: String): List<ThumbIdea> {
        val pool = designsFor(seed, family, DESIGNS.size)
        val used = HashSet<String>()
        return ideas.map { idea ->
            val id = idea.design.uppercase(java.util.Locale.ROOT)
            val pick = if (design(id) != null && id !in used) id else pool.first { it !in used }
            used += pick
            idea.copy(design = pick)
        }
    }

    // ---------------------------------------------------------------- the channel look

    data class Option(val id: String, val label: String, val text: String)

    data class ChannelLook(
        val family: String = "MIX",
        val accent: String = "YELLOW",
        val mark: String = "OUTLINE",
        val grade: String = "GRUNGE",
        val font: String = "AUTO",
        val charStyle: String = "SAME",
        val name: String = "",
    ) {
        fun toJson(): JSONObject = JSONObject().put("family", family).put("accent", accent).put("mark", mark).put("grade", grade)
            .put("font", font).put("charStyle", charStyle).put("name", name)

        companion object {
            fun fromJson(o: JSONObject) = ChannelLook(
                o.optString("family", "MIX"), o.optString("accent", "YELLOW"), o.optString("mark", "OUTLINE"), o.optString("grade", "GRUNGE"),
                o.optString("font", "AUTO"), o.optString("charStyle", "SAME"), o.optString("name", ""),
            )
        }
    }

    val ACCENTS = listOf(
        Option("YELLOW", "Yellow", "golden yellow"), Option("RED", "Red", "bright red"), Option("CYAN", "Cyan", "electric cyan"),
        Option("LIME", "Lime", "neon lime green"), Option("ORANGE", "Orange", "fiery orange"), Option("PINK", "Pink", "hot pink"),
        Option("PURPLE", "Purple", "vivid purple"),
    )
    val MARKS = listOf(
        Option("OUTLINE", "White sticker outline", "my character always has a thick clean white sticker-style cut-out outline"),
        Option("GLOW", "Accent rim glow", "my character always has a strong %s rim-light glow along the edges"),
        Option("TAG", "Corner name tag", "a small %s rounded tag in the top-left corner with the text \"%s\""),
        Option("BAR", "Bottom colour bar", "a thin %s bar along the whole bottom edge of the thumbnail"),
        Option("TAPE", "Torn tape corners", "two torn masking-tape strips on the top corners, like a pinned photo"),
        Option("SCRIBBLE", "Hand-drawn arrows", "one or two hand-drawn %s marker arrows/circles pointing at the key thing"),
        Option("NONE", "Nothing", ""),
    )
    val GRADES = listOf(
        Option("GRUNGE", "Grunge + grain", "gritty grunge texture, dust and film grain, deep contrast"),
        Option("CLEAN", "Clean & sharp", "clean, crisp and sharp, smooth gradients, no texture"),
        Option("PAPER", "Paper texture", "subtle old-paper texture and soft vignette"),
        Option("NEON", "Neon night", "dark night look with neon glows and light rays"),
    )
    val FONTS = listOf(
        Option("AUTO", "Auto", ""),
        Option("BOLD", "Heavy bold", "heavy bold sans-serif capital letters with a dark drop shadow"),
        Option("CONDENSED", "Tall condensed", "tall heavy condensed capital letters"),
        Option("DISTRESSED", "Distressed stamp", "heavy capital letters with a distressed grunge stamp texture"),
        Option("MARKER", "Hand-drawn marker", "thick hand-drawn marker letters"),
    )
    val CHAR_STYLES = listOf(
        Option("SAME", "Like my picture", "in the same art style as the attached image"),
        Option("PHOTO", "Real photo look", "as a high-end realistic studio photo portrait of the same person"),
        Option("CARTOON3D", "3D cartoon", "as a 3D animated-movie version of the same character"),
        Option("ANIME", "Anime", "as an anime/manga style version of the same character"),
        Option("DOODLE", "Doodle", "as a hand-drawn ink doodle version of the same character"),
    )

    private fun opt(list: List<Option>, id: String) = list.firstOrNull { it.id == id } ?: list.first()

    // ---------------------------------------------------------------- the prompt

    /**
     * The complete ChatGPT image prompt: the design recipe filled with this idea's words, topic elements and
     * mood, my character from the attached image, and my channel signature.
     */
    fun prompt(idea: ThumbIdea, look: ChannelLook, title: String, withCharacter: Boolean, fallbackDesign: String): String {
        val d = design(idea.design.uppercase(java.util.Locale.ROOT)) ?: design(fallbackDesign) ?: DESIGNS.first()
        val accent = opt(ACCENTS, look.accent).text
        val t = idea.text.ifBlank { title }.trim()
        val h = idea.highlight.trim().takeIf { it.isNotBlank() && t.contains(it, ignoreCase = true) } ?: ""
        val el = idea.elements.ifBlank { idea.prompt }.trim().trimEnd('.').ifBlank { "the main subject of the video" }
        val mood = idea.mood.ifBlank { d.mood }.trim().trimEnd('.')
        val who = if (withCharacter) "MY CHARACTER (from the attached image)" else "a charismatic presenter"
        val font = opt(FONTS, look.font).text.ifBlank {
            when (d.id) { "BIGWORD", "MAP" -> "heavy capital letters with a distressed grunge stamp texture"; "DOODLE", "CARTOON" -> "heavy bold condensed capital letters"
                else -> "heavy bold sans-serif capital letters with a dark drop shadow" }
        }
        val hl = if (h.isBlank()) "" else ", the word(s) \"$h\" in $accent"
        val left = idea.left.trim(); val right = idea.right.trim()
        val recipe = when (d.id) {
            "COLLAGE" ->
                "Right 45%: $who, head and shoulders, large and close, $mood, strong rim light. " +
                    "Left and centre: a dramatic cinematic photo-collage of $el, blended into the background with smoke and light leaks. " +
                    "Bottom-left, overlapping the collage: the title \"$t\" in giant white $font on a torn $accent brush-stroke stripe" +
                    (if (h.isNotBlank()) ", the word(s) \"$h\" the biggest" else "") + "."
            "CASEFILE" ->
                "Background: left half a dark rough concrete wall, right half bright and colourful, showing the place/object of the story. " +
                    "Left: an old torn paper photo taped to the wall showing ${el.substringBefore(",")}, with a black label box across it reading \"$t\" in bold red letters. " +
                    "Centre: $who, waist-up, $mood. " +
                    (if (right.isNotBlank()) "Right: ${el.substringAfter(",", el).trim()} with a bright yellow label box reading \"$right\" in black bold letters. " else "Right: ${el.substringAfter(",", el).trim()}. ") +
                    "A thick dashed yellow arrow goes from the photo, behind the character, to the right side."
            "WARNING" ->
                "Background: $el, with a dramatic red-tinted colour grade. " +
                    "Top centre: a rusty metal sign hanging on two chains reading \"${left.ifBlank { "BEWARE!" }}\", and a red-and-white warning triangle icon beside it. " +
                    "Right: $who, head and shoulders, $mood. " +
                    "Bottom, full width: the title \"$t\" in two lines of $font — first line golden-yellow gradient, second line white$hl."
            "FACEOFF" ->
                "Left: $who, waist-up, $mood. Right: a big dramatic close-up of the opposing side / main figure of the story (${el.substringBefore(",").trim()}), serious and intense. " +
                    "Centre, between them: an intense action scene of $el. " +
                    run {
                        val main = if (h.isNotBlank()) t.replace(h, "", ignoreCase = true).replace(Regex("\\s+"), " ").trim() else ""
                        if (main.isNotBlank()) "Top centre: the title \"$main\" in white $font, and below it the word(s) \"$h\" in letter-spaced $accent capitals between two thin $accent dashes."
                        else "Top centre: the title \"$t\" in white $font$hl."
                    }
            "BIGWORD" ->
                "Right 50%: $who, waist-up, $mood. Left and behind: a vintage photo-collage of $el with a warm sepia/film texture. " +
                    "Bottom, across the full width and overlapping the character's chest: the giant word(s) \"$t\" in white $font with dark speckles$hl."
            "MAP" ->
                "Left 60%: the map shape of the region of the story filled in deep red with texture, barbed wire or key symbols on it, and small cut-out figures of $el above it. " +
                    "Over the map: the title \"$t\" in massive white $font$hl, stamped on a dark box. " +
                    "Right: $who, head and shoulders, $mood. Background: dark smoky red."
            "DOODLE" ->
                "Pure white background. Left 50%: the words \"$t\" stacked in 3-4 lines of huge black $font, the word(s) \"${h.ifBlank { t.split(' ').last() }}\" in bright red. " +
                    "Right: one big, simple, striking hand-drawn illustration of the idea: $el — clean black ink outlines with a few red accents. " +
                    "$who drawn smaller in the same doodle style next to it, $mood. Lots of clean white space."
            "SPLIT" ->
                "Background split vertically in two: left half bold red, right half bold blue. " +
                    "The two sides of the idea mirrored: ${if (left.isNotBlank() && right.isNotBlank()) "left \"$left\", right \"$right\" in bold white letters at the top of each half; " else ""}$el, " +
                    "with big symbolic shadows behind them showing the hidden truth. $who in the middle in a clean flat-illustration style, $mood. " +
                    "Title \"$t\" at the top centre in white $font with a black outline$hl."
            else -> // CARTOON
                "Clean white / very light background. Top: the title \"$t\" across the width in heavy black $font$hl. " +
                    "Below: $who as a lively cartoon character doing a funny metaphor action that shows the idea: $el — speed lines, sweat drops, playful details, $mood."
        }
        val charLine = if (withCharacter)
            "Use the attached image ONLY as the reference for MY CHARACTER: keep exactly the same face, hair, beard, skin tone, glasses and outfit, drawn " +
                "${opt(CHAR_STYLES, look.charStyle).text}, so viewers recognise the same person in every video. Do not copy the background of the attached image."
        else ""
        val mark = opt(MARKS, look.mark)
        val markText = when (mark.id) {
            "NONE" -> ""
            "TAG" -> if (look.name.isBlank()) "" else mark.text.format(accent, look.name.trim())
            else -> if (mark.text.contains("%s")) mark.text.format(accent) else mark.text
        }
        val dark = d.family == "DOCU"
        return buildString {
            append("Create a YouTube thumbnail image, landscape 16:9 (1280x720).\n\n")
            if (charLine.isNotEmpty()) append(charLine).append("\n\n")
            append("Design — ").append(d.label).append(": ").append(recipe).append("\n\n")
            append("My channel signature (the same in all my thumbnails, keep it): accent colour $accent for highlights and glows")
            if (markText.isNotBlank()) append("; ").append(markText)
            append("; ").append(opt(GRADES, if (dark) "GRUNGE" else "CLEAN").text).append(". ")
            append("Make it look like my own channel's style — do not copy any other channel's thumbnail.\n\n")
            append("Look: ")
            append(if (dark) "cinematic, high contrast, dramatic colour grading, strong subject separation, faces sharp and expressive, "
                else "bold, simple and clean, strong black outlines, very high contrast, ")
            append("a few big elements only, nothing small or cluttered, readable on a small phone screen. Keep the bottom-right corner free (the video length shows there).\n\n")
            append("Text rules: write ONLY the words given in quotes above, spelled exactly like that, nothing else — no extra words, no logos, no watermark.")
            if ((t + left + right).any { it in 'ऀ'..'ॿ' }) append(" The words are in Hindi (Devanagari) — render every letter and matra correctly.")
        }.replace(Regex("\n{3,}"), "\n\n").trim()
    }
}
