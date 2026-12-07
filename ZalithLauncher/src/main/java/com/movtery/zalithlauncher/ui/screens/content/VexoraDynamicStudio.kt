
package com.movtery.zalithlauncher.ui.screens.content

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.viewmodel.LocalBackgroundViewModel
import kotlinx.coroutines.launch

@Composable
fun VexoraDynamicStudio() {
    val context = LocalContext.current
    val background = LocalBackgroundViewModel.current
    val scope = rememberCoroutineScope()

    var expanded by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && background != null) {
            scope.launch {
                try {
                    background.import(context, uri)
                    message = "Background updated!"
                } catch (e: Exception) {
                    message = e.message ?: "Import failed"
                }
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                "VEXORA DYNAMIC STUDIO",
                style = MaterialTheme.typography.titleMedium
            )

            Text(
                when {
                    background?.isVideo == true -> "Video background active"
                    background?.isImage == true -> "Photo background active"
                    else -> "Customize your launcher"
                },
                style = MaterialTheme.typography.bodySmall
            )

            TextButton(
                onClick = { expanded = !expanded }
            ) {
                Text(if (expanded) "Close Studio" else "Open Studio")
            }

            if (expanded) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            picker.launch(arrayOf("image/*"))
                        }
                    ) {
                        Text("Photo")
                    }

                    OutlinedButton(
                        onClick = {
                            picker.launch(arrayOf("video/*"))
                        }
                    ) {
                        Text("Video")
                    }
                }

                OutlinedButton(
                    enabled = background?.isValid == true,
                    onClick = {
                        background?.let { model ->
                            scope.launch {
                                model.delete()
                                message = "Background reset"
                            }
                        }
                    }
                ) {
                    Text("Reset Background")
                }

                if (message.isNotEmpty()) {
                    Text(message)
                }

                Text(
                    "Your music can continue playing while Minecraft is running.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
