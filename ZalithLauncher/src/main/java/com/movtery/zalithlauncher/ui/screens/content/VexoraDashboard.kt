package com.movtery.zalithlauncher.ui.screens.content

import android.app.ActivityManager
import android.content.Context
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private data class DashboardChatMessage(val text: String, val fromAssistant: Boolean)

/** Prefer English speech using an en-JP voice when installed; never switch to ja-JP
 * for English text, because that would read English with Japanese phonetics. */
private fun configureDashboardEnglishVoice(engine: TextToSpeech) {
    val englishVoices = engine.voices.orEmpty().filter {
        it.locale.language.equals("en", ignoreCase = true)
    }
    val preferred = englishVoices.firstOrNull {
        it.locale.country.equals("JP", ignoreCase = true)
    }
    val fallback = englishVoices.firstOrNull {
        it.locale.country.equals("US", ignoreCase = true)
    } ?: englishVoices.firstOrNull {
        it.locale.country.equals("GB", ignoreCase = true)
    } ?: englishVoices.firstOrNull()

    engine.setSpeechRate(0.92f)
    engine.setPitch(1.08f)
    if (preferred != null) {
        engine.voice = preferred
        engine.setLanguage(preferred.locale)
    } else if (fallback != null) {
        engine.voice = fallback
        engine.setLanguage(fallback.locale)
    } else {
        engine.setLanguage(Locale.US)
    }
}

