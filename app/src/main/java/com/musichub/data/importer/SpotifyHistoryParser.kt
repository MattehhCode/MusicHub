package com.musichub.data.importer

import com.musichub.domain.model.Play
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

class InvalidHistoryFormatException(message: String) : Exception(message)

data class ParsedHistory(val plays: List<Play>, val ignored: Int)

/**
 * Legge i file JSON dell'export di Spotify. Formati supportati:
 *  - "Extended streaming history" (Streaming_History_Audio_*.json): ts, ms_played, master_metadata_*, skipped...
 *  - "Account data" (StreamingHistory_music_*.json): endTime, artistName, trackName, msPlayed.
 * Podcast, audiolibri e righe incomplete vengono ignorati e contati in [ParsedHistory.ignored].
 */
object SpotifyHistoryParser {
    private val SIMPLE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    fun parse(json: String): ParsedHistory {
        val root = try {
            Json.parseToJsonElement(json.removePrefix("﻿"))
        } catch (e: IllegalArgumentException) {
            throw InvalidHistoryFormatException("JSON non valido")
        }
        val array = root as? JsonArray
            ?: throw InvalidHistoryFormatException("il file non contiene una lista di ascolti")
        if (array.isNotEmpty() && !looksLikeHistory(array)) {
            throw InvalidHistoryFormatException("formato della cronologia non riconosciuto")
        }

        val plays = ArrayList<Play>(array.size)
        var ignored = 0
        for (element in array) {
            val play = (element as? JsonObject)?.let { parseEntry(it) }
            if (play == null) ignored++ else plays.add(play)
        }
        return ParsedHistory(plays, ignored)
    }

    private fun looksLikeHistory(array: JsonArray): Boolean {
        val first = array.firstOrNull() as? JsonObject ?: return false
        return first.containsKey("ts") || first.containsKey("endTime")
    }

    private fun parseEntry(o: JsonObject): Play? = when {
        o.containsKey("ts") -> parseExtended(o)
        o.containsKey("endTime") -> parseSimple(o)
        else -> null
    }

    private fun parseExtended(o: JsonObject): Play? {
        val artist = o.text("master_metadata_album_artist_name") ?: return null
        val track = o.text("master_metadata_track_name") ?: return null
        val ms = o.number("ms_played") ?: return null
        if (ms < 0) return null
        val ts = o.text("ts") ?: return null
        val at = try {
            Instant.parse(ts).toEpochMilli()
        } catch (e: DateTimeParseException) {
            return null
        }
        return Play(at, artist, track, o.text("master_metadata_album_album_name"), ms, o.bool("skipped"))
    }

    private fun parseSimple(o: JsonObject): Play? {
        val artist = o.text("artistName") ?: return null
        val track = o.text("trackName") ?: return null
        val ms = o.number("msPlayed") ?: return null
        if (ms < 0) return null
        val end = o.text("endTime") ?: return null
        val at = try {
            LocalDateTime.parse(end, SIMPLE_TIME).toInstant(ZoneOffset.UTC).toEpochMilli()
        } catch (e: DateTimeParseException) {
            return null
        }
        return Play(at, artist, track, null, ms, null)
    }

    private fun JsonObject.text(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

    private fun JsonObject.number(key: String): Long? =
        (this[key] as? JsonPrimitive)?.let { it.longOrNull ?: it.doubleOrNull?.toLong() }

    private fun JsonObject.bool(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.booleanOrNull
}
