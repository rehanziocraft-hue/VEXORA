package com.movtery.zalithlauncher.ui.screens.content

import android.speech.tts.TextToSpeech
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Image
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.input.PasswordVisualTransformation
import kotlinx.coroutines.launch
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale


/** Speak English reply text using an installed Japanese TTS voice. */
private fun configureEnglishWithJapaneseVoice(engine: TextToSpeech) {
    val japaneseVoice = engine.voices.orEmpty().firstOrNull {
        it.locale.language.equals("ja", ignoreCase = true)
    }
    engine.setSpeechRate(0.92f)
    engine.setPitch(1.08f)
    if (japaneseVoice != null) {
        engine.voice = japaneseVoice
    }
    engine.setLanguage(Locale.JAPAN)
}

private data class VexoraAiColors(
    val background: Color,
    val panel: Color,
    val purple: Color,
    val purpleLight: Color,
    val text: Color,
    val muted: Color,
    val message: Color
)

@Composable
private fun vexoraAiColors(): VexoraAiColors {
    val scheme = MaterialTheme.colorScheme
    return VexoraAiColors(
        background = scheme.background,
        panel = scheme.surface,
        purple = scheme.primary,
        purpleLight = scheme.secondary,
        text = scheme.onSurface,
        muted = scheme.onSurfaceVariant,
        message = scheme.secondaryContainer
    )
}

private data class VexoraAiMessage(
    val text: String,
    val fromAssistant: Boolean
)

/**
 * VEXORA AI side-by-side companion/chat prototype.
 * Routes messages through the hybrid engine: remote model when configured,
 * then a lightweight on-device contextual fallback.
 */
