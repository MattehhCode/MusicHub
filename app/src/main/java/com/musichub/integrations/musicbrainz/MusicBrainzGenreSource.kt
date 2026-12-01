package com.musichub.integrations.musicbrainz

import com.musichub.data.repository.GenreSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Recupera i generi (tag della community) da MusicBrainz, gratis e senza account.
 * Rispetta il limite di 1 richiesta al secondo e invia uno User-Agent identificativo, come richiesto.
 */
class MusicBrainzGenreSource(private val userAgent: String) : GenreSource {
    private val mutex = Mutex()
    private var lastRequestAt = 0L

    override suspend fun fetchGenres(artist: String): List<String>? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val wait = lastRequestAt + MIN_INTERVAL_MS - System.currentTimeMillis()
            if (wait > 0) delay(wait)
            try {
                request(artist)
            } finally {
                lastRequestAt = System.currentTimeMillis()
            }
        }
    }

    private fun request(artist: String): List<String>? {
        return try {
            val query = URLEncoder.encode("artist:\"${escapeQuery(artist)}\"", "UTF-8")
            val conn = URL("https://musicbrainz.org/ws/2/artist/?query=$query&limit=5&fmt=json")
                .openConnection() as HttpURLConnection
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("User-Agent", userAgent)
            conn.setRequestProperty("Accept", "application/json")
            try {
                if (conn.responseCode != 200) {
                    null
                } else {
                    parseGenres(conn.inputStream.bufferedReader().use { it.readText() }, artist)
                }
            } finally {
                conn.disconnect()
            }
        } catch (e: IOException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    companion object {
        private const val MIN_INTERVAL_MS = 1_100L
        private const val MAX_GENRES = 3

        fun escapeQuery(s: String): String = s.replace("\\", "\\\\").replace("\"", "\\\"")

        /**
         * Sceglie l'artista con lo stesso nome (punteggio >= 90) e ne restituisce i tag più votati.
         * Lista vuota se non c'è un artista corrispondente o non ha tag.
         */
        fun parseGenres(json: String, artist: String): List<String> {
            val artists = (Json.parseToJsonElement(json) as? JsonObject)?.get("artists") as? JsonArray
                ?: return emptyList()
            val match = artists.firstNotNullOfOrNull { el ->
                val o = el as? JsonObject
                val name = (o?.get("name") as? JsonPrimitive)?.contentOrNull
                val score = (o?.get("score") as? JsonPrimitive)?.longOrNull ?: 0L
                if (o != null && name != null && name.equals(artist, ignoreCase = true) && score >= 90L) o else null
            } ?: return emptyList()

            val genres = (match["genres"] as? JsonArray).orEmpty()
            val source = if (genres.isNotEmpty()) genres else (match["tags"] as? JsonArray).orEmpty()
            return source.mapNotNull { t ->
                val o = t as? JsonObject ?: return@mapNotNull null
                val name = (o["name"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
                val count = (o["count"] as? JsonPrimitive)?.longOrNull ?: 1L
                if (count <= 0L) null else name.trim().lowercase() to count
            }
                .sortedByDescending { it.second }
                .map { it.first }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(MAX_GENRES)
        }
    }
}
