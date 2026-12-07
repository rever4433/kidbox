package com.tvkids.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.tvkids.app.data.db.MediaCategory

object KidsColors {
    val Background = Color(0xFF121B33)
    val Surface = Color(0xFF1B2746)
    val SurfaceElevated = Color(0xFF24345C)
    val FocusBorder = Color(0xFFFFD166)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFFB8C6E3)

    val AccentHome = Color(0xFFFFD166)
    val AccentKids = Color(0xFF52D1A0)
    val AccentAnime = Color(0xFF4CC9F0)
    val AccentDrama = Color(0xFFFF7B54)
    val Danger = Color(0xFFFF5E7E)

    val PosterPalette = listOf(
        Color(0xFF2EC4B6),
        Color(0xFFFF9F1C),
        Color(0xFF4CC9F0),
        Color(0xFFFF6B6B),
        Color(0xFF9B5DE5),
        Color(0xFF06D6A0),
        Color(0xFFF15BB5),
        Color(0xFF4361EE)
    )

    fun categoryColor(category: MediaCategory): Color = when (category) {
        MediaCategory.KIDS -> AccentKids
        MediaCategory.ANIME -> AccentAnime
        MediaCategory.DRAMA -> AccentDrama
    }

    fun posterColor(seed: Int): Color = PosterPalette[seed % PosterPalette.size]
}

private val KidsDarkScheme = darkColorScheme(
    primary = KidsColors.AccentHome,
    onPrimary = Color(0xFF1A1A2E),
    secondary = KidsColors.AccentKids,
    onSecondary = Color(0xFF0E2920),
    tertiary = KidsColors.AccentAnime,
    background = KidsColors.Background,
    onBackground = KidsColors.TextPrimary,
    surface = KidsColors.Surface,
    onSurface = KidsColors.TextPrimary,
    surfaceVariant = KidsColors.SurfaceElevated,
    onSurfaceVariant = KidsColors.TextSecondary,
    error = KidsColors.Danger
)

@Composable
fun KidsTvTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = KidsDarkScheme,
        content = content
    )
}
