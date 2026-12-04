package com.musichub.data.repository

import android.content.Context
import com.musichub.data.database.PlayDao
import com.musichub.data.database.toEntity
import com.musichub.integrations.spotify.Page
import com.musichub.integrations.spotify.SpotifyClient
import com.musichub.integrations.spotify.SpotifyException
import com.musichub.integrations.spotify.SpotifyLibrary
import com.musichub.integrations.spotify.SpotifyParsers
import com.musichub.integrations.spotify.SpotifyPlaylist
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

data class SyncResult(val library: SpotifyLibrary, val newPlays: Int, val skippedPlaylists: Int)

class SpotifyRepository(context: Context, private val client: SpotifyClient, private val playDao: PlayDao) {
    private val file = File(context.filesDir, "spotify_library.json")

    suspend fun loadLibrary(): SpotifyLibrary = withContext(Dispatchers.IO) {
        try {
            if (file.exists()) SpotifyParsers.decodeLibrary(file.readText()) else SpotifyLibrary()
        } catch (e: IllegalArgumentException) {
            SpotifyLibrary()
        }
    }

    suspend fun sync(): SyncResult {
        val saved = all("/me/tracks?limit=50", SpotifyParsers::savedTracks)
        var skipped = 0
        val playlists = all("/me/playlists?limit=50", SpotifyParsers::playlists).mapNotNull { (id, name) ->
            try {
                SpotifyPlaylist(id, name, all("/playlists/$id/items?limit=50", SpotifyParsers::playlistItems))
            } catch (e: SpotifyException) {
                // Le playlist di altri utenti non sono leggibili: si saltano.
                skipped++
                null
            }
        }
        val library = SpotifyLibrary(saved, playlists)
        withContext(Dispatchers.IO) { file.writeText(SpotifyParsers.encodeLibrary(library)) }

        // Solo gli ascolti più recenti di quelli già presenti, per non duplicare la cronologia importata.
        val latest = playDao.observeRecent(1).first().firstOrNull()?.playedAtMillis ?: 0L
        val recent = SpotifyParsers.recentlyPlayed(client.get("/me/player/recently-played?limit=50"))
            .filter { it.playedAtMillis > latest + 1000 }
        val inserted = playDao.insertAll(recent.map { it.toEntity() }).count { it != -1L }
        return SyncResult(library, inserted, skipped)
    }

    fun clear() {
        file.delete()
    }

    private suspend fun <T> all(first: String, parse: (String) -> Page<T>): List<T> {
        val out = ArrayList<T>()
        var url: String? = first
        while (url != null) {
            val page = parse(client.get(url))
            out.addAll(page.items)
            url = page.next
        }
        return out
    }
}
