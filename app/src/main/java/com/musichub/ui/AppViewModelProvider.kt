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

object AppViewModelProvider {
    val Factory = viewModelFactory {
        initializer {
            val app = musicHubApplication()
            LibraryViewModel(app.container.repository, app.contentResolver)
        }
        initializer {
            val app = musicHubApplication()
            PlayerViewModel(app.applicationContext, app.container.youTube)
        }
        initializer {
            val app = musicHubApplication()
            SearchViewModel(app.container.youTube, app.container.localAudio)
        }
        initializer {
            val app = musicHubApplication()
            SettingsViewModel(app.container.settings, app.container.repository)
        }
    }
}

private fun CreationExtras.musicHubApplication(): MusicHubApplication =
    this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MusicHubApplication
