package com.musichub.data.repository

import android.content.Context

/** Ricorda il video YouTube trovato per ogni brano: ogni ricerca consuma quota giornaliera. */
class VideoCache(context: Context) {
    private val prefs = context.getSharedPreferences("musichub_videos", Context.MODE_PRIVATE)

    fun get(artist: String, title: String): String? = prefs.getString(key(artist, title), null)

    fun put(artist: String, title: String, videoId: String) {
        prefs.edit().putString(key(artist, title), videoId).apply()
    }

    private fun key(artist: String, title: String) = "${artist.lowercase()}\u0000${title.lowercase()}"
}