@Composable
fun VexoraDashboard(
    onPlay: () -> Unit = {},
    onMusic: () -> Unit = {},
    onVersions: () -> Unit = {},
    onMods: () -> Unit = {},
    onSettings: () -> Unit = {},
    onResourcePacks: () -> Unit = {},
    onAi: () -> Unit = {}
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val colors = MaterialTheme.colorScheme
    val settingsStore = remember(appContext) { VexoraAiSettingsStore(appContext) }
    val settings = remember(settingsStore) { settingsStore.load() }
    val scope = rememberCoroutineScope()
    val messages = remember {
        mutableStateListOf<DashboardChatMessage>().apply {
            val history = settingsStore.loadChatHistory()
            if (history.isEmpty()) {
                add(DashboardChatMessage("Hai! Aku VEXORA AI. Nak buat apa hari ini? ✨", true))
            } else {
                history.takeLast(30).forEach { (role, text) ->
                    add(DashboardChatMessage(text, role == "assistant"))
                }
            }
        }
    }
    var draft by remember { mutableStateOf("") }
    var aiBusy by remember { mutableStateOf(false) }
    var aiStatus by remember {
        mutableStateOf(if (settings.apiKey.isBlank()) "Local fallback · Offline" else "AI provider tersimpan")
    }
    var usedRamMb by remember { mutableStateOf<Long?>(null) }
    var totalRamMb by remember { mutableStateOf<Long?>(null) }
    var ttsEngine by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }
    var localModelReady by remember { mutableStateOf(VexoraLocalAiRuntime.isModelDownloaded(appContext)) }
    var localModelBusy by remember { mutableStateOf(false) }
    var localModelProgress by remember { mutableStateOf(0f) }
    var localModelError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(appContext) {
        val engine = TextToSpeech(appContext) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (status == TextToSpeech.SUCCESS) ttsEngine?.let { configureDashboardEnglishVoice(it) }
        }
        ttsEngine = engine
        onDispose {
            settingsStore.saveChatHistory(messages.map {
                (if (it.fromAssistant) "assistant" else "user") to it.text
            })
            engine.stop()
            engine.shutdown()
            ttsEngine = null
            ttsReady = false
        }
    }

    LaunchedEffect(appContext) {
        val activityManager =
            appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        while (true) {
            val memoryInfo = ActivityManager.MemoryInfo()
            activityManager?.getMemoryInfo(memoryInfo)
            if (activityManager != null) {
                val total = memoryInfo.totalMem / (1024L * 1024L)
                val available = memoryInfo.availMem / (1024L * 1024L)
                totalRamMb = total
                usedRamMb = (total - available).coerceAtLeast(0L)
            }
            delay(2000L)
        }
    }

    fun sendDashboardMessage() {
        val text = draft.trim()
        if (text.isBlank() || aiBusy) return
        messages.add(DashboardChatMessage(text, false))
        settingsStore.saveChatHistory(messages.map {
            (if (it.fromAssistant) "assistant" else "user") to it.text
        })
        draft = ""
        aiBusy = true
        aiStatus = "VEXORA sedang berfikir…"
        val history = messages.map {
            VexoraAiEngine.Message(if (it.fromAssistant) "assistant" else "user", it.text)
        }
        scope.launch {
            val memory = if (settings.memoryEnabled) settingsStore.loadConversationMemory() else ""
            val prompt = VexoraAiEngine.DEFAULT_SYSTEM_PROMPT +
                if (memory.isBlank()) "" else "\n\nUser-approved memory:\n$memory"
            val result = VexoraAiEngine(
                baseUrl = settings.baseUrl,
                model = settings.model,
                apiKey = settings.apiKey,
                systemPrompt = prompt,
                appContext = appContext
            ).replyHybrid(history)
            val answer = when (result) {
                is VexoraAiEngine.Result.Success -> {
                    aiStatus = when (result.source) {
                        VexoraAiEngine.Source.ONLINE -> "Online AI · " + settings.model
                        VexoraAiEngine.Source.LOCAL_MODEL -> "Local AI · Qwen3 0.6B"
                        VexoraAiEngine.Source.LOCAL -> "Local fallback · Offline"
                    }
                    result.reply
                }
                is VexoraAiEngine.Result.Failure -> {
                    aiStatus = "AI error"
                    "Maaf, AI belum dapat menjawab: ${result.reason}"
                }
            }
            messages.add(DashboardChatMessage(answer, true))
            settingsStore.saveChatHistory(messages.map {
                (if (it.fromAssistant) "assistant" else "user") to it.text
            })
            if (settings.memoryEnabled) settingsStore.saveConversationMemory(text, answer)
            if (settings.speakReplies && ttsReady) {
                ttsEngine?.let { voice ->
                    configureDashboardEnglishVoice(voice)
                    voice.setSpeechRate(0.94f)
                    voice.setPitch(1.08f)
                    voice.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "vexora-dashboard-reply")
                }
            }
            aiBusy = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surface)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("GAME STATS", color = colors.primary, fontSize = 18.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("DEVICE RAM USED", color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        Text(usedRamMb?.let { "$it MB" } ?: "—", color = colors.onSurface, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("TOTAL DEVICE RAM", color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        Text(totalRamMb?.let { "$it MB" } ?: "—", color = colors.onSurface, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Text("Live Minecraft FPS is shown by the in-game FPS overlay.", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surface)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        modifier = Modifier.size(42.dp),
                        shape = CircleShape,
                        color = colors.primary.copy(alpha = 0.18f)
                    ) {
                        androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                            Text("V", color = colors.primary, fontWeight = FontWeight.Black, fontSize = 22.sp)
                        }
                    }
                    Column(modifier = Modifier.padding(start = 10.dp)) {
                        Text("VEXORA AI", color = colors.primary, fontSize = 18.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
                        Text("LABEL · AI COMPANION", color = colors.onSurfaceVariant, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onAi) { Text("FULL VIEW", color = colors.primary, fontSize = 10.sp) }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(messages) { message ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (message.fromAssistant) Arrangement.Start else Arrangement.End
                        ) {
                            Surface(
                                shape = RoundedCornerShape(15.dp),
                                color = if (message.fromAssistant) colors.surfaceVariant else colors.secondaryContainer
                            ) {
                                Text(
                                    message.text,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                                    color = if (message.fromAssistant) colors.onSurfaceVariant else colors.onSecondaryContainer,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("Chat terus dengan Label…") },
                        shape = RoundedCornerShape(15.dp),
                        maxLines = 2,
                        singleLine = false
                    )
                    Button(
                        onClick = { sendDashboardMessage() },
                        enabled = draft.isNotBlank() && !aiBusy,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                    ) { Text("SEND", color = Color.White, fontWeight = FontWeight.Bold) }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(
                        onClick = {
                            if (!localModelBusy && localModelReady) {
                                scope.launch {
                                    VexoraLocalAiRuntime.unload()
                                    aiStatus = "Local model unloaded from RAM"
                                }
                            } else if (!localModelBusy) {
                                localModelBusy = true
                                localModelProgress = 0f
                                localModelError = null
                                scope.launch {
                                    val result = VexoraLocalAiRuntime.downloadModel(appContext) {
                                        localModelProgress = it
                                    }
                                    result.onSuccess {
                                        localModelReady = true
                                        aiStatus = "Local AI model ready · Qwen3 0.6B"
                                    }.onFailure {
                                        localModelError = it.message ?: "Model download failed"
                                    }
                                    localModelBusy = false
                                }
                            }
                        },
                        enabled = !localModelBusy
                    ) {
                        Text(
                            when {
                                localModelReady -> "UNLOAD LOCAL AI FROM RAM"
                                localModelBusy -> "DOWNLOADING ${(localModelProgress * 100).toInt()}%"
                                else -> "DOWNLOAD LOCAL AI · 614 MB"
                            },
                            color = colors.primary,
                            fontSize = 9.sp
                        )
                    }
                    if (localModelError != null) {
                        Text(
                            localModelError.orEmpty(),
                            color = colors.error,
                            fontSize = 9.sp,
                            maxLines = 2
                        )
                    }
                }
                Text(
                    if (aiBusy) "LABEL THINKING…" else "$aiStatus · Voice ${if (ttsReady) "READY" else "PREPARING"}",
                    color = colors.onSurfaceVariant,
                    fontSize = 9.sp
                )
            }
        }
    }
}
