package com.coachingcenter.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Colors = lightColorScheme(
    primary = Color(0xFF1E5AA8),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E4FF),
    secondary = Color(0xFF00897B),
    background = Color(0xFFF6F8FC),
    surface = Color.White,
    error = Color(0xFFB3261E)
)

@Composable
fun CoachingTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = Colors, content = content)
