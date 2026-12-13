package dev.valentin.replaytv.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Mêmes couleurs que la version TV, avec les composants Material 3 pour écran tactile. */
private val Scheme = darkColorScheme(
    primary = Color(0xFF7FB3FF),
    onPrimary = Color(0xFF00284B),
    primaryContainer = Color(0xFF1F3B63),
    onPrimaryContainer = Color(0xFFD6E3FF),
    secondary = Color(0xFFB8C8E8),
    secondaryContainer = Color(0xFF2B3A52),
    onSecondaryContainer = Color(0xFFD9E3F8),
    background = Color(0xFF0E141F),
    onBackground = Color(0xFFE6EAF2),
    surface = Color(0xFF0E141F),
    onSurface = Color(0xFFE6EAF2),
    surfaceVariant = Color(0xFF243247),
    onSurfaceVariant = Color(0xFFC2CBDA),
    surfaceContainer = Color(0xFF16202F),
    surfaceContainerHigh = Color(0xFF1C2738),
    surfaceContainerHighest = Color(0xFF243247),
    surfaceContainerLow = Color(0xFF131B28),
    error = Color(0xFFFFB4AB),
)

@Composable
fun ReplayTvTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, content = content)
}
