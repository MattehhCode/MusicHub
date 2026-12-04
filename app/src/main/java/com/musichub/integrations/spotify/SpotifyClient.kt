package com.musichub.integrations.spotify

import android.content.Context
import com.musichub.integrations.spotify.SpotifyParsers.long
import com.musichub.integrations.spotify.SpotifyParsers.text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class SpotifyException(message: String) : IOException(message)

/** Login (PKCE), rinnovo del token e chiamate alla Web API. I token restano solo sul telefono. */
class SpotifyClient(context: Context) {
    private val prefs = context.getSharedPreferences("musichub_spotify", Context.MODE_PRIVATE)

    var clientId: String
        get() = prefs.getString("client_id", "") ?: ""
        set(value) = prefs.edit().putString("client_id", value.trim()).apply()

    val isConnected: Boolean get() = prefs.getString("refresh", null) != null

    /** URL da aprire nel browser per autorizzare l'app. */
    fun startLogin(): String {
        val verifier = Pkce.randomString()
        val state = Pkce.randomString(16)
        prefs.edit().putString("verifier", verifier).putString("state", state).apply()
        return "https://accounts.spotify.com/authorize?" + form(
            "client_id" to clientId,
            "response_type" to "code",
            "redirect_uri" to REDIRECT_URI,
            "scope" to SCOPES,
            "state" to state,
            "code_challenge_method" to "S256",
            "code_challenge" to Pkce.challenge(verifier)
        )
    }

    /** Completa il login con i parametri ricevuti su [REDIRECT_URI]. */
    suspend fun finishLogin(code: String?, state: String?, error: String?) {
        val verifier = prefs.getString("verifier", null)
        if (verifier == null || state == null || state != prefs.getString("state", null)) {
            throw SpotifyException("Risposta di login non valida, riprova")
        }
        prefs.edit().remove("verifier").remove("state").apply()
        if (code == null) throw SpotifyException("Accesso negato: ${error ?: "annullato"}")
        requestToken(
            form(
                "grant_type" to "authorization_code",
                "code" to code,
                "redirect_uri" to REDIRECT_URI,
                "client_id" to clientId,
                "code_verifier" to verifier
            )
        )
    }

    fun logout() {
        val id = clientId
        prefs.edit().clear().putString("client_id", id).apply()
    }

    suspend fun get(url: String): String {
        val full = if (url.startsWith("https://")) url else API + url
        // Il token va inviato solo al server ufficiale (gli URL "next" arrivano dalla risposta).
        if (!full.startsWith("$API/")) throw SpotifyException("URL Spotify inatteso")
        if (System.currentTimeMillis() >= prefs.getLong("expires", 0L)) refresh()
        val token = prefs.getString("access", null) ?: throw SpotifyException("Non collegato a Spotify")
        val (code, body) = http(full, null, token)
        if (code == 429) throw SpotifyException("Troppe richieste a Spotify, riprova tra qualche minuto")
        if (code == 403) {
            throw SpotifyException(
                "Spotify ha rifiutato la richiesta (403). Controlla che il proprietario dell'app abbia Premium " +
                    "e che il tuo account sia tra gli utenti autorizzati nel Dashboard."
            )
        }
        if (code !in 200..299) throw SpotifyException("Spotify: errore HTTP $code")
        return body
    }

    private suspend fun refresh() {
        val refresh = prefs.getString("refresh", null) ?: throw SpotifyException("Non collegato a Spotify")
        requestToken(form("grant_type" to "refresh_token", "refresh_token" to refresh, "client_id" to clientId))
    }

    private suspend fun requestToken(body: String) {
        val (code, response) = http("https://accounts.spotify.com/api/token", body, null)
        if (code !in 200..299) {
            if (response.contains("invalid_grant")) logout()
            throw SpotifyException("Accesso a Spotify non riuscito (HTTP $code), ricollega l'account")
        }
        val json = SpotifyParsers.parse(response)
        val access = json.text("access_token") ?: throw SpotifyException("Token mancante")
        val expires = System.currentTimeMillis() + ((json.long("expires_in") ?: 3600L) - 60) * 1000
        val editor = prefs.edit().putString("access", access).putLong("expires", expires)
        json.text("refresh_token")?.let { editor.putString("refresh", it) }
        editor.apply()
    }

    private suspend fun http(url: String, postBody: String?, token: String?): Pair<Int, String> =
        withContext(Dispatchers.IO) {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 10_000
            conn.readTimeout = 20_000
            try {
                if (token != null) conn.setRequestProperty("Authorization", "Bearer $token")
                if (postBody != null) {
                    conn.requestMethod = "POST"
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                    conn.outputStream.use { it.write(postBody.toByteArray()) }
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                code to stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            } finally {
                conn.disconnect()
            }
        }

    private fun form(vararg pairs: Pair<String, String>) =
        pairs.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }

    companion object {
        const val REDIRECT_URI = "musichub://callback"
        private const val API = "https://api.spotify.com/v1"
        private const val SCOPES =
            "user-library-read user-read-recently-played playlist-read-private playlist-read-collaborative"
    }
}
