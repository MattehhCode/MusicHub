package com.musichub.ui.spotify

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musichub.integrations.spotify.SpotifyClient
import com.musichub.ui.player.PlayerViewModel
import com.musichub.ui.player.Track

@Composable
fun SpotifyScreen(spotify: SpotifyViewModel, player: PlayerViewModel, modifier: Modifier = Modifier) {
    val state by spotify.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var clientId by rememberSaveable { mutableStateOf(spotify.clientId()) }
    // null = elenco delle raccolte; "" = brani salvati; altrimenti id della playlist.
    var openId by rememberSaveable { mutableStateOf<String?>(null) }

    var filter by rememberSaveable { mutableStateOf("") }

    val tracks = remember(openId, state.library, filter) {
        when (openId) {
            null -> emptyList()
            "" -> state.library.saved
            else -> state.library.playlists.firstOrNull { it.id == openId }?.tracks.orEmpty()
        }.filter { it.title.contains(filter, true) || it.artist.contains(filter, true) }
    }

    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Spotify", style = MaterialTheme.typography.headlineMedium)
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        state.message?.let { Text(it) }

        if (!state.connected) {
            Text(
                "1. Su developer.spotify.com/dashboard crea un'app (serve Premium sull'account che la crea).\n" +
                    "2. Redirect URI: ${SpotifyClient.REDIRECT_URI}\n" +
                    "3. Incolla qui il Client ID.",
                style = MaterialTheme.typography.bodyMedium
            )
            OutlinedTextField(
                value = clientId,
                onValueChange = { clientId = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Client ID") }
            )
            Button(enabled = !state.busy, onClick = {
                spotify.loginUrl(clientId)?.let { url ->
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    } catch (e: ActivityNotFoundException) {
                        // Nessun browser installato.
                    }
                }
            }) { Text("Collega Spotify") }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = !state.busy, onClick = { spotify.sync() }) { Text("Sincronizza") }
                OutlinedButton(onClick = {
                    openId = null
                    spotify.logout()
                }) { Text("Scollega") }
            }
        }

        if (openId != null) TextButton(onClick = { openId = null }) { Text("← Raccolte") }

        if (openId != null) {
            OutlinedTextField(value = filter, onValueChange = { filter = it }, modifier = Modifier.fillMaxWidth(),
                singleLine = true, label = { Text("Filtra per brano o artista") })
            Button(enabled = tracks.isNotEmpty(), onClick = {
                player.shuffle(tracks.map { Track.Pending(it.title, it.artist) })
            }) { Text("Riproduzione casuale") }
        }

        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (openId == null) {
                val collections = listOf(Triple("", "Brani salvati", state.library.saved.size)) +
                    state.library.playlists.map { Triple(it.id, it.name, it.tracks.size) }
                items(collections.size) { i ->
                    val (id, name, count) = collections[i]
                    Column(Modifier.fillMaxWidth().clickable { openId = id }) {
                        Text(name)
                        Text("$count brani", style = MaterialTheme.typography.bodySmall)
                    }
                }
            } else {
                items(tracks.size) { i ->
                    val t = tracks[i]
                    Column(
                        Modifier.fillMaxWidth().clickable {
                            player.playQueue(tracks.map { Track.Pending(it.title, it.artist) }, i)
                        }
                    ) {
                        Text(t.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(t.artist, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    }
                }
            }
        }
    }
}
