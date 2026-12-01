package com.musichub.ui.home

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musichub.data.importer.HistoryFile
import com.musichub.data.importer.HistoryFileReader
import com.musichub.data.repository.MusicRepository
import com.musichub.domain.model.GenreEnrichResult
import com.musichub.domain.model.ImportResult
import com.musichub.domain.model.Play
import com.musichub.domain.statistics.Statistics
import com.musichub.domain.statistics.StatisticsCalculator
import com.musichub.domain.statistics.StatsRange
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId

sealed interface ImportUiState {
    data object Idle : ImportUiState
    data object Running : ImportUiState
    data class Done(val result: ImportResult) : ImportUiState
    data class Failed(val message: String) : ImportUiState
}

data class GenreUiState(
    val running: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
    val message: String? = null
)

class LibraryViewModel(
    private val repository: MusicRepository,
    private val contentResolver: ContentResolver
) : ViewModel() {

    private val _range = MutableStateFlow(StatsRange.ALL)
    val range: StateFlow<StatsRange> = _range.asStateFlow()

    private val _importState = MutableStateFlow<ImportUiState>(ImportUiState.Idle)
    val importState: StateFlow<ImportUiState> = _importState.asStateFlow()

    private val _genreState = MutableStateFlow(GenreUiState())
    val genreState: StateFlow<GenreUiState> = _genreState.asStateFlow()

    val recent: StateFlow<List<Play>> = repository.observeRecent(50)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val stats: StateFlow<Statistics?> = combine(
        repository.observePlays(),
        repository.observeGenres(),
        _range
    ) { plays, genres, range ->
        StatisticsCalculator.compute(plays, genres, range, ZoneId.systemDefault(), System.currentTimeMillis())
    }
        .conflate()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private var genreJob: Job? = null

    fun setRange(range: StatsRange) {
        _range.value = range
    }

    fun importUris(uris: List<Uri>) {
        if (uris.isEmpty() || _importState.value is ImportUiState.Running) return
        _importState.value = ImportUiState.Running
        viewModelScope.launch {
            _importState.value = try {
                val result = withContext(Dispatchers.IO) {
                    val files = ArrayList<HistoryFile>()
                    for (uri in uris) {
                        val name = displayName(uri) ?: "cronologia.json"
                        val stream = contentResolver.openInputStream(uri) ?: continue
                        stream.use { files.addAll(HistoryFileReader.read(name, it)) }
                    }
                    if (files.isEmpty()) {
                        throw IllegalStateException(
                            "Nessun file di cronologia trovato. Seleziona lo .zip di Spotify o i file Streaming_History_Audio_*.json."
                        )
                    }
                    repository.importFiles(files)
                }
                ImportUiState.Done(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ImportUiState.Failed(e.message ?: "Importazione non riuscita")
            }
        }
    }

    fun fetchGenres() {
        if (genreJob?.isActive == true) return
        genreJob = viewModelScope.launch {
            _genreState.value = GenreUiState(running = true)
            try {
                val result = repository.enrichGenres { done, total ->
                    _genreState.value = GenreUiState(running = true, done = done, total = total)
                }
                _genreState.value = GenreUiState(
                    running = false,
                    done = result.processed,
                    total = result.processed,
                    message = summary(result)
                )
            } catch (e: CancellationException) {
                _genreState.update { it.copy(running = false, message = "Interrotto") }
                throw e
            }
        }
    }

    fun cancelGenres() {
        genreJob?.cancel()
    }

    private fun summary(r: GenreEnrichResult): String = when {
        r.processed == 0 && !r.stoppedEarly -> "Nessun artista da aggiornare."
        r.stoppedEarly -> "Interrotto dopo ${r.processed} artisti: controlla la connessione e riprova."
        else -> "Fatto: ${r.withGenres} artisti con generi, ${r.notFound} senza risultato, ${r.failed} errori."
    }

    private fun displayName(uri: Uri): String? =
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
}
