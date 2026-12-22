package com.example.sitelog

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.*
import androidx.compose.ui.graphics.Color
import com.example.sitelog.ui.SiteApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = if (androidx.compose.foundation.isSystemInDarkTheme()) darkColorScheme(primary = Color(0xFFF59E0B), onPrimary = Color(0xFF1F1300), secondary = Color(0xFF9CA3AF)) else lightColorScheme(primary = Color(0xFFB45309), secondary = Color(0xFF374151))) {
                SiteApp()
            }
        }
    }
}
