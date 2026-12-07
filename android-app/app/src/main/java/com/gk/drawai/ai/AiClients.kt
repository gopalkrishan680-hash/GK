package com.gk.drawai.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.gk.drawai.data.AppSettings
import com.gk.drawai.data.ImageProviderType
import com.gk.drawai.model.Aspect
import com.gk.drawai.model.Project
import com.gk.drawai.model.Scene
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class HttpException(val code: Int, msg: String) : IOException(msg)

object Http {
    private fun open(url: String, headers: Map<String, String>, timeoutMs: Int): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 30_000
        c.readTimeout = timeoutMs
        c.setRequestProperty("User-Agent", "AIDrawStudio/1.0 (Android)")
        headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
        return c
    }

    private fun readOrThrow(c: HttpURLConnection): ByteArray {
        val code = c.responseCode
        if (code !in 200..299) {
            val err = runCatching { c.errorStream?.readBytes()?.toString(Charsets.UTF_8) }.getOrNull().orEmpty()
            throw HttpException(code, "HTTP $code: ${err.take(400)}")
        }
        return c.inputStream.use { it.readBytes() }
    }

    fun get(url: String, headers: Map<String, String> = emptyMap(), timeoutMs: Int = 180_000): ByteArray {
        val c = open(url, headers, timeoutMs)
        try { return readOrThrow(c) } finally { c.disconnect() }
    }

    fun postJson(url: String, body: JSONObject, headers: Map<String, String> = emptyMap(), timeoutMs: Int = 180_000): JSONObject {
        val c = open(url, headers + ("Content-Type" to "application/json"), timeoutMs)
        try {
            c.requestMethod = "POST"
            c.doOutput = true
            c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            return JSONObject(readOrThrow(c).toString(Charsets.UTF_8))
        } finally { c.disconnect() }
    }
}

/** Kuch baar dobara koshish karo (server busy / rate limit). */
suspend fun <T> withRetry(times: Int = 3, block: suspend () -> T): T {
    var last: Exception? = null
    repeat(times) { attempt ->
        try { return block() } catch (e: HttpException) {
            last = e
            if (e.code in 400..499 && e.code != 429 && e.code != 408) throw e
        } catch (e: IOException) { last = e }
        kotlinx.coroutines.delay(2500L * (attempt + 1))
    }
    throw last ?: IOException("Unknown error")
}

private fun decodeImage(bytes: ByteArray): Bitmap =
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        ?: throw IOException("Image decode nahi hui (server ne image nahi bheji)")

object Prompts {
    /** Final image prompt: scene + style + characters. */
    fun imagePrompt(project: Project, scene: Scene): String {
        val desc = scene.prompt.ifBlank { scene.text }
        val sb = StringBuilder(desc.trim().trimEnd('.'))
        sb.append(". Art style: ").append(project.style.prompt)
        if (project.characterNotes.isNotBlank()) sb.append(". Characters: ").append(project.characterNotes.trim())
        sb.append(". Full color, clear subject, no text, no letters, no captions, no watermark.")
        return sb.toString()
    }
}

class ImageGenerator(private val s: AppSettings) {

    suspend fun generate(prompt: String, aspect: Aspect, seed: Long): Bitmap = withRetry {
        when (s.provider) {
            ImageProviderType.POLLINATIONS -> pollinations(prompt, aspect, seed)
            ImageProviderType.GEMINI -> gemini(prompt, aspect)
            ImageProviderType.OPENAI -> openai(prompt, aspect)
        }
    }

    private fun pollinations(prompt: String, aspect: Aspect, seed: Long): Bitmap {
        val (w, h) = when (aspect) {
            Aspect.LANDSCAPE -> 1280 to 720
            Aspect.PORTRAIT -> 720 to 1280
            Aspect.SQUARE -> 1024 to 1024
        }
        val enc = URLEncoder.encode(prompt.take(1500), "UTF-8").replace("+", "%20")
        val url = "https://image.pollinations.ai/prompt/$enc?width=$w&height=$h&seed=$seed&nologo=true&model=${s.pollinationsModel}"
        val headers = if (s.pollinationsToken.isNotBlank()) mapOf("Authorization" to "Bearer ${s.pollinationsToken}") else emptyMap()
        return decodeImage(Http.get(url, headers))
    }

