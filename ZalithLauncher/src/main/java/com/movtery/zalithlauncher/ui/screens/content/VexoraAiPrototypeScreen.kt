package com.movtery.zalithlauncher.ui.screens.content

import android.speech.tts.TextToSpeech
import com.movtery.zalithlauncher.R
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private data class VexoraAiMessage(
    val text: String,
    val fromAssistant: Boolean
)

/**
 * VEXORA AI split-view prototype.
 * The character stays visible beside the conversation; replies are local demos,
 * and the current character assets are static images rather than a Spine rig.
 */
@Composable
fun VexoraAiPrototypeScreen(
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val messages = remember {
        mutableStateListOf(
            VexoraAiMessage("Hai! Aku VEXORA AI. Kita boleh mula berbual di sini. ✨", true)
        )
    }
    var draft by remember { mutableStateOf("") }
    var speakReplies by remember { mutableStateOf(true) }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }
    var avatarImageRes by remember { mutableStateOf(R.drawable.vexora_label_idle) }

    DisposableEffect(context) {
        val engine = TextToSpeech(context) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (status == TextToSpeech.SUCCESS) {
                engineLanguage(tts, Locale("ms", "MY"))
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

    fun demoReply(input: String): String {
        val normalized = input.lowercase(Locale.ROOT)
        val english = normalized.contains("hello") || normalized.contains("how are") ||
            normalized.contains("what") || normalized.contains("thanks")
        val indonesian = normalized.contains("gimana") || normalized.contains("tolong") ||
            normalized.contains("kamu")
        return when {
            normalized.contains("minecraft") || normalized.contains("fps") -> {
                avatarImageRes = R.drawable.vexora_label_action_3
                if (english) "I can help with Minecraft settings, mods, and VEXORA performance."
                else if (indonesian) "Aku bisa bantu bahas pengaturan Minecraft, mod, dan performa VEXORA."
                else "Aku boleh bantu bincang tetapan Minecraft, mod, dan prestasi VEXORA."
            }
            normalized.contains("hai") || normalized.contains("hello") || normalized.contains("helo") -> {
                avatarImageRes = R.drawable.vexora_label_action_1
                if (english) "Hello! What would you like to work on?"
                else if (indonesian) "Hai! Mau kita kerjakan apa?"
                else "Hai! Apa yang mahu kita buat?"
            }
            normalized.contains("nama") || normalized.contains("who are") -> {
                avatarImageRes = R.drawable.vexora_label_action_4
                if (english) "I'm VEXORA AI, your launcher companion."
                else "Aku VEXORA AI — teman digital dalam launcher VEXORA."
            }
            normalized.contains("terima kasih") || normalized.contains("thanks") -> {
                avatarImageRes = R.drawable.vexora_label_action_2
                if (english) "You're welcome! I'm ready to help."
                else "Sama-sama! Aku sedia membantu."
            }
            else -> {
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

    Scaffold(containerColor = Color(0xFF090711)) { padding ->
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
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onBack != null) {
                    TextButton(onClick = onBack) {
                        Text("‹ BACK", color = Color(0xFFC7A8FF), fontSize = 11.sp)
                    }
                }
                Spacer(Modifier.weight(1f))
                Text(
                    "VEXORA AI",
                    color = Color(0xFFEDE5FF),
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp,
                    fontSize = 15.sp
                )
                Spacer(Modifier.weight(1f))
                Text("BUILD 97", color = Color(0xFF9B83C7), fontSize = 9.sp)
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Card(
                    modifier = Modifier
                        .weight(0.38f)
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF171126))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFF28183D), Color(0xFF100D18))
                                )
                            )
                            .padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Image(
                            painter = painterResource(id = avatarImageRes),
                            contentDescription = "Label character expression",
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentScale = ContentScale.Fit
                        )
                        Text(
                            "LABEL",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp
                        )
                        Text(
                            "VEXORA AI",
                            color = Color(0xFFC39AFF),
                            fontSize = 9.sp,
                            letterSpacing = 1.sp
                        )
                        Text(
                            if (ttsReady) "VOICE READY" else "VOICE PREPARING",
                            color = Color(0xFF9DDBB2),
                            fontSize = 8.sp
                        )
                    }
                }

                Card(
                    modifier = Modifier
                        .weight(0.62f)
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF120E1B))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "CHAT",
                                color = Color(0xFFE7DDF7),
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                letterSpacing = 1.5.sp
                            )
                            Spacer(Modifier.weight(1f))
                            TextButton(
                                onClick = { speakReplies = !speakReplies },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(2.dp)
                            ) {
                                Text(
                                    if (speakReplies) "VOICE ON" else "VOICE OFF",
                                    color = Color(0xFFC7A8FF),
                                    fontSize = 9.sp
                                )
                            }
                        }

                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            items(messages) { message ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = if (message.fromAssistant) {
                                        Arrangement.Start
                                    } else {
                                        Arrangement.End
                                    }
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(13.dp),
                                        color = if (message.fromAssistant) {
                                            Color(0xFF281D38)
                                        } else {
                                            Color(0xFF56358A)
                                        }
                                    ) {
                                        Text(
                                            message.text,
                                            modifier = Modifier.padding(
                                                horizontal = 9.dp,
                                                vertical = 8.dp
                                            ),
                                            color = Color(0xFFF4EEFF),
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            OutlinedTextField(
                                value = draft,
                                onValueChange = { draft = it },
                                modifier = Modifier.weight(1f),
                                placeholder = {
                                    Text("Tulis pesan…", fontSize = 10.sp)
                                },
                                shape = RoundedCornerShape(13.dp),
                                maxLines = 2,
                                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 11.sp)
                            )
                            Button(
                                onClick = { sendMessage() },
                                enabled = draft.isNotBlank(),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                    horizontal = 8.dp,
                                    vertical = 10.dp
                                ),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF8050C9)
                                )
                            ) {
                                Text("➤", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun engineLanguage(engine: TextToSpeech?, locale: Locale) {
    engine?.language = locale
}
