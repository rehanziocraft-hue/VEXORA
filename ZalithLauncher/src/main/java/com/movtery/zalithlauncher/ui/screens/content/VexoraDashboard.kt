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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.Color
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
    onResourcePacks: () -> Unit = {},
    onAi: () -> Unit = {}
) {
    val context = LocalContext.current.applicationContext
    val colors = MaterialTheme.colorScheme
    var usedRamMb by remember { mutableStateOf<Long?>(null) }
    var totalRamMb by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(context) {
        val activityManager =
            context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        while (true) {
            val memoryInfo = ActivityManager.MemoryInfo()
            activityManager?.getMemoryInfo(memoryInfo)
            if (activityManager != null) {
                val total = memoryInfo.totalMem / (1024L * 1024L)
                val available = memoryInfo.availMem / (1024L * 1024L)
                totalRamMb = total
                usedRamMb = (total - available).coerceAtLeast(0L)
            }
            delay(2000L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surface)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("GAME STATS", color = colors.primary, fontSize = 20.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("DEVICE RAM USED", color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        Text(usedRamMb?.let { "$it MB" } ?: "—", color = colors.onSurface, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("TOTAL DEVICE RAM", color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        Text(totalRamMb?.let { "$it MB" } ?: "—", color = colors.onSurface, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Text("Live Minecraft FPS is shown by the in-game FPS overlay.", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surface)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("VEXORA AI", color = colors.primary, fontSize = 20.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                Text("LABEL • AI COMPANION", color = colors.onSurface, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text("Chat and voice companion", color = colors.onSurfaceVariant, fontSize = 12.sp)
                Button(onClick = onAi, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = colors.primary)) {
                    Text("OPEN VEXORA AI", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
