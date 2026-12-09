package com.gk.voicetwin.script

/**
 * Roman Hinglish → Devanagari, so "aaj ka video bahut amazing hai" is spoken with real Hindi sounds:
 * "आज का video बहुत amazing है". Common Hinglish words come from a dictionary, real English words
 * stay in English, everything else goes through phonetic rules.
 */
class Transliterator(private val isEnglish: (String) -> Boolean = { false }) {

    companion object {
        val COMMON: Map<String, String> = mapOf(
            "hai" to "है", "hain" to "हैं", "hai." to "है", "ho" to "हो", "hu" to "हूँ", "hoon" to "हूँ", "hun" to "हूँ", "huu" to "हूँ",
            "tha" to "था", "thi" to "थी", "thay" to "थे", "hoga" to "होगा", "hogi" to "होगी", "honge" to "होंगे", "hota" to "होता",
            "hoti" to "होती", "hote" to "होते", "ka" to "का", "ki" to "की", "ke" to "के", "ko" to "को", "se" to "से", "me" to "में",
            "mein" to "में", "mai" to "मैं", "main" to "मैं", "mera" to "मेरा", "meri" to "मेरी", "mere" to "मेरे", "mujhe" to "मुझे",
            "hum" to "हम", "hame" to "हमें", "humein" to "हमें", "hamara" to "हमारा", "hamari" to "हमारी", "tum" to "तुम",
            "tumhe" to "तुम्हें", "tumhara" to "तुम्हारा", "aap" to "आप", "aapka" to "आपका", "aapki" to "आपकी", "aapke" to "आपके",
            "aapko" to "आपको", "ye" to "ये", "yeh" to "यह", "wo" to "वो", "woh" to "वह", "vo" to "वो", "is" to "इस", "us" to "उस",
            "ise" to "इसे", "use" to "उसे", "isko" to "इसको", "usko" to "उसको", "inhe" to "इन्हें", "unhe" to "उन्हें", "kya" to "क्या",
            "kyu" to "क्यों", "kyun" to "क्यों", "kyon" to "क्यों", "kaise" to "कैसे", "kaisa" to "कैसा", "kaisi" to "कैसी", "kab" to "कब",
            "kahan" to "कहाँ", "kaha" to "कहा", "kaun" to "कौन", "kitna" to "कितना", "kitni" to "कितनी", "kitne" to "कितने",
            "nahi" to "नहीं", "nahin" to "नहीं", "nhi" to "नहीं", "na" to "ना", "haan" to "हाँ", "ha" to "हाँ", "ji" to "जी",
            "bahut" to "बहुत", "bohot" to "बहुत", "bhot" to "बहुत", "accha" to "अच्छा", "acha" to "अच्छा", "achha" to "अच्छा",
            "achhi" to "अच्छी", "acchi" to "अच्छी", "ache" to "अच्छे", "acche" to "अच्छे", "aaj" to "आज", "kal" to "कल", "abhi" to "अभी",
            "phir" to "फिर", "fir" to "फिर", "toh" to "तो", "to" to "तो", "bhi" to "भी", "sirf" to "सिर्फ", "bas" to "बस", "aur" to "और",
            "ya" to "या", "lekin" to "लेकिन", "magar" to "मगर", "par" to "पर", "agar" to "अगर", "kyunki" to "क्योंकि", "isliye" to "इसलिए",
            "sab" to "सब", "sabhi" to "सभी", "kuch" to "कुछ", "koi" to "कोई", "ek" to "एक", "do" to "दो", "teen" to "तीन", "char" to "चार",
            "paanch" to "पाँच", "dost" to "दोस्त", "dosto" to "दोस्तो", "doston" to "दोस्तों", "yaar" to "यार", "bhai" to "भाई",
            "bhaiyo" to "भाइयो", "behno" to "बहनो", "log" to "लोग", "logo" to "लोगों", "logon" to "लोगों", "zaroor" to "ज़रूर",
            "jarur" to "ज़रूर", "zarur" to "ज़रूर", "jaroor" to "ज़रूर", "dekho" to "देखो", "dekhna" to "देखना", "dekhiye" to "देखिए",
            "dekhte" to "देखते", "dekha" to "देखा", "chalo" to "चलो", "chaliye" to "चलिए", "shuru" to "शुरू", "karte" to "करते",
            "karna" to "करना", "karo" to "करो", "kariye" to "करिए", "kar" to "कर", "kiya" to "किया", "karenge" to "करेंगे",
            "raha" to "रहा", "rahi" to "रही", "rahe" to "रहे", "gaya" to "गया", "gayi" to "गई", "gaye" to "गए", "aaya" to "आया",
            "aayi" to "आई", "aaye" to "आए", "jaana" to "जाना", "jana" to "जाना", "jao" to "जाओ", "aana" to "आना", "dena" to "देना",
            "lena" to "लेना", "bolo" to "बोलो", "bata" to "बता", "batao" to "बताओ", "batana" to "बताना", "samjho" to "समझो",
            "pata" to "पता", "sach" to "सच", "sahi" to "सही", "galat" to "गलत", "naya" to "नया", "nayi" to "नई", "purana" to "पुराना",
            "bada" to "बड़ा", "badi" to "बड़ी", "chhota" to "छोटा", "chota" to "छोटा", "zyada" to "ज़्यादा", "jyada" to "ज़्यादा",
            "kam" to "कम", "pehle" to "पहले", "baad" to "बाद", "saath" to "साथ", "sath" to "साथ", "liye" to "लिए", "wala" to "वाला",
            "wali" to "वाली", "wale" to "वाले", "dil" to "दिल", "pyaar" to "प्यार", "pyar" to "प्यार", "khush" to "खुश", "dukh" to "दुख",
            "gussa" to "गुस्सा", "raaz" to "राज़", "kahani" to "कहानी", "duniya" to "दुनिया", "zindagi" to "ज़िंदगी", "paisa" to "पैसा",
            "paise" to "पैसे", "ghar" to "घर", "waqt" to "वक़्त", "samay" to "समय", "din" to "दिन", "raat" to "रात", "kamaal" to "कमाल",
            "kamal" to "कमाल", "zabardast" to "ज़बरदस्त", "jabardast" to "ज़बरदस्त", "shandaar" to "शानदार", "mast" to "मस्त",
            "namaste" to "नमस्ते", "namaskar" to "नमस्कार", "shukriya" to "शुक्रिया", "dhanyavaad" to "धन्यवाद", "achanak" to "अचानक",
            "tera" to "तेरा", "teri" to "तेरी", "tere" to "तेरे", "suno" to "सुनो", "socho" to "सोचो", "aage" to "आगे",
            "peeche" to "पीछे", "piche" to "पीछे", "upar" to "ऊपर", "neeche" to "नीचे", "andar" to "अंदर", "bahar" to "बाहर",
            "sabse" to "सबसे", "jaise" to "जैसे", "waise" to "वैसे", "matlab" to "मतलब", "dekhiye" to "देखिए", "suniye" to "सुनिए",
            "channel" to "channel", "subscribe" to "subscribe", "video" to "video", "like" to "like", "share" to "share",
        )
        private val VOWELS = listOf(
            "aa" to ("आ" to "ा"), "ai" to ("ऐ" to "ै"), "au" to ("औ" to "ौ"), "ee" to ("ई" to "ी"), "ii" to ("ई" to "ी"),
            "oo" to ("ऊ" to "ू"), "uu" to ("ऊ" to "ू"), "ei" to ("ऐ" to "ै"), "a" to ("अ" to ""), "i" to ("इ" to "ि"),
            "u" to ("उ" to "ु"), "e" to ("ए" to "े"), "o" to ("ओ" to "ो"),
        )
        private val CONS = listOf(
            "chh" to "छ", "kh" to "ख", "gh" to "घ", "ch" to "च", "jh" to "झ", "th" to "थ", "dh" to "ध", "ph" to "फ", "bh" to "भ",
            "sh" to "श", "ng" to "ंग", "k" to "क", "g" to "ग", "c" to "क", "j" to "ज", "t" to "त", "d" to "द", "n" to "न", "p" to "प",
            "f" to "फ़", "b" to "ब", "m" to "म", "y" to "य", "r" to "र", "l" to "ल", "v" to "व", "w" to "व", "s" to "स", "h" to "ह",
            "z" to "ज़", "q" to "क़", "x" to "क्स",
        )
    }

