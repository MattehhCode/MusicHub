package com.musichub

import com.musichub.data.importer.HistoryFileReader
import com.musichub.data.importer.InvalidHistoryFormatException
import com.musichub.data.importer.SpotifyHistoryParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ImporterTest {

    private val extended = """
        [
          {"ts":"2021-03-04T18:22:11Z","platform":"android","ms_played":215000,
           "master_metadata_track_name":"Song A","master_metadata_album_artist_name":"Artist 1",
           "master_metadata_album_album_name":"Album X","spotify_track_uri":"spotify:track:1",
           "skipped":false},
          {"ts":"2021-03-04T18:30:00Z","ms_played":5000,"master_metadata_track_name":null,
           "master_metadata_album_artist_name":null,"episode_name":"Episode","skipped":null}
        ]
    """.trimIndent()

    @org.junit.Test
    fun parsesExtendedStreamingHistoryAndIgnoresPodcasts() {
        val result = SpotifyHistoryParser.parse(extended)
        assertEquals(1, result.plays.size)
        assertEquals(1, result.ignored)
        val p = result.plays.single()
        assertEquals("Artist 1", p.artist)
        assertEquals("Song A", p.track)
        assertEquals("Album X", p.album)
        assertEquals(215_000L, p.msPlayed)
        assertEquals(false, p.skipped)
        assertEquals(Instant.parse("2021-03-04T18:22:11Z").toEpochMilli(), p.playedAtMillis)
    }

    @org.junit.Test
    fun parsesSimpleAccountDataFormat() {
        val json = """[{"endTime":"2021-03-04 18:22","artistName":"Artist 1","trackName":"Song A","msPlayed":215000}]"""
        val p = SpotifyHistoryParser.parse(json).plays.single()
        assertEquals("Artist 1", p.artist)
        assertNull(p.album)
        assertNull(p.skipped)
        assertEquals(Instant.parse("2021-03-04T18:22:00Z").toEpochMilli(), p.playedAtMillis)
    }

    @org.junit.Test
    fun emptyArrayIsValidAndEmpty() {
        val result = SpotifyHistoryParser.parse("[]")
        assertTrue(result.plays.isEmpty())
        assertEquals(0, result.ignored)
    }

    @org.junit.Test
    fun malformedJsonIsRejected() {
        try {
            SpotifyHistoryParser.parse("{ not json")
            fail("attesa InvalidHistoryFormatException")
        } catch (e: InvalidHistoryFormatException) {
            // ok
        }
    }

    @org.junit.Test
    fun jsonThatIsNotAnArrayIsRejected() {
        try {
            SpotifyHistoryParser.parse("""{"ts":"2021-03-04T18:22:11Z"}""")
            fail("attesa InvalidHistoryFormatException")
        } catch (e: InvalidHistoryFormatException) {
            // ok
        }
    }

    @org.junit.Test
    fun arrayOfUnrelatedObjectsIsRejected() {
        try {
            SpotifyHistoryParser.parse("""[{"foo":1},{"bar":2}]""")
            fail("attesa InvalidHistoryFormatException")
        } catch (e: InvalidHistoryFormatException) {
            // ok
        }
    }

    @org.junit.Test
    fun entriesWithBadTimestampOrNegativeDurationAreIgnored() {
        val json = """
            [
              {"ts":"ieri","ms_played":1000,"master_metadata_track_name":"T","master_metadata_album_artist_name":"A"},
              {"ts":"2021-03-04T18:22:11Z","ms_played":-5,"master_metadata_track_name":"T","master_metadata_album_artist_name":"A"},
              {"ts":"2021-03-04T18:22:11Z","master_metadata_track_name":"T","master_metadata_album_artist_name":"A"},
              {"ts":"2021-03-04T18:22:11Z","ms_played":1000,"master_metadata_track_name":"  ","master_metadata_album_artist_name":"A"},
              "stringa",
              {"ts":"2021-03-04T18:22:11Z","ms_played":1000,"master_metadata_track_name":"Ok","master_metadata_album_artist_name":"A"}
            ]
        """.trimIndent()
        val result = SpotifyHistoryParser.parse(json)
        assertEquals(listOf("Ok"), result.plays.map { it.track })
        assertEquals(5, result.ignored)
    }

    @org.junit.Test
    fun msPlayedGivenAsDecimalIsAccepted() {
        val json = """[{"ts":"2021-03-04T18:22:11Z","ms_played":1500.0,"master_metadata_track_name":"T","master_metadata_album_artist_name":"A"}]"""
        assertEquals(1500L, SpotifyHistoryParser.parse(json).plays.single().msPlayed)
    }

    @org.junit.Test
    fun utf8BomAndUnicodeAreHandled() {
        val json = "﻿" + """[{"ts":"2021-03-04T18:22:11Z","ms_played":1000,"master_metadata_track_name":"Così","master_metadata_album_artist_name":"Björk"}]"""
        val p = SpotifyHistoryParser.parse(json).plays.single()
        assertEquals("Così", p.track)
        assertEquals("Björk", p.artist)
    }

    // ---- HistoryFileReader ----

    private fun zipOf(vararg entries: Pair<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, content) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @org.junit.Test
    fun historyFileNamesAreFilteredCorrectly() {
        assertTrue(HistoryFileReader.isHistoryFileName("Spotify Extended Streaming History/Streaming_History_Audio_2019-2021_0.json"))
        assertTrue(HistoryFileReader.isHistoryFileName("MyData/StreamingHistory_music_0.json"))
        assertTrue(HistoryFileReader.isHistoryFileName("StreamingHistory0.json"))
        assertFalse(HistoryFileReader.isHistoryFileName("MyData/StreamingHistory_podcast_0.json"))
        assertFalse(HistoryFileReader.isHistoryFileName("Streaming_History_Video_2020.json"))
        assertFalse(HistoryFileReader.isHistoryFileName("MyData/Playlist1.json"))
        assertFalse(HistoryFileReader.isHistoryFileName("MyData/StreamingHistory_music_0.txt"))
    }

    @org.junit.Test
    fun zipIsDetectedAndOnlyHistoryFilesAreExtracted() {
        val bytes = zipOf(
            "Spotify Extended Streaming History/Streaming_History_Audio_2021_0.json" to extended,
            "Spotify Extended Streaming History/ReadMeFirst_ExtendedStreamingHistory.pdf" to "pdf",
            "Spotify Account Data/Playlist1.json" to "[]",
            "Spotify Account Data/StreamingHistory_podcast_0.json" to "[]"
        )
        val files = HistoryFileReader.read("my_spotify_data.zip", ByteArrayInputStream(bytes))
        assertEquals(1, files.size)
        assertTrue(files.single().name.endsWith("Streaming_History_Audio_2021_0.json"))
        assertEquals(1, SpotifyHistoryParser.parse(files.single().text).plays.size)
    }

    @org.junit.Test
    fun plainJsonIsReadAsIsWithoutNameFiltering() {
        val files = HistoryFileReader.read("rinominato.json", ByteArrayInputStream(extended.toByteArray()))
        assertEquals(1, files.size)
        assertEquals("rinominato.json", files.single().name)
        assertEquals(extended, files.single().text)
    }

    @org.junit.Test
    fun zipWithoutHistoryYieldsNoFiles() {
        val bytes = zipOf("Other/readme.txt" to "ciao")
        assertTrue(HistoryFileReader.read("x.zip", ByteArrayInputStream(bytes)).isEmpty())
    }

    @org.junit.Test
    fun emptyInputDoesNotCrash() {
        val files = HistoryFileReader.read("vuoto.json", ByteArrayInputStream(ByteArray(0)))
        assertEquals(1, files.size)
        assertEquals("", files.single().text)
    }
}
