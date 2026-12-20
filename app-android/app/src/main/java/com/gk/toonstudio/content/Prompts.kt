package com.gk.toonstudio.content

import com.gk.toonstudio.model.AppJson
import com.gk.toonstudio.model.CharacterSpec
import com.gk.toonstudio.model.Plan
import com.gk.toonstudio.render.Actions
import com.gk.toonstudio.render.Backgrounds
import com.gk.toonstudio.render.Emotions
import kotlin.random.Random

data class StoryFormat(val id: String, val name: String, val howTo: String, val bgHint: String)

/**
 * Har video alag lage, isliye kahani ka "format" + ek "twist" + humour style chuna jata hai.
 * Inhe badal kar ek hi topic par bhi bilkul nayi video ban sakti hai.
 */
object Formats {
    val all = listOf(
        StoryFormat("reactions", "Organ Reactions (classic)", "Organs react to the topic step by step with funny banter, facts and numbers, like a cartoon explainer.", "pink_hills, sky_hill, warm_orange"),
        StoryFormat("timeline", "Day-by-Day Timeline", "Show the change over time with scene cards like DAY 1, DAY 7, DAY 30. Each card shows what changes in which organ.", "pink_hills, inside_body, mint_meadow"),
        StoryFormat("court", "Courtroom Drama", "The villain (food/habit) is on trial. Dimag is the judge, organs are witnesses with evidence (stats). Verdict at the end.", "courtroom"),
        StoryFormat("news", "Breaking News", "An organ anchors a TV news show inside the body with breaking-news banners, live reports from other organs and expert interviews.", "news_studio, inside_body"),
        StoryFormat("gameshow", "Quiz Game Show", "A quiz show: host asks questions, organs compete to answer, the audience learns facts. Wrong answers are funny.", "game_stage"),
        StoryFormat("detective", "Detective Mystery", "Something is wrong in the body. A detective organ investigates clues and suspects, and reveals the culprit at the end.", "night, inside_body, lab"),
        StoryFormat("classroom", "Classroom", "Dimag teaches a class, other organs are naughty students asking questions. Explain with a chart on the board.", "classroom"),
        StoryFormat("filmy", "Bollywood Filmy Drama", "Over-the-top Bollywood style drama with emotional dialogues, a villain entry, a hero rescue and a happy ending.", "purple_dream, night, pink_hills"),
        StoryFormat("sports", "Live Sports Commentary", "Organs vs the villain as a cricket/kabaddi match with energetic commentary and a scoreboard.", "game_stage, mint_meadow"),
        StoryFormat("lab", "Myth Busters Lab", "Organs test a claim in a science lab with experiments and charts, then declare MYTH or TRUTH.", "lab, white"),
        StoryFormat("interview", "Celebrity Interview", "A talk-show host interviews one organ as a celebrity guest, with surprise calls from other organs.", "news_studio, game_stage"),
        StoryFormat("horror", "Spooky Night Story", "A light, funny spooky story at night inside the body where the 'ghost' turns out to be a bad habit.", "night"),
        StoryFormat("before_after", "Before vs After", "Split the story into BEFORE and AFTER, showing the same organs in both situations with contrasting emotions.", "sky_hill, inside_body"),
        StoryFormat("family", "Desi Family Drama", "Organs behave like a desi joint family: elder brother Liver, strict didi Kidney, foodie Pet, with family-style arguments.", "kitchen, pink_hills"),
    )

    val twists = listOf(
        "End with a surprise twist that changes how we see the villain.",
        "One organ completely misunderstands everything, as a running gag.",
        "The villain turns good at the end after learning a lesson.",
        "End with a quick 3-tip summary shown as on-screen tips.",
        "End with a cliffhanger question that makes viewers comment.",
        "A tiny new character shows up mid-story and steals the show.",
        "Include one shocking number that everyone reacts to.",
        "Tell part of the story as a flashback.",
        "Two organs compete to prove who is more affected.",
        "Narrator gets interrupted by organs in a funny way.",
    )
    val humours = listOf("desi family banter", "witty sarcasm", "wholesome and sweet", "filmy and dramatic", "slapstick and silly", "smart and punny")

