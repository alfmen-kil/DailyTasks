package com.example.dailytasks

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
val doneAccent = Color(0xFF2E7D32)
val goldenAccent = Color(0xFFFFA000)

// Изумрудно-золотая палитра (Светлая тема)
private val EmeraldLightPrimary = Color(0xFF1B6D4E)
private val EmeraldLightOnPrimary = Color(0xFFFFFFFF)
private val EmeraldLightPrimaryContainer = Color(0xFFA6F2D1)
private val EmeraldLightOnPrimaryContainer = Color(0xFF002114)

private val GoldLightSecondary = Color(0xFF8C6200)
private val GoldLightOnSecondary = Color(0xFFFFFFFF)
private val GoldLightSecondaryContainer = Color(0xFFFFDF9E)
private val GoldLightOnSecondaryContainer = Color(0xFF2D1D00)

private val SlateLightTertiary = Color(0xFF3E6373)
private val SlateLightOnTertiary = Color(0xFFFFFFFF)
private val SlateLightTertiaryContainer = Color(0xFFC2E8FB)
private val SlateLightOnTertiaryContainer = Color(0xFF001F29)

private val LightBackground = Color(0xFFF6FBF7)
private val LightSurface = Color(0xFFF6FBF7)
private val LightSurfaceVariant = Color(0xFFDBE5DD)
private val LightOnSurface = Color(0xFF171D1A)
private val LightOnSurfaceVariant = Color(0xFF404943)
private val LightOutline = Color(0xFF707973)

// Изумрудно-золотая палитра (Тёмная тема)
private val EmeraldDarkPrimary = Color(0xFF8BD5B6)
private val EmeraldDarkOnPrimary = Color(0xFF003825)
private val EmeraldDarkPrimaryContainer = Color(0xFF005138)
private val EmeraldDarkOnPrimaryContainer = Color(0xFFA6F2D1)

private val GoldDarkSecondary = Color(0xFFFFBA20)
private val GoldDarkOnSecondary = Color(0xFF4A3200)
private val GoldDarkSecondaryContainer = Color(0xFF6A4900)
private val GoldDarkOnSecondaryContainer = Color(0xFFFFDF9E)

private val SlateDarkTertiary = Color(0xFFA6CCDF)
private val SlateDarkOnTertiary = Color(0xFF083543)
private val SlateDarkTertiaryContainer = Color(0xFF254B5B)
private val SlateDarkOnTertiaryContainer = Color(0xFFC2E8FB)

private val DarkBackground = Color(0xFF0F1512)
private val DarkSurface = Color(0xFF0F1512)
private val DarkSurfaceVariant = Color(0xFF404943)
private val DarkOnSurface = Color(0xFFDFE4DF)
private val DarkOnSurfaceVariant = Color(0xFFBFC9C2)
private val DarkOutline = Color(0xFF8A938C)

val reviewBg = Color(0xFFFFECB3)
val reviewAccent = Color(0xFFE65100)

val goldenBgStart = Color(0xFFFFF8E1)
val goldenBgEnd = Color(0xFFFFECB3)
val goldenContainer = Color(0xFFFFF8E1)
val goldenAccent = Color(0xFFFFA000)

val runningBg = Color(0xFFFFF3E0)
val runningAccent = Color(0xFFEF6C00)
val activeContainer = Color(0xFFFFF3E0)
val activeAccent = Color(0xFFEF6C00)

val doneBg = Color(0xFFE8F5E9)
val doneContainer = Color(0xFFE8F5E9)
val doneAccent = Color(0xFF2E7D32)

