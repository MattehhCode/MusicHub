package com.musichub

import android.app.Application
import android.content.Context
import com.musichub.data.database.MusicDatabase
import com.musichub.data.repository.LocalAudioSource
import com.musichub.data.repository.MusicRepository
import com.musichub.data.repository.SettingsStore
import com.musichub.integrations.musicbrainz.MusicBrainzGenreSource
import com.musichub.integrations.youtube.YouTubeSearch

/** Contenitore delle dipendenze (niente framework di injection, il progetto è piccolo). */
class AppContainer(context: Context) {
    val settings = SettingsStore(context)
    private val database = MusicDatabase.build(context)

    val repository = MusicRepository(
        playDao = database.playDao(),
        genreDao = database.artistGenreDao(),
        genreSource = MusicBrainzGenreSource(USER_AGENT)
    )
    val youTube = YouTubeSearch { settings.youtubeApiKey }
    val localAudio = LocalAudioSource(context)

    private companion object {
        // MusicBrainz chiede uno User-Agent con un contatto: sostituisci con la tua email.
        const val USER_AGENT = "MusicHub/1.0 ( contatto@esempio.it )"
    }
}

class MusicHubApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
