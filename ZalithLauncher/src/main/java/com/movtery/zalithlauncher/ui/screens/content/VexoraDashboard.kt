package com.movtery.zalithlauncher.ui.screens.content

import android.os.Environment
import android.os.StatFs
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val VexoraBlack = Color(0xFF090711)
private val VexoraPanel = Color(0xFF171322)
private val VexoraPurple = Color(0xFF9B4DFF)
private val VexoraText = Color(0xFFF4EEFF)
private val VexoraMuted = Color(0xFFAAA0BA)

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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VexoraBlack)
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "VEXORA",
                    color = VexoraText,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 3.sp
                )
                Text(
                    text = "YOUR WORLD. YOUR ADVENTURE.",
                    color = VexoraMuted,
                    fontSize = 10.sp,
                    letterSpacing = 1.5.sp
                )
            }

            Text(
                text = "◆",
                color = VexoraPurple,
                fontSize = 34.sp
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(
                containerColor = VexoraPanel
            )
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "READY TO PLAY?",
                    color = VexoraPurple,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp
                )

                Text(
                    text = "ENTER YOUR WORLD",
                    color = VexoraText,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.ExtraBold
                )

                Text(
                    text = "Your Minecraft adventure starts here.",
                    color = VexoraMuted,
                    fontSize = 13.sp
                )

                Button(
                    onClick = onPlay,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = VexoraPurple,
                        contentColor = Color.White
                    )
                ) {
                    Text(
                        text = "▶  PLAY MINECRAFT",
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                }
            }
        }

        Text(
            text = "QUICK ACCESS",
            color = VexoraText,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.5.sp
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            QuickCard(
                title = "VERSIONS",
                subtitle = "Game profiles",
                modifier = Modifier.weight(1f),
                onClick = onVersions
            )

            QuickCard(
                title = "MODS",
                subtitle = "Customize game",
                modifier = Modifier.weight(1f),
                onClick = onMods
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            QuickCard(
                title = "RESOURCE PACKS",
                subtitle = "Textures & visuals",
                modifier = Modifier.weight(1f),
                onClick = onResourcePacks
            )

            QuickCard(
                title = "MUSIC",
                subtitle = "Your playlists",
                modifier = Modifier.weight(1f),
                onClick = onMusic
            )

            QuickCard(
                title = "SETTINGS",
                subtitle = "Launcher setup",
                modifier = Modifier.weight(1f),
                onClick = onSettings
            )
        }

        VexoraUtilityPanel()

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = VexoraPanel)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("VEXORA AI COMPANION", color = VexoraPurple, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text("Your launcher assistant", color = VexoraText, fontWeight = FontWeight.SemiBold)
                Text("Chat and voice companion prototype", color = VexoraMuted, fontSize = 12.sp)
                Button(onClick = onAi, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = VexoraPurple)) {
                    Text("OPEN VEXORA AI", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }

        VexoraDynamicStudio()

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(
                containerColor = VexoraPanel
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Text(
                    text = "NEWS & UPDATES",
                    color = VexoraPurple,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "VEXORA Prototype 0.1.0",
                    color = VexoraText,
                    fontWeight = FontWeight.SemiBold
                )

                Text(
                    text = "Your launcher. Your style. Your world.",
                    color = VexoraMuted,
                    fontSize = 12.sp
                )
            }
        }

        Text(
            text = "VEXORA  •  POWERED BY ZALITH LAUNCHER",
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            color = VexoraMuted,
            fontSize = 9.sp,
            letterSpacing = 1.sp
        )
    }
}

@Composable
private fun QuickCard(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier,
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = VexoraPanel
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = title,
                color = VexoraText,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )

            Text(
                text = subtitle,
                color = VexoraMuted,
                fontSize = 10.sp
            )
        }
    }
}


@Composable
private fun VexoraUtilityPanel() {
    var memoryInfo by remember { mutableStateOf(0L to 0L) }
    var storageInfo by remember { mutableStateOf(0L to 0L) }

    LaunchedEffect(Unit) {
        while (true) {
            val runtime = Runtime.getRuntime()
            val usedMemory = runtime.totalMemory() - runtime.freeMemory()
            memoryInfo = usedMemory to runtime.maxMemory()

            val stats = StatFs(Environment.getDataDirectory().path)
            storageInfo = (stats.blockCountLong * stats.blockSizeLong) to
                (stats.availableBlocksLong * stats.blockSizeLong)

            delay(2500)
        }
    }

    val animation = rememberInfiniteTransition(label = "vexora-core")
    val rotation by animation.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = LinearEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
        ),
        label = "core-rotation"
    )
    val glow by animation.animateFloat(
        initialValue = 0.62f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
        ),
        label = "core-glow"
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = VexoraPanel)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .graphicsLayer {
                            rotationZ = rotation
                            alpha = glow
                        }
                        .background(VexoraBlack, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "◆",
                        color = VexoraPurple,
                        fontSize = 29.sp,
                        fontWeight = FontWeight.Black
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "VEXORA CORE",
                        color = VexoraPurple,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp
                    )
                    Text(
                        text = "UTILITY • LIGHT ANIMATION",
                        color = VexoraMuted,
                        fontSize = 9.sp
                    )
                }
                Text(
                    text = "0.0.1",
                    color = VexoraMuted,
                    fontSize = 9.sp
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                UtilityValue(
                    title = "RAM USED",
                    value = if (memoryInfo.second > 0L) {
                        "${formatUtilityBytes(memoryInfo.first)} / ${formatUtilityBytes(memoryInfo.second)}"
                    } else "Reading…",
                    modifier = Modifier.weight(1f)
                )
                UtilityValue(
                    title = "STORAGE FREE",
                    value = if (storageInfo.first > 0L) {
                        "${formatUtilityBytes(storageInfo.second)} free"
                    } else "Reading…",
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = "FPS monitoring is available while Minecraft is running.",
                color = VexoraMuted,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun UtilityValue(
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(VexoraBlack, RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = title,
            color = VexoraMuted,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = value,
            color = VexoraText,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

private fun formatUtilityBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(java.util.Locale.ROOT, "%.0f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(java.util.Locale.ROOT, "%.0f MB", mb)
    val gb = mb / 1024.0
    if (gb < 1024.0) return String.format(java.util.Locale.ROOT, "%.1f GB", gb)
    return String.format(java.util.Locale.ROOT, "%.1f TB", gb / 1024.0)
}
