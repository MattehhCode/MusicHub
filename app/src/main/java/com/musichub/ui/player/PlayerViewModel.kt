package com.musichub.ui.player

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.musichub.data.repository.VideoCache
import com.musichub.integrations.youtube.YouTubeSearch
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

sealed interface Track {
    val title: String
    val subtitle: String

    /** Brano riprodotto dal player incorporato ufficiale di YouTube. */
    data class YouTube(val videoId: String, override val title: String, override val subtitle: String) : Track

    /** Brano di cui il video YouTube va ancora cercato: la ricerca avviene solo quando tocca a lui. */
    data class Pending(override val title: String, override val subtitle: String) : Track

    /** File audio presente sul telefono, riprodotto con ExoPlayer. */
    data class Local(val uri: String, override val title: String, override val subtitle: String) : Track
}

data class PlayerUiState(
    val queue: List<Track> = emptyList(),
    val index: Int = -1,
    val loading: Boolean = false,
    val isPlaying: Boolean = false,
    val message: String? = null,
    val sleepMinutes: Int = 0
) {
    val current: Track? get() = queue.getOrNull(index)
    val hasNext: Boolean get() = index + 1 < queue.size
    val hasPrevious: Boolean get() = index > 0
}

class PlayerViewModel(
    private val appContext: Context,
    private val youTube: YouTubeSearch,
    private val videoCache: VideoCache
) : ViewModel() {

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private var exo: ExoPlayer? = null
    private var lookup: Job? = null
    private var sleep: Job? = null

    /** Ferma la riproduzione dopo i minuti indicati; 0 annulla il timer. */
    fun setSleepTimer(minutes: Int) {
        sleep?.cancel()
        _state.update { it.copy(sleepMinutes = minutes) }
        if (minutes <= 0) return
        sleep = viewModelScope.launch {
            delay(minutes * 60_000L)
            stop()
            _state.update { it.copy(sleepMinutes = 0, message = "Timer scaduto") }
        }
    }

    fun shuffle(queue: List<Track>) = playQueue(queue.shuffled(), 0)

    /** Sostituisce il video del brano in ascolto con quello indicato (link o ID) e lo ricorda. */
    fun correctVideo(linkOrId: String) {
        val current = _state.value.current as? Track.YouTube ?: return
        val id = Regex("(?:v=|youtu\\.be/|shorts/|^)([A-Za-z0-9_-]{11})(?![A-Za-z0-9_-])")
            .find(linkOrId.trim())?.groupValues?.get(1)
        if (id == null) {
            _state.update { it.copy(message = "Link YouTube non valido") }
            return
        }
        videoCache.put(current.subtitle, current.title, id)
        _state.update { s ->
            s.copy(queue = s.queue.toMutableList().also { it[s.index] = current.copy(videoId = id) })
        }
    }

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

    /** Riproduce un brano della cronologia importata. */
    fun playHistory(artist: String, track: String) {
        playQueue(listOf(Track.Pending(track, artist)), 0)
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
        lookup?.cancel()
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
        lookup?.cancel()
        _state.update { it.copy(loading = false) }
        when (val track = _state.value.current) {
            is Track.Local -> {
                val player = localPlayer()
                player.setMediaItem(MediaItem.fromUri(track.uri))
                player.prepare()
                player.play()
            }
            is Track.Pending -> {
                exo?.stop()
                resolve(track)
            }
            is Track.YouTube, null -> {
                exo?.stop()
                _state.update { it.copy(isPlaying = false) }
            }
        }
    }

    /** Trova il video (prima nella cache, poi con la ricerca) e lo sostituisce nella coda. */
    private fun resolve(track: Track.Pending) {
        val index = _state.value.index
        _state.update { it.copy(loading = true, isPlaying = false, message = null) }
        lookup = viewModelScope.launch {
            var videoId = videoCache.get(track.subtitle, track.title)
            if (videoId == null) {
                val result = youTube.search("${track.subtitle} ${track.title}", maxResults = 1)
                ensureActive()
                if (result.isFailure) {
                    // Chiave mancante, quota finita o rete assente: inutile provare i brani successivi.
                    stop()
                    _state.update { it.copy(message = result.exceptionOrNull()?.message ?: "Ricerca non riuscita") }
                    return@launch
                }
                videoId = result.getOrNull()?.firstOrNull()?.videoId
                if (videoId != null) videoCache.put(track.subtitle, track.title, videoId)
            }
            if (videoId == null) {
                _state.update { it.copy(message = "Nessun risultato per \"${track.title}\"") }
                next()
                return@launch
            }
            val video = Track.YouTube(videoId, track.title, track.subtitle)
            _state.update { s ->
                s.copy(loading = false, queue = s.queue.toMutableList().also { it[index] = video })
            }
        }
    }

    override fun onCleared() {
        exo?.release()
        exo = null
        super.onCleared()
    }
}
