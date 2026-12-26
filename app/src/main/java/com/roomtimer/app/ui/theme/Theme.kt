package com.roomtimer.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val PureWhite = Color(0xFFFFFFFF)
val SoftSurface = Color(0xFFF6F6F6)
val PureBlack = Color(0xFF000000)
val DarkGray = Color(0xFF333333)
val MutedGray = Color(0xFF666666)
val BorderGray = Color(0xFFD0D0D0)
val AlertRed = Color(0xFFD50000)
val AlertRedTint = Color(0xFFFFEBEE)

private val HighContrastColorScheme = lightColorScheme(
    primary = PureBlack,
    onPrimary = PureWhite,
    secondary = DarkGray,
    onSecondary = PureWhite,
    background = PureWhite,
    onBackground = PureBlack,
    surface = PureWhite,
    onSurface = PureBlack,
    surfaceVariant = SoftSurface,
    onSurfaceVariant = PureBlack,
    error = AlertRed,
    onError = PureWhite,
    outline = PureBlack
)

@Composable
fun RoomTimerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = HighContrastColorScheme,
        content = content
    )
}
