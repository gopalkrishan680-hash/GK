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
        c.connectTimeout = 20_000
        c.readTimeout = timeoutMs
        c.setRequestProperty("User-Agent", "AIDrawStudio/1.1 (Android)")
        headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
        return c
    }

    private fun readOrThrow(c: HttpURLConnection): ByteArray {
        val code = c.responseCode
        if (code !in 200..299) {
            val err = runCatching { c.errorStream?.readBytes()?.toString(Charsets.UTF_8) }.getOrNull().orEmpty()
            throw HttpException(code, "HTTP $code: ${err.take(300)}")
        }
        return c.inputStream.use { it.readBytes() }
    }

    fun get(url: String, headers: Map<String, String> = emptyMap(), timeoutMs: Int = 100_000): ByteArray {
        val c = open(url, headers, timeoutMs)
        try { return readOrThrow(c) } finally { c.disconnect() }
    }

    fun postJson(url: String, body: JSONObject, headers: Map<String, String> = emptyMap(), timeoutMs: Int = 150_000): JSONObject {
        val c = open(url, headers + ("Content-Type" to "application/json"), timeoutMs)
        try {
            c.requestMethod = "POST"
            c.doOutput = true
            c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            return JSONObject(readOrThrow(c).toString(Charsets.UTF_8))
        } finally { c.disconnect() }
    }
}

/** Retries on busy server / rate limit / network errors. */
suspend fun <T> withRetry(times: Int = 2, block: suspend () -> T): T {
    var last: Exception? = null
    repeat(times) { attempt ->
        try { return block() } catch (e: HttpException) {
            last = e
            if (e.code in 400..499 && e.code != 429 && e.code != 408) throw e
        } catch (e: IOException) { last = e }
        if (attempt < times - 1) kotlinx.coroutines.delay(3000L * (attempt + 1))
    }
    throw last ?: IOException("Unknown error")
}

private fun decodeImage(bytes: ByteArray): Bitmap =
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        ?: throw IOException("Server did not return an image")

object Prompts {
    private const val NO_TEXT = "No text, no letters, no captions, no speech bubbles, no watermark."

    private fun sceneDesc(scene: Scene) = scene.prompt.ifBlank { scene.text }.trim().trimEnd('.', '।')

    /** Prompt for one scene image. */
    /** Doodle boards: one cut-out-friendly subject (the app removes the plain background). */
    private const val ISOLATED =
        "Show ONE single subject only (one character or one object, or one small group acting together) " +
            "as a single isolated sticker-like illustration, centered — NOT a collage, NOT several small pictures, NOT panels. " +
            "fully visible with a little space around it, on a plain pure white background. " +
            "No background scenery, no frame, no border, no shadow on the ground."

    fun imagePrompt(project: Project, scene: Scene): String {
        val sb = StringBuilder(sceneDesc(scene))
        sb.append(". Art style: ").append(project.style.prompt)
        if (project.characterNotes.isNotBlank()) sb.append(". Characters: ").append(project.characterNotes.trim())
        if (project.isolatedObjects) sb.append(". ").append(ISOLATED).append(" ")
        else sb.append(". Full color, clear main subject. ")
        sb.append(NO_TEXT)
        return sb.toString()
    }

    private fun shapeName(a: Aspect) = when (a) {
        Aspect.LANDSCAPE -> "16:9 landscape"
        Aspect.PORTRAIT -> "9:16 portrait"
        Aspect.SQUARE -> "square 1:1"
    }