    fun randomTwist(r: Random = Random) = twists[r.nextInt(twists.size)]
    fun randomHumour(r: Random = Random) = humours[r.nextInt(humours.size)]
}

object Prompts {
    /** Duration se lagbhag kitne shabd aur lines. */
    fun budget(seconds: Int): Triple<Int, Int, Int> {
        val words = (seconds * 2.3f).toInt()
        val lines = (words / 11).coerceAtLeast(4)
        val scenes = (seconds / 40).coerceIn(2, 14)
        return Triple(words, lines, scenes)
    }

    fun planPrompt(
        topic: String,
        seconds: Int,
        shorts: Boolean,
        format: StoryFormat,
        twist: String,
        humour: String,
        voiceLang: String,
        chars: List<CharacterSpec>,
        extraNotes: String,
    ): String {
        val (words, lines, scenes) = budget(seconds)
        val cast = chars.joinToString("\n") { c ->
            val who = if (c.invisible) " (invisible narrator, only voice)" else ""
            "- id \"${c.id}\": ${c.name}$who. ${c.role}. ${c.personality}" + (if (c.catchphrase.isNotBlank()) " Catchphrase: \"${c.catchphrase}\"." else "")
        }
        val sayRule = when (voiceLang) {
            "hindi" -> "\"say\" must be natural spoken Hindi written in Devanagari script."
            "english" -> "\"say\" must be natural spoken English (simple words, Indian context)."
            else -> "\"say\" must be natural spoken Hinglish written in DEVANAGARI script, keeping English words (like challenge, focus, oxygen) in English letters. This mixed script gives the best voice pronunciation."
        }
        return """
You are a top YouTube scriptwriter for a funny, educational animated channel where cute cartoon ORGANS talk (similar genre to "Your organs when you quit sugar"). Write a COMPLETE video plan as JSON for my animation app.

TOPIC: $topic
LENGTH: about ${seconds}s (${if (shorts) "vertical YouTube Short, fast hook in first 2 seconds" else "YouTube video"}). Aim for about $words spoken words in total, around $lines lines across about $scenes scenes.
STORY FORMAT: ${format.name}. ${format.howTo}
TWIST: $twist
HUMOUR STYLE: $humour
VOICE LANGUAGE: $voiceLang
${if (extraNotes.isNotBlank()) "EXTRA NOTES FROM ME: $extraNotes\n" else ""}
CHARACTERS YOU CAN USE (keep their personalities consistent, they appear in every video):
$cast

If the story truly needs a character that is not in this list (for example a new food villain), you may add up to 2 in "newCharacters" (format below), and then use their id.

RULES
1. Strong hook in the first line. Every line short and punchy (max ~20 words), one speaker per line.
2. Facts must be scientifically correct and not exaggerated. No dangerous advice. Give real-sounding but safe numbers only when they are well known. Add one gentle line that this is general information, not medical advice, when the topic is medical.
3. Make it feel NEW: fresh jokes, no generic filler, characters react to each other, use the twist.
4. $sayRule
5. Every line needs captions in all 3 languages in "cap": en (English), hi (Hindi in Devanagari), hinglish (Hindi in Roman letters).
6. On-screen text, cards and chart titles also need all 3 languages (en, hi, hinglish). Keep them very short (1-5 words).
7. Use 2-5 visible characters per scene. The narrator can speak in any scene.
8. Use "onScreen" items for key numbers (style "stat"), labels over characters ("label" with "on"), news banners ("banner"), tips ("tip") and headings ("title"). Use a "chart" in 1-2 scenes when numbers change over time or compare.
9. Use "card" (like DAY 7, ROUND 2, FLASHBACK) to start scenes when it helps the story.
10. Output ONLY the JSON, no explanation, no markdown fences.

ALLOWED VALUES
- emotion: ${Emotions.all.joinToString(", ")}
- action: ${Actions.all.joinToString(", ")}
- fx (optional): sparkle, confetti, hearts, anger, sweat, zzz, question, exclaim, idea, fire, stars, music, steam, skull, money, check, cross, warning (or any single emoji)
- bg: ${Backgrounds.all.joinToString(", ")} (suggested for this format: ${format.bgHint})
- shot: auto, wide, close
- chart.type: line, bar, meter (0-100), counter
- prop (optional): one emoji held in hand, like "🍪" "🥤" "💧" "🚬" "🍔"

JSON FORMAT
{
  "title": {"en": "...", "hi": "...", "hinglish": "..."},
  "voiceLanguage": "$voiceLang",
  "scenes": [
    {
      "bg": "pink_hills",
      "card": {"en": "DAY 1", "hi": "दिन 1", "hinglish": "DAY 1"},
      "cast": ["dimag", "liver"],
      "onScreen": [
        {"style": "stat", "text": {"en": "3.8%", "hi": "3.8%", "hinglish": "3.8%"}, "sub": {"en": "liver fat", "hi": "लिवर फैट", "hinglish": "liver fat"}, "atLine": 1, "forLines": 2}
      ],
      "chart": {"type": "line", "title": {"en": "Blood sugar", "hi": "ब्लड शुगर", "hinglish": "Blood sugar"}, "values": [140, 120, 100, 95], "labels": ["D1", "D7", "D14", "D30"], "unit": "", "rider": "🚗", "atLine": 0},
      "lines": [
        {"who": "dimag", "say": "...", "tone": "shocked, fast", "emotion": "shocked", "action": "hands_up", "target": "liver", "fx": "exclaim", "prop": null, "shot": "auto",
         "reactions": {"liver": "scared"},
         "cap": {"en": "...", "hi": "...", "hinglish": "..."}}
      ]
    }
  ],
  "newCharacters": [],
  "youtube": {"title": "...", "description": "...", "tags": ["...", "..."], "thumbnailText": "2-4 BIG WORDS"}
}

newCharacters item format (only if needed): {"id": "lowercase_id", "name": "...", "nameHi": "...", "role": "...", "personality": "...", "catchphrase": "...", "body": "SVG path data drawn in a 0-100 box, body bottom near y=90", "fill": "#hex", "details": [{"path": "...", "stroke": "#hex"}], "face": {"x": 50, "y": 55, "size": 1.0, "eyeStyle": "round|oval|sleepy|sharp", "blush": false}, "limbs": {"armY": 58, "armLX": 14, "armRX": 86, "legY": 88, "legLX": 40, "legRX": 60}, "accessory": "none|glasses|crown|headband|cap|mustache|bow|tophat|sunhat|sunglasses", "voice": {"name": "one of: Zephyr, Puck, Charon, Kore, Fenrir, Leda, Orus, Aoede, Callirrhoe, Autonoe, Enceladus, Iapetus, Umbriel, Algieba, Despina, Erinome, Algenib, Rasalgethi, Laomedeia, Achernar, Alnilam, Schedar, Gacrux, Pulcherrima, Achird, Zubenelgenubi, Vindemiatrix, Sadachbia, Sadaltager, Sulafat", "style": "how the voice sounds"}}
""".trimIndent()
    }

