package com.gk.toonstudio.tts

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.gk.toonstudio.audio.Pcm
import com.gk.toonstudio.audio.Wav
import com.gk.toonstudio.model.CharacterSpec
import com.gk.toonstudio.model.Line
import com.gk.toonstudio.model.Plan
import com.gk.toonstudio.render.Timeline
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume

/** Gemini TTS ki prebuilt awaazein (Google AI Studio). */
object GeminiVoices {
    val all = listOf(
        "Zephyr" to "Bright", "Puck" to "Upbeat", "Charon" to "Informative", "Kore" to "Firm",
        "Fenrir" to "Excitable", "Leda" to "Youthful", "Orus" to "Firm", "Aoede" to "Breezy",
        "Callirrhoe" to "Easy-going", "Autonoe" to "Bright", "Enceladus" to "Breathy", "Iapetus" to "Clear",
        "Umbriel" to "Easy-going", "Algieba" to "Smooth", "Despina" to "Smooth", "Erinome" to "Clear",
        "Algenib" to "Gravelly", "Rasalgethi" to "Informative", "Laomedeia" to "Upbeat", "Achernar" to "Soft",
        "Alnilam" to "Firm", "Schedar" to "Even", "Gacrux" to "Mature", "Pulcherrima" to "Forward",
        "Achird" to "Friendly", "Zubenelgenubi" to "Casual", "Vindemiatrix" to "Gentle", "Sadachbia" to "Lively",
        "Sadaltager" to "Knowledgeable", "Sulafat" to "Warm",
    )
}

class TtsException(
    msg: String,
    val retryAfterSec: Int? = null,
    val fatal: Boolean = false,
    val modelMissing: Boolean = false,
    val badRequestBody: String? = null,
) : Exception(msg)

class GeminiTts(private val apiKey: String, val model: String) {
    companion object {
        const val DEFAULT_MODEL = "gemini-3.8-flash-tts"

        /** 2.5 / 3.1 jaise purane models jo style text ke andar lete the. */
        fun isLegacy(m: String) = Regex("gemini-(1|2|3\\.[0-7])[.-]").containsMatchIn(m)

        /** Key par mile TTS models mein se sabse naya (lite aur preview ko kam tarjeeh). */
        fun pickLatest(models: List<String>): String? = models.maxByOrNull { m ->
            val v = Regex("gemini-(\\d+(?:\\.\\d+)?)").find(m)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
            v * 100 - (if ("lite" in m) 5 else 0) - (if ("preview" in m) 2 else 0) - (if ("pro" in m) 1 else 0)
        }
    }

    private val json = Json { ignoreUnknownKeys = true }

    fun langNote(lang: String) = when (lang.lowercase()) {
        "hindi" -> "natural Hindi with an Indian accent"
        "english" -> "clear, natural English"
        else -> "natural Hinglish (Hindi mixed with English words) with an Indian accent"
    }

    /** Style ki ek line: character ka andaaz + tone + language. */
    fun styleFor(style: String, tone: String, lang: String) = buildString {
        append(style.ifBlank { "a friendly cartoon character" })
        if (tone.isNotBlank()) append(", ").append(tone)
        append(", speaking ").append(langNote(lang))
    }

    /**
     * Ek line bolwata hai. Lautata hai mono PCM.
     * Gemini 3.8+ TTS text ko shabd-ba-shabd padhta hai, isliye style "speechMetadata" mein jaata hai.
     * Purane models (2.5 / 3.1) ke liye style text ke aage likha jaata hai.
     */
    fun speak(text: String, voice: String, style: String, tone: String, lang: String): Pcm {
        val st = styleFor(style, tone, lang)
        return try {
            request(text, voice, st, legacy = isLegacy(model))
        } catch (e: TtsException) {
            // agar server speechMetadata nahi samjha, purane tareeke se ek baar aur
            if (!isLegacy(model) && e.badRequestBody?.contains("speechMetadata", ignoreCase = true) == true) request(text, voice, st, legacy = true)
            else throw e
        }
    }

