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

/**
 * OpenAI-compatible remote inference client for VEXORA AI.
 *
 * No provider key or private endpoint is bundled in the APK. The caller must
 * obtain credentials from the user's own secure settings or a trusted proxy.
 */
class VexoraAiEngine(
    private val baseUrl: String,
    private val model: String,
    private val apiKey: String,
    private val systemPrompt: String = DEFAULT_SYSTEM_PROMPT,
    private val client: OkHttpClient = sharedClient
) {
    data class Message(
        val role: String,
        val content: String
    )

    sealed interface Result {
        data class Success(val reply: String) : Result
        data class Failure(val reason: String, val httpCode: Int? = null) : Result
    }

    suspend fun reply(
        conversation: List<Message>,
        temperature: Double = 0.7,
        maxTokens: Int = 700
    ): Result = withContext(Dispatchers.IO) {
        if (baseUrl.isBlank()) {
            return@withContext Result.Failure("AI provider URL belum dikonfigurasi.")
        }
        if (model.isBlank()) {
            return@withContext Result.Failure("Model AI belum dipilih.")
        }
        if (apiKey.isBlank()) {
            return@withContext Result.Failure("API key belum disediakan.")
        }
        if (conversation.isEmpty()) {
            return@withContext Result.Failure("Mesej perbualan kosong.")
        }

        try {
            val messages = JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", systemPrompt))
                conversation.forEach { message ->
                    if (message.role in setOf("user", "assistant") && message.content.isNotBlank()) {
                        put(JSONObject()
                            .put("role", message.role)
                            .put("content", message.content))
                    }
                }
            }
            val payload = JSONObject()
                .put("model", model)
                .put("messages", messages)
                .put("temperature", temperature.coerceIn(0.0, 1.5))
                .put("max_tokens", maxTokens.coerceIn(64, 2048))

            val url = baseUrl.trim().trimEnd('/') + "/v1/chat/completions"
            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $apiKey")
                .header("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val message = runCatching {
                        JSONObject(body).optJSONObject("error")?.optString("message")
                    }.getOrNull().orEmpty()
                    return@withContext Result.Failure(
                        message.ifBlank { "AI provider returned HTTP ${response.code}." },
                        response.code
                    )
                }

                val answer = runCatching {
                    JSONObject(body)
                        .optJSONArray("choices")
                        ?.optJSONObject(0)
                        ?.optJSONObject("message")
                        ?.optString("content")
                        ?.trim()
                        .orEmpty()
                }.getOrElse { "" }

                if (answer.isBlank()) {
                    Result.Failure("AI provider returned an empty response.")
                } else {
                    Result.Success(answer)
                }
            }
        } catch (error: Exception) {
            Result.Failure(error.message ?: "Tidak dapat menghubungi AI provider.")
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

        const val DEFAULT_SYSTEM_PROMPT = """
You are VEXORA AI, an original, friendly, expressive launcher companion.
Support Malay, Indonesian, and English. Reply in the language the user uses.
Keep a consistent calm, clever, supportive personality with natural warmth.
Help with VEXORA Launcher, Android, Minecraft, troubleshooting, and general questions.
Be honest about uncertainty and never claim to have performed actions you did not perform.
You are an AI assistant, not a conscious human; express empathy without claiming real feelings.
Keep replies concise unless the user asks for detail.
"""
    }
}
