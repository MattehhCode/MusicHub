package com.musichub.data.repository

import com.musichub.data.database.ArtistGenreDao
import com.musichub.data.database.ArtistGenreEntity
import com.musichub.data.database.PlayDao
import com.musichub.data.database.toEntity
import com.musichub.data.database.toPlay
import com.musichub.data.importer.HistoryFile
import com.musichub.data.importer.InvalidHistoryFormatException
import com.musichub.data.importer.SpotifyHistoryParser
import com.musichub.domain.model.GenreEnrichResult
import com.musichub.domain.model.ImportResult
import com.musichub.domain.model.Play
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class MusicRepository(
    private val playDao: PlayDao,
    private val genreDao: ArtistGenreDao,
    private val genreSource: GenreSource
) {
    fun observePlays(): Flow<List<Play>> = playDao.observeAll().map { rows -> rows.map { it.toPlay() } }

    fun observeRecent(limit: Int): Flow<List<Play>> =
        playDao.observeRecent(limit).map { rows -> rows.map { it.toPlay() } }

    fun observePlayCount(): Flow<Int> = playDao.observeCount()

    fun observeGenres(): Flow<Map<String, List<String>>> =
        genreDao.observeAll().map { rows -> rows.associate { it.artist to it.genreList() } }

    /** Importa i file di cronologia. Un file non valido non blocca gli altri: l'errore finisce in [ImportResult.errors]. */
    suspend fun importFiles(files: List<HistoryFile>): ImportResult {
        val errors = ArrayList<String>()
        var filesRead = 0
        var parsed = 0
        var ignored = 0
        var inserted = 0
        for (file in files) {
            val result = try {
                SpotifyHistoryParser.parse(file.text)
            } catch (e: InvalidHistoryFormatException) {
                errors.add("${file.name}: ${e.message}")
                continue
            }
            filesRead++
            parsed += result.plays.size
            ignored += result.ignored
            for (chunk in result.plays.chunked(INSERT_CHUNK)) {
                val ids = playDao.insertAll(chunk.map { it.toEntity() })
                inserted += ids.count { it != -1L }
            }
        }
        return ImportResult(filesRead, parsed, inserted, parsed - inserted, ignored, errors)
    }

    /**
     * Scarica i generi per gli artisti non ancora in cache, partendo dai più ascoltati.
     * Le risposte "nessun genere" vengono memorizzate (non si ripete la richiesta); gli errori no.
     * Dopo [MAX_CONSECUTIVE_FAILURES] errori di fila si interrompe (probabilmente manca la rete).
     */
    suspend fun enrichGenres(onProgress: suspend (done: Int, total: Int) -> Unit = { _, _ -> }): GenreEnrichResult {
        val known = genreDao.knownArtists().toHashSet()
        val pending = playDao.artistsByListening().filter { it !in known }

        var processed = 0
        var withGenres = 0
        var notFound = 0
        var failed = 0
        var consecutiveFailures = 0
        var stopped = false

        for (artist in pending) {
            val genres = genreSource.fetchGenres(artist)
            if (genres == null) {
                failed++
                consecutiveFailures++
                if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
                    stopped = true
                    break
                }
            } else {
                consecutiveFailures = 0
                genreDao.upsert(
                    ArtistGenreEntity(
                        artist = artist,
                        genres = genres.joinToString("|") { it.replace("|", " ") },
                        fetchedAtMillis = System.currentTimeMillis()
                    )
                )
                if (genres.isEmpty()) notFound++ else withGenres++
            }
            processed++
            onProgress(processed, pending.size)
        }
        return GenreEnrichResult(processed, withGenres, notFound, failed, stopped)
    }

    suspend fun clearAll() {
        playDao.deleteAll()
        genreDao.deleteAll()
    }

    companion object {
        private const val INSERT_CHUNK = 500
        const val MAX_CONSECUTIVE_FAILURES = 5
    }
}