val LightColorScheme = lightColorScheme(
    primary = EmeraldLightPrimary,
    onPrimary = EmeraldLightOnPrimary,
    primaryContainer = EmeraldLightPrimaryContainer,
    onPrimaryContainer = EmeraldLightOnPrimaryContainer,
    secondary = GoldLightSecondary,
    onSecondary = GoldLightOnSecondary,
    secondaryContainer = GoldLightSecondaryContainer,
    onSecondaryContainer = GoldLightOnSecondaryContainer,
    tertiary = SlateLightTertiary,
    onTertiary = SlateLightOnTertiary,
    tertiaryContainer = SlateLightTertiaryContainer,
    onTertiaryContainer = SlateLightOnTertiaryContainer,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

val DarkColorScheme = darkColorScheme(
    primary = EmeraldDarkPrimary,
    onPrimary = EmeraldDarkOnPrimary,
    primaryContainer = EmeraldDarkPrimaryContainer,
    onPrimaryContainer = EmeraldDarkOnPrimaryContainer,
    secondary = GoldDarkSecondary,
    onSecondary = GoldDarkOnSecondary,
    secondaryContainer = GoldDarkSecondaryContainer,
    onSecondaryContainer = GoldDarkOnSecondaryContainer,
    tertiary = SlateDarkTertiary,
    onTertiary = SlateDarkOnTertiary,
    tertiaryContainer = SlateDarkTertiaryContainer,
    onTertiaryContainer = SlateDarkOnTertiaryContainer,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

@Immutable
data class TaskStatusColors(
    val activeBg: Color,
    val activeBorder: Color,
    val activeAccent: Color,
    val runningBg: Color,
    val runningBorder: Color,
    val runningAccent: Color,
    val reviewBg: Color,
    val reviewBorder: Color,
    val reviewAccent: Color,
    val doneBg: Color,
    val doneBorder: Color,
    val doneAccent: Color,
    val goldenStart: Color,
    val goldenEnd: Color,
    val goldenBorder: Color,
    val goldenAccent: Color,
    val skippedBg: Color,
    val skippedText: Color,
    val myChatBubble: Color,
    val partnerChatBubble: Color
)

val LightTaskStatusColors = TaskStatusColors(
    activeBg = Color(0xFFFFFFFF),
    activeBorder = Color(0xFFB8E2D0),
    activeAccent = Color(0xFF1B6D4E),
    runningBg = Color(0xFFFFF8E7),
    runningBorder = Color(0xFFFFB74D),
    runningAccent = Color(0xFFE65100),
    reviewBg = Color(0xFFFFF3CD),
    reviewBorder = Color(0xFFFFA000),
    reviewAccent = Color(0xFFD84315),
    doneBg = Color(0xFFEBF7F0),
    doneBorder = Color(0xFF81C784),
    doneAccent = Color(0xFF2E7D32),
    goldenStart = Color(0xFFFFF8E1),
    goldenEnd = Color(0xFFFFECB3),
    goldenBorder = Color(0xFFFFB300),
    goldenAccent = Color(0xFF8C6200),
    skippedBg = Color(0xFFECEFF1),
    skippedText = Color(0xFF78909C),
    myChatBubble = Color(0xFFD8F3E5),
    partnerChatBubble = Color(0xFFEDE7F6)
)

val DarkTaskStatusColors = TaskStatusColors(
    activeBg = Color(0xFF18221D),
    activeBorder = Color(0xFF2D473B),
    activeAccent = Color(0xFF8BD5B6),
    runningBg = Color(0xFF2B2112),
    runningBorder = Color(0xFFFF9800),
    runningAccent = Color(0xFFFFB74D),
    reviewBg = Color(0xFF332610),
    reviewBorder = Color(0xFFFFCA28),
    reviewAccent = Color(0xFFFFD54F),
    doneBg = Color(0xFF14281D),
    doneBorder = Color(0xFF388E3C),
    doneAccent = Color(0xFF81C784),
    goldenStart = Color(0xFF2E2410),
    goldenEnd = Color(0xFF3D2E12),
    goldenBorder = Color(0xFFFFCA28),
    goldenAccent = Color(0xFFFFD54F),
    skippedBg = Color(0xFF1E2422),
    skippedText = Color(0xFF78909C),
    myChatBubble = Color(0xFF153B2B),
    partnerChatBubble = Color(0xFF29223A)
)

val LocalTaskStatusColors = staticCompositionLocalOf { LightTaskStatusColors }

@Composable
fun DailyTasksTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val statusColors = if (darkTheme) DarkTaskStatusColors else LightTaskStatusColors

    CompositionLocalProvider(LocalTaskStatusColors provides statusColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
