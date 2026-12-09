package com.gk.voicetwin.script

/**
 * Offline "emotion director": reads each sentence (English, Hindi or Hinglish) and picks an
 * emotion from punctuation and keywords. You can change any line afterwards.
 */
object AutoEmotion {
    private val excited = words("amazing awesome incredible wow best fantastic unbelievable insane epic super mind-blowing " +
        "subscribe like share bell kamaal kamal zabardast jabardast shandaar dhamakedar waah wah mast " +
        "कमाल ज़बरदस्त जबरदस्त शानदार धमाकेदार वाह मस्त अद्भुत सब्सक्राइब लाइक शेयर")
    private val happy = words("happy love great thank thanks beautiful glad enjoy fun smile welcome hello hi namaste dosto doston " +
        "khush pyaar shukriya dhanyavaad maza mazaa " +
        "खुश प्यार शुक्रिया धन्यवाद मज़ा मजा स्वागत नमस्ते दोस्तों दोस्तो हैलो")
    private val sad = words("sad cry cried crying died death dead lost alone lonely sorry unfortunately miss pain tears broke broken " +
        "dukh rona akela afsos maut toot " +
        "दुख दुःख रो रोना रोने अकेला अकेले अफसोस अफ़सोस मौत टूट टूटा आँसू आंसू दर्द")
    private val angry = words("angry hate dare stop nonsense liar cheat cheated furious enough worst " +
        "gussa bakwas chup dhokha " +
        "गुस्सा ग़ुस्सा बकवास चुप धोखा नफरत नफ़रत बस")
    private val suspense = words("suddenly secret mystery but however then dark nobody unknown strange waited " +
        "achanak raaz rahasya lekin magar par " +
        "अचानक राज़ राज रहस्य लेकिन मगर पर अंधेरा अजीब")
    private val serious = words("important remember note warning must careful truth fact never " +
        "dhyan zaroori jaruri sach " +
        "ध्यान ज़रूरी जरूरी सच सावधान चेतावनी याद")
    private val surprisedStart = words("what really seriously kya sach kyaa " + "क्या सच")
    private val calm = words("relax slowly peace calm breathe gently soft aaram dheere shanti " + "आराम धीरे शांति सुकून")

    private fun words(s: String) = s.split(" ").filter { it.isNotBlank() }.map { it.lowercase() }.toSet()

    private fun tokens(s: String) = s.lowercase().split(Regex("[^\\p{L}\\p{M}\\p{N}'-]+")).filter { it.isNotBlank() }

    fun emotionFor(sentence: String, index: Int): Emotion {
        val t = tokens(sentence)
        fun score(set: Set<String>) = t.count { it in set }
        val bang = sentence.contains('!')
        val question = sentence.contains('?')
        val ellipsis = sentence.contains("...") || sentence.contains('…')
        val scores = mapOf(
            Emotion.EXCITED to score(excited) * 2 + (if (bang) 1 else 0),
            Emotion.HAPPY to score(happy) * 2,
            Emotion.SAD to score(sad) * 2,
            Emotion.ANGRY to score(angry) * 2 + (if (bang && score(angry) > 0) 2 else 0),
            Emotion.SUSPENSE to score(suspense) + (if (ellipsis) 2 else 0),
            Emotion.SERIOUS to score(serious) * 2,
            Emotion.CALM to score(calm) * 2,
            Emotion.SURPRISED to (if (t.firstOrNull() in surprisedStart && (bang || question)) 3 else 0) + (if (bang && question) 2 else 0),
            Emotion.CURIOUS to (if (question) 2 else 0),
        )
        val best = scores.maxBy { it.value }
        return when {
            best.value <= 0 -> if (index == 0) Emotion.HAPPY else Emotion.NEUTRAL
            best.key == Emotion.HAPPY && bang -> Emotion.EXCITED
            else -> best.key
        }
    }

    /** Returns the script re-written with an emotion tag for every sentence (keeps your pauses/paragraphs). */
    fun tag(script: String): String {
        val segs = ScriptParser.parse(ScriptParser.stripTagsKeepPauses(script))
        val tagged = segs.mapIndexed { i, s ->
            val e = emotionFor(s.text, i)
            s.copy(emotion = e, pauseAfter = s.pauseAfter - s.emotion.pauseAfter + e.pauseAfter)
        }
        return ScriptParser.serialize(tagged)
    }
}
