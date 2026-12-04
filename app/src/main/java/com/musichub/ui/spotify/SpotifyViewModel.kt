package com.musichub.ui.spotify

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musichub.data.repository.SpotifyRepository
import com.musichub.integrations.spotify.SpotifyClient
import com.musichub.integrations.spotify.SpotifyLibrary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SpotifyUiState(
    val connected: Boolean = false,
    val busy: Boolean = false,
    val library: SpotifyLibrary = SpotifyLibrary(),
    val message: String? = null
)

class SpotifyViewModel(
    private val client: SpotifyClient,
    private val repository: SpotifyRepository
) : ViewModel() {
    private val _state = MutableStateFlow(SpotifyUiState(connected = client.isConnected))
    val state: StateFlow<SpotifyUiState> = _state.asStateFlow()
    private var job: Job? = null

    init {
        viewModelScope.launch {
            val library = repository.loadLibrary()
            _state.update { it.copy(library = library) }
        }
    }

    fun clientId(): String = client.clientId

    fun loginUrl(clientId: String): String? {
        client.clientId = clientId
        if (client.clientId.isEmpty()) {
            _state.update { it.copy(message = "Inserisci prima il Client ID") }
            return null
        }
        return client.startLogin()
    }

    fun onRedirect(uri: Uri) = launchTask {
        client.finishLogin(
            uri.getQueryParameter("code"),
            uri.getQueryParameter("state"),
            uri.getQueryParameter("error")
        )
        _state.update { it.copy(connected = true) }
        doSync()
    }

    fun sync() = launchTask { doSync() }

    fun logout() {
        job?.cancel()
        client.logout()
        repository.clear()
        _state.value = SpotifyUiState()
    }

    private suspend fun doSync() {
        val r = repository.sync()
        val skipped = if (r.skippedPlaylists > 0) " ${r.skippedPlaylists} playlist non leggibili saltate." else ""
        _state.update { it.copy(library = r.library, message = "Sincronizzato: ${r.newPlays} nuovi ascolti.$skipped") }
    }

    private fun launchTask(block: suspend () -> Unit) {
        if (job?.isActive == true) return
        _state.update { it.copy(busy = true, message = null) }
        job = viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(message = e.message ?: "Operazione non riuscita") }
            }
            _state.update { it.copy(busy = false, connected = client.isConnected) }
        }
    }
}
