package com.musichub.ui.search

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musichub.ui.formatTrackDuration
import com.musichub.ui.player.PlayerViewModel
import com.musichub.ui.player.Track

private val audioPermission: String =
    if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
    else Manifest.permission.READ_EXTERNAL_STORAGE

@Composable
fun SearchScreen(
    search: SearchViewModel,
    player: PlayerViewModel,
    modifier: Modifier = Modifier
) {
    val state by search.state.collectAsStateWithLifecycle()
    val local by search.local.collectAsStateWithLifecycle()
    var showLocal by rememberSaveable { mutableStateOf(false) }

    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) search.loadLocal()
    }

    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !showLocal, onClick = { showLocal = false }, label = { Text("YouTube") })
            FilterChip(selected = showLocal, onClick = { showLocal = true }, label = { Text("Sul telefono") })
        }

        if (!showLocal) {
            OutlinedTextField(
                value = state.query,
                onValueChange = search::onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Cerca brano o artista") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { search.search() })
            )
            Button(onClick = { search.search() }, enabled = !state.loading) { Text("Cerca") }
            if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (state.searched && state.results.isEmpty() && state.error == null && !state.loading) {
                Text("Nessun risultato.")
            }
            LazyColumn(contentPadding = PaddingValues(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.results.size) { i ->
                    val video = state.results[i]
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                player.playQueue(
                                    state.results.map { Track.YouTube(it.videoId, it.title, it.channel) },
                                    i
                                )
                            }
                    ) {
                        Text(video.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(video.channel, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        } else {
            val granted = ContextCompat.checkSelfPermission(context, audioPermission) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
            if (local.isEmpty()) {
                Text("Riproduci i file audio salvati sul telefono.")
                Button(onClick = {
                    if (granted) search.loadLocal() else permissionLauncher.launch(audioPermission)
                }) { Text("Carica musica dal telefono") }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(local.size) { i ->
                        val item = local[i]
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    player.playQueue(
                                        local.map { Track.Local(it.uri, it.title, it.artist) },
                                        i
                                    )
                                }
                        ) {
                            Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${item.artist} · ${formatTrackDuration(item.durationMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
