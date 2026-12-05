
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.movtery.zalithlauncher.music.VexoraMusicService
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.Executor

private data class VexoraSong(
    val uri: String,
    val name: String
)

private data class VexoraPlaylistData(
    val id: String,
    val name: String,
    val songs: List<VexoraSong>
)

private object VexoraPlaylistStore {
    private const val PREFS = "vexora_music"
    private const val KEY_V2 = "playlists_v2"
    private const val LEGACY_KEY = "playlist"

    private fun defaultPlaylist(): VexoraPlaylistData {
        return VexoraPlaylistData(
            id = UUID.randomUUID().toString(),
            name = "My Playlist",
            songs = emptyList()
        )
    }

    fun load(context: Context): List<VexoraPlaylistData> {
        val prefs = context.getSharedPreferences(
            PREFS,
            Context.MODE_PRIVATE
        )

        val savedData = prefs.getString(KEY_V2, null)

        if (!savedData.isNullOrBlank()) {
            return try {
                val root = JSONObject(savedData)
                val array = root.getJSONArray("playlists")

                val result = mutableListOf<VexoraPlaylistData>()

                for (i in 0 until array.length()) {
                    val item = array.getJSONObject(i)
                    val songArray = item.optJSONArray("songs")
                        ?: JSONArray()

                    val songs = mutableListOf<VexoraSong>()

                    for (j in 0 until songArray.length()) {
                        val song = songArray.getJSONObject(j)

                        songs.add(
                            VexoraSong(
                                uri = song.getString("uri"),
                                name = song.getString("name")
                            )
                        )
                    }

                    result.add(
                        VexoraPlaylistData(
                            id = item.getString("id"),
                            name = item.getString("name"),
                            songs = songs
                        )
                    )
                }

                if (result.isEmpty()) {
                    listOf(defaultPlaylist())
                } else {
                    result
                }
            } catch (_: Exception) {
                listOf(defaultPlaylist())
            }
        }

        // Migrate the old single-playlist format.
        val migratedSongs = try {
            val oldArray = JSONArray(
                prefs.getString(LEGACY_KEY, "[]") ?: "[]"
            )

            List(oldArray.length()) { index ->
                val item = oldArray.getJSONObject(index)

                VexoraSong(
                    uri = item.getString("uri"),
                    name = item.getString("name")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }

        val migrated = listOf(
            VexoraPlaylistData(
                id = UUID.randomUUID().toString(),
                name = "My Playlist",
                songs = migratedSongs
            )
        )

        save(context, migrated)
        return migrated
    }

    fun save(
        context: Context,
        playlists: List<VexoraPlaylistData>
    ) {
        val playlistArray = JSONArray()

        playlists.forEach { playlist ->
            val songArray = JSONArray()

            playlist.songs.forEach { song ->
                songArray.put(
                    JSONObject().apply {
                        put("uri", song.uri)
                        put("name", song.name)
                    }
                )
            }

            playlistArray.put(
                JSONObject().apply {
                    put("id", playlist.id)
                    put("name", playlist.name)
                    put("songs", songArray)
                }
            )
        }

        val root = JSONObject().apply {
            put("playlists", playlistArray)
        }

        context.getSharedPreferences(
            PREFS,
            Context.MODE_PRIVATE
        ).edit()
            .putString(KEY_V2, root.toString())
            .apply()
    }
}

@Composable
fun VexoraMusicScreen() {
    val context = LocalContext.current

    var playlists by remember {
        mutableStateOf(VexoraPlaylistStore.load(context))
    }

    var selectedPlaylistId by remember {
        mutableStateOf(playlists.first().id)
    }

    val activePlaylist = playlists.firstOrNull {
        it.id == selectedPlaylistId
    } ?: playlists.first()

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

    var showCreateDialog by remember {
        mutableStateOf(false)
    }

    var newPlaylistName by remember {
        mutableStateOf("")
    }

    val mainExecutor = remember {
        Executor { command ->
            Handler(Looper.getMainLooper()).post(command)
        }
    }

    fun savePlaylists(updated: List<VexoraPlaylistData>) {
        playlists = updated
        VexoraPlaylistStore.save(context, updated)
    }

    fun updateActivePlaylist(
        updatedSongs: List<VexoraSong>
    ) {
        val updated = playlists.map { playlist ->
            if (playlist.id == activePlaylist.id) {
                playlist.copy(songs = updatedSongs)
            } else {
                playlist
            }
        }

        savePlaylists(updated)
    }

    fun playSong(index: Int) {
        val musicController = controller ?: return
        val songs = activePlaylist.songs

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

            musicController.shuffleModeEnabled = false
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
            errorMessage = e.message
                ?: "Unable to play this song."
        }
    }

    fun playAll(shuffle: Boolean) {
        val musicController = controller ?: return
        val songs = activePlaylist.songs

        if (songs.isEmpty()) {
            errorMessage = "This playlist is empty."
            return
        }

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

            musicController.shuffleModeEnabled = shuffle
            musicController.setMediaItems(mediaItems)
            musicController.prepare()
            musicController.play()

            currentIndex = 0
            currentTitle = songs.first().name
            errorMessage = null
        } catch (e: Exception) {
            errorMessage = e.message
                ?: "Unable to play this playlist."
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
                    errorMessage = e.message
                        ?: "Music service connection failed."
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

    val musicPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver
                    .takePersistableUriPermission(
                        uri,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )

                val name = context.contentResolver.query(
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

                if (activePlaylist.songs.none {
                    it.uri == newSong.uri
                }) {
                    updateActivePlaylist(
                        activePlaylist.songs + newSong
                    )
                }

                errorMessage = null
            } catch (e: Exception) {
                errorMessage = e.message
                    ?: "Unable to add this song."
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "VEXORA MUSIC",
            style = MaterialTheme.typography.headlineMedium
        )

        Spacer(Modifier.height(6.dp))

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
                    activePlaylist.songs.isNotEmpty(),
                onClick = {
                    playAll(false)
                }
            ) {
                Text("Play All")
            }

            OutlinedButton(
                enabled = controller != null &&
                    activePlaylist.songs.isNotEmpty(),
                onClick = {
                    playAll(true)
                }
            ) {
                Text("Shuffle")
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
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

            Button(
                enabled = controller != null &&
                    currentIndex in activePlaylist.songs.indices,
                onClick = {
                    val musicController = controller
                        ?: return@Button

                    if (musicController.isPlaying) {
                        musicController.pause()
                    } else {
                        musicController.play()
                    }
                }
            ) {
                Text(if (isPlaying) "Pause" else "Play")
            }

            OutlinedButton(
                enabled = controller != null &&
                    currentIndex >= 0 &&
                    currentIndex < activePlaylist.songs.lastIndex,
                onClick = {
                    playSong(currentIndex + 1)
                }
            ) {
                Text("Next")
            }
        }

        Spacer(Modifier.height(22.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "MY PLAYLISTS",
                style = MaterialTheme.typography.titleMedium
            )

            Spacer(Modifier.weight(1f))

            TextButton(
                onClick = {
                    newPlaylistName = ""
                    showCreateDialog = true
                }
            ) {
                Text("+ Create")
            }
        }

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(
                playlists,
                key = { it.id }
            ) { playlist ->
                if (playlist.id == selectedPlaylistId) {
                    Button(
                        onClick = {
                            selectedPlaylistId = playlist.id
                            currentIndex = -1
                        }
                    ) {
                        Text(playlist.name)
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            selectedPlaylistId = playlist.id
                            currentIndex = -1
                        }
                    ) {
                        Text(playlist.name)
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = activePlaylist.name,
                    style = MaterialTheme.typography.titleLarge
                )

                Text(
                    text = "${activePlaylist.songs.size} songs",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            TextButton(
                enabled = playlists.size > 1,
                onClick = {
                    val remaining = playlists.filterNot {
                        it.id == activePlaylist.id
                    }

                    selectedPlaylistId = remaining.first().id
                    savePlaylists(remaining)
                    currentIndex = -1
                }
            ) {
                Text("Delete Playlist")
            }
        }

        Spacer(Modifier.height(8.dp))

        if (activePlaylist.songs.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text("No songs yet. Tap Add Music.")
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(
                    activePlaylist.songs,
                    key = { index, song -> "${song.uri}_$index" }
                ) { index, song ->
                    Card(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(song.name)

                                if (
                                    index == currentIndex &&
                                    currentTitle == song.name
                                ) {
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

                            TextButton(
                                onClick = {
                                    val updated = activePlaylist.songs
                                        .filterIndexed { i, _ ->
                                            i != index
                                        }

                                    updateActivePlaylist(updated)

                                    if (currentIndex == index) {
                                        currentIndex = -1
                                    } else if (currentIndex > index) {
                                        currentIndex -= 1
                                    }
                                }
                            ) {
                                Text("Remove")
                            }
                        }
                    }
                }
            }
        }

        if (errorMessage != null) {
            Spacer(Modifier.height(8.dp))

            Text(
                text = errorMessage!!,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = {
                showCreateDialog = false
            },
            title = {
                Text("Create Playlist")
            },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = {
                        newPlaylistName = it
                    },
                    label = {
                        Text("Playlist name")
                    },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    enabled = newPlaylistName.trim().isNotEmpty(),
                    onClick = {
                        val name = newPlaylistName.trim()

                        val newPlaylist = VexoraPlaylistData(
                            id = UUID.randomUUID().toString(),
                            name = name,
                            songs = emptyList()
                        )

                        savePlaylists(playlists + newPlaylist)
                        selectedPlaylistId = newPlaylist.id
                        currentIndex = -1
                        showCreateDialog = false
                    }
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showCreateDialog = false
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}
