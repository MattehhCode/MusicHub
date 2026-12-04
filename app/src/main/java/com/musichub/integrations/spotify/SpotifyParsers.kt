package com.musichub.integrations.spotify

import com.musichub.domain.model.Play
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.format.DateTimeParseException

data class SpotifyTrack(val artist: String, val title: String, val album: String?, val durationMs: Long)

data class SpotifyPlaylist(val id: String, val name: String, val tracks: List<SpotifyTrack>)

data class SpotifyLibrary(
    val saved: List<SpotifyTrack> = emptyList(),
    val playlists: List<SpotifyPlaylist> = emptyList()
)

/** Una pagina di risultati: gli elementi e l'URL della successiva (null se è l'ultima). */
data class Page<T>(val items: List<T>, val next: String?)

object SpotifyParsers {

    fun savedTracks(json: String): Page<SpotifyTrack> = page(json) { track(it.obj("track")) }

    /** Dal 2026 il campo si chiama "item"; "track" è il nome precedente. */
    fun playlistItems(json: String): Page<SpotifyTrack> =
        page(json) { track(it.obj("item") ?: it.obj("track")) }

    fun playlists(json: String): Page<Pair<String, String>> = page(json) {
        val id = it.text("id") ?: return@page null
        id to (it.text("name") ?: "Senza nome")
    }

    /** L'API non dice per quanto si è ascoltato: si usa la durata del brano come stima. */
    fun recentlyPlayed(json: String): List<Play> = page(json) {
        val t = track(it.obj("track")) ?: return@page null
        val at = try {
            Instant.parse(it.text("played_at") ?: return@page null).toEpochMilli()
        } catch (e: DateTimeParseException) {
            return@page null
        }
        Play(at, t.artist, t.title, t.album, t.durationMs, null)
    }.items

    fun encodeLibrary(library: SpotifyLibrary): String = buildJsonObject {
        put("saved", encodeTracks(library.saved))
        put("playlists", buildJsonArray {
            library.playlists.forEach { p ->
                add(buildJsonObject {
                    put("id", p.id)
                    put("name", p.name)
                    put("tracks", encodeTracks(p.tracks))
                })
            }
        })
    }.toString()

    fun decodeLibrary(json: String): SpotifyLibrary {
        val root = parse(json)
        return SpotifyLibrary(
            saved = decodeTracks(root["saved"]),
            playlists = (root["playlists"] as? JsonArray).orEmpty().mapNotNull {
                val o = it as? JsonObject ?: return@mapNotNull null
                SpotifyPlaylist(o.text("id") ?: return@mapNotNull null, o.text("name").orEmpty(), decodeTracks(o["tracks"]))
            }
        )
    }

    private fun encodeTracks(tracks: List<SpotifyTrack>) = buildJsonArray {
        tracks.forEach { t ->
            add(buildJsonObject {
                put("artist", t.artist)
                put("title", t.title)
                put("album", t.album)
                put("ms", t.durationMs)
            })
        }
    }

    private fun decodeTracks(element: JsonElement?): List<SpotifyTrack> =
        (element as? JsonArray).orEmpty().mapNotNull {
            val o = it as? JsonObject ?: return@mapNotNull null
            SpotifyTrack(
                o.text("artist") ?: return@mapNotNull null,
                o.text("title") ?: return@mapNotNull null,
                o.text("album"),
                o.long("ms") ?: 0L
            )
        }

    fun parse(json: String): JsonObject =
        Json.parseToJsonElement(json) as? JsonObject
            ?: throw IllegalArgumentException("Risposta Spotify non valida")

    private fun <T : Any> page(json: String, map: (JsonObject) -> T?): Page<T> {
        val root = parse(json)
        val items = (root["items"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(map) }
        return Page(items, root.text("next"))
    }

    /** Restituisce null per podcast, elementi rimossi o incompleti. */
    private fun track(o: JsonObject?): SpotifyTrack? {
        if (o == null) return null
        if (o.text("type").let { it != null && it != "track" }) return null
        val title = o.text("name") ?: return null
        val artist = ((o["artists"] as? JsonArray)?.firstOrNull() as? JsonObject)?.text("name") ?: return null
        return SpotifyTrack(artist, title, o.obj("album")?.text("name"), o.long("duration_ms") ?: 0L)
    }

    private fun JsonObject.obj(key: String) = this[key] as? JsonObject
    fun JsonObject.text(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() }
    fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull
}
