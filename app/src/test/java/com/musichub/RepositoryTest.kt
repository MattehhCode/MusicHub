package com.musichub

import com.musichub.data.database.ArtistGenreDao
import com.musichub.data.database.ArtistGenreEntity
import com.musichub.data.database.PlayDao
import com.musichub.data.database.PlayEntity
import com.musichub.data.importer.HistoryFile
import com.musichub.data.repository.GenreSource
import com.musichub.data.repository.MusicRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before

/** Fake in memoria che riproduce il vincolo di unicità (istante, artista, brano) del database reale. */
private class FakePlayDao : PlayDao {
    val rows = mutableListOf<PlayEntity>()

    override suspend fun insertAll(plays: List<PlayEntity>): List<Long> = plays.map { p ->
        val duplicate = rows.any {
            it.playedAtMillis == p.playedAtMillis && it.artist == p.artist && it.track == p.track
        }
        if (duplicate) {
            -1L
        } else {
            rows.add(p.copy(id = rows.size + 1L))
            rows.size.toLong()
        }
    }

    override fun observeAll(): Flow<List<PlayEntity>> = flow { emit(rows.sortedByDescending { it.playedAtMillis }) }

    override fun observeRecent(limit: Int): Flow<List<PlayEntity>> =
        flow { emit(rows.sortedByDescending { it.playedAtMillis }.take(limit)) }

    override fun observeCount(): Flow<Int> = flow { emit(rows.size) }

    override suspend fun artistsByListening(): List<String> =
        rows.groupBy { it.artist }.entries.sortedByDescending { e -> e.value.sumOf { it.msPlayed } }.map { it.key }

    override suspend fun deleteAll() {
        rows.clear()
    }
}

private class FakeGenreDao : ArtistGenreDao {
    val rows = linkedMapOf<String, ArtistGenreEntity>()

    override suspend fun upsert(entity: ArtistGenreEntity) {
        rows[entity.artist] = entity
    }

    override fun observeAll(): Flow<List<ArtistGenreEntity>> = flow { emit(rows.values.toList()) }

    override suspend fun knownArtists(): List<String> = rows.keys.toList()

    override suspend fun deleteAll() {
        rows.clear()
    }
}

/** Risposte per artista: lista = trovato, lista vuota = nessun genere, assente = errore di rete (null). */
private class FakeGenreSource(private val answers: Map<String, List<String>>) : GenreSource {
    val requested = mutableListOf<String>()

    override suspend fun fetchGenres(artist: String): List<String>? {
        requested.add(artist)
        return answers[artist]
    }
}

class RepositoryTest {
    private lateinit var playDao: FakePlayDao
    private lateinit var genreDao: FakeGenreDao

    @Before
    fun setUp() {
        playDao = FakePlayDao()
        genreDao = FakeGenreDao()
    }

    private fun repo(source: GenreSource = FakeGenreSource(emptyMap())) = MusicRepository(playDao, genreDao, source)

    private fun entry(ts: String, artist: String, track: String, ms: Long = 60_000) =
        """{"ts":"$ts","ms_played":$ms,"master_metadata_track_name":"$track","master_metadata_album_artist_name":"$artist"}"""

    private fun file(name: String, vararg entries: String) = HistoryFile(name, "[" + entries.joinToString(",") + "]")

    @org.junit.Test
    fun importInsertsAndReportsCounts() = runTest {
        val f = file(
            "a.json",
            entry("2021-01-01T10:00:00Z", "A", "t1"),
            entry("2021-01-01T10:05:00Z", "B", "t2"),
            """{"ts":"2021-01-01T10:10:00Z","ms_played":1,"master_metadata_track_name":null,"master_metadata_album_artist_name":null}"""
        )
        val r = repo().importFiles(listOf(f))
        assertEquals(1, r.filesRead)
        assertEquals(2, r.entriesParsed)
        assertEquals(2, r.inserted)
        assertEquals(0, r.duplicates)
        assertEquals(1, r.ignoredEntries)
        assertTrue(r.errors.isEmpty())
        assertEquals(2, playDao.rows.size)
    }

    @org.junit.Test
    fun importingTheSameFileTwiceInsertsNothingNew() = runTest {
        val f = file("a.json", entry("2021-01-01T10:00:00Z", "A", "t1"), entry("2021-01-01T10:05:00Z", "B", "t2"))
        val repository = repo()
        repository.importFiles(listOf(f))
        val second = repository.importFiles(listOf(f))
        assertEquals(0, second.inserted)
        assertEquals(2, second.duplicates)
        assertEquals(2, playDao.rows.size)
    }

    @org.junit.Test
    fun overlappingFilesOnlyAddTheNewRows() = runTest {
        val repository = repo()
        repository.importFiles(listOf(file("1.json", entry("2021-01-01T10:00:00Z", "A", "t1"))))
        val r = repository.importFiles(
            listOf(file("2.json", entry("2021-01-01T10:00:00Z", "A", "t1"), entry("2021-01-02T10:00:00Z", "A", "t1")))
        )
        assertEquals(1, r.inserted)
        assertEquals(1, r.duplicates)
    }

