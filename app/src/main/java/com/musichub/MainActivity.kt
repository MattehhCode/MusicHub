package com.musichub

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.musichub.theme.MusicHubTheme
import com.musichub.ui.MusicHubRoot

class MainActivity : ComponentActivity() {
    /** Ritorno dal login Spotify (musichub://callback). */
    private var redirect by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handle(intent)
        setContent {
            MusicHubTheme {
                MusicHubRoot(redirect = redirect, onRedirectHandled = { redirect = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        intent?.data?.takeIf { it.scheme == "musichub" && it.host == "callback" }?.let { redirect = it }
    }
}