    /** Prompt for ONE image containing a grid (2x2, 3x2 or 3x3) of scenes (storyboard). */
    fun gridPrompt(project: Project, scenes: List<Scene>): String {
        val g = project.gridLayout
        val n = g.size
        val panel = if (project.isolatedObjects) "square" else shapeName(project.imageAspect)
        val rowNames = when (g.rows) { 2 -> listOf("top", "bottom"); else -> listOf("top", "middle", "bottom") }
        val colNames = when (g.cols) { 2 -> listOf("left", "right"); else -> listOf("left", "centre", "right") }
        return buildString {
            append("Create ONE ${shapeName(project.gridImageAspect)} image laid out as a grid of ${g.cols} columns × ${g.rows} rows = $n equal panels (a storyboard), ")
            append("separated by clear plain white gutters, with exactly $n panels in ${g.rows} rows of ${g.cols}. ")
            append("Do NOT draw frames, borders, outlines or boxes around the panels, and keep every drawing inside its own panel (nothing crosses a gutter). ")
            append("Each panel is a complete $panel illustration of one moment of the story. ")
            append("Keep the same characters (same face, hair, clothes, colors) and the same art style in all $n panels. ")
            if (project.isolatedObjects) append("In EVERY panel: ").append(ISOLATED).append(" ")
            append(NO_TEXT).append(" No panel numbers.\n")
            append("Art style: ").append(project.style.prompt).append(".\n")
            if (project.characterNotes.isNotBlank()) append("Characters: ").append(project.characterNotes.trim()).append("\n")
            for (i in 0 until n) {
                val desc = scenes.getOrNull(i)?.let { sceneDesc(it) }
                    ?: "a simple related object from the story"
                append("Panel ${i + 1} (row ${i / g.cols + 1} ${rowNames[i / g.cols]}, ${colNames[i % g.cols]}): ").append(desc).append(".\n")
            }
        }.trim()
    }
}

class ImageGenerator(private val s: AppSettings) {

    /** @param large ask for a bigger image (used for 2x2 grids so each panel has enough pixels). */
    suspend fun generate(prompt: String, aspect: Aspect, seed: Long, large: Boolean = false): Bitmap = withRetry {
        when (s.provider) {
            ImageProviderType.POLLINATIONS -> pollinations(prompt, aspect, seed, large)
            ImageProviderType.GEMINI -> gemini(prompt, aspect)
            ImageProviderType.OPENAI -> openai(s.openaiBase, s.openaiKey, s.openaiImageModel, prompt, aspect)
        }
    }

    private fun size(aspect: Aspect, large: Boolean): Pair<Int, Int> {
        val long = if (large) 1920 else 1280
        val short = if (large) 1088 else 720
        return when (aspect) {
            Aspect.LANDSCAPE -> long to short
            Aspect.PORTRAIT -> short to long
            Aspect.SQUARE -> (if (large) 1536 else 1024).let { it to it }
        }
    }

    private fun pollinations(prompt: String, aspect: Aspect, seed: Long, large: Boolean): Bitmap {
        val (w, h) = size(aspect, large)
        val key = s.pollinationsToken.trim()
        if (key.isNotEmpty()) {
            // Current API (needs a free key from enter.pollinations.ai). POST = no URL length limit.
            val body = JSONObject().put("prompt", prompt).put("size", "${w}x$h").put("seed", seed)
                .put("response_format", "b64_json")
            val m = s.pollinationsModel.trim()
            if (m.isNotEmpty() && m != "flux") body.put("model", m)
            val res = Http.postJson("https://gen.pollinations.ai/v1/images/generations", body, mapOf("Authorization" to "Bearer $key"))
            return imageFromOpenAiResponse(res)
        }
        // Legacy keyless endpoint — may be slow, rate-limited or switched off.
        val enc = URLEncoder.encode(prompt.take(700), "UTF-8").replace("+", "%20")
        val url = "https://image.pollinations.ai/prompt/$enc?width=$w&height=$h&seed=$seed&nologo=true&model=flux"
        try {
            return decodeImage(Http.get(url, timeoutMs = 90_000))
        } catch (e: IOException) {
            throw IOException(
                "Free Pollinations server did not answer (${e.message?.take(80)}). " +
                    "Fix: add a free Pollinations key in Settings (enter.pollinations.ai), use Gemini/OpenAI, " +
                    "or use 'Copy prompt' + 'Paste image' with ChatGPT / Gemini app."
            )
        }
    }

    private fun gemini(prompt: String, aspect: Aspect): Bitmap {
        require(s.geminiKey.isNotBlank()) { "Add your Gemini API key in Settings" }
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
            ?: throw IOException("Gemini returned no image: ${res.toString().take(200)}")
        for (i in 0 until parts.length()) {
            val p = parts.getJSONObject(i)
            val inline = p.optJSONObject("inlineData") ?: p.optJSONObject("inline_data")
            if (inline != null) return decodeImage(Base64.decode(inline.getString("data"), Base64.DEFAULT))
        }
        throw IOException("Gemini response had no image (the model may not support images — check model name in Settings)")
    }

