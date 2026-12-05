
package com.movtery.zalithlauncher.ui.screens.content

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.movtery.zalithlauncher.music.VexoraMusicService
import org.json.JSONArray
import java.util.concurrent.Executor

private data class VexoraSong(
    val uri: String,
    val name: String
)

private object VexoraPlaylist {
    private const val PREFS = "vexora_music"
    private const val KEY = "playlist"

    fun load(context: Context): List<VexoraSong> {
        val prefs = context.getSharedPreferences(
            PREFS,
            Context.MODE_PRIVATE
        )

        return try {
            val array = JSONArray(
                prefs.getString(KEY, "[]") ?: "[]"
            )

            List(array.length()) { index ->
                val item = array.getJSONObject(index)
                VexoraSong(
                    uri = item.getString("uri"),
                    name = item.getString("name")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun save(context: Context, songs: List<VexoraSong>) {
        val array = JSONArray()

        songs.forEach { song ->
            array.put(
                org.json.JSONObject().apply {
                    put("uri", song.uri)
                    put("name", song.name)
                }
            )
        }

        context.getSharedPreferences(
            PREFS,
            Context.MODE_PRIVATE
        ).edit()
            .putString(KEY, array.toString())
            .apply()
    }
}

@Composable
fun VexoraMusicScreen() {
    val context = LocalContext.current

    var songs by remember {
        mutableStateOf(VexoraPlaylist.load(context))
    }

    var controller by remember {
        mutableStateOf<MediaController?>(null)
    }

    var isPlaying by remember {
        mutableStateOf(false)
    }

    var currentTitle by remember {
        mutableStateOf("No song playing")
    }

    var currentIndex by remember {
        mutableIntStateOf(-1)
    }

    var errorMessage by remember {
        mutableStateOf<String?>(null)
    }

    val mainExecutor = remember {
        Executor { command ->
            Handler(Looper.getMainLooper()).post(command)
        }
    }

    DisposableEffect(context) {
        val token = SessionToken(
            context,
            ComponentName(
                context,
                VexoraMusicService::class.java
            )
        )

        val future: ListenableFuture<MediaController> =
            MediaController.Builder(context, token)
                .buildAsync()

        var connectedController: MediaController? = null

        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onMediaItemTransition(
                mediaItem: MediaItem?,
                reason: Int
            ) {
                currentTitle =
                    mediaItem?.mediaMetadata?.title?.toString()
                        ?: "No song playing"

                currentIndex =
                    connectedController?.currentMediaItemIndex ?: -1
            }
        }

        future.addListener(
            {
                try {
                    val mediaController = future.get()
                    connectedController = mediaController
                    controller = mediaController

                    mediaController.addListener(listener)

                    isPlaying = mediaController.isPlaying

                    currentTitle =
                        mediaController.currentMediaItem
                            ?.mediaMetadata
                            ?.title
                            ?.toString()
                            ?: "No song playing"

                    currentIndex =
                        mediaController.currentMediaItemIndex
                } catch (e: Exception) {
                    errorMessage =
                        e.message ?: "Music service connection failed."
                }
            },
            mainExecutor
        )

        onDispose {
            connectedController?.removeListener(listener)
            connectedController?.release()
            future.cancel(false)
            controller = null
        }
    }

    fun playSong(index: Int) {
        val musicController = controller ?: return
        if (index !in songs.indices) return

        try {
            val mediaItems = songs.map { song ->
                MediaItem.Builder()
                    .setUri(Uri.parse(song.uri))
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(song.name)
                            .build()
                    )
                    .build()
            }

            musicController.setMediaItems(
                mediaItems,
                index,
                0L
            )

            musicController.prepare()
            musicController.play()

            currentIndex = index
            currentTitle = songs[index].name
            errorMessage = null
        } catch (e: Exception) {
            errorMessage =
                e.message ?: "Unable to play this song."
        }
    }

    val musicPicker =
        rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri != null) {
                try {
                    context.contentResolver
                        .takePersistableUriPermission(
                            uri,
                            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )

                    val name =
                        context.contentResolver.query(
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

                    val newSong = VexoraSong(
                        uri = uri.toString(),
                        name = name
                    )

                    if (songs.none { it.uri == newSong.uri }) {
                        val updated = songs + newSong
                        songs = updated
                        VexoraPlaylist.save(context, updated)
                    }

                    errorMessage = null
                } catch (e: Exception) {
                    errorMessage =
                        e.message ?: "Unable to add this song."
                }
            }
        }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "VEXORA MUSIC",
            style = MaterialTheme.typography.headlineMedium
        )

        Spacer(Modifier.height(8.dp))

        Text("Your music. Your world.")

        Spacer(Modifier.height(20.dp))

        Text(
            text = currentTitle,
            style = MaterialTheme.typography.titleMedium
        )

        Spacer(Modifier.height(12.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    musicPicker.launch(arrayOf("audio/*"))
                }
            ) {
                Text("Add Music")
            }

            OutlinedButton(
                enabled = controller != null &&
                    currentIndex in songs.indices,
                onClick = {
                    val musicController = controller ?: return@OutlinedButton

                    if (musicController.isPlaying) {
                        musicController.pause()
                    } else {
                        musicController.play()
                    }
                }
            ) {
                Text(if (isPlaying) "Pause" else "Play")
            }
        }

        Spacer(Modifier.height(12.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                enabled = controller != null &&
                    currentIndex > 0,
                onClick = {
                    playSong(currentIndex - 1)
                }
            ) {
                Text("Previous")
            }

            OutlinedButton(
                enabled = controller != null &&
                    currentIndex >= 0 &&
                    currentIndex < songs.lastIndex,
                onClick = {
                    playSong(currentIndex + 1)
                }
            ) {
                Text("Next")
            }
        }

        Spacer(Modifier.height(20.dp))

        Text(
            text = "YOUR PLAYLIST (${songs.size})",
            style = MaterialTheme.typography.titleMedium
        )

        Spacer(Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(songs) { index, song ->
                Card(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(song.name)

                            if (index == currentIndex) {
                                Text(
                                    "Now playing",
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }

                        TextButton(
                            enabled = controller != null,
                            onClick = {
                                playSong(index)
                            }
                        ) {
                            Text("Play")
                        }
                    }
                }
            }
        }

        if (errorMessage != null) {
            Text(
                text = errorMessage!!,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}