    fun characterPrompt(idea: String, existing: List<CharacterSpec>): String {
        val example = existing.firstOrNull { it.id == "boond" } ?: existing.firstOrNull { !it.invisible }
        val ex = example?.let { AppJson.encodeToString(CharacterSpec.serializer(), it.copy(builtIn = false)) } ?: "{}"
        val taken = existing.joinToString(", ") { it.id }
        return """
Design ONE new cartoon character for my animated organ-cartoon channel. Return ONLY a JSON object (no markdown).

CHARACTER IDEA: $idea

STYLE RULES (very important for consistency with my other characters):
- The app draws the face (eyes, brows, mouth), arms and legs itself. You only design the BODY SHAPE as SVG path data.
- "body": one SVG path (M, L, C, Q, A, Z commands) inside a 0-100 x 0-100 box. Simple, bold, recognizable silhouette. Body bottom around y=88-94. Leave a smooth area for the face.
- "details": 1-5 extra paths for texture/highlights (stroke only, or small filled shapes), never covering the face area.
- "fill": a soft, cute pastel or bright colour (hex). Optional "outline" hex.
- "face": x,y = centre of the face inside the body; size 0.8-1.1; eyeStyle round|oval|sleepy|sharp (sharp = villain); blush true/false.
- "limbs": armY = height where arms attach; armLX/armRX = left/right body edge at that height; legY = bottom of body; legLX/legRX = leg x positions.
- "accessory": none|glasses|crown|headband|cap|mustache|bow|tophat|sunhat|sunglasses, with "accessoryColor".
- "voice": "name" from: Zephyr, Puck, Charon, Kore, Fenrir, Leda, Orus, Aoede, Callirrhoe, Autonoe, Enceladus, Iapetus, Umbriel, Algieba, Despina, Erinome, Algenib, Rasalgethi, Laomedeia, Achernar, Alnilam, Schedar, Gacrux, Pulcherrima, Achird, Zubenelgenubi, Vindemiatrix, Sadachbia, Sadaltager, Sulafat. "style" describes how the voice sounds. "pitch" and "rate" (0.7-1.4) are for the offline voice.
- "id": short lowercase, not one of: $taken
- Give a fun desi "name", Hindi "nameHi", "role", "personality" (2 sentences) and a "catchphrase".

EXAMPLE OF AN EXISTING CHARACTER (same format):
$ex
""".trimIndent()
    }

