package com.example.dailytasks

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

data class TaskStatusColors(
    val reviewBg: Color,
    val reviewAccent: Color,
    val goldenBgStart: Color,
    val goldenBgEnd: Color,
    val goldenContainer: Color,
    val goldenAccent: Color,
    val runningBg: Color,
    val runningAccent: Color,
    val activeContainer: Color,
    val activeAccent: Color,
    val doneBg: Color,
    val doneContainer: Color,
    val doneAccent: Color,
    val myBubbleBg: Color,
    val partnerBubbleBg: Color
)

val LocalTaskStatusColors = staticCompositionLocalOf {
    TaskStatusColors(
        reviewBg = Color(0xFFFFECB3),
        reviewAccent = Color(0xFFE65100),
        goldenBgStart = Color(0xFFFFF8E1),
        goldenBgEnd = Color(0xFFFFECB3),
        goldenContainer = Color(0xFFFFF8E1),
        goldenAccent = Color(0xFFFFA000),
        runningBg = Color(0xFFFFF3E0),
        runningAccent = Color(0xFFEF6C00),
        activeContainer = Color(0xFFFFF3E0),
        activeAccent = Color(0xFFEF6C00),
        doneBg = Color(0xFFE8F5E9),
        doneContainer = Color(0xFFE8F5E9),
        doneAccent = Color(0xFF2E7D32),
        myBubbleBg = Color(0xFFDFF3E9),
        partnerBubbleBg = Color(0xFFEBEFEF)
    )
}

val reviewBg: Color @Composable @ReadOnlyComposable get() = LocalTaskStatusColors.current.reviewBg
val reviewAccent: Color @Composable @ReadOnlyComposable get() = LocalTaskStatusColors.current.reviewAccent
val goldenBgStart: Color @Composable @ReadOnlyComposable get() = LocalTaskStatusColors.current.goldenBgStart
val goldenBgEnd: Color @Composable @ReadOnlyComposable get() = LocalTaskStatusColors.current.goldenBgEnd
val goldenContainer: Color @Composable @ReadOnlyComposable get() = LocalTaskStatusColors.current.goldenContainer
val goldenAccent: Color @Composable @ReadOnlyComposable get() = LocalTaskStatusColors.current.goldenAccent
val runningBg: Color @Composable @ReadOnlyComposable get() = LocalTaskStatusColors.current.runningBg
val runningAccent: Color @Composable @ReadOnlyComposable get() = LocalTaskStatusColors.current.runningAccent
val activeContainer: Color @Composable @ReadOnlyComposable get() = LocalTaskStatusColors.current.activeContainer
val activeAccent: Color @Composable @ReadOnlyComposable get() = LocalTaskStatusColors.current.activeAccent
val doneBg: Color @Composable @ReadOnlyComposable get() = LocalTaskStatusColors.current.doneBg
val doneContainer: Color @Composable @ReadOnlyComposable get() = LocalTaskStatusColors.current.doneContainer
val doneAccent: Color @Composable @ReadOnlyComposable get() = LocalTaskStatusColors.current.doneAccent
val myBubbleBg: Color @Composable @ReadOnlyComposable get() = LocalTaskStatusColors.current.myBubbleBg
val partnerBubbleBg: Color @Composable @ReadOnlyComposable get() = LocalTaskStatusColors.current.partnerBubbleBg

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

@Composable
fun DailyTasksTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val statusColors = if (darkTheme) {
        TaskStatusColors(
            reviewBg = Color(0xFF3E2723),
            reviewAccent = Color(0xFFFFB74D),
            goldenBgStart = Color(0xFF332900),
            goldenBgEnd = Color(0xFF4A3B00),
            goldenContainer = Color(0xFF332900),
            goldenAccent = Color(0xFFFFCA28),
            runningBg = Color(0xFF331D00),
            runningAccent = Color(0xFFFF9800),
            activeContainer = Color(0xFF331D00),
            activeAccent = Color(0xFFFF9800),
            doneBg = Color(0xFF132E1E),
            doneContainer = Color(0xFF132E1E),
            doneAccent = Color(0xFF66BB6A),
            myBubbleBg = Color(0xFF1A3A2E),
            partnerBubbleBg = Color(0xFF252A28)
        )
    } else {
        TaskStatusColors(
            reviewBg = Color(0xFFFFECB3),
            reviewAccent = Color(0xFFE65100),
            goldenBgStart = Color(0xFFFFF8E1),
            goldenBgEnd = Color(0xFFFFECB3),
            goldenContainer = Color(0xFFFFF8E1),
            goldenAccent = Color(0xFFFFA000),
            runningBg = Color(0xFFFFF3E0),
            runningAccent = Color(0xFFEF6C00),
            activeContainer = Color(0xFFFFF3E0),
            activeAccent = Color(0xFFEF6C00),
            doneBg = Color(0xFFE8F5E9),
            doneContainer = Color(0xFFE8F5E9),
            doneAccent = Color(0xFF2E7D32),
            myBubbleBg = Color(0xFFDFF3E9),
            partnerBubbleBg = Color(0xFFEBEFEF)
        )
    }

    CompositionLocalProvider(LocalTaskStatusColors provides statusColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
