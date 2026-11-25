package com.musichub

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.musichub.theme.MusicHubTheme
import com.musichub.ui.MusicHubRoot

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MusicHubTheme {
                MusicHubRoot()
            }
        }
    }
}