    private fun gemini(prompt: String, aspect: Aspect): Bitmap {
        require(s.geminiKey.isNotBlank()) { "Settings mein Gemini API key daalo" }
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
            .put(
                "generationConfig", JSONObject()
                    .put("responseModalities", JSONArray().put("TEXT").put("IMAGE"))
                    .put("imageConfig", JSONObject().put("aspectRatio", aspect.ratio))
            )
        val res = Http.postJson(
            "https://generativelanguage.googleapis.com/v1beta/models/${s.geminiImageModel}:generateContent",
            body, mapOf("x-goog-api-key" to s.geminiKey)
        )
        val parts = res.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
            ?: throw IOException("Gemini ne image nahi di: ${res.toString().take(300)}")
        for (i in 0 until parts.length()) {
            val p = parts.getJSONObject(i)
            val inline = p.optJSONObject("inlineData") ?: p.optJSONObject("inline_data")
            if (inline != null) return decodeImage(Base64.decode(inline.getString("data"), Base64.DEFAULT))
        }
        throw IOException("Gemini response mein image nahi mili")
    }

    private fun openai(prompt: String, aspect: Aspect): Bitmap {
        require(s.openaiKey.isNotBlank()) { "Settings mein OpenAI API key daalo" }
        val model = s.openaiImageModel
        val size = if (model.startsWith("dall-e-3")) when (aspect) {
            Aspect.LANDSCAPE -> "1792x1024"; Aspect.PORTRAIT -> "1024x1792"; Aspect.SQUARE -> "1024x1024"
        } else when (aspect) {
            Aspect.LANDSCAPE -> "1536x1024"; Aspect.PORTRAIT -> "1024x1536"; Aspect.SQUARE -> "1024x1024"
        }
        val body = JSONObject().put("model", model).put("prompt", prompt.take(3800)).put("size", size).put("n", 1)
        val res = Http.postJson(
            s.openaiBase.trimEnd('/') + "/images/generations", body,
            mapOf("Authorization" to "Bearer ${s.openaiKey}")
        )
        val d = res.getJSONArray("data").getJSONObject(0)
        val b64 = d.optString("b64_json")
        if (b64.isNotEmpty()) return decodeImage(Base64.decode(b64, Base64.DEFAULT))
        val url = d.optString("url")
        if (url.isNotEmpty()) return decodeImage(Http.get(url))
        throw IOException("OpenAI response mein image nahi mili")
    }
}

/**
 * Text AI: script ke har scene ke liye achha English visual prompt likhna,
 * aur (Gemini ho to) voiceover sun kar har line ka exact time nikalna.
 */
class TextAi(private val s: AppSettings) {

    val canAlignAudio get() = s.geminiKey.isNotBlank()

    private fun chat(system: String, user: String): String = when {
        s.geminiKey.isNotBlank() -> geminiText(system + "\n\n" + user, null, null)
        s.openaiKey.isNotBlank() -> openAiChat(s.openaiBase.trimEnd('/') + "/chat/completions", s.openaiTextModel, s.openaiKey, system, user)
        else -> openAiChat("https://text.pollinations.ai/openai", "openai", s.pollinationsToken.ifBlank { null }, system, user)
    }

    private fun geminiText(text: String, audio: ByteArray?, audioMime: String?): String {
        val parts = JSONArray().put(JSONObject().put("text", text))
        if (audio != null) parts.put(
            JSONObject().put(
                "inline_data", JSONObject().put("mime_type", audioMime)
                    .put("data", Base64.encodeToString(audio, Base64.NO_WRAP))
            )
        )
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", parts)))
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json").put("temperature", 0.4))
        val res = Http.postJson(
            "https://generativelanguage.googleapis.com/v1beta/models/${s.geminiTextModel}:generateContent",
            body, mapOf("x-goog-api-key" to s.geminiKey), timeoutMs = 300_000
        )
        val p = res.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
        return (0 until p.length()).joinToString("") { p.getJSONObject(it).optString("text") }
    }

