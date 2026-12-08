package com.movtery.zalithlauncher.ui.screens.content

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val VexoraBlack = Color(0xFF080610)
private val VexoraPanel = Color(0xFF171322)
private val VexoraPanelRaised = Color(0xFF211832)
private val VexoraPurple = Color(0xFFAB62FF)
private val VexoraText = Color(0xFFF7F1FF)
private val VexoraMuted = Color(0xFFB6A9C9)

@Composable
fun VexoraDashboard(
    onPlay: () -> Unit = {},
    onMusic: () -> Unit = {},
    onVersions: () -> Unit = {},
    onMods: () -> Unit = {},
    onSettings: () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VexoraBlack)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "VEXORA",
                    color = VexoraText,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 3.sp
                )
                Text(
                    text = "YOUR WORLD. YOUR ADVENTURE.",
                    color = VexoraMuted,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "PROTOTYPE",
                    color = VexoraPurple,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.3.sp
                )
                Text(
                    text = "0.1.0",
                    color = VexoraMuted,
                    fontSize = 11.sp
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF382052),
                            Color(0xFF21152F),
                            VexoraPanel
                        )
                    )
                )
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "✦  YOUR NEXT ADVENTURE",
                color = Color(0xFFD5B1FF),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp
            )
            Text(
                text = "READY TO PLAY?",
                color = VexoraText,
                fontSize = 23.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.4.sp
            )
            Text(
                text = "Jump back into Minecraft and continue building your world.",
                color = VexoraMuted,
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
            Button(
                onClick = onPlay,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = VexoraPurple,
                    contentColor = Color.White
                )
            ) {
                Text(
                    text = "▶   PLAY MINECRAFT",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp,
                    letterSpacing = 1.sp
                )
            }
        }

        SectionLabel(text = "QUICK ACCESS")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            QuickCard(
                title = "VERSIONS",
                subtitle = "Game profiles",
                symbol = "▦",
                modifier = Modifier.weight(1f),
                onClick = onVersions
            )
            QuickCard(
                title = "MODS",
                subtitle = "Customize game",
                symbol = "◇",
                modifier = Modifier.weight(1f),
                onClick = onMods
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            QuickCard(
                title = "MUSIC",
                subtitle = "Your playlists",
                symbol = "♫",
                modifier = Modifier.weight(1f),
                onClick = onMusic
            )
            QuickCard(
                title = "SETTINGS",
                subtitle = "Launcher setup",
                symbol = "⚙",
                modifier = Modifier.weight(1f),
                onClick = onSettings
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = VexoraPanel)
        ) {
            Column(
                modifier = Modifier.padding(15.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "VEXORA DYNAMIC STUDIO",
                    color = VexoraPurple,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "MAKE THE LAUNCHER YOURS",
                    color = VexoraText,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                Text(
                    text = "Personal photo and video backgrounds are part of the VEXORA customization direction.",
                    color = VexoraMuted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = VexoraPanel)
        ) {
            Column(
                modifier = Modifier.padding(15.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = "LATEST UPDATE",
                    color = VexoraPurple,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "VEXORA Prototype 0.1.0",
                    color = VexoraText,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
                Text(
                    text = "Built for performance. Designed for Minecraft.",
                    color = VexoraMuted,
                    fontSize = 11.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "VEXORA  •  POWERED BY ZALITH LAUNCHER",
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            color = VexoraMuted,
            fontSize = 8.sp,
            letterSpacing = 0.8.sp
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = VexoraText,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.4.sp
    )
}

@Composable
private fun QuickCard(
    title: String,
    subtitle: String,
    symbol: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier,
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = VexoraPanelRaised)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 13.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = symbol,
                color = VexoraPurple,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = title,
                color = VexoraText,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            )
            Text(
                text = subtitle,
                color = VexoraMuted,
                fontSize = 9.sp
            )
        }
    }
}
