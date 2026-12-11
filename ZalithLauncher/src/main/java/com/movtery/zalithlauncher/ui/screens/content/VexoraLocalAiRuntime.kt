package com.movtery.zalithlauncher.ui.screens.content

import android.content.Context
import android.os.StatFs
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message as LiteRtMessage
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Optional on-device VEXORA language model.
 *
 * The model is downloaded only after an explicit user action and is kept outside
 * the APK. CPU backend is selected for broad compatibility with older Android
 * phones; performance and memory use still depend on the device.
 */
internal object VexoraLocalAiRuntime {
    const val MODEL_NAME = "Qwen3-0.6B.litertlm"
    const val MODEL_SIZE_LABEL = "614 MB"
    private const val MODEL_URL =
        "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B.litertlm"
    private const val MODEL_SHA256 =
        "c5f39b4191926786c3e6668b62af4d6eb15248dfc7a5348252a9b406f33f2108"
    private const val MIN_MODEL_BYTES = 600_000_000L
    private const val MAX_MODEL_BYTES = 650_000_000L

    private val worker = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "VexoraLocalAI").apply { isDaemon = true }
    }
    private val dispatcher = worker.asCoroutineDispatcher()
    private val mutex = Mutex()
    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.MINUTES)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.MINUTES)
        .build()

    private var engine: Engine? = null
    private var loadedPath: String? = null

    fun modelFile(context: Context): File =
        File(context.applicationContext.filesDir, "vexora-ai/$MODEL_NAME")

    fun isModelDownloaded(context: Context): Boolean {
        val file = modelFile(context)
        return file.isFile && file.length() in MIN_MODEL_BYTES..MAX_MODEL_BYTES
    }

    suspend fun downloadModel(
        context: Context,
        onProgress: (Float) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val target = modelFile(context)
        if (isModelDownloaded(context)) return@withContext Result.success(Unit)

        val parent = target.parentFile ?: return@withContext Result.failure(
            IllegalStateException("Folder model tidak tersedia.")
        )
        val available = StatFs(context.applicationContext.filesDir.path).availableBytes
        if (available < 750_000_000L) {
            return@withContext Result.failure(
                IllegalStateException("Ruang kosong tidak mencukupi. Sediakan sekurang-kurangnya 750 MB.")
            )
        }

        parent.mkdirs()
        val temporary = File(parent, "$MODEL_NAME.part")
        temporary.delete()
        try {
            val request = Request.Builder().url(MODEL_URL).get().build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("Muat turun model gagal (HTTP ${response.code}).")
                }
                val body = response.body ?: throw IllegalStateException("Fail model kosong.")
                val total = body.contentLength()
                if (total !in MIN_MODEL_BYTES..MAX_MODEL_BYTES) {
                    throw IllegalStateException("Saiz model tidak sepadan dengan model 614 MB.")
                }
                val digest = MessageDigest.getInstance("SHA-256")
                var copied = 0L
                body.byteStream().use { input ->
                    FileOutputStream(temporary).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            digest.update(buffer, 0, count)
                            copied += count
                            onProgress((copied.toFloat() / total).coerceIn(0f, 1f))
                        }
                        output.fd.sync()
                    }
                }
                if (copied != total) {
                    throw IllegalStateException("Muat turun tidak lengkap.")
                }
                val hash = digest.digest().joinToString("") { "%02x".format(it) }
                if (!hash.equals(MODEL_SHA256, ignoreCase = true)) {
                    throw IllegalStateException("Pengesahan SHA-256 model gagal.")
                }
            }
            if (target.exists()) target.delete()
            if (!temporary.renameTo(target)) {
                temporary.copyTo(target, overwrite = true)
                temporary.delete()
            }
            onProgress(1f)
            Result.success(Unit)
        } catch (error: Exception) {
            temporary.delete()
            Result.failure(error)
        }
    }

    suspend fun reply(
        context: Context,
        systemPrompt: String,
        history: List<VexoraAiEngine.Message>
    ): String? = withContext(dispatcher) {
        mutex.withLock {
            val latest = history.lastOrNull { it.role == "user" }?.content.orEmpty()
            val file = modelFile(context)
            if (!file.isFile || file.length() !in MIN_MODEL_BYTES..MAX_MODEL_BYTES || latest.isBlank()) {
                return@withLock null
            }
            try {
                val activeEngine = engine?.takeIf { loadedPath == file.absolutePath } ?: run {
                    releaseEngine()
                    Engine(
                        EngineConfig(
                            modelPath = file.absolutePath,
                            backend = Backend.CPU(),
                            cacheDir = context.applicationContext.cacheDir.path
                        )
                    ).also {
                        it.initialize()
                        engine = it
                        loadedPath = file.absolutePath
                    }
                }

                val initialMessages = history.dropLast(1).takeLast(12).mapNotNull { item ->
                    when (item.role) {
                        "user" -> LiteRtMessage.user(item.content.take(1500))
                        "assistant" -> LiteRtMessage.model(item.content.take(1500))
                        else -> null
                    }
                }
                val config = ConversationConfig(
                    systemInstruction = Contents.of(systemPrompt.take(5000)),
                    initialMessages = initialMessages,
                    samplerConfig = SamplerConfig(topK = 20, topP = 0.9, temperature = 0.7)
                )
                activeEngine.createConversation(config).use { conversation ->
                    val answer = StringBuilder()
                    conversation.sendMessageAsync(latest.take(2000)).collect { chunk ->
                        answer.append(chunk.toString())
                    }
                    answer.toString().trim().ifBlank { null }
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun unload() = withContext(dispatcher) {
        mutex.withLock { releaseEngine() }
    }

    private fun releaseEngine() {
        runCatching { engine?.close() }
        engine = null
        loadedPath = null
    }
}
