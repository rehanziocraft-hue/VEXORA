package com.movtery.zalithlauncher.ui.screens.content

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stores provider configuration locally. The API key is encrypted with an
 * Android Keystore AES-GCM key and is never written as plaintext to preferences.
 */
internal class VexoraAiSettingsStore(context: Context) {
    data class Settings(
        val baseUrl: String = "https://api.openai.com",
        val model: String = "gpt-4o-mini",
        val apiKey: String = "",
        val speakReplies: Boolean = true,
        val memoryEnabled: Boolean = false
    )

    private val preferences = context.applicationContext
        .getSharedPreferences("vexora_ai_settings", Context.MODE_PRIVATE)

    fun load(): Settings = Settings(
        baseUrl = preferences.getString("base_url", "https://api.openai.com") ?: "https://api.openai.com",
        model = preferences.getString("model", "gpt-4o-mini") ?: "gpt-4o-mini",
        apiKey = runCatching { decrypt(preferences.getString("api_key_enc", null)) }.getOrDefault(""),
        speakReplies = preferences.getBoolean("speak_replies", true),
        memoryEnabled = preferences.getBoolean("memory_enabled", false)
    )

    fun save(settings: Settings) {
        val encryptedKey = if (settings.apiKey.isBlank()) null else encrypt(settings.apiKey)
        preferences.edit()
            .putString("base_url", settings.baseUrl.trim())
            .putString("model", settings.model.trim())
            .putString("api_key_enc", encryptedKey)
            .putBoolean("speak_replies", settings.speakReplies)
            .putBoolean("memory_enabled", settings.memoryEnabled)
            .apply()
    }

    fun saveConversationMemory(userText: String, assistantText: String) {
        if (!preferences.getBoolean("memory_enabled", false)) return
        val old = runCatching { decrypt(preferences.getString("memory_enc", null)) }.getOrDefault("")
        val entry = "User: ${userText.take(500)}\nVEXORA: ${assistantText.take(700)}"
        val updated = (old.lines().filter { it.isNotBlank() } + entry)
            .takeLast(20).joinToString("\n---\n").takeLast(12000)
        preferences.edit().putString("memory_enc", encrypt(updated)).apply()
    }

    fun loadConversationMemory(): String {
        if (!preferences.getBoolean("memory_enabled", false)) return ""
        return runCatching { decrypt(preferences.getString("memory_enc", null)) }.getOrDefault("")
    }

    fun clearConversationMemory() {
        preferences.edit().remove("memory_enc").apply()
    }

    /** Persist the visible conversation separately from user-approved long-term memory. */
    fun saveChatHistory(messages: List<Pair<String, String>>) {
        val array = org.json.JSONArray()
        messages.takeLast(200).forEach { (role, content) ->
            if (role in setOf("user", "assistant") && content.isNotBlank()) {
                array.put(org.json.JSONObject().put("role", role).put("content", content.take(6000)))
            }
        }
        preferences.edit().putString("chat_history_enc", encrypt(array.toString())).apply()
    }

    fun loadChatHistory(): List<Pair<String, String>> {
        val raw = runCatching { decrypt(preferences.getString("chat_history_enc", null)) }.getOrDefault("")
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = org.json.JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val role = item.optString("role")
                val content = item.optString("content")
                if (role in setOf("user", "assistant") && content.isNotBlank()) role to content else null
            }
        }.getOrDefault(emptyList())
    }

    fun clearChatHistory() {
        preferences.edit().remove("chat_history_enc").apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private fun encrypt(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val combined = cipher.iv + encrypted
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String?): String {
        if (encoded.isNullOrBlank()) return ""
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        require(combined.size > IV_LENGTH)
        val iv = combined.copyOfRange(0, IV_LENGTH)
        val encrypted = combined.copyOfRange(IV_LENGTH, combined.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(encrypted).toString(Charsets.UTF_8)
    }

    private companion object {
        const val KEY_ALIAS = "vexora_ai_provider_key_v1"
        const val IV_LENGTH = 12
    }
}
