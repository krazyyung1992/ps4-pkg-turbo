package com.ps4pkgturbo.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgDeep = Color(0xFF090D16)
val SurfaceCard = Color(0xFF121A2B)
val SurfaceElevated = Color(0xFF1A253C)
val BorderSubtle = Color(0xFF24324E)
val PsBlue = Color(0xFF0070D1)
val TurboCyan = Color(0xFF22D3EE)
val StatusGreen = Color(0xFF10B981)
val StatusAmber = Color(0xFFF59E0B)
val StatusRed = Color(0xFFEF4444)
val TextPrimary = Color(0xFFF1F5F9)
val TextMuted = Color(0xFF94A3B8)

private val TurboDarkColorScheme = darkColorScheme(
    primary = PsBlue,
    onPrimary = Color.White,
    secondary = TurboCyan,
    onSecondary = Color(0xFF04212B),
    background = BgDeep,
    onBackground = TextPrimary,
    surface = SurfaceCard,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextMuted,
    outline = BorderSubtle,
    error = StatusRed,
    onError = Color.White
)

@Composable
fun Ps4PkgTurboTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TurboDarkColorScheme,
        content = content
    )
}
