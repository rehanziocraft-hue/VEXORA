package com.movtery.zalithlauncher.ui.screens.content

import android.speech.tts.TextToSpeech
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.movtery.zalithlauncher.R
import java.util.Locale

private data class VexoraAiMessage(
    val text: String,
    val fromAssistant: Boolean
)

private enum class VexoraAiMood(val label: String, val face: String) {
    HAPPY("Ceria", "😊"),
    PLAYFUL("Nakal", "😜"),
    SHY("Pemalu", "☺"),
    CARING("Prihatin", "💜"),
    CURIOUS("Ingin tahu", "🤔"),
    SURPRISED("Terkejut", "😮"),
    SLEEPY("Mengantuk", "😴"),
    SERIOUS("Serius", "✨"),
    CALM("Tenang", "🌸"),
    PROUD("Bangga", "⭐"),
    POUTY("Merajuk kecil", "😗")
}

private enum class VexoraAiLanguage { MALAY, INDONESIAN, ENGLISH }

/**
 * VEXORA AI personality prototype.
 * Personality and language responses are local demo logic; hybrid AI is not connected yet.
 */
@Composable
fun VexoraAiPrototypeScreen(
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val messages = remember {
        mutableStateListOf(
            VexoraAiMessage("Hai! Aku VEXORA AI. Jom berbual! Aku boleh guna Bahasa Melayu, Indonesia atau English. ✨", true)
        )
    }
    var draft by remember { mutableStateOf("") }
    var speakReplies by remember { mutableStateOf(true) }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }
    var mood by remember { mutableStateOf(VexoraAiMood.HAPPY) }
    var selectedLanguage by remember { mutableStateOf(VexoraAiLanguage.MALAY) }

    DisposableEffect(context) {
        val engine = TextToSpeech(context) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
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
        initialValue = 0.985f,
        targetValue = if (mood == VexoraAiMood.SURPRISED) 1.07f else 1.025f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (mood == VexoraAiMood.SLEEPY) 2100 else 1500),
            repeatMode = RepeatMode.Reverse
        ),
        label = "avatar-pulse"
    )
    val avatarBob by pulseTransition.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(animation = tween(2200), repeatMode = RepeatMode.Reverse),
        label = "avatar-idle-bob"
    )
    val avatarTilt by pulseTransition.animateFloat(
        initialValue = -1.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(animation = tween(2600), repeatMode = RepeatMode.Reverse),
        label = "avatar-live-tilt"
    )

    fun detectLanguage(input: String): VexoraAiLanguage {
        val value = input.lowercase(Locale.ROOT)
        val english = listOf("hello", "hi", "hey", "please", "thanks", "thank you", "how are", "what", "why", "help", "good morning", "good night")
        val indonesian = listOf("aku", "kamu", "enggak", "nggak", "gimana", "makasih", "terima kasih", "halo", "apa kabar", "banget", "tolong")
        return when {
            english.any { value.contains(it) } -> VexoraAiLanguage.ENGLISH
            indonesian.any { value.contains(it) } -> VexoraAiLanguage.INDONESIAN
            else -> VexoraAiLanguage.MALAY
        }
    }

    fun chooseMood(input: String): VexoraAiMood {
        val value = input.lowercase(Locale.ROOT)
        return when {
            listOf("sedih", "sad", "down", "stress", "stres", "penat", "tired", "letih").any { value.contains(it) } -> VexoraAiMood.CARING
            listOf("haha", "lol", "joke", "lawak", "kelakar", "funny").any { value.contains(it) } -> VexoraAiMood.PLAYFUL
            listOf("wow", "seriously", "serius?", "really", "betul ke").any { value.contains(it) } -> VexoraAiMood.SURPRISED
            listOf("puji", "cantik", "comel", "cute", "pretty", "good job", "terima kasih", "thanks").any { value.contains(it) } -> VexoraAiMood.SHY
            listOf("minecraft", "fps", "error", "crash", "bug", "problem", "masalah").any { value.contains(it) } -> VexoraAiMood.SERIOUS
            listOf("tidur", "sleep", "mengantuk", "sleepy").any { value.contains(it) } -> VexoraAiMood.SLEEPY
            listOf("bye", "jumpa lagi", "good night").any { value.contains(it) } -> VexoraAiMood.CALM
            listOf("kenapa", "why", "how", "macam mana", "bagaimana").any { value.contains(it) } -> VexoraAiMood.CURIOUS
            else -> VexoraAiMood.HAPPY
        }
    }

    fun demoReply(input: String, language: VexoraAiLanguage, currentMood: VexoraAiMood): String {
        val value = input.lowercase(Locale.ROOT)
        val caring = currentMood == VexoraAiMood.CARING
        val playful = currentMood == VexoraAiMood.PLAYFUL
        val serious = currentMood == VexoraAiMood.SERIOUS
        return when (language) {
            VexoraAiLanguage.ENGLISH -> when {
                caring -> "Hey, it's okay to take things one step at a time. I'm here to help you think it through. 💜"
                playful -> "Ehehe! You're in a playful mood today, aren't you? 😜"
                serious -> "Let's look at that carefully. I can help with Minecraft settings and VEXORA troubleshooting. For live diagnostics, the proper game-stats connection is still needed."
                value.contains("hello") || value.contains("hi") || value.contains("hey") -> "Hiii! Welcome back! What shall we do today? ✨"
                value.contains("name") -> "I'm VEXORA AI, your launcher companion!"
                value.contains("bye") -> "See you later! Take care and have a great day! 🌸"
                else -> "I got your message! I'm still using local demo replies; the hybrid AI service has not been connected yet."
            }
            VexoraAiLanguage.INDONESIAN -> when {
                caring -> "Gak apa-apa, kita hadapi pelan-pelan ya. Aku siap bantu kamu. 💜"
                playful -> "Hehe! Lagi banyak bercanda hari ini, ya? 😜"
                serious -> "Yuk kita periksa baik-baik. Aku bisa bantu bahas pengaturan Minecraft dan masalah VEXORA. Diagnostik langsung masih perlu dihubungkan."
                value.contains("halo") || value.contains("hai") -> "Halooo! Senang kamu datang lagi. Ada yang mau kita lakukan? ✨"
                value.contains("nama") -> "Aku VEXORA AI, teman digital di launcher VEXORA!"
                value.contains("makasih") || value.contains("terima kasih") -> "Sama-sama! Senang bisa bantu kamu. 💜"
                else -> "Pesan kamu sudah kuterima! Saat ini aku masih memakai balasan demo lokal; AI hybrid belum tersambung."
            }
            VexoraAiLanguage.MALAY -> when {
                caring -> "Tak apa, kita selesaikan satu demi satu ya. Aku sedia membantu. 💜"
                playful -> "Hehe! Banyak betul idea nakal hari ini! 😜"
                serious -> "Jom kita periksa dengan teliti. Aku boleh bantu tentang tetapan Minecraft dan masalah VEXORA. Diagnostik langsung masih perlu disambungkan."
                value.contains("hai") || value.contains("helo") -> "Haiii! Seronoknya kamu datang lagi. Nak buat apa hari ini? ✨"
                value.contains("nama") -> "Aku VEXORA AI, teman digital dalam launcher VEXORA!"
                value.contains("terima kasih") -> "Sama-sama! Gembira dapat membantu. 💜"
                else -> "Mesej kamu dah aku terima! Buat masa ini aku masih menggunakan balasan demo lokal; AI hybrid belum disambungkan."
            }
        }
    }

    fun sendMessage() {
        val text = draft.trim()
        if (text.isEmpty()) return
        messages.add(VexoraAiMessage(text, false))
        draft = ""
        selectedLanguage = detectLanguage(text)
        mood = chooseMood(text)
        val answer = demoReply(text, selectedLanguage, mood)
        messages.add(VexoraAiMessage(answer, true))
        if (speakReplies && ttsReady) {
            val locale = when (selectedLanguage) {
                VexoraAiLanguage.MALAY -> Locale("ms", "MY")
                VexoraAiLanguage.INDONESIAN -> Locale("id", "ID")
                VexoraAiLanguage.ENGLISH -> Locale.US
            }
            val availability = tts?.isLanguageAvailable(locale) ?: TextToSpeech.LANG_NOT_SUPPORTED
            if (availability >= TextToSpeech.LANG_AVAILABLE) {
                tts?.language = locale
            }
            // Expressive, slightly higher and softer system TTS voice.
            // Actual voice character depends on voices installed on the device.
            tts?.setPitch(1.13f)
            tts?.setSpeechRate(0.92f)
            tts?.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "vexora-ai-reply")
        }
    }

    val personalityTraits = "Ceria • Manja (persahabatan) • Nakal • Pemalu • Penyayang • Bijak • Berani • Pendiam • Kelakar • Cemburu komedi • Merajuk kecil • Bersemangat • Sopan • Kreatif • Serius bila perlu"

    Scaffold(containerColor = Color(0xFF090711)) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF171027), Color(0xFF090711), Color(0xFF08070D))))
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
                Text("0.2", color = Color(0xFF9B83C7), fontSize = 12.sp)
            }

            Spacer(Modifier.height(12.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF171126))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(152.dp)
                                .graphicsLayer {
                                    scaleX = avatarScale
                                    scaleY = avatarScale
                                    translationY = avatarBob
                                    rotationZ = avatarTilt
                                }
                                .background(Brush.radialGradient(listOf(Color(0xFF9D65FF), Color(0xFF48247B), Color(0xFF21152F))), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(R.drawable.vexora_ai_mascot),
                                contentDescription = "VEXORA AI anime mascot",
                                modifier = Modifier.fillMaxSize().padding(2.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("VEXORA", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            Text("AI COMPANION", color = Color(0xFFC39AFF), fontSize = 11.sp, letterSpacing = 2.sp)
                            Spacer(Modifier.height(4.dp))
                            Text("Mood: ${mood.label}", color = Color(0xFFE0CFFF), fontSize = 12.sp)
                            Text(if (ttsReady) "Voice engine ready" else "Preparing voice engine…", color = Color(0xFF9DDBB2), fontSize = 11.sp)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("PERSONALITY SYSTEM", color = Color(0xFFC39AFF), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Text(personalityTraits, color = Color(0xFFB8ADC9), fontSize = 10.sp, lineHeight = 15.sp)
                    Text("Language: ${when (selectedLanguage) { VexoraAiLanguage.MALAY -> "Bahasa Melayu"; VexoraAiLanguage.INDONESIAN -> "Indonesia"; VexoraAiLanguage.ENGLISH -> "English" }}",
                        color = Color(0xFFB8ADC9), fontSize = 10.sp)
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("CONVERSATION", color = Color(0xFFE7DDF7), fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 1.5.sp)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { speakReplies = !speakReplies }) {
                    Text(if (speakReplies) "🔊 Voice ON" else "🔇 Voice OFF", color = Color(0xFFC7A8FF))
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
                                topStart = 18.dp, topEnd = 18.dp,
                                bottomEnd = if (message.fromAssistant) 18.dp else 5.dp,
                                bottomStart = if (message.fromAssistant) 5.dp else 18.dp
                            ),
                            color = if (message.fromAssistant) Color(0xFF211832) else Color(0xFF56358A)
                        ) {
                            Text(message.text, modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp), color = Color(0xFFF4EEFF), fontSize = 14.sp)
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
                    placeholder = { Text("Tulis mesej / Type a message…", color = Color(0xFF8F849F)) },
                    shape = RoundedCornerShape(18.dp),
                    maxLines = 3
                )
                Button(
                    onClick = { sendMessage() },
                    enabled = draft.isNotBlank(),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8050C9))
                ) { Text("SEND") }
            }

            Text(
                "PERSONALITY + 3-LANGUAGE DEMO · Hybrid AI not connected yet",
                modifier = Modifier.padding(top = 8.dp),
                color = Color(0xFF81768F),
                fontSize = 9.sp
            )
        }
    }
}
