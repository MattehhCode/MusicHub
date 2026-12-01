package com.musichub.integrations.youtube

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class YouTubeVideo(val videoId: String, val title: String, val channel: String)

class MissingApiKeyException :
    Exception("Imposta la chiave API di YouTube nelle Impostazioni per cercare e riprodurre brani.")

/**
 * Ricerca video tramite la YouTube Data API v3 (serve una chiave API gratuita dell'utente).
 * La riproduzione avviene solo col player incorporato ufficiale, quindi rispetta i termini di YouTube.
 * Ogni ricerca consuma 100 unità della quota giornaliera (10.000 di default).
 */
class YouTubeSearch(private val apiKeyProvider: () -> String) {

    suspend fun search(query: String, maxResults: Int = 15): Result<List<YouTubeVideo>> =
        withContext(Dispatchers.IO) {
            val key = apiKeyProvider().trim()
            if (key.isEmpty()) return@withContext Result.failure(MissingApiKeyException())
            if (query.isBlank()) return@withContext Result.success(emptyList())
            try {
                val url = URL(
                    "https://www.googleapis.com/youtube/v3/search?part=snippet&type=video" +
                        "&videoCategoryId=10&videoEmbeddable=true&maxResults=$maxResults" +
                        "&q=${URLEncoder.encode(query, "UTF-8")}&key=${URLEncoder.encode(key, "UTF-8")}"
                )
                val conn = url.openConnection() as HttpURLConnection
                conn.connectTimeout = 10_000
                conn.readTimeout = 15_000
                try {
                    val code = conn.responseCode
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    if (code in 200..299) {
                        Result.success(parseResponse(body))
                    } else {
                        Result.failure(IOException(parseError(code, body)))
                    }
                } finally {
                    conn.disconnect()
                }
            } catch (e: IOException) {
                Result.failure(e)
            } catch (e: IllegalArgumentException) {
                Result.failure(e)
            }
        }

    companion object {
        fun parseResponse(json: String): List<YouTubeVideo> {
            val items = (Json.parseToJsonElement(json) as? JsonObject)?.get("items") as? JsonArray
                ?: return emptyList()
            return items.mapNotNull { item ->
                val obj = item as? JsonObject ?: return@mapNotNull null
                val id = ((obj["id"] as? JsonObject)?.get("videoId") as? JsonPrimitive)?.contentOrNull
                    ?: return@mapNotNull null
                val snippet = obj["snippet"] as? JsonObject
                val title = (snippet?.get("title") as? JsonPrimitive)?.contentOrNull
                    ?: return@mapNotNull null
                val channel = (snippet?.get("channelTitle") as? JsonPrimitive)?.contentOrNull.orEmpty()
                YouTubeVideo(id, unescapeHtml(title), unescapeHtml(channel))
            }
        }

        fun parseError(code: Int, body: String): String {
            val message = try {
                val error = (Json.parseToJsonElement(body) as? JsonObject)?.get("error") as? JsonObject
                (error?.get("message") as? JsonPrimitive)?.contentOrNull
            } catch (e: IllegalArgumentException) {
                null
            }
            return "YouTube (HTTP $code): ${message ?: "errore sconosciuto"}"
        }

        fun unescapeHtml(s: String): String = s
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
    }
}
