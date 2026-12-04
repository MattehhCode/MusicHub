package com.musichub.ui

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.musichub.ui.home.HomeScreen
import com.musichub.ui.home.LibraryViewModel
import com.musichub.ui.player.PlayerPanel
import com.musichub.ui.player.PlayerViewModel
import com.musichub.ui.search.SearchScreen
import com.musichub.ui.search.SearchViewModel
import com.musichub.ui.settings.SettingsScreen
import com.musichub.ui.settings.SettingsViewModel
import com.musichub.ui.spotify.SpotifyScreen
import com.musichub.ui.spotify.SpotifyViewModel
import com.musichub.ui.statistics.StatisticsScreen

private enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Default.Home),
    SEARCH("Cerca", Icons.Default.Search),
    STATS("Statistiche", Icons.Default.Star),
    SPOTIFY("Spotify", Icons.Default.Favorite),
    SETTINGS("Opzioni", Icons.Default.Settings)
}

@Composable
fun MusicHubRoot(redirect: Uri? = null, onRedirectHandled: () -> Unit = {}) {
    val library: LibraryViewModel = viewModel(factory = AppViewModelProvider.Factory)
    val player: PlayerViewModel = viewModel(factory = AppViewModelProvider.Factory)
    val search: SearchViewModel = viewModel(factory = AppViewModelProvider.Factory)
    val settings: SettingsViewModel = viewModel(factory = AppViewModelProvider.Factory)

    val spotify: SpotifyViewModel = viewModel(factory = AppViewModelProvider.Factory)

    var tabIndex by rememberSaveable { mutableStateOf(0) }
    val playerState by player.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(redirect) {
        if (redirect != null) {
            tabIndex = Tab.SPOTIFY.ordinal
            spotify.onRedirect(redirect)
            onRedirectHandled()
        }
    }

    LaunchedEffect(playerState.message) {
        playerState.message?.let {
            snackbar.showSnackbar(it)
            player.dismissMessage()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Column {
                // Il pannello vive qui, fuori dalle schermate, così la musica continua cambiando scheda.
                PlayerPanel(
                    state = playerState,
                    onPrevious = player::previous,
                    onNext = player::next,
                    onStop = player::stop,
                    onTogglePlayLocal = player::togglePlayPauseLocal,
                    onYouTubeEnded = player::onYouTubeEnded,
                    onYouTubeError = player::onYouTubeError,
                    onSleepTimer = player::setSleepTimer,
                    onCorrectVideo = player::correctVideo
                )
                NavigationBar {
                    Tab.entries.forEachIndexed { i, tab ->
                        NavigationBarItem(
                            selected = tabIndex == i,
                            onClick = { tabIndex = i },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding)) {
            when (Tab.entries[tabIndex]) {
                Tab.HOME -> HomeScreen(library, player)
                Tab.SEARCH -> SearchScreen(search, player)
                Tab.STATS -> StatisticsScreen(library)
                Tab.SPOTIFY -> SpotifyScreen(spotify, player)
                Tab.SETTINGS -> SettingsScreen(settings)
            }
        }
    }
}
