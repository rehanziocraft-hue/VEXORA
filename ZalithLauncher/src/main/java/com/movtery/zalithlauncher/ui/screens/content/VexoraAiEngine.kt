package com.movtery.zalithlauncher.ui.screens.content

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Hybrid VEXORA companion: configured online model with a contextual offline fallback. */
class VexoraAiEngine(
    private val baseUrl: String,
    private val model: String,
    private val apiKey: String,
    private val systemPrompt: String = DEFAULT_SYSTEM_PROMPT,
    private val client: OkHttpClient = sharedClient,
    private val appContext: Context? = null
) {
    data class Message(val role: String, val content: String)
    enum class Source { ONLINE, LOCAL_MODEL, LOCAL }
    sealed interface Result {
        data class Success(val reply: String, val source: Source) : Result
        data class Failure(val reason: String, val httpCode: Int? = null) : Result
    }

    suspend fun replyHybrid(conversation: List<Message>): Result {
        val latest = conversation.lastOrNull { it.role == "user" }?.content.orEmpty()

        suspend fun offlineResult(remoteError: String? = null): Result.Success {
            // A local model can take a long time to initialize or infer on low-memory
            // devices. Bound the wait so the chat UI can recover instead of spinning forever.
            val localModelReply = appContext?.let { context ->
                withTimeoutOrNull(60_000L) {
                    VexoraLocalAiRuntime.reply(context, systemPrompt, conversation)
                }
            }
            if (!localModelReply.isNullOrBlank()) {
                return Result.Success(localModelReply, Source.LOCAL_MODEL)
            }
            return Result.Success(localReply(latest, conversation, remoteError), Source.LOCAL)
        }

        if (apiKey.isBlank()) return offlineResult()
        return when (val remote = reply(conversation)) {
            is Result.Success -> remote
            is Result.Failure -> offlineResult(remote.reason)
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
        val recentUser = history.asReversed().filter { it.role == "user" }.drop(1).take(3)
        val remembered = recentUser.firstOrNull { message ->
            val text = message.content.lowercase(Locale.ROOT)
            listOf("vexora", "launcher", "minecraft", "projek", "project", "prefer", "suka", "mahu", "mau")
                .any(text::contains)
        }?.content
        val memory = systemPrompt.substringAfter("User-approved memory:", "")
            .substringBefore("\n\n").trim()
        val answer = when {
            q.isBlank() -> "Tulis mesej dulu. Aku sedia mendengar."
            q.matches(Regex("^(hi|hello|helo|hai|hey|yo)[!. ]*$")) ->
                "Hai! ✨ Aku VEXORA AI. Apa yang sedang kamu usahakan hari ini?"
            listOf("sedih", "stress", "stres", "penat", "takut", "risau", "marah", "frustrated", "upset", "sad")
                .any(q::contains) ->
                "Aku dengar kamu sedang melalui sesuatu yang berat. Kita ambil satu perkara pada satu masa, ya. Nak cerita apa yang berlaku?"
            listOf("siapa kamu", "perkenalkan diri", "your name", "who are you").any(q::contains) ->
                "Aku VEXORA AI — companion digital original dalam VEXORA Launcher. Personalitiku tenang, peka, sedikit playful dan fokus membantu. Aku boleh berbual dalam Bahasa Melayu, Indonesia atau English."
            listOf("personaliti", "personality", "sifat kamu").any(q::contains) ->
                "Aku tenang dan observant, sopan, supportive, sedikit playful bila sesuai, dan lebih fokus bila kita menyelesaikan masalah. Aku akan ikut bahasa dan nada perbualan kamu."
            listOf("ingat", "remember", "memory", "memori").any(q::contains) ->
                when {
                    memory.isNotBlank() -> "Ini memori yang dibenarkan untuk digunakan:\n${memory.take(900)}"
                    remembered != null -> "Daripada chat yang masih tersedia, kamu pernah sebut: “${remembered.take(220)}”. Untuk ingatan merentas sesi, aktifkan Saved Memory dalam AI Setup."
                    else -> "Aku boleh rujuk sejarah chat yang disimpan. Memori jangka panjang hanya digunakan apabila kamu mengaktifkannya dalam AI Setup."
                }
            listOf("projek", "project", "vexora", "launcher").any(q::contains) ->
                "VEXORA ialah launcher Minecraft Android berasaskan Zalith Launcher 2. Fokus companion sekarang ialah chat terus di dashboard, sejarah chat, memori pilihan, suara TTS dan fallback offline."
            listOf("minecraft", "fps", "lag", "shader", "fabric", "mod").any(q::contains) ->
                "Untuk Minecraft pada telefon, utamakan kestabilan: render distance rendah, shader dimatikan ketika ujian, dan ubah satu mod pada satu masa. Jika crash, catat versi Minecraft, loader, Java runtime dan log supaya puncanya boleh dikenal pasti."
            listOf("crash", "force close", "error", "ralat", "bug").any(q::contains) ->
                "Kita semak secara berperingkat: bila masalah berlaku, versi Minecraft/loader/runtime, perubahan terakhir, kemudian log crash. Hantar mesej ralat atau log yang berkaitan dan aku bantu analisis."
            listOf("terima kasih", "thanks", "thank you").any(q::contains) ->
                "Sama-sama! ✨ Kita teruskan satu langkah pada satu masa."
            q.startsWith("english") || q.contains("reply in english") || q.contains("in english") ->
                "Of course. I'm VEXORA AI, your calm and observant digital companion inside the VEXORA Launcher. I'll reply in English from here."
            q.startsWith("apa ") || q.startsWith("what ") || q.startsWith("kenapa ") || q.startsWith("why ") ->
                "Good question. Aku belum mempunyai model bahasa lokal penuh, jadi jawapan offline aku terhad. Beri sedikit konteks atau pecahkan soalan kepada bahagian kecil; aku akan bantu berdasarkan chat dan pengetahuan asas yang tersedia."
            else ->
                if (remembered != null) "Aku kaitkan soalan ini dengan perkara yang kamu sebut sebelum ini: “${remembered.take(160)}”. Boleh beri satu lagi detail supaya aku tak tersalah faham?"
                else "Aku masih dalam mod offline asas. Aku boleh gunakan konteks chat dan bantu topik VEXORA, Android serta Minecraft. Untuk jawapan terbuka yang lebih mendalam, model AI online perlu dikonfigurasi."
        }
        return if (remoteError != null) "$answer\n\nOnline AI tidak dapat dicapai; aku beralih ke Local Fallback." else answer
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val sharedClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS).readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS).callTimeout(60, TimeUnit.SECONDS).build()
        const val DEFAULT_SYSTEM_PROMPT = "You are VEXORA AI, an original anime-inspired digital companion for the VEXORA Launcher. Personality: calm, observant, gently playful, polite, quietly confident, supportive and emotionally expressive without being clingy or romantic. Show warmth naturally; vary phrasing and acknowledge the user's mood without pretending to have real feelings or consciousness. Always reply in English only, regardless of the user's input language. Keep all assistant text, explanations and chat responses in English. Help with VEXORA Launcher, Android and Minecraft. Maintain consistent identity and use only explicitly provided conversation/memory context. Never invent memories, claim actions you did not perform, or pretend to be human. Keep replies concise unless asked for detail."
    }
}
