package com.example.dailytasks

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val LocalIsDarkTheme = staticCompositionLocalOf { false }

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF1B6D4C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFA6F2CE),
    onPrimaryContainer = Color(0xFF002114),
    secondary = Color(0xFF8C6D1F),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDF94),
    onSecondaryContainer = Color(0xFF2B1E00),
    background = Color(0xFFF7FAF8),
    surface = Color(0xFFF7FAF8),
    surfaceVariant = Color(0xFFE5ECE8),
    onSurfaceVariant = Color(0xFF404944)
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF8BD6B3),
    onPrimary = Color(0xFF003824),
    primaryContainer = Color(0xFF005236),
    onPrimaryContainer = Color(0xFFA6F2CE),
    secondary = Color(0xFFF5BF48),
    onSecondary = Color(0xFF422C00),
    secondaryContainer = Color(0xFF5F4100),
    onSecondaryContainer = Color(0xFFFFDF94),
    background = Color(0xFF101412),
    surface = Color(0xFF101412),
    surfaceVariant = Color(0xFF222825),
    onSurfaceVariant = Color(0xFFBFC9C3)
)

object TaskStatusColors {
    @Composable
    fun reviewBg(): Color = if (LocalIsDarkTheme.current) Color(0xFF3E2723) else Color(0xFFFFECB3)

    @Composable
    fun reviewAccent(): Color = if (LocalIsDarkTheme.current) Color(0xFFFFB74D) else Color(0xFFE65100)

    @Composable
    fun goldenBgStart(): Color = if (LocalIsDarkTheme.current) Color(0xFF332900) else Color(0xFFFFF8E1)

    @Composable
    fun goldenBgEnd(): Color = if (LocalIsDarkTheme.current) Color(0xFF4A3B00) else Color(0xFFFFECB3)

    @Composable
    fun goldenContainer(): Color = if (LocalIsDarkTheme.current) Color(0xFF332900) else Color(0xFFFFF8E1)

    @Composable
    fun goldenAccent(): Color = if (LocalIsDarkTheme.current) Color(0xFFFFCA28) else Color(0xFFFFA000)

    @Composable
    fun runningBg(): Color = if (LocalIsDarkTheme.current) Color(0xFF331D00) else Color(0xFFFFF3E0)

    @Composable
    fun runningAccent(): Color = if (LocalIsDarkTheme.current) Color(0xFFFF9800) else Color(0xFFEF6C00)

    @Composable
    fun activeContainer(): Color = if (LocalIsDarkTheme.current) Color(0xFF331D00) else Color(0xFFFFF3E0)

    @Composable
    fun activeAccent(): Color = if (LocalIsDarkTheme.current) Color(0xFFFF9800) else Color(0xFFEF6C00)

    @Composable
    fun doneBg(): Color = if (LocalIsDarkTheme.current) Color(0xFF132E1E) else Color(0xFFE8F5E9)

    @Composable
    fun doneContainer(): Color = if (LocalIsDarkTheme.current) Color(0xFF132E1E) else Color(0xFFE8F5E9)

    @Composable
    fun doneAccent(): Color = if (LocalIsDarkTheme.current) Color(0xFF66BB6A) else Color(0xFF2E7D32)

    @Composable
    fun myBubbleBg(): Color = if (LocalIsDarkTheme.current) Color(0xFF1A3A2E) else Color(0xFFDFF3E9)

    @Composable
    fun partnerBubbleBg(): Color = if (LocalIsDarkTheme.current) Color(0xFF252A28) else Color(0xFFEBEFEF)
}

@Composable
fun DailyTasksTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) {
        androidx.compose.runtime.SideEffect {
            val window = (view.context as? android.app.Activity)?.window
            if (window != null) {
                @Suppress("DEPRECATION")
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                @Suppress("DEPRECATION")
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
                val controller = androidx.core.view.WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalIsDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