    /** Gemini image model with a reference picture: "draw the same character in a new pose". */
    suspend fun withReference(prompt: String, reference: Bitmap, aspect: Aspect): Bitmap = withRetry {
        require(s.geminiKey.isNotBlank()) { "New poses need a Gemini API key in Settings (or upload the poses yourself)" }
        val png = java.io.ByteArrayOutputStream().also { reference.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        val parts = JSONArray()
            .put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/png").put("data", Base64.encodeToString(png, Base64.NO_WRAP))))
            .put(JSONObject().put("text", prompt))
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", parts)))
            .put("generationConfig", JSONObject()
                .put("responseModalities", JSONArray().put("TEXT").put("IMAGE"))
                .put("imageConfig", JSONObject().put("aspectRatio", aspect.ratio)))
        val res = Http.postJson(
            "https://generativelanguage.googleapis.com/v1beta/models/${s.geminiImageModel}:generateContent",
            body, mapOf("x-goog-api-key" to s.geminiKey)
        )
        val out = res.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
            ?: throw IOException("Gemini returned no image: ${res.toString().take(200)}")
        for (i in 0 until out.length()) {
            val o = out.getJSONObject(i)
            val inline = o.optJSONObject("inlineData") ?: o.optJSONObject("inline_data")
            if (inline != null) return@withRetry decodeImage(Base64.decode(inline.getString("data"), Base64.DEFAULT))
        }
        throw IOException("Gemini answered without an image, try again")
    }

    private fun openai(base: String, key: String, model: String, prompt: String, aspect: Aspect): Bitmap {
        require(key.isNotBlank()) { "Add your OpenAI API key in Settings" }
        val size = if (model.startsWith("dall-e-3")) when (aspect) {
            Aspect.LANDSCAPE -> "1792x1024"; Aspect.PORTRAIT -> "1024x1792"; Aspect.SQUARE -> "1024x1024"
        } else when (aspect) {
            Aspect.LANDSCAPE -> "1536x1024"; Aspect.PORTRAIT -> "1024x1536"; Aspect.SQUARE -> "1024x1024"
        }
        val body = JSONObject().put("model", model).put("prompt", prompt.take(3800)).put("size", size).put("n", 1)
        val res = Http.postJson(base.trimEnd('/') + "/images/generations", body, mapOf("Authorization" to "Bearer $key"))
        return imageFromOpenAiResponse(res)
    }

    private fun imageFromOpenAiResponse(res: JSONObject): Bitmap {
        val d = res.getJSONArray("data").getJSONObject(0)
        val b64 = d.optString("b64_json")
        if (b64.isNotEmpty()) return decodeImage(Base64.decode(b64, Base64.DEFAULT))
        val url = d.optString("url")
        if (url.isNotEmpty()) return decodeImage(Http.get(url))
        throw IOException("Response had no image")
    }
}

/**
 * Text AI: writes a good English visual prompt for every scene and (with Gemini)
 * can listen to the voiceover to time each line.
 */
class TextAi(private val s: AppSettings) {

    val canAlignAudio get() = s.geminiKey.isNotBlank()

    private fun chat(system: String, user: String, temperature: Double = 0.4): String = when {
        s.geminiKey.isNotBlank() -> geminiText(system + "\n\n" + user, null, null, temperature)
        s.openaiKey.isNotBlank() -> openAiChat(s.openaiBase.trimEnd('/') + "/chat/completions", s.openaiTextModel, s.openaiKey, system, user)
        s.pollinationsToken.isNotBlank() -> openAiChat("https://gen.pollinations.ai/v1/chat/completions", null, s.pollinationsToken, system, user)
        else -> try {
            openAiChat("https://text.pollinations.ai/openai", "openai", null, system, user)
        } catch (e: IOException) {
            throw IOException("Smart Prompts needs a key: add a Gemini, OpenAI or Pollinations key in Settings. (${e.message?.take(60)})")
        }
    }

    private fun geminiText(text: String, audio: ByteArray?, audioMime: String?, temperature: Double = 0.4): String {
        val parts = JSONArray().put(JSONObject().put("text", text))
        if (audio != null) parts.put(
            JSONObject().put(
                "inline_data", JSONObject().put("mime_type", audioMime)
                    .put("data", Base64.encodeToString(audio, Base64.NO_WRAP))
            )
        )
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", parts)))
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json").put("temperature", temperature))
        val res = Http.postJson(
            "https://generativelanguage.googleapis.com/v1beta/models/${s.geminiTextModel}:generateContent",
            body, mapOf("x-goog-api-key" to s.geminiKey), timeoutMs = 300_000
        )
        val p = res.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
        return (0 until p.length()).joinToString("") { p.getJSONObject(it).optString("text") }
    }