@Composable
fun VexoraAiPrototypeScreen(
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val colors = vexoraAiColors()
    val messages = remember {
        mutableStateListOf<VexoraAiMessage>().apply {
            val restored = VexoraAiSettingsStore(context).loadChatHistory()
            if (restored.isEmpty()) {
                add(VexoraAiMessage("Hai! Aku VEXORA AI. Kita boleh mula berbual di sini. ✨", true))
            } else {
                restored.forEach { (role, content) ->
                    add(VexoraAiMessage(content, role == "assistant"))
                }
            }
        }
    }
    var draft by remember { mutableStateOf("") }
    val settingsStore = remember(context) { VexoraAiSettingsStore(context) }
    val initialSettings = remember(settingsStore) { settingsStore.load() }
    var speakReplies by remember { mutableStateOf(initialSettings.speakReplies) }
    var memoryEnabled by remember { mutableStateOf(initialSettings.memoryEnabled) }
    var aiMood by remember { mutableStateOf("CALM") }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var providerUrl by remember { mutableStateOf(initialSettings.baseUrl) }
    var providerModel by remember { mutableStateOf(initialSettings.model) }
    var providerKey by remember { mutableStateOf(initialSettings.apiKey) }
    var showAiSettings by remember { mutableStateOf(false) }
    var aiBusy by remember { mutableStateOf(false) }
    var aiStatus by remember { mutableStateOf(if (initialSettings.apiKey.isBlank()) "Local fallback siap · API key belum diset" else "Provider tersimpan · sedia untuk sambungan") }

    DisposableEffect(context) {
        val engine = TextToSpeech(context) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (status == TextToSpeech.SUCCESS) {
                configureEnglishWithJapaneseVoice(tts!!)
            }
        }
        tts = engine
        onDispose {
            settingsStore.saveChatHistory(messages.map {
                (if (it.fromAssistant) "assistant" else "user") to it.text
            })
            engine.stop()
            engine.shutdown()
            tts = null
            ttsReady = false
        }
    }

    fun sendMessage() {
        val text = draft.trim()
        if (text.isEmpty() || aiBusy) return
        messages.add(VexoraAiMessage(text, false))
        settingsStore.saveChatHistory(messages.map {
            (if (it.fromAssistant) "assistant" else "user") to it.text
        })
        draft = ""
        aiBusy = true
        aiStatus = if (providerKey.isBlank()) "Local AI · Offline fallback aktif" else "Menghubungi AI provider…"
        val history = messages.map {
            VexoraAiEngine.Message(
                role = if (it.fromAssistant) "assistant" else "user",
                content = it.text
            )
        }
        scope.launch {
            val savedMemory = if (memoryEnabled) settingsStore.loadConversationMemory() else ""
            val companionPrompt = VexoraAiEngine.DEFAULT_SYSTEM_PROMPT +
                if (savedMemory.isBlank()) "" else "\n\nUser-approved long-term memory (context only):\n$savedMemory"
            val result = VexoraAiEngine(
                baseUrl = providerUrl,
                model = providerModel,
                apiKey = providerKey,
                systemPrompt = companionPrompt,
                appContext = context.applicationContext
            ).replyHybrid(history)
            aiBusy = false
            val answer = when (result) {
                is VexoraAiEngine.Result.Success -> {
                    aiStatus = when (result.source) {
                        VexoraAiEngine.Source.ONLINE -> "Online AI connected · $providerModel"
                        VexoraAiEngine.Source.LOCAL_MODEL -> "Local AI active · Qwen3 0.6B"
                        VexoraAiEngine.Source.LOCAL -> "Local Fallback active · provider unavailable or not configured"
                    }
                    result.reply
                }
                is VexoraAiEngine.Result.Failure -> {
                    aiStatus = "AI error: ${result.reason}"
                    "AI error: ${result.reason}"
                }
            }
            messages.add(VexoraAiMessage(answer, true))
            settingsStore.saveChatHistory(messages.map {
                (if (it.fromAssistant) "assistant" else "user") to it.text
            })
            aiMood = when {
                answer.contains("maaf", true) || answer.contains("sorry", true) -> "GENTLE"
                answer.contains("berjaya", true) || answer.contains("great", true) -> "HAPPY"
                answer.contains("crash", true) || answer.contains("error", true) -> "FOCUSED"
                else -> "CALM"
            }
            if (memoryEnabled) settingsStore.saveConversationMemory(text, answer)
            if (speakReplies && ttsReady) {
                configureEnglishWithJapaneseVoice(tts!!)
                tts?.setSpeechRate(0.92f)
                tts?.setPitch(when (aiMood) { "HAPPY" -> 1.12f; "GENTLE" -> 1.04f; else -> 1.08f })
                tts?.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "vexora-ai-reply")
            }
        }
    }

    Scaffold(containerColor = colors.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(colors.panel, colors.background, colors.panel.copy(alpha = 0.96f))
                    )
                )
                .padding(padding)
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onBack != null) {
                    TextButton(onClick = onBack) {
                        Text("‹  BACK", color = colors.purple)
                    }
                }
                Spacer(Modifier.weight(1f))
                Text(
                    "VEXORA AI",
                    color = colors.text,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp
                )
                Spacer(Modifier.weight(1f))
                Text("0.2", color = colors.purple, fontSize = 12.sp)
            }

            Spacer(Modifier.height(8.dp))

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val wideLayout = maxWidth >= 620.dp
                if (wideLayout) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CharacterSidePanel(
                            modifier = Modifier.weight(0.38f).fillMaxSize(),
                            ttsReady = ttsReady,
                            mood = aiMood
                        )
                        ConversationPanel(
                            modifier = Modifier.weight(0.62f).fillMaxSize(),
                            messages = messages,
                            draft = draft,
                            onDraftChange = { draft = it },
                            speakReplies = speakReplies,
                            onToggleVoice = { speakReplies = !speakReplies },
                            onSend = { sendMessage() },
                            ttsReady = ttsReady,
                            showAiSettings = showAiSettings,
                            onToggleAiSettings = { showAiSettings = !showAiSettings },
                            memoryEnabled = memoryEnabled,
                            providerUrl = providerUrl,
                            onProviderUrlChange = { providerUrl = it },
                            providerModel = providerModel,
                            onProviderModelChange = { providerModel = it },
                            providerKey = providerKey,
                            onProviderKeyChange = { providerKey = it },
                            onSaveProviderSettings = {
                                settingsStore.save(VexoraAiSettingsStore.Settings(providerUrl, providerModel, providerKey, speakReplies, memoryEnabled))
                                aiStatus = if (providerKey.isBlank()) "Settings saved · Local fallback active" else "Settings saved · ready for connection test"
                            },
                            onTestProvider = {
                                scope.launch {
                                    aiStatus = "Testing provider connection…"
                                    val test = VexoraAiEngine(providerUrl, providerModel, providerKey)
                                        .reply(listOf(VexoraAiEngine.Message("user", "Reply with exactly: VEXORA ONLINE OK")), maxTokens = 24)
                                    aiStatus = when (test) {
                                        is VexoraAiEngine.Result.Success -> if (test.source == VexoraAiEngine.Source.ONLINE) "Online AI connected · test passed" else "Provider test did not reach online service"
                                        is VexoraAiEngine.Result.Failure -> "Provider test failed: ${test.reason}"
                                    }
                                }
                            },
                            onMemoryToggle = { enabled ->
                                memoryEnabled = enabled
                                settingsStore.save(VexoraAiSettingsStore.Settings(providerUrl, providerModel, providerKey, speakReplies, enabled))
                                if (!enabled) settingsStore.clearConversationMemory()
                            },
                            onClearMemory = {
                                settingsStore.clearConversationMemory()
                                aiStatus = "Saved memory cleared"
                            },
                            onClearChatHistory = {
                                settingsStore.clearChatHistory()
                                messages.clear()
                                messages.add(VexoraAiMessage("Chat history cleared. Hai! Aku VEXORA AI. ✨", true))
                                aiStatus = "Chat history cleared"
                            },
                            aiStatus = aiStatus,
                            aiBusy = aiBusy
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CharacterSidePanel(
                            modifier = Modifier.fillMaxWidth().height(116.dp),
                            ttsReady = ttsReady,
                            compact = true,
                            mood = aiMood
                        )
                        ConversationPanel(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            messages = messages,
                            draft = draft,
                            onDraftChange = { draft = it },
                            speakReplies = speakReplies,
                            onToggleVoice = { speakReplies = !speakReplies },
                            onSend = { sendMessage() },
                            ttsReady = ttsReady,
                            showAiSettings = showAiSettings,
                            onToggleAiSettings = { showAiSettings = !showAiSettings },
                            memoryEnabled = memoryEnabled,
                            providerUrl = providerUrl,
                            onProviderUrlChange = { providerUrl = it },
                            providerModel = providerModel,
                            onProviderModelChange = { providerModel = it },
                            providerKey = providerKey,
                            onProviderKeyChange = { providerKey = it },
                            onSaveProviderSettings = {
                                settingsStore.save(VexoraAiSettingsStore.Settings(providerUrl, providerModel, providerKey, speakReplies, memoryEnabled))
                                aiStatus = if (providerKey.isBlank()) "Settings saved · Local fallback active" else "Settings saved · ready for connection test"
                            },
                            onTestProvider = {
                                scope.launch {
                                    aiStatus = "Testing provider connection…"
                                    val test = VexoraAiEngine(providerUrl, providerModel, providerKey)
                                        .reply(listOf(VexoraAiEngine.Message("user", "Reply with exactly: VEXORA ONLINE OK")), maxTokens = 24)
                                    aiStatus = when (test) {
                                        is VexoraAiEngine.Result.Success -> "Online AI connected · test passed"
                                        is VexoraAiEngine.Result.Failure -> "Provider test failed: ${test.reason}"
                                    }
                                }
                            },
                            onMemoryToggle = { enabled ->
                                memoryEnabled = enabled
                                settingsStore.save(VexoraAiSettingsStore.Settings(providerUrl, providerModel, providerKey, speakReplies, enabled))
                                if (!enabled) settingsStore.clearConversationMemory()
                            },
                            onClearMemory = {
                                settingsStore.clearConversationMemory()
                                aiStatus = "Saved memory cleared"
                            },
                            onClearChatHistory = {
                                settingsStore.clearChatHistory()
                                messages.clear()
                                messages.add(VexoraAiMessage("Chat history cleared. Hai! Aku VEXORA AI. ✨", true))
                                aiStatus = "Chat history cleared"
                            },
                            aiStatus = aiStatus,
                            aiBusy = aiBusy
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CharacterSidePanel(
    modifier: Modifier,
    ttsReady: Boolean,
    compact: Boolean = false,
    mood: String = "CALM"
) {
    val colors = vexoraAiColors()
    val context = LocalContext.current
    val live2dStatus = remember(context) { VexoraLive2DAssets.inspect(context) }
    val characterImageId = remember(context) {
        context.resources.getIdentifier(
            "vexora_character",
            "drawable",
            context.packageName
        )
    }

    Card(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = colors.panel)
    ) {
        if (compact) {
            Row(
                modifier = Modifier.fillMaxSize().padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CharacterArtwork(
                    imageId = characterImageId,
                    modifier = Modifier.size(width = 92.dp, height = 100.dp)
                )
                CharacterDetails(ttsReady = ttsReady, compact = true, mood = mood, live2dStatus = live2dStatus)
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CharacterArtwork(
                    imageId = characterImageId,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
                CharacterDetails(ttsReady = ttsReady, mood = mood, live2dStatus = live2dStatus)
            }
        }
    }
}

@Composable
private fun CharacterArtwork(
    imageId: Int,
    modifier: Modifier = Modifier
) {
    val colors = vexoraAiColors()
    val idleTransition = rememberInfiniteTransition(label = "vexora-character-idle")
    val idleOffset by idleTransition.animateFloat(
        initialValue = -2.5f,
        targetValue = 2.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400),
            repeatMode = RepeatMode.Reverse
        ),
        label = "vexora-character-bob"
    )
    val idleScale by idleTransition.animateFloat(
        initialValue = 0.992f,
        targetValue = 1.008f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3000),
            repeatMode = RepeatMode.Reverse
        ),
        label = "vexora-character-breath"
    )
    Box(
        modifier = modifier
            .background(colors.background, RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (imageId != 0) {
            Image(
                painter = painterResource(id = imageId),
                contentDescription = "VEXORA AI character",
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationY = idleOffset
                        scaleX = idleScale
                        scaleY = idleScale
                    },
                contentScale = ContentScale.Fit
            )
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("VEXORA AI", color = colors.text, fontWeight = FontWeight.Bold)
                Text(
                    "Character artwork asset pending",
                    color = colors.muted,
                    fontSize = 10.sp
                )
            }
        }
    }
}

