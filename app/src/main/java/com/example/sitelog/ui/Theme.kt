package com.example.sitelog.ui

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/** User's theme choice. SYSTEM follows the phone's dark-mode setting and is the default. */
enum class ThemeMode(val label: String) { SYSTEM("Follow phone"), LIGHT("Light"), DARK("Dark") }

object ThemePrefs {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
    fun get(ctx: Context): ThemeMode = runCatching { ThemeMode.valueOf(prefs(ctx).getString("theme_mode", null) ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM)
    fun set(ctx: Context, mode: ThemeMode) = prefs(ctx).edit().putString("theme_mode", mode.name).apply()
}

/** Current mode and a way to change it, for the theme chooser. */
class ThemeController(val mode: ThemeMode, val set: (ThemeMode) -> Unit)
val LocalThemeController = staticCompositionLocalOf { ThemeController(ThemeMode.SYSTEM) {} }

// Every colour a screen uses comes from these two schemes, so text always sits on a matching background.
private val LightColors = lightColorScheme(
    primary = Color(0xFFB45309), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFEDD5), onPrimaryContainer = Color(0xFF431407),
    secondary = Color(0xFF374151), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFEF3C7), onSecondaryContainer = Color(0xFF3B2A00),
    tertiary = Color(0xFF15803D), onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFFFFBF5), onBackground = Color(0xFF1C1917),
    surface = Color(0xFFFFFBF5), onSurface = Color(0xFF1C1917),
    surfaceVariant = Color(0xFFF5EFE6), onSurfaceVariant = Color(0xFF44403C),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFBF5EC), surfaceContainer = Color(0xFFF7F0E6),
    surfaceContainerHigh = Color(0xFFF2EADF), surfaceContainerHighest = Color(0xFFEDE4D8),
    outline = Color(0xFF78716C), outlineVariant = Color(0xFFD6D3D1),
    error = Color(0xFFB91C1C), onError = Color(0xFFFFFFFF), errorContainer = Color(0xFFFEE2E2), onErrorContainer = Color(0xFF7F1D1D),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFF59E0B), onPrimary = Color(0xFF1F1300),
    primaryContainer = Color(0xFF7C3A06), onPrimaryContainer = Color(0xFFFFEDD5),
    secondary = Color(0xFFD6D3D1), onSecondary = Color(0xFF1C1917),
    secondaryContainer = Color(0xFF44403C), onSecondaryContainer = Color(0xFFF5F5F4),
    tertiary = Color(0xFF86EFAC), onTertiary = Color(0xFF052E16),
    background = Color(0xFF141210), onBackground = Color(0xFFF5F5F4),
    surface = Color(0xFF1C1917), onSurface = Color(0xFFF5F5F4),
    surfaceVariant = Color(0xFF292524), onSurfaceVariant = Color(0xFFD6D3D1),
    surfaceContainerLowest = Color(0xFF0F0D0C), surfaceContainerLow = Color(0xFF1C1917), surfaceContainer = Color(0xFF211E1C),
    surfaceContainerHigh = Color(0xFF292524), surfaceContainerHighest = Color(0xFF332F2D),
    outline = Color(0xFFA8A29E), outlineVariant = Color(0xFF57534E),
    error = Color(0xFFFCA5A5), onError = Color(0xFF450A0A), errorContainer = Color(0xFF7F1D1D), onErrorContainer = Color(0xFFFEE2E2),
)

@Composable
fun HardhatTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) { ThemeMode.SYSTEM -> isSystemInDarkTheme(); ThemeMode.LIGHT -> false; ThemeMode.DARK -> true }
    MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, content = content)
}

@Composable
fun ThemeDialog(onDismiss: () -> Unit) {
    val tc = LocalThemeController.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Theme") },
        text = {
            Column {
                ThemeMode.values().forEach { m ->
                    Row(
                        Modifier.fillMaxWidth().clickable { tc.set(m) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) { RadioButton(selected = tc.mode == m, onClick = { tc.set(m) }); Text(m.label) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}
