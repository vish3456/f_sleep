package com.sleepflow.core.design.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val SleepFlowColorScheme = darkColorScheme(
    primary = SleepPurple,
    onPrimary = SoftWhite,
    primaryContainer = SleepPurpleMuted,
    onPrimaryContainer = SoftWhite,
    secondary = Lavender,
    onSecondary = Midnight,
    background = Midnight,
    onBackground = SoftWhite,
    surface = SurfaceNavy,
    onSurface = SoftWhite,
    surfaceVariant = SurfaceRaised,
    onSurfaceVariant = MutedText,
    outline = SubtleBorder,
    error = QuietError,
    onError = Midnight,
)

@Composable
fun SleepFlowTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SleepFlowColorScheme,
        typography = SleepFlowTypography,
        shapes = SleepFlowShapes,
        content = content,
    )
}