    private fun openAiChat(url: String, model: String?, key: String?, system: String, user: String): String {
        val body = JSONObject().put(
            "messages", JSONArray()
                .put(JSONObject().put("role", "system").put("content", system))
                .put(JSONObject().put("role", "user").put("content", user))
        )
        if (model != null) body.put("model", model)
        val headers = if (key != null) mapOf("Authorization" to "Bearer $key") else emptyMap()
        val res = Http.postJson(url, body, headers)
        return res.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
    }

    private fun extractJsonArray(text: String): JSONArray {
        val a = text.indexOf('[')
        val b = text.lastIndexOf(']')
        if (a < 0 || b <= a) throw IOException("AI did not return valid JSON, try again")
        return JSONArray(text.substring(a, b + 1))
    }

    /**
     * Translates on-screen texts into [lang]. Each text is translated with the line it comes from and the
     * whole script as context, so the meaning is right (not word by word). Returns one text per input.
     */
    suspend fun translateTexts(
        project: Project, lang: com.gk.drawai.model.TextLang, items: List<Pair<String, String>>, onProgress: (Float) -> Unit,
    ): List<String> {
        val target = lang.prompt
        val system = """
            You are a professional subtitle and on-screen-text translator for Indian YouTube explainer videos
            (scripts in Hindi, Hinglish or English). Translate each SHORT ON-SCREEN TEXT into $target.
            Rules:
            - Translate the MEANING the text has in its narration line (given), never word by word.
              Use the line and the story context to pick the right sense of every word.
            - It is a headline on screen: keep it short (about as many words as the original, at most 5 words),
              natural and correct, the way a careful native writer would put it. Correct grammar and gender.
            - Keep numbers as digits and keep currency and units with them, written the usual way in $target
              (for example "5 lakh" in English stays "5 lakh"; in Hindi "5 लाख"; "₹500" stays "₹500"; "100%" stays "100%").
            - Keep names of people, places, brands and acronyms (AQI, WHO, PM 2.5) as names — transliterate, do not translate them.
            - Hindi: pure, everyday Devanagari Hindi; English terms that Hindi speakers normally use (AQI, mask, school)
              may stay as they are commonly written in Hindi.
            - Hinglish: Hindi as Indians type it in English letters, with simple common spellings
              (e.g. "Pradushan Ka Khatra", "Saans Lena Mushkil"); common English words stay English.
            - English: natural, idiomatic English.
            - Use Title Case for English and Hinglish. No quotes, no full stop, no explanations.
            Reply ONLY with a JSON array of strings: one translation per numbered text, same count and order.
        """.trimIndent()
        val out = ArrayList<String>()
        val chunks = items.chunked(25)
        chunks.forEachIndexed { ci, chunk ->
            val sb = StringBuilder()
            if (project.script.isNotBlank()) sb.append("Story context (short): ").append(project.script.take(2000)).append("\n\n")
            sb.append("Texts to translate into ").append(target).append(":\n")
            chunk.forEachIndexed { i, (text, line) ->
                sb.append(i + 1).append(". TEXT: \"").append(text).append("\"  — narration line: \"").append(line.trim()).append("\"\n")
            }
            val arr = withRetry(3) {
                val a = try { extractJsonArray(chat(system, sb.toString(), 0.2)) } catch (e: org.json.JSONException) {
                    throw IOException("AI did not return valid JSON, try again")
                }
                if (a.length() != chunk.size) throw IOException("AI returned ${a.length()} translations for ${chunk.size} texts, try again")
                a
            }
            for (i in chunk.indices) out.add(arr.optString(i).trim().trim('"', '“', '”', '.', '।').trim())
            onProgress((ci + 1f) / chunks.size)
        }
        return out
    }

