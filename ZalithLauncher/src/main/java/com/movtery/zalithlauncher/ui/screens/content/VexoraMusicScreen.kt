
package com.movtery.zalithlauncher.ui.screens.content

import android.media.MediaPlayer
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun VexoraMusicScreen() {
    val context = LocalContext.current

    var selectedUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var songName by remember { mutableStateOf("No song selected") }
    var isPlaying by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }

    val activePlayer = player

    DisposableEffect(activePlayer) {
        onDispose {
            activePlayer?.release()
        }
    }

    val musicPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
                // Playback can still work with the temporary URI permission.
            }

            player?.release()
            player = null
            isPlaying = false
            selectedUri = uri
            errorMessage = null

            songName = context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(0)
                } else {
                    "Selected audio"
                }
            } ?: "Selected audio"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "VEXORA MUSIC",
            style = MaterialTheme.typography.headlineMedium
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Your music. Your world.",
            style = MaterialTheme.typography.bodyLarge
        )

        Spacer(modifier = Modifier.height(28.dp))

        Text(
            text = songName,
            style = MaterialTheme.typography.bodyLarge
        )

        Spacer(modifier = Modifier.height(20.dp))

        Button(
            onClick = {
                musicPicker.launch(arrayOf("audio/*"))
            }
        ) {
            Text("Choose Music")
        }

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedButton(
            enabled = selectedUri != null,
            onClick = {
                try {
                    val currentPlayer = player

                    if (currentPlayer == null) {
                        val newPlayer = MediaPlayer.create(
                            context,
                            selectedUri!!
                        )

                        if (newPlayer != null) {
                            newPlayer.setOnCompletionListener {
                                isPlaying = false
                            }

                            newPlayer.start()
                            player = newPlayer
                            isPlaying = true
                            errorMessage = null
                        } else {
                            errorMessage = "Unable to play this audio."
                        }
                    } else if (currentPlayer.isPlaying) {
                        currentPlayer.pause()
                        isPlaying = false
                    } else {
                        currentPlayer.start()
                        isPlaying = true
                    }
                } catch (e: Exception) {
                    errorMessage = e.message ?: "Playback failed."
                    isPlaying = false
                }
            }
        ) {
            Text(if (isPlaying) "Pause" else "Play")
        }

        if (errorMessage != null) {
            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = errorMessage!!,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}
