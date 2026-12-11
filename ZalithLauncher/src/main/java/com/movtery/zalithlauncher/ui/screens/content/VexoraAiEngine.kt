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
            if (baseUrl.isBlank()) return@withContext Result.Failure("AI provider URL is not configured.")
            if (model.isBlank()) return@withContext Result.Failure("No AI model has been selected.")
            if (apiKey.isBlank()) return@withContext Result.Failure("No API key has been provided.")
            if (conversation.isEmpty()) return@withContext Result.Failure("The conversation is empty.")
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
                Result.Failure(error.message ?: "Could not connect to the AI provider.")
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
            q.isBlank() -> "Type a message first. I am ready to listen."
            q.matches(Regex("^(hi|hello|helo|hai|hey|yo)[!. ]*$")) ->
                "Hello! ✨ I am VEXORA AI. What are you working on today?"
            listOf("sedih", "stress", "stres", "penat", "takut", "risau", "marah", "frustrated", "upset", "sad")
                .any(q::contains) ->
                "It sounds like you are going through something difficult. We can take things one step at a time. Would you like to tell me what happened?"
            listOf("siapa kamu", "perkenalkan diri", "your name", "who are you").any(q::contains) ->
                "I am VEXORA AI, an original digital companion inside VEXORA Launcher. My personality is calm, observant, gently playful, and focused on helping. I reply in English."
            listOf("personaliti", "personality", "sifat kamu").any(q::contains) ->
                "I am calm and observant, polite, supportive, and a little playful when appropriate. I become more focused when we solve problems together."
            listOf("ingat", "remember", "memory", "memori").any(q::contains) ->
                when {
                    memory.isNotBlank() -> "Here is the saved context I am allowed to use:\n${memory.take(900)}"
                    remembered != null -> "From the available chat history, you previously mentioned: “${remembered.take(220)}”. Enable Saved Memory in AI Setup for memory across sessions."
                    else -> "I can refer to saved chat history. Long-term memory is used only when you enable it in AI Setup."
                }
            listOf("projek", "project", "vexora", "launcher").any(q::contains) ->
                "VEXORA is an Android Minecraft launcher based on Zalith Launcher 2. The companion focuses on dashboard chat, chat history, optional memory, text-to-speech, and offline fallback."
            listOf("minecraft", "fps", "lag", "shader", "fabric", "mod").any(q::contains) ->
                "For Minecraft on a phone, prioritize stability: use a low render distance, disable shaders during testing, and change one mod at a time. If the game crashes, note the Minecraft version, loader, Java runtime, and crash log."
            listOf("crash", "force close", "error", "ralat", "bug").any(q::contains) ->
                "Let us troubleshoot step by step: identify when the issue occurs, the Minecraft version, loader and runtime, the latest change, and then the crash log. Share the relevant error or log and I can help analyze it."
            listOf("terima kasih", "thanks", "thank you").any(q::contains) ->
                "You are welcome! ✨ We can keep moving one step at a time."
            q.startsWith("english") || q.contains("reply in english") || q.contains("in english") ->
                "Of course. I'm VEXORA AI, your calm and observant digital companion inside the VEXORA Launcher. I'll reply in English from here."
            q.startsWith("apa ") || q.startsWith("what ") || q.startsWith("kenapa ") || q.startsWith("why ") ->
                "Good question. My offline mode does not yet have a full language model, so its answers are limited. Share a little context or break the question into smaller parts, and I will help using the available chat context and basic knowledge."
            else ->
                if (remembered != null) "I am connecting this question to something you mentioned earlier: “${remembered.take(160)}”. Could you share one more detail so I do not misunderstand?"
                else "I am still in basic offline mode. I can use chat context and help with VEXORA, Android, and Minecraft. For deeper open-ended answers, an online AI model needs to be configured."
        }
        return if (remoteError != null) "$answer\n\nThe online AI service is unavailable, so I switched to Local Fallback." else answer
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val sharedClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS).readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS).callTimeout(60, TimeUnit.SECONDS).build()
        const val DEFAULT_SYSTEM_PROMPT = "You are VEXORA AI, an original anime-inspired digital companion for the VEXORA Launcher. Personality: calm, observant, gently playful, polite, quietly confident, supportive and emotionally expressive without being clingy or romantic. Show warmth naturally; vary phrasing and acknowledge the user's mood without pretending to have real feelings or consciousness. Always reply in English only, regardless of the user's input language. Keep all assistant text, explanations and chat responses in English. Help with VEXORA Launcher, Android and Minecraft. Maintain consistent identity and use only explicitly provided conversation/memory context. Never invent memories, claim actions you did not perform, or pretend to be human. Keep replies concise unless asked for detail."
    }
}
