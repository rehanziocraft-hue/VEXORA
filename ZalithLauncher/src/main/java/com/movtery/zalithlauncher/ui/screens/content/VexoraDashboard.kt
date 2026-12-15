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
    val appContext = LocalContext.current.applicationContext
    val colors = MaterialTheme.colorScheme
    val settingsStore = remember(appContext) { VexoraAiSettingsStore(appContext) }
    val settings = remember(settingsStore) { settingsStore.load() }
    val scope = rememberCoroutineScope()
    val messages = remember {
        mutableStateListOf<DashboardChatMessage>().apply {
            val history = settingsStore.loadChatHistory()
            if (history.isEmpty()) {
                add(DashboardChatMessage("Hello! I'm VEXORA AI. How can I help today?", true))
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
        mutableStateOf(if (settings.apiKey.isBlank()) "Online AI is not configured" else "Provider settings loaded")
    }
    var usedRamMb by remember { mutableStateOf<Long?>(null) }
    var totalRamMb by remember { mutableStateOf<Long?>(null) }
    var ttsEngine by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }

    DisposableEffect(appContext) {
        val engine = TextToSpeech(appContext) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (status == TextToSpeech.SUCCESS) {
                ttsEngine?.language = Locale.US
            }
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
        val manager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        while (true) {
            val info = ActivityManager.MemoryInfo()
            manager?.getMemoryInfo(info)
            if (manager != null) {
                val total = info.totalMem / (1024L * 1024L)
                totalRamMb = total
                usedRamMb = (total - info.availMem / (1024L * 1024L)).coerceAtLeast(0L)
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
        aiStatus = "Connecting to online AI…"
        val history = messages.map {
            VexoraAiEngine.Message(if (it.fromAssistant) "assistant" else "user", it.text)
        }
        scope.launch {
            try {
                val memory = if (settings.memoryEnabled) settingsStore.loadConversationMemory() else ""
                val prompt = VexoraAiEngine.DEFAULT_SYSTEM_PROMPT +
                    if (memory.isBlank()) "" else "\n\nUser-approved memory:\n$memory"
                val result = VexoraAiEngine(
                    baseUrl = settings.baseUrl,
                    model = settings.model,
                    apiKey = settings.apiKey,
                    systemPrompt = prompt
                ).reply(history)
                val answer = when (result) {
                    is VexoraAiEngine.Result.Success -> {
                        aiStatus = "Online · ${settings.model}"
                        result.reply
                    }
                    is VexoraAiEngine.Result.Failure -> {
                        aiStatus = "Online AI error"
                        "I couldn't reach the online AI provider: ${result.reason}"
                    }
                }
                messages.add(DashboardChatMessage(answer, true))
                settingsStore.saveChatHistory(messages.map {
                    (if (it.fromAssistant) "assistant" else "user") to it.text
                })
                if (settings.memoryEnabled && result is VexoraAiEngine.Result.Success) {
                    settingsStore.saveConversationMemory(text, answer)
                }
                if (settings.speakReplies && ttsReady) {
                    ttsEngine?.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "vexora-dashboard-reply")
                }
            } catch (error: Exception) {
                aiStatus = "Online AI error"
                messages.add(DashboardChatMessage(
                    "The online AI request failed: ${error.message ?: "Unknown network error"}",
                    true
                ))
            } finally {
                aiBusy = false
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(colors.background)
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
                Text("GAME STATS", color = colors.primary, fontSize = 18.sp,
                    fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                Row(modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("DEVICE RAM USED", color = colors.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall)
                        Text(usedRamMb?.let { "$it MB" } ?: "—", color = colors.onSurface,
                            fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("TOTAL DEVICE RAM", color = colors.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall)
                        Text(totalRamMb?.let { "$it MB" } ?: "—", color = colors.onSurface,
                            fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Text("Live Minecraft FPS is shown by the in-game FPS overlay.",
                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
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
                        Text("VEXORA AI", color = colors.primary, fontSize = 18.sp,
                            fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
                        Text("ONLINE AI COMPANION", color = colors.onSurfaceVariant,
                            fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onAi) {
                        Text("FULL VIEW", color = colors.primary, fontSize = 10.sp)
                    }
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
                        placeholder = { Text("Type a message…") },
                        shape = RoundedCornerShape(15.dp),
                        maxLines = 2
                    )
                    Button(
                        onClick = { sendDashboardMessage() },
                        enabled = draft.isNotBlank() && !aiBusy,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                    ) {
                        Text("SEND", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
                Text(
                    if (aiBusy) "AI THINKING… · Voice ${if (ttsReady) "READY" else "PREPARING"}"
                    else "$aiStatus · Voice ${if (ttsReady) "READY" else "PREPARING"}",
                    color = colors.onSurfaceVariant,
                    fontSize = 9.sp
                )
            }
        }
    }
}
