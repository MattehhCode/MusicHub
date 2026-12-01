package com.musichub.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musichub.data.repository.MusicRepository
import com.musichub.data.repository.SettingsStore
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val settings: SettingsStore,
    private val repository: MusicRepository
) : ViewModel() {

    fun currentApiKey(): String = settings.youtubeApiKey

    fun saveApiKey(key: String) {
        settings.youtubeApiKey = key
    }

    fun clearAllData() {
        viewModelScope.launch { repository.clearAll() }
    }
}
