package com.movtery.zalithlauncher.ui.screens.content

import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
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
import androidx.compose.ui.viewinterop.AndroidView
import app.rive.runtime.kotlin.RiveAnimationView
import app.rive.runtime.kotlin.core.Fit
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import com.movtery.zalithlauncher.vexora.ai.VexoraPersonalityEngine


/**
 * Read English text with a Japanese TTS voice when the device provides one.
 * This gives the requested Japanese-style pronunciation; an English voice is
 * the compatibility fallback when no Japanese voice is installed.
 */
private fun configureJapaneseStyleVoice(engine: TextToSpeech) {
    val voices = engine.voices.orEmpty()
    val japaneseVoice = voices.firstOrNull {
        it.locale.language.equals("ja", ignoreCase = true) &&
            it.locale.country.equals("JP", ignoreCase = true)
    } ?: voices.firstOrNull {
        it.locale.language.equals("ja", ignoreCase = true)
    }
    val englishVoice = voices.firstOrNull {
        it.locale.language.equals("en", ignoreCase = true) &&
            it.locale.country.equals("US", ignoreCase = true)
    } ?: voices.firstOrNull {
        it.locale.language.equals("en", ignoreCase = true)
    }

    engine.setSpeechRate(0.92f)
    engine.setPitch(1.12f)
    when {
        japaneseVoice != null -> {
            engine.setLanguage(Locale.JAPAN)
            engine.voice = japaneseVoice
        }
        englishVoice != null -> {
            engine.setLanguage(Locale.US)
            engine.voice = englishVoice
        }
        else -> engine.setLanguage(Locale.US)
    }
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
 * All assistant replies are generated by the configured online AI provider.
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
                add(VexoraAiMessage(VexoraPersonalityEngine.greeting(), true))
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
    var ttsSpeaking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var providerUrl by remember { mutableStateOf(initialSettings.baseUrl) }
    var providerModel by remember { mutableStateOf(initialSettings.model) }
    var providerKey by remember { mutableStateOf(initialSettings.apiKey) }
    var showAiSettings by remember { mutableStateOf(false) }
    var aiBusy by remember { mutableStateOf(false) }
    var aiStatus by remember { mutableStateOf(if (initialSettings.apiKey.isBlank()) "Online AI not connected · Open AI Setup" else "Online provider settings saved · ready to connect") }

    DisposableEffect(context) {
        val engine = TextToSpeech(context) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (status == TextToSpeech.SUCCESS) {
                configureJapaneseStyleVoice(tts!!)
            }
        }
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                ttsSpeaking = true
            }

            override fun onDone(utteranceId: String?) {
                ttsSpeaking = false
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                ttsSpeaking = false
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                ttsSpeaking = false
            }
        })
        tts = engine
        onDispose {
            settingsStore.saveChatHistory(messages.map {
                (if (it.fromAssistant) "assistant" else "user") to it.text
            })
            engine.stop()
            engine.shutdown()
            tts = null
            ttsReady = false
            ttsSpeaking = false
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
        aiStatus = if (providerKey.isBlank()) "Online AI unavailable · API key required" else "Connecting to online AI…"
        val history = messages.map {
            VexoraAiEngine.Message(
                role = if (it.fromAssistant) "assistant" else "user",
                content = it.text
            )
        }
        scope.launch {
            val savedMemory = if (memoryEnabled) settingsStore.loadConversationMemory() else ""
            val companionPrompt = VexoraPersonalityEngine.systemPrompt(savedMemory)
            val result = VexoraAiEngine(
                baseUrl = providerUrl,
                model = providerModel,
                apiKey = providerKey,
                systemPrompt = companionPrompt
            ).reply(history)
            aiBusy = false
            val answer = when (result) {
                is VexoraAiEngine.Result.Success -> {
                    aiStatus = "Online AI connected · $providerModel"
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
            aiMood = VexoraPersonalityEngine.styleForReply(answer).emotion.name
            if (memoryEnabled) settingsStore.saveConversationMemory(text, answer)
            if (speakReplies && ttsReady) {
                configureJapaneseStyleVoice(tts!!)
                tts?.setSpeechRate(when (aiMood) { "HAPPY" -> 0.94f; "SLEEPY" -> 0.82f; else -> 0.88f })
                tts?.setPitch(when (aiMood) { "HAPPY" -> 1.22f; "SAD" -> 1.04f; "SLEEPY" -> 1.08f; else -> 1.16f })
                ttsSpeaking = true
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
                            mood = aiMood,
                            isTalking = ttsSpeaking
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
                                aiStatus = if (providerKey.isBlank()) "Settings saved · online AI requires an API key" else "Settings saved · ready for online connection test"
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
                                messages.add(VexoraAiMessage(VexoraPersonalityEngine.greeting(), true))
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
                            mood = aiMood,
                            isTalking = ttsSpeaking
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
                                aiStatus = if (providerKey.isBlank()) "Settings saved · online AI requires an API key" else "Settings saved · ready for online connection test"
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
                                messages.add(VexoraAiMessage("Chat history cleared. Hello! I am VEXORA AI. ✨", true))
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
    mood: String = "CALM",
    isTalking: Boolean = false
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
                    modifier = Modifier.size(width = 92.dp, height = 100.dp),
                    mood = mood,
                    isTalking = isTalking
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
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    mood = mood
                )
                CharacterDetails(ttsReady = ttsReady, mood = mood, live2dStatus = live2dStatus)
            }
        }
    }
}

@Composable
private fun CharacterArtwork(
    imageId: Int,
    modifier: Modifier = Modifier,
    mood: String = "CALM",
    isTalking: Boolean = false
) {
    val colors = vexoraAiColors()
    val context = LocalContext.current
    val riveBytes = remember(context) {
        runCatching {
            context.assets.open("vexora/character/vexora_character.riv")
                .use { it.readBytes() }
        }.getOrNull()
    }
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
        modifier = modifier.background(colors.background, RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (riveBytes != null) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { viewContext ->
                    RiveAnimationView(viewContext).apply {
                        setRiveBytes(
                            bytes = riveBytes,
                            artboardName = "VexoraCompanion",
                            stateMachineName = "VexoraPersonality",
                            autoplay = true,
                            fit = Fit.CONTAIN
                        )
                    }
                },
                update = { view ->
                    VexoraRiveAnimationController.apply(
                        view = view,
                        mood = mood,
                        isTalking = isTalking
                    )
                }
            )
        } else if (imageId != 0) {
            Image(
                painter = painterResource(id = imageId),
                contentDescription = "VEXORA AI character reference",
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
                    "Rive character file pending",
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
    val context = LocalContext.current
    val riveReady = remember(context) {
        runCatching {
            context.assets.open("vexora/character/vexora_character.riv").use { }
            true
        }.getOrDefault(false)
    }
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
            if (riveReady) "Rive character file loaded" else "Rive .riv character file not installed",
            color = if (riveReady) colors.purple else colors.muted,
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
                        label = { Text("API key (stored securely on this device)") }
                    )
                    Text(
                        "Your API key is encrypted with Android Keystore and stored on this device. Never share it with anyone.",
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
                    placeholder = { Text("Type a message…") },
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
