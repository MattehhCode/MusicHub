package com.musichub.ui.player

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.musichub.integrations.youtube.YouTubeSearch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface Track {
    val title: String
    val subtitle: String

    /** Brano riprodotto dal player incorporato ufficiale di YouTube. */
    data class YouTube(val videoId: String, override val title: String, override val subtitle: String) : Track

    /** File audio presente sul telefono, riprodotto con ExoPlayer. */
    data class Local(val uri: String, override val title: String, override val subtitle: String) : Track
}

data class PlayerUiState(
    val queue: List<Track> = emptyList(),
    val index: Int = -1,
    val loading: Boolean = false,
    val isPlaying: Boolean = false,
    val message: String? = null
) {
    val current: Track? get() = queue.getOrNull(index)
    val hasNext: Boolean get() = index + 1 < queue.size
    val hasPrevious: Boolean get() = index > 0
}

class PlayerViewModel(
    private val appContext: Context,
    private val youTube: YouTubeSearch
) : ViewModel() {

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private var exo: ExoPlayer? = null

    private fun localPlayer(): ExoPlayer {
        val existing = exo
        if (existing != null) return existing
        val player = ExoPlayer.Builder(appContext)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true
            )
            .build()
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) next()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.update { it.copy(isPlaying = isPlaying) }
            }
        })
        exo = player
        return player
    }

    fun playQueue(queue: List<Track>, startIndex: Int) {
        if (queue.isEmpty() || startIndex !in queue.indices) return
        _state.update { it.copy(queue = queue, index = startIndex, loading = false, message = null) }
        startCurrent()
    }

    /** Cerca su YouTube "artista brano" e riproduce il primo risultato (usato dalla cronologia importata). */
    fun playHistory(artist: String, track: String) {
        _state.update { it.copy(loading = true, message = null) }
        viewModelScope.launch {
            val result = youTube.search("$artist $track", maxResults = 1)
            val video = result.getOrNull()?.firstOrNull()
            when {
                video != null -> playQueue(
                    listOf(Track.YouTube(video.videoId, track, artist)),
                    0
                )
                result.isFailure -> _state.update {
                    it.copy(loading = false, message = result.exceptionOrNull()?.message ?: "Ricerca non riuscita")
                }
                else -> _state.update { it.copy(loading = false, message = "Nessun risultato per \"$track\"") }
            }
        }
    }

    fun next() {
        val s = _state.value
        if (s.hasNext) {
            _state.update { it.copy(index = s.index + 1) }
            startCurrent()
        } else {
            stop()
        }
    }

    fun previous() {
        val s = _state.value
        if (s.hasPrevious) {
            _state.update { it.copy(index = s.index - 1) }
            startCurrent()
        }
    }

    fun stop() {
        exo?.stop()
        _state.update { it.copy(queue = emptyList(), index = -1, isPlaying = false, loading = false) }
    }

    fun togglePlayPauseLocal() {
        exo?.let { if (it.isPlaying) it.pause() else it.play() }
    }

    fun onYouTubeEnded() = next()

    fun onYouTubeError() {
        _state.update { it.copy(message = "Questo video non può essere riprodotto qui, passo al successivo") }
        next()
    }

    fun dismissMessage() {
        _state.update { it.copy(message = null) }
    }

    private fun startCurrent() {
        when (val track = _state.value.current) {
            is Track.Local -> {
                val player = localPlayer()
                player.setMediaItem(MediaItem.fromUri(track.uri))
                player.prepare()
                player.play()
            }
            is Track.YouTube, null -> {
                exo?.stop()
                _state.update { it.copy(isPlaying = false) }
            }
        }
    }

    override fun onCleared() {
        exo?.release()
        exo = null
        super.onCleared()
    }
}
