package com.musichub.ui.home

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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musichub.domain.model.Play
import com.musichub.ui.SectionTitle
import com.musichub.ui.StatTile
import com.musichub.ui.formatDate
import com.musichub.ui.formatDuration
import com.musichub.ui.formatNumber
import com.musichub.ui.player.PlayerViewModel

@Composable
fun HomeScreen(
    library: LibraryViewModel,
    player: PlayerViewModel,
    modifier: Modifier = Modifier
) {
    val stats by library.stats.collectAsStateWithLifecycle()
    val recent by library.recent.collectAsStateWithLifecycle()
    val importState by library.importState.collectAsStateWithLifecycle()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        library.importUris(uris)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Text("MusicHub", style = MaterialTheme.typography.headlineMedium) }

        item { ImportCard(importState, onPick = { picker.launch(arrayOf("*/*")) }) }

        val s = stats
        if (s != null && s.entries > 0) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile("tempo totale", formatDuration(s.totalMs), Modifier.weight(1f))
                    StatTile("ascolti", formatNumber(s.countedPlays), Modifier.weight(1f))
                    StatTile("artisti", formatNumber(s.uniqueArtists), Modifier.weight(1f))
                }
            }
        }

        if (recent.isEmpty()) {
            item {
                Text(
                    "Nessun dato importato. Su spotify.com/account/privacy richiedi \"Extended streaming history\"; " +
                        "quando ricevi l'email scarica lo .zip e importalo qui. Per riprodurre i brani imposta " +
                        "la chiave API di YouTube nelle Impostazioni.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        } else {
            item { SectionTitle("Ascolti recenti · tocca per riprodurre") }
            items(recent) { play ->
                RecentPlayRow(play, onClick = { player.playHistory(play.artist, play.track) })
            }
        }
    }
}

@Composable
private fun ImportCard(state: ImportUiState, onPick: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onPick, enabled = state !is ImportUiState.Running) {
                Text("Importa cronologia Spotify (.zip o .json)")
            }
            when (state) {
                ImportUiState.Idle -> Unit
                ImportUiState.Running -> {
                    Text("Importazione in corso…")
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                is ImportUiState.Failed -> Text(state.message, color = MaterialTheme.colorScheme.error)
                is ImportUiState.Done -> {
                    val r = state.result
                    Text(
                        "File letti: ${r.filesRead} · ascolti trovati: ${formatNumber(r.entriesParsed)}\n" +
                            "Nuovi: ${formatNumber(r.inserted)} · già presenti: ${formatNumber(r.duplicates)} · " +
                            "ignorati (podcast, righe incomplete): ${formatNumber(r.ignoredEntries)}"
                    )
                    r.errors.forEach { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}

@Composable
private fun RecentPlayRow(play: Play, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
    ) {
        Text(play.track, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
        Text(
            "${play.artist} · ${formatDate(play.playedAtMillis)} · ${formatDuration(play.msPlayed)}",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall
        )
    }
}
