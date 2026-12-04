package com.musichub.ui

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.musichub.MusicHubApplication
import com.musichub.ui.home.LibraryViewModel
import com.musichub.ui.player.PlayerViewModel
import com.musichub.ui.search.SearchViewModel
import com.musichub.ui.settings.SettingsViewModel
import com.musichub.ui.spotify.SpotifyViewModel

object AppViewModelProvider {
    val Factory = viewModelFactory {
        initializer {
            val app = musicHubApplication()
            LibraryViewModel(app.container.repository, app.contentResolver)
        }
        initializer {
            val app = musicHubApplication()
            PlayerViewModel(app.applicationContext, app.container.youTube, app.container.videoCache)
        }
        initializer {
            val app = musicHubApplication()
            SearchViewModel(app.container.youTube, app.container.localAudio)
        }
        initializer {
            val app = musicHubApplication()
            SettingsViewModel(app.container.settings, app.container.repository)
        }
        initializer {
            val app = musicHubApplication()
            SpotifyViewModel(app.container.spotifyClient, app.container.spotifyRepository)
        }
    }
}

private fun CreationExtras.musicHubApplication(): MusicHubApplication =
    this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MusicHubApplication
