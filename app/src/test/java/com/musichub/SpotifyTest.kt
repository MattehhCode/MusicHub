package com.musichub

import com.musichub.integrations.spotify.Pkce
import com.musichub.integrations.spotify.SpotifyLibrary
import com.musichub.integrations.spotify.SpotifyParsers
import com.musichub.integrations.spotify.SpotifyPlaylist
import com.musichub.integrations.spotify.SpotifyTrack
import org.junit.Assert.assertEquals
import org.junit.Test

class SpotifyTest {
    private val track = """{"type":"track","name":"T","duration_ms":1000,"artists":[{"name":"A"}],"album":{"name":"Al"}}"""

    @Test
    fun pkceChallengeMatchesRfc7636Example() {
        assertEquals(
            "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
            Pkce.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk")
        )
    }

    @Test
    fun parsesPlaylistItemsAndSkipsEpisodes() {
        val page = SpotifyParsers.playlistItems(
            """{"items":[{"item":$track},{"item":{"type":"episode","name":"E"}},{"item":null}],"next":null}"""
        )
        assertEquals(listOf(SpotifyTrack("A", "T", "Al", 1000)), page.items)
        assertEquals(null, page.next)
    }

    @Test
    fun parsesRecentlyPlayed() {
        val plays = SpotifyParsers.recentlyPlayed("""{"items":[{"played_at":"2026-01-01T10:00:00.123Z","track":$track}]}""")
        assertEquals(1000L, plays.single().msPlayed)
    }

    @Test
    fun libraryRoundTrip() {
        val t = SpotifyTrack("A", "T", null, 5)
        val library = SpotifyLibrary(listOf(t), listOf(SpotifyPlaylist("1", "P", listOf(t))))
        assertEquals(library, SpotifyParsers.decodeLibrary(SpotifyParsers.encodeLibrary(library)))
    }
}