    fun thumbnailPrompt(plan: Plan): String = """
Create a bright, high-contrast YouTube thumbnail (16:9) in a cute 2D cartoon style: big expressive cartoon organ characters with large white eyes and thin stick arms and legs on a pastel pink background. Huge bold white text with thick dark outline: "${plan.youtube.thumbnailText.ifBlank { plan.title.en }}". Topic: ${plan.title.en}. One character looks shocked, one is pointing at the text. Clean, uncluttered, readable on a phone.
""".trimIndent()
}

/** LLM ka jawab (JSON, kabhi kabhi ```json ke saath) padh kar Plan banata hai. */
object PlanParser {
    fun extractObject(raw: String): String {
        var s = raw.trim()
        s = s.replace(Regex("^```[a-zA-Z]*\\s*"), "").replace(Regex("```\\s*$"), "")
        val a = s.indexOf('{'); val b = s.lastIndexOf('}')
        if (a < 0 || b <= a) throw IllegalArgumentException("JSON nahi mila. Poora jawab copy karke paste karein.")
        return s.substring(a, b + 1)
            .replace('“', '"').replace('”', '"')
    }

    fun parse(raw: String): Plan = AppJson.decodeFromString(Plan.serializer(), extractObject(raw))

    fun parseCharacter(raw: String): CharacterSpec = AppJson.decodeFromString(CharacterSpec.serializer(), extractObject(raw))

    /** Galtiyan jo video ko kharab kar sakti hain, unki list (khali = sab theek). */
    fun check(plan: Plan, known: Set<String>): List<String> {
        val issues = ArrayList<String>()
        val ids = known + plan.newCharacters.map { it.id }
        if (plan.scenes.isEmpty()) issues.add("Plan mein koi scene nahi hai")
        plan.scenes.forEachIndexed { si, sc ->
            if (sc.lines.isEmpty()) issues.add("Scene ${si + 1} mein koi line nahi")
            sc.lines.forEachIndexed { li, ln ->
                if (ln.who !in ids) issues.add("Scene ${si + 1}, line ${li + 1}: character '${ln.who}' library mein nahi (narrator ki awaaz lagegi)")
                if (ln.say.isBlank()) issues.add("Scene ${si + 1}, line ${li + 1}: 'say' khali hai")
            }
            sc.cast.filter { it !in ids }.forEach { issues.add("Scene ${si + 1}: cast mein '$it' nahi mila") }
        }
        return issues
    }
}