    fun word(w: String): String {
        val lw = w.lowercase()
        COMMON[lw]?.let { return it }
        if (isEnglish(lw) || w.any { it.isUpperCase() } && w.length > 1 && w.all { it.isUpperCase() }) return w  // English word or acronym
        return rules(lw)
    }

    fun text(t: String): String = Regex("[A-Za-z]+").replace(t) { word(it.value) }

    private fun rules(w: String): String {
        val sb = StringBuilder()
        var i = 0
        var prevCons = false
        while (i < w.length) {
            val v = VOWELS.firstOrNull { w.startsWith(it.first, i) }
            if (v != null) {
                val last = i + v.first.length >= w.length
                var (indep, matra) = v.second
                if (v.first == "a" && last && prevCons) matra = "ा"          // final -a is long in Hinglish (dekhna → देखना)
                if (v.first == "i" && last && prevCons) matra = "ी"          // final -i is long (hindi → हिंदी)
                sb.append(if (prevCons) matra else indep)
                prevCons = false; i += v.first.length; continue
            }
            val c = CONS.firstOrNull { w.startsWith(it.first, i) }
            if (c != null) {
                val next = i + c.first.length
                // n before another consonant, or a final n after ai/ee, is a nasal (hindi → हिंदी, hain → हैं)
                if (c.first == "n" && (next < w.length && VOWELS.none { w.startsWith(it.first, next) } && w[next] != 'y' && w[next] != 'h')) {
                    sb.append("ं"); prevCons = false; i = next; continue
                }
                if (c.first == "n" && next == w.length && (w.endsWith("ain") || w.endsWith("een") || w.endsWith("oon"))) {
                    sb.append("ं"); prevCons = false; i = next; continue
                }
                sb.append(c.second); prevCons = c.first != "ng"; i = next; continue
            }
            sb.append(w[i]); prevCons = false; i++
        }
        return sb.toString()
    }
}
