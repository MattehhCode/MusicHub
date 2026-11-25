package com.musichub

import com.musichub.integrations.musicbrainz.MusicBrainzGenreSource
import com.musichub.integrations.youtube.YouTubeSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

class IntegrationParsersTest {

    // ---- MusicBrainz ----

    private val musicBrainz = """
        {"created":"2024-01-01","count":2,"artists":[
          {"id":"1","score":100,"name":"Coldplay","tags":[
            {"count":1,"name":"Alternative Rock"},{"count":8,"name":"britpop"},{"count":3,"name":"pop rock"},
            {"count":0,"name":"ignored"},{"count":-2,"name":"downvoted"}]},
          {"id":"2","score":70,"name":"Cold Play Tribute","tags":[{"count":5,"name":"tribute"}]}
        ]}
    """.trimIndent()

    @org.junit.Test
    fun musicBrainzPicksTopThreePositiveTagsOfTheExactArtist() {
        assertEquals(
            listOf("britpop", "pop rock", "alternative rock"),
            MusicBrainzGenreSource.parseGenres(musicBrainz, "Coldplay")
        )
    }

    @org.junit.Test
    fun musicBrainzMatchIsCaseInsensitive() {
        assertEquals(3, MusicBrainzGenreSource.parseGenres(musicBrainz, "COLDPLAY").size)
    }

    @org.junit.Test
    fun musicBrainzIgnoresLowScoreOrDifferentNames() {
        assertTrue(MusicBrainzGenreSource.parseGenres(musicBrainz, "Cold Play Tribute").isEmpty())
        assertTrue(MusicBrainzGenreSource.parseGenres(musicBrainz, "Altro artista").isEmpty())
    }

    @org.junit.Test
    fun musicBrainzPrefersGenresOverTagsWhenPresent() {
        val json = """{"artists":[{"score":100,"name":"X","genres":[{"count":2,"name":"Jazz"}],"tags":[{"count":9,"name":"seen live"}]}]}"""
        assertEquals(listOf("jazz"), MusicBrainzGenreSource.parseGenres(json, "X"))
    }

    @org.junit.Test
    fun musicBrainzHandlesMissingTagsAndEmptyResults() {
        assertTrue(MusicBrainzGenreSource.parseGenres("""{"artists":[{"score":100,"name":"X"}]}""", "X").isEmpty())
        assertTrue(MusicBrainzGenreSource.parseGenres("""{"artists":[]}""", "X").isEmpty())
        assertTrue(MusicBrainzGenreSource.parseGenres("""{}""", "X").isEmpty())
    }

    @org.junit.Test
    fun musicBrainzQueryEscapesQuotesAndBackslashes() {
        assertEquals("""AC\\DC \"Live\"""", MusicBrainzGenreSource.escapeQuery("""AC\DC "Live""""))
    }

    // ---- YouTube ----

    private val youTube = """
        {"items":[
          {"id":{"kind":"youtube#video","videoId":"abc123"},
           "snippet":{"title":"Song &amp; Dance &#39;24 &quot;Live&quot;","channelTitle":"Artist - Topic"}},
          {"id":{"kind":"youtube#channel","channelId":"zzz"},"snippet":{"title":"Un canale"}},
          {"id":{"videoId":"def456"},"snippet":{"title":"Altro brano"}}
        ]}
    """.trimIndent()

    @org.junit.Test
    fun youTubeParsesVideosAndUnescapesHtml() {
        val videos = YouTubeSearch.parseResponse(youTube)
        assertEquals(listOf("abc123", "def456"), videos.map { it.videoId })
        assertEquals("Song & Dance '24 \"Live\"", videos.first().title)
        assertEquals("Artist - Topic", videos.first().channel)
        assertEquals("", videos.last().channel)
    }

    @org.junit.Test
    fun youTubeEmptyOrUnexpectedResponsesGiveNoResults() {
        assertTrue(YouTubeSearch.parseResponse("""{"items":[]}""").isEmpty())
        assertTrue(YouTubeSearch.parseResponse("""{"kind":"x"}""").isEmpty())
    }

    @org.junit.Test
    fun youTubeErrorMessageIsExtracted() {
        val body = """{"error":{"code":403,"message":"quotaExceeded"}}"""
        assertEquals("YouTube (HTTP 403): quotaExceeded", YouTubeSearch.parseError(403, body))
        assertEquals("YouTube (HTTP 500): errore sconosciuto", YouTubeSearch.parseError(500, "non json"))
    }

    @org.junit.Test
    fun htmlUnescapeDoesNotDoubleDecodeAmpersands() {
        assertEquals("&quot;", YouTubeSearch.unescapeHtml("&amp;quot;"))
    }
}