    /** One English visual description per scene. */
    suspend fun planPrompts(project: Project, onProgress: (Float) -> Unit): List<String> {
        val system = """
            You are a storyboard artist for narrated explainer/story videos (often Hindi or Hinglish).
            For EACH numbered narration chunk, write ONE vivid English image prompt (max 50 words) that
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

    /** Title ideas, description, tags and hashtags for YouTube. */
    suspend fun youtubeKit(project: Project, chapters: String, family: String = "MIX"): com.gk.drawai.model.YtKit {
        val request = com.gk.drawai.youtube.YtTools.kitRequest(project, chapters, family)
        return withRetry {
            com.gk.drawai.youtube.YtTools.parseKit(project.yt, chat("Follow the instructions exactly and reply only with JSON.", request, 0.7), chapters, project.id.hashCode())
        }
    }

    /** 🔄 3 fresh thumbnail ideas (texts + picture prompts) that differ from [avoid]. */
    suspend fun freshThumbIdeas(project: Project, avoid: List<com.gk.drawai.model.ThumbIdea>, round: Int, family: String = "MIX"): List<com.gk.drawai.model.ThumbIdea> {
        val request = com.gk.drawai.youtube.YtTools.ideasRequest(project, avoid, round, family)
        return withRetry {
            com.gk.drawai.youtube.YtTools.parseIdeas(chat("Follow the instructions exactly and reply only with JSON.", request, 0.95), project.id.hashCode() + round * 3)
        }
    }

    /** Translates the kit (titles, description, tags, hashtags, thumbnail texts) into [lang], keeping the meaning. */
    suspend fun translateKit(yt: com.gk.drawai.model.YtKit, lang: String): com.gk.drawai.model.YtKit {
        val src = JSONObject()
            .put("titles", JSONArray(yt.titles.ifEmpty { listOf(yt.title) }))
            .put("description", yt.description)
            .put("tags", JSONArray(yt.tags.split(',').map { it.trim() }.filter { it.isNotEmpty() }))
            .put("hashtags", JSONArray(yt.hashtags.split(' ').filter { it.isNotBlank() }))
            .put("thumbnailTexts", JSONArray(yt.thumbIdeas.map { it.text }))
        val system = "Translate this YouTube upload kit into $lang. Keep the meaning, tone and hook, write it the way a native " +
            "YouTuber would (not word by word). Keep timestamps, numbers, names and emojis. Tags become what $lang speakers search. " +
            "Reply ONLY with JSON in the same shape and the same number of items."
        val o = withRetry {
            val t = chat(system, src.toString(), 0.2)
            val a = t.indexOf('{'); val b = t.lastIndexOf('}')
            if (a < 0 || b <= a) throw IOException("AI did not return valid JSON, try again")
            JSONObject(t.substring(a, b + 1))
        }
        fun list(k: String) = o.optJSONArray(k)?.let { arr -> (0 until arr.length()).map { arr.optString(it).trim() } }?.filter { it.isNotEmpty() } ?: emptyList()
        val titles = list("titles")
        val texts = list("thumbnailTexts")
        val oldIndex = yt.titles.indexOf(yt.title).coerceAtLeast(0)
        return yt.copy(
            language = lang,
            titles = titles.ifEmpty { yt.titles },
            title = titles.getOrNull(oldIndex) ?: titles.firstOrNull() ?: yt.title,
            description = o.optString("description").ifBlank { yt.description },
            tags = list("tags").joinToString(", ").ifBlank { yt.tags },
            hashtags = com.gk.drawai.youtube.YtTools.hashtags(list("hashtags")).ifBlank { yt.hashtags },
            thumbIdeas = yt.thumbIdeas.mapIndexed { i, t -> t.copy(text = texts.getOrNull(i) ?: t.text) },
            thumbText = texts.getOrNull(yt.thumbPick.coerceAtLeast(0))?.takeIf { yt.thumbIdeas.isNotEmpty() } ?: yt.thumbText,
        )
    }

    /** Gemini listens to the voiceover and returns the start time (ms) of every sentence. */
    suspend fun alignAudio(audio: File, sentences: List<String>): List<Long> {
        require(canAlignAudio) { "AI Sync needs a Gemini API key in Settings" }
        require(audio.length() < 18L * 1024 * 1024) { "Voiceover must be smaller than 18 MB for AI Sync" }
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
        if (arr.length() < sentences.size) throw IOException("AI returned ${arr.length()}/${sentences.size} times, try again")
        return (0 until sentences.size).map { (arr.getDouble(it) * 1000).toLong() }
    }
}