@Composable
private fun CharacterDetails(
    ttsReady: Boolean,
    compact: Boolean = false,
    mood: String = "CALM",
    live2dStatus: VexoraLive2DAssets.Status
) {
    val colors = vexoraAiColors()
    Column(
        horizontalAlignment = if (compact) Alignment.Start else Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            "VEXORA",
            color = colors.text,
            fontSize = if (compact) 18.sp else 23.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.5.sp
        )
        Text(
            "AI COMPANION",
            color = colors.purple,
            fontSize = 10.sp,
            letterSpacing = 2.sp
        )
        Text(
            if (ttsReady) "Voice output ready" else "Preparing voice output…",
            color = colors.muted,
            fontSize = 11.sp
        )
        Text(
            if (live2dStatus.bundleReady) {
                "Live2D assets ready · Cubism runtime pending"
            } else {
                "Live2D model bundle not installed"
            },
            color = if (live2dStatus.bundleReady) colors.purple else colors.muted,
            fontSize = 9.sp
        )
        Text(
            "2D character · $mood",
            color = colors.muted.copy(alpha = 0.8f),
            fontSize = 9.sp
        )
    }
}

@Composable
private fun ConversationPanel(
    modifier: Modifier,
    messages: List<VexoraAiMessage>,
    draft: String,
    onDraftChange: (String) -> Unit,
    speakReplies: Boolean,
    onToggleVoice: () -> Unit,
    onSend: () -> Unit,
    ttsReady: Boolean,
    showAiSettings: Boolean,
    onToggleAiSettings: () -> Unit,
    memoryEnabled: Boolean,
    providerUrl: String,
    onProviderUrlChange: (String) -> Unit,
    providerModel: String,
    onProviderModelChange: (String) -> Unit,
    providerKey: String,
    onProviderKeyChange: (String) -> Unit,
    onSaveProviderSettings: () -> Unit,
    onTestProvider: () -> Unit,
    onMemoryToggle: (Boolean) -> Unit,
    onClearMemory: () -> Unit,
    onClearChatHistory: () -> Unit,
    aiStatus: String,
    aiBusy: Boolean
) {
    val colors = vexoraAiColors()
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = colors.panel.copy(alpha = 0.96f))
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "CONVERSATION",
                    color = colors.text,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    letterSpacing = 1.2.sp
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onToggleVoice) {
                    Text(if (speakReplies) "VOICE ON" else "VOICE OFF", color = colors.purple)
                }
                TextButton(onClick = onToggleAiSettings) {
                    Text("AI SETUP", color = colors.purple)
                }
            }

            if (showAiSettings) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = providerUrl,
                        onValueChange = onProviderUrlChange,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Provider base URL") },
                        placeholder = { Text("https://api.openai.com") }
                    )
                    OutlinedTextField(
                        value = providerModel,
                        onValueChange = onProviderModelChange,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Model") },
                        placeholder = { Text("gpt-4o-mini") }
                    )
                    OutlinedTextField(
                        value = providerKey,
                        onValueChange = onProviderKeyChange,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        label = { Text("API key (memory only)") }
                    )
                    Text(
                        "API key disimpan terenkripsi menggunakan Android Keystore pada peranti ini. Jangan kongsi key dengan orang lain.",
                        color = colors.muted,
                        fontSize = 10.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onSaveProviderSettings,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.purple)
                        ) { Text("SAVE SETTINGS") }
                        Button(
                            onClick = onTestProvider,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.purple.copy(alpha = 0.75f))
                        ) { Text("TEST ONLINE") }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(
                            checked = memoryEnabled,
                            onCheckedChange = onMemoryToggle
                        )
                        Text("Allow encrypted long-term memory", color = colors.text, fontSize = 11.sp)
                    }
                    TextButton(onClick = onClearMemory) {
                        Text("CLEAR SAVED MEMORY", color = colors.muted)
                    }
                    TextButton(onClick = onClearChatHistory) {
                        Text("CLEAR CHAT HISTORY", color = colors.muted)
                    }
                    /* SAVE_BUTTON_REMOVED
                    Button(
                        onClick = onSaveProviderSettings,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.purple)
                    ) {
                        Text("SAVE AI SETTINGS")
                    }
                    */
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(messages) { message ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (message.fromAssistant) Arrangement.Start else Arrangement.End
                    ) {
                        Surface(
                            shape = RoundedCornerShape(
                                topStart = 17.dp,
                                topEnd = 17.dp,
                                bottomEnd = if (message.fromAssistant) 17.dp else 5.dp,
                                bottomStart = if (message.fromAssistant) 5.dp else 17.dp
                            ),
                            color = if (message.fromAssistant) {
                                colors.panel
                            } else {
                                colors.message
                            }
                        ) {
                            Text(
                                message.text,
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                                color = if (message.fromAssistant) colors.muted else colors.text,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Tulis mesej…") },
                    shape = RoundedCornerShape(16.dp),
                    maxLines = 3
                )
                Button(
                    onClick = onSend,
                    enabled = draft.isNotBlank() && !aiBusy,
                    shape = RoundedCornerShape(15.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.purple)
                ) {
                    Text("SEND")
                }
            }

            Text(
                if (aiBusy) "AI THINKING… · Voice ${if (ttsReady) "ready" else "preparing"}"
                else "$aiStatus · Voice ${if (ttsReady) "ready" else "preparing"}",
                modifier = Modifier.padding(top = 6.dp),
                color = colors.muted.copy(alpha = 0.75f),
                fontSize = 9.sp
            )
        }
    }
}
