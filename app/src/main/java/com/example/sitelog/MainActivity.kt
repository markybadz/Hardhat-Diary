package com.example.sitelog

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.sitelog.ui.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var mode by remember { mutableStateOf(ThemePrefs.get(this)) }
            val controller = remember(mode) { ThemeController(mode) { m -> ThemePrefs.set(this, m); mode = m } }
            CompositionLocalProvider(LocalThemeController provides controller) {
                HardhatTheme(mode) { SiteApp() }
            }
        }
    }
}