    private fun request(text: String, voice: String, style: String, legacy: Boolean): Pcm {
        val part = buildJsonObject {
            if (legacy) put("text", "Speak as $style. Read only the line after the colon: $text")
            else {
                put("text", text)
                putJsonObject("speechMetadata") { put("style", style) }
            }
        }
        val body = buildJsonObject {
            putJsonArray("contents") { add(buildJsonObject { put("role", "user"); putJsonArray("parts") { add(part) } }) }
            putJsonObject("generationConfig") {
                put("responseModalities", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive("AUDIO")) })
                putJsonObject("speechConfig") {
                    putJsonObject("voiceConfig") { putJsonObject("prebuiltVoiceConfig") { put("voiceName", voice) } }
                }
            }
        }.toString()
        val (code, resp) = post("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent", body)
        if (code == 429) {
            val retry = Regex("\"retryDelay\"\\s*:\\s*\"(\\d+)").find(resp)?.groupValues?.get(1)?.toIntOrNull()
            val daily = resp.contains("PerDay", ignoreCase = true)
            throw TtsException(if (daily) "Daily free limit reached (429). Try again tomorrow or enable billing." else "Rate limit (429), retrying after a pause.", retry ?: 30, fatal = daily)
        }
        if (code == 404) throw TtsException("Model '$model' not found. Tap 'Check key' in Settings to pick the latest model.", fatal = true, modelMissing = true)
        if (code == 400) throw TtsException("Request rejected (400): ${resp.take(300)}", fatal = true, badRequestBody = resp)
        if (code == 401 || code == 403) throw TtsException("API key looks wrong ($code): ${resp.take(300)}", fatal = true)
        if (code !in 200..299) throw TtsException("Server error $code: ${resp.take(200)}", retryAfterSec = 10)
        val root = json.parseToJsonElement(resp).jsonObject
        val inline = root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject?.get("content")?.jsonObject
            ?.get("parts")?.jsonArray?.firstOrNull { (it as JsonObject).containsKey("inlineData") }?.jsonObject?.get("inlineData")?.jsonObject
            ?: throw TtsException("No audio in the response: ${resp.take(200)}", retryAfterSec = 5)
        val mime = inline["mimeType"]?.jsonPrimitive?.content ?: "audio/L16;rate=24000"
        val rate = Regex("rate=(\\d+)").find(mime)?.groupValues?.get(1)?.toIntOrNull() ?: 24000
        val bytes = java.util.Base64.getDecoder().decode(inline["data"]!!.jsonPrimitive.content)
        return Wav.fromRawLE(bytes, rate)
    }

    /** API key se TTS wale models ki list (Settings mein "Check" button). */
    fun listTtsModels(): List<String> {
        val (code, resp) = get("https://generativelanguage.googleapis.com/v1beta/models?pageSize=200")
        if (code !in 200..299) throw TtsException("Key check fail ($code): ${resp.take(200)}", fatal = true)
        val root = json.parseToJsonElement(resp).jsonObject
        return root["models"]?.jsonArray?.mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.content?.removePrefix("models/") }
            ?.filter { it.contains("tts") } ?: emptyList()
    }

    private fun post(url: String, body: String): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = "POST"; c.doOutput = true
        c.connectTimeout = 30000; c.readTimeout = 120000
        c.setRequestProperty("Content-Type", "application/json")
        c.setRequestProperty("x-goog-api-key", apiKey)
        c.outputStream.use { it.write(body.toByteArray()) }
        val code = c.responseCode
        val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        return Pair(code, text)
    }

    private fun get(url: String): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("x-goog-api-key", apiKey)
        c.connectTimeout = 20000; c.readTimeout = 30000
        val code = c.responseCode
        val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        return Pair(code, text)
    }
}

/** Phone ka apna (offline, unlimited, free) TTS. Awaaz thodi robotic, par backup ke liye badhiya. */
class DeviceTts(private val ctx: Context) {
    private var tts: TextToSpeech? = null

    suspend fun init(): Boolean = suspendCancellableCoroutine { cont ->
        var engine: TextToSpeech? = null
        engine = TextToSpeech(ctx) { status ->
            tts = engine
            if (cont.isActive) cont.resume(status == TextToSpeech.SUCCESS)
        }
    }

    suspend fun speak(text: String, lang: String, pitch: Float, rate: Float, out: File): Pcm {
        val t = tts ?: throw TtsException("Phone TTS did not start", fatal = true)
        t.language = if (lang.lowercase() == "english") Locale("en", "IN") else Locale("hi", "IN")
        t.setPitch(pitch); t.setSpeechRate(rate)
        val id = UUID.randomUUID().toString()
        val ok = suspendCancellableCoroutine { cont: CancellableContinuation<Boolean> ->
            t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) { if (utteranceId == id && cont.isActive) cont.resume(true) }
                @Deprecated("old api") override fun onError(utteranceId: String?) { if (utteranceId == id && cont.isActive) cont.resume(false) }
            })
            out.parentFile?.mkdirs()
            t.synthesizeToFile(text, null, out, id)
        }
        if (!ok) throw TtsException("Phone TTS failed")
        return Wav.read(out)
    }

    fun shutdown() { tts?.shutdown(); tts = null }
}

