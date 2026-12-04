package com.musichub.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView

/**
 * Pannello di riproduzione fisso in basso. Per i brani YouTube mostra il player incorporato ufficiale
 * (deve restare visibile, come richiesto dai termini di YouTube); per i file locali solo i comandi.
 */
@Composable
fun PlayerPanel(
    state: PlayerUiState,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onStop: () -> Unit,
    onTogglePlayLocal: () -> Unit,
    onYouTubeEnded: () -> Unit,
    onYouTubeError: () -> Unit,
    onSleepTimer: (Int) -> Unit,
    onCorrectVideo: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var correcting by remember { mutableStateOf(false) }
    var link by remember { mutableStateOf("") }
    if (correcting) {
        AlertDialog(
            onDismissRequest = { correcting = false },
            title = { Text("Cambia video") },
            text = {
                OutlinedTextField(value = link, onValueChange = { link = it }, singleLine = true,
                    label = { Text("Link YouTube corretto") })
            },
            confirmButton = {
                TextButton(onClick = { onCorrectVideo(link); correcting = false }) { Text("Salva") }
            },
            dismissButton = { TextButton(onClick = { correcting = false }) { Text("Annulla") } }
        )
    }
    val current = state.current
    if (state.loading) {
        Surface(tonalElevation = 3.dp, modifier = modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Text("Cerco il brano su YouTube…", style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        }
        return
    }
    if (current == null) return

    Surface(tonalElevation = 3.dp, modifier = modifier.fillMaxWidth()) {
        Column {
            if (current is Track.YouTube) {
                YouTubePlayerHost(
                    videoId = current.videoId,
                    onEnded = onYouTubeEnded,
                    onError = onYouTubeError,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                )
            }
            Row(Modifier.padding(horizontal = 4.dp)) {
                // Ogni tocco passa alla durata successiva: spento, 15, 30, 60 minuti.
                TextButton(onClick = {
                    onSleepTimer(when (state.sleepMinutes) { 0 -> 15; 15 -> 30; 30 -> 60; else -> 0 })
                }) { Text(if (state.sleepMinutes == 0) "Timer: no" else "Timer: ${state.sleepMinutes} min") }
                if (current is Track.YouTube) {
                    TextButton(onClick = { link = ""; correcting = true }) { Text("Video sbagliato?") }
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        current.title,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        current.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (state.hasPrevious) TextButton(onClick = onPrevious) { Text("Prec.") }
                if (current is Track.Local) {
                    TextButton(onClick = onTogglePlayLocal) { Text(if (state.isPlaying) "Pausa" else "Play") }
                }
                if (state.hasNext) TextButton(onClick = onNext) { Text("Succ.") }
                TextButton(onClick = onStop) { Text("Chiudi") }
            }
        }
    }
}

@Composable
private fun YouTubePlayerHost(
    videoId: String,
    onEnded: () -> Unit,
    onError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnEnded by rememberUpdatedState(onEnded)
    val currentOnError by rememberUpdatedState(onError)
    val playerRef = remember { mutableStateOf<YouTubePlayer?>(null) }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            YouTubePlayerView(context).also { view ->
                lifecycleOwner.lifecycle.addObserver(view)
                view.addYouTubePlayerListener(object : AbstractYouTubePlayerListener() {
                    override fun onReady(youTubePlayer: YouTubePlayer) {
                        playerRef.value = youTubePlayer
                    }

                    override fun onStateChange(
                        youTubePlayer: YouTubePlayer,
                        state: PlayerConstants.PlayerState
                    ) {
                        if (state == PlayerConstants.PlayerState.ENDED) currentOnEnded()
                    }

                    override fun onError(
                        youTubePlayer: YouTubePlayer,
                        error: PlayerConstants.PlayerError
                    ) {
                        currentOnError()
                    }
                })
            }
        },
        onRelease = { it.release() }
    )

    // Carica (o ricarica) il video quando il player è pronto o l'id cambia.
    LaunchedEffect(playerRef.value, videoId) {
        playerRef.value?.loadVideo(videoId, 0f)
    }
}
