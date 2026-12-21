package com.movtery.zalithlauncher.ui.screens.content

import android.app.ActivityManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun VexoraDashboard(
    onPlay: () -> Unit = {},
    onMusic: () -> Unit = {},
    onVersions: () -> Unit = {},
    onMods: () -> Unit = {},
    onSettings: () -> Unit = {},
    onResourcePacks: () -> Unit = {}
) {
    val appContext = LocalContext.current.applicationContext
    val colors = MaterialTheme.colorScheme
    var usedRamMb by remember { mutableStateOf<Long?>(null) }
    var totalRamMb by remember { mutableStateOf<Long?>(null) }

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
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "VEXORA GAME STATS",
                    color = colors.primary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 2.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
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
                Text(
                    "Live Minecraft FPS is available through the in-game FPS overlay.",
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