    @org.junit.Test
    fun invalidFileDoesNotBlockTheOthers() = runTest {
        val good = file("good.json", entry("2021-01-01T10:00:00Z", "A", "t1"))
        val bad = HistoryFile("bad.json", "questo non è json")
        val r = repo().importFiles(listOf(bad, good))
        assertEquals(1, r.filesRead)
        assertEquals(1, r.inserted)
        assertEquals(1, r.errors.size)
        assertTrue(r.errors.single().startsWith("bad.json"))
    }

    @org.junit.Test
    fun largeImportIsInsertedInChunks() = runTest {
        val entries = (0 until 1200).map { entry("2021-01-01T10:00:00Z", "A", "track$it") }
        val r = repo().importFiles(listOf(file("big.json", *entries.toTypedArray())))
        assertEquals(1200, r.inserted)
        assertEquals(1200, playDao.rows.size)
    }

    @org.junit.Test
    fun observePlaysMapsEntitiesToDomain() = runTest {
        val repository = repo()
        repository.importFiles(listOf(file("a.json", entry("2021-01-01T10:00:00Z", "A", "t1", ms = 123_000))))
        val plays = repository.observePlays().first()
        assertEquals(1, plays.size)
        assertEquals("A", plays.single().artist)
        assertEquals(123_000L, plays.single().msPlayed)
    }

    @org.junit.Test
    fun genresAreFetchedOnceAndCached() = runTest {
        val source = FakeGenreSource(mapOf("Big" to listOf("rock", "pop"), "Small" to emptyList()))
        val repository = repo(source)
        repository.importFiles(
            listOf(
                file(
                    "a.json",
                    entry("2021-01-01T10:00:00Z", "Small", "s", ms = 60_000),
                    entry("2021-01-01T11:00:00Z", "Big", "b", ms = 600_000)
                )
            )
        )
        val first = repository.enrichGenres()
        assertEquals(listOf("Big", "Small"), source.requested) // dai più ascoltati
        assertEquals(2, first.processed)
        assertEquals(1, first.withGenres)
        assertEquals(1, first.notFound)

        val second = repository.enrichGenres()
        assertEquals(0, second.processed)
        assertEquals(2, source.requested.size) // nessuna nuova richiesta

        val genres = repository.observeGenres().first()
        assertEquals(listOf("rock", "pop"), genres["Big"])
        assertEquals(emptyList<String>(), genres["Small"])
    }

    @org.junit.Test
    fun networkFailuresAreNotCachedAndCanBeRetried() = runTest {
        val repository = repo(FakeGenreSource(emptyMap())) // tutte le risposte = errore
        repository.importFiles(listOf(file("a.json", entry("2021-01-01T10:00:00Z", "A", "t"))))
        val r = repository.enrichGenres()
        assertEquals(1, r.failed)
        assertTrue(genreDao.rows.isEmpty())

        val retrySource = FakeGenreSource(mapOf("A" to listOf("jazz")))
        val retry = MusicRepository(playDao, genreDao, retrySource).enrichGenres()
        assertEquals(1, retry.withGenres)
        assertEquals("jazz", genreDao.rows["A"]!!.genres)
    }

    @org.junit.Test
    fun enrichmentStopsAfterTooManyConsecutiveFailures() = runTest {
        val source = FakeGenreSource(emptyMap())
        val repository = repo(source)
        val entries = (1..20).map { entry("2021-01-01T10:%02d:00Z".format(it), "Artist$it", "t") }
        repository.importFiles(listOf(file("a.json", *entries.toTypedArray())))
        val r = repository.enrichGenres()
        assertTrue(r.stoppedEarly)
        assertEquals(MusicRepository.MAX_CONSECUTIVE_FAILURES, source.requested.size)
    }

    @org.junit.Test
    fun aSuccessResetsTheConsecutiveFailureCounter() = runTest {
        // 4 errori, 1 successo, 4 errori: non deve interrompersi (il limite è 5 di fila).
        val answers = mapOf("Artist5" to listOf("rock"))
        val source = FakeGenreSource(answers)
        val repository = repo(source)
        val entries = (1..9).map { entry("2021-01-01T10:%02d:00Z".format(it), "Artist$it", "t", ms = 100_000L - it) }
        repository.importFiles(listOf(file("a.json", *entries.toTypedArray())))
        val r = repository.enrichGenres()
        assertEquals(false, r.stoppedEarly)
        assertEquals(9, r.processed)
        assertEquals(8, r.failed)
    }

    @org.junit.Test
    fun progressIsReportedForEveryProcessedArtist() = runTest {
        val source = FakeGenreSource(mapOf("A" to listOf("x"), "B" to listOf("y")))
        val repository = repo(source)
        repository.importFiles(
            listOf(file("a.json", entry("2021-01-01T10:00:00Z", "A", "t"), entry("2021-01-01T10:01:00Z", "B", "t")))
        )
        val seen = mutableListOf<Pair<Int, Int>>()
        repository.enrichGenres { done, total -> seen.add(done to total) }
        assertEquals(listOf(1 to 2, 2 to 2), seen)
    }

    @org.junit.Test
    fun clearAllRemovesPlaysAndGenres() = runTest {
        val repository = repo(FakeGenreSource(mapOf("A" to listOf("rock"))))
        repository.importFiles(listOf(file("a.json", entry("2021-01-01T10:00:00Z", "A", "t"))))
        repository.enrichGenres()
        repository.clearAll()
        assertTrue(playDao.rows.isEmpty())
        assertTrue(genreDao.rows.isEmpty())
    }
}
