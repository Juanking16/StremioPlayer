package com.juanking16.stremioplayer.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object Brand {
    const val NAME = "JUANXIAN"
    const val TAGLINE = "STREMIO CLIENT"
    const val VERSION = "0.5.0"

    val Accent = Color(0xFF8B5CF6)
    val AccentDeep = Color(0xFF5B21B6)
    val AccentSoft = Color(0xFFC4B5FD)
    val Background = Color(0xFF080808)
    val Panel = Color(0xFF161616)
    val SurfaceSoft = Color(0xFF202020)
    val Muted = Color(0xFFB3B3B3)
    val ErrorSoft = Color(0xFFFF8A8A)
}

@Composable
fun JuanxianTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Brand.Accent,
            secondary = Brand.AccentDeep,
            background = Brand.Background,
            surface = Brand.Panel,
            onPrimary = Color.White,
            onSecondary = Color.White,
            onBackground = Color.White,
            onSurface = Color.White
        ),
        content = content
    )
}