    private fun openAiChat(url: String, model: String, key: String?, system: String, user: String): String {
        val body = JSONObject().put("model", model).put(
            "messages", JSONArray()
                .put(JSONObject().put("role", "system").put("content", system))
                .put(JSONObject().put("role", "user").put("content", user))
        )
        val headers = if (key != null) mapOf("Authorization" to "Bearer $key") else emptyMap()
        val res = Http.postJson(url, body, headers)
        return res.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
    }

    private fun extractJsonArray(text: String): JSONArray {
        val a = text.indexOf('[')
        val b = text.lastIndexOf(']')
        if (a < 0 || b <= a) throw IOException("AI ne sahi JSON nahi diya")
        return JSONArray(text.substring(a, b + 1))
    }

    /** Har scene ke liye ek English visual description. */
    suspend fun planPrompts(project: Project, onProgress: (Float) -> Unit): List<String> {
        val system = """
            You are a storyboard artist for narrated explainer/story videos (often Hindi or Hinglish).
            For EACH numbered narration chunk, write ONE vivid English image prompt (max 60 words) that
            visually shows what is being said: subject, action, setting, emotion, camera framing.
            Keep recurring characters looking identical in every prompt (same name, age, clothes, colors).
            Do not mention art style, text, letters or captions.
            Reply ONLY with a JSON array of strings, same count and order as the chunks.
        """.trimIndent()
        val out = ArrayList<String>()
        val chunks = project.scenes.chunked(20)
        chunks.forEachIndexed { ci, chunk ->
            val sb = StringBuilder()
            if (project.characterNotes.isNotBlank()) sb.append("Character sheet: ").append(project.characterNotes).append("\n\n")
            if (project.script.isNotBlank()) sb.append("Full story context (short): ").append(project.script.take(2500)).append("\n\n")
            sb.append("Chunks:\n")
            chunk.forEachIndexed { i, sc -> sb.append(i + 1).append(". ").append(sc.text).append('\n') }
            val arr = withRetry { extractJsonArray(chat(system, sb.toString())) }
            for (i in chunk.indices) out.add(if (i < arr.length()) arr.optString(i) else "")
            onProgress((ci + 1f) / chunks.size)
        }
        return out
    }

    /** Gemini voiceover sun kar har sentence ka start time (ms) batata hai. */
    suspend fun alignAudio(audio: File, sentences: List<String>): List<Long> {
        require(canAlignAudio) { "AI Sync ke liye Settings mein Gemini API key chahiye" }
        require(audio.length() < 18L * 1024 * 1024) { "Voiceover 18 MB se chhota hona chahiye (AI Sync ke liye)" }
        val mime = when (audio.extension.lowercase()) {
            "mp3" -> "audio/mp3"; "wav" -> "audio/wav"; "ogg", "opus" -> "audio/ogg"
            "flac" -> "audio/flac"; "aac" -> "audio/aac"; else -> "audio/mp4"
        }
        val prompt = buildString {
            append("Listen to this voiceover. Below is its script split into ${sentences.size} numbered lines. ")
            append("For every line, give the time in seconds (decimal) when the narrator STARTS speaking that line. ")
            append("Reply ONLY with a JSON array of ${sentences.size} numbers in order.\n\n")
            sentences.forEachIndexed { i, s -> append(i + 1).append(". ").append(s).append('\n') }
        }
        val bytes = audio.readBytes()
        val arr = withRetry { extractJsonArray(geminiText(prompt, bytes, mime)) }
        if (arr.length() < sentences.size) throw IOException("AI ne ${arr.length()}/${sentences.size} times diye, dobara try karo")
        return (0 until sentences.size).map { (arr.getDouble(it) * 1000).toLong() }
    }
}
