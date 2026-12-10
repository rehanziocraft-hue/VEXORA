package com.movtery.zalithlauncher.ui.screens.content

import android.speech.tts.TextToSpeech
import com.movtery.zalithlauncher.R
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private data class VexoraAiMessage(
    val text: String,
    val fromAssistant: Boolean
)

/**
 * First visual prototype for VEXORA AI.
 *
 * This screen currently demonstrates the character/chat experience and Android
 * text-to-speech. It intentionally does not pretend to be connected to a remote
 * LLM yet; the response provider is a local demo placeholder.
 */
@Composable
fun VexoraAiPrototypeScreen(
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val messages = remember {
        mutableStateListOf(
            VexoraAiMessage(
                "Hai! Aku VEXORA AI. Kita boleh mula berbual di sini. ✨",
                true
            )
        )
    }
    var draft by remember { mutableStateOf("") }
    var speakReplies by remember { mutableStateOf(true) }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }
    var avatarExpression by remember { mutableStateOf("✦") }
    var avatarImageRes by remember { mutableStateOf(R.drawable.vexora_label_idle) }

    DisposableEffect(context) {
        val engine = TextToSpeech(context) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("ms", "MY")
            }
        }
        tts = engine
        onDispose {
            engine.stop()
            engine.shutdown()
            tts = null
            ttsReady = false
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "vexora-ai-pulse")
    val avatarScale by pulseTransition.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(1300),
            repeatMode = RepeatMode.Reverse
        ),
        label = "avatar-pulse"
    )

    fun demoReply(input: String): String {
        val normalized = input.lowercase(Locale.ROOT)
        val english = normalized.contains("hello") || normalized.contains("how are") || normalized.contains("what") || normalized.contains("thanks")
        val indonesian = normalized.contains("gimana") || normalized.contains("tolong") || normalized.contains("kamu")
        return when {
            normalized.contains("minecraft") || normalized.contains("fps") -> {
                avatarExpression = "🎮"
                avatarImageRes = R.drawable.vexora_label_action_3
                if (english) "I can help with Minecraft settings, mods, and VEXORA performance."
                else if (indonesian) "Aku bisa bantu bahas pengaturan Minecraft, mod, dan performa VEXORA."
                else "Aku boleh bantu bincang tetapan Minecraft, mod, dan prestasi VEXORA."
            }
            normalized.contains("hai") || normalized.contains("hello") || normalized.contains("helo") -> {
                avatarExpression = "☺"
                avatarImageRes = R.drawable.vexora_label_action_1
                if (english) "Hello! What would you like to work on?"
                else if (indonesian) "Hai! Mau kita kerjakan apa?"
                else "Hai! Apa yang mahu kita buat?"
            }
            normalized.contains("nama") || normalized.contains("who are") -> {
                avatarExpression = "✦"
                avatarImageRes = R.drawable.vexora_label_action_4
                if (english) "I'm VEXORA AI, your launcher companion."
                else "Aku VEXORA AI — teman digital dalam launcher VEXORA."
            }
            normalized.contains("terima kasih") || normalized.contains("thanks") -> {
                avatarExpression = "♡"
                avatarImageRes = R.drawable.vexora_label_action_2
                if (english) "You're welcome! I'm ready to help."
                else "Sama-sama! Aku sedia membantu."
            }
            else -> {
                avatarExpression = "…"
                avatarImageRes = R.drawable.vexora_label_action_4
                if (english) "I received: “$input”. This prototype still uses local sample replies; online AI is not connected."
                else if (indonesian) "Pesanmu kuterima: “$input”. AI online belum tersambung."
                else "Mesej kamu diterima: “$input”. AI dalam talian belum disambungkan."
            }
        }
    }

    fun sendMessage() {
        val text = draft.trim()
        if (text.isEmpty()) return
        messages.add(VexoraAiMessage(text, false))
        draft = ""
        val answer = demoReply(text)
        messages.add(VexoraAiMessage(answer, true))
        if (speakReplies && ttsReady) {
            tts?.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "vexora-ai-reply")
        }
    }

    Scaffold(
        containerColor = Color(0xFF090711)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF171027), Color(0xFF090711), Color(0xFF08070D))
                    )
                )
                .padding(padding)
                .imePadding()
                .padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onBack != null) {
                    TextButton(onClick = onBack) { Text("‹  BACK", color = Color(0xFFC7A8FF)) }
                }
                Spacer(Modifier.weight(1f))
                Text("VEXORA AI", color = Color(0xFFEDE5FF), fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Spacer(Modifier.weight(1f))
                Text("0.1", color = Color(0xFF9B83C7), fontSize = 12.sp)
            }

            Spacer(Modifier.height(12.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF171126))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 124.dp, height = 168.dp)
                            .scale(avatarScale)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFF43266B), Color(0xFF21152F), Color(0xFF100D18))
                                ),
                                RoundedCornerShape(18.dp)
                            )
                            .padding(2.dp)
                            .background(
                                Color(0xFF100D18),
                                RoundedCornerShape(16.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = avatarImageRes),
                            contentDescription = "Label character expression",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("LABEL", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                        Text("VEXORA AI MASCOT", color = Color(0xFFC39AFF), fontSize = 11.sp, letterSpacing = 2.sp)
                        Spacer(Modifier.height(6.dp))
                        Text("2D character images • expression switching enabled", color = Color(0xFFB8ADC9), fontSize = 10.sp)
                        Text(
                            if (ttsReady) "Voice output ready" else "Preparing voice output…",
                            color = Color(0xFF9DDBB2),
                            fontSize = 11.sp
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("CONVERSATION", color = Color(0xFFE7DDF7), fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 1.5.sp)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { speakReplies = !speakReplies }) {
                    Text(if (speakReplies) "🔊 Voice ON" else "🔇 Voice OFF", color = Color(0xFFC7A8FF))
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(messages) { message ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (message.fromAssistant) Arrangement.Start else Arrangement.End
                    ) {
                        Surface(
                            shape = RoundedCornerShape(
                                topStart = 18.dp,
                                topEnd = 18.dp,
                                bottomEnd = if (message.fromAssistant) 18.dp else 5.dp,
                                bottomStart = if (message.fromAssistant) 5.dp else 18.dp
                            ),
                            color = if (message.fromAssistant) Color(0xFF211832) else Color(0xFF56358A)
                        ) {
                            Text(
                                message.text,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                color = Color(0xFFF4EEFF),
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Tulis mesej…", color = Color(0xFF8F849F)) },
                    shape = RoundedCornerShape(18.dp),
                    maxLines = 3
                )
                Button(
                    onClick = { sendMessage() },
                    enabled = draft.isNotBlank(),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8050C9))
                ) {
                    Text("SEND")
                }
            }

            Text(
                "LABEL 2D IMAGE MODE · Static expression images · Spine runtime pending · Local demo replies",
                modifier = Modifier.padding(top = 8.dp),
                color = Color(0xFF81768F),
                fontSize = 9.sp
            )
        }
    }
}
