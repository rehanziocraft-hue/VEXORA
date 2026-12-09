package com.movtery.zalithlauncher.ui.screens.content

import android.speech.tts.TextToSpeech
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale

/**
 * First isolated UI prototype for VEXORA's Label AI companion.
 *
 * This screen intentionally uses Android TextToSpeech and a small local
 * fallback responder. A real online AI provider is not connected yet.
 */
@Composable
fun LabelAiPrototype(
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var input by remember { mutableStateOf("") }
    var reply by remember {
        mutableStateOf("Hai! Aku Label, teman AI VEXORA. Tulis pesan untuk mulai ngobrol!")
    }
    var speechReady by remember { mutableStateOf(false) }
    var speaking by remember { mutableStateOf(false) }
    var engine by remember { mutableStateOf<TextToSpeech?>(null) }

    DisposableEffect(context) {
        val tts = TextToSpeech(context) { status ->
            speechReady = status == TextToSpeech.SUCCESS
            if (status == TextToSpeech.SUCCESS) {
                ttsLanguageSetup(engine = engine)
            }
        }
        engine = tts
        onDispose {
            tts.stop()
            tts.shutdown()
            engine = null
            speaking = false
        }
    }

    fun speakReply() {
        val tts = engine ?: return
        if (!speechReady) return
        speaking = true
        tts.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) { speaking = true }
            override fun onDone(utteranceId: String?) { speaking = false }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { speaking = false }
        })
        tts.speak(reply, TextToSpeech.QUEUE_FLUSH, null, "label-reply")
    }

    fun sendMessage() {
        val message = input.trim()
        if (message.isEmpty()) return
        reply = when {
            message.contains("halo", ignoreCase = true) ||
                message.contains("hai", ignoreCase = true) ->
                "Hai juga! Senang bisa ngobrol denganmu. Ada yang bisa Label bantu?"
            message.contains("vexora", ignoreCase = true) ->
                "VEXORA adalah launcher Minecraft dengan fokus pada performa, tampilan, dan fitur yang berguna."
            message.contains("minecraft", ignoreCase = true) ->
                "Aku bisa bantu memberi panduan Minecraft, mod, pengaturan, dan mencari penyebab masalah."
            else ->
                "Aku menerima pesanmu: \"$message\". Ini masih prototype awal Label. Sambungan AI online akan ditambahkan pada tahap berikutnya."
        }
        input = ""
        speakReply()
    }

    val purple = Color(0xFF9B4DFF)
    val deepPurple = Color(0xFF160B2C)

    Surface(
        modifier = modifier.fillMaxSize(),
        color = Color(0xFF080611)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color(0xFF170A2E), Color(0xFF080611), Color(0xFF120820))
                    )
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "✦ LABEL AI",
                        color = Color.White,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (speechReady) "VOICE READY • LOCAL PROTOTYPE" else "INITIALIZING VOICE…",
                        color = if (speechReady) Color(0xFF65E6A5) else Color(0xFFFFC66D),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                if (onClose != null) {
                    OutlinedButton(onClick = onClose) { Text("Close") }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth().weight(1f),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = deepPurple.copy(alpha = 0.92f))
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("LABEL", color = purple, fontWeight = FontWeight.Bold)
                    Text(
                        text = "◈",
                        color = purple,
                        style = MaterialTheme.typography.displayLarge
                    )
                    Text(
                        text = "Hai! Aku Label. Tulis pesanmu, nanti aku jawab dan membacakannya dengan suara.",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("LABEL • REPLY", color = purple, fontWeight = FontWeight.Bold)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF24123D)),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(
                            text = reply,
                            modifier = Modifier.padding(14.dp),
                            color = Color.White,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { speakReply() },
                            enabled = speechReady,
                            colors = ButtonDefaults.buttonColors(containerColor = purple)
                        ) { Text("▶ Voice") }
                        OutlinedButton(onClick = { engine?.stop(); speaking = false }) {
                            Text("■ Stop")
                        }
                    }
                    Text(
                        text = if (speaking) "Label sedang berbicara…" else "Idle",
                        color = Color(0xFFBFA5E8),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }

            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Ketik pesan untuk Label…") },
                singleLine = true
            )
            Button(
                onClick = { sendMessage() },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = purple),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Kirim ke Label")
            }
            Text(
                text = "Prototype: jawapan lokal + Text-to-Speech. AI online belum disambungkan.",
                color = Color(0xFF9B8BAF),
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

private fun ttsLanguageSetup(engine: TextToSpeech?) {
    engine?.language = Locale("id", "ID")
}
