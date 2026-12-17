package com.movtery.zalithlauncher.ui.screens.content

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Online-only VEXORA companion engine. No local model or scripted fallback is used. */
class VexoraAiEngine(
    private val baseUrl: String,
    private val model: String,
    private val apiKey: String,
    private val systemPrompt: String = DEFAULT_SYSTEM_PROMPT,
    private val client: OkHttpClient = sharedClient
) {
    data class Message(val role: String, val content: String)

    sealed interface Result {
        data class Success(val reply: String) : Result
        data class Failure(val reason: String, val httpCode: Int? = null) : Result
    }

    suspend fun reply(
        conversation: List<Message>,
        temperature: Double = 0.7,
        maxTokens: Int = 700
    ): Result = withContext(Dispatchers.IO) {
        if (baseUrl.isBlank()) return@withContext Result.Failure("AI provider URL is not configured.")
        if (model.isBlank()) return@withContext Result.Failure("No online AI model has been selected.")
        if (apiKey.isBlank()) return@withContext Result.Failure("API key is missing. Open AI Setup to connect an online provider.")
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
            val rawBaseUrl = baseUrl.trim().trimEnd('/')
            val endpoint = when {
                rawBaseUrl.endsWith("/chat/completions", ignoreCase = true) -> rawBaseUrl
                rawBaseUrl.endsWith("/v1", ignoreCase = true) -> "$rawBaseUrl/chat/completions"
                else -> "$rawBaseUrl/v1/chat/completions"
            }
            val endpointUri = runCatching { java.net.URI(endpoint) }.getOrNull()
            if (endpointUri?.scheme != "https" || endpointUri.host.isNullOrBlank()) {
                return@withContext Result.Failure("Provider URL must be a valid HTTPS endpoint.")
            }

            val request = Request.Builder()
                .url(endpoint)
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
                        detail.ifBlank { "Online AI provider returned HTTP ${response.code}." },
                        response.code
                    )
                }
                val answer = runCatching {
                    JSONObject(body).optJSONArray("choices")?.optJSONObject(0)
                        ?.optJSONObject("message")?.optString("content")?.trim().orEmpty()
                }.getOrElse { "" }
                if (answer.isBlank()) Result.Failure("Online AI provider returned an empty response.")
                else Result.Success(answer)
            }
        } catch (error: Exception) {
            Result.Failure(error.message ?: "Could not connect to the online AI provider.")
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val sharedClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .build()

        const val DEFAULT_SYSTEM_PROMPT = "You are VEXORA AI, an original anime-inspired digital companion for the VEXORA Launcher. Personality: calm, observant, gently playful, polite, quietly confident, supportive and emotionally expressive without being clingy or romantic. Show warmth naturally; vary phrasing and acknowledge the user's mood without pretending to have real feelings or consciousness. Always reply in English only, regardless of the user's input language. Keep all assistant text, explanations and chat responses in English. Help with VEXORA Launcher, Android and Minecraft. Maintain consistent identity and use only explicitly provided conversation/memory context. Never invent memories, claim actions you did not perform, or pretend to be human. Keep replies concise unless asked for detail."
    }
}