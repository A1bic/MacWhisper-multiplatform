package ru.kovalenko.client.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import ru.kovalenko.client.data.updateSystemBarsAppearance

// Сине-голубой primary (как в MacWhisper / AnkiDroid)
val PrimaryBlue = Color(0xFF0284C7)
val PrimaryBlueDark = Color(0xFF38BDF8)
val CyanAccent = Color(0xFF0891B2)

private val LightColors =
    lightColorScheme(
        primary = Color(0xFF0284C7),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFE0F2FE),
        onPrimaryContainer = Color(0xFF082F49),
        secondary = Color(0xFF0891B2),
        onSecondary = Color.White,
        background = Color.White,
        onBackground = Color(0xFF111827),
        surface = Color.White,
        onSurface = Color(0xFF111827),
        surfaceVariant = Color(0xFFF1F5F9),
        onSurfaceVariant = Color(0xFF475569),
        outline = Color(0xFFCBD5E1),
        error = Color(0xFFDC2626),
        onError = Color.White,
    )

private val DarkColors =
    darkColorScheme(
        primary = Color(0xFF38BDF8),
        onPrimary = Color(0xFF082F49),
        primaryContainer = Color(0xFF075985),
        onPrimaryContainer = Color(0xFFE0F2FE),
        secondary = Color(0xFF22D3EE),
        onSecondary = Color(0xFF082F49),
        background = Color(0xFF121212),
        onBackground = Color(0xFFE5E7EB),
        surface = Color(0xFF1C1C1E),
        onSurface = Color(0xFFE5E7EB),
        surfaceVariant = Color(0xFF2A2A2E),
        onSurfaceVariant = Color(0xFF9CA3AF),
        outline = Color(0xFF3F3F46),
        error = Color(0xFFF87171),
        onError = Color(0xFF450A0A),
    )

@Composable
fun AppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    updateSystemBarsAppearance(darkTheme)
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
