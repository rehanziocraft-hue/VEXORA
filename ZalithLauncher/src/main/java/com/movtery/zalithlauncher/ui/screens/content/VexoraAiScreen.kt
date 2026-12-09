/*
 * VEXORA AI — Label prototype UI
 * Copyright (C) 2026 VEXORA contributors
 *
 * This file is part of VEXORA, based on Zalith Launcher 2.
 * Licensed under the GNU General Public License v3.0 or later.
 */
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private val LabelBackground = Color(0xFF090711)
private val LabelPanel = Color(0xFF191426)
private val LabelPurple = Color(0xFFAA68FF)
private val LabelText = Color(0xFFF6F0FF)
private val LabelMuted = Color(0xFFAAA0BA)

private data class LabelChatMessage(
    val id: Long,
    val text: String,
    val fromUser: Boolean
)

/**
 * Label's chat surface. The AI engine is injected through [onSend], keeping
 * provider credentials and network calls outside the UI layer.
 *
 * Text-to-speech is local Android TTS. A real AI response requires an
 * implementation of [onSend] connected to the VEXORA hybrid AI service.
 */
@Composable
fun VexoraAiScreen(
    onBack: () -> Unit = {},
    onSend: (String) -> Unit = {}
) {
    val context = LocalContext.current
    var input by remember { mutableStateOf("") }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }
    val messages = remember {
        mutableStateListOf(
            LabelChatMessage(
                id = 0L,
                text = "Hai! Aku Label, assistant VEXORA. Chat dan suara sudah disiapkan. Sambungan AI sedang menunggu konfigurasi engine.",
                fromUser = false
            )
        )
    }

    DisposableEffect(context) {
        val engine = TextToSpeech(context) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("id", "ID")
            }
        }
        tts = engine
        onDispose {
            engine.stop()
            engine.shutdown()
            tts = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LabelBackground)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onBack,
                colors = ButtonDefaults.buttonColors(containerColor = LabelPanel)
            ) { Text("‹  BACK", color = LabelText) }

            Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                Text("VEXORA AI", color = LabelText, fontSize = 20.sp, fontWeight = FontWeight.Black)
                Text("LABEL • HYBRID ASSISTANT", color = LabelPurple, fontSize = 10.sp, letterSpacing = 1.4.sp)
            }
            Text("●", color = LabelPurple, fontSize = 14.sp)
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = LabelPanel)
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF302044)
                ) {
                    Text("L", modifier = Modifier.padding(horizontal = 22.dp, vertical = 15.dp),
                        color = LabelPurple, fontSize = 34.sp, fontWeight = FontWeight.Black)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Label", color = LabelText, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text("Your VEXORA companion", color = LabelMuted, fontSize = 12.sp)
                    Text("AI ENGINE: NOT CONNECTED", color = LabelPurple, fontSize = 9.sp, letterSpacing = 1.sp)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages, key = { it.id }) { message ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (message.fromUser) Arrangement.End else Arrangement.Start
                ) {
                    Card(
                        modifier = Modifier.fillMaxWidth(0.88f),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (message.fromUser) Color(0xFF392451) else LabelPanel
                        )
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                if (message.fromUser) "YOU" else "LABEL",
                                color = LabelPurple,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(message.text, color = LabelText, fontSize = 13.sp)
                            if (!message.fromUser) {
                                Text(
                                    "🔊  PLAY VOICE",
                                    modifier = Modifier.padding(top = 8.dp),
                                    color = LabelPurple,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Tap to hear the latest Label message",
                                    color = LabelMuted,
                                    fontSize = 9.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        Text(
            "Text chat UI ready • AI provider connection pending",
            color = LabelMuted,
            fontSize = 10.sp
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BasicTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier
                    .weight(1f)
                    .background(LabelPanel, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 15.dp),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = LabelText),
                decorationBox = { inner ->
                    if (input.isBlank()) Text("Message Label...", color = LabelMuted, fontSize = 13.sp)
                    inner()
                }
            )
            Button(
                enabled = input.isNotBlank(),
                onClick = {
                    val text = input.trim()
                    if (text.isNotEmpty()) {
                        messages.add(LabelChatMessage(System.currentTimeMillis(), text, true))
                        input = ""
                        onSend(text)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = LabelPurple),
                shape = RoundedCornerShape(14.dp)
            ) { Text("SEND", color = Color.White, fontWeight = FontWeight.Bold) }
        }

        Button(
            onClick = {
                messages.lastOrNull { !it.fromUser }?.let { latest ->
                    if (ttsReady) tts?.speak(latest.text, TextToSpeech.QUEUE_FLUSH, null, "label-latest")
                }
            },
            enabled = ttsReady && messages.any { !it.fromUser },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = LabelPanel)
        ) {
            Text("🔊  LABEL VOICE", color = LabelText)
        }
    }
}