data class VoiceJob(val key: String, val line: Line, val spec: CharacterSpec?, val hash: String)

data class VoiceSettings(
    val engine: String = "gemini",
    val apiKey: String = "",
    val model: String = GeminiTts.DEFAULT_MODEL,
    /** do requests ke beech kam se kam itne second (free tier ki limit ke liye) */
    val gapSeconds: Float = 21f,
)

/**
 * Plan ki har line ki awaaz banata hai aur cache karta hai. Line badli to sirf wahi dobara banegi.
 * Beech mein ruk gaya (limit/internet) to agli baar wahin se shuru hota hai.
 */
class VoiceGenerator(private val ctx: Context, private val cacheDir: File) {

    fun jobs(plan: Plan, chars: Map<String, CharacterSpec>, vs: VoiceSettings): List<VoiceJob> {
        val list = ArrayList<VoiceJob>()
        plan.scenes.forEachIndexed { si, sc ->
            sc.lines.forEachIndexed { li, ln ->
                val spec = chars[ln.who] ?: chars["narrator"]
                val v = spec?.voice
                val engineKey = if (vs.engine == "gemini") "g|${vs.model}|${v?.name}|${v?.style}" else "d|${v?.pitch}|${v?.rate}"
                val h = sha1("$engineKey|${ln.tone}|${plan.voiceLanguage}|${ln.say}")
                list.add(VoiceJob(Timeline.lineKey(si, li), ln, spec, h))
            }
        }
        return list
    }

    fun fileFor(job: VoiceJob) = File(cacheDir, "${job.hash}.wav")

    /** Jo lines ki awaaz ban chuki hai unki file. */
    fun ready(jobs: List<VoiceJob>): Map<String, File> =
        jobs.mapNotNull { j -> fileFor(j).takeIf { it.exists() && it.length() > 100 }?.let { j.key to it } }.toMap()

    suspend fun generate(
        plan: Plan,
        jobs: List<VoiceJob>,
        vs: VoiceSettings,
        onProgress: (done: Int, total: Int, msg: String) -> Unit,
        onlyKeys: Set<String>? = null,
    ) {
        val todo = jobs.filter { (onlyKeys == null || it.key in onlyKeys) && (onlyKeys != null || !fileFor(it).exists()) }
        val total = jobs.size
        var done = jobs.size - todo.size
        onProgress(done, total, if (todo.isEmpty()) "All voices are already ready" else "Starting…")
        val device = if (vs.engine == "device") DeviceTts(ctx).also { if (!it.init()) throw TtsException("No TTS engine found on this phone", fatal = true) } else null
        val gem = if (vs.engine == "gemini") {
            if (vs.apiKey.isBlank()) throw TtsException("Add your Google AI Studio API key in Settings", fatal = true)
            GeminiTts(vs.apiKey.trim(), vs.model.trim())
        } else null
        var lastCall = 0L
        try {
            for (job in todo) {
                val v = job.spec?.voice
                val who = job.spec?.name ?: job.line.who
                var attempt = 0
                while (true) {
                    try {
                        val pcm = if (gem != null) {
                            val wait = (vs.gapSeconds * 1000).toLong() - (System.currentTimeMillis() - lastCall)
                            if (wait > 0 && lastCall > 0) { onProgress(done, total, "Waiting ${wait / 1000}s for the free limit…"); delay(wait) }
                            onProgress(done, total, "$who is speaking…")
                            lastCall = System.currentTimeMillis()
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                gem.speak(job.line.say, v?.name ?: "Puck", v?.style ?: "", job.line.tone, plan.voiceLanguage)
                            }
                        } else {
                            onProgress(done, total, "$who (phone TTS)…")
                            device!!.speak(job.line.say, plan.voiceLanguage, v?.pitch ?: 1f, v?.rate ?: 1f, File(cacheDir, "tmp.wav"))
                        }
                        Wav.write(fileFor(job), Wav.trimSilence(pcm))
                        break
                    } catch (e: TtsException) {
                        if (e.fatal || attempt >= 4) throw e
                        attempt++
                        val sec = e.retryAfterSec ?: 15
                        onProgress(done, total, "${e.message} (retrying in ${sec}s)")
                        delay(sec * 1000L)
                    } catch (e: java.io.IOException) {
                        if (attempt >= 4) throw TtsException("Internet problem: ${e.message}", fatal = true)
                        attempt++
                        onProgress(done, total, "Internet problem, retrying in 10s…")
                        delay(10000)
                    }
                }
                done++
                onProgress(done, total, "$done / $total ready")
            }
        } finally {
            device?.shutdown()
        }
    }

    companion object {
        fun sha1(s: String): String = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }.take(20)
    }
}
