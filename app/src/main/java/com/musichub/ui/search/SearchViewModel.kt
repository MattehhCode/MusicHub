package com.musichub.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musichub.data.repository.LocalAudio
import com.musichub.data.repository.LocalAudioSource
import com.musichub.integrations.youtube.YouTubeSearch
import com.musichub.integrations.youtube.YouTubeVideo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val loading: Boolean = false,
    val results: List<YouTubeVideo> = emptyList(),
    val error: String? = null,
    val searched: Boolean = false
)

class SearchViewModel(
    private val youTube: YouTubeSearch,
    private val localAudio: LocalAudioSource
) : ViewModel() {

    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    private val _local = MutableStateFlow<List<LocalAudio>>(emptyList())
    val local: StateFlow<List<LocalAudio>> = _local.asStateFlow()

    fun onQueryChange(query: String) {
        _state.update { it.copy(query = query) }
    }

    fun search() {
        val query = _state.value.query.trim()
        if (query.isEmpty()) return
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val result = youTube.search(query)
            _state.update {
                it.copy(
                    loading = false,
                    searched = true,
                    results = result.getOrNull() ?: emptyList(),
                    error = result.exceptionOrNull()?.message
                )
            }
        }
    }

    fun loadLocal() {
        viewModelScope.launch {
            _local.value = try {
                localAudio.load()
            } catch (e: SecurityException) {
                emptyList()
            }
        }
    }
}
