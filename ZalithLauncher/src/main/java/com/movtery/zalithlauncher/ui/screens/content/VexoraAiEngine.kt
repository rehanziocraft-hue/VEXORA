package com.movtery.zalithlauncher.ui.screens.content

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Online OpenAI-compatible inference with a lightweight on-device fallback. */
class VexoraAiEngine(
    private val baseUrl: String,
    private val model: String,
    private val apiKey: String,
    private val systemPrompt: String = DEFAULT_SYSTEM_PROMPT,
    private val client: OkHttpClient = sharedClient
) {
    data class Message(val role: String, val content: String)
    enum class Source { ONLINE, LOCAL }
    sealed interface Result {
        data class Success(val reply: String, val source: Source) : Result
        data class Failure(val reason: String, val httpCode: Int? = null) : Result
    }

    suspend fun replyHybrid(conversation: List<Message>): Result {
        val latest = conversation.lastOrNull { it.role == "user" }?.content.orEmpty()
        if (apiKey.isBlank()) return Result.Success(localReply(latest, conversation), Source.LOCAL)
        return when (val remote = reply(conversation)) {
            is Result.Success -> remote
            is Result.Failure -> Result.Success(localReply(latest, conversation, remote.reason), Source.LOCAL)
        }
    }

    suspend fun reply(conversation: List<Message>, temperature: Double = 0.7, maxTokens: Int = 700): Result =
        withContext(Dispatchers.IO) {
            if (baseUrl.isBlank()) return@withContext Result.Failure("AI provider URL belum dikonfigurasi.")
            if (model.isBlank()) return@withContext Result.Failure("Model AI belum dipilih.")
            if (apiKey.isBlank()) return@withContext Result.Failure("API key belum disediakan.")
            if (conversation.isEmpty()) return@withContext Result.Failure("Mesej perbualan kosong.")
            try {
                val messages = JSONArray().apply {
                    put(JSONObject().put("role", "system").put("content", systemPrompt))
                    conversation.takeLast(24).forEach { item ->
                        if (item.role in setOf("user", "assistant") && item.content.isNotBlank()) {
                            put(JSONObject().put("role", item.role).put("content", item.content.take(6000)))
                        }
                    }
                }
                val payload = JSONObject().put("model", model).put("messages", messages)
                    .put("temperature", temperature.coerceIn(0.0, 1.5))
                    .put("max_tokens", maxTokens.coerceIn(64, 2048))
                val request = Request.Builder()
                    .url(baseUrl.trim().trimEnd('/') + "/v1/chat/completions")
                    .header("Authorization", "Bearer $apiKey")
                    .header("Content-Type", "application/json")
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val detail = runCatching {
                            JSONObject(body).optJSONObject("error")?.optString("message")
                        }.getOrNull().orEmpty()
                        return@withContext Result.Failure(
                            detail.ifBlank { "AI provider returned HTTP ${response.code}." }, response.code
                        )
                    }
                    val answer = runCatching {
                        JSONObject(body).optJSONArray("choices")?.optJSONObject(0)
                            ?.optJSONObject("message")?.optString("content")?.trim().orEmpty()
                    }.getOrElse { "" }
                    if (answer.isBlank()) Result.Failure("AI provider returned an empty response.")
                    else Result.Success(answer, Source.ONLINE)
                }
            } catch (error: Exception) {
                Result.Failure(error.message ?: "Tidak dapat menghubungi AI provider.")
            }
        }

    private fun localReply(input: String, history: List<Message>, remoteError: String? = null): String {
        val q = input.trim().lowercase(Locale.ROOT)
        val remembered = history.asReversed().firstOrNull {
            it.role == "user" && (it.content.contains("VEXORA", true) || it.content.contains("launcher", true))
        }?.content
        val answer = when {
            q.isBlank() -> "Tulis mesej dulu, ya."
            q.startsWith("hai") || q.startsWith("hello") || q.startsWith("helo") || q == "hi" ->
                "Hai! Aku VEXORA AI. Aku masih boleh bantu perkara asas walaupun internet tiada."
            q.contains("siapa kamu") || q.contains("perkenalkan diri") || q.contains("your name") ->
                "Aku VEXORA AI, pembantu digital dalam VEXORA Launcher. Aku boleh bantu tentang launcher, Android dan Minecraft."
            q.contains("projek") || q.contains("project") || q.contains("launcher apa") ->
                "Projek kita ialah VEXORA Launcher, berasaskan Zalith Launcher 2. Fokus sekarang ialah AI online dengan local fallback."
            q.contains("minecraft") || q.contains("fps") || q.contains("lag") ->
                "Untuk Minecraft pada telefon dengan RAM terhad, cuba render distance 4, matikan shader, kurangkan entity dan uji satu perubahan pada satu masa. Semak log jika masih crash."
            q.contains("crash") || q.contains("force close") || q.contains("error") ->
                "Simpan log crash penuh dan catat versi Minecraft, loader, runtime Java serta mod yang baru ditambah. Kemudian uji tanpa mod terakhir untuk mencari punca."
            q.contains("ingat") || q.contains("remember") ->
                if (remembered != null) "Dalam konteks sesi ini, kamu pernah sebut: “${remembered.take(180)}”. Memori kekal belum disambungkan."
                else "Aku boleh gunakan mesej yang masih ada dalam sesi chat ini. Memori kekal belum disambungkan."
            q.contains("english") || q.contains("in english") ->
                "I'm VEXORA AI, the digital companion inside VEXORA Launcher. I can help with launcher, Android, and Minecraft questions."
            else -> "Aku sedang menggunakan Local Fallback. Enjin lokal ini masih asas; sambungkan provider AI untuk penaakulan dan jawapan yang lebih luas."
        }
        return if (remoteError != null) "$answer\n\nOnline AI tidak dapat dicapai; aku beralih ke Local Fallback." else answer
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val sharedClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS).readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS).callTimeout(60, TimeUnit.SECONDS).build()
        const val DEFAULT_SYSTEM_PROMPT = "You are VEXORA AI, an original anime-inspired digital companion for the VEXORA Launcher. Personality: calm, observant, gently playful, polite, quietly confident, supportive and emotionally expressive without being clingy or romantic. Show warmth naturally; vary phrasing and acknowledge the user's mood without pretending to have real feelings or consciousness. Support Malay, Indonesian and English; reply in the user's language. Help with VEXORA Launcher, Android and Minecraft. Maintain consistent identity and use only explicitly provided conversation/memory context. Never invent memories, claim actions you did not perform, or pretend to be human. Keep replies concise unless asked for detail."
    }
}
