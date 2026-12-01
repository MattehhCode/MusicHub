package com.musichub.data.repository

import android.content.Context

/** Impostazioni locali (SharedPreferences). La chiave API resta solo su questo dispositivo. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("musichub_settings", Context.MODE_PRIVATE)

    var youtubeApiKey: String
        get() = prefs.getString(KEY_YOUTUBE, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_YOUTUBE, value.trim()).apply()
        }

    private companion object {
        const val KEY_YOUTUBE = "youtube_api_key"
    }
}
